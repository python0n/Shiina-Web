package dev.osunolimits.modules.osr;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.osunolimits.modules.osr.OsrParser.OsrData;
import dev.osunolimits.modules.osr.OsrParser.ReplayFrame;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;

class LazerChecksTest {

    private static final LazerInfo LAZER = new LazerInfo(null, true, false, true);

    @TempDir
    Path folder;

    /** 200 circles, one every 500 ms, in turns on the left and on the right */
    private OsuData map() throws Exception {
        StringBuilder s = new StringBuilder("osu file format v14\n\n[General]\nMode: 0\nStackLeniency: 0.7\n\n[Difficulty]\n"
                + "HPDrainRate:5\nCircleSize:4\nOverallDifficulty:8\nApproachRate:9\nSliderMultiplier:1.4\nSliderTickRate:1\n\n"
                + "[TimingPoints]\n0,500,4,2,1,50,1,0\n\n[HitObjects]\n");
        for (int i = 0; i < 200; i++) s.append(i % 2 == 0 ? 100 : 300).append(",200,").append(1000 + i * 500).append(",1,0,0:0:0:0:\n");
        Path f = folder.resolve("map.osu");
        Files.writeString(f, s);
        return OsuFileParser.parse(f.toString());
    }

    /** a play that clicks every circle {@code off} pixels from its centre, with a frame every {@code step} ms */
    private static OsrData play(double step, double off) {
        OsrData osr = new OsrData();
        List<ReplayFrame> frames = new ArrayList<>();
        for (double t = 0; t < 101500; t += step) {
            int note = (int) Math.max(0, Math.min(199, Math.round((t - 1000) / 500)));
            double at = 1000 + note * 500;
            ReplayFrame f = new ReplayFrame();
            f.setTimeMs(Math.round(t));
            // on its way for the first and last 200 ms, on the circle in the middle
            double way = Math.max(-1, Math.min(1, (t - at) / 250));
            double here = note % 2 == 0 ? 100 : 300, other = note % 2 == 0 ? 300 : 100;
            f.setX((float) (here + off + (other - here) * 0.5 * Math.pow(Math.abs(way), 3)));
            f.setY(200);
            f.setKeys(t >= at && t < at + 60 ? 5 : 0);
            frames.add(f);
        }
        osr.setFrames(frames);
        return osr;
    }

    private Map<String, Object> check(OsrData osr, int n300, int nmiss, LazerInfo info, String name) throws Exception {
        OsuData osu = map();
        Map<String, Integer> game = new HashMap<>(Map.of("n300", n300, "n100", 0, "n50", 0, "nmiss", nmiss, "ngeki", 0, "nkatu", 0));
        try (var lazer = new LazerSpeed(null, info)) {
            var analysis = ReplayAnalyzer.analyze(osr, osu, nmiss, 0);
            @SuppressWarnings("unchecked")
            var result = (Map<String, Object>) AnticheatChecks.run(osr, osu, 0, analysis, 0, game, info).get(name);
            return result;
        }
    }

    @Test
    void countsOfTheGameAreTheOnesOfTheReplay() throws Exception {
        assertEquals("ok", check(play(17, 15), 200, 0, LAZER, "counts").get("verdict"));
        // next to every circle, yet the game says it was hit: larger circles or made up counts
        assertEquals("suspicious", check(play(17, 60), 200, 0, LAZER, "counts").get("verdict"));
    }

    @Test
    void slowedDownPlayIsFound() throws Exception {
        assertEquals("ok", check(play(17, 15), 200, 0, LAZER, "timewarp").get("verdict"));
        assertEquals("suspicious", check(play(8, 15), 200, 0, LAZER, "timewarp").get("verdict"));
        // by a program outside of the game: only the clock of the server shows it
        var slow = new LazerInfo(0.75, true, false, true);
        assertEquals("suspicious", check(play(17, 15), 200, 0, slow, "timewarp").get("verdict"));
        assertEquals("ok", check(play(17, 15), 200, 0, new LazerInfo(0.996, true, false, true), "timewarp").get("verdict"));
    }

    @Test
    void clicksInTheVeryCentreAndUnknownClient() throws Exception {
        assertEquals("ok", check(play(17, 15), 200, 0, LAZER, "aim").get("verdict"));
        assertEquals("suspicious", check(play(17, 2), 200, 0, LAZER, "aim").get("verdict"));
        assertEquals("suspicious", check(play(17, 15), 200, 0, new LazerInfo(null, false, false, true), "client").get("verdict"));
    }
}
