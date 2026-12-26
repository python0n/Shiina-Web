package dev.osunolimits.modules.utils;

import java.sql.ResultSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;
import dev.osunolimits.main.App;
import dev.osunolimits.models.UserInfoObject;
import dev.osunolimits.plugins.events.actions.OnAccountDeletionEvent;

public class AccountDeletion {

    private MySQL mysql;
    private static Logger logger = LoggerFactory.getLogger("AccountDeletion");

    public AccountDeletion() {
        this.mysql = Database.getConnection();
    }

    public AccountDeletion(MySQL mysql) {
        this.mysql = mysql;
    }

    public void deleteAccount(int userId) throws Exception {
        // Delete all sessions
        SessionBuilder.deleteAllSessions(userId);

        // 8: Autopilot, 12-18: TSG!cheat
        final int[] modes = {0, 1, 2, 3, 4, 5, 6, 8, 12, 13, 14, 15, 16, 17, 18};
        for (int i : modes) {
            App.jedisPool.zrem("bancho:leaderboard:" + i, String.valueOf(userId));
        }

        ResultSet getUserCountryRs = mysql.Query("SELECT country FROM users WHERE id = ?", userId);
        getUserCountryRs.next();
        String country = getUserCountryRs.getString("country");

        for (int i : modes) {
            App.jedisPool.zrem("bancho:leaderboard:" + i + ":" + country, String.valueOf(userId));
        }

        UserInfoObject userInfo = new UserInfoObject(userId);
        new OnAccountDeletionEvent(userInfo).callListeners();
        App.jedisPool.del("shiina:user:" + userId);
        if (dev.osunolimits.modules.videos.Recorder.available()) {
            try {
                dev.osunolimits.modules.videos.Recorder.reset(userId, true);
            } catch (dev.osunolimits.modules.videos.Recorder.RecorderException e) {
                logger.warn("Videos of {} were not deleted: {}", userId, e.getMessage());
            }
        }

        try {
            // files on disk: avatar, replays of the player's scores, pending replays
            dev.osunolimits.modules.pubsubs.SyncedAction.removeProfilePicture(userId);
            try (ResultSet replayRs = mysql.Query("SELECT `id` FROM `scores` WHERE `userid` = ?", userId)) {
                while (replayRs != null && replayRs.next()) {
                    deleteQuietly(new java.io.File(dev.osunolimits.utils.BanchoData.replays(), replayRs.getLong("id") + ".osr"));
                }
            }
            try (ResultSet pendingRs = mysql.Query("SELECT `osr_path` FROM `pending_replays` WHERE `userid` = ?", userId)) {
                while (pendingRs != null && pendingRs.next()) {
                    String osrPath = pendingRs.getString("osr_path");
                    if (osrPath != null) {
                        // only the file name is trusted, the folder is always bancho's pending folder
                        deleteQuietly(new java.io.File(dev.osunolimits.utils.BanchoData.pendingReplays(),
                                new java.io.File(osrPath).getName()));
                    }
                }
            }

            // Delete from all related tables
            mysql.Exec("DELETE FROM `pending_replays` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `notifications` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `user_badges` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `sh_user_socials` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `map_requests` WHERE `player_id` = ?", userId);
            // a restricted account keeps its hardware hashes for a year (see the rules), so the
            // restriction can't be dodged by deleting the account and registering again
            mysql.Exec("INSERT INTO `sh_restricted_hashes` (`former_user_id`, `former_name`, `uninstall_id`, `disk_serial`, `adapters`, `deleted_at`, `expires_at`) "
                    + "SELECT c.`userid`, u.`name`, c.`uninstall_id`, c.`disk_serial`, c.`adapters`, UNIX_TIMESTAMP(), UNIX_TIMESTAMP() + 365 * 86400 "
                    + "FROM `client_hashes` c JOIN `users` u ON u.`id` = c.`userid` WHERE c.`userid` = ? AND (u.`priv` & 1) = 0", userId);
            mysql.Exec("DELETE FROM `client_hashes` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `sh_restricted_hash_hits` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `sh_password_reset` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `comments` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `favourites` WHERE `userid` = ?", userId);
            // sent from TSG lazer; an error stays for the staff, but without a name
            mysql.Exec("DELETE FROM `lazer_map_tags` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `lazer_reports` WHERE `reporter` = ? OR `reported` = ?", userId, userId);
            mysql.Exec("DELETE FROM `lazer_error_users` WHERE `userid` = ?", userId);
            mysql.Exec("UPDATE `lazer_errors` SET `last_user` = 0 WHERE `last_user` = ?", userId);
            mysql.Exec("DELETE FROM `ingame_logins` WHERE `userid` = ?", userId);
            // TSG-28: moderation logs (restrictions, privilege changes) stay after the account is deleted
            mysql.Exec("DELETE FROM `mail` WHERE `from_id` = ? OR `to_id` = ?", userId, userId);
            mysql.Exec("DELETE FROM `ratings` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `relationships` WHERE `user1` = ? OR `user2` = ?", userId, userId);
            mysql.Exec("DELETE FROM `scores` WHERE `userid` = ?", userId);
            // TSG-28: the admin panel audit log (sh_audit) stays too
            mysql.Exec("DELETE FROM `sh_clan_denied` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `sh_clan_pending` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `sh_detections` WHERE `user` = ? OR `target` = ?", userId, userId);
            mysql.Exec("DELETE FROM `sh_groups_users` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `sh_payments` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `sh_recovery` WHERE `user` = ?", userId);
            mysql.Exec("DELETE FROM `stats` WHERE `id` = ?", userId);
            mysql.Exec("DELETE FROM `userpages` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `user_achievements` WHERE `userid` = ?", userId);
            mysql.Exec("DELETE FROM `sh_rank_cache` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `sh_training_plays` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `training_imports` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `training_playcounts` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `training_ticks` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `training_profiles` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `duel_nerves` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `duel_maps` WHERE `duel_id` IN (SELECT `id` FROM `duels` WHERE `challenger_id` = ? OR `boss_id` = ?)", userId, userId);
            mysql.Exec("DELETE FROM `duels` WHERE `challenger_id` = ? OR `boss_id` = ?", userId, userId);
            mysql.Exec("DELETE FROM `duel_story` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `sh_app_devices` WHERE `user_id` = ?", userId);
            mysql.Exec("DELETE FROM `sh_two_factor` WHERE `user_id` = ?", userId);
            // Finally delete the user record
            mysql.Exec("DELETE FROM `users` WHERE `id` = ?", userId);

            logger.info("Account deletion completed for user ID {}", userId);

        } catch (Exception e) {
            logger.error("Error deleting account for user ID " + userId, e);
            throw e;
        } finally {
            mysql.close();
        }
    }

    private static void deleteQuietly(java.io.File file) {
        if (file.isFile() && !file.delete()) {
            logger.warn("Could not delete {}", file.getPath());
        }
    }
}
