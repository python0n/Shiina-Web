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
    void maniaByTheRulesOfLazer() throws Exception {
        // two columns: a note, two notes a millisecond apart, a long note
        Path f = folder.resolve("mania.osu");
        Files.writeString(f, "osu file format v14\n\n[General]\nMode: 3\n\n[Difficulty]\nHPDrainRate:5\nCircleSize:2\nOverallDifficulty:5\n"
                + "ApproachRate:5\nSliderMultiplier:1.4\nSliderTickRate:1\n\n[TimingPoints]\n0,500,4,2,1,50,1,0\n\n[HitObjects]\n"
                + "128,192,1000,1,0,0:0:0:0:\n128,192,2000,1,0,0:0:0:0:\n384,192,2001,1,0,0:0:0:0:\n128,192,3000,128,0,4000:0:0:0:0:\n");
        // the pressed columns are in x; without that the second of two quick presses was lost
        byte[] replay = lzma("1000|1|0|0,60|0|0|0,960|0|0|0,-20|1|0|0,1|3|0|0,59|0|0|0,940|1|0|0,1160|0|0|0,");
        var osr = OsrParser.parse(replay, true, 3);
        var judge = new LazerManiaJudge(OsuFileParser.parse(f.toString()), 0, osr.getFrames());
        // MAX, MAX, MAX, the start MAX, let go 160 ms late: 160 / 1.5 = 107 is a 100
        assertEquals("[0, 0, 1, 0, 0, 4]", judge.toString());
    }

    private static byte[] lzma(String s) throws Exception {
        var out = new java.io.ByteArrayOutputStream();
        try (var x = new org.tukaani.xz.LZMAOutputStream(out, new org.tukaani.xz.LZMA2Options(), -1)) {
            x.write(s.getBytes());
        }
        return out.toByteArray();
    }

    @Test
    void aimBetterThanThePlayerHas() {
        List<AimHistory.Aim> before = new ArrayList<>();
        for (int i = 0; i < 40; i++) before.add(new AimHistory.Aim(0.35 + 0.05 * (i % 5) / 4 + 0.02 * (i % 3), 1 + 0.02 * i, 1.3 + 0.01 * (i % 7)));
        assertEquals("few", AimHistory.compare(before.get(0), before.subList(0, 10)).get("verdict"));
        assertEquals("ok", AimHistory.compare(new AimHistory.Aim(0.36, 1.2, 1.3), before).get("verdict"));
        assertEquals("suspicious", AimHistory.compare(new AimHistory.Aim(0.27, 1.2, 1.3), before).get("verdict"));
    }

    /** frames of lazer: every 17 ms and more of them at key presses; the cursor is reported every {@code report} ms */
    private static OsrData tablet(double report) {
        OsrData osr = new OsrData();
        List<ReplayFrame> frames = new ArrayList<>();
        java.util.TreeSet<Long> times = new java.util.TreeSet<>();
        for (int i = 0; i < 200; i++) times.add(1000L + i * 500);
        for (long t = 0; t < 101500; t += 17) times.add(t);
        for (long t = 0; t < 101500; t += 85) times.add(t + 1);
        for (long t : times) {
            // round and round, 10 px from the centres of both circles when it clicks
            long since = Math.floorMod(t - 1000, 500);
            double seen = Math.PI * (Math.floor(t / report) * report - 1000) / 500;
            ReplayFrame f = new ReplayFrame();
            f.setTimeMs(t);
            f.setX((float) (200 - 100 * Math.cos(seen)));
            f.setY((float) (210 + 64 * Math.sin(seen)));
            f.setKeys(t >= 1000 && since < 60 ? 5 : 0);
            frames.add(f);
        }
        osr.setFrames(frames);
        return osr;
    }

    @Test
    void slowTabletIsNoAimAssist() throws Exception {
        assertEquals("ok", check(tablet(7.5), 200, 0, LAZER, "aim").get("verdict"));
    }

    @Test
    void clicksInTheVeryCentreAndUnknownClient() throws Exception {
        assertEquals("ok", check(play(17, 15), 200, 0, LAZER, "aim").get("verdict"));
        assertEquals("suspicious", check(play(17, 2), 200, 0, LAZER, "aim").get("verdict"));
        assertEquals("suspicious", check(play(17, 15), 200, 0, new LazerInfo(null, false, false, true), "client").get("verdict"));
    }

    /** a file of lazer without any frames, with this at its end */
    private static byte[] file(String info) throws Exception {
        var b = java.nio.ByteBuffer.allocate(4096).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put((byte) 0).putInt(30000019);
        for (int i = 0; i < 3; i++) b.put((byte) 0x0b).put((byte) 1).put((byte) 'x');
        for (int i = 0; i < 6; i++) b.putShort((short) 0);
        b.putInt(500000).putShort((short) 10).put((byte) 0).putInt(64).put((byte) 0).putLong(0).putInt(0).putLong(-1);
        byte[] end = lzma(info);
        b.putInt(end.length).put(end);
        return java.util.Arrays.copyOf(b.array(), b.position());
    }

    @Test
    void whatAFileOfLazerSays() throws Exception {
        var cheat = OsrParser.parse(file("{\"client_version\":\"2026.1224.15\",\"rank\":\"A\",\"mods\":[{\"acronym\":\"DT\",\"settings\":{\"speed_change\":1.25}},{\"acronym\":\"AA\"}]}"));
        assertEquals(List.of("DT 1.25x", "AA V2"), LazerFile.labels(cheat));
        assertEquals(true, LazerFile.cheat(cheat));
        assertEquals(1.25, LazerFile.speed(cheat));
        assertEquals("TSG Lazer 2026.1224.15", LazerFile.client(cheat));
        var broken = OsrParser.parse(file("not json"));
        assertEquals(List.of(), LazerFile.labels(broken));
        assertEquals(false, LazerFile.cheat(broken));
    }

    private OsuData file(String name, String text) throws Exception {
        Path f = folder.resolve(name);
        Files.writeString(f, "osu file format v14\n\n" + text);
        return OsuFileParser.parse(f.toString());
    }

    /** {time, keys, x, y} */
    private static List<ReplayFrame> keys(int[][] list) {
        List<ReplayFrame> frames = new ArrayList<>();
        for (int[] k : list) {
            ReplayFrame f = new ReplayFrame();
            f.setTimeMs(k[0]);
            f.setKeys(k[1]);
            f.setX(k.length > 2 ? k[2] : 0);
            f.setY(k.length > 2 ? k[3] : 0);
            frames.add(f);
        }
        return frames;
    }

    @Test
    void taikoByTheRulesOfLazer() throws Exception {
        // a don, a big kat, a don; OD 5: 34.5 ms for a 300, 79.5 for a 100, 94.5 for a miss
        OsuData osu = file("taiko.osu", "[General]\nMode: 1\n\n[Difficulty]\nCircleSize:5\nOverallDifficulty:5\nSliderMultiplier:1.4\nSliderTickRate:1\n\n"
                + "[TimingPoints]\n0,500,4,2,1,50,1,0\n\n[HitObjects]\n256,192,1000,1,0,0:0:0:0:\n256,192,1250,1,12,0:0:0:0:\n256,192,1330,1,0,0:0:0:0:\n");
        // the other rim key 20 ms later is a part of the big note, 40 ms later it hits the next one, and with a wrong colour
        var second = new LazerTaikoJudge(osu, 0, keys(new int[][]{{0, 0}, {1010, 1}, {1040, 0}, {1250, 2}, {1270, 10}, {1300, 0}, {1330, 4}, {1360, 0}, {3000, 0}}));
        assertEquals(List.of(3, 0, 0), List.of(second.great, second.ok, second.misses));
        var late = new LazerTaikoJudge(osu, 0, keys(new int[][]{{0, 0}, {1050, 1}, {1080, 0}, {1250, 2}, {1290, 10}, {1300, 0}, {1330, 4}, {1360, 0}, {3000, 0}}));
        assertEquals(List.of(1, 1, 1), List.of(late.great, late.ok, late.misses));
    }

    @Test
    void osuWithTheClassicMod() throws Exception {
        // two circles and a slider 100 px long, 250 ms; CS 4 OD 5
        OsuData osu = file("classic.osu", "[General]\nMode: 0\nStackLeniency: 0.7\n\n[Difficulty]\nCircleSize:4\nOverallDifficulty:5\nApproachRate:5\nSliderMultiplier:2\nSliderTickRate:1\n\n"
                + "[TimingPoints]\n0,500,4,2,1,50,1,0\n\n[HitObjects]\n100,100,1000,1,0,0:0:0:0:\n300,100,1500,1,0,0:0:0:0:\n100,300,2000,2,0,L|200:300,1,100\n");
        int[][] play = {{0, 0, 100, 100}, {1000, 5, 100, 100}, {1050, 0, 300, 100}, {1500, 5, 300, 100}, {1550, 0, 100, 300},
                {2000, 5, 100, 300}, {2250, 5, 200, 300}, {2300, 0, 200, 300}, {4000, 0, 200, 300}};
        var good = classic(osu, play);
        assertEquals(List.of(3, 0, 0, 0), List.of(good.n300, good.n100, good.n50, good.misses));
        // 300 ms too early: a miss with this mod, nothing at all without it
        play[3][0] = 1200;
        play[4][0] = 1250;
        assertEquals(1, classic(osu, play).misses);
        // the slider let go in the middle: half of it
        play[3][0] = 1500;
        play[4][0] = 1550;
        play[6][1] = 0;
        play[6][0] = 2100;
        assertEquals(1, classic(osu, play).n100);
    }

    private static LazerClassicJudge classic(OsuData osu, int[][] play) {
        return new LazerClassicJudge(osu, 0, keys(play), ReplayAnalyzer.placedPositions(osu, 0), 54.4 - 4.48 * 4, 5);
    }

    @Test
    void patternsOfManiaMaps() throws Exception {
        String head = "[General]\nMode: 3\n\n[Difficulty]\nCircleSize:4\nOverallDifficulty:5\n\n[TimingPoints]\n0,500,4,2,1,50,1,0\n\n[HitObjects]\n";
        StringBuilder stairs = new StringBuilder(head), jacks = new StringBuilder(head);
        for (int i = 0; i < 100; i++) {
            stairs.append(64 + 128 * (i % 4)).append(",192,").append(1000 + i * 100).append(",1,0,0:0:0:0:\n");
            jacks.append(64 + 128 * (i / 4 % 4)).append(",192,").append(1000 + i * 150).append(",1,0,0:0:0:0:\n");
        }
        assertEquals("stream", MapPatterns.style(3, MapPatterns.of(file("stairs.osu", stairs.toString()), 3, 0)));
        String[] patterns = MapPatterns.of(file("jacks.osu", jacks.toString()), 3, 0);
        assertEquals("jack", MapPatterns.style(3, patterns));
        // every second note of the jacks missed, none of the others
        List<ReplayAnalyzer.NoteResult> notes = new ArrayList<>();
        for (int i = 0; i < patterns.length; i++) {
            var n = new ReplayAnalyzer.NoteResult();
            n.setVerdict("jack".equals(patterns[i]) && i % 2 == 0 ? "miss" : "MAX");
            notes.add(n);
        }
        // too few other notes to compare with
        assertEquals(null, MapPatterns.weakest(3, patterns, notes));
        for (int i = 0; i < 10; i++) patterns[i * 10 + 1] = "stream";
        assertEquals("jack", MapPatterns.weakest(3, patterns, notes));
    }
}
