package dev.osunolimits.routes.get;

import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import com.google.gson.Gson;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.utils.osu.OsuConverter;
import dev.osunolimits.utils.osu.PermissionHelper;
import spark.Request;
import spark.Response;

/**
 * /wrapped/:year and /wrapped/:year/u/:id - the year summary of a player ("TSG Wrapped"),
 * one mode at a time (vanilla 0-3, RX 4-6, AP 8). Everything is read from the bancho tables,
 * the dates are counted in Europe/Warsaw (the database keeps UTC).
 */
public class Wrapped extends Shiina {

    /** First year with data (the server started in December 2025, so 2025 is not offered). */
    public static final int FIRST_YEAR = 2026;
    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");
    private static final DateTimeFormatter SQL_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final int[] MODES = { 0, 1, 2, 3, 4, 5, 6, 8 };
    private static final long CACHE_SECONDS = 600;

    private static final Gson gson = new Gson(); // html-safe by default (<, >, &, = and ' escaped)

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);

        String yearParam = req.params("year");
        if (yearParam == null) {
            return redirect(res, shiina, "/wrapped/" + latestYear());
        }
        int year;
        try {
            year = Integer.parseInt(yearParam);
        } catch (NumberFormatException e) {
            return notFound(res, shiina);
        }
        if (year < FIRST_YEAR || year > latestYear()) {
            return notFound(res, shiina);
        }

        @SuppressWarnings("unchecked")
        Map<String, String> t = (Map<String, String>) shiina.data.get("t");
        Map<String, String> wt = new HashMap<>();
        if (t != null) {
            for (Map.Entry<String, String> e : t.entrySet()) {
                if (e.getKey().startsWith("wrapped.")) wt.put(e.getKey().substring(8), e.getValue());
            }
        }
        shiina.data.put("wrappedT", gson.toJson(wt));
        shiina.data.put("wrappedYear", year);
        String title = (t != null && t.get("wrapped.title") != null ? t.get("wrapped.title") : "TSG Wrapped") + " " + year;
        shiina.data.put("seo", new SEOBuilder(title, t != null && t.get("wrapped.subtitle") != null ? t.get("wrapped.subtitle") : ""));

        // who: /wrapped/2026/u/<id or name>, otherwise the logged in player
        Integer userId = null;
        String idParam = req.params("id");
        if (idParam != null) {
            if (idParam.matches("\\d{1,10}")) {
                userId = Integer.parseInt(idParam);
            } else {
                String raw = java.net.URLDecoder.decode(idParam, "UTF-8");
                if (raw.startsWith("@")) raw = raw.substring(1);
                ResultSet nameRs = shiina.mysql.Query("SELECT id FROM users WHERE safe_name = ?", raw.toLowerCase().replace(" ", "_"));
                if (nameRs != null && nameRs.next()) userId = nameRs.getInt("id");
            }
            if (userId == null) return notFound(res, shiina);
        } else if (shiina.loggedIn && shiina.user != null) {
            userId = shiina.user.id;
        }

        if (userId == null) {
            shiina.data.put("wrappedState", "login");
            shiina.data.put("wrappedJson", "null");
            return renderTemplate("wrapped.html", shiina, res, req);
        }
        if (userId <= 1) return notFound(res, shiina); // bot

        ResultSet uRs = shiina.mysql.Query("SELECT id, name, country, priv FROM users WHERE id = ?", userId);
        if (uRs == null || !uRs.next()) return notFound(res, shiina);
        String name = uRs.getString("name");
        String country = uRs.getString("country");
        int priv = uRs.getInt("priv");
        boolean self = shiina.user != null && shiina.user.id != null && shiina.user.id.intValue() == userId.intValue();
        EnumSet<PermissionHelper.Privileges> privs = PermissionHelper.Privileges.fromInt(priv);
        if (!privs.contains(PermissionHelper.Privileges.UNRESTRICTED)) {
            boolean staff = shiina.user != null && PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR);
            if (!self && !staff) return notFound(res, shiina);
        }

        String[] range = utcRange(year);

        // modes the player has plays in this year
        LinkedHashMap<Integer, Integer> modePlays = new LinkedHashMap<>();
        ResultSet mRs = shiina.mysql.Query(
                "SELECT mode, COUNT(*) AS c FROM scores WHERE userid = ? AND play_time >= ? AND play_time < ? GROUP BY mode",
                userId, range[0], range[1]);
        while (mRs != null && mRs.next()) modePlays.put(mRs.getInt("mode"), mRs.getInt("c"));

        Integer mode = null;
        if (OsuConverter.checkForValidMode(req.queryParams("mode"))) {
            mode = Integer.parseInt(req.queryParams("mode"));
        }
        if (mode == null || !modePlays.containsKey(mode)) {
            int best = -1, bestPlays = -1;
            for (int m : MODES) {
                Integer c = modePlays.get(m);
                if (c != null && c > bestPlays) { best = m; bestPlays = c; }
            }
            mode = best;
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("year", year);
        out.put("self", self);
        Map<String, Object> user = new LinkedHashMap<>();
        user.put("id", userId);
        user.put("name", name);
        user.put("country", country == null ? "xx" : country.toLowerCase());
        out.put("user", user);
        List<Map<String, Object>> modes = new ArrayList<>();
        for (int m : MODES) {
            if (!modePlays.containsKey(m)) continue;
            Map<String, Object> mm = new LinkedHashMap<>();
            mm.put("mode", m);
            mm.put("plays", modePlays.get(m));
            modes.add(mm);
        }
        out.put("modes", modes);

        if (mode < 0) {
            out.put("mode", null);
            shiina.data.put("wrappedState", "empty");
            shiina.data.put("wrappedJson", gson.toJson(out));
            return renderTemplate("wrapped.html", shiina, res, req);
        }
        out.put("mode", mode);

        String cacheKey = "shiina:wrapped:" + year + ":" + userId + ":" + mode;
        String cached = App.appCache.get(cacheKey);
        Map<String, Object> stats;
        if (cached != null) {
            @SuppressWarnings("unchecked")
            Map<String, Object> c = gson.fromJson(cached, Map.class);
            stats = c;
        } else {
            stats = collect(shiina, userId, mode, range);
            App.appCache.set(cacheKey, gson.toJson(stats), CACHE_SECONDS);
        }
        out.put("stats", stats);

        shiina.data.put("wrappedState", "ok");
        shiina.data.put("wrappedJson", gson.toJson(out));
        return renderTemplate("wrapped.html", shiina, res, req);
    }

    private static int latestYear() {
        int now = ZonedDateTime.now(ZONE).getYear();
        return Math.max(FIRST_YEAR, now);
    }

    /** [start, end) of the year in Warsaw time, written as UTC datetimes for the database. */
    private static String[] utcRange(int year) {
        String a = ZonedDateTime.of(year, 1, 1, 0, 0, 0, 0, ZONE).withZoneSameInstant(ZoneOffset.UTC).format(SQL_DT);
        String b = ZonedDateTime.of(year + 1, 1, 1, 0, 0, 0, 0, ZONE).withZoneSameInstant(ZoneOffset.UTC).format(SQL_DT);
        return new String[] { a, b };
    }

    private static LocalDateTime toLocal(String utc) {
        return LocalDateTime.parse(utc, SQL_DT).atZone(ZoneOffset.UTC).withZoneSameInstant(ZONE).toLocalDateTime();
    }

    private static Map<String, Object> mapInfo(ResultSet rs) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("mapId", rs.getInt("map_id"));
        m.put("setId", rs.getInt("set_id"));
        m.put("artist", rs.getString("artist"));
        m.put("title", rs.getString("title"));
        m.put("version", rs.getString("version"));
        m.put("creator", rs.getString("creator"));
        return m;
    }

    private Map<String, Object> collect(ShiinaRequest shiina, int userId, int mode, String[] range) throws Exception {
        Map<String, Object> s = new LinkedHashMap<>();
        String from = range[0], to = range[1];

        // totals
        ResultSet rs = shiina.mysql.Query(
                "SELECT COUNT(*) AS plays, SUM(status > 0) AS passes, COUNT(DISTINCT map_md5) AS maps, "
                        + "SUM(CASE WHEN time_elapsed > 0 AND time_elapsed < 3600000 THEN time_elapsed ELSE 0 END) AS ms, "
                        + "SUM(n300 + n100 + n50 + (CASE WHEN mode = 3 THEN ngeki + nkatu ELSE 0 END)) AS hits "
                        + "FROM scores WHERE userid = ? AND mode = ? AND play_time >= ? AND play_time < ?",
                userId, mode, from, to);
        int plays = 0;
        if (rs != null && rs.next()) {
            plays = rs.getInt("plays");
            s.put("plays", plays);
            s.put("passes", rs.getInt("passes"));
            s.put("maps", rs.getInt("maps"));
            s.put("timeMs", rs.getLong("ms"));
            s.put("hits", rs.getLong("hits"));
        }

        // records and accuracy (passed plays only)
        rs = shiina.mysql.Query(
                "SELECT AVG(acc) AS acc, MAX(score) AS score, MAX(max_combo) AS combo, MAX(pp) AS pp "
                        + "FROM scores WHERE userid = ? AND mode = ? AND status > 0 AND play_time >= ? AND play_time < ?",
                userId, mode, from, to);
        if (rs != null && rs.next()) {
            s.put("avgAcc", rs.getDouble("acc"));
            s.put("maxScore", rs.getLong("score"));
            s.put("maxCombo", rs.getInt("combo"));
            s.put("maxPp", Math.round(rs.getDouble("pp")));
        }

        // grades of passed plays
        Map<String, Integer> grades = new LinkedHashMap<>();
        rs = shiina.mysql.Query(
                "SELECT grade, COUNT(*) AS c FROM scores WHERE userid = ? AND mode = ? AND status > 0 AND play_time >= ? AND play_time < ? GROUP BY grade",
                userId, mode, from, to);
        while (rs != null && rs.next()) grades.put(rs.getString("grade"), rs.getInt("c"));
        s.put("grades", grades);

        // time of plays: months, hours, weekdays, days in a row (Warsaw time)
        int[] months = new int[12];
        int[] hours = new int[24];
        int[] weekdays = new int[7];
        Map<LocalDate, Integer> perDay = new HashMap<>();
        String firstUtc = null;
        rs = shiina.mysql.Query(
                "SELECT DATE_FORMAT(play_time, '%Y-%m-%d %H:%i:%s') AS t FROM scores WHERE userid = ? AND mode = ? AND play_time >= ? AND play_time < ?",
                userId, mode, from, to);
        while (rs != null && rs.next()) {
            String raw = rs.getString("t");
            if (raw == null) continue;
            if (firstUtc == null || raw.compareTo(firstUtc) < 0) firstUtc = raw;
            LocalDateTime lt = toLocal(raw);
            months[lt.getMonthValue() - 1]++;
            hours[lt.getHour()]++;
            weekdays[lt.getDayOfWeek().getValue() - 1]++;
            perDay.merge(lt.toLocalDate(), 1, Integer::sum);
        }
        s.put("months", months);
        s.put("hours", hours);
        s.put("weekdays", weekdays);
        s.put("activeDays", perDay.size());
        int bestStreak = 0, cur = 0;
        LocalDate prev = null, streakEnd = null, bestEnd = null;
        for (LocalDate d : new TreeSet<>(perDay.keySet())) {
            cur = (prev != null && prev.plusDays(1).equals(d)) ? cur + 1 : 1;
            streakEnd = d;
            if (cur > bestStreak) { bestStreak = cur; bestEnd = streakEnd; }
            prev = d;
        }
        s.put("streak", bestStreak);
        if (bestEnd != null) {
            s.put("streakFrom", bestEnd.minusDays(bestStreak - 1).toString());
            s.put("streakTo", bestEnd.toString());
        }
        LocalDate busiest = null;
        int busiestPlays = 0;
        for (Map.Entry<LocalDate, Integer> e : perDay.entrySet()) {
            if (e.getValue() > busiestPlays || (e.getValue() == busiestPlays && busiest != null && e.getKey().isBefore(busiest))) {
                busiest = e.getKey();
                busiestPlays = e.getValue();
            }
        }
        if (busiest != null) {
            s.put("busiestDay", busiest.toString());
            s.put("busiestPlays", busiestPlays);
        }

        // first play of the year
        if (firstUtc != null) {
            rs = shiina.mysql.Query(
                    "SELECT m.id AS map_id, m.set_id, m.artist, m.title, m.version, m.creator FROM scores s "
                            + "JOIN maps m ON m.md5 = s.map_md5 WHERE s.userid = ? AND s.mode = ? AND s.play_time = ? ORDER BY s.id LIMIT 1",
                    userId, mode, firstUtc);
            if (rs != null && rs.next()) {
                Map<String, Object> f = mapInfo(rs);
                f.put("date", toLocal(firstUtc).toLocalDate().toString());
                s.put("firstPlay", f);
            }
        }

        // most played maps
        List<Map<String, Object>> most = new ArrayList<>();
        rs = shiina.mysql.Query(
                "SELECT m.id AS map_id, m.set_id, m.artist, m.title, m.version, m.creator, x.c FROM "
                        + "(SELECT map_md5, COUNT(*) AS c FROM scores WHERE userid = ? AND mode = ? AND play_time >= ? AND play_time < ? "
                        + "GROUP BY map_md5 ORDER BY c DESC LIMIT 5) x JOIN maps m ON m.md5 = x.map_md5 ORDER BY x.c DESC",
                userId, mode, from, to);
        while (rs != null && rs.next()) {
            Map<String, Object> m = mapInfo(rs);
            m.put("plays", rs.getInt("c"));
            most.add(m);
        }
        s.put("mostPlayed", most);

        // favourite mappers (by plays)
        List<Map<String, Object>> mappers = new ArrayList<>();
        rs = shiina.mysql.Query(
                "SELECT m.creator, COUNT(*) AS c, COUNT(DISTINCT m.set_id) AS sets FROM scores s JOIN maps m ON m.md5 = s.map_md5 "
                        + "WHERE s.userid = ? AND s.mode = ? AND s.play_time >= ? AND s.play_time < ? "
                        + "GROUP BY m.creator ORDER BY c DESC LIMIT 10",
                userId, mode, from, to);
        while (rs != null && rs.next()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", rs.getString("creator"));
            m.put("plays", rs.getInt("c"));
            m.put("sets", rs.getInt("sets"));
            mappers.add(m);
        }
        s.put("mappers", mappers);

        // mods
        Map<String, Integer> modCount = new LinkedHashMap<>();
        int noMod = 0;
        rs = shiina.mysql.Query(
                "SELECT mods, COUNT(*) AS c FROM scores WHERE userid = ? AND mode = ? AND play_time >= ? AND play_time < ? GROUP BY mods",
                userId, mode, from, to);
        while (rs != null && rs.next()) {
            int c = rs.getInt("c");
            List<String> list = modList(rs.getInt("mods"), mode);
            if (list.isEmpty()) noMod += c;
            for (String acr : list) modCount.merge(acr, c, Integer::sum);
        }
        List<Map<String, Object>> mods = new ArrayList<>();
        modCount.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(6).forEach(e -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("acr", e.getKey());
            m.put("plays", e.getValue());
            mods.add(m);
        });
        s.put("mods", mods);
        s.put("noModPlays", noMod);

        // top plays of the year (best per map, by pp)
        List<Map<String, Object>> top = new ArrayList<>();
        rs = shiina.mysql.Query(
                "SELECT s.id AS score_id, s.pp, s.acc, s.grade, s.mods, s.max_combo, m.id AS map_id, m.set_id, m.artist, m.title, m.version, m.creator "
                        + "FROM scores s JOIN maps m ON m.md5 = s.map_md5 "
                        + "WHERE s.userid = ? AND s.mode = ? AND s.status = 2 AND s.play_time >= ? AND s.play_time < ? "
                        + "ORDER BY s.pp DESC LIMIT 20",
                userId, mode, from, to);
        while (rs != null && rs.next()) {
            Map<String, Object> m = mapInfo(rs);
            m.put("scoreId", rs.getLong("score_id"));
            m.put("pp", Math.round(rs.getDouble("pp")));
            m.put("acc", rs.getDouble("acc"));
            m.put("grade", rs.getString("grade"));
            m.put("mods", String.join("", modList(rs.getInt("mods"), -1)));
            top.add(m);
        }
        s.put("topPlays", top);

        // where the player stands among everyone who played this mode this year
        List<Integer> counts = new ArrayList<>();
        rs = shiina.mysql.Query(
                "SELECT COUNT(*) AS c FROM scores s JOIN users u ON u.id = s.userid "
                        + "WHERE s.mode = ? AND s.play_time >= ? AND s.play_time < ? AND (u.priv & 1) = 1 AND u.id > 1 GROUP BY s.userid",
                mode, from, to);
        long serverPlays = 0;
        while (rs != null && rs.next()) {
            counts.add(rs.getInt("c"));
            serverPlays += rs.getInt("c");
        }
        int above = 0;
        for (int c : counts) if (c > plays) above++;
        int players = Math.max(counts.size(), 1);
        s.put("playRank", above + 1);
        s.put("players", counts.size());
        s.put("topPercent", Math.max(0.01, Math.ceil((above + 1) * 10000.0 / players) / 100.0));
        s.put("serverPlays", serverPlays);

        // now: pp, rank and replay views from stats
        rs = shiina.mysql.Query("SELECT pp, replay_views FROM stats WHERE id = ? AND mode = ?", userId, mode);
        if (rs != null && rs.next()) {
            int pp = rs.getInt("pp");
            s.put("ppNow", pp);
            s.put("replayViews", rs.getInt("replay_views"));
            if (pp > 0) {
                ResultSet r2 = shiina.mysql.Query(
                        "SELECT COUNT(*) AS c FROM stats st JOIN users u ON u.id = st.id WHERE st.mode = ? AND st.pp > ? AND (u.priv & 1) = 1 AND u.id > 1",
                        mode, pp);
                if (r2 != null && r2.next()) s.put("rankNow", r2.getInt("c") + 1);
            }
        }

        // medals (same rule as the profile: this mode's medals plus the ones for every mode)
        String prefix = OsuConverter.convertModeBackNoRx(String.valueOf(mode)).toLowerCase() + "%";
        rs = shiina.mysql.Query(
                "SELECT COUNT(*) AS c FROM user_achievements ua JOIN achievements a ON a.id = ua.achid "
                        + "WHERE ua.userid = ? AND (a.file LIKE ? OR a.file LIKE 'all%')",
                userId, prefix);
        if (rs != null && rs.next()) s.put("medals", rs.getInt("c"));

        return s;
    }

    private static final String[][] MOD_BITS = {
            { "1", "NF" }, { "2", "EZ" }, { "4", "TD" }, { "8", "HD" }, { "16", "HR" }, { "32", "SD" }, { "64", "DT" },
            { "128", "RX" }, { "256", "HT" }, { "512", "NC" }, { "1024", "FL" }, { "4096", "SO" }, { "8192", "AP" },
            { "16384", "PF" }, { "1048576", "FI" }, { "2097152", "RD" }, { "8388608", "TP" },
            { "32768", "4K" }, { "65536", "5K" }, { "131072", "6K" }, { "262144", "7K" }, { "524288", "8K" },
            { "16777216", "9K" }, { "33554432", "CP" }, { "67108864", "1K" }, { "134217728", "3K" }, { "268435456", "2K" },
            { "536870912", "V2" }, { "1073741824", "MR" } };

    /** Mod acronyms of a score; NC hides DT and PF hides SD like in the game. In RX/AP modes RX/AP itself is left out. */
    static List<String> modList(int mods, int mode) {
        List<String> out = new ArrayList<>();
        for (String[] b : MOD_BITS) {
            int bit = Integer.parseInt(b[0]);
            if ((mods & bit) == 0) continue;
            String acr = b[1];
            if (acr.equals("DT") && (mods & 512) != 0) continue;
            if (acr.equals("SD") && (mods & 16384) != 0) continue;
            if (acr.equals("RX") && mode >= 4 && mode <= 6) continue;
            if (acr.equals("AP") && mode == 8) continue;
            out.add(acr);
        }
        return out;
    }
}
