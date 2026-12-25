package dev.osunolimits.modules.osr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.osunolimits.modules.osr.OsrParser.OsrData;
import dev.osunolimits.modules.osr.OsrParser.ReplayFrame;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;
import dev.osunolimits.modules.osr.ReplayAnalyzer.AnalysisResult;
import dev.osunolimits.modules.osr.ReplayAnalyzer.NoteResult;

/**
 * Checks for the staff, shown in the analyzer next to the replay player. They only point at
 * things worth a look; none of them is proof on its own.
 *
 * - timewarp: a stable replay gets a frame about every 16.7 ms of real time, so in song time
 *   the frames are 16.7 ms times the game speed apart (25 ms with DT, 12.5 ms with HT).
 *   Slowing the game down (timewarp) makes them closer together.
 * - unstable rate: very low values without the Relax mod can mean relax software.
 * - key holds: how long each key press lasts; scripts often press with the same length.
 * - snaps (osu!): the cursor jumps out and straight back between three frames right next to
 *   a note, a trace of aim correction.
 * - counts: the 300/100/50/miss of the game against what the analyzer finds in the replay.
 *   The game counting clearly more hits than the replay shows can mean a changed CS or OD
 *   (or timewarp); the analyzer can also be a few objects off on unusual sliders.
 * - reaction (osu!): where a note appears only after the previous one is done, the cursor
 *   should not head for it before it is visible. Moving there earlier again and again points
 *   at a lowered AR (AR changer). Knowing the map by heart gives the same, so only with
 *   several such places, and a small change of AR on a dense map cannot be seen at all.
 *
 * Lazer differs in four of them:
 * - timewarp: it writes a frame no sooner than 16.7 ms times the game speed after the last one,
 *   unless a key changes, so the frames in between are looked at one by one instead of on
 *   average. A program that slows down the whole game leaves no trace there; for that the
 *   gateway measures the play with the clock of the server (pace).
 * - snaps: only a frame out of line with a cursor that was slow before and after it. A turn at
 *   the end of a fast jump looks the same in three frames and gave false alarms.
 * - counts: judged again by the rules of lazer, which gives the counts of the game exactly, so
 *   already a few notes of difference mean changed circles, windows or counts.
 * - aimOwn (only lazer): the aim against the earlier plays of the same player, in AimHistory.
 * - aim (only lazer): clicks closer to the centre than people get, or a cursor that changes its
 *   speed too sharply while going to the centre. Finds a strong aim assist.
 * - client (only lazer): whether the game was one of the published builds.
 * The numbers come from 156 plays of the first two days of TSG Lazer, 38 of them with known
 * cheats from TSG!cheat.
 */
public final class AnticheatChecks {

    private AnticheatChecks() {}

    private static final double FRAME_MS = 1000.0 / 60.0;
    private static final int MAX_SNAPS = 200;
    /** .osr files written by lazer have a game version of 30000000 and up (stable uses dates like 20240721). */
    static final int LAZER_VERSION = 30000000;

    public static Map<String, Object> run(OsrData osr, OsuData osu, int mods, AnalysisResult analysis, int mode) {
        return run(osr, osu, mods, analysis, mode, null);
    }

    /** game: the counts of the score as the server saved them (n300, n100, n50, nmiss, ngeki, nkatu), or null */
    public static Map<String, Object> run(OsrData osr, OsuData osu, int mods, AnalysisResult analysis, int mode,
                                          Map<String, Integer> game) {
        return run(osr, osu, mods, analysis, mode, game, osr.getGameVersion() >= LAZER_VERSION ? LazerInfo.FILE : null);
    }

    /** lazer: what is known about a score sent by lazer, null for stable; the saved replays do not say which one it was */
    public static Map<String, Object> run(OsrData osr, OsuData osu, int mods, AnalysisResult analysis, int mode,
                                          Map<String, Integer> game, LazerInfo lazer) {
        Map<String, Object> out = new LinkedHashMap<>();
        double rate = ReplayAnalyzer.clockRate(mods);
        boolean relax = (mods & 128) != 0;
        boolean autopilot = (mods & 8192) != 0;
        out.put("timewarp", lazer == null ? timewarp(osr.getFrameDeltaHist(), rate) : lazerTimewarp(osr, rate, mode, lazer));
        out.put("ur", unstableRate(analysis, mode, relax, autopilot));
        if (mode != 2 && !(mode == 0 && relax)) {
            out.put("holds", holds(osr.getFrames(), mode, rate));
        }
        if (mode == 0 && !autopilot) {
            out.put("snaps", snaps(osr.getFrames(), analysis, lazer != null));
        }
        if (game != null) {
            boolean judged = lazer != null && lazer.exact() && (mode == 1 || mode == 3 || mode == 0 && !autopilot);
            Map<String, Object> c = judged ? lazerCounts(osr, osu, mode, mods, game, lazer.classic()) : counts(analysis, osu, mode, game);
            // catch is the same game in both clients. On 141 plays from stable at most 1.3% came out
            // otherwise, and at most 1.9% when lazer itself played the replays: the position of the
            // catcher is known only at the frames of the replay
            boolean catches = lazer != null && lazer.exact() && mode == 2;
            if (catches) {
                int off = (Integer) c.get("off"), total = (Integer) c.get("total");
                c.put("verdict", off <= Math.max(5, total * 0.015) ? "ok" : off <= Math.max(12, total * 0.05) ? "info" : "suspicious");
            }
            // where lazer cannot be judged again (Autopilot) its rules differ from
            // the ones of the analyzer, so the difference says nothing about the player
            if (lazer != null && !judged && !catches) {
                c.put("lazer", true);
                if ("suspicious".equals(c.get("verdict"))) c.put("verdict", "info");
            }
            out.put("counts", c);
        }
        if (mode == 0 && !autopilot) out.put("reaction", reaction(osr.getFrames(), osu, mods, analysis));
        if (mode == 0 && !relax) out.put("tapping", tapping(osr.getFrames(), analysis, rate));
        if (lazer != null) {
            if (mode == 0 && !autopilot) out.put("aim", aim(osr.getFrames(), analysis));
            if (lazer.knownClient() != null) {
                out.put("client", new LinkedHashMap<>(Map.of("verdict", lazer.knownClient() ? "ok" : "suspicious")));
            }
        }
        return out;
    }

