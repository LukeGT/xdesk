package io.github.n2ray.xdesk.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** The hooks Touchpad gives the standard touchpad: beginMulti, decided, no taps, stopMomentum. */
public class TouchpadHooksTest {
    private final Tuning tuning = new Tuning();
    private final FakeScheduler clock = new FakeScheduler();
    private final Recorder rec = new Recorder();
    private final List<GestureKind> decisions = rec.decisions;
    private final Touches t = new Touches();

    private Touchpad begin(boolean taps) {
        Touchpad pad = new Touchpad(tuning, clock, rec, taps);
        clock.advance(10);
        pad.beginMulti(t.set(Touches.POINTER_DOWN, 1, 10).pointer(0, 100, 100).pointer(1, 200, 100));
        return pad;
    }

    private void drag(Touchpad pad, int steps) {
        for (int k = 1; k <= steps; k++) {
            long time = 10 + 16 * k;
            clock.advance(time);
            pad.onTouch(t.set(Touches.MOVE, 0, time).pointer(0, 100, 100 + 40 * k).pointer(1, 200, 100 + 40 * k));
        }
    }

    @Test public void beginMultiDecidesAScrollFromTheCurrentTouches() {
        Touchpad pad = begin(false);
        drag(pad, 4);
        assertEquals(1, decisions.size());
        assertEquals(GestureKind.SCROLL, decisions.get(0));
        assertTrue(rec.scrollY < 0);
        assertEquals(0, rec.moveX + rec.moveY);
    }

    @Test public void noTapsMeansNoClick() {
        Touchpad pad = begin(false);
        pad.onTouch(t.set(Touches.POINTER_UP, 1, 50).pointer(0, 100, 100).pointer(1, 200, 100));
        pad.onTouch(t.set(Touches.UP, 0, 60).pointer(0, 100, 100));
        assertEquals(0, rec.raw.size());
    }

    @Test public void tapsStillClickByDefault() {
        Touchpad pad = begin(true);
        pad.onTouch(t.set(Touches.POINTER_UP, 1, 50).pointer(0, 100, 100).pointer(1, 200, 100));
        pad.onTouch(t.set(Touches.UP, 0, 60).pointer(0, 100, 100));
        assertEquals(2, rec.raw.size());
        assertEquals("button 3 down", rec.raw.get(0));
    }

    @Test public void coastFramesDecideNothing() {
        Touchpad pad = begin(false);
        drag(pad, 8);
        pad.onTouch(t.set(Touches.POINTER_UP, 1, 150).pointer(0, 100, 420).pointer(1, 200, 420));
        pad.onTouch(t.set(Touches.UP, 0, 152).pointer(0, 100, 420));
        assertTrue(pad.coasting());
        clock.advance(3000);
        assertEquals(1, decisions.size());
    }

    @Test public void stopMomentumEndsTheCoast() {
        Touchpad pad = begin(false);
        drag(pad, 8);
        pad.onTouch(t.set(Touches.POINTER_UP, 1, 150).pointer(0, 100, 420).pointer(1, 200, 420));
        pad.onTouch(t.set(Touches.UP, 0, 152).pointer(0, 100, 420));
        pad.stopMomentum();
        assertTrue(!pad.coasting());
        assertEquals("scroll momentumEnd 0.0 0.0", rec.raw.get(rec.raw.size() - 1));
    }
}
