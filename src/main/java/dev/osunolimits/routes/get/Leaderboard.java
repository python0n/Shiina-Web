package dev.osunolimits.routes.get;

import java.util.Optional;

import dev.osunolimits.api.LeaderboardQuery;
import dev.osunolimits.api.LeaderboardQuery.LeaderboardResponse;
import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.cron.CountryLeaderboardTask;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.utils.LazerRelease;
import dev.osunolimits.utils.Validation;
import dev.osunolimits.utils.osu.OsuConverter;
import spark.Request;
import spark.Response;

public class Leaderboard extends Shiina {

    public static int pageSize = 50;

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 2);

        LeaderboardQuery leaderboardQuery = new LeaderboardQuery();

        int page = 1;
        int offset = 0;
        if (req.queryParams("page") != null && Validation.isNumeric(req.queryParams("page"))) {
            page = Integer.parseInt(req.queryParams("page"));
        }
        if(page == 1) {
            offset = 0;
        } else {
            offset = (page - 1) * pageSize;
        }

        int mode = 0;
        if (OsuConverter.checkForValidMode(req.queryParams("mode"))) {
            mode = Integer.parseInt(req.queryParams("mode"));
        }
        // TSG!cheat: cheat (12-15) and cheat + relax (16-18)
        boolean cheat = LazerRelease.isCheatMode(req.queryParams("mode")) && LazerRelease.visible(shiina);
        if (cheat) mode = Integer.parseInt(req.queryParams("mode"));

        Optional<String> country;
        if (req.queryParams("country") != null) {
            country = Optional.of(req.queryParams("country"));
        } else {
            country = Optional.empty();
        }

        String sort = "pp";
        if (req.queryParams("sort") != null) {
            sort = req.queryParams("sort");
        }

        boolean hasNextPage = false;

        LeaderboardResponse leaderboardResponse = cheat
                ? leaderboardQuery.getCheatLeaderboard(sort, mode, pageSize + 1, offset, country)
                : leaderboardQuery.getLeaderboard(sort, mode, pageSize + 1, offset, country);
        if(leaderboardResponse.getLeaderboard().length > pageSize) {
            hasNextPage = true;
            LeaderboardQuery.LeaderboardItem[] trimmedLeaderboard = new LeaderboardQuery.LeaderboardItem[pageSize];
            System.arraycopy(leaderboardResponse.getLeaderboard(), 0, trimmedLeaderboard, 0, pageSize);
            leaderboardResponse.setLeaderboard(trimmedLeaderboard);
        }

        if (cheat) shiina.data.put("season", dev.osunolimits.api.Seasons.current(shiina.mysql, dev.osunolimits.api.Seasons.CHEAT));
        shiina.data.put("countries", CountryLeaderboardTask.get(mode));
        shiina.data.put("leaderboard", leaderboardResponse.getLeaderboard());

        shiina.data.put("hasNextPage", hasNextPage);
        shiina.data.put("seo", new SEOBuilder("Leaderboard | " + (cheat ? OsuConverter.convertModeBackNoRx(String.valueOf(mode)) + (mode >= 16 ? " Cheat + Relax" : " Cheat") : OsuConverter.convertModeBack(String.valueOf(mode))) + " | " + OsuConverter.SortHelper.convertSortBack(sort), App.customization.get("homeDescription").toString()));
        shiina.data.put("sort", sort);
        shiina.data.put("mode", mode);
        shiina.data.put("offset", offset + 1);
        shiina.data.put("country", country.orElse(null));
        shiina.data.put("page", page);
        shiina.data.put("pageSize", leaderboardResponse.getLeaderboard().length);
        return renderTemplate("leaderboard.html", shiina, res, req);
    }

}
