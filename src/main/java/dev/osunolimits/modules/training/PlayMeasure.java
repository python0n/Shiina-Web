package dev.osunolimits.modules.training;

import java.util.List;
import java.util.Locale;

import dev.osunolimits.modules.osr.OsuFileParser.HitObject;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;
import dev.osunolimits.modules.osr.ReplayAnalyzer;
import dev.osunolimits.modules.osr.ReplayAnalyzer.AnalysisResult;
import dev.osunolimits.modules.osr.ReplayAnalyzer.NoteResult;

/**
 * What one osu! play says about the skill of the player, kept as sums, so that many plays can be added up.
 *
 * Harder parts are always hit worse, so notes are only compared with notes alike: jumps by the speed the cursor
 * needs (circle radiuses a second), streams by their BPM. That way playing harder maps does not look like getting worse.
 *
 * A jump is a circle at least 2.5 radiuses from where the cursor was before, 120-260 ms after it. A stream note is
 * at least the seventh in a row with less than 110 ms and 2.2 radiuses between them.
 */
public final class PlayMeasure {

    /** lower ends of the groups; the last number closes the last group */
    public static final int[] JUMP_SPEED = {15, 25, 35, 45, 60};
    public static final int[] STREAM_BPM = {145, 165, 180, 200, 220, 300};

    /** sums of one group of jumps */
    static final int N = 0, MISS = 1, HIT = 2, ALONG = 3, ALONG2 = 4, SIDE = 5, SIDE2 = 6, ERR2 = 7, BAD = 8, SIZE = 9;

    public final double[][] jumps = new double[JUMP_SPEED.length - 1][SIZE];
    public final double[][] streams = new double[STREAM_BPM.length - 1][SIZE];

    private PlayMeasure() {}

    /**
     * null when the play is too short, or the analyzer did not see it the way the game did.
     * heads: a missed slider head is a miss, as in lazer without the Classic mod
     */
    public static PlayMeasure of(OsuData osu, AnalysisResult a, int mods, int gameMisses, boolean heads) {
        List<NoteResult> notes = a.getNoteResults();
        if (notes.size() < 50) return null;
        if (Math.abs(a.getAnalyzerMisses() + (heads ? a.getSliderHeadMisses() : 0) - gameMisses) > Math.max(3, 0.1 * gameMisses + 2)) return null;
        double rate = a.getClockRate(), radius = a.getRadius(), w300 = 0, mean = a.getAvgTimingError();
        for (var w : a.getHitWindows()) if ("300".equals(w.get("name"))) w300 = ((Number) w.get("ms")).doubleValue();
        float[][] pos = ReplayAnalyzer.placedPositions(osu, mods);
        List<HitObject> all = osu.getHitObjects();

        PlayMeasure out = new PlayMeasure();
        int run = 0;
        for (int i = 0, k = 0; i < all.size(); i++) {
            HitObject o = all.get(i);
            if (o.isSpinner()) { run = 0; continue; }
            NoteResult n = notes.get(k++);
            if (i == 0) continue;
            double ms = (o.getTimeMs() - all.get(i - 1).getTimeMs()) / rate;
            float[] from = pos[i - 1], to = pos[i];
            double way = Math.hypot(to[0] - from[2], to[1] - from[3]) / radius;
            run = ms < 125 && way < 2.2 ? run + 1 : 0;
            if (ms <= 0) continue;
            boolean hit = n.getClickTimeMs() != 0;
            if (!o.isSlider() && way >= 2.5 && ms >= 120 && ms <= 260) {
                add(out.jumps, group(JUMP_SPEED, way / ms * 1000), n, hit, radius, mean, w300);
            } else if (run >= 6 && ms < 110) {
                add(out.streams, group(STREAM_BPM, 15000 / ms), n, hit, radius, mean, w300);
            }
        }
        return out;
    }

    private static void add(double[][] groups, int g, NoteResult n, boolean hit, double radius, double mean, double w300) {
        if (g < 0) return;
        double[] s = groups[g];
        s[N]++;
        if (!hit) { s[MISS]++; return; }
        double err = n.getTimingError() - mean;
        s[ERR2] += err * err;
        s[HIT]++;
        if (Math.abs(n.getTimingError()) >= w300) s[BAD]++;
        double along = n.getAimAlong() / radius, side = n.getAimAcross() / radius;
        s[ALONG] += along;
        s[ALONG2] += along * along;
        s[SIDE] += side;
        s[SIDE2] += side * side;
    }

    private static int group(int[] ends, double v) {
        for (int g = 0; g + 1 < ends.length; g++) if (v >= ends[g] && v < ends[g + 1]) return g;
        return -1;
    }

    /** all groups in one line, for the database */
    public String save() {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (double[][] part : new double[][][]{jumps, streams}) {
            for (double[] s : part) {
                if (!first) sb.append(';');
                first = false;
                if (s[N] == 0) continue;
                for (int i = 0; i < SIZE; i++) {
                    if (i > 0) sb.append(' ');
                    double v = Math.rint(s[i] * 1000) / 1000;
                    sb.append(v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.3f", v));
                }
            }
        }
        return sb.toString();
    }

    public static PlayMeasure read(String saved) {
        PlayMeasure out = new PlayMeasure();
        String[] groups = saved.split(";", -1);
        if (groups.length != out.jumps.length + out.streams.length) return null;
        for (int g = 0; g < groups.length; g++) {
            if (groups[g].isEmpty()) continue;
            double[] s = g < out.jumps.length ? out.jumps[g] : out.streams[g - out.jumps.length];
            String[] v = groups[g].split(" ");
            for (int i = 0; i < SIZE; i++) s[i] = Double.parseDouble(v[i]);
        }
        return out;
    }

    public void add(PlayMeasure other) {
        for (int g = 0; g < jumps.length; g++) for (int i = 0; i < SIZE; i++) jumps[g][i] += other.jumps[g][i];
        for (int g = 0; g < streams.length; g++) for (int i = 0; i < SIZE; i++) streams[g][i] += other.streams[g][i];
    }

    public static PlayMeasure empty() {
        return new PlayMeasure();
    }
}
