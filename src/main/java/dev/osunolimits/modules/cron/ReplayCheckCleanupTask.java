package dev.osunolimits.modules.cron;

import java.nio.file.Files;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.modules.cron.engine.RunnableCronTask;
import dev.osunolimits.modules.osr.ReplayCheckStore;

/** Deletes the replays uploaded in /ap/replaycheck once their 30 days are over, with the .osu files only they used. */
public class ReplayCheckCleanupTask extends RunnableCronTask {

    @Override
    public void run() {
        try (MySQL mysql = Database.getConnection()) {
            long now = System.currentTimeMillis() / 1000;
            List<Integer> expired = new ArrayList<>();
            ResultSet rs = mysql.Query("SELECT id FROM sh_replay_checks WHERE expires_at < ?", now);
            while (rs != null && rs.next()) expired.add(rs.getInt("id"));
            for (int id : expired) {
                Files.deleteIfExists(ReplayCheckStore.osr(id));
                mysql.Exec("DELETE FROM sh_replay_checks WHERE id = ?", id);
            }
            Set<String> used = new HashSet<>();
            ResultSet left = mysql.Query("SELECT DISTINCT map_md5 FROM sh_replay_checks");
            while (left != null && left.next()) used.add(left.getString("map_md5"));
            ReplayCheckStore.dropUnusedOsu(used);
            if (!expired.isEmpty()) logger.info("Deleted {} expired replay checks", expired.size());
        } catch (Exception e) {
            logger.warn("Replay check cleanup failed: {}", e.getMessage());
        }
    }

    @Override
    public String getName() {
        return "ReplayCheckCleanupTask";
    }
}
