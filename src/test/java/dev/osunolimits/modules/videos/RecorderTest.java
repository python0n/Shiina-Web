package dev.osunolimits.modules.videos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

public class RecorderTest {

    @Test
    void idsAreOnlyOurs() {
        assertTrue(Recorder.isId("ni4OsjvTydAX"));
        assertFalse(Recorder.isId("../people/u3"));
        assertFalse(Recorder.isId(null));
        assertTrue(Recorder.isSkin("9884d21112"));
        assertFalse(Recorder.isSkin("default"));
        assertFalse(Recorder.isSkin("9884d21112/.."));
    }

    @Test
    void errorsAreSentences() {
        assertEquals("The queue is full.", Recorder.sentence("the queue is full"));
        assertEquals("Something went wrong.", Recorder.sentence(null));
        assertEquals("Done.", Recorder.sentence("Done."));
    }
}
