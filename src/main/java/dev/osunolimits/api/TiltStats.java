package dev.osunolimits.api;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.reflect.TypeToken;

import dev.osunolimits.common.MySQL;
import lombok.Data;

/** What a profile shows about duels of TSG!tilt. bancho saves them, here they are only counted. */
@Data
public class TiltStats {

    /** From how many nerves each title starts, the names are in lang/ as tilt.title.N. */
    static final int[] TITLES = {0, 50, 150, 300, 500, 800};
    private static final int RECENT = 10;
    private static final int LEVELS = 4;
    private static final int WINS_FOR_LEVEL = 3;
    private static final Gson GSON = new Gson();

    /** False for tsgsama: she is a measure for the others and collects no nerves. */
    private boolean ranked = true;
    private int nerves;
    private int place;
    private int title;
    /** Nerves the next title starts at, 0 on the last one. */
    private int nextTitle;
    private int titleProgress;

    private int duels;
    private int wins;
    private int playerWins;
    private int playerLosses;
    private int storyWins;
    private int storyLosses;
    private int totals;
    private int maps;
    private int cleanMaps;
    private double missed;
    private String card;
    private int level = 1;
    /** Ghosts in the order they are described in, with how many times each was taken. */
    private Map<String, Integer> ghosts = new LinkedHashMap<>();
    /** The newest first. */
    private List<Duel> recent = new ArrayList<>();
    /** Nerves after each duel, the oldest first. */
    private List<Integer> history = new ArrayList<>();
    private Seasons.Season season;
    private List<Seasons.Line> past = new ArrayList<>();

    @Data
    public static class Duel {
        private int opponentId;
        private String opponent;
        private boolean won;
        private boolean total;
        private boolean left;
        private int rounds;
        private String day;
    }

    public int getLosses() {
        return duels - wins;
    }

    public int getWinPercent() {
        return duels == 0 ? 0 : Math.round(100f * wins / duels);
    }

    static int levelFor(int storyWins) {
        return Math.min(LEVELS, 1 + storyWins / WINS_FOR_LEVEL);
    }

    static int titleFor(int nerves) {
        int title = 0;
        while (title + 1 < TITLES.length && nerves >= TITLES[title + 1]) {
            title++;
        }
        return title;
    }

    void setNervesAndTitle(int nerves) {
        this.nerves = nerves;
        title = titleFor(nerves);
        boolean last = title + 1 == TITLES.length;
        nextTitle = last ? 0 : TITLES[title + 1];
        titleProgress = last ? 100 : 100 * (nerves - TITLES[title]) / (nextTitle - TITLES[title]);
    }

    /** The card somebody plays most often, from the events of a duel. */
    static void countCards(String log, int seat, Map<String, Integer> cards) {
        for (JsonElement element : GSON.fromJson(log, JsonArray.class)) {
            JsonObject event = element.getAsJsonObject();
            if ("card".equals(event.get("event").getAsString()) && !event.get("seat").isJsonNull()
                    && event.get("seat").getAsInt() == seat) {
                cards.merge(event.get("card").getAsString(), 1, Integer::sum);
            }
        }
    }

