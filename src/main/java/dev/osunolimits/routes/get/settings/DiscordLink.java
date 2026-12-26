package dev.osunolimits.routes.get.settings;

import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.utils.Visibility;
import spark.Request;
import spark.Response;

/**
 * /settings/discord/link/:code - the page behind the button of the Discord bot. The code
 * says which Discord account asked for it, being logged in here says who the player is,
 * so nobody has to confirm the link by hand. The bot takes the answer from Redis.
 */
public class DiscordLink extends Shiina {

    /** Written by the bot for 15 minutes: {"id": "<discord id>", "name": "<username>", "shown": "<display name>"}. */
    static final String CODE_KEY = "discord:link:";
    /** Finished links for the bot. A list, so nothing is lost when the bot is just restarting. */
    static final String DONE_LIST = "discord:linked";
    static final String DONE_CHANNEL = "ex:discord_link";

    private static final Gson GSON = new Gson();

    private final boolean confirm;

    public DiscordLink(boolean confirm) {
        this.confirm = confirm;
    }

    /** Codes have only letters and digits, anything else is not ours. */
    public static boolean isCode(String code) {
        return code != null && code.matches("[A-Za-z0-9]{20,64}");
    }

    /** The Discord account behind a code, or null when the entry is missing or broken. */
    public static JsonObject parse(String entry) {
        if (entry == null) {
            return null;
        }
        try {
            JsonObject who = GSON.fromJson(entry, JsonObject.class);
            boolean good = who != null && who.has("id") && who.has("name") && who.get("id").getAsString().matches("\\d{15,22}");
            return good ? who : null;
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException e) {
            return null;
        }
    }

    public static String answer(JsonObject who, int userId, String name) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("discord_id", who.get("id").getAsString());
        out.put("discord_name", who.get("name").getAsString());
        out.put("user_id", userId);
        out.put("name", name);
        return GSON.toJson(out);
    }

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 0);
        res.header("Cache-Control", "no-store");
        res.header("Referrer-Policy", "no-referrer");

        String code = req.params("code");
        if (!isCode(code)) {
            return show(shiina, res, req, "old");
        }
        if (!shiina.loggedIn) {
            return redirect(res, shiina, "/login?path=/settings/discord/link/" + code);
        }
        if (Visibility.isRestricted(shiina.user.priv)) {
            return redirect(res, shiina, "/settings?error=Restricted accounts cannot change their profile");
        }

        JsonObject who = parse(App.jedisPool.get(CODE_KEY + code));
        if (who == null) {
            return show(shiina, res, req, "old");
        }
        shiina.data.put("discordName", who.get("name").getAsString());
        shiina.data.put("discordShown", who.has("shown") ? who.get("shown").getAsString() : who.get("name").getAsString());
        shiina.data.put("code", code);
        if (!confirm) {
            return show(shiina, res, req, "ask");
        }
        // one code, one link, also when the button is pressed twice
        if (App.jedisPool.del(CODE_KEY + code) != 1) {
            return show(shiina, res, req, "old");
        }
        App.jedisPool.rpush(DONE_LIST, answer(who, shiina.user.id, shiina.user.name));
        App.jedisPool.expire(DONE_LIST, 7 * 86400);
        App.jedisPool.publish(DONE_CHANNEL, "1");
        return show(shiina, res, req, "done");
    }

    private Object show(ShiinaRequest shiina, Response res, Request req, String step) {
        shiina.data.put("step", step);
        shiina.data.put("seo", new SEOBuilder("Discord", String.valueOf(App.customization.get("homeDescription"))));
        return renderTemplate("discord_link.html", shiina, res, req);
    }
}
