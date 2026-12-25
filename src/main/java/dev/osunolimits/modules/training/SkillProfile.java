package dev.osunolimits.modules.training;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.ToDoubleFunction;
import java.util.stream.LongStream;

import static dev.osunolimits.modules.training.PlayMeasure.*;

/**
 * Where a player is better or worse than before and than the rest of the server, and what to train because of that.
 * Everything comes from measures and fixed rules, so every tip can say where it is from.
 */
public final class SkillProfile {

    /** imported: from the computer of the player, not played on this server */
    public record Play(long at, PlayMeasure measure, boolean imported) {}
    public record Try(long at, int map, boolean passed) {}

    /**
     * Jumps of a middle speed (25-45 radiuses a second), both groups counting the same, so months with harder maps
     * can be compared with months with easier ones.
     * shortBy: how far before the centre the cursor stops, in % of the radius; spread: of the hits around their middle, in % of the radius
     */
    public record Jumps(double miss, double shortBy, double spread, double ur) {}

    private static final int[] MIDDLE = {1, 2};
    private static final int ENOUGH_HITS = 150, ENOUGH_PLAYERS = 3, ENOUGH_MONTHS = 6;
    private static final double PERIOD_COST = 10;
    private static final long DAY = 86400;
    private static final int NOW_DAYS = 60;
    private static final int BREAK = 45 * 60;

    private SkillProfile() {}

    static Jumps jumps(PlayMeasure m) {
        double miss = 0, shortBy = 0, spread = 0, err = 0;
        for (int g : MIDDLE) {
            double[] s = m.jumps[g];
            if (s[HIT] < ENOUGH_HITS) return null;
            double along = s[ALONG] / s[HIT], side = s[SIDE] / s[HIT];
            miss += 100 * s[MISS] / s[N];
            shortBy -= 100 * along;
            spread += 100 * Math.sqrt((s[ALONG2] / s[HIT] - along * along + s[SIDE2] / s[HIT] - side * side) / 2);
            err += s[ERR2] / s[HIT];
        }
        int n = MIDDLE.length;
        return new Jumps(miss / n, shortBy / n, spread / n, 10 * Math.sqrt(err / n));
    }

    private static PlayMeasure sum(List<Play> plays) {
        PlayMeasure m = PlayMeasure.empty();
        for (Play p : plays) m.add(p.measure());
        return m;
    }

    private static Double median(List<Double> v) {
        if (v.size() < ENOUGH_PLAYERS) return null;
        double[] s = v.stream().mapToDouble(d -> d).sorted().toArray();
        return s.length % 2 == 1 ? s[s.length / 2] : (s[s.length / 2 - 1] + s[s.length / 2]) / 2;
    }

    private static YearMonth month(long at, ZoneId zone) {
        return YearMonth.from(Instant.ofEpochSecond(at).atZone(zone));
    }

