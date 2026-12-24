package dev.osunolimits.modules.cron;

import java.io.File;
import java.nio.file.Files;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;
import dev.osunolimits.modules.cron.engine.RunnableCronTask;
import dev.osunolimits.modules.osr.AnticheatChecks;
import dev.osunolimits.modules.osr.CatchAnalyzer;
import dev.osunolimits.modules.osr.ManiaAnalyzer;
import dev.osunolimits.modules.osr.OsrParser;
import dev.osunolimits.modules.osr.OsuFileParser;
import dev.osunolimits.modules.osr.ReplayAnalyzer;
import dev.osunolimits.modules.osr.TaikoAnalyzer;
import dev.osunolimits.routes.api.chat.NotificationsApi;
import redis.clients.jedis.params.SetParams;

/**
 * Runs the analyzer's anticheat checks on every new score with a replay, once a minute.
 *
 * A score where any check comes out suspicious goes to ac_reports (source "replay"), the list the
 * staff review in /ap/anticheat, and the staff get a notification and a line on the security
 * channel at most once per player per hour. Only hints: nobody is restricted automatically.
 * On the first run it starts from the newest score, so old scores are not checked in bulk.
 */
public class ReplayAnticheatTask extends RunnableCronTask {

    private static final String LAST_KEY = "tsg:replay_ac:last_score";
    private static final String ALERT_KEY = "tsg:replay_ac:alert:";
    private static final int PER_RUN = 40;
    private static final Gson GSON = new Gson();

    private final String replays = dev.osunolimits.utils.BanchoData.replays();
    private final String beatmaps = dev.osunolimits.utils.BanchoData.beatmaps();

    @Override
    public String getName() {
        return "ReplayAnticheatTask";
    }

    @Override
    public void run() {
        try (MySQL mysql = Database.getConnection()) {
            String saved = App.jedisPool.get(LAST_KEY);
            long last;
            if (saved == null) {
                ResultSet max = mysql.Query("SELECT COALESCE(MAX(id), 0) AS id FROM scores");
                last = max != null && max.next() ? max.getLong("id") : 0;
                App.jedisPool.set(LAST_KEY, String.valueOf(last));
                return;
            }
            last = Long.parseLong(saved);
            // the replay is written right after the score, so leave the newest half minute for the next run
            ResultSet rs = mysql.Query(
                    "SELECT s.id, s.userid, s.mode, s.mods, s.map_md5, s.nmiss, s.n300, s.n100, s.n50, s.ngeki, s.nkatu, "
                    + "m.id AS map_id, m.artist, m.title, m.version, u.name "
                    + "FROM scores s JOIN maps m ON m.md5 = s.map_md5 JOIN users u ON u.id = s.userid "
                    // status 4: played in lazer with mods that do not count, some of them change the map itself
                    + "WHERE s.id > ? AND s.status <> 4 AND s.play_time < NOW() - INTERVAL 30 SECOND ORDER BY s.id LIMIT " + PER_RUN,
                    String.valueOf(last));
            List<Map<String, Object>> scores = new ArrayList<>();
            while (rs != null && rs.next()) {
                Map<String, Object> s = new HashMap<>();
                s.put("id", rs.getLong("id"));
                s.put("userid", rs.getInt("userid"));
                s.put("mode", rs.getInt("mode"));
                s.put("mods", rs.getInt("mods"));
                s.put("md5", rs.getString("map_md5"));
                s.put("mapId", rs.getInt("map_id"));
                s.put("map", rs.getString("artist") + " - " + rs.getString("title") + " [" + rs.getString("version") + "]");
                s.put("name", rs.getString("name"));
                Map<String, Integer> game = new HashMap<>();
                for (String c : new String[]{"n300", "n100", "n50", "nmiss", "ngeki", "nkatu"}) game.put(c, rs.getInt(c));
                s.put("game", game);
                scores.add(s);
            }
            for (Map<String, Object> s : scores) {
                long id = (Long) s.get("id");
                try (var speed = new dev.osunolimits.modules.osr.LazerSpeed(
                        dev.osunolimits.modules.osr.LazerSpeed.of(mysql, id),
                        dev.osunolimits.modules.osr.LazerInfo.of(mysql, id))) {
                    check(mysql, s);
                } catch (Exception e) {
                    logger.warn("Replay checks failed for score {}: {}", id, e.getMessage());
                }
                App.jedisPool.set(LAST_KEY, String.valueOf(id));
            }
        } catch (Exception e) {
            logger.error("Replay anticheat task failed", e);
        }
    }

