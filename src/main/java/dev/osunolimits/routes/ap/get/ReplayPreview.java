package dev.osunolimits.routes.ap.get;

import java.util.concurrent.TimeUnit;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import okhttp3.OkHttpClient;
import spark.Request;
import spark.Response;

/** /ap/replays/preview?id=: pp, place and ranking a sent replay would get, counted by bancho without saving it. */
public class ReplayPreview extends Shiina {

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(100, TimeUnit.SECONDS) // a long replay of lazer is judged again
            .build();

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        dev.osunolimits.routes.get.Analyzer.release(shiina);
        res.type("application/json");
        res.header("Cache-Control", "no-store");
        String id = req.queryParamOrDefault("id", "");
        if (!shiina.loggedIn || shiina.user.id != 3 || !id.matches("\\d{1,18}")) {
            res.status(403);
            return "{}";
        }
        String apiUrl = App.env.get("APIURL"), key = App.env.get("INTERNAL_API_KEY");
        if (apiUrl == null || key == null || key.isBlank()) return "{\"code\":\"config\"}";
        okhttp3.Request ask = new okhttp3.Request.Builder()
                .url(apiUrl + "/v1/preview_replay?id=" + id).header("X-Internal-Key", key).build();
        try (okhttp3.Response answer = CLIENT.newCall(ask).execute()) {
            String body = answer.body() == null ? "" : answer.body().string();
            return body.startsWith("{") ? body : "{\"code\":\"bancho\"}";
        } catch (Exception e) {
            App.log.warn("Replay preview: bancho not reachable: " + e.getMessage());
            return "{\"code\":\"bancho\"}";
        }
    }
}
