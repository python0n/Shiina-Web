package dev.osunolimits.routes.api.get;

import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;

import dev.osunolimits.api.BanchoStats;
import dev.osunolimits.api.UserStatusQuery;
import dev.osunolimits.api.BanchoStats.PlayerCountResponse;
import dev.osunolimits.models.UserStatus;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.utils.Validation;
import dev.osunolimits.utils.Visibility;
import spark.Request;
import spark.Response;

/** GET /api/v1/live?user=ID - what a player does right now, or without it how many players are online. */
public class LiveStatus extends Shiina {

    private static final Gson GSON = new Gson();

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        res.type("application/json");
        res.header("Cache-Control", "no-store");
        Map<String, Object> answer = new LinkedHashMap<>();
        String user = req.queryParams("user");
        if (user == null) {
            PlayerCountResponse count = new BanchoStats().getPlayerCount();
            if (count != null) {
                answer.put("online", count.getOnline());
            }
        } else if (Validation.isNumeric(user) && user.length() < 10 && Visibility.canSee(shiina, Integer.parseInt(user))) {
            UserStatus status = new UserStatusQuery().getUserStatus(Integer.parseInt(user));
            if (status != null && status.getPlayer_status() != null) {
                answer.put("online", status.getPlayer_status().isOnline());
                answer.put("text", text(shiina, status));
            }
        }
        return raw(res, shiina, GSON.toJson(answer));
    }

    /** "Playing Artist - Title [Difficulty]", empty for somebody who is not here. */
    public static String text(ShiinaRequest shiina, UserStatus status) {
        if (status == null || status.getPlayer_status() == null || !status.getPlayer_status().isOnline() || status.getPlayer_status().getStatus() == null) {
            return "";
        }
        int action = status.getPlayer_status().getStatus().getAction();
        // numbers of actions from the stable client
        String key = switch (action) {
            case 0 -> "profile.idle";
            case 2, 9, 12 -> "profile.playing";
            case 3 -> "profile.editing";
            case 4 -> "profile.modding";
            case 5, 11 -> "profile.lobby";
            case 6 -> "profile.watching";
            case 8 -> "profile.testing";
            default -> "profile.online";
        };
        String words = ((Map<?, ?>) shiina.data.get("t")).get(key).toString();
        String map = status.getPlayer_status().getStatus().getInfo_text();
        boolean about = action != 0 && !"profile.online".equals(key) && !"profile.lobby".equals(key) && map != null && !map.isBlank();
        return about ? words + " " + map.trim() : words.replaceAll(":$", "");
    }
}
