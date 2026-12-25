package dev.osunolimits.modules.training;

import static org.junit.jupiter.api.Assertions.*;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;

import dev.osunolimits.modules.training.SkillProfile.Try;

class SkillProfileTest {

    private static final long NOW = 1_800_000_000L, DAY = 86400;

    private static Map<String, Object> number(String key, double value, double server) {
        return Map.of("key", key, "value", value, "server", server);
    }

    private static List<Object> tips(double shortBy, double spread, double miss, Map<String, Object> habits, int clean) {
        return SkillProfile.tips(List.of(number("short", shortBy, 3), number("spread", spread, 30),
                number("miss", miss, 2), number("ur", 120, 110)), habits, clean, null).stream().map(t -> t.get("key")).toList();
    }

    @Test
    void measureSurvivesSaving() {
        String empty = PlayMeasure.empty().save();
        assertEquals(empty, PlayMeasure.read(empty).save());
        String one = "10 1 9 -0.500 2.250 0.125 3 900 2" + empty;
        PlayMeasure m = PlayMeasure.read(one);
        assertEquals(one, m.save());
        m.add(PlayMeasure.read(one));
        assertEquals(20, m.jumps[0][PlayMeasure.N]);
        assertEquals(-1, m.jumps[0][PlayMeasure.ALONG]);
        assertNull(PlayMeasure.read("1 2 3"));
    }

    @Test
    void habitsCountTriesInARow() {
        List<Try> tries = new ArrayList<>();
        long at = NOW - 60 * DAY;
        // 60 maps left after one failed try, 40 maps passed on the fifth one
        for (int i = 0; i < 60; i++) tries.add(new Try(at += 60, i, false));
        for (int i = 0; i < 40; i++) for (int k = 1; k <= 5; k++) tries.add(new Try(at += 60, 1000 + i, k == 5));
        // four sessions in the last four weeks
        for (int i = 4; i > 0; i--) tries.add(new Try(NOW - i * DAY, 5000 + i, true));
        Map<String, Object> h = SkillProfile.habits(tries, List.of(), NOW);
        assertEquals(62, ((Number) h.get("single")).intValue()); // 64 of 104
        assertEquals(1.0, h.get("sessions"));
        // no row for 2-3 tries: the tip still has to compare one try with 4-6 of them
        Map<String, Object> stay = SkillProfile.tips(List.of(number("short", 3, 3), number("spread", 30, 30),
                number("miss", 2, 2), number("ur", 120, 110)), h, 0, null).get(0);
        assertEquals("stay", stay.get("key"));
        assertEquals(100, ((Number) stay.get("more")).intValue());
        assertTrue(((Number) stay.get("once")).intValue() < 10);
    }

    @Test
    void sessionsOnAnotherServerCount() {
        List<Try> tries = List.of(new Try(NOW - 2 * DAY, 1, true));
        List<Long> imported = List.of(NOW - 2 * DAY + 600, NOW - 5 * DAY, NOW - 9 * DAY, NOW - 9 * DAY + 60, NOW - 20 * DAY, NOW - 50 * DAY);
        assertEquals(1.0, SkillProfile.habits(tries, imported, NOW).get("sessions")); // 4 in 4 weeks
        Map<String, Object> elsewhere = Map.of("single", 40, "rates", List.of(), "sessions", 1.0, "elsewhere", true);
        assertEquals(List.of(), tips(4, 30, 2, elsewhere, 0));
    }

    @Test
    void periodsWhereTheAimChanged() {
        double[] months = {5, 6.5, 4.3, 5, 12, 14, 11.5, 13, 12.5, 11.8};
        TreeMap<YearMonth, SkillProfile.Jumps> jumps = new TreeMap<>();
        TreeMap<YearMonth, List<SkillProfile.Play>> plays = new TreeMap<>();
        Map<YearMonth, Integer> played = new HashMap<>();
        YearMonth start = YearMonth.of(2024, 7);
        for (int i = 0; i < months.length; i++) {
            YearMonth m = start.plusMonths(i);
            jumps.put(m, new SkillProfile.Jumps(2, months[i], 31, 120));
            // 200 hits in both middle groups, all of them short by the same part of the radius
            String group = "200 0 200 " + Math.round(-2 * months[i]) + " 30 0 20 28800 0";
            plays.put(m, Collections.nCopies(20, new SkillProfile.Play(0, PlayMeasure.read(";" + group + ";" + group + ";;;;;;"), true)));
            played.put(m, 100);
        }
        List<Map<String, Object>> periods = SkillProfile.periods(jumps, plays, played);
        assertEquals(List.of("2024-07 2024-10", "2024-11 2025-04"), periods.stream().map(p -> p.get("from") + " " + p.get("to")).toList());
        assertEquals(100, periods.get(1).get("tries"));
        assertEquals(80, periods.get(0).get("plays"));
        // one worse month is not a period
        jumps.replaceAll((m, j) -> new SkillProfile.Jumps(2, m.equals(start.plusMonths(4)) ? 7 : 5, 31, 120));
        assertEquals(1, SkillProfile.periods(jumps, plays, played).size());
    }

    @Test
    void moreAndLessPlaying() {
        Map<YearMonth, SkillProfile.Jumps> jumps = new HashMap<>();
        Map<YearMonth, Integer> played = new HashMap<>();
        YearMonth start = YearMonth.of(2026, 1);
        for (int i = 0; i < 8; i++) {
            boolean much = i % 2 == 0;
            jumps.put(start.plusMonths(i), new SkillProfile.Jumps(2, (much ? 8 : 12) + i * 0.1, 30, 120));
            played.put(start.plusMonths(i), much ? 900 : 200);
        }
        Map<String, Object> a = SkillProfile.amount(jumps, played, YearMonth.of(2026, 12));
        assertEquals(900L, a.get("more"));
        assertEquals(200L, a.get("less"));
        assertEquals(8.3, a.get("moreShort"));
        assertEquals(12.4, a.get("lessShort"));
        assertEquals(false, a.get("same"));
        // the same amount of aim everywhere: nothing to see
        jumps.replaceAll((m, j) -> new SkillProfile.Jumps(2, 10 + m.getMonthValue() * 0.1, 30, 120));
        assertEquals(true, SkillProfile.amount(jumps, played, YearMonth.of(2026, 12)).get("same"));
        // the current month is not over yet, and five are too few
        assertNull(SkillProfile.amount(jumps, played, YearMonth.of(2026, 6)));
    }

    @Test
    void tipsNeedARealDifference() {
        Map<String, Object> fine = Map.of("single", 40, "rates", List.of(), "sessions", 5.0);
        assertEquals(List.of(), tips(4, 30.9, 2.5, fine, 0));
        assertEquals(List.of("reach", "misses"), tips(11, 31, 3.9, fine, 0));
        assertEquals(List.of("precision", "streams"), tips(4, 35, 3.9, fine, 165));
        assertEquals(List.of("regular"), tips(4, 30, 2, Map.of("single", 40, "rates", List.of(), "sessions", 1.5), 0));
    }
}
