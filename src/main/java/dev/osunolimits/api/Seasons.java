package dev.osunolimits.api;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import dev.osunolimits.common.MySQL;
import lombok.Data;

/** Seasons of TSG!cheat and TSG!tilt. bancho begins and closes them, here they are only shown. */
public final class Seasons {

    public static final String CHEAT = "cheat";
    public static final String TILT = "tilt";

    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final int BEST_PLAYS = 20;
    private static final Gson GSON = new Gson();

    private Seasons() {
    }

    @Data
    public static class Season {
        private String kind;
        private int number;
        private boolean on;
        private LocalDateTime starts;
        private LocalDateTime ends;

        public String getFrom() {
            return day(starts);
        }

        /** The last day, as a season is over at midnight. */
        public String getTo() {
            return day(ends.minusMinutes(1));
        }

        public long getDaysLeft() {
            return Math.max(0, ChronoUnit.DAYS.between(LocalDateTime.now(ZoneOffset.UTC), ends));
        }

        private static String day(LocalDateTime utc) {
            return utc.atOffset(ZoneOffset.UTC).atZoneSameInstant(ZONE).format(DAY);
        }
    }

    /** A player in one of the seasons, in one mode of TSG!cheat or in TSG!tilt. */
    @Data
    public static class Line {
        private int season;
        private int mode;
        private int place;
        private int playerId;
        private String name;
        private String country;
        private int pp;
        private double acc;
        private int plays;
        private long score;
        private int nerves;
        private int title;
        private int won;
        private int lost;
        private int level;
        private int ghosts;
    }

    @Data
    public static class Play {
        private long id;
        private int playerId;
        private String player;
        private String map;
        private double pp;
        private double acc;
        private String grade;
    }

    /** The newest first, the first one is on now. Empty before the first start of bancho which knows them. */
    public static List<Season> all(MySQL mysql, String kind) throws SQLException {
        List<Season> seasons = new ArrayList<>();
        ResultSet rs = mysql.Query("SELECT `number`, `starts_at`, `ends_at`, `closed_at` IS NULL AS `now` FROM `seasons` WHERE `kind` = ? ORDER BY `number` DESC", kind);
        while (rs != null && rs.next()) {
            Season season = new Season();
            season.kind = kind;
            season.number = rs.getInt("number");
            season.on = rs.getBoolean("now");
            season.starts = rs.getObject("starts_at", LocalDateTime.class);
            season.ends = rs.getObject("ends_at", LocalDateTime.class);
            seasons.add(season);
        }
        return seasons;
    }

    public static Season current(MySQL mysql, String kind) throws SQLException {
        return all(mysql, kind).stream().filter(Season::isOn).findFirst().orElse(null);
    }

    /** A column with the season of a play `s`, null outside of TSG!cheat. */
    public static final String OF_PLAY = "IF(s.`mode` >= 12, COALESCE((SELECT MAX(n.`number`) FROM `seasons` n WHERE n.`kind` = 'cheat' AND n.`starts_at` <= s.`play_time`), 0), NULL) AS `season`";

    /** The season of a play in TSG!cheat, null for any other one. */
    public static Integer ofPlay(MySQL mysql, long scoreId) throws SQLException {
        ResultSet rs = mysql.Query("SELECT " + OF_PLAY + " FROM `scores` s WHERE s.`id` = ?", scoreId);
        return rs != null && rs.next() ? rs.getObject("season", Integer.class) : null;
    }

    /** Modes of TSG!cheat somebody has any pp in. */
    public static List<Integer> modes(MySQL mysql, Season season) throws SQLException {
        List<Integer> modes = new ArrayList<>();
        ResultSet rs = season.on
                ? mysql.Query("SELECT DISTINCT s.`mode` FROM `stats` s JOIN `users` u ON u.`id` = s.`id` WHERE s.`mode` >= 12 AND s.`pp` > 0 AND u.`priv` & 1 ORDER BY s.`mode`")
                : mysql.Query("SELECT DISTINCT `mode` FROM `season_cheat` WHERE `season` = ? AND `place` > 0 ORDER BY `mode`", season.number);
        while (rs != null && rs.next()) {
            modes.add(rs.getInt("mode"));
        }
        return modes;
    }

    public static List<Line> cheat(MySQL mysql, Season season, int mode) throws SQLException {
        String columns = "u.`id`, u.`name`, u.`country`, s.`mode`, s.`pp`, s.`acc`, s.`plays`, s.`rscore`";
        ResultSet rs = season.on
                ? mysql.Query("SELECT " + columns + ", RANK() OVER (ORDER BY s.`pp` DESC) AS `place` FROM `stats` s JOIN `users` u ON u.`id` = s.`id` "
                        + "WHERE s.`mode` = ? AND s.`pp` > 0 AND u.`priv` & 1 ORDER BY s.`pp` DESC, u.`id` LIMIT 100", mode)
                : mysql.Query("SELECT " + columns + ", s.`place` FROM `season_cheat` s JOIN `users` u ON u.`id` = s.`user_id` "
                        + "WHERE s.`season` = ? AND s.`mode` = ? AND s.`place` > 0 AND u.`priv` & 1 ORDER BY s.`place`, u.`id` LIMIT 100", season.number, mode);
        List<Line> lines = new ArrayList<>();
        while (rs != null && rs.next()) {
            Line line = who(rs, season.number);
            line.mode = rs.getInt("mode");
            pp(line, rs);
            lines.add(line);
        }
        return lines;
    }

