package app.clipstudio.mobile;

import static org.junit.Assert.*;

import org.junit.Test;

public class AdsTest {
    @Test public void theAdCannotBeSkippedAtFirst() {
        assertFalse(Ads.skippable(0));
        assertFalse(Ads.skippable(14));
    }

    @Test public void theAdCanBeSkippedWhenItEnds() {
        assertTrue(Ads.skippable(15));
        assertTrue(Ads.skippable(40));
    }

    @Test public void countdownCountsDownAndThenSaysItCanComeOff() {
        assertEquals("Remove the watermark in 15s", Ads.countdown(0));
        assertEquals("Remove the watermark in 1s", Ads.countdown(14));
        assertEquals("The watermark can come off now", Ads.countdown(15));
    }
}
