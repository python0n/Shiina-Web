package dev.osunolimits.modules.training;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.google.gson.Gson;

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

    private static final Set<Integer> WAITING = ConcurrentHashMap.newKeySet(), ANSWERING = ConcurrentHashMap.newKeySet();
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
                boolean finished = fill(who);
                if (who == EVERYBODY && finished) everybodyDone = System.currentTimeMillis();
            } catch (Exception e) {
                log.warn("Measuring plays failed: {}", e.getMessage(), e);
                if (who == EVERYBODY) everybodyDone = System.currentTimeMillis();
            } finally {
                WAITING.remove(who);
            }
            if (who == EVERYBODY && everybodyDone < System.currentTimeMillis() - EVERYBODY_AGAIN_MS) submit(EVERYBODY);
        });
    }

    /** Profiles for the game: bancho asks for them in training_profiles, together with plays the game has sent. */
    public static void answerTheGame() {
        ScheduledExecutorService watcher = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "training-game");
            t.setDaemon(true);
            return t;
        });
        watcher.scheduleWithFixedDelay(() -> {
            try (MySQL mysql = Database.getConnection()) {
                ResultSet rs = mysql.Query("SELECT user_id FROM training_profiles WHERE made_at IS NULL OR made_at < asked_at LIMIT 20");
                while (rs != null && rs.next()) answer(rs.getInt("user_id"));
            } catch (Exception e) {
                log.warn("Profiles for the game failed: {}", e.getMessage());
            }
        }, 5, 3, TimeUnit.SECONDS);
    }

    private static void answer(int userId) {
        if (!ANSWERING.add(userId)) return;
        submit(userId);
        WORKER.submit(() -> {
            try (MySQL mysql = Database.getConnection()) {
                ResultSet rs = mysql.Query("SELECT CAST(asked_at AS CHAR) AS asked FROM training_profiles WHERE user_id = ?", userId);
                if (rs == null || !rs.next()) return;
                String asked = rs.getString("asked");
                Map<String, Object> profile = profile(mysql, userId);
                if (profile == null) profile = Map.of("plays", plays(mysql, userId).size());
                // when the game asked once more in the meantime, it gets another answer
                mysql.Exec("UPDATE training_profiles SET data = ?, made_at = ? WHERE user_id = ?", new Gson().toJson(profile), asked, userId);
            } catch (Exception e) {
                log.warn("Profile of player {} for the game failed: {}", userId, e.getMessage(), e);
            } finally {
                ANSWERING.remove(userId);
            }
        });
        if (System.currentTimeMillis() - everybodyDone > EVERYBODY_AGAIN_MS) submit(EVERYBODY);
    }

    /** null as long as there is too little to say */
    public static Map<String, Object> profile(MySQL mysql, int userId) throws Exception {
        return SkillProfile.build(plays(mysql, userId), tries(mysql, userId), others(mysql, userId), playcounts(mysql, userId),
                System.currentTimeMillis() / 1000, ZoneId.systemDefault());
    }

    /** the connection goes back between the parts: measuring thousands of plays takes minutes */
    private static boolean fill(int who) throws Exception {
        int done = 0;
        while (true) {
            // somebody is waiting for their own plays or profile
            if (who == EVERYBODY && done > 0 && (WAITING.size() > 1 || !ANSWERING.isEmpty())) return false;
            List<Todo> todo = new ArrayList<>();
            try (MySQL mysql = Database.getConnection()) {
                ResultSet rs = mysql.Query("SELECT s.id, s.userid, s.mods, s.nmiss, m.id AS map_id, s.play_time " + PLAYS
                        // the replay is written right after the score
                        + "AND s.play_time < NOW() - INTERVAL 30 SECOND AND (? = 0 OR s.userid = ?) "
                        + "AND NOT EXISTS (SELECT 1 FROM sh_training_plays t WHERE t.score_id = s.id) "
                        + "ORDER BY s.id DESC LIMIT " + AT_ONCE, who, who);
                if (rs == null) return true;
                while (rs.next()) todo.add(new Todo(rs.getLong("id"), rs.getInt("userid"), rs.getInt("mods"),
                        rs.getInt("nmiss"), rs.getInt("map_id"), rs.getString("play_time")));
                for (Todo t : todo) {
                    PlayMeasure m = measure(mysql, t);
                    if (mysql.Exec("INSERT IGNORE INTO sh_training_plays (score_id, user_id, played_at, data) "
                            + "VALUES (?, ?, ?, NULLIF(?, ''))", t.id(), t.user(), t.when(), m == null ? "" : m.save()) < 0) return true;
                }
            }
            done += todo.size();
            if (todo.size() < AT_ONCE) break;
        }
        if (done > 0) log.info("Measured {} plays of {}", done, who == EVERYBODY ? "everybody" : "player " + who);
        return true;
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

    /** plays on the official server in every month the player typed in */
    public static TreeMap<YearMonth, Integer> playcounts(MySQL mysql, int userId) throws Exception {
        TreeMap<YearMonth, Integer> out = new TreeMap<>();
        ResultSet rs = mysql.Query("SELECT month, plays FROM training_playcounts WHERE user_id = ?", userId);
        while (rs != null && rs.next()) out.put(YearMonth.parse(rs.getString("month")), rs.getInt("plays"));
        return out;
    }

    /** how many plays came from the computer of the player */
    public static int imported(MySQL mysql, int userId) throws Exception {
        ResultSet rs = mysql.Query("SELECT COUNT(data) AS n FROM training_imports WHERE user_id = ?", userId);
        return rs != null && rs.next() ? rs.getInt("n") : 0;
    }

    /** measured plays of the player from the server and from their computer, the oldest first */
    public static List<SkillProfile.Play> plays(MySQL mysql, int userId) throws Exception {
        List<SkillProfile.Play> out = new ArrayList<>();
        ResultSet rs = mysql.Query("SELECT UNIX_TIMESTAMP(played_at) AS at, data, 0 AS imported FROM sh_training_plays "
                + "WHERE user_id = ? AND data IS NOT NULL UNION ALL "
                + "SELECT UNIX_TIMESTAMP(played_at), data, 1 FROM training_imports "
                + "WHERE user_id = ? AND data IS NOT NULL ORDER BY 1", userId, userId);
        while (rs != null && rs.next()) {
            PlayMeasure m = PlayMeasure.read(rs.getString("data"));
            if (m != null) out.add(new SkillProfile.Play(rs.getLong("at"), m, rs.getBoolean("imported")));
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

    /** the sums of every other player, only of plays the server measured itself */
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
