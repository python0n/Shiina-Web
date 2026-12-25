package dev.osunolimits.modules.osr;

import java.util.List;

import dev.osunolimits.modules.osr.OsrParser.ReplayFrame;
import dev.osunolimits.modules.osr.OsuFileParser.HitObject;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;

/**
 * Judges an osu! replay by the rules of lazer with the Classic mod, which follow stable: a note
 * waits until the one before it is done, a click too early (within 400 ms) is a miss, and a slider
 * is worth as much as the share of its head, ticks, repeats and end that was hit.
 */
final class LazerClassicJudge {

    /** the click that hit each object (index of the object in the map), null for a miss or a spinner */
    final ReplayFrame[] hitBy;
    int n300, n100, n50, misses;

    private static final double MISS_WINDOW = 400, TAIL_LENIENCY = 36, FOLLOW = 2.4;

    private final List<HitObject> all;
    private final OsuData osu;
    private final List<ReplayFrame> frames;
    private final float[][] pos;
    private final double radius, w300, w100, w50;
    private final boolean hardRock, relax;
    private final int[] result;        // circles: -1 while open; spinners always 300
    private final boolean[] headDone, headHit;
    private final double[] headAt;     // when the head was judged
    private final int[] headKey;       // the first key pressed on it, 0 when none

    LazerClassicJudge(OsuData osu, int mods, List<ReplayFrame> frames, float[][] pos, double radius, double od) {
        this.osu = osu;
        this.frames = frames;
        this.pos = pos;
        this.radius = radius;
        all = osu.getHitObjects();
        hardRock = (mods & ReplayAnalyzer.MOD_HARDROCK) != 0;
        relax = (mods & ReplayAnalyzer.MOD_RELAX) != 0;
        w300 = Math.floor(80 - 6 * od) - 0.5;
        w100 = Math.floor(140 - 8 * od) - 0.5;
        w50 = Math.floor(200 - 10 * od) - 0.5;
        int n = all.size();
        hitBy = new ReplayFrame[n];
        result = new int[n];
        headDone = new boolean[n];
        headHit = new boolean[n];
        headAt = new double[n];
        headKey = new int[n];
        for (int i = 0; i < n; i++) result[i] = all.get(i).isSpinner() ? 300 : -1;

        int first = 0, held = 0;
        for (ReplayFrame f : frames) {
            int keys = keys(f);
            int pressed = keys & ~held;
            held = keys;
            double t = f.getTimeMs();
            for (int i = first; i < n && all.get(i).getTimeMs() + w50 < t; i++) expire(i);
            while (first < n && done(first, t)) first++;
            for (int button = 1; button <= 2; button++) {
                if ((pressed & button) != 0) click(f, first, button);
            }
        }
        for (int i = 0; i < n; i++) {
            expire(i);
            int r = all.get(i).isSlider() ? slider(i) : result[i];
            if (r == 300) n300++; else if (r == 100) n100++; else if (r == 50) n50++; else misses++;
        }
    }

    private static int keys(ReplayFrame f) {
        return ((f.getKeys() & 5) != 0 ? 1 : 0) | ((f.getKeys() & 10) != 0 ? 2 : 0);
    }

    /** nobody hit it in time */
    private void expire(int i) {
        HitObject o = all.get(i);
        if (o.isSpinner()) return;
        if (o.isSlider()) {
            if (!headDone[i]) { headDone[i] = true; headAt[i] = o.getTimeMs() + w50; }
        } else if (result[i] < 0) {
            result[i] = 0;
        }
    }

    private boolean done(int i, double t) {
        HitObject o = all.get(i);
        if (o.isSpinner()) return t >= o.getEndTimeMs();
        if (o.isSlider()) return headDone[i] && t >= Math.max(headAt[i], o.getEndTimeMs());
        return result[i] >= 0;
    }

    private void click(ReplayFrame f, int first, int button) {
        double t = f.getTimeMs();
        for (int i = first; i < all.size() && all.get(i).getTimeMs() - t <= 1800; i++) {
            HitObject o = all.get(i);
            if (o.isSpinner() || done(i, t) || Math.hypot(f.getX() - pos[i][0], f.getY() - pos[i][1]) > radius) continue;
            // the first note under the cursor takes the click, whatever comes of it
            if (headKey[i] == 0) headKey[i] = button;
            if (o.isSlider() && headDone[i]) return;
            if (i > 0 && all.get(i - 1).getStackHeight() > 0 && !done(i - 1, t)) return;
            double error = Math.abs(t - o.getTimeMs());
            if (error >= MISS_WINDOW) return;
            for (int before = first; before < i; before++) {
                if (!done(before, t) && all.get(before).getEndTimeMs() + 3 < o.getTimeMs()) return;
            }
            boolean hit = error <= w50;
            if (hit) hitBy[i] = f;
            if (o.isSlider()) {
                headDone[i] = true;
                headHit[i] = hit;
                headAt[i] = t;
            } else {
                result[i] = !hit ? 0 : error <= w300 ? 300 : error <= w100 ? 100 : 50;
            }
            return;
        }
    }

