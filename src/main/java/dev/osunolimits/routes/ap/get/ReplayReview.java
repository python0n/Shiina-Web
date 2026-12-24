package dev.osunolimits.routes.ap.get;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.osunolimits.modules.osr.LazerFile;
import dev.osunolimits.modules.osr.OsrParser.OsrData;

/** Who sent a replay and whose it is, for the panel; the file itself says more than the list used to show. */
final class ReplayReview {

    private static final long UNIX_TICKS = 621355968000000000L;

    private ReplayReview() {}

    /** row: of pending_replays with uploader and creation_time; osr: null when the file is gone */
    static Map<String, Object> of(ResultSet row, long id, OsrData osr) throws SQLException {
        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        Map<String, Object> r = new LinkedHashMap<>();
        String uploader = row.getString("uploader") == null ? "#" + row.getInt("userid") : row.getString("uploader");
        String player = row.getString("player_name") == null ? "" : row.getString("player_name");
        r.put("id", id);
        r.put("status", row.getInt("status"));
        r.put("scoreId", row.getLong("score_id"));
        r.put("userId", row.getInt("userid"));
        r.put("uploader", uploader);
        r.put("player", player);
        r.put("otherPlayer", !same(uploader, player));
        r.put("sentAt", fmt.format(new Date(row.getLong("uploaded_at") * 1000)));
        r.put("client", osr == null ? "" : LazerFile.client(osr));
        r.put("mods", osr == null ? List.of() : LazerFile.labels(osr));
        r.put("cheat", osr != null && LazerFile.cheat(osr));
        long played = osr == null || osr.getTimestamp() <= UNIX_TICKS ? 0 : (osr.getTimestamp() - UNIX_TICKS) / 10000;
        r.put("playedAt", played == 0 ? "" : fmt.format(new Date(played)));
        r.put("beforeAccount", played > 0 && played / 1000 < row.getLong("creation_time"));
        return r;
    }

    /** Names are the same to osu! with a space or "_" and in any case. */
    static boolean same(String a, String b) {
        return a.replace(' ', '_').toLowerCase(Locale.ROOT).equals(b.replace(' ', '_').toLowerCase(Locale.ROOT));
    }
}
