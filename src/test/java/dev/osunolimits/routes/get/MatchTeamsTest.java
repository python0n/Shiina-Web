package dev.osunolimits.routes.get;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MatchTeamsTest {
    private static Map<String, Object> score(int user, int team, long points, double acc, int combo, boolean passed) {
        return new HashMap<>(Map.of("user_id", user, "team", team, "score", points,
                "acc_value", acc, "max_combo", combo, "passed", passed));
    }

    private static final List<Map<String, Object>> SCORES = List.of(
            score(5, 1, 300_000, 0.90, 500, true), score(3, 2, 250_000, 0.99, 400, true),
            score(4, 0, 100_000, 0.97, 200, true), score(6, 1, 90_000, 0.80, 100, false));

    @Test
    void pointsOfTeamsAreAddedAndPlayersWithoutTeamAreRed() {
        List<Map<String, Object>> sides = MatchView.sides(SCORES, true, 3);
        assertEquals("350,000", sides.get(0).get("total"));
        assertEquals("300,000", sides.get(1).get("total"));
        assertEquals(true, sides.get(0).get("won"));
        assertEquals(false, sides.get(1).get("won"));
    }

    @Test
    void otherWinConditions() {
        assertEquals("98.00%", MatchView.sides(SCORES, true, 1).get(0).get("total"));
        assertEquals("600x", MatchView.sides(SCORES, true, 2).get(0).get("total"));
    }

    @Test
    void mapsWonAndPlayers() {
        Map<String, Object> game = Map.of("sides", MatchView.sides(SCORES, true, 0));
        Map<String, Object> solo = Map.of("sides", MatchView.sides(SCORES, false, 0));
        assertNull(MatchView.standings(List.of(solo)));
        Map<String, Object> teams = MatchView.standings(List.of(game, solo, game));
        assertEquals(2, teams.get("red"));
        assertEquals(0, teams.get("blue"));
        assertEquals(2, ((List<?>) teams.get("red_players")).size());
        assertEquals(2, ((List<?>) teams.get("blue_players")).size());
    }
}