    // ---- tapping in streams ----

    /** Streams of at least this many notes count as long ones (deathstreams and the like). */
    static final int LONG_STREAM = 16;

    /**
     * How the player taps in streams. Speed alone proves nothing (the best players stream 280+ BPM),
     * so this looks at what a tapping script or a made replay does differently from a hand:
     * - timing in streams: people get less steady in fast and long streams than on the rest of
     *   the map, a script stays just as steady (or steadier, because streams are easy for it);
     * - press lengths in streams: a hand at 250+ BPM gives short, uneven presses, a script
     *   presses for nearly the same time every note;
     * - key pattern: alternation and presses that overlap (both keys down for a moment) are
     *   only shown, people do both and so do scripts.
     */
    static Map<String, Object> tapping(List<ReplayFrame> frames, AnalysisResult a, double rate) {
        Map<String, Object> out = new LinkedHashMap<>();
        // every key press: song time -> {key, real hold length (-1 until released), other key down}
        Map<Long, double[]> presses = new java.util.HashMap<>();
        long[] down = {-1, -1, -1, -1};
        for (ReplayFrame f : frames) {
            int k = f.getKeys();
            for (int i = 0; i < 4; i++) {
                boolean pressed = keyPressed(k, i, 0);
                if (pressed && down[i] < 0) {
                    boolean other = false;
                    for (int j = 0; j < 4; j++) if (j != i && down[j] >= 0) other = true;
                    down[i] = f.getTimeMs();
                    presses.putIfAbsent(f.getTimeMs(), new double[]{i, -1, other ? 1 : 0});
                } else if (!pressed && down[i] >= 0) {
                    double[] p = presses.get(down[i]);
                    if (p != null && (int) p[0] == i) p[1] = (f.getTimeMs() - down[i]) / rate;
                    down[i] = -1;
                }
            }
        }

        // the stream notes split into streams: a stream goes on while the next note is a stream
        // note about a 1/4 beat later
        List<NoteResult> notes = a.getNoteResults();
        List<List<NoteResult>> runs = new ArrayList<>();
        List<NoteResult> cur = null;
        for (int i = 0; i < notes.size(); i++) {
            NoteResult n = notes.get(i);
            if (!n.isInStream() || n.getBpmAtNote() <= 0) { cur = null; continue; }
            double quarter = 15000.0 * rate / n.getBpmAtNote(); // 1/4 beat in song ms
            if (cur != null) {
                NoteResult prev = cur.get(cur.size() - 1);
                if (n.getNoteTimeMs() - prev.getNoteTimeMs() > quarter * 1.35) cur = null;
            }
            if (cur == null) { cur = new ArrayList<>(); runs.add(cur); }
            cur.add(n);
        }

        List<Double> streamErr = new ArrayList<>(), longErr = new ArrayList<>(), restErr = new ArrayList<>();
        List<Double> holds = new ArrayList<>();
        int pairs = 0, alternated = 0, overlaps = 0, pressesSeen = 0;
        double topBpm = 0;
        int longest = 0;
        double longestBpm = 0;
        int longNotes = 0;
        java.util.Set<NoteResult> inRuns = new java.util.HashSet<>();
        for (List<NoteResult> run : runs) {
            inRuns.addAll(run);
            double bpm = run.get(run.size() / 2).getBpmAtNote();
            boolean isLong = run.size() >= LONG_STREAM;
            if (isLong) { topBpm = Math.max(topBpm, bpm); longNotes += run.size(); }
            if (run.size() > longest) { longest = run.size(); longestBpm = bpm; }
            int prevKey = -1;
            for (NoteResult n : run) {
                if (!hitNote(n)) { prevKey = -1; continue; }
                streamErr.add(n.getTimingError());
                if (isLong) longErr.add(n.getTimingError());
                double[] p = presses.get(n.getClickTimeMs());
                if (p == null) { prevKey = -1; continue; }
                pressesSeen++;
                if (p[1] > 0 && p[1] < 500) holds.add(p[1]);
                if (p[2] > 0) overlaps++;
                int key = (int) p[0];
                if (prevKey >= 0) { pairs++; if (key != prevKey) alternated++; }
                prevKey = key;
            }
        }
        for (NoteResult n : notes) if (!inRuns.contains(n) && hitNote(n)) restErr.add(n.getTimingError());

        double streamUr = ur(streamErr), longUr = ur(longErr), restUr = ur(restErr);
        out.put("streams", runs.size());
        out.put("streamHits", streamErr.size());
        out.put("longNotes", longNotes);
        out.put("longHits", longErr.size());
        out.put("longest", longest);
        out.put("longestBpm", Math.round(longestBpm));
        out.put("topBpm", Math.round(topBpm));
        out.put("streamUr", round1(streamUr));
        out.put("longUr", longErr.size() >= 20 ? String.valueOf(round1(longUr)) : "-");
        out.put("restUr", restErr.size() >= 20 ? String.valueOf(round1(restUr)) : "-");
        out.put("alternation", pairs > 0 ? Math.round(100.0 * alternated / pairs) : -1);
        out.put("overlap", pressesSeen > 0 ? Math.round(100.0 * overlaps / pressesSeen) : -1);
        double holdMean = 0, holdSd = 0;
        if (!holds.isEmpty()) {
            holdMean = holds.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            double var = 0;
            for (double h : holds) var += (h - holdMean) * (h - holdMean);
            holdSd = Math.sqrt(var / holds.size());
            int[] bins = new int[41]; // 2.5 ms steps up to 100 ms
            for (double h : holds) bins[(int) Math.min(40, h / 2.5)]++;
            out.put("hist", bins);
        }
        out.put("holdCount", holds.size());
        out.put("holdMean", round1(holdMean));
        out.put("holdSd", round1(holdSd));

        // a long stream is when people show it most: their timing spreads out compared to the rest
        // of the map; ratio < 100 means steadier in streams than elsewhere
        boolean longOk = longErr.size() >= 100 && restErr.size() >= 50 && restUr > 0;
        out.put("ratio", longOk ? Math.round(100.0 * longUr / restUr) : -1);

        String verdict;
        if (streamErr.size() < 60) verdict = "few";
        else if (holds.size() >= 60 && holdSd < 3) verdict = "suspicious";
        else if (streamErr.size() >= 80 && streamUr < 45) verdict = "suspicious";
        else if (longOk && topBpm >= 220 && longUr < 70 && longUr < restUr * 0.75) verdict = "suspicious";
        else if (topBpm >= 260 && longErr.size() >= 100) verdict = "info";
        else verdict = "ok";
        out.put("verdict", verdict);
        return out;
    }

