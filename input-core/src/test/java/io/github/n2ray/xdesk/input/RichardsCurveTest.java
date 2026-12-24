package io.github.n2ray.xdesk.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RichardsCurveTest {
    @Test public void theDefaultsAreTuningsConstants() {
        RichardsCurve d = RichardsCurve.DEFAULT;
        assertEquals(Tuning.G_MIN, d.gMin, 0);
        assertEquals(Tuning.G_MAX, d.gMax, 0);
        assertEquals(Tuning.VC_MM_S, d.vc, 0);
        assertEquals(Tuning.K_PER_MM_S, d.k, 0);
        assertEquals(Tuning.NU, d.nu, 0);
        assertSame(d, new Tuning().curve);
    }

    @Test public void theDefaultsHaveNoCliff() {
        // The user's median finger speed is about 41 mm/s: already climbing there, not on a flat floor
        assertTrue(RichardsCurve.DEFAULT.gain(41) > RichardsCurve.DEFAULT.gain(20) + 0.1f);
        assertTrue(RichardsCurve.DEFAULT.gain(80) > RichardsCurve.DEFAULT.gain(41) + 0.1f);
    }

    @Test public void theDefaultsAreTheAgreedOnes() {
        assertEquals("gmin=0.40 gmax=3.20 vc=60 k=0.030 nu=0.40", RichardsCurve.DEFAULT.toString());
    }

    @Test(expected = IllegalArgumentException.class) public void gMaxMustBeAboveGMin() {
        RichardsCurve.of(1, 1, 60, 0.03f, 0.4f);
    }

    @Test(expected = IllegalArgumentException.class) public void gMaxBelowGMinIsRefused() {
        RichardsCurve.of(2, 1.5f, 60, 0.03f, 0.4f);
    }

    @Test(expected = IllegalArgumentException.class) public void nuMustBeAboveZero() {
        RichardsCurve.of(0.4f, 3.2f, 60, 0.03f, 0);
    }

    @Test(expected = IllegalArgumentException.class) public void negativeNuIsRefused() {
        RichardsCurve.of(0.4f, 3.2f, 60, 0.03f, -0.2f);
    }

    @Test(expected = IllegalArgumentException.class) public void kMustBeAboveZero() {
        RichardsCurve.of(0.4f, 3.2f, 60, 0, 0.4f);
    }

    @Test(expected = IllegalArgumentException.class) public void notANumberIsRefused() {
        RichardsCurve.of(0.4f, Float.NaN, 60, 0.03f, 0.4f);
    }

    @Test public void theEdgesOfTheSettingsRangesAreValid() {
        RichardsCurve.of(0.1f, 1.1f, 10, 0.005f, 0.05f);
        RichardsCurve.of(2.0f, 8.0f, 300, 0.2f, 1.0f);
    }

    @Test public void theTuningsCurveDrivesTheGain() {
        Tuning t = new Tuning();
        t.richards = true;
        PointerSpeed s = new PointerSpeed();
        s.reset(0);
        s.add(16, 0, 0, Tuning.NOMINAL_MM_PER_DP);
        float before = s.gain(t, 1, new Recorder());
        t.curve = RichardsCurve.of(1, 2, 60, 0.03f, 0.4f);
        assertEquals(RichardsCurve.DEFAULT.gain(0), before, 1e-5);
        assertEquals(t.curve.gain(0), s.gain(t, 1, new Recorder()), 1e-5);
        assertTrue(t.curve.gain(0) >= 1);
    }

    @Test public void samplesMatchTheGain() {
        RichardsCurve c = RichardsCurve.of(0.5f, 4, 80, 0.05f, 0.7f);
        float[] g = c.sample(300, 31);
        assertEquals(31, g.length);
        for (int i = 0; i < g.length; i++) assertEquals(c.gain(10f * i), g[i], 1e-6);
    }

    @Test public void samplesIncludeBothEnds() {
        float[] g = RichardsCurve.DEFAULT.sample(300, 120);
        assertEquals(RichardsCurve.DEFAULT.gain(0), g[0], 0);
        assertEquals(RichardsCurve.DEFAULT.gain(300), g[119], 1e-6);
    }

    @Test(expected = IllegalArgumentException.class) public void oneSampleIsNotACurve() {
        RichardsCurve.DEFAULT.sample(300, 1);
    }

    @Test public void theGraphTopClearsTheCeilingAndTheOneToOneLine() {
        assertEquals(3.52f, RichardsCurve.graphTop(RichardsCurve.DEFAULT), 1e-5);
        assertTrue(RichardsCurve.graphTop(RichardsCurve.of(0.1f, 1, 60, 0.03f, 0.4f)) > 1);
    }
}
