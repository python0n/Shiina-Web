package dev.osunolimits.routes.ap.post;

import java.nio.file.Files;

import javax.servlet.MultipartConfigElement;
import javax.servlet.http.Part;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.osr.OsrParser;
import dev.osunolimits.modules.osr.OsrParser.OsrData;
import dev.osunolimits.modules.osr.ReplayCheckStore;
import dev.osunolimits.utils.osu.PermissionHelper;
import spark.Request;
import spark.Response;

/**
 * Upload of a replay from outside the server for the analyzer (/ap/replaycheck), and deleting
 * one before its 30 days are over. Nothing here touches scores: the replay only gets a row in
 * sh_replay_checks and a file in data/replay-checks.
 */
public class HandleReplayCheck extends Shiina {

    private static final Logger log = LoggerFactory.getLogger(HandleReplayCheck.class);
    private final boolean delete;

    public HandleReplayCheck(boolean delete) {
        this.delete = delete;
    }

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        if (!shiina.loggedIn
                || !PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR)) {
            res.status(403);
            return redirect(res, shiina, "/");
        }
        return delete ? delete(req, res, shiina) : upload(req, res, shiina);
    }

    private Object delete(Request req, Response res, ShiinaRequest shiina) throws Exception {
        String idStr = req.queryParamOrDefault("id", "");
        if (idStr.matches("\\d{1,9}")) {
            int id = Integer.parseInt(idStr);
            Files.deleteIfExists(ReplayCheckStore.osr(id));
            shiina.mysql.Exec("DELETE FROM sh_replay_checks WHERE id = ?", id);
        }
        return redirect(res, shiina, "/ap/replaycheck?done=deleted");
    }

    private Object upload(Request req, Response res, ShiinaRequest shiina) throws Exception {
        req.raw().setAttribute("org.eclipse.jetty.multipartConfig", new MultipartConfigElement(
                "/tmp", ReplayCheckStore.MAX_SIZE, ReplayCheckStore.MAX_SIZE + 4096, (int) ReplayCheckStore.MAX_SIZE));
        Part part;
        try {
            part = req.raw().getPart("replay");
        } catch (Exception e) {
            return back(res, shiina, "toobig");
        }
        if (part == null || part.getSize() == 0) return back(res, shiina, "empty");
        if (part.getSize() > ReplayCheckStore.MAX_SIZE) return back(res, shiina, "toobig");
        String fileName = part.getSubmittedFileName() == null ? "" : part.getSubmittedFileName();
        if (!fileName.toLowerCase().endsWith(".osr")) return back(res, shiina, "notosr");
        String note = req.raw().getParameter("note");
        note = note == null ? "" : note.trim();
        if (note.length() > 255) note = note.substring(0, 255);
        if (fileName.length() > 255) fileName = fileName.substring(fileName.length() - 255);

        byte[] bytes = part.getInputStream().readAllBytes();
        OsrData osr;
        try {
            osr = OsrParser.parse(bytes, true);
        } catch (Exception e) {
            return back(res, shiina, "broken");
        }
        if (!ReplayCheckStore.isMd5(osr.getMapMd5()) || osr.getMode() < 0 || osr.getMode() > 3) return back(res, shiina, "broken");
        if (osr.getFrames().isEmpty()) return back(res, shiina, "noframes");

        // the map is looked up now (bancho asks osu! for maps the server does not have yet), so the
        // list shows its name; the .osu file is fetched when the analysis is first opened
        ReplayCheckStore.MapInfo map = ReplayCheckStore.findMap(shiina.mysql, osr.getMapMd5());
        long now = System.currentTimeMillis() / 1000;
        int id = shiina.mysql.Exec(
                "INSERT INTO sh_replay_checks (uploader_id, uploaded_at, expires_at, file_name, note, player_name, map_md5, "
                + "map_id, map_name, set_id, mode, mods, score, max_combo, acc, n300, n100, n50, nmiss, ngeki, nkatu, "
                + "game_version, played_at, replay_md5) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                shiina.user.id, now, now + ReplayCheckStore.KEEP_DAYS * 86400L, fileName, note,
                osr.getPlayerName() == null ? "" : osr.getPlayerName(), osr.getMapMd5(),
                map == null ? 0 : map.id(), map == null ? "" : map.name(), map == null ? 0 : map.setId(),
                osr.getMode(), osr.getMods(), osr.getScore(), osr.getMaxCombo(), (double) osr.getAcc(),
                osr.getN300(), osr.getN100(), osr.getN50(), osr.getNmiss(), osr.getNgeki(), osr.getNkatu(),
                osr.getGameVersion(), osr.getTimestamp(), osr.getReplayMd5() == null ? "" : osr.getReplayMd5());
        if (id <= 0) return back(res, shiina, "broken");
        Files.createDirectories(ReplayCheckStore.dir());
        Files.write(ReplayCheckStore.osr(id), bytes);
        log.info("Replay check {} uploaded by {} ({}, map {})", id, shiina.user.name, osr.getPlayerName(), osr.getMapMd5());
        // the anticheat checks run when the analysis is opened; the list shows them after that
        return redirect(res, shiina, "/ap/replaycheck/" + id);
    }

    private Object back(Response res, ShiinaRequest shiina, String error) {
        return redirect(res, shiina, "/ap/replaycheck?error=" + error);
    }
}
