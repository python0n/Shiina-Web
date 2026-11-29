package dev.osunolimits.modules.osr;

import java.util.List;

import dev.osunolimits.modules.osr.OsuFileParser.HitObject;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;

/**
 * What kind of osu! map it is, from its objects: the share of objects in streams (5 or more
 * notes at 1/4 of a beat, 140 BPM and up), in bursts (3-4 such notes) and in jumps (at least
 * 100 osu! px from the previous object and at most half a beat after it).
 */
public final class MapStyle {

    public record Style(String name, double stream, double burst, double jump) {}

    private MapStyle() {}

    public static Style of(OsuData osu) {
        List<HitObject> o = osu.getHitObjects();
        int total = 0, stream = 0, burst = 0, jump = 0;
        for (int i = 0; i < o.size(); i++) {
            HitObject h = o.get(i);
            if (h.isSpinner()) continue;
            total++;
            boolean s5 = OsuFileParser.isInStream(osu, i, 5);
            if (s5) stream++;
            else if (OsuFileParser.isInStream(osu, i, 3)) burst++;
            else if (isJump(osu, i)) jump++;
        }
        if (total == 0) return new Style("tech", 0, 0, 0);
        double s = (double) stream / total, b = (double) burst / total, j = (double) jump / total;
        String name;
        if (s >= 0.20 && s >= j) name = "stream";
        else if (j >= 0.25) name = "jump";
        else if (b + s >= 0.15) name = "burst";
        else name = "tech";
        return new Style(name, round(s), round(b), round(j));
    }

    private static boolean isJump(OsuData osu, int i) {
        List<HitObject> o = osu.getHitObjects();
        if (i == 0) return false;
        HitObject a = o.get(i - 1), b = o.get(i);
        if (a.isSpinner()) return false;
        double halfBeat = 60000.0 / Math.max(1, OsuFileParser.getBpmAt(osu, b.getTimeMs())) / 2;
        // from where the previous object ends: the slider's end for a slider
        double gap = b.getTimeMs() - (a.isSlider() ? a.getEndTimeMs() : a.getTimeMs());
        if (gap <= 0 || gap > halfBeat * 1.15) return false;
        float ax = a.isSlider() ? a.getEndX() : a.getX();
        float ay = a.isSlider() ? a.getEndY() : a.getY();
        return Math.hypot(b.getX() - ax, b.getY() - ay) >= 100;
    }

    private static double round(double v) {
        return Math.round(v * 1000) / 1000.0;
    }
}
