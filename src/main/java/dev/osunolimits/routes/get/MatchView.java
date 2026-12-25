package dev.osunolimits.routes.get;

import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import dev.osunolimits.modules.Shiina;
import dev.osunolimits.modules.utils.Embed;
import dev.osunolimits.modules.utils.SEOBuilder;
import dev.osunolimits.main.App;
import dev.osunolimits.modules.ShiinaRoute;
import dev.osunolimits.modules.ShiinaRoute.ShiinaRequest;
import spark.Request;
import spark.Response;
import dev.osunolimits.utils.osu.LazerMods;
import dev.osunolimits.utils.osu.LegacyScoreCalc;
import dev.osunolimits.utils.osu.OsuConverter;
import dev.osunolimits.utils.osu.PermissionHelper;
import dev.osunolimits.utils.Visibility;

public class MatchView extends Shiina {
    private static final int MOD_SCOREV2 = 536870912;

    @Override
    public Object handle(Request req, Response res) throws Exception {
        ShiinaRequest shiina = new ShiinaRoute().handle(req, res);
        shiina.data.put("actNav", 0);

        String idStr = req.params(":id");
        if (idStr == null || !idStr.matches("\\d+")) return redirect(res, shiina, "/matches");
        long matchId = Long.parseLong(idStr);

        // restricted players are hidden from everyone except themselves and the
        // staff: their name, events and scores are left out of the match page.
        // rows without a user (deleted account) stay as they were
        String visibleUser = "(u.id IS NULL OR " + Visibility.sqlVisible(shiina, "u") + ")";

        ResultSet matchRs = shiina.mysql.Query(
            "SELECT m.id, m.name, m.created_at, m.ended_at, m.hidden, m.lazer, u.name as creator_name, m.creator_id " +
            "FROM mp_matches m LEFT JOIN users u ON u.id = m.creator_id AND " + Visibility.sqlVisible(shiina, "u") + " " +
            "WHERE m.id = ?", matchId
        );
        if (matchRs == null || !matchRs.next()) return notFound(res, shiina);

        boolean staffView = shiina.loggedIn
                && (PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR)
                    || PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.ADMINISTRATOR)
                    || PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.DEVELOPER));
        // a hidden match exists only for the staff and for those who were in it, also by direct link
        if (matchRs.getInt("hidden") == 1 && !staffView && !wasInside(shiina, matchId)) return notFound(res, shiina);

        Map<String, Object> match = new HashMap<>();
        match.put("id", matchRs.getLong("id"));
        match.put("name", matchRs.getString("name"));
        match.put("creator_name", matchRs.getString("creator_name"));
        match.put("creator_id", matchRs.getInt("creator_id"));
        match.put("created_at", matchRs.getString("created_at"));
        match.put("lazer", matchRs.getInt("lazer") == 1);
        match.put("ended_at", matchRs.getString("ended_at"));
        shiina.data.put("match", match);
        shiina.data.put("isLive", matchRs.getString("ended_at") == null);

        // eventy
        ResultSet eventsRs = shiina.mysql.Query(
            "SELECT e.type, e.user_id, e.data, e.created_at, u.name as username " +
            "FROM mp_match_events e LEFT JOIN users u ON u.id = e.user_id " +
            "WHERE e.match_id = ? AND " + visibleUser + " ORDER BY e.created_at ASC", matchId
        );
        List<Map<String, Object>> events = new ArrayList<>();
        while (eventsRs != null && eventsRs.next()) {
            Map<String, Object> ev = new HashMap<>();
            ev.put("type", eventsRs.getString("type"));
            ev.put("user_id", eventsRs.getInt("user_id"));
            ev.put("username", eventsRs.getString("username"));
            ev.put("data", eventsRs.getString("data"));
            ev.put("created_at", eventsRs.getString("created_at"));
            events.add(ev);
        }
        shiina.data.put("events", events);

        // match chat: only for the staff, like private messages in /ap/chat
        boolean chatView = shiina.loggedIn
                && (PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.MODERATOR)
                    || PermissionHelper.hasPrivileges(shiina.user.priv, PermissionHelper.Privileges.ADMINISTRATOR));
        shiina.data.put("staffView", chatView);
        if (chatView) {
            ResultSet chatRs = shiina.mysql.Query(
                "SELECT c.user_id, c.msg, c.hidden, c.created_at, u.name AS username " +
                "FROM mp_match_chat c LEFT JOIN users u ON u.id = c.user_id " +
                "WHERE c.match_id = ? ORDER BY c.id ASC LIMIT 2000", matchId
            );
            List<Map<String, Object>> chat = new ArrayList<>();
            while (chatRs != null && chatRs.next()) {
                Map<String, Object> line = new HashMap<>();
                line.put("user_id", chatRs.getInt("user_id"));
                line.put("username", chatRs.getString("username"));
                line.put("msg", chatRs.getString("msg"));
                line.put("hidden", chatRs.getInt("hidden") == 1);
                line.put("created_at", chatRs.getString("created_at"));
                chat.add(line);
            }
            shiina.data.put("chat", chat);
        }

        // gry
        ResultSet gamesRs = shiina.mysql.Query(
            "SELECT g.id, g.map_id, g.map_md5, g.mode, g.scoring_type, g.team_type, " +
            "g.mods, g.started_at, g.ended_at, mp.title, mp.artist, mp.version, mp.set_id, mp.diff " +
            "FROM mp_match_games g LEFT JOIN maps mp ON mp.md5 = g.map_md5 " +
            "WHERE g.match_id = ? AND g.ended_at IS NOT NULL ORDER BY g.started_at ASC", matchId
        );

        List<Map<String, Object>> games = new ArrayList<>();
        while (gamesRs != null && gamesRs.next()) {
            Map<String, Object> game = new HashMap<>();
            long gameId = gamesRs.getLong("id");
            game.put("id", gameId);
            game.put("map_id", gamesRs.getInt("map_id"));
            game.put("set_id", gamesRs.getInt("set_id"));
            game.put("mode", gamesRs.getInt("mode"));
            game.put("started_at", gamesRs.getString("started_at"));
            game.put("ended_at", gamesRs.getString("ended_at"));
            game.put("title", gamesRs.getString("title") != null ? gamesRs.getString("title") : "Unknown");
            game.put("artist", gamesRs.getString("artist") != null ? gamesRs.getString("artist") : "");
            game.put("version", gamesRs.getString("version") != null ? gamesRs.getString("version") : "");
            game.put("diff", gamesRs.getFloat("diff"));

            int gameMode = gamesRs.getInt("mode");
            int scoringType = gamesRs.getInt("scoring_type");
            int gameMods = gamesRs.getInt("mods");
            // the osu! client adds ScoreV2 itself when the win condition is Score V2
            if (scoringType == LegacyScoreCalc.SCORING_SCOREV2) {
                gameMods |= MOD_SCOREV2;
            }

            ResultSet scoresRs = shiina.mysql.Query(
                "SELECT s.user_id, s.score, s.max_combo, s.mods, s.n300, s.n100, s.n50, " +
                "s.nmiss, s.ngeki, s.nkatu, s.passed, s.team, s.score_id, u.name as username, " +
                "JSON_EXTRACT(l.data, '$.mods') AS lazer_mods " +
                "FROM mp_match_scores s LEFT JOIN users u ON u.id = s.user_id " +
                "LEFT JOIN lazer_scores l ON l.score_id = s.score_id " +
                "WHERE s.game_id = ? AND " + visibleUser, gameId
            );

            List<Map<String, Object>> scores = new ArrayList<>();
            while (scoresRs != null && scoresRs.next()) {
                int n300 = scoresRs.getInt("n300");
                int n100 = scoresRs.getInt("n100");
                int n50 = scoresRs.getInt("n50");
                int geki = scoresRs.getInt("ngeki");
                int katu = scoresRs.getInt("nkatu");
                int nmiss = scoresRs.getInt("nmiss");
                // osu-web shows enabled_mods | game.mods
                int mods = scoresRs.getInt("mods") | gameMods;
                boolean passed = LegacyScoreCalc.effectivePass(scoresRs.getInt("passed") == 1, mods);
                double acc = LegacyScoreCalc.accuracy(gameMode, scoringType, n300, n100, n50, geki, katu, nmiss);

                Map<String, Object> score = new HashMap<>();
                score.put("user_id", scoresRs.getInt("user_id"));
                score.put("username", scoresRs.getString("username"));
                score.put("score", scoresRs.getLong("score"));
                score.put("acc_value", acc);
                score.put("acc", String.format(Locale.ROOT, "%.2f", acc * 100));
                score.put("max_combo", scoresRs.getInt("max_combo"));
                // lazer has mods and speeds which do not fit in the number from stable
                List<String> lazerMods = LazerMods.labels(scoresRs.getString("lazer_mods"));
                score.put("mods", lazerMods.isEmpty() ? OsuConverter.convertMods(mods) : lazerMods);
                if (scoresRs.getLong("score_id") != 0) score.put("score_id", scoresRs.getLong("score_id"));
                score.put("n300", n300);
                score.put("n100", n100);
                score.put("n50", n50);
                score.put("nmiss", nmiss);
                score.put("grade", LegacyScoreCalc.grade(gameMode, scoringType, n300, n100, n50, geki, katu, nmiss, passed, mods));
                score.put("passed", passed);
                score.put("team", scoresRs.getInt("team"));
                scores.add(score);
            }

            // failed players go to the bottom; the rest by the match win condition
            Comparator<Map<String, Object>> byWin;
            if (scoringType == 1) {
                byWin = Comparator.comparingDouble(s -> (Double) s.get("acc_value"));
            } else if (scoringType == 2) {
                byWin = Comparator.comparingInt(s -> (Integer) s.get("max_combo"));
            } else {
                byWin = Comparator.comparingLong(s -> (Long) s.get("score"));
            }
            scores.sort(Comparator.<Map<String, Object>, Boolean>comparing(s -> (Boolean) s.get("passed"))
                    .reversed()
                    .thenComparing(byWin.reversed()));
            game.put("scores", scores);
            // 2 is Team VS, 3 Tag Team VS
            int teamType = gamesRs.getInt("team_type");
            game.put("sides", sides(scores, teamType == 2 || teamType == 3, scoringType));
            games.add(game);
        }
        shiina.data.put("games", games);
        Map<String, Object> teams = standings(games);
        // qualifiers: a room in team mode with everyone on one side is not a match of two teams
        if (teams == null) {
            for (Map<String, Object> game : games) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> scores = (List<Map<String, Object>>) game.get("scores");
                game.put("sides", sides(scores, false, 0));
            }
        }
        shiina.data.put("teams", teams);

        java.util.Set<Object> seoPlayers = new java.util.HashSet<>();
        for (Map<String, Object> g : games) {
            for (Object sc : (List<?>) g.get("scores")) {
                seoPlayers.add(((Map<?, ?>) sc).get("user_id"));
            }
        }
        shiina.data.put("seo", new SEOBuilder(match.get("name").toString(),
                Embed.text(shiina, "seo.match", "games", games.size(), "players", seoPlayers.size())));
        return renderTemplate("match.html", shiina, res, req);
    }

    private static final int BLUE = 1, RED = 2;

    /** Scores of a game in groups: red and blue in team modes, everyone together in the others. */
    static List<Map<String, Object>> sides(List<Map<String, Object>> scores, boolean teams, int scoringType) {
        List<Map<String, Object>> sides = new ArrayList<>();
        if (!teams) {
            Map<String, Object> all = new HashMap<>();
            all.put("team", 0);
            all.put("won", false);
            all.put("scores", scores);
            sides.add(all);
            return sides;
        }
        double[] points = new double[2];
        for (int i = 0; i < 2; i++) {
            int team = i == 0 ? RED : BLUE;
            List<Map<String, Object>> own = new ArrayList<>();
            for (Map<String, Object> score : scores) {
                // no team was saved for people who sat in the room before "!mp set 2"; they played as red
                int saved = (Integer) score.get("team");
                if ((saved == BLUE ? BLUE : RED) == team) own.add(score);
            }
            points[i] = teamPoints(own, scoringType);
            Map<String, Object> side = new HashMap<>();
            side.put("team", team);
            side.put("scores", own);
            side.put("total", scoringType == 1 ? String.format(Locale.ROOT, "%.2f%%", points[i] * 100)
                    : String.format(Locale.ROOT, "%,d", (long) points[i]) + (scoringType == 2 ? "x" : ""));
            sides.add(side);
        }
        sides.get(0).put("won", points[0] > points[1]);
        sides.get(1).put("won", points[1] > points[0]);
        return sides;
    }

    /** What the win condition compares: average accuracy, or combos or points added up. Those who failed do not count. */
    static double teamPoints(List<Map<String, Object>> scores, int scoringType) {
        double sum = 0;
        int passed = 0;
        for (Map<String, Object> score : scores) {
            if (!(Boolean) score.get("passed")) continue;
            passed++;
            sum += scoringType == 1 ? (Double) score.get("acc_value")
                    : scoringType == 2 ? (Integer) score.get("max_combo") : (Long) score.get("score");
        }
        return scoringType == 1 && passed > 0 ? sum / passed : sum;
    }

    /** Maps won by both teams and who played in them, or null when two teams did not play. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> standings(List<Map<String, Object>> games) {
        int[] won = new int[2];
        List<Map<String, Map<String, Object>>> players = List.of(new java.util.LinkedHashMap<>(), new java.util.LinkedHashMap<>());
        for (Map<String, Object> game : games) {
            List<Map<String, Object>> sides = (List<Map<String, Object>>) game.get("sides");
            if (sides.size() < 2) continue;
            for (int i = 0; i < 2; i++) {
                if ((Boolean) sides.get(i).get("won")) won[i]++;
                for (Map<String, Object> score : (List<Map<String, Object>>) sides.get(i).get("scores")) {
                    players.get(i).putIfAbsent(String.valueOf(score.get("user_id")), score);
                }
            }
        }
        if (players.get(0).isEmpty() || players.get(1).isEmpty()) return null;
        Map<String, Object> result = new HashMap<>();
        result.put("red", won[0]);
        result.put("blue", won[1]);
        result.put("red_players", new ArrayList<>(players.get(0).values()));
        result.put("blue_players", new ArrayList<>(players.get(1).values()));
        return result;
    }

    private static boolean wasInside(ShiinaRequest shiina, long matchId) throws java.sql.SQLException {
        if (!shiina.loggedIn) return false;
        ResultSet joined = shiina.mysql.Query(
            "SELECT 1 FROM mp_match_events WHERE match_id = ? AND user_id = ? AND type = 'join' LIMIT 1",
            matchId, shiina.user.id
        );
        return joined != null && joined.next();
    }
}
