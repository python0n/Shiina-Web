package dev.osunolimits.routes.videos;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.servlet.MultipartConfigElement;
import javax.servlet.http.Part;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.osunolimits.common.APIRequest;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.modules.videos.Recorder;
import dev.osunolimits.modules.videos.Recorder.RecorderException;
import dev.osunolimits.utils.Validation;
import dev.osunolimits.utils.Visibility;
import dev.osunolimits.utils.osu.PermissionHelper;
import spark.Request;
import spark.Response;

/** /videos: replays recorded as videos, by the website and by the Discord bot. */
public abstract class Videos extends Shiina {

    public static final String PATH = "/videos";
    private static final Gson GSON = new Gson();

    abstract Object show(ShiinaRequest shiina, Request req, Response res) throws Exception;

    /** Pages which change something or are about the settings of a player. */
    boolean onlyLoggedIn() {
        return false;
    }

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 97);
        if (!Recorder.available()) {
            return notFound(res, shiina);
        }
        if (onlyLoggedIn()) {
            if (!shiina.loggedIn) {
                return redirect(res, shiina, "/login?path=" + PATH);
            }
            if (Visibility.isRestricted(shiina.user.priv)) {
                return back(res, shiina, PATH, "Restricted accounts can not record videos.");
            }
        }
        try {
            return show(shiina, req, res);
        } catch (RecorderException e) {
            if ("GET".equals(req.requestMethod())) {
                shiina.data.put("error", e.getMessage());
                shiina.data.put("seo", new SEOBuilder("Videos", ""));
                return renderTemplate("videos/error.html", shiina, res, req);
            }
            return back(res, shiina, req.pathInfo().startsWith(PATH + "/s") ? PATH + "/settings" : PATH, e.getMessage());
        }
    }

    Object back(Response res, ShiinaRequest shiina, String to, String error) {
        return redirect(res, shiina, to + "?error=" + URLEncoder.encode(error, StandardCharsets.UTF_8));
    }

    static boolean staff(ShiinaRequest shiina) {
        return shiina.loggedIn && PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR);
    }

    static boolean mine(ShiinaRequest shiina, JsonObject video) {
        return shiina.loggedIn && Recorder.person(shiina.user.id).equals(video.get("kto").getAsString());
    }

    static int accountOf(JsonObject video) {
        String who = video.get("kto").getAsString();
        return who.matches("u\\d{1,9}") ? Integer.parseInt(who.substring(1)) : 0;
    }

    /** The uploaded file, null when there is none or it is too big. */
    static byte[] file(Request req, String field, int max) {
        req.raw().setAttribute("org.eclipse.jetty.multipartConfig", new MultipartConfigElement("/tmp", max, max + 65536L, 1 << 20));
        try {
            Part part = req.raw().getPart(field);
            if (part == null || part.getSize() == 0 || part.getSize() > max) {
                return null;
            }
            byte[] content = part.getInputStream().readAllBytes();
            part.delete();
            return content;
        } catch (Exception e) {
            return null;
        }
    }

    static Map<String, Object> forPage(JsonObject video) {
        Map<String, Object> out = new HashMap<>();
        JsonObject info = video.getAsJsonObject("info");
        for (JsonObject part : List.of(info, video)) {
            for (Map.Entry<String, JsonElement> e : part.entrySet()) {
                if (e.getValue().isJsonPrimitive()) {
                    var value = e.getValue().getAsJsonPrimitive();
                    out.put(e.getKey(), value.isBoolean() ? value.getAsBoolean() : value.isNumber() ? value.getAsDouble() : value.getAsString());
                }
            }
        }
        if (info.has("pp") && info.get("pp").isJsonPrimitive()) {
            try {
                out.put("pp", Double.parseDouble(info.get("pp").getAsString().replace(",", "")));
            } catch (NumberFormatException e) {
                out.remove("pp");
            }
        }
        return out;
    }

    /** The whole name of a video: stars, who, on what, with which mods and how well. */
    static String fullName(Map<String, Object> v) {
        String stars = v.get("gwiazdki") instanceof Double s ? String.format(Locale.ROOT, "[%.2f \u2605] ", s) : "";
        String accuracy = v.get("celnosc") instanceof Double a ? String.format(Locale.ROOT, " %.2f%%", a) : "";
        return stars + v.get("nick") + " | " + v.getOrDefault("artysta", "") + " - " + v.getOrDefault("tytul", "")
                + " [" + v.getOrDefault("trudnosc", "") + "] +" + v.get("mody") + accuracy;
    }

    /** What a player did, in one line, for previews of links to a video. */
    static String preview(Map<String, Object> v) {
        List<String> parts = new ArrayList<>();
        if (v.get("celnosc") instanceof Double accuracy) {
            parts.add(String.format(Locale.ROOT, "%.2f%%", accuracy));
        }
        if (v.get("combo") instanceof Double combo) {
            parts.add(combo.intValue() + "x");
        }
        if (v.get("miss") instanceof Double misses) {
            parts.add(misses == 0 ? "FC" : misses.intValue() + " miss");
        }
        if (v.get("pp") instanceof Double pp) {
            parts.add(Math.round(pp) + "pp");
        }
        if (v.get("dlugosc") instanceof Double length) {
            parts.add(String.format(Locale.ROOT, "%d:%02d", length.intValue() / 60, length.intValue() % 60));
        }
        if (v.get("mapper") instanceof String mapper) {
            parts.add("map by " + mapper);
        }
        return String.join(" | ", parts);
    }

    /** Names of players whose profiles nobody can see. Their videos are not on the list either. */
    static Set<String> hidden(MySQL mysql, List<JsonObject> videos) throws Exception {
        Set<String> names = new HashSet<>();
        for (JsonObject video : videos) {
            ResultSet rs = mysql.Query("SELECT name FROM users WHERE (name = ? OR id = ?) AND NOT priv & 1",
                    video.getAsJsonObject("info").get("nick").getAsString(), accountOf(video));
            if (rs != null && rs.next()) {
                names.add(video.get("id").getAsString());
            }
        }
        return names;
    }

    // ---------- pages ----------

    public static class ListPage extends Videos {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            boolean own = "1".equals(req.queryParams("mine")) && shiina.loggedIn;
            String page = req.queryParams("page");
            int number = page != null && Validation.isNumeric(page) && page.length() < 4 ? Math.max(1, Integer.parseInt(page)) : 1;
            String search = req.queryParams("q") == null ? "" : req.queryParams("q").trim();
            String player = req.queryParams("player") == null ? "" : req.queryParams("player").trim();

            Map<String, String> query = new LinkedHashMap<>();
            query.put("page", String.valueOf(number));
            query.put("search", search);
            query.put("player", player);
            if (own) {
                query.put("user", Recorder.person(shiina.user.id));
                query.put("all", "1");
            }
            JsonObject answer = Recorder.list(query);
            List<JsonObject> videos = new ArrayList<>();
            answer.getAsJsonArray("filmy").forEach(v -> videos.add(v.getAsJsonObject()));
            Set<String> hidden = own || staff(shiina) ? Set.of() : hidden(shiina.mysql, videos);

            shiina.data.put("videos", videos.stream().filter(v -> !hidden.contains(v.get("id").getAsString())).map(Videos::forPage).toList());
            shiina.data.put("pages", (answer.get("ile").getAsInt() + answer.get("na_strone").getAsInt() - 1) / answer.get("na_strone").getAsInt());
            shiina.data.put("page", number);
            shiina.data.put("own", own);
            shiina.data.put("q", search);
            shiina.data.put("player", player);
            shiina.data.put("error", req.queryParams("error"));
            shiina.data.put("seo", new SEOBuilder("Videos", "Replays from TSG as videos"));
            return renderTemplate("videos/list.html", shiina, res, req);
        }
    }

    public static class Page extends Videos {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            JsonObject video = Recorder.video(req.params("id"));
            if (video == null || (!mine(shiina, video) && !staff(shiina) && !hidden(shiina.mysql, List.of(video)).isEmpty())) {
                shiina.data.put("error", "This video does not exist any more.");
                shiina.data.put("seo", new SEOBuilder("Videos", ""));
                res.status(404);
                return renderTemplate("videos/error.html", shiina, res, req);
            }
            Map<String, Object> v = forPage(video);
            boolean ready = "gotowe".equals(v.get("stan"));
            if (ready && !mine(shiina, video)) {
                Recorder.viewed(video.get("id").getAsString());
            }
            ResultSet rs = shiina.mysql.Query("SELECT id FROM users WHERE name = ? AND priv & 1", String.valueOf(v.get("nick")));
            if (rs != null && rs.next()) {
                shiina.data.put("playerId", rs.getInt("id"));
            }
            rs = shiina.mysql.Query("SELECT id FROM maps WHERE md5 = ?", String.valueOf(v.get("md5")));
            if (rs != null && rs.next()) {
                shiina.data.put("mapId", rs.getInt("id"));
            }
            shiina.data.put("v", v);
            shiina.data.put("ready", ready);
            shiina.data.put("mine", mine(shiina, video));
            shiina.data.put("canDelete", mine(shiina, video) || staff(shiina));
            boolean recorded = ready && req.queryParams("recorded") != null;
            shiina.data.put("recorded", recorded);
            shiina.data.put("canRepeat", ready && shiina.loggedIn && Boolean.TRUE.equals(v.get("ponow")) && (recorded || mine(shiina, video)));
            shiina.data.put("error", req.queryParams("error"));
            SEOBuilder seo = new SEOBuilder(v.get("nick") + " - " + v.getOrDefault("tytul", "replay"),
                    v.getOrDefault("artysta", "") + " - " + v.getOrDefault("tytul", "") + " [" + v.getOrDefault("trudnosc", "") + "] +" + v.get("mody"),
                    String.valueOf(v.getOrDefault("okladka", "")));
            if (ready) {
                // the preview of the link on Discord and other sites
                seo.setTitle(fullName(v));
                seo.setDescription(preview(v));
                shiina.data.put("ogUrl", App.env.get("DOMAIN") + "/videos/" + v.get("id"));
                shiina.data.put("ogVideo", v.getOrDefault("podglad", v.get("url")));
            }
            shiina.data.put("seo", seo);
            return renderTemplate("videos/video.html", shiina, res, req);
        }
    }

    /** The state of a recording for the page which waits for it. */
    public static class Status extends Videos {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            JsonObject video = Recorder.video(req.params("id"));
            res.type("application/json");
            res.header("Cache-Control", "no-store");
            Map<String, Object> out = new HashMap<>();
            if (video == null) {
                out.put("stan", "brak");
            } else {
                for (String key : List.of("stan", "postep", "zostalo", "przed")) {
                    out.put(key, video.get(key));
                }
            }
            return raw(res, shiina, GSON.toJson(out));
        }
    }

    public static class SettingsPage extends Videos {
        @Override
        boolean onlyLoggedIn() {
            return true;
        }

        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            JsonObject card = Recorder.settings(shiina.user.id);
            JsonObject values = card.getAsJsonObject("settings");
            JsonObject options = Recorder.options();
            boolean polish = "pl".equals(shiina.data.get("lang"));
            JsonObject names = options.getAsJsonObject(polish ? "groups_pl" : "groups");

            List<Map<String, Object>> groups = new ArrayList<>();
            for (String group : names.keySet()) {
                List<Map<String, Object>> list = new ArrayList<>();
                for (Map.Entry<String, JsonElement> e : options.getAsJsonObject("options").entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    if (!group.equals(o.get("group").getAsString())) {
                        continue;
                    }
                    Map<String, Object> line = new HashMap<>();
                    String type = o.get("type").getAsString();
                    line.put("key", e.getKey());
                    line.put("name", o.get(polish ? "name_pl" : "name").getAsString());
                    line.put("type", type);
                    line.put("stdOnly", o.has("danser_only") && o.get("danser_only").getAsBoolean());
                    JsonElement value = values.get(e.getKey());
                    if ("bool".equals(type)) {
                        line.put("on", value.getAsBoolean());
                    } else if ("number".equals(type)) {
                        line.put("value", value.getAsInt());
                        line.put("min", o.getAsJsonArray("extra").get(0).getAsInt());
                        line.put("max", o.getAsJsonArray("extra").get(1).getAsInt());
                    } else {
                        line.put("value", value.getAsString());
                        Map<String, String> choices = new LinkedHashMap<>();
                        JsonObject translated = options.getAsJsonObject("values_pl");
                        o.getAsJsonArray("extra").forEach(c -> choices.put(c.getAsString(),
                                polish && translated.has(c.getAsString()) ? translated.get(c.getAsString()).getAsString() : c.getAsString()));
                        line.put("choices", choices);
                    }
                    list.add(line);
                }
                groups.add(Map.of("name", names.get(group).getAsString(), "options", list));
            }
            List<Map<String, Object>> skins = new ArrayList<>();
            Recorder.skins(shiina.user.id).forEach(s -> {
                JsonObject o = s.getAsJsonObject();
                Map<String, Object> skin = new HashMap<>();
                skin.put("id", o.get("id").getAsString());
                skin.put("name", o.get("nazwa").getAsString());
                skin.put("from", o.has("od") ? o.get("od").getAsString() : "");
                skin.put("game", o.has("gra") && o.get("gra").getAsBoolean());
                skin.put("mine", Recorder.person(shiina.user.id).equals(o.get("kto").getAsString()));
                skins.add(skin);
            });
            shiina.data.put("groups", groups);
            shiina.data.put("skins", skins);
            shiina.data.put("skin", values.get("skin").getAsString());
            shiina.data.put("fromGame", card.has("game") && !card.get("game").isJsonNull());
            shiina.data.put("saved", req.queryParams("saved") != null);
            shiina.data.put("error", req.queryParams("error"));
            shiina.data.put("seo", new SEOBuilder("Videos", ""));
            return renderTemplate("videos/settings.html", shiina, res, req);
        }
    }

    // ---------- changes ----------

    abstract static class Change extends Videos {
        @Override
        boolean onlyLoggedIn() {
            return true;
        }
    }

    public static class Upload extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            byte[] replay = file(req, "replay", Recorder.MAX_REPLAY);
            if (replay == null) {
                return back(res, shiina, PATH, "File is empty.");
            }
            return redirect(res, shiina, PATH + "/" + Recorder.record(shiina.mysql, shiina.user.id, replay));
        }
    }

    /** A play from its own page, without downloading and sending the replay. */
    public static class FromScore extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            String id = req.params("id");
            if (id == null || !Validation.isNumeric(id) || id.length() > 18) {
                return notFound(res, shiina);
            }
            ResultSet rs = shiina.mysql.Query("SELECT userid FROM scores WHERE id = ?", Long.parseLong(id));
            if (rs == null || !rs.next() || !Visibility.canSee(shiina, rs.getInt("userid"))) {
                return notFound(res, shiina);
            }
            byte[] replay;
            try (var answer = App.sharedClient.newCall(APIRequest.build("/v1/get_replay?id=" + id)).execute()) {
                if (!answer.isSuccessful()) {
                    return back(res, shiina, PATH, "There is no replay of this score.");
                }
                replay = answer.body().bytes();
            }
            return redirect(res, shiina, PATH + "/" + Recorder.record(shiina.mysql, shiina.user.id, replay));
        }
    }

    public static class Again extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            String id = req.params("id");
            JsonObject video = Recorder.video(id);
            if (video == null || (!mine(shiina, video) && !staff(shiina) && !hidden(shiina.mysql, List.of(video)).isEmpty())) {
                return notFound(res, shiina);
            }
            try {
                return redirect(res, shiina, PATH + "/" + Recorder.again(id, shiina.user.id));
            } catch (RecorderException e) {
                return back(res, shiina, PATH + "/" + id, e.getMessage());
            }
        }
    }

    public static class Save extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            Map<String, Object> changes = new HashMap<>();
            for (Map.Entry<String, JsonElement> e : Recorder.options().getAsJsonObject("options").entrySet()) {
                String sent = req.queryParams(e.getKey());
                switch (e.getValue().getAsJsonObject().get("type").getAsString()) {
                    case "bool" -> changes.put(e.getKey(), sent != null);
                    case "number" -> {
                        if (sent != null && sent.matches("\\d{1,4}")) {
                            changes.put(e.getKey(), Integer.parseInt(sent));
                        }
                    }
                    default -> {
                        if (sent != null) {
                            changes.put(e.getKey(), sent);
                        }
                    }
                }
            }
            if (req.queryParams("skin") != null) {
                changes.put("skin", req.queryParams("skin"));
            }
            Recorder.change(shiina.user.id, changes);
            return redirect(res, shiina, PATH + "/settings?saved=1");
        }
    }

    public static class Reset extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            Recorder.reset(shiina.user.id, false);
            return redirect(res, shiina, PATH + "/settings?saved=1");
        }
    }

    public static class AddSkin extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            byte[] skin = file(req, "skin", Recorder.MAX_SKIN);
            if (skin == null) {
                return back(res, shiina, PATH + "/settings", "The skin is empty or bigger than 60 MB. Bigger ones can be added in the Discord bot.");
            }
            JsonObject added = Recorder.addSkin(shiina.user.id, shiina.user.name, skin);
            Recorder.change(shiina.user.id, Map.of("skin", added.get("id").getAsString()));
            return redirect(res, shiina, PATH + "/settings?saved=1");
        }
    }

    public static class RemoveSkin extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            Recorder.removeSkin(shiina.user.id, req.queryParams("id"));
            return redirect(res, shiina, PATH + "/settings?saved=1");
        }
    }

    public static class Show extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            String id = req.params("id");
            if (!Recorder.isId(id) || !Recorder.show(id, shiina.user.id, "1".equals(req.queryParams("public")))) {
                return notFound(res, shiina);
            }
            return redirect(res, shiina, PATH + "/" + id);
        }
    }

    public static class Delete extends Change {
        @Override
        Object show(ShiinaRequest shiina, Request req, Response res) throws Exception {
            String id = req.params("id");
            if (!Recorder.isId(id) || !Recorder.delete(id, staff(shiina) ? "admin" : Recorder.person(shiina.user.id))) {
                return notFound(res, shiina);
            }
            return redirect(res, shiina, PATH + "?mine=1");
        }
    }
}
