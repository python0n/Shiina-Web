package dev.osunolimits.modules.osr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import dev.osunolimits.modules.osr.OsrParser.ReplayFrame;
import dev.osunolimits.modules.osr.OsuFileParser.HitObject;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;

/**
 * Judges an osu!mania replay by the rules of lazer (without converts).
 *
 * A press takes the earliest note of its column that is still open, unless the time of the next
 * one has come. The end of a long note is judged apart, with windows 1.5 times as wide, and is
 * worth at most 50 after a missed start or a release on the way.
 *
 * On 29 plays of 1313-12305 notes recorded by the server the misses were the same as in the game
 * and at most 0.6% of the rest was judged otherwise (a replay keeps whole milliseconds).
 */
final class LazerManiaJudge {

    private static final double RELEASE_LENIENCE = 1.5;
    private static final int OPEN = -1, MISS = 0;

    /** how many of: miss, 50, 100, 200, 300, MAX */
    final int[] counts = new int[6];
    private final double[] windows; // miss, 50, 100, 200, 300, MAX, in song time

    private static final class Note {
        double start, end;
        boolean hold, holding, broken;
        int head = OPEN, tail = OPEN;

        boolean done() { return hold ? tail != OPEN : head != OPEN; }
    }

    LazerManiaJudge(OsuData osu, int mods, List<ReplayFrame> frames) {
        this(osu, mods, frames, false);
    }

    /** classic: with the Classic mod, whose windows are the ones of stable */
    LazerManiaJudge(OsuData osu, int mods, List<ReplayFrame> frames, boolean classic) {
        double od = osu.getOd();
        double mult = ReplayAnalyzer.clockRate(mods);
        if ((mods & ReplayAnalyzer.MOD_HARDROCK) != 0) mult /= 1.4;
        if ((mods & ReplayAnalyzer.MOD_EASY) != 0) mult *= 1.4;
        double[][] ranges = {{188, 173, 158}, {151, 136, 121}, {127, 112, 97}, {97, 82, 67}, {64, 49, 34}, {22.4, 19.4, 13.9}};
        windows = new double[ranges.length];
        for (int i = 0; i < ranges.length; i++) {
            double[] r = ranges[i];
            double base = classic ? i == 5 ? 16 : r[2] + 3 * Math.max(0, Math.min(10, 10 - od)) : od > 5 ? r[1] + (r[2] - r[1]) * (od - 5) / 5 : r[1] + (r[1] - r[0]) * (od - 5) / 5;
            windows[i] = Math.floor(base * mult) + 0.5;
        }
        boolean mirror = (mods & ManiaAnalyzer.MOD_MIRROR) != 0;
        int keys = Math.max(1, Math.min(18, Math.round(osu.getCs())));
        List<List<Note>> columns = new ArrayList<>();
        for (int c = 0; c < keys; c++) columns.add(new ArrayList<>());
        for (HitObject o : osu.getHitObjects()) {
            Note n = new Note();
            n.start = o.getTimeMs();
            n.end = Math.max(o.getTimeMs(), o.getEndTimeMs());
            n.hold = n.end > n.start;
            int c = Math.max(0, Math.min(keys - 1, (int) Math.floor(o.getX() * keys / 512f)));
            columns.get(mirror ? keys - 1 - c : c).add(n);
        }
        int[] first = new int[keys];
        for (List<Note> column : columns) column.sort(Comparator.comparingDouble(n -> n.start));
        int held = 0;
        for (ReplayFrame f : frames) {
            int now = Math.max(0, (int) f.getX());
            if (now == held) continue;
            for (int c = 0; c < keys; c++) {
                boolean is = (now & 1 << c) != 0, was = (held & 1 << c) != 0;
                if (is == was) continue;
                List<Note> column = columns.get(c);
                pass(column, first[c], f.getTimeMs());
                while (first[c] < column.size() && column.get(first[c]).done()) first[c]++;
                if (is) press(column, first[c], f.getTimeMs()); else release(column, first[c], f.getTimeMs());
            }
            held = now;
        }
        for (List<Note> column : columns) {
            for (Note n : column) {
                counts[Math.max(MISS, n.head)]++;
                if (n.hold) counts[Math.max(MISS, n.tail)]++;
            }
        }
    }

    private int judge(double offset) {
        for (int r = 5; r >= MISS; r--) if (Math.abs(offset) <= windows[r]) return r;
        return OPEN;
    }

    /** misses what nobody pressed in time */
    private void pass(List<Note> column, int from, double t) {
        for (int i = from; i < column.size() && column.get(i).start <= t; i++) {
            Note n = column.get(i);
            if (n.head == OPEN && t - n.start > windows[1]) n.head = MISS;
            if (n.hold && n.tail == OPEN && (t - n.end) / RELEASE_LENIENCE > windows[1]) n.tail = MISS;
        }
    }

    private void press(List<Note> column, int from, double t) {
        for (int i = from; i < column.size() && column.get(i).start - t <= windows[0]; i++) {
            Note n = column.get(i);
            if (n.done()) continue;
            if (i + 1 < column.size() && t >= column.get(i + 1).start) continue;
            if (n.hold) {
                if (t > n.end && t - n.end > windows[1]) continue;
                n.holding = true;
            }
            if (n.head != OPEN) continue; // a long note taken again; the press goes on to the next note
            n.head = judge(t - n.start);
            if (n.head == OPEN) continue;
            if (n.head > MISS) giveUp(column, from, i);
            return;
        }
    }

    private void giveUp(List<Note> column, int from, int hit) {
        for (int i = from; i < hit; i++) {
            Note n = column.get(i);
            if (n.end >= column.get(hit).start) return;
            if (n.head == OPEN) n.head = MISS;
            if (n.hold && n.tail == OPEN) n.tail = MISS;
        }
    }

    private void release(List<Note> column, int from, double t) {
        for (int i = from; i < column.size() && column.get(i).start - t <= windows[0]; i++) {
            Note n = column.get(i);
            if (!n.hold || !n.holding || n.done()) continue;
            int r = judge((t - n.end) / RELEASE_LENIENCE);
            if (r > 1 && (n.head <= MISS || n.broken)) r = 1;
            n.tail = r;
            if (r <= MISS) n.broken = true;
            n.holding = false;
            if (r > MISS) return;
        }
    }

    @Override
    public String toString() {
        return Arrays.toString(counts);
    }
}