    /** Only the season which is on, the past ones are on their own page. */
    public static TiltStats of(MySQL mysql, int userId) throws SQLException {
        TiltStats stats = new TiltStats();
        stats.season = Seasons.current(mysql, Seasons.TILT);
        stats.past = Seasons.pastTilt(mysql, userId);
        String since = stats.season == null ? "2026-01-01 00:00:00" : Seasons.sql(stats.season.getStarts());
        Map<String, Integer> cards = new HashMap<>();
        ResultSet rs = mysql.Query("SELECT d.`challenger_id`, d.`winner_id`, d.`reason`, d.`total`, d.`rounds`, d.`story_level`, d.`log`, "
                + "DATE_FORMAT(d.`ended_at`, '%d.%m.%Y') AS `day`, "
                + "IF(d.`challenger_id` = ?, d.`challenger_nerves`, d.`boss_nerves`) AS `nerves`, "
                + "u.`id` AS `other_id`, u.`name` AS `other` FROM `duels` d "
                + "LEFT JOIN `users` u ON u.`id` = IF(d.`challenger_id` = ?, d.`boss_id`, d.`challenger_id`) "
                + "WHERE (d.`challenger_id` = ? OR d.`boss_id` = ?) AND d.`ended_at` >= ? ORDER BY d.`id` DESC", userId, userId, userId, userId, since);
        while (rs.next()) {
            boolean challenger = rs.getInt("challenger_id") == userId;
            boolean won = rs.getInt("winner_id") == userId;
            boolean story = rs.getObject("story_level") != null;
            stats.duels++;
            if (won) {
                stats.wins++;
                if (rs.getBoolean("total")) {
                    stats.totals++;
                }
            }
            if (story && challenger) {
                stats.storyWins += won ? 1 : 0;
                stats.storyLosses += won ? 0 : 1;
            } else {
                stats.playerWins += won ? 1 : 0;
                stats.playerLosses += won ? 0 : 1;
            }
            if (story && !challenger) {
                stats.ranked = false;
            }
            if (rs.getObject("nerves") != null) {
                stats.history.add(0, rs.getInt("nerves"));
            }
            // cards of the last duels are enough to know which one is the favourite
            if (stats.duels <= 50) {
                countCards(rs.getString("log"), challenger ? 0 : 1, cards);
            }
            if (stats.recent.size() < RECENT) {
                Duel duel = new Duel();
                duel.opponentId = rs.getInt("other_id");
                duel.opponent = rs.getString("other");
                duel.won = won;
                duel.total = rs.getBoolean("total");
                duel.left = "left".equals(rs.getString("reason"));
                duel.rounds = rs.getInt("rounds");
                duel.day = rs.getString("day");
                stats.recent.add(duel);
            }
        }
        if (stats.duels == 0) {
            return stats;
        }
        cards.entrySet().stream().max(Map.Entry.comparingByValue()).ifPresent(most -> stats.card = most.getKey());

        rs = mysql.Query("SELECT COUNT(*) AS `maps`, COALESCE(SUM(`passed` AND `misses` = 0), 0) AS `clean`, "
                + "COALESCE(AVG(`missed`), 0) AS `missed` FROM `duel_maps` m "
                + "JOIN `duels` d ON d.`id` = m.`duel_id` WHERE m.`user_id` = ? AND d.`ended_at` >= ?", userId, since);
        if (rs.next()) {
            stats.maps = rs.getInt("maps");
            stats.cleanMaps = rs.getInt("clean");
            stats.missed = 100 * rs.getDouble("missed");
        }
        rs = mysql.Query("SELECT `wins`, `ghosts` FROM `duel_story` WHERE `user_id` = ?", userId);
        if (rs.next()) {
            stats.level = levelFor(rs.getInt("wins"));
            Map<String, Integer> kept = GSON.fromJson(rs.getString("ghosts"), new TypeToken<Map<String, Integer>>() { }.getType());
            for (String ghost : List.of("fullcombo", "retry", "afk", "farm", "energy", "sniper", "choke", "teacher", "sleep")) {
                if (kept.containsKey(ghost)) {
                    stats.ghosts.put(ghost, kept.get(ghost));
                }
            }
        }
        rs = mysql.Query("SELECT n.`nerves`, (SELECT COUNT(*) + 1 FROM `duel_nerves` o JOIN `users` u ON u.`id` = o.`user_id` "
                + "WHERE o.`nerves` > n.`nerves` AND u.`priv` & 1) AS `place` FROM `duel_nerves` n WHERE n.`user_id` = ?", userId);
        if (rs.next()) {
            stats.setNervesAndTitle(rs.getInt("nerves"));
            stats.place = rs.getInt("place");
        }
        return stats;
    }
}