    private static boolean hitNote(NoteResult n) {
        String v = n.getVerdict();
        return v != null && !v.equals("miss") && !v.equals("slider_miss");
    }

    private static double ur(List<Double> err) {
        if (err.size() < 2) return 0;
        double m = 0;
        for (double e : err) m += e;
        m /= err.size();
        double var = 0;
        for (double e : err) var += (e - m) * (e - m);
        return Math.sqrt(var / err.size()) * 10;
    }

    // ---- timewarp ----

    static Map<String, Object> timewarp(int[] hist, double rate) {
        Map<String, Object> t = new LinkedHashMap<>();
        double expected = FRAME_MS * rate;
        // only frames close to the expected spacing: extra frames written on key changes and the
        // 0-2 ms frames of high polling mice / relax software would pull the average down
        int lo = (int) Math.floor(expected * 0.6), hi = (int) Math.ceil(expected * 1.4);
        long n = 0, all = 0, sum = 0, tiny = 0;
        for (int d = 0; d < hist.length; d++) {
            all += hist[d];
            if (d <= 2) tiny += hist[d];
            if (d >= lo && d <= hi && d < hist.length - 1) {
                n += hist[d];
                sum += (long) d * hist[d];
            }
        }
        // median inside the window
        double median = 0;
        long half = n / 2, run = 0;
        for (int d = lo; d <= hi && d < hist.length - 1; d++) {
            run += hist[d];
            if (run > half) { median = d; break; }
        }
        double mean = n > 0 ? (double) sum / n : 0;
        t.put("expected", round1(expected));
        t.put("mean", round1(mean));
        t.put("median", median);
        t.put("frames", n);
        t.put("allFrames", all);
        // many 0-2 ms frames: a high polling rate mouse or relax software adds them; they are left out
        t.put("tinyShare", all > 0 ? round1(100.0 * tiny / all) : 0);
        t.put("ratio", expected > 0 ? round1(100.0 * mean / expected) : 0);
        String verdict;
        if (n < 300) verdict = "few";
        else if (mean < expected * 0.88) verdict = "suspicious"; // normal replays sit at 92-98%
        else verdict = "ok";
        t.put("verdict", verdict);
        // histogram 0..2x expected for the chart
        int max = (int) Math.ceil(expected * 2);
        int[] chart = Arrays.copyOf(hist, Math.min(max + 1, hist.length - 1));
        // the 0-2 ms frames would hide everything else on the chart
        for (int d = 0; d <= 2 && d < chart.length; d++) chart[d] = 0;
        t.put("hist", chart);
        return t;
    }

