package dev.osunolimits.modules.videos;

import java.io.IOException;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * The service which turns replays into videos. It runs next to the website and is shared with
 * the Discord bot: the same queue, the same settings of a player and the same skins.
 * Without RENDER_KEY in the configuration there are no videos on the website.
 */
public class Recorder {

    /** What went wrong, for the player. In English, translated through msg.* keys. */
    public static class RecorderException extends Exception {
        public RecorderException(String message) {
            super(message);
        }
    }

    public static final int MAX_REPLAY = 20 * 1024 * 1024;
    /** nginx lets through 64 MB, bigger skins can be added in the bot. */
    public static final int MAX_SKIN = 60 * 1024 * 1024;

    private static final Gson GSON = new Gson();
    private static final MediaType JSON = MediaType.get("application/json");
    private static final MediaType BYTES = MediaType.get("application/octet-stream");
    private static final OkHttpClient HTTP = App.sharedClient.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build();

    private static JsonObject options;

    private Recorder() {
    }

    private static String setting(String name, String other) {
        String value = App.env.get(name);
        return value == null || value.isBlank() ? other : value.trim();
    }

    public static boolean available() {
        return !setting("RENDER_KEY", "").isEmpty();
    }

    /** Ids of videos have only these characters, anything else is not ours. */
    public static boolean isId(String id) {
        return id != null && id.matches("[A-Za-z0-9]{8,24}");
    }

    public static boolean isSkin(String id) {
        return id != null && id.matches("[0-9a-f]{10}");
    }

    public static String person(int userId) {
        return "u" + userId;
    }

    /** "the queue is full" as a sentence. */
    static String sentence(String text) {
        String trimmed = text == null ? "" : text.trim();
        if (trimmed.isEmpty()) {
            return "Something went wrong.";
        }
        String start = trimmed.substring(0, 1).toUpperCase() + trimmed.substring(1);
        return start.endsWith(".") ? start : start + ".";
    }

    private static JsonElement call(String method, String path, Map<String, String> query, RequestBody body) throws RecorderException {
        if (!available()) {
            throw new RecorderException("Recording videos is turned off.");
        }
        HttpUrl.Builder url = HttpUrl.get(setting("RENDER_URL", "http://127.0.0.1:8127") + path).newBuilder();
        query.forEach(url::addQueryParameter);
        Request request = new Request.Builder().url(url.build()).header("X-Render-Key", setting("RENDER_KEY", "")).method(method, body).build();
        try (Response response = HTTP.newCall(request).execute()) {
            JsonElement answer = GSON.fromJson(response.body().string(), JsonElement.class);
            if (response.code() == 404) {
                return null;
            }
            if (!response.isSuccessful()) {
                throw new RecorderException(sentence(answer != null && answer.isJsonObject() && answer.getAsJsonObject().has("error")
                        ? answer.getAsJsonObject().get("error").getAsString() : null));
            }
            return answer;
        } catch (IOException | JsonParseException e) {
            App.log.warn("Recorder of videos: " + e);
            throw new RecorderException("The recorder does not answer, try again later.");
        }
    }

    private static JsonObject object(JsonElement answer) {
        return answer == null ? null : answer.getAsJsonObject();
    }

    private static RequestBody json(Object body) {
        return RequestBody.create(GSON.toJson(body), JSON);
    }

    /** Every setting there is, with names in both languages. */
    public static synchronized JsonObject options() throws RecorderException {
        if (options == null) {
            options = object(call("GET", "/settings", Map.of(), null));
        }
        return options;
    }

    public static JsonObject list(Map<String, String> query) throws RecorderException {
        return object(call("GET", "/renders", query, null));
    }

    /** Null when there is no such video. */
    public static JsonObject video(String id) throws RecorderException {
        return isId(id) ? object(call("GET", "/renders/" + id, Map.of(), null)) : null;
    }

    public static void viewed(String id) {
        try {
            call("POST", "/renders/" + id + "/view", Map.of(), RequestBody.create(new byte[0], BYTES));
        } catch (RecorderException e) {
            App.log.debug("View of a video was not counted: " + e.getMessage());
        }
    }

    public static boolean show(String id, int userId, boolean everyone) throws RecorderException {
        return call("PATCH", "/renders/" + id, Map.of(), json(Map.of("user", person(userId), "public", everyone))) != null;
    }

    public static boolean delete(String id, String who) throws RecorderException {
        return call("DELETE", "/renders/" + id, Map.of("user", who), null) != null;
    }

    public static JsonObject settings(int userId) throws RecorderException {
        return object(call("GET", "/people/" + person(userId), Map.of(), null));
    }

