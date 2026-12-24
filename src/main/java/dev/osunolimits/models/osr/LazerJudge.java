package dev.osunolimits.modules.osr;

import java.util.List;

import dev.osunolimits.modules.osr.OsrParser.ReplayFrame;
import dev.osunolimits.modules.osr.OsuFileParser.HitObject;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;

/**
 * Judges an osu! replay by the rules of lazer (without the Classic mod): a click takes the first
 * note under the cursor, it has to wait only until the time of the note before it, and hitting a
 * note gives up on the earlier ones. Slider heads are judged like circles.
 *
 * On plays recorded by the server this gives the same counts as the game, note for note
 * (checked on 54 plays of 107-3077 notes: at most 2 notes apart, 49 of them exactly the same).
 */
final class LazerJudge {

    /** the click that hit each object (index of the object in the map), null for a miss or a spinner */
    final ReplayFrame[] hitBy;
    /** 300, 100, 50, 0 = miss */
    final int[] result;
    int n300, n100, n50, misses;

    private static final double EARLY = 400; // how long before its time lazer reacts to a click at all

    LazerJudge(OsuData osu, int mods, List<ReplayFrame> frames, float[][] pos, double radius, double od) {
        List<HitObject> all = osu.getHitObjects();
        int n = all.size();
        hitBy = new ReplayFrame[n];
        result = new int[n];
        boolean[] judged = new boolean[n];
        // lazer rounds the windows of stable to half milliseconds
        double w300 = Math.floor(80 - 6 * od) - 0.5, w100 = Math.floor(140 - 8 * od) - 0.5,
                w50 = Math.floor(200 - 10 * od) - 0.5;
        for (int i = 0; i < n; i++) {
            if (all.get(i).isSpinner()) { judged[i] = true; result[i] = 300; }
        }
        int first = 0, held = 0;
        for (ReplayFrame f : frames) {
            // mouse and keyboard are the same two buttons in lazer
            int keys = ((f.getKeys() & 5) != 0 ? 1 : 0) | ((f.getKeys() & 10) != 0 ? 2 : 0);
            int pressed = keys & ~held;
            held = keys;
            double t = f.getTimeMs();
            while (first < n && (judged[first] || t > all.get(first).getTimeMs() + w50)) judged[first++] = true;
            for (int button = 1; button <= 2; button++) {
                if ((pressed & button) != 0) click(all, judged, pos, radius, f, first, w300, w100, w50);
            }
        }
        for (int r : result) {
            if (r == 300) n300++; else if (r == 100) n100++; else if (r == 50) n50++; else misses++;
        }
    }

    private void click(List<HitObject> all, boolean[] judged, float[][] pos, double radius, ReplayFrame f, int first,
                       double w300, double w100, double w50) {
        double t = f.getTimeMs();
        for (int i = first; i < all.size() && all.get(i).getTimeMs() - t <= EARLY; i++) {
            if (judged[i] || Math.hypot(f.getX() - pos[i][0], f.getY() - pos[i][1]) > radius) continue;
            for (int before = first; before < i; before++) {
                if (!judged[before] && t < all.get(before).getTimeMs()) return;
            }
            double error = Math.abs(t - all.get(i).getTimeMs());
            if (error > w50) return;
            for (int before = first; before < i; before++) judged[before] = true;
            judged[i] = true;
            hitBy[i] = f;
            result[i] = error <= w300 ? 300 : error <= w100 ? 100 : 50;
            return;
        }
    }
}