    static final double SLOWEST_PACE = 0.93;

    static Map<String, Object> lazerTimewarp(OsrData osr, double rate, int mode, LazerInfo lazer) {
        Map<String, Object> t = timewarp(osr.getFrameDeltaHist(), rate);
        double expected = FRAME_MS * rate;
        List<ReplayFrame> frames = osr.getFrames();
        long n = 0, close = 0;
        for (int i = 2; i < frames.size(); i++) {
            ReplayFrame a = frames.get(i - 2), b = frames.get(i - 1), c = frames.get(i);
            long d = c.getTimeMs() - b.getTimeMs();
            if (d <= 0 || d > 200 || !sameKeys(a, b, mode) || !sameKeys(b, c, mode)) continue;
            n++;
            if (d < expected * 0.9 - 1) close++;
        }
        double share = n > 0 ? 100.0 * close / n : 0;
        t.put("lazer", true);
        t.put("closeShare", round1(share));
        t.put("pace", lazer.pace() == null ? "?" : String.valueOf(round1(lazer.pace() * 100)));
        String verdict;
        if (lazer.pace() != null && lazer.pace() < SLOWEST_PACE) verdict = "suspicious";
        else if (n < 100) verdict = "few";
        // normal plays: 0-15%; slowed down inside of the game: over 99%
        else if (share > 50) verdict = lazer.exact() ? "suspicious" : "info"; // a file does not say the speed
        else verdict = "ok";
        t.put("verdict", verdict);
        return t;
    }

    /** the pressed keys; in mania they are in x */
    private static boolean sameKeys(ReplayFrame a, ReplayFrame b, int mode) {
        return mode == 3 ? a.getX() == b.getX() : a.getKeys() == b.getKeys();
    }

    // ---- aim ----

    static Map<String, Object> aim(List<ReplayFrame> frames, AnalysisResult a) {
        Map<String, Object> out = new LinkedHashMap<>();
        double radius = a.getRadius() > 0 ? a.getRadius() : 40;
        frames = spaced(frames);
        double sum = 0;
        int hits = 0;
        for (NoteResult n : a.getNoteResults()) {
            if (!hitNote(n)) continue;
            sum += n.getAimError() / radius;
            hits++;
        }
        List<Double> sharp = new ArrayList<>();
        for (int i = 2; i + 2 < frames.size(); i++) {
            double[] v = speeds(frames, i);
            if (v == null || v[1] + v[2] <= 0.1) continue;
            sharp.add(v[4] / Math.max(0.3, Math.max(v[0], v[3])));
        }
        java.util.Collections.sort(sharp);
        double centre = hits > 0 ? 100 * sum / hits : 0;
        double top = sharp.isEmpty() ? 0 : sharp.get((int) (sharp.size() * 0.99));
        out.put("hits", hits);
        out.put("centre", Math.round(centre));
        out.put("sharp", Math.round(top * 100) / 100.0);
        // people in lazer on this server: 27-56% from the centre, changes of speed up to 1.04
        String verdict;
        if (hits < 100) verdict = "few";
        else if (centre < 25 || (top > 1.4 && centre < 36)) verdict = "suspicious";
        else if (top > 1.8) verdict = "info";
        else verdict = "ok";
        out.put("verdict", verdict);
        return out;
    }

    /**
     * Without the frames that came sooner than 8 ms after the last one. Lazer writes one more at
     * every key press, and a tablet moves the cursor only every 5-8 ms: a whole step of it within
     * the 1 ms before a click looked like a sudden jump.
     */
    private static List<ReplayFrame> spaced(List<ReplayFrame> frames) {
        List<ReplayFrame> out = new ArrayList<>();
        for (ReplayFrame f : frames) {
            if (out.isEmpty() || f.getTimeMs() - out.get(out.size() - 1).getTimeMs() >= 8) out.add(f);
        }
        return out;
    }

    /** Around frame i: speed two steps before, into it, out of it, a step after, and the change of velocity in it. */
    private static double[] speeds(List<ReplayFrame> frames, int i) {
        double[] vx = new double[4], vy = new double[4], out = new double[5];
        for (int k = 0; k < 4; k++) {
            ReplayFrame p = frames.get(i - 2 + k), q = frames.get(i - 1 + k);
            long d = q.getTimeMs() - p.getTimeMs();
            if (d <= 0 || d > 60) return null;
            vx[k] = (q.getX() - p.getX()) / d;
            vy[k] = (q.getY() - p.getY()) / d;
            out[k] = Math.hypot(vx[k], vy[k]);
        }
        out[4] = Math.hypot(vx[2] - vx[1], vy[2] - vy[1]);
        return out;
    }

    // ---- unstable rate ----

