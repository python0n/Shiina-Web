package dev.osunolimits.routes.get;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

import com.google.gson.Gson;

import dev.osunolimits.api.UserQuery;
import dev.osunolimits.api.UserStatusQuery;
import dev.osunolimits.main.App;
import dev.osunolimits.models.FullUser;
import dev.osunolimits.models.FullUser.Player;
import dev.osunolimits.models.Group;
import dev.osunolimits.models.UserInfoObject;
import dev.osunolimits.models.UserStatus;
import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import dev.osunolimits.modules.utils.UserpageRenderer;
import dev.osunolimits.modules.utils.Embed;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.modules.utils.ShiinaAchievementsSorter;
import dev.osunolimits.modules.utils.ShiinaSupporterBadge;
import dev.osunolimits.routes.get.modular.ModuleRegister;
import dev.osunolimits.utils.LazerRelease;
import dev.osunolimits.utils.Validation;
import dev.osunolimits.utils.osu.LevelCalculator;
import dev.osunolimits.utils.osu.OsuConverter;
import dev.osunolimits.utils.osu.PermissionHelper;
import lombok.Data;
import spark.Request;
import spark.Response;

public class User extends Shiina {

    public User() {
        gson = new Gson();
    }

    private final Gson gson;
    private final String ACH_QUERY = "SELECT `achievements`.`file`, `achievements`.`id`, `achievements`.`name`, `achievements`.`desc` FROM `user_achievements` LEFT JOIN `achievements` ON `user_achievements`.`achid` = `achievements`.`id` WHERE `user_achievements`.`userid` = ? AND (`achievements`.`file` LIKE ? OR `achievements`.`file` LIKE 'all%');";

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 0);

        Integer id = null;
        if (req.params("id") != null && Validation.isNumeric(req.params("id"))) {
            id = Integer.parseInt(req.params("id"));
        }

        if (id == null && req.params("id") != null) {
            String rawName = java.net.URLDecoder.decode(req.params("id"), "UTF-8");
            if (rawName.startsWith("@")) rawName = rawName.substring(1);
            String safeName = rawName.toLowerCase().replace(" ", "_");
            ResultSet nameRs = shiina.mysql.Query("SELECT id FROM users WHERE safe_name = ?", safeName);
            if (nameRs.next()) {
                id = nameRs.getInt("id");
            }
        }
        Integer mode = null;
        if (req.queryParams("mode") != null) {
            mode = LazerRelease.mode(shiina, req.queryParams("mode"));
        }

        if (id == null) {
            return notFound(res, shiina);
        }

        FullUser user = new UserQuery().getUser(id);
        if (user == null) {
            return notFound(res, shiina);
        }
        if(mode == null) {
            if(user.getPlayer() == null || user.getPlayer().getInfo() == null) {
                return notFound(res, shiina);
            }
            return redirect(res, shiina, "/u/" + id + "?mode=" + user.getPlayer().getInfo().getPreferred_mode());
        }
        
        Player player = user.getPlayer();

        if (player == null)
            return notFound(res, shiina);

        EnumSet<PermissionHelper.Privileges> playerPrivileges = PermissionHelper.Privileges
                .fromInt(player.getInfo().getPriv());

        boolean isRestricted = !playerPrivileges.contains(PermissionHelper.Privileges.UNRESTRICTED);

        shiina.data.put("restricted", isRestricted);

        if (isRestricted) {
            if (shiina.user == null) {
                return notFound(res, shiina);
            }

            if (String.valueOf(shiina.user.id).equals(String.valueOf(id))) {
                shiina.data.put("self", true);
            } else {
                if (!PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR)) {
                    return notFound(res, shiina);
                } else {
                    shiina.data.put("self", false);
                }
            }
        } else {
            shiina.data.put("restricted", false);
            if (shiina.user != null) {
                if (String.valueOf(shiina.user.id).equals(String.valueOf(id))) {
                    shiina.data.put("self", true);
                } else {
                    shiina.data.put("self", false);
                }
            } else {
                shiina.data.put("self", false);
            }

        }

        if (LazerRelease.isCheatMode(mode)) {
            player.getStats().put(String.valueOf(mode), cheatStats(shiina, user, id, mode));
            shiina.data.put("season", dev.osunolimits.api.Seasons.current(shiina.mysql, dev.osunolimits.api.Seasons.CHEAT));
            shiina.data.put("pastSeasons", dev.osunolimits.api.Seasons.pastCheat(shiina.mysql, id, mode));
        }

        UserInfoObject userInfo = gson.fromJson(App.appCache.get("shiina:user:" + id), UserInfoObject.class);

        UserStatusQuery userStatusQuery = new UserStatusQuery();
        UserStatus userStatus = userStatusQuery.getUserStatus(id);

        ResultSet userpageRs = shiina.mysql.Query("SELECT * FROM `userpages` WHERE `user_id` = ?", id);
        if(userpageRs.next()) {
            String userpageHtml = userpageRs.getString("html");
            if (!UserpageRenderer.isCurrent(userpageHtml)) {
                // saved by the old editor: render it once more with the current rules and keep the result
                String userpageRaw = UserpageRenderer.decodeOldRaw(userpageRs.getString("raw"));
                userpageHtml = UserpageRenderer.render(userpageRaw);
                shiina.mysql.Exec("UPDATE `userpages` SET `html` = ?, `raw` = ? WHERE `user_id` = ?", userpageHtml, userpageRaw, id);
            }
            if (userpageHtml.length() > UserpageRenderer.MARKER.length()) {
                shiina.data.put("userpage", userpageHtml);
            }
        }

        ResultSet achRs = shiina.mysql.Query(ACH_QUERY, id,
                OsuConverter.convertModeBackNoRx(String.valueOf(mode)).toLowerCase() + "%");
        ArrayList<Achievements> achievements = new ArrayList<>();
        while (achRs.next()) {
            Achievements ach = new Achievements();
            ach.setId(achRs.getInt("id"));
            ach.setFile(achRs.getString("file"));
            ach.setName(achRs.getString("name"));
            ach.setDesc(achRs.getString("desc"));
            achievements.add(ach);
        }

        ResultSet followerRs = shiina.mysql
        .Query("SELECT COUNT(*) AS follower_count, (SELECT `tag` FROM `clans` WHERE `id` = ?) AS clan_tag FROM relationships WHERE user2 = ? AND user1 != user2 AND type = 'friend';", user.getPlayer().getInfo().getClan_id(), id);
        int follower = 0;
        String clanTag = "";
        if (followerRs.next()) {
            follower = followerRs.getInt("follower_count");
            clanTag = followerRs.getString("clan_tag");
        }

        if (shiina.loggedIn) {

            ResultSet statusRs = shiina.mysql.Query(
                    "SELECT CASE WHEN EXISTS ( SELECT 1 FROM relationships r2 WHERE r2.user1 = r.user2 AND r2.user2 = r.user1 AND r2.type = 'friend' ) THEN 'mutual' WHEN r.user1 = ? THEN 'known' ELSE 'follower' END AS status, CASE WHEN r.user1 =? THEN r.user2 ELSE r.user1 END AS id, CASE WHEN r.user1 =? THEN u2.name ELSE u1.name END AS name, CASE WHEN r.user1 = ? THEN u2.latest_activity ELSE u1.latest_activity END AS latest_activity FROM relationships r LEFT JOIN `users` u1 ON r.user1 = u1.id LEFT JOIN `users` u2 ON r.user2 = u2.id WHERE r.type = 'friend' AND ((r.user1 = ? AND r.user2 = ?) OR (r.user1 = ? AND r.user2 = ?)) LIMIT 1;",
                    shiina.user.id, shiina.user.id, shiina.user.id, shiina.user.id, shiina.user.id, id, shiina.user.id,
                    id);

            if (statusRs.next()) {
                shiina.data.put("relationship", statusRs.getString("status"));
            } else {
                shiina.data.put("relationship", "none");
            }
            try (ResultSet blockRs = shiina.mysql.Query(
                    "SELECT 1 FROM relationships WHERE user1 = ? AND user2 = ? AND type = 'block'", shiina.user.id, id)) {
                shiina.data.put("blocked", blockRs.next());
            }
        }
        EnumSet<PermissionHelper.Privileges> userPriv = PermissionHelper.Privileges.fromInt(user.getPlayer().getInfo().getPriv());
        List<Group> groups = userInfo.getGroups();

        shiina.data.put("follower", follower);
        shiina.data.put("commentCount", UserComments.count(shiina, id));

        ResultSet customBadgeRs = shiina.mysql.Query("SELECT `custom_badge_name`, `custom_badge_icon` FROM `users` WHERE `id` = ?", id);
        boolean hasCustomBadge = false;
        if (customBadgeRs.next()) {
            String badgeName = customBadgeRs.getString("custom_badge_name");
            String badgeIcon = customBadgeRs.getString("custom_badge_icon");
            if (badgeName != null && !badgeName.isEmpty()) {
                Group customGroup = new Group();
                customGroup.name = badgeName;
                customGroup.emoji = badgeIcon != null ? badgeIcon : "";
                groups.add(customGroup);
                hasCustomBadge = true;
            }
        }
        
        if(userPriv.contains(PermissionHelper.Privileges.SUPPORTER) && !hasCustomBadge) {
            groups.add(ShiinaSupporterBadge.getInstance().getGroup());
        }


        shiina.data.put("groups", groups);
        shiina.data.put("achievements", achievements);
        shiina.data.put("achievementGroups", ShiinaAchievementsSorter.achievements);
        
        shiina.data.put("modulesTop", ModuleRegister.getModulesRawForPage("user_top", req, res, shiina));
        shiina.data.put("modulesBottom", ModuleRegister.getModulesRawForPage("user_bottom", req, res, shiina));

        shiina.data.put("uprivs", userPriv);
        Locale locale = Locale.of("", user.getPlayer().getInfo().getCountry().toUpperCase());
        if(!locale.getDisplayName().equals("XX")) {
            shiina.data.put("ucountry", locale.getDisplayCountry());
        } else {
            shiina.data.put("ucountry", "Unknown");
        }
        shiina.data.put("id", id);
        shiina.data.put("level",
                LevelCalculator.getLevelPrecise(user.getPlayer().getStats().get(String.valueOf(mode)).getTscore()));
        shiina.data.put("levelProgress", LevelCalculator
                .getPercentageToNextLevel(user.getPlayer().getStats().get(String.valueOf(mode)).getTscore()));
        shiina.data.put("clanTag", clanTag);

        ResultSet discordRs = shiina.mysql.Query("SELECT `discord` FROM `sh_user_socials` WHERE `user_id` = ?", id);
        if (discordRs != null && discordRs.next()) {
            String discordName = discordRs.getString("discord");
            if (discordName != null && !discordName.isEmpty()) {
                shiina.data.put("discordName", discordName);
            }
        }
        shiina.data.put("u", user);
        shiina.data.put("mode", mode);
        // duels are played in osu!, so the switch is only there
        if (mode == 0) {
            shiina.data.put("tilt", dev.osunolimits.api.TiltStats.of(shiina.mysql, id));
        }
        shiina.data.put("status", userStatus);
        shiina.data.put("statusText", dev.osunolimits.routes.api.get.LiveStatus.text(shiina, userStatus));
        // link preview: rank, pp, accuracy and plays in the mode that is open
        String seoDesc = App.customization.get("homeDescription").toString();
        FullUser.UserStats seoStats = user.getPlayer().getStats().get(String.valueOf(mode));
        if (seoStats != null) {
            seoDesc = Embed.text(shiina, seoStats.getRank() > 0 ? "seo.profile" : "seo.profile_norank",
                    "rank", seoStats.getRank(), "mode", Embed.mode(mode), "pp", seoStats.getPp(),
                    "acc", Embed.decimal(seoStats.getAcc(), 2), "plays", seoStats.getPlays());
        }
        SEOBuilder seo = new SEOBuilder(userInfo.getName(), seoDesc, App.env.get("AVATARSRV") + "/" + id);
        shiina.data.put("seo", seo);
        java.util.List<dev.osunolimits.models.UserBadge> badgeList = new java.util.ArrayList<>();
        java.sql.ResultSet badgeRs = shiina.mysql.Query("SELECT id, image, caption, awarded_date, link FROM user_badges WHERE userid = ? ORDER BY sort_order ASC, id ASC", id);
        while (badgeRs.next()) {
            dev.osunolimits.models.UserBadge b = new dev.osunolimits.models.UserBadge();
            b.setId(badgeRs.getInt("id"));
            b.setImage(badgeRs.getString("image"));
            b.setCaption(badgeRs.getString("caption"));
            b.setAwardedDate(badgeRs.getString("awarded_date"));
            b.setLink(badgeRs.getString("link"));
            badgeList.add(b);
        }
        shiina.data.put("badges", badgeList);
        return renderTemplate("user/user.html", shiina, res, req);
    }

    /** The API doesn't have TSG!cheat, so its statistics come from the database (zeros before the first play). */
    private static FullUser.UserStats cheatStats(ShiinaRequest shiina, FullUser user, int id, int mode) throws Exception {
        FullUser.UserStats stats = user.new UserStats();
        stats.setId(id);
        stats.setMode(mode);
        ResultSet rs = shiina.mysql.Query("SELECT s.*, u.country, u.priv FROM stats s JOIN users u ON u.id = s.id WHERE s.id = ? AND s.mode = ?", id, mode);
        if (rs == null || !rs.next()) return stats;
        stats.setTscore(rs.getLong("tscore"));
        stats.setRscore(rs.getLong("rscore"));
        stats.setPp(rs.getInt("pp"));
        stats.setPlays(rs.getInt("plays"));
        stats.setPlaytime(rs.getInt("playtime"));
        stats.setAcc(rs.getDouble("acc"));
        stats.setMax_combo(rs.getInt("max_combo"));
        stats.setTotal_hits(rs.getLong("total_hits"));
        stats.setReplay_views(rs.getLong("replay_views"));
        stats.setXh_count(rs.getInt("xh_count"));
        stats.setX_count(rs.getInt("x_count"));
        stats.setSh_count(rs.getInt("sh_count"));
        stats.setS_count(rs.getInt("s_count"));
        stats.setA_count(rs.getInt("a_count"));
        if (stats.getPp() > 0 && (rs.getInt("priv") & 1) != 0) {
            ResultSet place = shiina.mysql.Query("SELECT COUNT(*) + 1 AS place, COALESCE(SUM(u.country = ?), 0) + 1 AS country_place "
                    + "FROM stats s JOIN users u ON u.id = s.id WHERE s.mode = ? AND u.priv & 1 AND s.pp > ?",
                    rs.getString("country"), mode, stats.getPp());
            if (place != null && place.next()) {
                stats.setRank(place.getInt("place"));
                stats.setCountry_rank(place.getInt("country_place"));
            }
        }
        return stats;
    }

    @Data
    public class Achievements {
        private int id;
        private String file;
        private String name;
        private String desc;
    }

}