    @SuppressWarnings("unchecked")
    private void check(MySQL mysql, Map<String, Object> s) throws Exception {
        long id = (Long) s.get("id");
        int mode = baseMode((Integer) s.get("mode"));
        if (mode < 0) return;
        File osrFile = new File(replays + id + ".osr");
        File osuFile = new File(beatmaps + s.get("mapId") + ".osu");
        if (!osrFile.exists() || !osuFile.exists()) return;
        int mods = (Integer) s.get("mods");
        Map<String, Integer> game = (Map<String, Integer>) s.get("game");
        var osr = OsrParser.parse(Files.readAllBytes(osrFile.toPath()), true, mode);
        var osu = OsuFileParser.parse(osuFile.getAbsolutePath());
        // the analyzer only handles maps made for the mode (catch also takes osu! maps)
        if (osu.getMode() != mode && !(mode == 2 && osu.getMode() == 0)) return;
        int nmiss = game.get("nmiss");
        var analysis = switch (mode) {
            case 1 -> TaikoAnalyzer.analyze(osr, osu, nmiss, mods);
            case 2 -> CatchAnalyzer.analyze(osr, osu, nmiss, mods);
            case 3 -> ManiaAnalyzer.analyze(osr, osu, nmiss, mods);
            default -> ReplayAnalyzer.analyze(osr, osu, nmiss, mods);
        };
        var info = dev.osunolimits.modules.osr.LazerInfo.of(mysql, id);
        Map<String, Object> checks = AnticheatChecks.run(osr, osu, mods, analysis, mode, game,
                info);
        if (mode == 0 && (mods & (128 | 8192)) == 0 && info != null) {
            var own = dev.osunolimits.modules.osr.AimHistory.compare(mysql, id, (Integer) s.get("userid"), analysis);
            if (own != null) checks.put("aimOwn", own);
        }
        if (mode == 0) checks.put("similar", similar(mysql, id, (String) s.get("md5"), osu, osr.getFrames(), mods, 15));
        List<Map<String, Object>> reasons = AnticheatChecks.suspiciousReasons(checks);
        if (reasons.isEmpty()) return;
        String what = AnticheatChecks.reasonsText(reasons);

        int userId = (Integer) s.get("userid");
        mysql.Exec("INSERT INTO ac_reports (user_id, source, flags, score_id, map_md5, detail) VALUES (?, 'replay', NULL, ?, ?, ?)",
                userId, String.valueOf(id), (String) s.get("md5"), what.length() > 500 ? what.substring(0, 500) : what);
        logger.info("Replay of score {} by {} looks suspicious: {}", id, s.get("name"), what);

        String once = App.jedisPool.set(ALERT_KEY + userId, "1", SetParams.setParams().nx().ex(3600));
        if (once == null) return;
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", s.get("name"));
        data.put("map", s.get("map"));
        data.put("what", what);
        // the site builds the list of reasons in the reader's language from these (notif.ac.*)
        data.put("reasons", reasons);
        int staffBits = dev.osunolimits.utils.osu.PermissionHelper.Privileges.ADMINISTRATOR.getValue()
                | dev.osunolimits.utils.osu.PermissionHelper.Privileges.DEVELOPER.getValue();
        ResultSet staff = mysql.Query("SELECT id FROM users WHERE (priv & ?) <> 0", String.valueOf(staffBits));
        List<Integer> ids = new ArrayList<>();
        while (staff != null && staff.next()) ids.add(staff.getInt("id"));
        for (int staffId : ids) NotificationsApi.add(mysql, staffId, "replay_ac", data, "/analyzer/" + id);
        Map<String, Object> discord = new LinkedHashMap<>();
        // the bot's line for "lastfm_flags" reads "<player>: <what> (can be a false alarm, check the replays)"
        discord.put("action", "lastfm_flags");
        discord.put("user_id", userId);
        discord.put("name", s.get("name"));
        discord.put("what", "suspicious replay, score " + id + ": " + what);
        App.jedisPool.publish("ex:security", GSON.toJson(discord));
    }

    /**
     * Compares an osu! replay with up to {@code limit} other replays on the same map (the best
     * scores first, Relax and Autopilot included). Returns {"list": [...closest first], "verdict",
     * and for the closest one "other", "player", "median"}; verdict "suspicious" when one looks
     * copied, "few" when there was nothing to compare with.
     */
    public static Map<String, Object> similar(MySQL mysql, long scoreId, String md5,
                                              dev.osunolimits.modules.osr.OsuFileParser.OsuData osu,
                                              List<dev.osunolimits.modules.osr.OsrParser.ReplayFrame> frames,
                                              int mods, int limit) throws Exception {
        String replays = dev.osunolimits.utils.BanchoData.replays();
        ResultSet rs = mysql.Query("SELECT s.id, s.mods, u.name FROM scores s JOIN users u ON u.id = s.userid "
                + "WHERE s.map_md5 = ? AND s.id <> ? AND s.mode IN (0, 4, 8) ORDER BY s.score DESC LIMIT " + Math.max(1, Math.min(limit, 30)),
                md5, String.valueOf(scoreId));
        List<Map<String, Object>> list = new ArrayList<>();
        while (rs != null && rs.next()) {
            long other = rs.getLong("id");
            File f = new File(replays + other + ".osr");
            if (!f.exists()) continue;
            try {
                var b = OsrParser.parse(Files.readAllBytes(f.toPath()), true);
                var r = dev.osunolimits.modules.osr.ReplaySimilarity.compare(osu, frames, mods, b.getFrames(), rs.getInt("mods"));
                if (r == null) continue;
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", other);
                m.put("player", rs.getString("name"));
                m.put("median", r.median());
                m.put("close", r.closeShare());
                m.put("copied", r.looksCopied());
                list.add(m);
            } catch (Exception ignored) {
                // a broken replay of someone else is not this score's problem
            }
        }
        list.sort((x, y) -> Double.compare((Double) x.get("median"), (Double) y.get("median")));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("list", list);
        out.put("count", list.size());
        if (list.isEmpty()) {
            out.put("verdict", "few");
        } else {
            Map<String, Object> best = list.get(0);
            out.put("other", best.get("id"));
            out.put("player", best.get("player"));
            out.put("median", best.get("median"));
            out.put("verdict", Boolean.TRUE.equals(best.get("copied")) ? "suspicious" : "ok");
        }
        return out;
    }

    /** Relax scores are modes 4-6 and Autopilot 8 in bancho.py; the replay is the same as in the normal mode. */
    static int baseMode(int mode) {
        if (mode >= 0 && mode <= 3) return mode;
        if (mode >= 4 && mode <= 6) return mode - 4;
        if (mode == 8) return 0;
        return -1;
    }
}