    static Map<String, Object> unstableRate(AnalysisResult a, int mode, boolean relax, boolean autopilot) {
        Map<String, Object> u = new LinkedHashMap<>();
        double ur = a.getUnstableRate();
        u.put("value", round1(ur));
        // relax plays have no key presses of their own, so a low UR is expected there
        String verdict;
        if (mode != 0 || relax) verdict = "info";
        else if (ur > 0 && ur < 50) verdict = "suspicious";
        else verdict = "ok";
        u.put("verdict", verdict);
        return u;
    }

    // ---- key holds ----

    static Map<String, Object> holds(List<ReplayFrame> frames, int mode, double rate) {
        Map<String, Object> h = new LinkedHashMap<>();
        int keys = mode == 3 ? 18 : 4;
        long[] down = new long[keys];
        Arrays.fill(down, -1);
        List<Double> lengths = new ArrayList<>();
        int[] perKey = new int[keys];
        for (ReplayFrame f : frames) {
            // mania keeps the pressed columns in x
            int k = mode == 3 ? (int) f.getX() : f.getKeys();
            for (int i = 0; i < keys; i++) {
                boolean pressed = keyPressed(k, i, mode);
                if (pressed && down[i] < 0) down[i] = f.getTimeMs();
                else if (!pressed && down[i] >= 0) {
                    double len = (f.getTimeMs() - down[i]) / rate;
                    if (len >= 0 && len < 2000) { lengths.add(len); perKey[i]++; }
                    down[i] = -1;
                }
            }
        }
        h.put("count", lengths.size());
        if (lengths.isEmpty()) { h.put("verdict", "few"); return h; }
        double[] v = lengths.stream().mapToDouble(Double::doubleValue).sorted().toArray();
        double mean = Arrays.stream(v).average().orElse(0);
        double var = 0;
        for (double x : v) var += (x - mean) * (x - mean);
        double sd = Math.sqrt(var / v.length);
        h.put("mean", round1(mean));
        h.put("sd", round1(sd));
        h.put("median", round1(v[v.length / 2]));
        h.put("p10", round1(v[(int) (v.length * 0.1)]));
        h.put("p90", round1(v[(int) Math.min(v.length - 1, v.length * 0.9)]));
        // histogram in 5 ms steps up to 250 ms (mania holds go into the last cell)
        int[] bins = new int[51];
        for (double x : v) bins[(int) Math.min(50, x / 5)]++;
        h.put("hist", bins);
        // share of the presses under 250 ms that fall into the 3 most common 5 ms lengths: a person
        // spreads them over a wide hill (14-48% on clean replays here), a tapping script or a made
        // replay puts them into a few fixed lengths (67-89% on the timewarp replays we tested)
        int shortOnes = 0;
        for (int i = 0; i < 50; i++) shortOnes += bins[i];
        int[] top = Arrays.copyOf(bins, 50);
        Arrays.sort(top);
        double peak = shortOnes > 0 ? (top[49] + top[48] + top[47]) * 100.0 / shortOnes : 0;
        h.put("peak", round1(peak));
        String verdict;
        if (v.length < 100) verdict = "few";
        else if (sd < 4 || mean < 12) verdict = "suspicious";
        else if (mode != 3 && shortOnes >= 100 && peak >= 60) verdict = "suspicious";
        else verdict = "ok";
        h.put("verdict", verdict);
        return h;
    }

    private static boolean keyPressed(int k, int i, int mode) {
        if (mode == 3) return (k & (1 << i)) != 0;
        if (mode == 1) return (k & (1 << i)) != 0;
        // osu!: K1 = 4 (with M1 bit), K2 = 8 (with M2 bit), mouse buttons alone = 1 / 2
        switch (i) {
            case 0: return (k & 4) != 0;
            case 1: return (k & 8) != 0;
            case 2: return (k & 1) != 0 && (k & 4) == 0;
            default: return (k & 2) != 0 && (k & 8) == 0;
        }
    }

    // ---- snaps ----

