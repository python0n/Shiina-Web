package dev.osunolimits.modules.training;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.modules.osr.LazerInfo;
import dev.osunolimits.modules.osr.LazerSpeed;
import dev.osunolimits.modules.osr.OsrParser;
import dev.osunolimits.modules.osr.OsuFileParser;
import dev.osunolimits.modules.osr.ReplayAnalyzer;
import dev.osunolimits.utils.BanchoData;

/**
 * Measures of passed osu! plays (PlayMeasure), worked out once from the replay and kept in sh_training_plays.
 * Plays without a usable replay are kept with no data, so that they are not tried again.
 *
 * It happens in the background when somebody opens the training center: their plays first, then those of
 * everybody else, because a profile is compared with the whole server.
 */
public final class TrainingStore {

    private static final Logger log = LoggerFactory.getLogger(TrainingStore.class);
    /** Easy, Half Time, Relax and Autopilot are another kind of playing */
    private static final int OTHER_MODS = 2 | 256 | 128 | 8192;
    static final String PLAYS = "FROM scores s JOIN maps m ON m.md5 = s.map_md5 JOIN users u ON u.id = s.userid "
            + "WHERE s.mode = 0 AND m.mode = 0 AND s.status IN (1, 2, 3) AND (s.mods & " + OTHER_MODS + ") = 0 AND (u.priv & 1) = 1 ";
    private static final int EVERYBODY = 0, AT_ONCE = 200;
    private static final long EVERYBODY_AGAIN_MS = 3600_000;

    private static final Set<Integer> WAITING = ConcurrentHashMap.newKeySet();
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "training");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static volatile long everybodyDone;

    private TrainingStore() {}

    private record Todo(long id, int user, int mods, int misses, int map, String when) {}

    public static void request(int userId) {
        submit(userId);
        if (System.currentTimeMillis() - everybodyDone > EVERYBODY_AGAIN_MS) submit(EVERYBODY);
    }

    private static void submit(int who) {
        if (!WAITING.add(who)) return;
        WORKER.submit(() -> {
            try {
                fill(who);
                if (who == EVERYBODY) everybodyDone = System.currentTimeMillis();
            } catch (Exception e) {
                log.warn("Measuring plays failed: {}", e.getMessage(), e);
            } finally {
                WAITING.remove(who);
            }
        });
    }

    /** the connection goes back between the parts: measuring thousands of plays takes minutes */
    private static void fill(int who) throws Exception {
        int done = 0;
        while (true) {
            List<Todo> todo = new ArrayList<>();
            try (MySQL mysql = Database.getConnection()) {
                ResultSet rs = mysql.Query("SELECT s.id, s.userid, s.mods, s.nmiss, m.id AS map_id, s.play_time " + PLAYS
                        // the replay is written right after the score
                        + "AND s.play_time < NOW() - INTERVAL 30 SECOND AND (? = 0 OR s.userid = ?) "
                        + "AND NOT EXISTS (SELECT 1 FROM sh_training_plays t WHERE t.score_id = s.id) "
                        + "ORDER BY s.id DESC LIMIT " + AT_ONCE, who, who);
                if (rs == null) return;
                while (rs.next()) todo.add(new Todo(rs.getLong("id"), rs.getInt("userid"), rs.getInt("mods"),
                        rs.getInt("nmiss"), rs.getInt("map_id"), rs.getString("play_time")));
                for (Todo t : todo) {
                    PlayMeasure m = measure(mysql, t);
                    if (mysql.Exec("INSERT IGNORE INTO sh_training_plays (score_id, user_id, played_at, data) "
                            + "VALUES (?, ?, ?, NULLIF(?, ''))", t.id(), t.user(), t.when(), m == null ? "" : m.save()) < 0) return;
                }
            }
            done += todo.size();
            if (todo.size() < AT_ONCE) break;
        }
        if (done > 0) log.info("Measured {} plays of {}", done, who == EVERYBODY ? "everybody" : "player " + who);
    }

    private static PlayMeasure measure(MySQL mysql, Todo t) {
        Path replay = Path.of(BanchoData.replays() + t.id() + ".osr"), map = Path.of(BanchoData.beatmaps() + t.map() + ".osu");
        if (!Files.isReadable(replay) || !Files.isReadable(map)) return null;
        LazerInfo info = LazerInfo.of(mysql, t.id());
        try (LazerSpeed lazer = new LazerSpeed(LazerSpeed.of(mysql, t.id()), info)) {
            var osu = OsuFileParser.parse(map.toString());
            if (osu.getMode() != 0) return null;
            var osr = OsrParser.parse(Files.readAllBytes(replay), true, 0);
            return PlayMeasure.of(osu, ReplayAnalyzer.analyze(osr, osu, t.misses(), t.mods()), t.mods(), t.misses(),
                    info != null && !info.classic());
        } catch (Exception | StackOverflowError e) {
            log.debug("Play {} could not be measured: {}", t.id(), e.toString());
            return null;
        }
    }

    /** how many plays of the player are measured already, and how many there are */
    public static int[] progress(MySQL mysql, int userId) throws Exception {
        ResultSet rs = mysql.Query("SELECT COUNT(*) AS n, COUNT(t.score_id) AS done FROM (SELECT s.id " + PLAYS
                + "AND s.userid = ?) p LEFT JOIN sh_training_plays t ON t.score_id = p.id", userId);
        return rs != null && rs.next() ? new int[]{rs.getInt("done"), rs.getInt("n")} : new int[]{0, 0};
    }

    /** measured plays of the player, the oldest first */
    public static List<SkillProfile.Play> plays(MySQL mysql, int userId) throws Exception {
        List<SkillProfile.Play> out = new ArrayList<>();
        ResultSet rs = mysql.Query("SELECT UNIX_TIMESTAMP(played_at) AS at, data FROM sh_training_plays "
                + "WHERE user_id = ? AND data IS NOT NULL ORDER BY played_at", userId);
        while (rs != null && rs.next()) {
            PlayMeasure m = PlayMeasure.read(rs.getString("data"));
            if (m != null) out.add(new SkillProfile.Play(rs.getLong("at"), m));
        }
        return out;
    }

    /** every try, also the failed ones, the oldest first */
    public static List<SkillProfile.Try> tries(MySQL mysql, int userId) throws Exception {
        List<SkillProfile.Try> out = new ArrayList<>();
        ResultSet rs = mysql.Query("SELECT UNIX_TIMESTAMP(s.play_time) AS at, m.id AS map_id, s.status > 0 AS passed "
                + "FROM scores s JOIN maps m ON m.md5 = s.map_md5 WHERE s.mode = 0 AND s.userid = ? ORDER BY s.play_time, s.id", userId);
        while (rs != null && rs.next()) out.add(new SkillProfile.Try(rs.getLong("at"), rs.getInt("map_id"), rs.getBoolean("passed")));
        return out;
    }

    /** the sums of every other player */
    public static List<PlayMeasure> others(MySQL mysql, int userId) throws Exception {
        Map<Integer, PlayMeasure> sums = new HashMap<>();
        ResultSet rs = mysql.Query("SELECT user_id, data FROM sh_training_plays t JOIN users u ON u.id = t.user_id "
                + "WHERE t.data IS NOT NULL AND t.user_id <> ? AND (u.priv & 1) = 1", userId);
        while (rs != null && rs.next()) {
            PlayMeasure m = PlayMeasure.read(rs.getString("data"));
            if (m != null) sums.computeIfAbsent(rs.getInt("user_id"), k -> PlayMeasure.empty()).add(m);
        }
        return new ArrayList<>(sums.values());
    }
}
