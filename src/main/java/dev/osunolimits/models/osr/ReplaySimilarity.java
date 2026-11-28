package dev.osunolimits.modules.osr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import dev.osunolimits.modules.osr.OsrParser.ReplayFrame;
import dev.osunolimits.modules.osr.OsuFileParser.HitObject;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;

/**
 * How close the cursors of two osu! replays on the same map are.
 *
 * Both cursors are sampled every 8 ms of song time between the first and the last object (Hard Rock
 * flips the playfield, so a replay with HR is flipped back when only one of the two has it), and
 * the median distance is taken, also with one replay moved up to 48 ms earlier or later, keeping the
 * smallest. Two players on the same map stay around 15-30 px apart even on easy maps (they aim at
 * the same notes, but every hand moves differently); a copied replay, even with some noise added
 * or moved in time, stays within a few pixels nearly all the time.
 */
public final class ReplaySimilarity {

    public static final int STEP_MS = 8;
    private static final int MAX_SHIFT_MS = 48;
    /** median distance under this many osu! pixels counts as a copy (two players: 15 px and more) */
    public static final double COPY_MEDIAN_PX = 8.0;

    private ReplaySimilarity() {}

    /** Result: median distance in osu! pixels, share of samples under 3 px (0-100), the time shift used. */
    public record Result(double median, double closeShare, int shiftMs, int samples) {
        public boolean looksCopied() {
            return samples >= 200 && median < COPY_MEDIAN_PX;
        }
    }

    /** null when the map has too few objects or a replay has no usable frames. */
    public static Result compare(OsuData osu, List<ReplayFrame> a, int modsA, List<ReplayFrame> b, int modsB) {
        List<HitObject> objs = osu.getHitObjects();
        if (objs.size() < 2) return null;
        double from = objs.get(0).getTimeMs();
        double to = objs.get(objs.size() - 1).getTimeMs();
        double[][] pa = cursor(a), pb = cursor(b);
        if (pa == null || pb == null) return null;
        boolean flip = ((modsA ^ modsB) & 16) != 0;
        int n = (int) ((to - from) / STEP_MS);
        if (n < 10) return null;
        double[] ax = new double[n], ay = new double[n];
        for (int i = 0; i < n; i++) {
            double t = from + i * STEP_MS;
            ax[i] = interp(pa, 1, t);
            ay[i] = interp(pa, 2, t);
        }
        Result best = null;
        double[] d = new double[n];
        for (int shift = -MAX_SHIFT_MS; shift <= MAX_SHIFT_MS; shift += STEP_MS) {
            int close = 0;
            for (int i = 0; i < n; i++) {
                double t = from + i * STEP_MS + shift;
                double bx = interp(pb, 1, t), by = interp(pb, 2, t);
                if (flip) by = 384 - by;
                d[i] = Math.hypot(ax[i] - bx, ay[i] - by);
                if (d[i] < 3) close++;
            }
            double[] s = Arrays.copyOf(d, n);
            Arrays.sort(s);
            Result r = new Result(round1(s[n / 2]), round1(100.0 * close / n), shift, n);
            if (best == null || r.median() < best.median()) best = r;
        }
        return best;
    }

    /** time, x, y sorted by time, one frame per time; null without frames */
    private static double[][] cursor(List<ReplayFrame> frames) {
        List<double[]> list = new ArrayList<>();
        for (ReplayFrame f : frames) {
            if (f.getY() < -400) continue; // the skip / seed frames
            list.add(new double[]{f.getTimeMs(), f.getX(), f.getY()});
        }
        if (list.size() < 10) return null;
        list.sort((p, q) -> Double.compare(p[0], q[0]));
        List<double[]> out = new ArrayList<>();
        for (double[] p : list) {
            if (!out.isEmpty() && out.get(out.size() - 1)[0] == p[0]) out.set(out.size() - 1, p);
            else out.add(p);
        }
        return out.toArray(new double[0][]);
    }

    private static double interp(double[][] p, int k, double t) {
        int lo = 0, hi = p.length - 1;
        if (t <= p[0][0]) return p[0][k];
        if (t >= p[hi][0]) return p[hi][k];
        while (hi - lo > 1) {
            int mid = (lo + hi) >>> 1;
            if (p[mid][0] <= t) lo = mid; else hi = mid;
        }
        double u = (t - p[lo][0]) / (p[hi][0] - p[lo][0]);
        return p[lo][k] + (p[hi][k] - p[lo][k]) * u;
    }

    private static double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