    public static void change(int userId, Map<String, Object> changes) throws RecorderException {
        call("PATCH", "/people/" + person(userId), Map.of(), json(changes));
    }

    /** Back to the usual settings; everything of this person disappears when the account is being deleted. */
    public static void reset(int userId, boolean everything) throws RecorderException {
        call("DELETE", "/people/" + person(userId), everything ? Map.of("all", "1") : Map.of(), null);
    }

    public static JsonArray skins(int userId) throws RecorderException {
        return call("GET", "/skins", Map.of("user", person(userId)), null).getAsJsonArray();
    }

    public static JsonObject addSkin(int userId, String userName, byte[] file) throws RecorderException {
        return object(call("POST", "/skins", Map.of(), new MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("skin", "skin.osk", RequestBody.create(file, BYTES))
                .addFormDataPart("user", person(userId)).addFormDataPart("user_name", userName).build()));
    }

    public static boolean removeSkin(int userId, String id) throws RecorderException {
        return isSkin(id) && call("DELETE", "/skins/" + id, Map.of("user", person(userId)), null) != null;
    }

    /**
     * Puts a replay into the queue. When the play is on the server, the video gets its exact score
     * and, if the player wants one, the leaderboard of the map.
     *
     * @return where its page is under /videos/. When the same play has been recorded already, it is the page
     *         of that video, which asks whether to record it again.
     */
    public static String record(MySQL mysql, int userId, byte[] replay) throws Exception {
        JsonObject peek = object(call("POST", "/peek", Map.of("user", person(userId)), RequestBody.create(replay, BYTES)));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", person(userId));
        if (peek.has("nagrany") && peek.get("nagrany").isJsonObject()) {
            JsonObject recorded = peek.getAsJsonObject("nagrany");
            String id = recorded.get("id").getAsString();
            boolean mine = recorded.get("moj").getAsBoolean();
            boolean ready = "gotowe".equals(recorded.get("stan").getAsString());
            if (ready && recorded.get("ponow").getAsBoolean()) {
                return id + "?recorded=1";
            }
            if (!ready && mine) {
                return id;
            }
            if (mine) {
                data.put("replace", id);  // from before replays were kept, so it cannot be done from its page
            }
        }
        long scoreId = peek.get("id_wyniku").getAsLong();
        if (scoreId > 0) {
            JsonArray hits = peek.getAsJsonArray("trafienia");
            ResultSet rs = mysql.Query("SELECT score, mode, userid FROM scores WHERE id = ? AND map_md5 = ? AND max_combo = ? AND n300 = ? AND nmiss = ?",
                    scoreId, peek.get("md5").getAsString(), peek.get("combo").getAsInt(), hits.get(0).getAsInt(), hits.get(5).getAsInt());
            if (rs != null && rs.next()) {
                data.put("final_score", rs.getLong("score"));
                int mode = rs.getInt("mode");
                int player = rs.getInt("userid");
                if (settings(userId).getAsJsonObject("settings").get("scoreboard").getAsBoolean()) {
                    data.put("scores", leaderboard(mysql, peek.get("md5").getAsString(), mode, player));
                }
            }
        }
        JsonObject job = object(call("POST", "/renders", Map.of(), new MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("replay", "replay.osr", RequestBody.create(replay, BYTES))
                .addFormDataPart("data", GSON.toJson(data)).build()));
        return job.get("id").getAsString();
    }

    /** The same play once more, with the settings the player has now. Their old video goes away when the new one is ready. */
    public static String again(String id, int userId) throws RecorderException {
        JsonObject job = object(call("POST", "/renders/" + id + "/again", Map.of(), json(Map.of("user", person(userId)))));
        return job == null ? null : job.get("id").getAsString();
    }

    private static List<Map<String, Object>> leaderboard(MySQL mysql, String md5, int mode, int without) throws Exception {
        List<Map<String, Object>> out = new java.util.ArrayList<>();
        ResultSet rs = mysql.Query("SELECT u.name, MAX(s.score) AS score, MAX(s.max_combo) AS combo FROM scores s JOIN users u ON u.id = s.userid "
                + "WHERE s.map_md5 = ? AND s.mode = ? AND s.status IN (2, 3) AND u.priv & 1 AND u.id != ? GROUP BY u.id, u.name ORDER BY score DESC LIMIT 50",
                md5, mode, without);
        while (rs != null && rs.next()) {
            out.add(Map.of("name", rs.getString("name"), "score", rs.getLong("score"), "combo", rs.getInt("combo")));
        }
        return out;
    }
}
