package dev.osunolimits.utils;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

import com.google.gson.Gson;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import lombok.Data;
import okhttp3.OkHttpClient;
import okhttp3.Request;

/** Tags players give to maps, the same ones as in TSG Lazer. The list of tags comes from the lazer gateway. */
public final class MapTags {

    private static final long KEPT_MS = TimeUnit.HOURS.toMillis(1), RETRY_MS = TimeUnit.MINUTES.toMillis(1);
    private static final OkHttpClient CLIENT = new OkHttpClient.Builder().callTimeout(3, TimeUnit.SECONDS).build();

    private static volatile Map<Integer, Tag> tags = Map.of();
    private static volatile long nextFetch = 0;

    private MapTags() {}

    /** The fields have getters, templates see nothing else. */
    @Data
    public static class Tag {
        private int id;
        private Integer ruleset_id;
        private String name;
        private String description;
    }

    private static class Answer {
        List<Tag> tags;
    }

    /** Every tag by its id, empty when the gateway never answered. */
    public static Map<Integer, Tag> all() {
        long now = System.currentTimeMillis();
        if (now < nextFetch) {
            return tags;
        }
        nextFetch = now + RETRY_MS; // others do not wait for the same answer
        String base = App.env.get("LAZER_URL");
        if (base == null || base.isBlank()) {
            base = "https://lazer.taksiegra.ovh";
        }
        try (var answer = CLIENT.newCall(new Request.Builder().url(base + "/api/v2/tags").build()).execute()) {
            Map<Integer, Tag> found = new TreeMap<>();
            for (Tag tag : new Gson().fromJson(answer.body().string(), Answer.class).tags) {
                found.put(tag.id, tag);
            }
            tags = found;
            nextFetch = now + KEPT_MS;
        } catch (Exception e) {
            App.log.warn("No list of map tags: " + e.getMessage());
        }
        return tags;
    }

    /** Whether the viewer may tag a map: like in the game, only somebody who passed it. */
    public static boolean canTag(ShiinaRequest shiina, int mapId) throws Exception {
        if (!shiina.loggedIn || Visibility.isRestricted(shiina.user.priv)) {
            return false;
        }
        try (ResultSet rs = shiina.mysql.Query("SELECT 1 FROM `scores` s JOIN `maps` m ON m.`md5` = s.`map_md5` "
                + "JOIN `users` u ON u.`id` = s.`userid` WHERE m.`id` = ? AND s.`userid` = ? AND s.`status` > 0 "
                + "AND u.`silence_end` < UNIX_TIMESTAMP() LIMIT 1", mapId, shiina.user.id)) {
            return rs.next();
        }
    }

    /** Tags of a map with their votes, most votes first. */
    public static List<Map<String, Object>> of(ShiinaRequest shiina, int mapId) throws Exception {
        List<Map<String, Object>> found = new ArrayList<>();
        Map<Integer, Tag> known = all();
        int viewer = shiina.loggedIn ? shiina.user.id : 0;
        ResultSet rs = shiina.mysql.Query("SELECT t.`tag_id`, COUNT(*) AS votes, SUM(t.`userid` = ?) AS own "
                + "FROM `lazer_map_tags` t JOIN `users` u ON u.`id` = t.`userid` WHERE t.`map_id` = ? AND u.`priv` & 1 "
                + "GROUP BY t.`tag_id` ORDER BY votes DESC, t.`tag_id`", viewer, mapId);
        while (rs != null && rs.next()) {
            Tag tag = known.get(rs.getInt("tag_id"));
            if (tag == null) {
                continue;
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("id", tag.id);
            entry.put("name", tag.name);
            entry.put("description", tag.description);
            entry.put("votes", rs.getInt("votes"));
            entry.put("own", rs.getInt("own") > 0);
            found.add(entry);
        }
        return found;
    }

    /** Tags for a mode that the viewer has not given yet, grouped by the part of the name before the slash. */
    public static Map<String, List<Tag>> left(int mode, List<Map<String, Object>> given) {
        Map<String, List<Tag>> groups = new LinkedHashMap<>();
        for (Tag tag : all().values()) {
            boolean own = given.stream().anyMatch(g -> g.get("id").equals(tag.id) && (boolean) g.get("own"));
            if (own || (tag.ruleset_id != null && tag.ruleset_id != mode)) {
                continue;
            }
            groups.computeIfAbsent(tag.name.split("/")[0], k -> new ArrayList<>()).add(tag);
        }
        return groups;
    }
}
