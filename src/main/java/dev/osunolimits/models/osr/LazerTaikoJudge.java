package dev.osunolimits.modules.osr;

import java.util.ArrayList;
import java.util.List;

import dev.osunolimits.modules.osr.OsrParser.ReplayFrame;
import dev.osunolimits.modules.osr.OsuFileParser.HitObject;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;
import dev.osunolimits.modules.osr.OsuFileParser.TimingPoint;

/**
 * Judges an osu!taiko replay by the rules of lazer. The Classic mod changes nothing in them.
 *
 * A press goes to the first object that takes it: a note in its window (the wrong colour is a miss),
 * a tick of a drumroll nearby, or a swell that waits for the other colour. A second key within 30 ms
 * belongs to the same big note, as long as the first one is still down.
 */
final class LazerTaikoJudge {

    private static final int OPEN = -1;
    private static final double SECOND_KEY = 30;
    // in the order of the bits of a replay: left centre, left rim, right centre, right rim
    private static final boolean[] CENTRE = {true, false, true, false};

    int great, ok, misses;

    private static final class Thing {
        double start, end;
        boolean note, centre, big, swell;
        int result = OPEN;
        double hitAt, handledAt = Double.NaN;
        int key = -1;       // the key that hit it, while it is down
        boolean second;     // the other key of a big note was used
        double spacing;     // drumroll
        boolean[] ticks;
        int left;           // swell
        Boolean last;
    }

    LazerTaikoJudge(OsuData osu, int mods, List<ReplayFrame> frames) {
        double od = ReplayAnalyzer.applyMods(osu.getOd(), mods, 1.4f);
        boolean relax = (mods & ReplayAnalyzer.MOD_RELAX) != 0;
        double wGreat = Math.floor(range(od, 50, 35, 20)) - 0.5, wOk = Math.floor(range(od, 120, 80, 50)) - 0.5,
                wMiss = Math.floor(range(od, 135, 95, 70)) - 0.5;
        List<Thing> all = things(osu, od);

        int first = 0, held = 0;
        for (ReplayFrame f : frames) {
            int now = f.getKeys() & 15;
            int pressed = now & ~held, released = held & ~now;
            held = now;
            double t = f.getTimeMs();
            while (first < all.size() && over(all.get(first), t, wOk)) first++;
            if (released != 0) {
                for (int i = Math.max(0, first - 4); i < all.size() && all.get(i).start - t <= wMiss; i++) {
                    Thing o = all.get(i);
                    if (o.key >= 0 && (released & 1 << o.key) != 0) o.key = -1;
                }
            }
            for (int key = 0; key < 4; key++) {
                if ((pressed & 1 << key) != 0) press(all, Math.max(0, first - 4), key, t, relax, wGreat, wOk, wMiss);
            }
        }
        for (Thing o : all) {
            if (!o.note) continue;
            if (o.result == 300) great++; else if (o.result == 100) ok++; else misses++;
        }
    }

    /** nothing can reach it any more; a note that was hit still waits for the other key */
    private static boolean over(Thing o, double t, double wOk) {
        if (!o.note) return t > o.end + (o.swell ? 0 : o.spacing);
        if (o.result == OPEN && t - o.start > wOk) o.result = 0;
        return o.result != OPEN && t > Math.max(o.start, o.hitAt) + SECOND_KEY + 1;
    }

    private static void press(List<Thing> all, int from, int key, double t, boolean relax, double wGreat, double wOk, double wMiss) {
        boolean centre = CENTRE[key];
        for (int i = from; i < all.size() && all.get(i).start - t <= Math.max(wMiss, 1000); i++) {
            Thing o = all.get(i);
            if (o.note) {
                boolean right = relax || centre == o.centre;
                if (o.result == OPEN && t - o.start > wOk) o.result = 0;
                if (o.big && !o.second && o.result > 0 && o.key >= 0 && right && t - o.hitAt <= SECOND_KEY) {
                    o.second = true;
                    return;
                }
                if (o.handledAt == t) return;
                if (o.result != OPEN) continue;
                o.handledAt = t;
                double off = Math.abs(t - o.start);
                if (off > wMiss) continue;
                o.result = !right || off > wOk ? 0 : off <= wGreat ? 300 : 100;
                if (o.result > 0) { o.key = key; o.hitAt = t; }
                return;
            }
            if (o.swell) {
                if (t < o.start || t > o.end || o.left == 0 || !relax && o.last != null && o.last == centre) continue;
                if (o.handledAt == t) return;
                o.last = centre;
                o.handledAt = t;
                o.left--;
                return;
            }
            for (int k = 0; k < o.ticks.length; k++) {
                if (!o.ticks[k] && Math.abs(t - (o.start + k * o.spacing)) <= o.spacing / 2) {
                    o.ticks[k] = true;
                    return;
                }
            }
        }
    }

    private static List<Thing> things(OsuData osu, double od) {
        List<Thing> out = new ArrayList<>();
        for (HitObject h : osu.getHitObjects()) {
            Thing o = new Thing();
            o.start = o.end = h.getTimeMs();
            if (h.isSlider()) {
                double beat = 1000, own = 0;
                boolean found = false;
                for (TimingPoint tp : osu.getTimingPoints()) {
                    if (found && tp.getTime() > h.getTimeMs()) break;
                    if (!tp.isInherited()) { beat = tp.getBeatLength(); own = 0; found = true; }
                    else if (tp.getTime() <= h.getTimeMs()) own = tp.getBeatLength();
                }
                double faster = own < 0 ? Math.max(10, Math.min(10000, (float) -own)) / 100.0 : 1;
                double length = (int) (h.getPixelLength() * h.getSlides() / (100 * osu.getSliderMultiplier()) * beat * faster);
                o.end = o.start + length;
                o.spacing = beat / (osu.getSliderTickRate() == 3 ? 3 : 4);
                int n = 0;
                while (o.spacing > 0 && n < 5000 && o.start + n * o.spacing < o.end + o.spacing / 2) n++;
                o.ticks = new boolean[n];
            } else if (h.isSpinner()) {
                o.swell = true;
                o.end = h.getEndTimeMs();
                o.left = (int) Math.max(1, (o.end - o.start) / 1000 * range(od, 3, 5, 7.5) * 1.65f);
            } else {
                o.note = true;
                o.centre = (h.getHitSound() & 10) == 0; // whistle or clap: the rim
                o.big = (h.getHitSound() & 4) != 0;
            }
            out.add(o);
        }
        return out;
    }

    private static double range(double d, double min, double mid, double max) {
        return d > 5 ? mid + (max - mid) * (d - 5) / 5 : mid + (mid - min) * (d - 5) / 5;
    }
}
