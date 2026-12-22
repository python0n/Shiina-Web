package dev.osunolimits.routes.get;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.utils.LazerRelease;
import dev.osunolimits.utils.osu.LazerMods;
import dev.osunolimits.utils.osu.OsuConverter;
import spark.Request;
import spark.Response;

/**
 * TSG!cheat: plays with the cheat mods of the TSG lazer client. They have rankings of their own
 * (modes 12 and 16 in bancho, the second one together with the relax mod) and are nowhere else on the site.
 */
public class CheatMode extends Shiina {

    private static final int PAGE_SIZE = 50;
    private static final int CHEAT = 12, CHEAT_RELAX = 16;

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 97);
        if (!LazerRelease.visible(shiina)) return notFound(res, shiina);

        boolean relax = "1".equals(req.queryParams("relax"));
        int mode = relax ? CHEAT_RELAX : CHEAT;
        String pageParam = req.queryParamOrDefault("page", "1");
        int page = pageParam.matches("[1-9]\\d{0,4}") ? Integer.parseInt(pageParam) : 1;
        String user = req.params("id");

        if (user != null) {
            if (!user.matches("\\d{1,9}")) return notFound(res, shiina);
            Map<String, Object> player = player(shiina, Integer.parseInt(user), mode);
            if (player == null) return notFound(res, shiina);
            shiina.data.put("player", player);
            shiina.data.put("best", plays(shiina, mode, Integer.parseInt(user), true, PAGE_SIZE));
            shiina.data.put("recent", plays(shiina, mode, Integer.parseInt(user), false, 10));
        } else {
            List<Map<String, Object>> ranking = ranking(shiina, mode, page);
            boolean hasNextPage = ranking.size() > PAGE_SIZE;
            if (hasNextPage) ranking.remove(PAGE_SIZE);
            shiina.data.put("ranking", ranking);
            shiina.data.put("hasNextPage", hasNextPage);
            shiina.data.put("offset", (page - 1) * PAGE_SIZE);
            shiina.data.put("best", plays(shiina, mode, 0, true, 10));
            shiina.data.put("recent", plays(shiina, mode, 0, false, 10));
        }
        shiina.data.put("released", LazerRelease.isPublic());
        shiina.data.put("relax", relax);
        shiina.data.put("page", page);
        shiina.data.put("seo", new SEOBuilder("TSG!cheat", App.customization.get("homeDescription").toString()));
        return renderTemplate("cheat.html", shiina, res, req);
    }

    private static List<Map<String, Object>> ranking(ShiinaRequest shiina, int mode, int page) throws Exception {
        List<Map<String, Object>> rows = new ArrayList<>();
        ResultSet rs = shiina.mysql.Query(
                "SELECT u.id, u.name, u.country, c.tag, s.pp, s.acc, s.plays FROM stats s "
                + "JOIN users u ON u.id = s.id LEFT JOIN clans c ON c.id = u.clan_id "
                + "WHERE s.mode = ? AND s.pp > 0 AND u.priv & 1 ORDER BY s.pp DESC, u.id LIMIT ? OFFSET ?",
                mode, PAGE_SIZE + 1, (page - 1) * PAGE_SIZE);
        while (rs != null && rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getInt("id"));
            row.put("name", rs.getString("name"));
            row.put("country", rs.getString("country"));
            row.put("clan", rs.getString("tag") == null ? "" : rs.getString("tag"));
            row.put("pp", rs.getInt("pp"));
            row.put("acc", String.format(java.util.Locale.ROOT, "%.2f", rs.getDouble("acc")));
            row.put("plays", rs.getInt("plays"));
            rows.add(row);
        }
        return rows;
    }

    private static Map<String, Object> player(ShiinaRequest shiina, int id, int mode) throws Exception {
        ResultSet rs = shiina.mysql.Query(
                "SELECT u.name, u.country, COALESCE(s.pp, 0) AS pp, COALESCE(s.acc, 0) AS acc, COALESCE(s.plays, 0) AS plays, "
                + "COALESCE(s.playtime, 0) AS playtime, (SELECT COUNT(*) + 1 FROM stats o JOIN users ou ON ou.id = o.id "
                + "WHERE o.mode = ? AND ou.priv & 1 AND o.pp > COALESCE(s.pp, 0)) AS place "
                + "FROM users u LEFT JOIN stats s ON s.id = u.id AND s.mode = ? WHERE u.id = ? AND u.priv & 1",
                mode, mode, id);
        if (rs == null || !rs.next()) return null;
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", id);
        row.put("name", rs.getString("name"));
        row.put("country", rs.getString("country"));
        row.put("pp", rs.getInt("pp"));
        row.put("acc", String.format(java.util.Locale.ROOT, "%.2f", rs.getDouble("acc")));
        row.put("plays", rs.getInt("plays"));
        row.put("hours", rs.getInt("playtime") / 3600);
        row.put("place", rs.getInt("pp") > 0 ? rs.getInt("place") : 0);
        return row;
    }

    /** userId: 0 for everybody. best: the best play of a player on a map, otherwise the newest ones. */
    private static List<Map<String, Object>> plays(ShiinaRequest shiina, int mode, int userId, boolean best, int limit)
            throws Exception {
        List<Object> params = new ArrayList<>(List.of(mode));
        if (userId > 0) params.add(userId);
        params.add(limit);
        ResultSet rs = shiina.mysql.Query(
                "SELECT s.id, s.pp, s.acc, s.grade, s.nmiss, s.max_combo, s.mods, s.play_time, u.id AS user_id, u.name, "
                + "m.id AS map_id, m.set_id, m.artist, m.title, m.version, JSON_EXTRACT(l.data, '$.mods') AS lazer_mods "
                + "FROM scores s JOIN users u ON u.id = s.userid JOIN maps m ON m.md5 = s.map_md5 "
                + "LEFT JOIN lazer_scores l ON l.score_id = s.id WHERE s.mode = ? AND u.priv & 1 "
                + (userId > 0 ? "AND s.userid = ? " : "") + (best ? "AND s.status = 2 ORDER BY s.pp DESC" : "AND s.status > 0 ORDER BY s.id DESC")
                + ", s.id DESC LIMIT ?", params.toArray());
        List<Map<String, Object>> rows = new ArrayList<>();
        while (rs != null && rs.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", rs.getLong("id"));
            row.put("pp", Math.round(rs.getDouble("pp")));
            row.put("acc", String.format(java.util.Locale.ROOT, "%.2f", rs.getDouble("acc")));
            row.put("grade", rs.getString("grade"));
            row.put("misses", rs.getInt("nmiss"));
            row.put("combo", rs.getInt("max_combo"));
            row.put("userId", rs.getInt("user_id"));
            row.put("name", rs.getString("name"));
            row.put("mapId", rs.getInt("map_id"));
            row.put("setId", rs.getInt("set_id"));
            row.put("map", rs.getString("artist") + " - " + rs.getString("title"));
            row.put("version", rs.getString("version"));
            row.put("time", rs.getString("play_time"));
            List<String> mods = LazerMods.labels(rs.getString("lazer_mods"));
            row.put("mods", mods.isEmpty() ? List.of(OsuConverter.convertMods(rs.getInt("mods"))) : mods);
            rows.add(row);
        }
        return rows;
    }
}