    static Map<String, Object> snaps(List<ReplayFrame> frames, AnalysisResult a, boolean lazer) {
        Map<String, Object> s = new LinkedHashMap<>();
        List<Map<String, Object>> list = new ArrayList<>();
        List<NoteResult> notes = a.getNoteResults();
        double radius = a.getRadius() > 0 ? a.getRadius() : 40;
        int count = 0;
        int ni = 0;
        for (int i = 1; i + 1 < frames.size(); i++) {
            ReplayFrame p0 = frames.get(i - 1), p1 = frames.get(i), p2 = frames.get(i + 1);
            if (p1.getTimeMs() - p0.getTimeMs() > 50 || p2.getTimeMs() - p1.getTimeMs() > 50) continue;
            double ax = p0.getX() - p1.getX(), ay = p0.getY() - p1.getY();
            double bx = p2.getX() - p1.getX(), by = p2.getY() - p1.getY();
            double da = Math.hypot(ax, ay), db = Math.hypot(bx, by);
            if (da < 8 || db < 8) continue;
            double cos = (ax * bx + ay * by) / (da * db);
            double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, cos))));
            if (angle > 10) continue;
            if (lazer) {
                double[] v = i >= 2 && i + 2 < frames.size() ? speeds(frames, i) : null;
                if (v == null || Math.min(v[1], v[2]) <= 2.5 * Math.max(v[0], v[3])) continue;
            }
            // only next to a note around its time
            long t = p1.getTimeMs();
            while (ni < notes.size() && notes.get(ni).getNoteTimeMs() < t - 200) ni++;
            NoteResult near = null;
            for (int j = ni; j < notes.size() && notes.get(j).getNoteTimeMs() <= t + 200; j++) {
                NoteResult n = notes.get(j);
                if (Math.hypot(n.getNoteX() - p1.getX(), n.getNoteY() - p1.getY()) <= radius * 2) { near = n; break; }
            }
            if (near == null) continue;
            count++;
            if (list.size() < MAX_SNAPS) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("t", t);
                m.put("angle", round1(angle));
                m.put("out", round1(da));
                m.put("back", round1(db));
                list.add(m);
            }
        }
        s.put("count", count);
        s.put("list", list);
        s.put("verdict", count == 0 ? "ok" : count < 5 ? "info" : "suspicious");
        return s;
    }

    // ---- counts: game against analyzer ----

    static Map<String, Object> counts(AnalysisResult a, OsuData osu, int mode, Map<String, Integer> game) {
        String[] cats = switch (mode) {
            case 1 -> new String[]{"n300", "n100", "nmiss"};
            case 2 -> new String[]{"n300", "n100", "n50", "nkatu", "nmiss"};
            case 3 -> new String[]{"ngeki", "n300", "nkatu", "n100", "n50", "nmiss"};
            default -> new String[]{"n300", "n100", "n50", "nmiss"};
        };
        Map<String, Integer> mine = new LinkedHashMap<>();
        for (String c : cats) mine.put(c, 0);
        for (NoteResult n : a.getNoteResults()) {
            String k = category(mode, n.isSlider() && mode == 0 ? n.getSliderResult() : n.getVerdict());
            if (k != null && mine.containsKey(k)) mine.merge(k, 1, Integer::sum);
            if (mode == 3 && n.getTailVerdict() != null) {
                String t = category(3, n.getTailVerdict());
                if (t != null) mine.merge(t, 1, Integer::sum);
            }
        }
        // osu!: spinners are not in the analysis, the game nearly always gives them 300
        if (mode == 0) {
            int spinners = 0;
            for (OsuFileParser.HitObject o : osu.getHitObjects()) if (o.isSpinner()) spinners++;
            mine.merge("n300", spinners, Integer::sum);
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        int diff = 0, total = 0;
        for (String c : cats) {
            int g = game.getOrDefault(c, 0), m = mine.get(c);
            diff += Math.abs(g - m);
            total += g;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("name", c);
            r.put("game", g);
            r.put("replay", m);
            rows.add(r);
        }
        int off = (diff + 1) / 2; // an object judged differently shows up in two categories
        int missGame = game.getOrDefault("nmiss", 0), missMine = mine.get("nmiss");
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mode", mode);
        out.put("relax", a.isRelax());
        out.put("rows", rows);
        out.put("off", off);
        out.put("total", total);
        // the game giving fewer misses than the replay shows is the interesting direction
        out.put("gameBetter", missGame + 2 < missMine);
        String verdict;
        if (off <= Math.max(2, total * 0.005)) verdict = "ok";
        else if (off <= Math.max(6, total * 0.02) && !(missGame + 5 < missMine)) verdict = "info";
        else verdict = "suspicious";
        out.put("verdict", verdict);
        return out;
    }

    private static LazerJudge osuJudge(OsrData osr, OsuData osu, int mods) {
        float od = ReplayAnalyzer.applyMods(osu.getOd(), mods, 1.4f), cs = ReplayAnalyzer.applyMods(osu.getCs(), mods, 1.3f);
        return new LazerJudge(osu, mods, osr.getFrames(), ReplayAnalyzer.placedPositions(osu, mods), 54.4 - 4.48 * cs, od);
    }

    private static LazerClassicJudge classicJudge(OsrData osr, OsuData osu, int mods) {
        float od = ReplayAnalyzer.applyMods(osu.getOd(), mods, 1.4f), cs = ReplayAnalyzer.applyMods(osu.getCs(), mods, 1.3f);
        return new LazerClassicJudge(osu, mods, osr.getFrames(), ReplayAnalyzer.placedPositions(osu, mods), 54.4 - 4.48 * cs, od);
    }

    /** The replay judged again by the rules of lazer against the counts the client sent. */
    static Map<String, Object> lazerCounts(OsrData osr, OsuData osu, int mode, int mods, Map<String, Integer> game, boolean classic) {
        String[] names;
        int[] mine;
        double fine, odd; // shares of notes judged otherwise
        if (mode == 3) {
            int[] c = new LazerManiaJudge(osu, mods, osr.getFrames(), classic).counts;
            names = new String[]{"ngeki", "n300", "nkatu", "n100", "n50", "nmiss"};
            mine = new int[]{c[5], c[4], c[3], c[2], c[1], c[0]};
            fine = 0.01;
            odd = 0.03;
        } else if (mode == 1) {
            LazerTaikoJudge judge = new LazerTaikoJudge(osu, mods, osr.getFrames());
            names = new String[]{"n300", "n100", "nmiss"};
            mine = new int[]{judge.great, judge.ok, judge.misses};
            fine = 0.005;
            odd = 0.02;
        } else {
            names = new String[]{"n300", "n100", "n50", "nmiss"};
            if (classic) {
                LazerClassicJudge judge = classicJudge(osr, osu, mods);
                mine = new int[]{judge.n300, judge.n100, judge.n50, judge.misses};
            } else {
                LazerJudge judge = osuJudge(osr, osu, mods);
                mine = new int[]{judge.n300, judge.n100, judge.n50, judge.misses};
            }
            // Relax looks at the cursor more often than the replay does, and the faster the song
            // goes the more of it is between two frames
            boolean relax = (mods & 128) != 0;
            double rate = Math.max(1, ReplayAnalyzer.clockRate(mods));
            fine = relax ? 0.01 * rate : 0.002;
            odd = relax ? 0.03 * rate : 0.01;
        }
        List<Map<String, Object>> rows = new ArrayList<>();
        int diff = 0, total = 0;
        for (int i = 0; i < names.length; i++) {
            int g = game.getOrDefault(names[i], 0);
            diff += Math.abs(g - mine[i]);
            total += g;
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("name", names[i]);
            r.put("game", g);
            r.put("replay", mine[i]);
            rows.add(r);
        }
        int off = (diff + 1) / 2;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("mode", mode);
        out.put("exact", true);
        out.put("rows", rows);
        out.put("off", off);
        out.put("total", total);
        out.put("gameBetter", game.getOrDefault("nmiss", 0) + 2 < mine[mine.length - 1]);
        out.put("verdict", off <= Math.max(mode == 3 ? 5 : 2, total * fine) ? "ok" : off <= Math.max(mode == 3 ? 12 : 5, total * odd) ? "info" : "suspicious");
        return out;
    }

    private static String category(int mode, String v) {
        if (v == null) return null;
        switch (mode) {
            case 1:
                return switch (v) { case "GREAT" -> "n300"; case "GOOD" -> "n100"; case "miss", "wrong" -> "nmiss"; default -> null; };
            case 2:
                return switch (v) { case "fruit" -> "n300"; case "droplet" -> "n100"; case "tiny" -> "n50"; case "tiny_miss" -> "nkatu"; case "miss" -> "nmiss"; default -> null; };
            case 3:
                return switch (v) { case "MAX" -> "ngeki"; case "300" -> "n300"; case "200" -> "nkatu"; case "100" -> "n100"; case "50" -> "n50"; case "miss" -> "nmiss"; default -> null; };
            default:
                return switch (v) { case "300" -> "n300"; case "100" -> "n100"; case "50" -> "n50"; case "miss" -> "nmiss"; default -> null; };
        }
    }

    // ---- reaction to a note appearing (AR changer) ----

    static Map<String, Object> reaction(List<ReplayFrame> frames, OsuData osu, int mods, AnalysisResult a) {
        Map<String, Object> out = new LinkedHashMap<>();
        double rate = ReplayAnalyzer.clockRate(mods);
        float ar = ReplayAnalyzer.applyMods(osu.getAr(), mods, 1.4f);
        double preempt = ar > 5 ? 1200 - 750 * (ar - 5) / 5 : 1200 + 600 * (5 - ar) / 5;
        double radius = a.getRadius() > 0 ? a.getRadius() : 40;
        float[][] pos = ReplayAnalyzer.placedPositions(osu, mods);
        List<OsuFileParser.HitObject> all = osu.getHitObjects();
        List<Map<String, Object>> list = new ArrayList<>();
        List<Double> leads = new ArrayList<>();
        int early = 0;
        int f = 0;
        for (int i = 1; i < all.size(); i++) {
            OsuFileParser.HitObject o = all.get(i), prev = all.get(i - 1);
            if (o.isSpinner() || prev.isSpinner()) continue;
            double appear = o.getTimeMs() - preempt;
            double from = prev.getEndTimeMs();
            // only where the note shows up after the previous one is done
            if (appear < from + 100) continue;
            float ox = pos[i][0], oy = pos[i][1];
            if (Math.hypot(ox - pos[i - 1][2], oy - pos[i - 1][3]) < radius * 2) continue;
            // the cursor can wander during a long gap, so only from shortly before the note appears
            double windowStart = Math.max(from, appear - 500 * rate);
            while (f < frames.size() && frames.get(f).getTimeMs() < windowStart) f++;
            double d0 = -1, dmin = Double.MAX_VALUE;
            int end = f;
            while (end < frames.size() && frames.get(end).getTimeMs() <= o.getTimeMs()) {
                ReplayFrame fr = frames.get(end);
                double d = Math.hypot(fr.getX() - ox, fr.getY() - oy);
                if (d0 < 0) d0 = d;
                dmin = Math.min(dmin, d);
                end++;
            }
            if (d0 < 0 || d0 - dmin < radius) continue; // the cursor did not travel to it
            double thr = d0 - 0.15 * (d0 - dmin);
            double start = -1;
            for (int j = f; j < end; j++) {
                ReplayFrame fr = frames.get(j);
                if (Math.hypot(fr.getX() - ox, fr.getY() - oy) < thr) { start = fr.getTimeMs(); break; }
            }
            if (start < 0) continue;
            double lead = (appear - start) / rate; // real ms the cursor moved before the note was visible
            leads.add(lead);
            if (lead > 50) early++;
            if (list.size() < MAX_SNAPS) {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("t", o.getTimeMs());
                m.put("lead", Math.round(lead));
                list.add(m);
            }
        }
        out.put("ar", round1(ar));
        out.put("preempt", Math.round(preempt / rate));
        out.put("count", leads.size());
        out.put("early", early);
        if (!leads.isEmpty()) {
            double[] v = leads.stream().mapToDouble(Double::doubleValue).sorted().toArray();
            out.put("median", Math.round(v[v.length / 2]));
        }
        out.put("list", list);
        String verdict;
        if (leads.size() < 8) verdict = "few";
        else if (early >= 5 && early >= leads.size() * 0.5) verdict = "suspicious";
        else verdict = "ok";
        out.put("verdict", verdict);
        return out;
    }

    /** English wording of each reason, for the report list and Discord (the site translates the keys). */
    private static final Map<String, String> REASON_TEXT = new java.util.HashMap<>(Map.of(
            "timewarp", "timewarp {ratio}% of the normal frame spacing",
            "slow", "game slowed down: speed {pace}% by the clock of the server, {closeShare}% of frames too close",
            "ur", "unstable rate {value}",
            "holds", "key holds: deviation {sd} ms, {peak}% in the 3 most common lengths",
            "snaps", "{count} snaps",
            "counts", "{off} objects judged differently by the game",
            "reaction", "cursor moved before the note appeared {early} of {count} times",
            "tapping", "tapping in streams: UR {streamUr}, press deviation {holdSd} ms, top {topBpm} BPM",
            "similar", "cursor almost the same as in score {other} of {player} ({median} px apart)"));
    static {
        REASON_TEXT.put("aim", "aim: clicks {centre}% of the radius from the centre, sharpest turns {sharp}");
        REASON_TEXT.put("aimOwn", "aim: clicks {now}% of the radius from the centre, usually {usual}% for this player on such a map");
        REASON_TEXT.put("client", "game that is not a published build of TSG Lazer");
    }

    private static final Map<String, String[]> REASON_PARAMS = Map.ofEntries(
            Map.entry("timewarp", new String[]{"ratio"}),
            Map.entry("slow", new String[]{"pace", "closeShare"}),
            Map.entry("aim", new String[]{"centre", "sharp"}),
            Map.entry("aimOwn", new String[]{"now", "usual"}),
            Map.entry("ur", new String[]{"value"}),
            Map.entry("holds", new String[]{"sd", "peak"}),
            Map.entry("snaps", new String[]{"count"}),
            Map.entry("counts", new String[]{"off"}),
            Map.entry("reaction", new String[]{"early", "count"}),
            Map.entry("tapping", new String[]{"streamUr", "holdSd", "topBpm"}),
            Map.entry("similar", new String[]{"other", "player", "median"}));

    /**
     * The checks that came out suspicious, each as {"key": name, param: value...}; empty when none did.
     * Used for the automatic reports (the notification text is built from it in the reader's language).
     */
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> suspiciousReasons(Map<String, Object> checks) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, Object> e : checks.entrySet()) {
            if (!(e.getValue() instanceof Map)) continue;
            Map<String, Object> c = (Map<String, Object>) e.getValue();
            if (!"suspicious".equals(c.get("verdict"))) continue;
            Map<String, Object> r = new LinkedHashMap<>();
            // timewarp in lazer is measured in another way
            String key = c.containsKey("pace") ? "slow" : e.getKey();
            r.put("key", key);
            for (String p : REASON_PARAMS.getOrDefault(key, new String[0])) r.put(p, String.valueOf(c.get(p)));
            out.add(r);
        }
        return out;
    }

    /** The reasons in English, joined with "; " (empty when there are none). */
    public static String reasonsText(List<Map<String, Object>> reasons) {
        List<String> parts = new ArrayList<>();
        for (Map<String, Object> r : reasons) {
            String text = REASON_TEXT.getOrDefault(String.valueOf(r.get("key")), String.valueOf(r.get("key")));
            for (Map.Entry<String, Object> e : r.entrySet()) text = text.replace("{" + e.getKey() + "}", String.valueOf(e.getValue()));
            parts.add(text);
        }
        return String.join("; ", parts);
    }

    /** Short English list of the checks that came out suspicious, empty when nothing did. */
    public static String suspiciousSummary(Map<String, Object> checks) {
        return reasonsText(suspiciousReasons(checks));
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
