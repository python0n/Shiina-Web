package dev.osunolimits.modules.osr;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.osunolimits.modules.osr.CatchBeatmap.CatchObject;
import dev.osunolimits.modules.osr.CatchBeatmap.Kind;
import dev.osunolimits.modules.osr.OsuFileParser.HitObject;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;
import dev.osunolimits.modules.osr.ReplayAnalyzer.NoteResult;

/**
 * What the notes of a taiko, catch or mania map are part of. One name for every note, in the same
 * order as the notes of the analyzers, so it says both what kind of map it is and in which parts
 * of it the player lost the most.
 *
 * mania: ln (long notes), jack (the same column twice in a row), chord (three or more at once, four with
 * more than five keys), stream (single notes and pairs right after each other);
 * catch: hyper (fruit reached with a hyperdash), jump (fruit that needs a dash), flow (droplets of sliders);
 * taiko: color (another colour inside a dense part), stream (the same colour in a dense part), fast
 * (dense parts faster than 100 ms a note). Everything else has no name.
 */
public final class MapPatterns {

    private static final double JACK_MS = 190, STREAM_MS = 140, DENSE_MS = 160, FAST_MS = 100;
    /** osu! px per ms of a catcher that does not dash */
    private static final double WALK = 0.5;

    private MapPatterns() {}

    /** a name or null for every note, times divided by the speed of the mods */
    public static String[] of(OsuData osu, int mode, int mods) {
        double rate = ReplayAnalyzer.clockRate(mods);
        return switch (mode) {
            case 1 -> taiko(osu, rate);
            case 2 -> fruits(osu, mods, rate);
            case 3 -> mania(osu, rate);
            default -> new String[0];
        };
    }

    private static String[] mania(OsuData osu, double rate) {
        List<HitObject> notes = osu.getHitObjects();
        int keys = Math.max(1, Math.min(18, Math.round(osu.getCs())));
        String[] out = new String[notes.size()];
        boolean[] before = new boolean[keys]; // the columns of the last row
        double row = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < notes.size(); ) {
            double t = notes.get(i).getTimeMs();
            int end = i;
            while (end < notes.size() && notes.get(end).getTimeMs() - t <= 2) end++;
            boolean chord = end - i >= (keys > 5 ? 4 : 3), close = (t - row) / rate <= STREAM_MS;
            boolean[] now = new boolean[keys];
            for (int k = i; k < end; k++) {
                HitObject n = notes.get(k);
                int c = Math.max(0, Math.min(keys - 1, (int) Math.floor(n.getX() * keys / 512f)));
                out[k] = n.isHold() ? "ln" : before[c] && (t - row) / rate <= JACK_MS ? "jack" : chord ? "chord" : close ? "stream" : null;
                now[c] = true;
            }
            before = now;
            row = t;
            i = end;
        }
        return out;
    }

    private static String[] fruits(OsuData osu, int mods, double rate) {
        List<CatchObject> all = new ArrayList<>(CatchAnalyzer.objects(osu, mods));
        all.removeIf(o -> o.kind == Kind.BANANA);
        String[] out = new String[all.size()];
        CatchObject before = null; // the last one that has to be caught
        for (int i = 0; i < out.length; i++) {
            CatchObject o = all.get(i);
            if (o.kind == Kind.TINY) continue;
            if (o.kind == Kind.DROPLET) out[i] = "flow";
            else if (before != null) {
                double gap = o.time - before.time, way = Math.abs(o.x() - before.x()) - 20;
                out[i] = before.hyperDash ? "hyper" : gap > 0 && way > WALK * gap ? "jump" : null;
            }
            before = o;
        }
        return out;
    }

    private static String[] taiko(OsuData osu, double rate) {
        List<HitObject> notes = new ArrayList<>();
        for (HitObject o : osu.getHitObjects()) if (o.isCircle()) notes.add(o);
        String[] out = new String[notes.size()];
        for (int i = 0; i < out.length; i++) {
            double gap = i == 0 ? Double.MAX_VALUE : (notes.get(i).getTimeMs() - notes.get(i - 1).getTimeMs()) / rate;
            if (gap > DENSE_MS) continue;
            boolean kat = (notes.get(i).getHitSound() & 10) != 0, was = (notes.get(i - 1).getHitSound() & 10) != 0;
            out[i] = gap < FAST_MS ? "fast" : kat != was ? "color" : "stream";
        }
        return out;
    }

    /** the kind of a map from the shares of its patterns; "mixed" when none of them stands out */
    public static String style(int mode, String[] patterns) {
        if (patterns.length == 0) return "mixed";
        Map<String, Integer> n = new HashMap<>();
        int named = 0;
        for (String p : patterns) if (p != null) { n.merge(p, 1, Integer::sum); named++; }
        double all = patterns.length;
        for (var e : limits(mode).entrySet()) if (n.getOrDefault(e.getKey(), 0) / all >= e.getValue()) return e.getKey();
        return "mixed";
    }

    /** in the order in which they are looked at: the rarest first */
    private static Map<String, Double> limits(int mode) {
        Map<String, Double> m = new LinkedHashMap<>();
        switch (mode) {
            case 1 -> { m.put("fast", 0.25); m.put("color", 0.28); m.put("stream", 0.28); }
            case 2 -> { m.put("hyper", 0.10); m.put("flow", 0.12); m.put("jump", 0.20); }
            case 3 -> { m.put("ln", 0.35); m.put("jack", 0.22); m.put("chord", 0.30); m.put("stream", 0.35); }
            default -> { }
        }
        return m;
    }

    /**
     * The pattern the player lost clearly more in than in the rest of the map, or null. A hit worth
     * less counts as a half of a miss (in mania from 100 down).
     */
    public static String weakest(int mode, String[] patterns, List<NoteResult> notes) {
        if (patterns.length != notes.size()) return null;
        Map<String, double[]> lost = new HashMap<>(); // {lost, notes}
        double total = 0, count = 0;
        for (int i = 0; i < patterns.length; i++) {
            String v = notes.get(i).getVerdict();
            if (v == null || v.startsWith("tiny")) continue;
            double bad = switch (v) { case "miss", "wrong" -> 1; case "GOOD", "100", "50" -> 0.5; default -> 0; };
            total += bad;
            count++;
            if (patterns[i] == null) continue;
            double[] l = lost.computeIfAbsent(patterns[i], k -> new double[2]);
            l[0] += bad;
            l[1]++;
        }
        String worst = null;
        double most = mode == 2 ? 0.02 : 0.04;
        for (var e : lost.entrySet()) {
            double[] l = e.getValue();
            if (l[1] < 30 || count - l[1] < 30) continue;
            double more = l[0] / l[1] - (total - l[0]) / (count - l[1]);
            if (more > most) { most = more; worst = e.getKey(); }
        }
        return worst;
    }
}