    // ---- sliders ----

    private int slider(int i) {
        HitObject o = all.get(i);
        if (o.getPath() == null) return headHit[i] ? 300 : 0;
        List<double[]> parts = CatchBeatmap.sliderEvents(osu, o);
        parts.removeIf(e -> e[2] != 1 && e[2] != 2 && e[2] != 4);
        double start = o.getTimeMs(), end = parts.get(parts.size() - 1)[0];
        int hits = headHit[i] ? 1 : 0, part = 0;

        int lo = 0, hi = frames.size() - 1;
        double from = start - 100;
        while (lo <= hi) { int mid = (lo + hi) >>> 1; if (frames.get(mid).getTimeMs() < from) lo = mid + 1; else hi = mid - 1; }
        int f = Math.max(0, lo - 1);

        boolean tracking = false, headSeen = false, anyKey = false;
        int lastKeys = 0;
        double cursor = from;
        while (part < parts.size()) {
            // what happens next: a frame of the replay, a part of the slider or the result of its head
            double next = f < frames.size() ? frames.get(f).getTimeMs() : Double.POSITIVE_INFINITY;
            double[] p = parts.get(part);
            boolean tail = part == parts.size() - 1;
            double due = tail ? p[0] - TAIL_LENIENCY : p[0];
            if (due > cursor) next = Math.min(next, due);
            if (tail && p[0] > cursor) next = Math.min(next, p[0]);
            if (!headSeen && headAt[i] > cursor) next = Math.min(next, headAt[i]);
            if (next == Double.POSITIVE_INFINITY) break;
            cursor = next;
            while (f < frames.size() && frames.get(f).getTimeMs() <= cursor) f++;
            ReplayFrame now = frames.get(Math.max(0, f - 1));
            double[] at = cursorAt(f, cursor);
            int keys = keys(now);
            boolean justHit = false;
            if (!headSeen && cursor >= headAt[i]) {
                headSeen = true;
                justHit = headHit[i];
            }
            int key = cursor >= headAt[i] || headKey[i] == 0 ? headKey[i] : 0;
            // a key held since before the slider counts only after it was let go once
            if (key != 0 && !anyKey && (lastKeys & (3 - key)) == 0) anyKey = true;
            boolean down = relax || (key == 0 || anyKey ? keys != 0 : (keys & key) != 0);
            lastKeys = keys;

            if (justHit && follows(i, at, cursor, start, end, true)) {
                // hit late: the parts already passed count when all of them are in reach
                boolean reach = true;
                int passed = part;
                while (passed < parts.size() && parts.get(passed)[0] <= cursor) {
                    if (!near(i, at, parts.get(passed)[0], start, end, radius * FOLLOW)) reach = false;
                    passed++;
                }
                if (reach) hits += passed - part;
                part = passed;
                tracking = down && (reach || follows(i, at, cursor, start, end, false));
            } else {
                tracking = down && follows(i, at, cursor, start, end, tracking);
            }
            while (headSeen && part < parts.size()) {
                p = parts.get(part);
                tail = part == parts.size() - 1;
                if (cursor < (tail ? p[0] - TAIL_LENIENCY : p[0])) break;
                if (tracking) hits++;
                else if (cursor < p[0]) break; // the end can still be caught until its time
                part++;
            }
        }
        int total = parts.size() + 1;
        return hits == total ? 300 : hits == 0 ? 0 : hits * 2 >= total ? 100 : 50;
    }

    private double[] cursorAt(int after, double t) {
        ReplayFrame a = frames.get(Math.max(0, after - 1));
        if (after >= frames.size() || after == 0 || a.getTimeMs() >= t) return new double[]{a.getX(), a.getY()};
        ReplayFrame b = frames.get(after);
        double k = (t - a.getTimeMs()) / Math.max(1, b.getTimeMs() - a.getTimeMs());
        return new double[]{a.getX() + (b.getX() - a.getX()) * k, a.getY() + (b.getY() - a.getY()) * k};
    }

    private boolean follows(int i, double[] at, double t, double start, double end, boolean wide) {
        return near(i, at, t, start, end, wide ? radius * FOLLOW : radius);
    }

    private boolean near(int i, double[] at, double t, double start, double end, double reach) {
        HitObject o = all.get(i);
        int slides = Math.max(1, o.getSlides());
        double[] b = ReplayAnalyzer.ball(o, t, start, (end - start) / slides, slides, pos[i][0] - o.getX(), hardRock);
        return Math.hypot(at[0] - b[0], at[1] - b[1]) <= reach;
    }
}
