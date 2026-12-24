package dev.osunolimits.routes.ap.get;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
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
import dev.osunolimits.modules.osr.AnticheatChecks;
import dev.osunolimits.modules.osr.BeatmapMedia;
import dev.osunolimits.modules.osr.CatchAnalyzer;
import dev.osunolimits.modules.osr.ManiaAnalyzer;
import dev.osunolimits.modules.osr.OsrParser;
import dev.osunolimits.modules.osr.OsrParser.OsrData;
import dev.osunolimits.modules.osr.OsuFileParser;
import dev.osunolimits.modules.osr.OsuFileParser.OsuData;
import dev.osunolimits.modules.osr.ReplayAnalyzer;
import dev.osunolimits.modules.osr.ReplayAnalyzer.AnalysisResult;
import dev.osunolimits.modules.osr.ReplayCheckStore;
import dev.osunolimits.modules.osr.ReplayPlayerData;
import dev.osunolimits.modules.osr.TaikoAnalyzer;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.routes.get.Analyzer;
import dev.osunolimits.utils.osu.PermissionHelper;
import spark.Request;
import spark.Response;

/**
 * /ap/replaycheck: replays from outside the server, uploaded by the staff and kept 30 days.
 * Without an id the list with the upload form and the guide; with an id the analyzer page of
 * that replay (the same page as /analyzer/:score_id, with the anticheat card), which also
 * answers ?replay=1 and ?media= for its replay player.
 *
 * /ap/replays/:id is the same page for a replay a player sent to be saved as a score, with who
 * sent it, what accepting it would give and the buttons to accept or reject it.
 */
public class ReplayChecks extends Shiina {

    private static final Logger log = LoggerFactory.getLogger(ReplayChecks.class);
    private static final Gson JSON = new Gson();
    private final boolean pending;

    public ReplayChecks() {
        this(false);
    }

