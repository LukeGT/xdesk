package io.github.n2ray.xdesk.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

public class StandardTimingsTest {
    @Test public void theDefaultsAreTheAgreedOnes() {
        StandardTimings d = StandardTimings.DEFAULT;
        assertEquals(120, d.dragAfterMs);
        assertEquals(150, d.followUpMs);
        assertEquals(Tuning.SLOP_DP, d.slopDp, 0);
        assertSame(d, new Tuning().standard);
    }

    @Test public void theEdgesOfTheRangesAreValid() {
        StandardTimings.of(40, 50, 2);
        StandardTimings.of(300, 400, 20);
    }

    @Test(expected = IllegalArgumentException.class) public void dragAfterBelowItsRange() { StandardTimings.of(39, 150, 8); }
    @Test(expected = IllegalArgumentException.class) public void dragAfterAboveItsRange() { StandardTimings.of(301, 150, 8); }
    @Test(expected = IllegalArgumentException.class) public void followUpBelowItsRange() { StandardTimings.of(120, 49, 8); }
    @Test(expected = IllegalArgumentException.class) public void followUpAboveItsRange() { StandardTimings.of(120, 401, 8); }
    @Test(expected = IllegalArgumentException.class) public void slopBelowItsRange() { StandardTimings.of(120, 150, 1.5f); }
    @Test(expected = IllegalArgumentException.class) public void slopAboveItsRange() { StandardTimings.of(120, 150, 20.5f); }
    @Test(expected = IllegalArgumentException.class) public void slopNotANumber() { StandardTimings.of(120, 150, Float.NaN); }

    @Test public void toStringNamesTheValues() {
        assertEquals("dragAfter=120 followUp=150 slop=8.0", StandardTimings.DEFAULT.toString());
    }
}
