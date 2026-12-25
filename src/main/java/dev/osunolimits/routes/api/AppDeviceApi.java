package dev.osunolimits.routes.api;

import java.util.Map;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.push.PushWatcher;
import dev.osunolimits.routes.api.chat.ChatApi;
import spark.Request;
import spark.Response;

/** POST /api/v1/app/device?token=... from the phone app: remember this phone, with remove=1 forget it. */
public final class AppDeviceApi extends Shiina {

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        res.type("application/json");
        res.header("Cache-Control", "no-store");
        String token = req.queryParams("token");
        if (token == null || !token.matches("[A-Za-z0-9_:\\-]{100,255}")) {
            res.status(400);
            return ChatApi.json(shiina, Map.of("error", "bad token"));
        }
        // works after logging out too: whoever has the token is that phone
        if ("1".equals(req.queryParams("remove"))) {
            PushWatcher.forget(shiina.mysql, token);
            return ChatApi.json(shiina, Map.of("ok", true));
        }
        if (!shiina.loggedIn) {
            res.status(401);
            return ChatApi.json(shiina, Map.of("error", "unauthorized"));
        }
        PushWatcher.remember(shiina.mysql, shiina.user.id, token);
        return ChatApi.json(shiina, Map.of("ok", true));
    }
}
