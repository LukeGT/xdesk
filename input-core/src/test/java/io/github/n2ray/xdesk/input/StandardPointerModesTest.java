package io.github.n2ray.xdesk.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StandardPointerModesTest {
    private static int stroke(boolean standard, Tuning t, float dpPerMs, int period) {
        Recorder out = new Recorder();
        FakeScheduler clock = new FakeScheduler();
        Touches e = new Touches();
        Touchpad classic = standard ? null : new Touchpad(t, clock, out);
        StandardTouchpad std = standard ? new StandardTouchpad(t, clock, out) : null;
        touch(classic, std, e.set(Touches.DOWN, 0, 0).pointer(0, 0, 0));
        int settled = 0;
        for (int ms = period; ms <= 800; ms += period) {
            clock.advance(period);
            touch(classic, std, e.set(Touches.MOVE, 0, ms).pointer(0, dpPerMs * ms, 0));
            // The standard pad also pays out the travel it held back while deciding
            if (ms == 400) settled = out.moveX;
        }
        return out.moveX - settled;
    }

    private static void touch(Touchpad classic, StandardTouchpad std, Touches e) {
        if (std != null) std.onTouch(e); else classic.onTouch(e);
    }

    private static Tuning tuning(boolean desktop, boolean mac, boolean system) {
        Tuning t = new Tuning();
        t.desktopPad = desktop;
        t.macTracking = mac;
        t.systemPointerAcceleration = system;
        t.physicalX = t.physicalY = 0.5f;
        return t;
    }

    @Test public void systemPointerAccelerationIsConstantGain() {
        int slow = stroke(true, tuning(false, false, true), 0.1f, 16);
        int fast = stroke(true, tuning(false, false, true), 0.4f, 16);
        assertEquals(4.0, fast / (double) slow, 0.15);
    }

    @Test public void eachModeMovesTheStandardPadLikeTheClassicOne() {
        boolean[][] modes = {{false, false, true}, {false, true, false}, {true, false, false}, {true, true, false}};
        for (boolean[] m : modes) {
            for (float speed : new float[]{0.1f, 0.5f}) {
                int classic = stroke(false, tuning(m[0], m[1], m[2]), speed, 16);
                int standard = stroke(true, tuning(m[0], m[1], m[2]), speed, 16);
                assertTrue(classic > 0);
                assertEquals(classic, standard, classic * 0.1 + 2);
            }
        }
    }

    @Test public void desktopAndMacModesDifferFromTheDefaultCurve() {
        int plain = stroke(true, tuning(false, false, false), 0.5f, 16);
        assertNotEquals(plain, stroke(true, tuning(true, false, false), 0.5f, 16));
        assertNotEquals(plain, stroke(true, tuning(true, true, false), 0.5f, 16));
    }

    @Test public void smoothAccelerationOutranksTheDesktopCurveOnTheStandardPadToo() {
        Tuning desktop = tuning(true, false, false), smooth = tuning(true, false, false), plain = tuning(false, false, false);
        desktop.density = smooth.density = plain.density = 2.5f;
        smooth.richards = plain.richards = true;
        int withSmooth = stroke(true, smooth, 0.6f, 16);
        assertEquals(stroke(true, plain, 0.6f, 16), withSmooth, 2);
        assertTrue(withSmooth > stroke(true, desktop, 0.6f, 16) * 1.5);
    }
}