    /**
     * numbers for the page and for the game; null as long as there is too little to say
     *
     * elsewhere: playcount of months on the official server, as typed in by the player
     */
    public static Map<String, Object> build(List<Play> plays, List<Try> tries, List<PlayMeasure> others,
            Map<YearMonth, Integer> elsewhere, long now, ZoneId zone) {
        if (plays.isEmpty()) return null;
        // "now" is the last two months of playing, or more when there was little of it
        long last = plays.get(plays.size() - 1).at();
        Jumps today = null;
        List<Play> recent = plays;
        for (int days = NOW_DAYS; days <= 16 * NOW_DAYS && today == null; days *= 2) {
            long from = last - days * DAY;
            recent = plays.stream().filter(p -> p.at() >= from).toList();
            today = jumps(sum(recent));
        }
        if (today == null) return null;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("plays", plays.size());
        out.put("recentPlays", recent.size());

        List<Jumps> server = others.stream().map(SkillProfile::jumps).filter(j -> j != null).toList();
        List<Map<String, Object>> numbers = new ArrayList<>();
        numbers.add(number("short", today.shortBy(), server, Jumps::shortBy));
        numbers.add(number("spread", today.spread(), server, Jumps::spread));
        numbers.add(number("miss", today.miss(), server, Jumps::miss));
        numbers.add(number("ur", today.ur(), server, Jumps::ur));
        out.put("numbers", numbers);

        // months
        TreeMap<YearMonth, List<Play>> byMonth = new TreeMap<>();
        for (Play p : plays) byMonth.computeIfAbsent(month(p.at(), zone), k -> new ArrayList<>()).add(p);
        TreeMap<YearMonth, Integer> here = new TreeMap<>(), played = new TreeMap<>();
        for (Try t : tries) here.merge(month(t.at(), zone), 1, Integer::sum);
        // without the playcount passed maps from the computer are all that is known about playing elsewhere
        for (Play p : plays) if (p.imported() && !elsewhere.containsKey(month(p.at(), zone))) played.merge(month(p.at(), zone), 1, Integer::sum);
        here.forEach((m, n) -> played.merge(m, n, Integer::sum));
        elsewhere.forEach((m, n) -> played.merge(m, n, Integer::sum));
        List<Map<String, Object>> months = new ArrayList<>();
        TreeMap<YearMonth, Jumps> jumpsOf = new TreeMap<>();
        byMonth.forEach((m, list) -> {
            Jumps j = jumps(sum(list));
            if (j != null) jumpsOf.put(m, j);
        });
        if (!played.isEmpty()) {
            YearMonth end = played.lastKey(), first = end.minusMonths(11);
            for (YearMonth m = played.firstKey().isAfter(first) ? played.firstKey() : first; !m.isAfter(end); m = m.plusMonths(1)) {
                Jumps j = jumpsOf.get(m);
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("month", m.toString());
                row.put("tries", played.getOrDefault(m, 0));
                if (j != null) {
                    row.put("short", round(j.shortBy()));
                    row.put("miss", round(j.miss()));
                }
                months.add(row);
            }
        }
        out.put("months", months);
        out.put("years", years(byMonth, played));
        List<Map<String, Object>> periods = periods(jumpsOf, byMonth, played);
        out.put("periods", periods);
        out.put("steady", steady(periods));
        Map<String, Object> amount = amount(jumpsOf, played, month(now, zone));
        if (amount != null) out.put("amount", amount);

        // streams
        PlayMeasure m = sum(recent);
        List<Map<String, Object>> streams = new ArrayList<>();
        int cleanTo = 0;
        for (int g = 0; g < m.streams.length; g++) {
            double[] s = m.streams[g];
            if (s[HIT] < ENOUGH_HITS) continue;
            double bad = 100 * s[BAD] / s[HIT], miss = 100 * s[MISS] / s[N];
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("from", STREAM_BPM[g]);
            row.put("to", g + 2 < STREAM_BPM.length ? STREAM_BPM[g + 1] : 0);
            row.put("bad", round(bad));
            row.put("miss", round(miss));
            row.put("ur", Math.round(10 * Math.sqrt(s[ERR2] / s[HIT])));
            boolean ok = bad <= 25 && miss <= 5;
            row.put("clean", ok);
            if (ok) {
                cleanTo = g + 2 < STREAM_BPM.length ? STREAM_BPM[g + 1] : STREAM_BPM[g];
            }
            streams.add(row);
        }
        out.put("streams", streams);
        out.put("cleanBpm", cleanTo);

        Map<String, Object> habits = habits(tries, plays.stream().filter(Play::imported).map(Play::at).toList(), now);
        // the days of playing are not known when most of it happens elsewhere
        YearMonth recently = month(now, zone).minusMonths(2);
        habits.put("elsewhere", elsewhere.entrySet().stream().filter(e -> !e.getKey().isBefore(recently)).mapToInt(Map.Entry::getValue).sum()
                > here.tailMap(recently).values().stream().mapToInt(n -> n).sum());
        out.put("habits", habits);
        out.put("tips", tips(numbers, habits, cleanTo, best(periods)));
        return out;
    }

    private static Map<String, Object> number(String key, double value, List<Jumps> server, ToDoubleFunction<Jumps> of) {
        Map<String, Object> n = new LinkedHashMap<>();
        n.put("key", key);
        n.put("value", round(value));
        Double rest = median(server.stream().map(of::applyAsDouble).toList());
        if (rest != null) n.put("server", round(rest));
        return n;
    }

