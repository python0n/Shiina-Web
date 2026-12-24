package dev.osunolimits.modules.osr;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;
import dev.osunolimits.modules.osr.ReplayAnalyzer.AnalysisResult;
import dev.osunolimits.modules.osr.ReplayAnalyzer.NoteResult;
import dev.osunolimits.utils.BanchoData;

/**
 * Aim of an osu! play against the earlier plays of the same player.
 *
 * A weak aim assist hits no better than a good player, but better than its owner. How close to
 * the centre somebody clicks depends mostly on how fast the cursor has to go and on how steady
 * their timing is that day, so what is expected is worked out from both, on their last plays.
 * Somebody who always plays with the assist is never out of line here.
 *
 * Checked on 1138 plays of 8 people: 6 were out of line (0.5%), none of them from lazer. The
 * only play with the aim assist alone, at its usual power, was.
 */
public final class AimHistory {

    private static final int LAST = 80, ENOUGH = 20, MIN_HITS = 100;
    static final double LIMIT = -3.5;
    private static final double SMALLEST_SPREAD = 0.02;
    private static final String KEY = "tsg:aim:1:";
    private static final long KEEP = 90L * 24 * 3600;

    private AimHistory() {}

    /** centre: distance from the centre in radiuses, speed: of the cursor between notes, ur: unstable rate / 100 */
    record Aim(double centre, double speed, double ur) {

        /** null when there is too little to say */
        static Aim of(AnalysisResult a) {
            double sum = 0, way = 0;
            int hits = 0, ways = 0;
            NoteResult last = null;
            for (NoteResult n : a.getNoteResults()) {
                if (n.getClickTimeMs() != 0) {
                    sum += n.getAimError() / a.getRadius();
                    hits++;
                }
                if (last != null) {
                    double ms = (n.getNoteTimeMs() - last.getNoteTimeMs()) / a.getClockRate();
                    if (ms > 0 && ms < 1000) {
                        way += Math.hypot(n.getNoteX() - last.getNoteX(), n.getNoteY() - last.getNoteY()) / ms * 40 / a.getRadius();
                        ways++;
                    }
                }
                last = n;
            }
            return hits < MIN_HITS || ways == 0 ? null : new Aim(sum / hits, way / ways, a.getUnstableRate() / 100);
        }
    }

    /** analysis: of the play itself; null when it is too short to be compared */
    public static Map<String, Object> compare(MySQL mysql, long scoreId, int userId, AnalysisResult analysis) throws Exception {
        Aim now = Aim.of(analysis);
        if (now == null) return null;
        List<Aim> before = new ArrayList<>();
        ResultSet rs = mysql.Query("SELECT s.id, s.mods, m.id AS map_id FROM scores s JOIN maps m ON m.md5 = s.map_md5 "
                + "WHERE s.userid = ? AND s.mode = 0 AND m.mode = 0 AND s.status IN (1, 2, 3) AND s.id < ? "
                + "ORDER BY s.id DESC LIMIT " + LAST, String.valueOf(userId), String.valueOf(scoreId));
        List<int[]> plays = new ArrayList<>();
        while (rs != null && rs.next()) plays.add(new int[]{rs.getInt("id"), rs.getInt("mods"), rs.getInt("map_id")});
        for (int[] play : plays) {
            Aim aim = saved(mysql, play[0], play[1], play[2]);
            if (aim != null) before.add(aim);
        }
        return compare(now, before);
    }

    static Map<String, Object> compare(Aim now, List<Aim> before) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("count", before.size());
        out.put("now", Math.round(now.centre() * 100));
        if (before.size() < ENOUGH) {
            out.put("verdict", "few");
            return out;
        }
        // centre = b0 + b1 * speed + b2 * ur, least squares
        double[][] m = new double[3][4];
        double fastest = 0;
        for (Aim a : before) {
            double[] x = {1, a.speed(), a.ur()};
            for (int i = 0; i < 3; i++) {
                for (int j = 0; j < 3; j++) m[i][j] += x[i] * x[j];
                m[i][3] += x[i] * a.centre();
            }
            fastest = Math.max(fastest, a.speed());
        }
        for (int i = 1; i < 3; i++) m[i][i] += 0.001 * before.size(); // so that plays all alike do not blow it up
        for (int i = 0; i < 3; i++) {
            double pivot = m[i][i];
            for (int j = 0; j < 4; j++) m[i][j] /= pivot;
            for (int k = 0; k < 3; k++) {
                if (k == i) continue;
                double f = m[k][i];
                for (int j = 0; j < 4; j++) m[k][j] -= f * m[i][j];
            }
        }
        double sum = 0;
        for (Aim a : before) {
            double off = a.centre() - (m[0][3] + m[1][3] * a.speed() + m[2][3] * a.ur());
            sum += off * off;
        }
        double spread = Math.max(SMALLEST_SPREAD, Math.sqrt(sum / (before.size() - 3)));
        // nothing is known about maps faster than any before, so they count as the fastest one
        double usual = m[0][3] + m[1][3] * Math.min(now.speed(), fastest) + m[2][3] * now.ur();
        double off = (now.centre() - usual) / spread;
        out.put("usual", Math.round(usual * 100));
        out.put("off", Math.round(off * 10) / 10.0);
        out.put("verdict", off < LIMIT ? "suspicious" : "ok");
        return out;
    }

    /** Worked out once and kept in Redis: a replay takes about 30 ms. */
    private static Aim saved(MySQL mysql, int id, int mods, int mapId) {
        String known = App.jedisPool.get(KEY + id);
        if (known != null) {
            String[] v = known.split(" ");
            return v.length < 3 ? null
                    : new Aim(Double.parseDouble(v[0]), Double.parseDouble(v[1]), Double.parseDouble(v[2]));
        }
        Path replay = Path.of(BanchoData.replays() + id + ".osr"), map = Path.of(BanchoData.beatmaps() + mapId + ".osu");
        if (!Files.isReadable(replay) || !Files.isReadable(map)) return null;
        Aim aim = null;
        try (LazerSpeed lazer = new LazerSpeed(LazerSpeed.of(mysql, id), LazerInfo.of(mysql, id))) {
            var osr = OsrParser.parse(Files.readAllBytes(replay), true, 0);
            aim = Aim.of(ReplayAnalyzer.analyze(osr, OsuFileParser.parse(map.toString()), 0, mods));
        } catch (Exception e) {
            // a broken replay is just not compared with
        }
        App.jedisPool.setex(KEY + id, KEEP, aim == null ? "-" : aim.centre() + " " + aim.speed() + " " + aim.ur());
        return aim;
    }
}
