package dev.osunolimits.routes.get.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class DiscordLinkTest {

    @Test
    void codesAreOnlyLettersAndDigits() {
        assertTrue(DiscordLink.isCode("abcDEF0123456789abcDEF"));
        assertFalse(DiscordLink.isCode("short"));
        assertFalse(DiscordLink.isCode("abcDEF0123456789abcDEF:*"));
        assertFalse(DiscordLink.isCode(null));
    }

    @Test
    void brokenEntriesAreIgnored() {
        assertNull(DiscordLink.parse(null));
        assertNull(DiscordLink.parse("[1]"));
        assertNull(DiscordLink.parse("{broken"));
        assertNull(DiscordLink.parse("{\"id\":\"12\",\"name\":\"x\"}"));
        assertNotNull(DiscordLink.parse("{\"id\":\"123456789012345678\",\"name\":\"x\"}"));
    }

    @Test
    void theBotGetsBothAccounts() {
        assertEquals("{\"discord_id\":\"123456789012345678\",\"discord_name\":\"x\",\"user_id\":7,\"name\":\"Some Player\"}",
                DiscordLink.answer(DiscordLink.parse("{\"id\":\"123456789012345678\",\"name\":\"x\"}"), 7, "Some Player"));
    }
}
