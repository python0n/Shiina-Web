package dev.osunolimits.routes.get;

import java.io.File;
import java.nio.file.Files;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;

import dev.osunolimits.main.App;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.modules.osr.AnticheatChecks;
import dev.osunolimits.modules.osr.OsrParser;
import dev.osunolimits.modules.osr.OsrParser.OsrData;
import dev.osunolimits.modules.osr.OsuFileParser;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;
import dev.osunolimits.modules.osr.ReplayAnalyzer;
import dev.osunolimits.modules.osr.ReplayAnalyzer.AnalysisResult;
import dev.osunolimits.modules.osr.ManiaAnalyzer;
import dev.osunolimits.modules.osr.TaikoAnalyzer;
import dev.osunolimits.modules.osr.CatchAnalyzer;
import dev.osunolimits.modules.osr.BeatmapMedia;
import dev.osunolimits.modules.osr.ReplayPlayerData;
import spark.Request;
import spark.Response;

public class Analyzer extends Shiina {

    private static final Gson JSON = new Gson();

    private static final Logger log = LoggerFactory.getLogger(Analyzer.class);
    private static final String OSR_PATH = dev.osunolimits.utils.BanchoData.replays();
    private static final String OSU_PATH = dev.osunolimits.utils.BanchoData.beatmaps();

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 0);

        if (!shiina.loggedIn) {
            return redirect(res, shiina, "/login?path=/analyzer");
        }

        String scoreIdParam = req.params(":score_id");
        // JSON and media answers do not render a page, and only rendering gives the database
        // connection back, so they give it back here (otherwise the pool runs out)
        boolean dataRequest = "search".equals(scoreIdParam) || req.queryParams("replay") != null || req.queryParams("media") != null;
        try {
            if ("search".equals(scoreIdParam)) {
                return handleSearch(req, res, shiina);
            } else if (scoreIdParam == null) {
                return handleList(req, res, shiina);
            } else {
                long id = scoreIdParam.matches("\\d{1,10}") ? Long.parseLong(scoreIdParam) : -1;
                Double speed = id < 0 ? null : dev.osunolimits.modules.osr.LazerSpeed.of(shiina.mysql, id);
                var info = id < 0 ? null : dev.osunolimits.modules.osr.LazerInfo.of(shiina.mysql, id);
                try (var lazer = new dev.osunolimits.modules.osr.LazerSpeed(speed, info)) {
                    return handleAnalysis(req, res, shiina, scoreIdParam);
                }
            }
        } finally {
            if (dataRequest) release(shiina);
        }
    }

    /** Gives the request's database connection back to the pool (safe to call twice). */
    public static void release(ShiinaRequest shiina) {
        if (shiina.mysql != null) {
            shiina.mysql.close();
            shiina.mysql = null;
        }
    }

    /** The mode of a score without Relax / Autopilot (4-6 and 8 in bancho.py), or -1 if unknown. */
    static int baseMode(int mode) {
        if (mode >= 0 && mode <= 3) return mode;
        if (mode >= 4 && mode <= 6) return mode - 4;
        if (mode == 8) return 0;
        return -1;
    }

    /** Mode of the list as on the leaderboards: 0-3, Relax 4-6, Autopilot 8. */
    private static int listMode(Request req) {
        String m = req.queryParams("mode");
        return m != null && m.matches("[0-68]") ? Integer.parseInt(m) : 0;
    }

    private Object handleList(Request req, Response res, ShiinaRequest shiina) throws Exception {
        boolean showFailed = "1".equals(req.queryParams("failed"));
        shiina.data.put("showFailed", showFailed);
        int mode = listMode(req);
        shiina.data.put("mode", mode);
        ResultSet rs = shiina.mysql.Query(
            "SELECT s.id, s.mode, s.score, s.acc, s.grade, s.pp, s.mods, s.play_time, s.max_combo, s.n100, s.n50, s.nmiss, " +
            "m.title, m.artist, m.version, m.diff, m.set_id, m.id as map_id " +
            "FROM scores s " +
            "JOIN maps m ON s.map_md5 = m.md5 " +
            "WHERE s.userid = ? AND s.mode = ? " + (showFailed ? "" : "AND s.status > 0 ") +
            "ORDER BY s.id DESC LIMIT 50",
            shiina.user.id, mode
        );

        List<Map<String, Object>> scores = new ArrayList<>();
        while (rs != null && rs.next()) {
            Map<String, Object> score = new HashMap<>();
            int scoreId = rs.getInt("id");
            score.put("id", scoreId);
            score.put("score", rs.getLong("score"));
            score.put("acc", String.format("%.2f", rs.getFloat("acc")));
            score.put("grade", rs.getString("grade"));
            score.put("pp", String.format("%.0f", rs.getFloat("pp")));
            score.put("mods", rs.getInt("mods"));
            score.put("mods_str", modString(rs.getInt("mods")));
            score.put("max_combo", rs.getInt("max_combo"));
            score.put("play_time", rs.getString("play_time"));
            score.put("title", rs.getString("title"));
            score.put("artist", rs.getString("artist"));
            score.put("version", rs.getString("version"));
            score.put("diff", String.format("%.2f", rs.getFloat("diff")));
            score.put("set_id", rs.getInt("set_id"));
            score.put("map_id", rs.getInt("map_id"));
            score.put("n100", rs.getInt("n100"));
            score.put("n50", rs.getInt("n50"));
            score.put("nmiss", rs.getInt("nmiss"));
            score.put("hasReplay", new File(OSR_PATH + scoreId + ".osr").exists());
            score.put("mode", baseMode(rs.getInt("mode")));
            scores.add(score);
        }

        shiina.data.put("scores", scores);
        // JSON for the search box; Gson also escapes < and > so a map title cannot end the <script> it sits in
        List<Map<String, Object>> forJson = new ArrayList<>();
        for (Map<String, Object> s : scores) {
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("id", s.get("id"));
            o.put("title", String.valueOf(s.get("title")));
            o.put("artist", String.valueOf(s.get("artist")));
            o.put("version", String.valueOf(s.get("version")));
            o.put("diff", String.valueOf(s.get("diff")));
            o.put("acc", String.valueOf(s.get("acc")));
            o.put("pp", String.valueOf(s.get("pp")));
            o.put("grade", String.valueOf(s.get("grade")));
            o.put("n100", s.get("n100"));
            o.put("n50", s.get("n50"));
            o.put("nmiss", s.get("nmiss"));
            o.put("play_time", String.valueOf(s.get("play_time")));
            o.put("set_id", s.get("set_id"));
            o.put("hasReplay", s.get("hasReplay"));
            o.put("mode", s.get("mode"));
            forJson.add(o);
        }
        String json = JSON.toJson(forJson);
        shiina.data.put("scoresJson", json);
        shiina.data.put("seo", new SEOBuilder("Analyzer", "Analiza replayów"));
        return renderTemplate("analyzer/list.html", shiina, res, req);
    }

    private Object handleSearch(Request req, Response res, ShiinaRequest shiina) throws Exception {
        String q = req.queryParams("q");
        if (q == null || q.trim().length() < 2) {
            res.type("application/json");
            return "[]";
        }
        String like = "%" + q.trim() + "%";
        boolean showFailed = "1".equals(req.queryParams("failed"));
        int mode = listMode(req);
        ResultSet rs = shiina.mysql.Query(
            "SELECT s.id, s.mode, s.score, s.acc, s.grade, s.pp, s.mods, s.play_time, s.n100, s.n50, s.nmiss, " +
            "m.id AS map_id, m.title, m.artist, m.version, m.diff, m.set_id " +
            "FROM scores s " +
            "JOIN maps m ON s.map_md5 = m.md5 " +
            "WHERE s.userid = ? AND s.mode = ? " + (showFailed ? "" : "AND s.status > 0 ") +
            "AND (m.title LIKE ? OR m.artist LIKE ? OR m.version LIKE ?) " +
            "ORDER BY s.id DESC LIMIT 30",
            shiina.user.id, mode, like, like, like
        );
        List<Map<String, Object>> results = new ArrayList<>();
        while (rs != null && rs.next()) {
            int scoreId = rs.getInt("id");
            Map<String, Object> o = new LinkedHashMap<>();
            o.put("id", scoreId);
            o.put("title", rs.getString("title"));
            o.put("artist", rs.getString("artist"));
            o.put("version", rs.getString("version"));
            o.put("diff", String.format(java.util.Locale.US, "%.2f", rs.getFloat("diff")));
            o.put("acc", String.format(java.util.Locale.US, "%.2f", rs.getFloat("acc")));
            o.put("pp", String.format(java.util.Locale.US, "%.0f", rs.getFloat("pp")));
            o.put("grade", rs.getString("grade"));
            o.put("n100", rs.getInt("n100"));
            o.put("n50", rs.getInt("n50"));
            o.put("nmiss", rs.getInt("nmiss"));
            o.put("play_time", rs.getString("play_time"));
            o.put("set_id", rs.getInt("set_id"));
            o.put("map_id", rs.getInt("map_id"));
            o.put("mods", rs.getInt("mods"));
            o.put("mods_str", modString(rs.getInt("mods")));
            o.put("hasReplay", new java.io.File(OSR_PATH + scoreId + ".osr").exists());
            o.put("mode", baseMode(rs.getInt("mode")));
            results.add(o);
        }
        res.type("application/json");
        return JSON.toJson(results);
    }


    private Object handleAnalysis(Request req, Response res, ShiinaRequest shiina, String scoreIdParam) throws Exception {
        int scoreId;
        try {
            scoreId = Integer.parseInt(scoreIdParam);
        } catch (NumberFormatException e) {
            return redirect(res, shiina, "/analyzer");
        }

        ResultSet rs = shiina.mysql.Query(
            "SELECT s.id, s.userid, s.mode, s.map_md5, s.acc, s.score, s.grade, s.pp, s.mods, s.max_combo, s.nmiss, s.n300, s.n100, s.n50, s.ngeki, s.nkatu, " +
            "m.id as map_id, m.title, m.artist, m.version, m.diff, m.set_id, m.od, m.cs " +
            "FROM scores s " +
            "JOIN maps m ON s.map_md5 = m.md5 " +
            "WHERE s.id = ?",
            scoreId
        );

        if (rs == null || !rs.next()) return redirect(res, shiina, "/analyzer");
        // the staff can open any score (anticheat checks), everyone else only their own
        boolean staff = shiina.loggedIn && dev.osunolimits.utils.osu.PermissionHelper.hasPrivileges(shiina.user.priv,
                dev.osunolimits.utils.osu.PermissionHelper.Privileges.MODERATOR);
        if (rs.getInt("userid") != shiina.user.id && !staff) return redirect(res, shiina, "/analyzer");
        // bancho.py keeps Relax scores as modes 4-6 and Autopilot as 8: the map and the replay are
        // the same as in the normal mode, the mods tell the analyzer about Relax and Autopilot
        int mode = baseMode(rs.getInt("mode"));
        if (mode < 0) return redirect(res, shiina, "/analyzer");
        boolean replayJson = "1".equals(req.queryParams("replay"));

        int mapId = rs.getInt("map_id");
        String mapMd5 = rs.getString("map_md5");
        int ownerId = rs.getInt("userid");
        int rawMode = rs.getInt("mode");
        float scoreAcc = rs.getFloat("acc");
        String scoreGrade = rs.getString("grade");
        float diff = rs.getFloat("diff");
        Map<String, Object> score = new HashMap<>();
        score.put("id", scoreId);
        score.put("title", rs.getString("title"));
        score.put("artist", rs.getString("artist"));
        score.put("version", rs.getString("version"));
        score.put("diff", String.format("%.2f", diff));
        score.put("set_id", rs.getInt("set_id"));
        score.put("map_id", mapId);
        score.put("acc", String.format("%.2f", rs.getFloat("acc")));
        score.put("grade", rs.getString("grade"));
        score.put("pp", String.format("%.0f", rs.getFloat("pp")));
        score.put("score", rs.getLong("score"));
        score.put("max_combo", rs.getInt("max_combo"));
        score.put("nmiss", rs.getInt("nmiss"));
        score.put("n300", rs.getInt("n300"));
        score.put("n100", rs.getInt("n100"));
        score.put("n50", rs.getInt("n50"));
        Map<String, Integer> gameCounts = new HashMap<>();
        for (String c : new String[]{"n300", "n100", "n50", "nmiss", "ngeki", "nkatu"}) gameCounts.put(c, rs.getInt(c));
        score.put("mods_str", modString(rs.getInt("mods")));
        score.put("mods", rs.getInt("mods"));
        score.put("mode", mode);
        shiina.data.put("score", score);
        shiina.data.put("scoreId", scoreId);

        File osrFile = new File(OSR_PATH + scoreId + ".osr");
        File osuFile = new File(OSU_PATH + mapId + ".osu");

        // music and background for the replay player, from the beatmap set
        String media = req.queryParams("media");
        if ("audio".equals(media) || "bg".equals(media)) {
            int setId = rs.getInt("set_id");
            release(shiina); // the download of a set can take a while
            java.nio.file.Path file = osuFile.exists()
                ? BeatmapMedia.get(setId, osuFile.getAbsolutePath(), media, App.env.get("ANALYZER_OSZ_URL"))
                : null;
            if (file == null) {
                res.status(404);
                return "";
            }
            return BeatmapMedia.serve(req, res, file);
        }

        if (replayJson && (!osrFile.exists() || !osuFile.exists())) {
            res.status(404);
            res.type("application/json");
            return "{}";
        }

        if (!osrFile.exists()) {
            shiina.data.put("error", "Replay file is not available for this score.");
            shiina.data.put("seo", new SEOBuilder("Analyzer", ""));
            return renderTemplate("analyzer/view.html", shiina, res, req);
        }

        if (!osuFile.exists()) {
            shiina.data.put("error", "Beatmap file is not available locally. Play this map again to download it.");
            shiina.data.put("seo", new SEOBuilder("Analyzer", ""));
            return renderTemplate("analyzer/view.html", shiina, res, req);
        }

        try {
            byte[] osrBytes = Files.readAllBytes(osrFile.toPath());
            OsrData osr = OsrParser.parse(osrBytes, true, mode);
            OsuData osu = OsuFileParser.parse(osuFile.getAbsolutePath());
            int nmiss = rs.getInt("nmiss");
            int mods = rs.getInt("mods");
            // converted maps (a std map played in taiko or mania) are built by the game in a way
            // the analyzer does not repeat, so only maps made for the mode are analyzed
            // catch builds its objects from osu! maps the same way as from catch maps, so converts are fine there
            if (osu.getMode() != mode && !(mode == 2 && osu.getMode() == 0)) {
                if (replayJson) {
                    res.status(404);
                    res.type("application/json");
                    return "{}";
                }
                shiina.data.put("error", "Converted maps cannot be analyzed. Only maps made for this mode are supported.");
                shiina.data.put("seo", new SEOBuilder("Analyzer", ""));
                return renderTemplate("analyzer/view.html", shiina, res, req);
            }
            AnalysisResult analysis = switch (mode) {
                case 1 -> TaikoAnalyzer.analyze(osr, osu, nmiss, mods);
                case 2 -> CatchAnalyzer.analyze(osr, osu, nmiss, mods);
                case 3 -> ManiaAnalyzer.analyze(osr, osu, nmiss, mods);
                default -> ReplayAnalyzer.analyze(osr, osu, nmiss, mods);
            };

            if (replayJson) {
                res.type("application/json");
                return ReplayPlayerData.json(mode, osr, osu, mods, analysis);
            }

            Map<String, Object> recInfo = new HashMap<>();
            List<Map<String, Object>> recommendedMaps = getRecommendedMaps(shiina, analysis, osu, mapId, diff, mode, rawMode,
                    mods, ownerId, scoreAcc, scoreGrade, recInfo);
            analysis.setRecommendedMaps(recommendedMaps);
            shiina.data.put("recInfo", recInfo);

            shiina.data.put("analysis", analysis);
            shiina.data.put("noteResultsJson", buildNoteResultsJson(analysis));
            // anticheat hints, only for the staff
            if (staff) {
                try {
                    var info = dev.osunolimits.modules.osr.LazerInfo.of(shiina.mysql, scoreId);
                    Map<String, Object> checks = AnticheatChecks.run(osr, osu, mods, analysis, mode, gameCounts,
                            info);
                    if (mode == 0 && (mods & (128 | 8192)) == 0 && info != null) {
                        var own = dev.osunolimits.modules.osr.AimHistory.compare(shiina.mysql, scoreId, ownerId, analysis);
                        if (own != null) checks.put("aimOwn", own);
                    }
                    if (mode == 0) {
                        checks.put("similar", dev.osunolimits.modules.cron.ReplayAnticheatTask.similar(shiina.mysql, scoreId,
                                mapMd5, osu, osr.getFrames(), mods, 10));
                    }
                    shiina.data.put("anticheatJson", JSON.toJson(checks));
                } catch (Exception e) {
                    log.error("Anticheat checks failed for {}: {}", scoreId, e.getMessage());
                }
            }
            shiina.data.put("hitWindowsJson", JSON.toJson(analysis.getHitWindows()));
        } catch (Exception e) {
            if (replayJson) {
                log.error("Failed to build replay data {}: {}", scoreId, e.getMessage(), e);
                res.status(500);
                res.type("application/json");
                return "{}";
            }
            log.error("Failed to analyze replay {}: {}", scoreId, e.getMessage(), e);
            // the details stay in the log: the message of an I/O error holds server paths
            shiina.data.put("error", "This replay could not be analyzed.");
        }

        shiina.data.put("seo", new SEOBuilder("Analyzer", ""));
        return renderTemplate("analyzer/view.html", shiina, res, req);
    }

    /** Star rating multiplier of the mods that change difficulty, roughly as the game's own numbers go. */
    static float modStarFactor(int mods, int mode) {
        float f = 1f;
        if ((mods & (64 | 512)) != 0) f *= 1.4f;          // DT / NC
        else if ((mods & 256) != 0) f *= 0.75f;           // HT
        if (mode == 0 || mode == 2) {
            if ((mods & 16) != 0) f *= 1.1f;              // HR
            if ((mods & 2) != 0) f *= 0.8f;               // EZ
        }
        return f;
    }

    /** The mods that change difficulty, for the label next to the stars ("DT", "HDHR" is shown as "HR"). */
    static String difficultyMods(int mods, int mode) {
        StringBuilder sb = new StringBuilder();
        if ((mods & 2) != 0 && (mode == 0 || mode == 2)) sb.append("EZ");
        if ((mods & 16) != 0 && (mode == 0 || mode == 2)) sb.append("HR");
        if ((mods & 512) != 0) sb.append("NC");
        else if ((mods & 64) != 0) sb.append("DT");
        else if ((mods & 256) != 0) sb.append("HT");
        return sb.toString();
    }

    /**
     * Maps to play next: ranked or loved maps of the same mode that the player of this score has not
     * played, around their level. The level is the stars of this score (with its mods), moved towards
     * the median of their 20 best scores when this map was far below it, a bit up when this play went
     * well and down when it did not or when timing or aim was the problem. Maps are picked for the
     * same difficulty mods, so a DT score gets maps that fit with DT. Maps somebody has already
     * passed on this server come first. The part of the map the player lost the most in (streams or
     * jumps in osu!, MapPatterns in the other modes) narrows the pick to maps of that kind.
     * recInfo gets what the page shows above the list.
     */
    private List<Map<String, Object>> getRecommendedMaps(ShiinaRequest shiina, AnalysisResult analysis, dev.osunolimits.modules.osr.OsuFileParser.OsuData osu, int currentMapId,
                                                         float currentDiff, int mode, int rawMode, int mods, int ownerId,
                                                         float acc, String grade, Map<String, Object> recInfo) {
        List<Map<String, Object>> result = new ArrayList<>();
        try {
            float factor = modStarFactor(mods, mode);
            String dmods = difficultyMods(mods, mode);
            float thisStars = currentDiff * factor;
            float center = thisStars;

            // the player's usual level: median stars (with mods) of their 20 best scores in this mode
            List<Float> best = new ArrayList<>();
            ResultSet top = shiina.mysql.Query(
                "SELECT m.diff, s.mods FROM scores s JOIN maps m ON m.md5 = s.map_md5 "
                + "WHERE s.userid = ? AND s.mode = ? AND s.status = 2 ORDER BY s.pp DESC, s.score DESC LIMIT 20",
                String.valueOf(ownerId), String.valueOf(rawMode));
            while (top != null && top.next()) best.add(top.getFloat("diff") * modStarFactor(top.getInt("mods"), mode));
            if (best.size() >= 5) {
                java.util.Collections.sort(best);
                float level = best.get(best.size() / 2);
                if (thisStars < level - 1.0f) center = level - 0.2f; // an easy map played for fun says little
            }

            List<String> wk = analysis.getWeaknesses();
            String weak = mode == 0 ? null : dev.osunolimits.modules.osr.MapPatterns.weakest(mode,
                    dev.osunolimits.modules.osr.MapPatterns.of(osu, mode, mods), analysis.getNoteResults());
            boolean failed = "F".equals(grade);
            String focus = "level";
            String target = null; // the kind of maps to look for
            if (mode == 0 && wk.contains("weak_streams")) { focus = "streams"; target = "stream"; }
            else if (mode == 0 && wk.contains("weak_jumps")) { focus = "jumps"; target = "jump"; }
            else if (mode != 0 && weak != null) { focus = weak; target = weak; }
            else if (wk.contains("unstable_timing") || wk.contains("poor_aim")) { focus = "acc"; center -= 0.4f; }
            else if (!failed && acc >= 97f) { focus = "up"; center += 0.3f; }
            else if (failed || acc < 90f) { focus = "down"; center -= 0.3f; }
            center = Math.max(0.5f, center);

            // the stars wanted with the mods of this score, turned back into stars without mods
            float lo = (center - 0.4f) / factor, hi = (center + 0.4f) / factor;
            String what = "SELECT m.id, m.title, m.artist, m.version, m.diff, m.set_id, m.bpm, ", where = String.format(java.util.Locale.US,
                " WHERE m.id != %d AND m.mode = %d AND m.diff BETWEEN %.3f AND %.3f AND m.status IN (2,5) "
                + "AND m.md5 NOT IN (SELECT map_md5 FROM scores WHERE userid = %d)", currentMapId, mode, lo, hi, ownerId);
            // Relax, Autopilot and cheat scores have modes of their own; the rest of dividing by 4 is the game mode
            String played = "SELECT s.map_md5, COUNT(DISTINCT s.userid) AS players FROM scores s JOIN users u ON u.id = s.userid "
                + "WHERE s.status > 0 AND s.mode % 4 = " + mode + " AND (u.priv & 1) <> 0 GROUP BY s.map_md5";
            List<Map<String, Object>> candidates = new ArrayList<>();
            readRecommendations(shiina.mysql.Query(what + "p.players FROM maps m JOIN (" + played + ") p ON p.map_md5 = m.md5"
                + where + " ORDER BY RAND() LIMIT 60"), candidates, factor);
            if (candidates.size() < 60) {
                List<Map<String, Object>> others = new ArrayList<>();
                readRecommendations(shiina.mysql.Query(what + "0 AS players FROM maps m" + where + " ORDER BY RAND() LIMIT 40"), others, factor);
                java.util.Set<Object> seen = new java.util.HashSet<>();
                for (Map<String, Object> m : candidates) seen.add(m.get("id"));
                for (Map<String, Object> m : others) if (seen.add(m.get("id"))) candidates.add(m);
            }
            // styles worked out from the map files; the missing ones are worked out in the background
            List<Integer> ids = new ArrayList<>();
            for (Map<String, Object> m : candidates) ids.add((Integer) m.get("id"));
            Map<Integer, String> styles = dev.osunolimits.modules.osr.MapStyleCache.known(shiina.mysql, ids);
            for (Map<String, Object> m : candidates) {
                String st = styles.get((Integer) m.get("id"));
                m.put("skillset", st == null ? "" : st);
                if (st == null) dev.osunolimits.modules.osr.MapStyleCache.request((Integer) m.get("id"));
            }
            if (target != null) {
                // the played ones are first in the list, so they are taken first here too
                for (Map<String, Object> m : candidates) if (target.equals(m.get("skillset")) && result.size() < 5) result.add(m);
                if (result.isEmpty()) focus = "level"; // none of that kind known yet at this level
            }
            // not two difficulties of one set, as long as there is something else
            for (int pass = 0; pass < 2; pass++) {
                for (Map<String, Object> m : candidates) {
                    if (result.size() >= 5) break;
                    boolean sameSet = result.stream().anyMatch(r -> r.get("set_id").equals(m.get("set_id")));
                    if (!result.contains(m) && (pass == 1 || !sameSet)) result.add(m);
                }
            }
            recInfo.put("stars", String.format(java.util.Locale.US, "%.1f", center));
            recInfo.put("mods", dmods);
            recInfo.put("focus", focus);
        } catch (Exception e) {
            log.warn("Failed to get recommended maps: {}", e.getMessage(), e);
        }
        return result;
    }

    private void readRecommendations(ResultSet rs, List<Map<String, Object>> out, float factor) throws Exception {
        while (rs != null && rs.next()) {
            Map<String, Object> m = new HashMap<>();
            m.put("id", rs.getInt("id"));
            m.put("title", rs.getString("title"));
            m.put("artist", rs.getString("artist"));
            m.put("version", rs.getString("version"));
            m.put("diff", String.format(java.util.Locale.US, "%.2f", rs.getFloat("diff") * factor));
            m.put("set_id", rs.getInt("set_id"));
            m.put("bpm", String.format(java.util.Locale.US, "%.0f", rs.getFloat("bpm")));
            m.put("skillset", "");
            m.put("players", rs.getInt("players"));
            out.add(m);
        }
    }

    public static String modString(int mods) {
        int[][] order = {{1, 0}, {2, 1}, {8, 2}, {16, 3}, {512, 4}, {64, 5}, {256, 6}, {1024, 7}, {32, 8}, {16384, 9}, {4096, 10}};
        String[] names = {"NF", "EZ", "HD", "HR", "NC", "DT", "HT", "FL", "SD", "PF", "SO"};
        StringBuilder sb = new StringBuilder();
        for (int[] m : order) {
            if ((mods & m[0]) == 0) continue;
            if (m[0] == 64 && (mods & 512) != 0) continue;
            if (m[0] == 32 && (mods & 16384) != 0) continue;
            sb.append(names[m[1]]);
        }
        return sb.toString();
    }

    public static String buildNoteResultsJson(AnalysisResult analysis) {
        List<Map<String, Object>> out = new ArrayList<>();
        boolean hasHit;
        for (var n : analysis.getNoteResults()) {
            Map<String, Object> o = new LinkedHashMap<>();
            String v = String.valueOf(n.getVerdict());
            hasHit = !(v.equals("miss") || v.equals("slider_miss") || v.equals("wrong") || v.equals("tiny_miss"));
            o.put("t", n.getNoteTimeMs());
            o.put("v", v);
            if (hasHit) o.put("te", Math.round(n.getTimingError() * 10.0) / 10.0);
            switch (analysis.getMode()) {
                case 1 -> {
                    o.put("k", n.isKat());
                    if (n.isBig()) o.put("b", true);
                }
                case 2 -> {
                    o.put("c", n.getColumn()); // 0 fruit, 1 droplet, 2 tiny droplet
                    if (n.isBig()) o.put("h", true); // hyperdash
                }
                case 3 -> {
                    o.put("c", n.getColumn());
                    if (n.isSlider()) o.put("sl", true);
                    if (n.getReleaseError() != null) o.put("re", Math.round(n.getReleaseError() * 10.0) / 10.0);
                    if (n.getTailVerdict() != null) o.put("tv", n.getTailVerdict());
                }
                default -> {
                    o.put("g", n.isInStream() ? "stream" : n.isInJump() ? "jump" : n.isInBurst() ? "burst" : "other");
                    if (n.isSlider()) o.put("sl", true);
                    if (n.getSliderResult() != null) o.put("sr", n.getSliderResult());
                    if (hasHit) o.put("ae", Math.round(n.getAimError() * 10.0) / 10.0);
                    if (hasHit && n.isAimDirected()) {
                        o.put("aa", Math.round(n.getAimAlong() * 10.0) / 10.0);
                        o.put("ac", Math.round(n.getAimAcross() * 10.0) / 10.0);
                    }
                }
            }
            out.add(o);
        }
        return JSON.toJson(out);
    }

}
