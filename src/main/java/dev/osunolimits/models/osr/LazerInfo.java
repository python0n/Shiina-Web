package dev.osunolimits.modules.osr;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.SQLException;

import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;

/**
 * What the server knows about a play from lazer besides its replay.
 *
 * pace: how fast the song went by the clock of the server, 1.0 when as fast as the mods say;
 * null for scores from before it was measured and for very short plays.
 * knownClient: whether the game was one of our builds, null when not known.
 * classic: played with the Classic mod, which judges notes the way stable does.
 * exact: false for a .osr file from outside of the server, where the speed set by the player
 * and the mods of lazer are not known.
 */
public record LazerInfo(Double pace, Boolean knownClient, boolean classic, boolean exact) {

    public static final LazerInfo FILE = new LazerInfo(null, null, false, false);

    /** null for a score from stable, also where bancho has no lazer_scores table */
    public static LazerInfo of(MySQL mysql, long scoreId) {
        try (ResultSet rs = mysql.Query("SELECT JSON_UNQUOTE(JSON_EXTRACT(data, '$.pace')) AS pace, "
                + "JSON_UNQUOTE(JSON_EXTRACT(data, '$.client')) AS client, "
                + "JSON_CONTAINS(data, '{\"acronym\": \"CL\"}', '$.mods') AS classic "
                + "FROM lazer_scores WHERE score_id = ?", String.valueOf(scoreId))) {
            if (rs == null || !rs.next()) return null;
            String pace = rs.getString("pace"), client = rs.getString("client");
            return new LazerInfo(pace == null || "null".equals(pace) ? null : Double.valueOf(pace),
                    client == null || "null".equals(client) ? null : known(client),
                    rs.getInt("classic") == 1, true);
        } catch (SQLException | NumberFormatException e) {
            return null;
        }
    }

    /** LAZER_CLIENTS in .env: a text file with a line "version hash" for every published build. */
    private static Boolean known(String hash) {
        String file = App.env.get("LAZER_CLIENTS");
        if (file == null || file.isBlank()) return null;
        try {
            return Files.readAllLines(Path.of(file)).stream().anyMatch(line -> line.strip().endsWith(hash));
        } catch (IOException e) {
            return null;
        }
    }
}
