package dev.osunolimits.routes.api.get;

import java.util.concurrent.TimeUnit;

import dev.osunolimits.common.APIRequest;
import dev.osunolimits.main.App;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.MySQLRoute;
import dev.osunolimits.utils.LazerRelease;
import dev.osunolimits.utils.Validation;
import dev.osunolimits.utils.Visibility;
import okhttp3.OkHttpClient;
import spark.Request;
import spark.Response;

/** The pp of a player on each day of the last year: {"start": "2026-01-31", "pp": [...]}, counted by bancho. */
public class GetPpHistory extends MySQLRoute {

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build();

    @Override
    public Object handle(Request req, Response res) throws Exception {
        // TSG!cheat can be hidden, so these modes need to know who is asking
        ShiinaRequest shiina = LazerRelease.isCheatMode(req.queryParams("mode")) ? new ShiinaRoute().handle(req, res) : getRequest();
        ShiinaAPIHandler shiinaAPIHandler = new ShiinaAPIHandler();
        if (LazerRelease.mode(shiina, req.queryParams("mode")) == null) {
            shiinaAPIHandler.addRequiredParameter("mode", "int", "missing or invalid");
        }
        if (req.queryParams("id") == null || !Validation.isNumeric(req.queryParams("id"))) {
            shiinaAPIHandler.addRequiredParameter("id", "int", "missing");
        }
        if (shiinaAPIHandler.hasIssues()) {
            return shiinaAPIHandler.renderIssues(shiina, res);
        }

        int id = Integer.parseInt(req.queryParams("id")), mode = Integer.parseInt(req.queryParams("mode"));
        // restricted players are hidden from everyone but themselves and the staff
        if (!Visibility.canSee(shiina, id)) {
            return notFound(res, shiina);
        }
        PpHistory history = new PpHistory();
        try (var answer = CLIENT.newCall(APIRequest.build("/v1/get_player_pp_history?id=" + id + "&mode=" + mode)).execute()) {
            if (answer.isSuccessful()) {
                history = new com.google.gson.Gson().fromJson(answer.body().string(), PpHistory.class);
            }
        } catch (Exception e) {
            App.log.error("Failed to get pp history", e);
        }
        return shiinaAPIHandler.renderJSON(history, shiina, res);
    }

    /** as bancho sends it */
    public static class PpHistory {
        public String start;
        public int[] pp = {};
    }
}
