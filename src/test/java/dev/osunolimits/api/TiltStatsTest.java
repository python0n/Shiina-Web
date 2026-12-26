package dev.osunolimits.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class TiltStatsTest {

    @Test
    void titles() {
        assertEquals(0, TiltStats.titleFor(0));
        assertEquals(0, TiltStats.titleFor(49));
        assertEquals(1, TiltStats.titleFor(50));
        assertEquals(5, TiltStats.titleFor(9000));

        TiltStats stats = new TiltStats();
        stats.setNervesAndTitle(100);
        assertEquals(1, stats.getTitle());
        assertEquals(150, stats.getNextTitle());
        assertEquals(50, stats.getTitleProgress());
        stats.setNervesAndTitle(800);
        assertEquals(0, stats.getNextTitle());
        assertEquals(100, stats.getTitleProgress());
    }

    @Test
    void cardsOfOnePlayer() {
        Map<String, Integer> cards = new HashMap<>();
        TiltStats.countCards("[{\"event\":\"round\",\"seat\":null},{\"event\":\"card\",\"seat\":0,\"card\":\"hype\"},"
                + "{\"event\":\"card\",\"seat\":1,\"card\":\"peek\"},{\"event\":\"card\",\"seat\":0,\"card\":\"hype\"}]", 0, cards);
        assertEquals(Map.of("hype", 2), cards);
    }
}
