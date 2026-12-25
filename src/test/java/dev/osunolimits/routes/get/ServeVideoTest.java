package dev.osunolimits.routes.get;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ServeVideoTest {

    private static void check(String header, long from, long to) {
        assertEquals(new ServeVideo.Part(from, to), ServeVideo.part(header, 1000));
    }

    @Test
    void parts() {
        check(null, 0, 999);
        check("bytes=0-", 0, 999);
        check("bytes=100-199", 100, 199);
        check("bytes=900-5000", 900, 999);
        check("bytes=-10", 990, 999);
        check("bytes=-5000", 0, 999);
        assertNull(ServeVideo.part("bytes=1000-", 1000));
        assertNull(ServeVideo.part("bytes=-0", 1000));
    }

    @Test
    void nonsenseMeansWholeFile() {
        check("bytes=-", 0, 999);
        check("bytes=5-1", 0, 999);
        check("bytes=0-1,5-6", 0, 999);
        check("lines=0-1", 0, 999);
    }
}
