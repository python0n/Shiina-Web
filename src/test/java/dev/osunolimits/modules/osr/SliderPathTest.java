package dev.osunolimits.modules.osr;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;

import org.junit.jupiter.api.Test;

class SliderPathTest {

    @Test
    void hugeCurveDoesNotHang() {
        StringBuilder curve = new StringBuilder("B");
        for (int i = 0; i < 9000; i++) curve.append('|').append(i % 2 == 0 ? 500 : 0).append(':').append(i % 380);
        SliderPath path = assertTimeoutPreemptively(Duration.ofSeconds(10),
                () -> SliderPath.parse(0, 0, curve.toString(), 300));
        assertEquals(300, path.getLength(), 0.01);
    }

    @Test
    void ordinaryCurveKeepsItsShape() {
        SliderPath path = SliderPath.parse(0, 0, "B|100:200|200:0", 1_000);
        float[] middle = SliderPath.parse(0, 0, "B|100:200|200:0", 0).positionAt(0.5);
        assertEquals(1_000, path.getLength(), 0.01);
        assertEquals(100, middle[0], 0.5);
        assertEquals(100, middle[1], 0.5);
    }
}
