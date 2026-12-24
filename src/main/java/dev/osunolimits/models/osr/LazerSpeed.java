package dev.osunolimits.modules.osr;

import java.sql.ResultSet;
import java.sql.SQLException;

import dev.osunolimits.common.MySQL;

/**
 * Lazer lets the player set the speed of DT, NC, HT and DC, while the mods of a score only say
 * which of them it was. While one of these is open, the analyzers count with the real speed.
 */
public final class LazerSpeed implements AutoCloseable {

    private static final ThreadLocal<Double> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<LazerInfo> INFO = new ThreadLocal<>();

    // another replay can be looked at while one is open
    private final Double before = CURRENT.get();
    private final LazerInfo infoBefore = INFO.get();

    /** speed: from {@link #of}, null when it is the usual one */
    public LazerSpeed(Double speed) {
        this(speed, null);
    }

    /** info: from {@link LazerInfo#of}, null for a score from stable */
    public LazerSpeed(Double speed, LazerInfo info) {
        CURRENT.set(speed);
        INFO.set(info);
    }

    static LazerInfo info() {
        return INFO.get();
    }

    static Double current() {
        return CURRENT.get();
    }

    /** The speed the player set, null for the usual one and for scores from stable. */
    public static Double of(MySQL mysql, long scoreId) {
        try (ResultSet rs = mysql.Query("SELECT JSON_UNQUOTE(JSON_EXTRACT(data, '$.speed')) AS speed "
                + "FROM lazer_scores WHERE score_id = ?", String.valueOf(scoreId))) {
            if (rs == null || !rs.next()) return null;
            String speed = rs.getString("speed");
            return speed == null || "null".equals(speed) ? null : Double.valueOf(speed);
        } catch (SQLException | NumberFormatException e) {
            return null; // also where bancho has no such table
        }
    }

    @Override
    public void close() {
        if (before == null) CURRENT.remove(); else CURRENT.set(before);
        if (infoBefore == null) INFO.remove(); else INFO.set(infoBefore);
    }
}