    /** pending: replays waiting to be saved as scores (pending_replays) */
    public ReplayChecks(boolean pending) {
        this.pending = pending;
    }

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 24);
        if (!shiina.loggedIn) {
            res.redirect("/login");
            return notFound(res, shiina);
        }
        // sent replays are reviewed by the owner, like the list of them
        if (pending ? shiina.user.id != 3 : !PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR)) {
            res.redirect("/");
            return notFound(res, shiina);
        }
        String idParam = req.params(":id");
        if (idParam == null) return list(req, res, shiina);
        if (!idParam.matches("\\d{1,9}")) return redirect(res, shiina, base());
        boolean dataRequest = req.queryParams("replay") != null || req.queryParams("media") != null || req.queryParams("download") != null;
        try {
            return view(req, res, shiina, Integer.parseInt(idParam));
        } finally {
            if (dataRequest) Analyzer.release(shiina);
        }
    }

    private String base() {
        return pending ? "/ap/replays" : "/ap/replaycheck";
    }

    private Object list(Request req, Response res, ShiinaRequest shiina) throws Exception {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        long now = System.currentTimeMillis() / 1000;
        List<Map<String, Object>> rows = new ArrayList<>();
        ResultSet rs = shiina.mysql.Query(
                "SELECT c.*, u.name AS uploader FROM sh_replay_checks c LEFT JOIN users u ON u.id = c.uploader_id "
                + "WHERE c.expires_at >= ? ORDER BY c.id DESC LIMIT 200", now);
        while (rs != null && rs.next()) {
            Map<String, Object> r = new LinkedHashMap<>();
            r.put("id", rs.getInt("id"));
            r.put("uploader", rs.getString("uploader") == null ? "?" : rs.getString("uploader"));
            r.put("uploadedAt", fmt.format(new Date(rs.getLong("uploaded_at") * 1000)));
            r.put("daysLeft", Math.max(0, (rs.getLong("expires_at") - now) / 86400));
            r.put("fileName", rs.getString("file_name"));
            r.put("note", rs.getString("note"));
            r.put("player", rs.getString("player_name"));
            r.put("map", rs.getString("map_name").isEmpty() ? rs.getString("map_md5") : rs.getString("map_name"));
            r.put("mapId", rs.getInt("map_id"));
            r.put("mode", rs.getInt("mode"));
            r.put("mods", AnticheatReports.modsString(rs.getInt("mods")));
            r.put("acc", String.format(java.util.Locale.US, "%.2f", rs.getFloat("acc")));
            r.put("nmiss", rs.getInt("nmiss"));
            r.put("combo", rs.getInt("max_combo"));
            r.put("flags", rs.getString("flags"));
            rows.add(r);
        }
        shiina.data.put("checks", rows);
        shiina.data.put("keepDays", ReplayCheckStore.KEEP_DAYS);
        String error = req.queryParamOrDefault("error", "");
        shiina.data.put("error", error.matches("toobig|empty|notosr|broken|noframes") ? error : "");
        shiina.data.put("done", "deleted".equals(req.queryParams("done")));
        return renderTemplate("ap/replaycheck.html", shiina, res, req);
    }

    private Object view(Request req, Response res, ShiinaRequest shiina, int id) throws Exception {
        ResultSet rs = shiina.mysql.Query(pending
                ? "SELECT p.*, UNIX_TIMESTAMP(p.submitted_at) AS uploaded_at, 0 AS expires_at, '' AS note, '' AS file_name, "
                + "0 AS map_id, 0 AS set_id, 0 AS game_version, 0 AS played_at, u.name AS uploader, u.creation_time "
                + "FROM pending_replays p LEFT JOIN users u ON u.id = p.userid WHERE p.id = ?"
                : "SELECT c.*, u.name AS uploader FROM sh_replay_checks c LEFT JOIN users u ON u.id = c.uploader_id WHERE c.id = ?", id);
        if (rs == null || !rs.next()) return redirect(res, shiina, base());
        boolean replayJson = "1".equals(req.queryParams("replay"));
        String media = req.queryParams("media");
        Path osrFile = pending ? pendingFile(rs.getString("osr_path")) : ReplayCheckStore.osr(id);
        String md5 = rs.getString("map_md5");
        int mode = rs.getInt("mode");
        int mods = rs.getInt("mods");

        if ("1".equals(req.queryParams("download"))) {
            if (!Files.isReadable(osrFile)) { res.status(404); return ""; }
            String name = rs.getString("player_name").replaceAll("[^A-Za-z0-9_ .\\[\\]-]", "_");
            byte[] bytes = Files.readAllBytes(osrFile);
            res.raw().setContentType("application/octet-stream");
            res.raw().setHeader("Content-Disposition", "attachment; filename=\"check_" + id + "_" + name + ".osr\"");
            res.raw().setContentLength(bytes.length);
            res.raw().getOutputStream().write(bytes);
            res.raw().getOutputStream().flush();
            return "";
        }

        // the map: the row may not have it when bancho did not know it at upload time
        ReplayCheckStore.MapInfo map = null;
        if (rs.getInt("map_id") > 0) {
            map = new ReplayCheckStore.MapInfo(rs.getInt("map_id"), rs.getInt("set_id"), "", "", "", 0f);
        }
        ReplayCheckStore.MapInfo full = ReplayCheckStore.findMap(shiina.mysql, md5);
        if (full != null) {
            map = full;
            if (!pending && rs.getInt("map_id") != full.id()) {
                shiina.mysql.Exec("UPDATE sh_replay_checks SET map_id = ?, set_id = ?, map_name = ? WHERE id = ?",
                        full.id(), full.setId(), full.name(), id);
            }
        }

        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        Map<String, Object> upload = new HashMap<>();
        upload.put("id", id);
        upload.put("player", rs.getString("player_name"));
        upload.put("uploader", rs.getString("uploader") == null ? "?" : rs.getString("uploader"));
        upload.put("uploadedAt", fmt.format(new Date(rs.getLong("uploaded_at") * 1000)));
        upload.put("daysLeft", Math.max(0, (rs.getLong("expires_at") - System.currentTimeMillis() / 1000) / 86400));
        upload.put("note", rs.getString("note"));
        upload.put("fileName", rs.getString("file_name"));
        upload.put("gameVersion", rs.getInt("game_version"));
        long played = rs.getLong("played_at");
        // .NET ticks (100 ns since year 1) as osu! writes them
        upload.put("playedAt", played > 621355968000000000L
                ? fmt.format(new Date((played - 621355968000000000L) / 10000)) : "");
        upload.put("md5", md5);
        OsrData header = Files.isReadable(osrFile) ? header(osrFile) : null;
        if (pending) {
            shiina.data.put("review", ReplayReview.of(rs, id, header));
        } else {
            shiina.data.put("upload", upload);
        }

        Map<String, Object> score = new HashMap<>();
        score.put("id", 0);
        score.put("title", map != null && full != null ? full.title() : md5);
        score.put("artist", map != null && full != null ? full.artist() : "?");
        score.put("version", map != null && full != null ? full.version() : "?");
        score.put("diff", String.format("%.2f", map != null && full != null ? full.diff() : 0f));
        score.put("set_id", map != null ? map.setId() : 0);
        score.put("map_id", map != null ? map.id() : 0);
        score.put("acc", String.format("%.2f", rs.getFloat("acc")));
        score.put("grade", "");
        score.put("pp", "");
        score.put("score", rs.getInt("score"));
        score.put("max_combo", rs.getInt("max_combo"));
        score.put("nmiss", rs.getInt("nmiss"));
        score.put("n300", rs.getInt("n300"));
        score.put("n100", rs.getInt("n100"));
        score.put("n50", rs.getInt("n50"));
        List<String> lazerMods = header == null ? List.of() : dev.osunolimits.modules.osr.LazerFile.labels(header);
        score.put("mods_str", lazerMods.isEmpty() ? Analyzer.modString(mods) : String.join(", ", lazerMods));
        score.put("mods", mods);
        score.put("mode", mode);
        shiina.data.put("score", score);
        Map<String, Integer> gameCounts = new HashMap<>();
        for (String c : new String[]{"n300", "n100", "n50", "nmiss", "ngeki", "nkatu"}) gameCounts.put(c, rs.getInt(c));
        int nmiss = rs.getInt("nmiss");
        shiina.data.put("backUrl", base());
        shiina.data.put("rpBaseUrl", base() + "/" + id);
        shiina.data.put("seo", new SEOBuilder("Replay check", ""));

        if (!Files.isReadable(osrFile)) {
            if (replayJson || media != null) { res.status(404); return "{}"; }
            shiina.data.put("error", "Replay file is not available for this score.");
            return renderTemplate("analyzer/view.html", shiina, res, req);
        }
        if (map == null) {
            if (replayJson || media != null) { res.status(404); return "{}"; }
            shiina.data.put("error", "The map of this replay is not known to the server or to osu!.");
            return renderTemplate("analyzer/view.html", shiina, res, req);
        }
        Analyzer.release(shiina); // the .osu download can take a while
        Path osuFile = ReplayCheckStore.osuFile(map, md5);
        if (osuFile == null) {
            if (replayJson || media != null) { res.status(404); return "{}"; }
            shiina.data.put("error", "The beatmap file for this replay could not be found. The map may have been updated since the replay was played.");
            return renderTemplate("analyzer/view.html", shiina, res, req);
        }

        if ("audio".equals(media) || "bg".equals(media)) {
            Path file = BeatmapMedia.get(map.setId(), osuFile.toAbsolutePath().toString(), media, App.env.get("ANALYZER_OSZ_URL"));
            if (file == null) { res.status(404); return ""; }
            return BeatmapMedia.serve(req, res, file);
        }

        // DT and HT at a speed of their own, known only from the end of the file
        var info = header == null ? null : dev.osunolimits.modules.osr.LazerFile.info(header);
        try (var speed = new dev.osunolimits.modules.osr.LazerSpeed(
                header == null ? null : dev.osunolimits.modules.osr.LazerFile.speed(header), info)) {
            OsrData osr = OsrParser.parse(Files.readAllBytes(osrFile), true);
            OsuData osu = OsuFileParser.parse(osuFile.toAbsolutePath().toString());
            if (osu.getMode() != mode && !(mode == 2 && osu.getMode() == 0)) {
                if (replayJson) { res.status(404); res.type("application/json"); return "{}"; }
                shiina.data.put("error", "Converted maps cannot be analyzed. Only maps made for this mode are supported.");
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
            shiina.data.put("analysis", analysis);
            shiina.data.put("noteResultsJson", Analyzer.buildNoteResultsJson(analysis));
            shiina.data.put("hitWindowsJson", JSON.toJson(analysis.getHitWindows()));
            try (dev.osunolimits.common.MySQL mysql = dev.osunolimits.common.Database.getConnection()) {
                Map<String, Object> checks = AnticheatChecks.run(osr, osu, mods, analysis, mode, gameCounts, info);
                if (mode == 0) {
                    // the same replay or a copy of it may be on the server already
                    checks.put("similar", dev.osunolimits.modules.cron.ReplayAnticheatTask.similar(mysql, 0, md5,
                            osu, osr.getFrames(), mods, 10));
                }
                shiina.data.put("anticheatJson", JSON.toJson(checks));
                String flags = AnticheatChecks.suspiciousSummary(checks);
                if (flags.length() > 1000) flags = flags.substring(0, 1000);
                if (!pending) mysql.Exec("UPDATE sh_replay_checks SET flags = ? WHERE id = ?", flags.isEmpty() ? "-" : flags, id);
            } catch (Exception e) {
                log.error("Anticheat checks failed for replay check {}: {}", id, e.getMessage());
            }
        } catch (Exception e) {
            if (replayJson) {
                log.error("Failed to build replay data for replay check {}: {}", id, e.getMessage(), e);
                res.status(500);
                res.type("application/json");
                return "{}";
            }
            log.error("Failed to analyze replay check {}: {}", id, e.getMessage(), e);
            shiina.data.put("error", "This replay could not be analyzed.");
        }
        return renderTemplate("analyzer/view.html", shiina, res, req);
    }

    /** The files are always looked for in the folder of bancho, whatever the row says. */
    private static Path pendingFile(String path) {
        return Path.of(dev.osunolimits.utils.BanchoData.pendingReplays()).resolve(Path.of(path).getFileName());
    }

    private static OsrData header(Path osr) {
        try {
            return OsrParser.parse(Files.readAllBytes(osr));
        } catch (Exception e) {
            return null; // the analysis says what is wrong with it
        }
    }
}
