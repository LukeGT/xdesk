package io.github.n2ray.xdesk.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RichardsAccelTest {
    private static final float MM = Tuning.NOMINAL_MM_PER_DP;

    @Test public void startsAtGmin() {
        // At 0 mm/s the curve is still near its floor (the skewed default leaves a little of the climb)
        assertEquals(Tuning.G_MIN, RichardsCurve.DEFAULT.gain(0), 0.15f);
    }

    @Test public void endsAtGmax() {
        assertEquals(Tuning.G_MAX, RichardsCurve.DEFAULT.gain(5000), 0.001f);
    }

    @Test public void growsWithSpeed() {
        float last = RichardsCurve.DEFAULT.gain(0);
        for (float v = 5; v <= 1000; v += 5) {
            float g = RichardsCurve.DEFAULT.gain(v);
            assertTrue("at " + v, g >= last);
            last = g;
        }
    }

    @Test public void valueAtVcFollowsTheFormula() {
        double expected = Tuning.G_MIN + (Tuning.G_MAX - Tuning.G_MIN) / Math.pow(1 + Tuning.NU, 1 / Tuning.NU);
        assertEquals(expected, RichardsCurve.DEFAULT.gain(Tuning.VC_MM_S), 1e-4);
    }

    @Test public void nuOneIsTheStandardLogistic() {
        for (float v = 0; v <= 300; v += 25) {
            double logistic = 0.5 + 2.0 / (1 + Math.exp(-0.05 * (v - 100)));
            assertEquals(logistic, RichardsCurve.of(0.5f, 2.5f, 100, 0.05f, 1).gain(v), 1e-4);
        }
    }

    @Test public void settingOffKeepsTheOldGain() {
        Tuning t = new Tuning();
        PointerSpeed s = new PointerSpeed();
        assertEquals(t.gain(10), s.gain(t, 10, new Recorder()), 0);
    }

    @Test public void pointerSpeedMultipliesTheCurve() {
        Tuning t = new Tuning();
        t.richards = true;
        t.pointerSpeed = 2;
        PointerSpeed s = new PointerSpeed();
        s.reset(0);
        assertEquals(2 * RichardsCurve.DEFAULT.gain(0), s.gain(t, 10, new Recorder()), 1e-5);
    }

    /** A finger at a steady speed (mm/s) for ms milliseconds, sampled every stepMs. */
    private static PointerSpeed steady(float mmPerSecond, long ms, long stepMs) {
        PointerSpeed s = new PointerSpeed();
        s.reset(0);
        for (long time = stepMs; time <= ms; time += stepMs) s.add(time, mmPerSecond * stepMs / 1000f / MM, 0, MM);
        return s;
    }

    @Test public void speedIsDistanceOverTime() {
        assertEquals(200f, steady(200, 200, 16).mmPerSecond(), 0.5f);
    }

    @Test public void speedDoesNotDependOnTheSampleRate() {
        // The same steady 150 mm/s at 60 and 240 Hz
        assertEquals(steady(150, 400, 16).mmPerSecond(), steady(150, 400, 4).mmPerSecond(), 0.5f);
        assertEquals(RichardsCurve.DEFAULT.gain(steady(150, 400, 16).mmPerSecond()), RichardsCurve.DEFAULT.gain(steady(150, 400, 4).mmPerSecond()), 0.01f);
    }

    @Test public void aRampGivesAboutTheSameSpeedAtAnyRate() {
        // Speed rising 0 to 320 mm/s over 320 ms (multiple of both 16 and 4 ms), travel being the integral
        float[] end = new float[2];
        long[] steps = {16, 4};
        for (int k = 0; k < 2; k++) {
            PointerSpeed s = new PointerSpeed();
            s.reset(0);
            float prev = 0;
            for (long time = steps[k]; time <= 320; time += steps[k]) {
                float pos = 0.5f * 1000f * time / 1000f * time / 1000f;
                s.add(time, (pos - prev) / MM, 0, MM);
                prev = pos;
            }
            end[k] = s.mmPerSecond();
        }
        assertEquals(end[0], end[1], 15f);
    }

    @Test public void smoothingSoftensAJitter() {
        PointerSpeed s = new PointerSpeed();
        s.reset(0);
        // 100 mm/s mean with every other step alternating 12.5 and 187.5 mm/s
        for (int k = 1; k <= 40; k++) s.add(k * 8L, (k % 2 == 0 ? 1.5f : 0.1f) / MM, 0, MM);
        float v = s.mmPerSecond();
        assertEquals(100f, v, 35f);
        assertTrue("jitter not damped: " + v, v > 65 && v < 135);
    }

    @Test public void fastRampTracksWithLowLag() {
        PointerSpeed s = steady(0, 200, 4);
        // A step to 200 mm/s: adaptive cutoff rises so it reaches >85% within 40 ms (much faster than MIN_CUTOFF_HZ alone)
        for (long time = 204; time <= 240; time += 4) s.add(time, 200 * 4 / 1000f / MM, 0, MM);
        assertTrue("expected low lag (>170), got " + s.mmPerSecond(), s.mmPerSecond() > 170f);
    }

    @Test public void firstSampleRampsFromZeroInsteadOfJumping() {
        PointerSpeed s = new PointerSpeed();
        s.reset(1000);
        assertEquals(0f, s.mmPerSecond(), 0);
        // First sample at 80 mm/s is damped from 0 rather than adopted raw
        s.add(1016, 80 * 0.016f / MM, 0, MM);
        float first = s.mmPerSecond();
        assertTrue("first sample should ramp from 0, got " + first, first > 0f && first < 70f);
        // Continued steady motion converges cleanly to 80 mm/s
        for (int k = 2; k <= 20; k++) s.add(1000 + 16L * k, 80 * 0.016f / MM, 0, MM);
        assertEquals(80f, s.mmPerSecond(), 2f);
    }

    @Test public void eventsWithTheSameTimeHoldTheirTravelForTheNextSample() {
        PointerSpeed a = new PointerSpeed(), b = new PointerSpeed();
        a.reset(0);
        b.reset(0);
        a.add(16, 0, 0, MM);
        a.add(32, 2.0f / MM, 0, MM);
        b.add(16, 0, 0, MM);
        b.add(16, 1.0f / MM, 0, MM);
        assertEquals(0f, b.mmPerSecond(), 0);
        b.add(32, 1.0f / MM, 0, MM);
        assertEquals(a.mmPerSecond(), b.mmPerSecond(), 0.01f);
    }

    @Test public void resetForgetsTheSpeed() {
        PointerSpeed s = steady(300, 200, 16);
        s.reset(500);
        assertEquals(0f, s.mmPerSecond(), 0);
    }

    @Test public void reportsAtMostEveryQuarterSecond() {
        final int[] n = {0};
        GestureOutput out = new GestureOutput() {
            @Override public void accel(float v, float g) { n[0]++; }
        };
        Tuning t = new Tuning();
        t.richards = true;
        PointerSpeed s = new PointerSpeed();
        s.reset(0);
        for (long time = 16; time <= 1000; time += 16) {
            s.add(time, 1, 0, MM);
            s.gain(t, 1, out);
        }
        assertTrue("reports " + n[0], n[0] >= 3 && n[0] <= 5);
    }

    @Test public void theCursorMovesByTheCurveInTheTouchpad() {
        Tuning t = new Tuning();
        t.richards = true;
        FakeScheduler clock = new FakeScheduler();
        Recorder rec = new Recorder();
        Touchpad pad = new Touchpad(t, clock, rec);
        Touches e = new Touches();
        pad.onTouch(e.set(Touches.DOWN, 0, 0).pointer(0, 0, 0));
        // 10 dp per 16 ms: 10 * 0.15875 mm / 0.016 s = 99 mm/s
        for (int k = 1; k <= 20; k++) pad.onTouch(e.set(Touches.MOVE, 0, 16 * k).pointer(0, 10f * k, 0));
        float v = 10 * Tuning.NOMINAL_MM_PER_DP / 0.016f;
        float expected = 200 * RichardsCurve.DEFAULT.gain(v);
        assertEquals(expected, rec.moveX, expected * 0.1f);
    }

    private static int steadyStroke(boolean desktop, boolean richards) {
        Tuning t = new Tuning();
        t.density = 2.5f;
        t.desktopPad = desktop;
        t.richards = richards;
        Recorder out = new Recorder();
        FakeScheduler clock = new FakeScheduler();
        Touchpad pad = new Touchpad(t, clock, out);
        Touches e = new Touches();
        pad.onTouch(e.set(Touches.DOWN, 0, 0).pointer(0, 0, 0));
        int settled = 0;
        for (int ms = 16; ms <= 800; ms += 16) {
            clock.advance(16);
            pad.onTouch(e.set(Touches.MOVE, 0, ms).pointer(0, 0.6f * ms, 0));
            if (ms == 400) settled = out.moveX;
        }
        return out.moveX - settled;
    }

    @Test public void smoothAccelerationOutranksTheDesktopPadCurve() {
        int desktopOnly = steadyStroke(true, false);
        int desktopSmooth = steadyStroke(true, true);
        assertEquals(steadyStroke(false, true), desktopSmooth, 2);
        assertTrue(desktopSmooth > desktopOnly * 1.5);
    }
}