    /**
     * The months split where the aim changed for longer than a month: the split with the smallest
     * distance of months from the mean of their period, where every period costs PERIOD_COST.
     */
    static List<Map<String, Object>> periods(TreeMap<YearMonth, Jumps> jumps, Map<YearMonth, List<Play>> plays, Map<YearMonth, Integer> played) {
        List<Map<String, Object>> out = new ArrayList<>();
        List<YearMonth> months = new ArrayList<>(jumps.keySet());
        int n = months.size();
        if (n < 4) return out;
        double[] v = new double[n], w = new double[n];
        for (int i = 0; i < n; i++) {
            v[i] = jumps.get(months.get(i)).shortBy();
            w[i] = Math.min(plays.get(months.get(i)).size(), 150) / 150.0;
        }
        double[] cost = new double[n + 1];
        int[] from = new int[n + 1];
        for (int end = 1; end <= n; end++) {
            cost[end] = Double.MAX_VALUE;
            for (int start = 0; start <= end - 2; start++) {
                if (cost[start] == Double.MAX_VALUE) continue;
                double sum = 0, weight = 0, square = 0;
                for (int i = start; i < end; i++) {
                    sum += w[i] * v[i];
                    weight += w[i];
                    square += w[i] * v[i] * v[i];
                }
                double c = cost[start] + square - sum * sum / weight + PERIOD_COST;
                if (c < cost[end]) {
                    cost[end] = c;
                    from[end] = start;
                }
            }
        }
        for (int end = n; end > 0; end = from[end]) {
            YearMonth first = months.get(from[end]), last = months.get(end - 1);
            List<Play> all = new ArrayList<>();
            int tries = 0, count = 0;
            for (YearMonth m = first; !m.isAfter(last); m = m.plusMonths(1), count++) {
                all.addAll(plays.getOrDefault(m, List.of()));
                tries += played.getOrDefault(m, 0);
            }
            Jumps j = jumps(sum(all));
            if (j == null) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("from", first.toString());
            row.put("to", last.toString());
            row.put("short", round(j.shortBy()));
            row.put("spread", round(j.spread()));
            row.put("miss", round(j.miss()));
            row.put("plays", all.size());
            row.put("tries", Math.round((float) tries / count));
            out.add(0, row);
        }
        return out;
    }

    private static Map<String, Object> best(List<Map<String, Object>> periods) {
        return periods.size() < 2 ? null : periods.stream().filter(p -> (int) p.get("plays") >= 100)
                .min(Comparator.comparingDouble(p -> (double) p.get("short"))).orElse(null);
    }

    /** The hits were spread the same all the time while their centre moved: it is not about a steady hand. */
    private static boolean steady(List<Map<String, Object>> periods) {
        if (periods.size() < 2) return false;
        var spread = periods.stream().mapToDouble(p -> (double) p.get("spread")).summaryStatistics();
        var shortBy = periods.stream().mapToDouble(p -> (double) p.get("short")).summaryStatistics();
        return spread.getMax() - spread.getMin() < 2.5 && shortBy.getMax() - shortBy.getMin() > 3;
    }

