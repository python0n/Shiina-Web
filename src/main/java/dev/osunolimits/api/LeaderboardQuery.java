package dev.osunolimits.api;

import java.util.List;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.google.gson.annotations.SerializedName;

import dev.osunolimits.common.APIRequest;
import dev.osunolimits.main.App;
import dev.osunolimits.models.Group;
import dev.osunolimits.models.UserInfoObject;
import dev.osunolimits.modules.utils.ShiinaSupporterBadge;
import dev.osunolimits.utils.osu.PermissionHelper;
import lombok.Data;
import okhttp3.Request;
import okhttp3.Response;

import dev.osunolimits.common.Database;
import dev.osunolimits.common.MySQL;
import java.sql.ResultSet;

public class LeaderboardQuery extends APIQueryGson {

    @Data
    public class LeaderboardResponse {
        private String status;
        private LeaderboardItem[] leaderboard;
    }

    @Data
    public class LeaderboardItem {
        @SerializedName("player_id")
        private int playerId;

        @SerializedName("name")
        private String name;

        @SerializedName("country")
        private String country;

        @SerializedName("tscore")
        private long totalScore;

        @SerializedName("rscore")
        private long rankedScore;

        @SerializedName("pp")
        private int pp;

        @SerializedName("plays")
        private int plays;

        @SerializedName("playtime")
        private int playtime;

        @SerializedName("acc")
        private double accuracy;

        @SerializedName("max_combo")
        private int maxCombo;

        @SerializedName("xh_count")
        private int xhCount;

        @SerializedName("x_count")
        private int xCount;

        @SerializedName("sh_count")
        private int shCount;

        @SerializedName("s_count")
        private int sCount;

        @SerializedName("a_count")
        private int aCount;

        @SerializedName("clan_id")
        private Integer clanId;

        @SerializedName("clan_name")
        private String clanName;

        @SerializedName("clan_tag")
        private String clanTag;

        private boolean supporter = false;
        private List<Group> groups;
    }
    
    public LeaderboardQuery() {
        super("leaderboard", 5, 30);
    }

    public LeaderboardResponse getLeaderboard(String sort, int mode, int limit, int offset, Optional<String> country) {
        String url = "/v1/get_leaderboard";
        // TSG-25: values from the visitor are encoded, so they can't add their own parameters
        url += getParameter() + "sort=" + java.net.URLEncoder.encode(sort, java.nio.charset.StandardCharsets.UTF_8);
        url += getParameter() + "mode=" + mode;
        url += getParameter() + "limit=" + limit;
        url += getParameter() + "offset=" + offset;

        if (country.isPresent()) {
            url += getParameter() + "country=" + java.net.URLEncoder.encode(country.get(), java.nio.charset.StandardCharsets.UTF_8);
        }

        Request request = APIRequest.build(url);

        try {
            Response response = client.newCall(request).execute();
            JsonElement element = JsonParser.parseString(response.body().string());
            LeaderboardResponse leaderboardResponse = gson.fromJson(element, LeaderboardResponse.class);
            addBadges(leaderboardResponse);
            return leaderboardResponse;
        } catch (Exception e) {
            App.log.error("Failed to get Leaderboard", e);
            return null;
        }
    }

    /** Rankings of TSG!cheat (modes 12 and 16). The public API doesn't have them, so they come from the database. */
    public LeaderboardResponse getCheatLeaderboard(String sort, int mode, int limit, int offset, Optional<String> country) {
        LeaderboardResponse leaderboardResponse = new LeaderboardResponse();
        List<LeaderboardItem> items = new java.util.ArrayList<>();
        String column = List.of("tscore", "rscore", "pp", "acc", "plays", "playtime").contains(sort) ? sort : "pp";
        List<Object> params = new java.util.ArrayList<>(List.of(mode));
        country.ifPresent(params::add);
        params.add(limit);
        params.add(offset);
        try (MySQL mysql = Database.getConnection()) {
            ResultSet rs = mysql.Query("SELECT u.id, u.name, u.country, s.tscore, s.rscore, s.pp, s.plays, s.playtime, s.acc, "
                    + "s.max_combo, c.id AS clan_id, c.name AS clan_name, c.tag AS clan_tag FROM stats s "
                    + "JOIN users u ON u.id = s.id LEFT JOIN clans c ON c.id = u.clan_id "
                    + "WHERE s.mode = ? AND u.priv & 1 AND s." + column + " > 0" + (country.isPresent() ? " AND u.country = ?" : "")
                    + " ORDER BY s." + column + " DESC, u.id LIMIT ? OFFSET ?", params.toArray());
            while (rs != null && rs.next()) {
                LeaderboardItem item = new LeaderboardItem();
                item.setPlayerId(rs.getInt("id"));
                item.setName(rs.getString("name"));
                item.setCountry(rs.getString("country"));
                item.setTotalScore(rs.getLong("tscore"));
                item.setRankedScore(rs.getLong("rscore"));
                item.setPp(rs.getInt("pp"));
                item.setPlays(rs.getInt("plays"));
                item.setPlaytime(rs.getInt("playtime"));
                item.setAccuracy(rs.getDouble("acc"));
                item.setMaxCombo(rs.getInt("max_combo"));
                if (rs.getString("clan_tag") != null) {
                    item.setClanId(rs.getInt("clan_id"));
                    item.setClanName(rs.getString("clan_name"));
                    item.setClanTag(rs.getString("clan_tag"));
                }
                items.add(item);
            }
        } catch (Exception e) {
            App.log.error("Failed to get the cheat Leaderboard", e);
        }
        leaderboardResponse.setLeaderboard(items.toArray(new LeaderboardItem[0]));
        addBadges(leaderboardResponse);
        return leaderboardResponse;
    }

    private void addBadges(LeaderboardResponse leaderboardResponse) {
        try {
            try (MySQL mysql = Database.getConnection()) {
                for (LeaderboardItem item : leaderboardResponse.getLeaderboard()) {
                    UserInfoObject userInfo = new UserInfoObject(item.getPlayerId());
                    if (userInfo != null) {
                        item.setGroups(userInfo.getGroups());
                    }
                    item.setAccuracy((double) Math.round(item.getAccuracy() * 100) / 100);
                    boolean hasCustomBadge = false;
                    ResultSet customBadgeRs = mysql.Query("SELECT `custom_badge_name`, `custom_badge_icon` FROM `users` WHERE `id` = ?", item.getPlayerId());
                    if (customBadgeRs.next()) {
                        String badgeName = customBadgeRs.getString("custom_badge_name");
                        String badgeIcon = customBadgeRs.getString("custom_badge_icon");
                        if (badgeName != null && !badgeName.isEmpty()) {
                            Group customGroup = new Group();
                            customGroup.name = badgeName;
                            customGroup.emoji = badgeIcon != null ? badgeIcon : "";
                            item.getGroups().add(customGroup);
                            hasCustomBadge = true;
                        }
                    }
                    if (PermissionHelper.hasPrivileges(userInfo.priv, PermissionHelper.Privileges.SUPPORTER) && !hasCustomBadge) {
                        item.getGroups().add(ShiinaSupporterBadge.getInstance().getGroup());
                        item.setSupporter(true);
                    }
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Failed to add badges to the Leaderboard", e);
        }
    }
}
