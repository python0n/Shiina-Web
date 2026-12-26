package dev.osunolimits.modules.utils;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TotpTest {

    /** "12345678901234567890", the secret of the examples in RFC 6238. */
    private static final String SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";

    @Test
    void sameCodesAsInTheStandard() {
        assertArrayEquals("12345678901234567890".getBytes(), Totp.decode(SECRET));
        assertEquals("287082", Totp.code(SECRET, 59 / 30));
        assertEquals("081804", Totp.code(SECRET, 1111111109L / 30));
        assertEquals("050471", Totp.code(SECRET, 1111111111L / 30));
        assertEquals("005924", Totp.code(SECRET, 1234567890L / 30));
        assertEquals("279037", Totp.code(SECRET, 2000000000L / 30));
    }

    @Test
    void aCodeWorksOnceAndForAMoment() {
        long now = 1234567890L * 1000;
        long step = now / 30_000;
        assertEquals(step, Totp.check(SECRET, "005924", 0, now));
        assertEquals(step, Totp.check(SECRET, "005924", 0, now + 30_000));
        assertEquals(-1, Totp.check(SECRET, "005924", step, now));
        assertEquals(-1, Totp.check(SECRET, "005924", 0, now + 60_000));
        assertEquals(-1, Totp.check(SECRET, "", 0, now));
    }

    @Test
    void onlyPagesOfThePanelAreOpenedAfterTheCode() {
        assertEquals("/ap/users?page=2&q=a%20b", TwoFactor.safePath("/ap/users?page=2&q=a%20b"));
        for (String bad : new String[] {null, "", "//evil.example", "https://evil.example", "/ap", "/ap/\"><script>", "/ap/..\\x"}) {
            assertEquals("/ap/start", TwoFactor.safePath(bad));
        }
        assertTrue(TwoFactor.required(1 << 12) && TwoFactor.required(1 << 14) && !TwoFactor.required(1 << 11));
        assertTrue(TwoFactor.allowed(1 << 11) && !TwoFactor.allowed(3));
    }
}