    /** Every year with the number of tries and the numbers of its plays, when there is more than one. */
    private static List<Map<String, Object>> years(TreeMap<YearMonth, List<Play>> plays, TreeMap<YearMonth, Integer> played) {
        TreeMap<Integer, Integer> tries = new TreeMap<>();
        played.forEach((m, n) -> tries.merge(m.getYear(), n, Integer::sum));
        List<Map<String, Object>> out = new ArrayList<>();
        if (tries.size() < 2) return out;
        tries.forEach((year, n) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("year", year);
            row.put("tries", n);
            Jumps j = jumps(sum(plays.subMap(YearMonth.of(year, 1), true, YearMonth.of(year, 12), true).values().stream().flatMap(List::stream).toList()));
            if (j != null) {
                row.put("short", round(j.shortBy()));
                row.put("miss", round(j.miss()));
                row.put("ur", Math.round(j.ur()));
            }
            out.add(row);
        });
        return out;
    }

    /**
     * Months with more playing against months with less of it: does the aim follow?
     * same is true when the difference is no bigger than what such months differ by anyway.
     */
    static Map<String, Object> amount(Map<YearMonth, Jumps> jumps, Map<YearMonth, Integer> played, YearMonth current) {
        List<YearMonth> months = jumps.keySet().stream().filter(m -> m.isBefore(current) && played.getOrDefault(m, 0) > 0)
                .sorted(Comparator.comparing(played::get)).toList();
        if (months.size() < ENOUGH_MONTHS) return null;
        int half = months.size() / 2;
        List<YearMonth> less = months.subList(0, half), more = months.subList(months.size() - half, months.size());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("months", months.size());
        out.put("less", Math.round(mean(less, played::get)));
        out.put("more", Math.round(mean(more, played::get)));
        double a = mean(less, m -> jumps.get(m).shortBy()), b = mean(more, m -> jumps.get(m).shortBy());
        out.put("lessShort", round(a));
        out.put("moreShort", round(b));
        out.put("lessMiss", round(mean(less, m -> jumps.get(m).miss())));
        out.put("moreMiss", round(mean(more, m -> jumps.get(m).miss())));
        double spread = Math.sqrt((mean(less, m -> Math.pow(jumps.get(m).shortBy() - a, 2)) + mean(more, m -> Math.pow(jumps.get(m).shortBy() - b, 2))) / (half - 1));
        out.put("same", Math.abs(a - b) < Math.max(1, 2 * spread));
        return out;
    }

    private static double mean(List<YearMonth> months, ToDoubleFunction<YearMonth> of) {
        return months.stream().mapToDouble(of).average().orElse(0);
    }

    /** How somebody plays: staying on a map or not, and how often they sit down to it. */
    static Map<String, Object> habits(List<Try> tries, List<Long> importedAt, long now) {
        int[] ends = {1, 3, 6, 10};
        int[][] byLength = new int[ends.length][2]; // {rows of tries, of them ended with a pass at some point}
        int rows = 0, single = 0;     // of the last three months
        int allRows = 0, allSingle = 0;
        for (int i = 0; i < tries.size(); ) {
            int j = i;
            boolean passed = false;
            while (j < tries.size() && tries.get(j).map() == tries.get(i).map()) passed |= tries.get(j++).passed();
            int length = j - i;
            allRows++;
            if (length == 1) allSingle++;
            if (tries.get(i).at() >= now - 90 * DAY) {
                rows++;
                if (length == 1) single++;
            }
            for (int k = 0; k < ends.length; k++) {
                if (length > ends[k]) continue;
                byLength[k][0]++;
                if (passed) byLength[k][1]++;
                break;
            }
            i = j;
        }
        Map<String, Object> out = new LinkedHashMap<>();
        if (rows < 50) { rows = allRows; single = allSingle; }
        out.put("single", rows == 0 ? 0 : Math.round(100f * single / rows));
        List<Map<String, Object>> rates = new ArrayList<>();
        for (int k = 0; k < ends.length; k++) {
            if (byLength[k][0] < 20) continue;
            rates.add(Map.of("from", k == 0 ? 1 : ends[k - 1] + 1, "to", ends[k], "passed", Math.round(100f * byLength[k][1] / byLength[k][0])));
        }
        out.put("rates", rates);
        int sessions = 0;
        long before = 0;
        for (long at : LongStream.concat(tries.stream().mapToLong(Try::at), importedAt.stream().mapToLong(n -> n)).sorted().toArray()) {
            if (at >= now - 28 * DAY && at - before > BREAK) sessions++;
            before = at;
        }
        out.put("sessions", round(sessions / 4.0));
        return out;
    }

    /** What to train, the most important first. goal is what the number should get to. */
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> tips(List<Map<String, Object>> numbers, Map<String, Object> habits, int clean, Map<String, Object> best) {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Map<String, Object>> by = new LinkedHashMap<>();
        for (Map<String, Object> n : numbers) by.put((String) n.get("key"), n);
        double shortBy = (double) by.get("short").get("value"), spread = (double) by.get("spread").get("value");
        Double shortServer = (Double) by.get("short").get("server"), spreadServer = (Double) by.get("spread").get("server");
        double usual = shortServer == null ? 5 : shortServer;
        if (shortBy > usual + 4) {
            Map<String, Object> t = tip("reach", shortBy, round((shortBy + usual) / 2));
            if (best != null && (double) best.get("short") < shortBy - 1.5) t.put("best", best);
            out.add(t);
        }
        double miss = (double) by.get("miss").get("value");
        Double missServer = (Double) by.get("miss").get("server");
        if (spreadServer != null && spread > spreadServer * 1.05) out.add(tip("precision", spread, spreadServer));
        else if (missServer != null && miss > missServer * 1.5 && miss > missServer + 1) out.add(tip("misses", miss, missServer));
        long single = ((Number) habits.get("single")).longValue();
        List<Map<String, Object>> rates = (List<Map<String, Object>>) habits.get("rates");
        Object once = passed(rates, 1), more = passed(rates, 4);
        if (single > 60 && once != null && more != null) {
            Map<String, Object> t = tip("stay", single, 50);
            t.put("once", once);
            t.put("more", more);
            out.add(t);
        }
        double sessions = (double) habits.get("sessions");
        if (sessions < 4 && !Boolean.TRUE.equals(habits.get("elsewhere"))) out.add(tip("regular", sessions, 4));
        if (clean > 0) out.add(tip("streams", clean, 0));
        return out;
    }

    private static Object passed(List<Map<String, Object>> rates, int from) {
        for (Map<String, Object> r : rates) if (r.get("from").equals(from)) return r.get("passed");
        return null;
    }

    private static Map<String, Object> tip(String key, Object value, Object goal) {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("key", key);
        t.put("value", value);
        t.put("goal", goal);
        return t;
    }

    static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
