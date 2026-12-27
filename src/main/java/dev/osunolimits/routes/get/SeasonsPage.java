package dev.osunolimits.routes.get;

import java.util.List;

import dev.osunolimits.api.Seasons;
import dev.osunolimits.api.Seasons.Season;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.utils.LazerRelease;
import dev.osunolimits.utils.Validation;
import spark.Request;
import spark.Response;

/** /seasons/cheat and /seasons/tilt: the season which is on now and all of the past ones (?season=0). */
public class SeasonsPage extends Shiina {

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 2);
        String kind = req.params("kind");
        if (!LazerRelease.visible(shiina) || !List.of(Seasons.CHEAT, Seasons.TILT).contains(kind)) {
            return notFound(res, shiina);
        }
        List<Season> seasons = Seasons.all(shiina.mysql, kind);
        String asked = req.queryParams("season");
        Season season = asked == null
                ? seasons.stream().findFirst().orElse(null)
                : seasons.stream().filter(s -> String.valueOf(s.getNumber()).equals(asked)).findFirst().orElse(null);
        if (season == null) {
            return notFound(res, shiina);
        }
        shiina.data.put("kind", kind);
        shiina.data.put("seasons", seasons);
        shiina.data.put("season", season);
        if (Seasons.CHEAT.equals(kind)) {
            List<Integer> modes = Seasons.modes(shiina.mysql, season);
            String mode = req.queryParams("mode");
            int chosen = mode != null && Validation.isNumeric(mode) && LazerRelease.isCheatMode(mode) ? Integer.parseInt(mode)
                    : modes.isEmpty() ? 12 : modes.get(0);
            shiina.data.put("modes", modes);
            shiina.data.put("mode", chosen);
            shiina.data.put("lines", Seasons.cheat(shiina.mysql, season, chosen));
            shiina.data.put("plays", Seasons.plays(shiina.mysql, season, chosen));
        } else {
            shiina.data.put("lines", Seasons.tilt(shiina.mysql, season));
        }
        shiina.data.put("seo", new SEOBuilder((Seasons.CHEAT.equals(kind) ? "TSG!cheat" : "TSG!tilt") + " | Season " + season.getNumber(), season.getFrom() + " - " + season.getTo()));
        return renderTemplate("seasons.html", shiina, res, req);
    }
}