    /** The best plays of a season, one of a player on each map. */
    public static List<Play> plays(MySQL mysql, Season season, int mode) throws SQLException {
        String query = "SELECT s.`id`, s.`pp`, s.`acc`, s.`grade`, u.`id` AS `user_id`, u.`name`, m.`artist`, m.`title`, m.`version` FROM `scores` s "
                + (season.on ? "" : "JOIN `season_scores` o ON o.`score_id` = s.`id` AND o.`season` = " + season.number + " AND o.`status` = 2 ")
                + "JOIN `users` u ON u.`id` = s.`userid` JOIN `maps` m ON m.`md5` = s.`map_md5` WHERE s.`mode` = ? AND s.`status` = "
                + (season.on ? "2" : "5") + " AND m.`status` IN (2, 3) AND u.`priv` & 1 ORDER BY s.`pp` DESC, s.`id` LIMIT " + BEST_PLAYS;
        ResultSet rs = mysql.Query(query, mode);
        List<Play> plays = new ArrayList<>();
        while (rs != null && rs.next()) {
            Play play = new Play();
            play.id = rs.getLong("id");
            play.playerId = rs.getInt("user_id");
            play.player = rs.getString("name");
            play.map = rs.getString("artist") + " - " + rs.getString("title") + " [" + rs.getString("version") + "]";
            play.pp = rs.getDouble("pp");
            play.acc = rs.getDouble("acc");
            play.grade = rs.getString("grade");
            plays.add(play);
        }
        return plays;
    }

    public static List<Line> tilt(MySQL mysql, Season season) throws SQLException {
        String duels = "(SELECT COUNT(*) FROM `duels` d WHERE (d.`challenger_id` = u.`id` OR d.`boss_id` = u.`id`) AND d.`ended_at` >= ? AND d.`ended_at` < ? AND d.`winner_id`";
        String columns = "u.`id`, u.`name`, u.`country`, " + duels + " = u.`id`) AS `won`, " + duels + " <> u.`id`) AS `lost`, ";
        List<Object> params = new ArrayList<>(List.of(sql(season.starts), sql(season.ends), sql(season.starts), sql(season.ends)));
        String query;
        if (season.on) {
            query = "SELECT " + columns + "n.`nerves`, COALESCE(s.`wins`, 0) AS `wins`, COALESCE(s.`ghosts`, '{}') AS `ghosts`, RANK() OVER (ORDER BY n.`nerves` DESC) AS `place` "
                    + "FROM `duel_nerves` n JOIN `users` u ON u.`id` = n.`user_id` LEFT JOIN `duel_story` s ON s.`user_id` = n.`user_id` "
                    + "WHERE u.`priv` & 1 ORDER BY n.`nerves` DESC, u.`id` LIMIT 100";
        } else {
            query = "SELECT " + columns + "t.`nerves`, t.`wins`, t.`ghosts`, t.`place` FROM `season_tilt` t JOIN `users` u ON u.`id` = t.`user_id` "
                    + "WHERE t.`season` = ? AND t.`place` > 0 AND u.`priv` & 1 ORDER BY t.`place`, u.`id` LIMIT 100";
            params.add(season.number);
        }
        ResultSet rs = mysql.Query(query, params.toArray());
        List<Line> lines = new ArrayList<>();
        while (rs != null && rs.next()) {
            Line line = who(rs, season.number);
            nerves(line, rs);
            line.won = rs.getInt("won");
            line.lost = rs.getInt("lost");
            lines.add(line);
        }
        return lines;
    }

    /** Past seasons of a player in one mode of TSG!cheat, the newest first. */
    public static List<Line> pastCheat(MySQL mysql, int userId, int mode) throws SQLException {
        ResultSet rs = mysql.Query("SELECT s.*, u.`id`, u.`name`, u.`country` FROM `season_cheat` s JOIN `users` u ON u.`id` = s.`user_id` "
                + "WHERE s.`user_id` = ? AND s.`mode` = ? ORDER BY s.`season` DESC", userId, mode);
        List<Line> lines = new ArrayList<>();
        while (rs != null && rs.next()) {
            Line line = who(rs, rs.getInt("season"));
            line.mode = mode;
            pp(line, rs);
            lines.add(line);
        }
        return lines;
    }

    public static List<Line> pastTilt(MySQL mysql, int userId) throws SQLException {
        ResultSet rs = mysql.Query("SELECT t.*, u.`id`, u.`name`, u.`country` FROM `season_tilt` t JOIN `users` u ON u.`id` = t.`user_id` "
                + "WHERE t.`user_id` = ? ORDER BY t.`season` DESC", userId);
        List<Line> lines = new ArrayList<>();
        while (rs != null && rs.next()) {
            Line line = who(rs, rs.getInt("season"));
            nerves(line, rs);
            lines.add(line);
        }
        return lines;
    }

    /** A time for a query. */
    static String sql(LocalDateTime time) {
        return time.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

    private static Line who(ResultSet rs, int season) throws SQLException {
        Line line = new Line();
        line.season = season;
        line.playerId = rs.getInt("id");
        line.name = rs.getString("name");
        line.country = rs.getString("country");
        line.place = rs.getInt("place");
        return line;
    }

    private static void pp(Line line, ResultSet rs) throws SQLException {
        line.pp = rs.getInt("pp");
        line.acc = rs.getDouble("acc");
        line.plays = rs.getInt("plays");
        line.score = rs.getLong("rscore");
    }

    private static void nerves(Line line, ResultSet rs) throws SQLException {
        line.nerves = rs.getInt("nerves");
        line.title = TiltStats.titleFor(line.nerves);
        line.level = TiltStats.levelFor(rs.getInt("wins"));
        Map<String, Integer> ghosts = GSON.fromJson(rs.getString("ghosts"), new TypeToken<Map<String, Integer>>() { }.getType());
        line.ghosts = ghosts.values().stream().mapToInt(Integer::intValue).sum();
    }
}
