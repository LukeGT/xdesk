package io.github.n2ray.xdesk.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Before;
import org.junit.Test;

public class StandardTouchpadTest {
    private static final long X = StandardTouchpad.DRAG_AFTER_MS, Y = StandardTouchpad.FOLLOW_UP_MS;

    private final Tuning tuning = new Tuning();
    private final FakeScheduler clock = new FakeScheduler();
    private final Recorder rec = new Recorder();
    private final Touches e = new Touches();
    private StandardTouchpad pad;
    /** Positions of the fingers down, by id. */
    private final float[] xs = new float[3], ys = new float[3];
    private final boolean[] down = new boolean[3];

    @Before public void setUp() {
        pad = new StandardTouchpad(tuning, clock, rec);
    }

    private void send(int action, int index, long time) {
        e.set(action, index, time);
        for (int i = 0; i < 3; i++) if (down[i]) e.pointer(i, xs[i], ys[i]);
        pad.onTouch(e);
    }

    private void land(int id, float x, float y, long time) {
        boolean first = !down[0] && !down[1] && !down[2];
        down[id] = true;
        xs[id] = x;
        ys[id] = y;
        clock.advance(time);
        int index = 0;
        for (int i = 0; i < id; i++) if (down[i]) index++;
        send(first ? Touches.DOWN : Touches.POINTER_DOWN, index, time);
    }

    private void move(int id, float x, float y, long time) {
        xs[id] = x;
        ys[id] = y;
        clock.advance(time);
        send(Touches.MOVE, 0, time);
    }

    private void lift(int id, long time) {
        clock.advance(time);
        int index = 0;
        for (int i = 0; i < id; i++) if (down[i]) index++;
        int others = 0;
        for (int i = 0; i < 3; i++) if (down[i] && i != id) others++;
        send(others == 0 ? Touches.UP : Touches.POINTER_UP, index, time);
        down[id] = false;
    }

    private void assertSummary(String... expected) {
        assertEquals(Arrays.asList(expected), rec.summary());
    }

    private int count(String prefix) {
        int n = 0;
        for (String s : rec.raw) if (s.startsWith(prefix)) n++;
        return n;
    }

    @Test public void oneFingerTapClicksLeft() {
        land(0, 100, 100, 0);
        lift(0, 60);
        assertEquals(Arrays.asList("button 1 down", "button 1 up"), rec.raw);
    }

    @Test public void tinyJitterIsStillATap() {
        land(0, 100, 100, 0);
        move(0, 102, 101, 20);
        lift(0, 60);
        assertEquals(1, count("button 1 down"));
        assertEquals(0, count("move"));
    }

    @Test public void tapEmitsNoMotion() {
        land(0, 100, 100, 0);
        move(0, 104, 103, 20);
        lift(0, 60);
        assertEquals(Arrays.asList("button 1 down", "button 1 up"), rec.raw);
    }

    @Test public void slopExitFlushesTheExactAccumulatedTravel() {
        land(0, 100, 100, 0);
        move(0, 103, 100, 10);
        move(0, 105, 104, 20);
        assertEquals(0, count("move"));
        // Leaves the circle: 9 across and 4 down in all, flushed as one move with the gain of that distance
        move(0, 109, 104, 30);
        assertEquals(1, count("move"));
        float gain = tuning.gain((float) Math.hypot(9, 4));
        assertEquals((int) (9 * gain), rec.moveX);
        assertEquals((int) (4 * gain), rec.moveY);
    }

    @Test public void slopIsDistanceFromTheLandingPointNotPathLength() {
        land(0, 100, 100, 0);
        // A path of 18 dp that ends 2 dp from where it began stays inside the circle
        move(0, 106, 100, 10);
        move(0, 100, 100, 20);
        move(0, 102, 100, 30);
        assertEquals(0, count("move"));
        lift(0, 60);
        assertEquals(1, count("button 1 down"));
    }

    @Test public void timerExitFlushesTheTravelInsideTheCircle() {
        land(0, 100, 100, 0);
        move(0, 103, 102, 20);
        assertEquals(0, count("move"));
        clock.advance(X + 1);
        assertEquals(1, count("move"));
        float gain = tuning.gain((float) Math.hypot(3, 2));
        assertEquals((int) (3 * gain), rec.moveX);
        move(0, 113, 102, X + 20);
        assertEquals(2, count("move"));
    }

    @Test public void oneFingerDragMovesAtOnceAndDoesNotClick() {
        land(0, 100, 100, 0);
        move(0, 110, 100, 16);
        assertTrue("moves as it leaves the circle", rec.moveX > 0);
        move(0, 160, 100, 32);
        lift(0, 300);
        assertEquals(0, count("button"));
    }

    @Test public void slowHeldTouchBecomesDragAfterTimer() {
        land(0, 100, 100, 0);
        clock.advance(X + 1);
        move(0, 103, 100, X + 20);
        assertTrue(rec.moveX > 0);
        lift(0, X + 40);
        assertEquals(0, count("button"));
    }

    @Test public void slopMakesAFlickADragNotAClick() {
        land(0, 100, 100, 0);
        move(0, 100 + tuning.slopDp + 2, 100, 10);
        lift(0, 20);
        assertEquals(0, count("button"));
    }

    @Test public void tapThenDragHoldsTheButton() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 50 + Y - 20);
        move(0, 100 + tuning.slopDp + 2, 100, 50 + Y - 4);
        assertEquals(Arrays.asList("button 1 down", "button 1 up", "button 1 down"), rec.raw.subList(0, 3));
        move(0, 200, 100, 50 + Y + 20);
        assertTrue(rec.moveX > 0);
        lift(0, 50 + Y + 40);
        assertEquals("button 1 up", rec.raw.get(rec.raw.size() - 1));
        assertEquals(2, count("button 1 up"));
    }

    @Test public void followUpDragFromTheTimerAlone() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 100);
        clock.advance(100 + X + 1);
        assertEquals(2, count("button 1 down"));
        lift(0, 100 + X + 10);
        assertEquals(2, count("button 1 up"));
    }

    @Test public void followUpWaitsForTheFingerNotForTheDrag() {
        land(0, 100, 100, 0);
        lift(0, 50);
        // Lands in time, becomes a drag long after the window would have closed
        land(0, 100, 100, 50 + Y - 1);
        clock.advance(50 + Y + 500);
        move(0, 150, 100, 50 + Y + 520);
        assertEquals(2, count("button 1 down"));
    }

    @Test public void touchAfterTheWindowIsAFreshTap() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 50 + Y + 10);
        move(0, 150, 100, 50 + Y + 30);
        assertEquals(1, count("button 1 down"));
        assertTrue(rec.moveX > 0);
    }

    @Test public void doubleTapIsTwoClicks() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 150);
        lift(0, 200);
        assertEquals(2, count("button 1 down"));
        assertEquals(2, count("button 1 up"));
        assertEquals(0, rec.moveX);
    }

    @Test public void twoFingerTapRightClicks() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(0, 60);
        lift(1, 70);
        assertEquals(Arrays.asList("button 3 down", "button 3 up"), rec.raw);
    }

    @Test public void threeFingerTapMiddleClicks() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        land(2, 300, 100, 20);
        lift(0, 60);
        lift(1, 65);
        lift(2, 70);
        assertEquals(Arrays.asList("button 2 down", "button 2 up"), rec.raw);
    }

    @Test public void threeFingersNeverAllDownStillCountThree() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(0, 30);
        land(2, 300, 100, 40);
        lift(1, 60);
        lift(2, 70);
        assertEquals(Arrays.asList("button 2 down", "button 2 up"), rec.raw);
    }

    @Test public void liftingFingersDoesNotLowerTheCount() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(1, 30);
        lift(0, 50);
        assertEquals(Arrays.asList("button 3 down", "button 3 up"), rec.raw);
    }

    @Test public void countStopsAtThree() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 5);
        land(2, 300, 100, 10);
        lift(2, 20);
        lift(1, 30);
        lift(0, 40);
        assertEquals(1, count("button 2 down"));
    }

    @Test public void aFingerLandingRestartsTheTimer() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 100);
        // Past X from the first finger, not from the second
        clock.advance(X + 10);
        lift(1, X + 20);
        lift(0, X + 30);
        assertEquals(1, count("button 3 down"));
        assertEquals(0, count("scroll"));
    }

    @Test public void noPointerMotionWithManyFingers() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        move(0, 110, 100, 20);
        move(1, 210, 100, 30);
        clock.advance(X + 100);
        move(0, 140, 100, 300);
        move(1, 240, 100, 310);
        assertEquals(0, rec.moveX);
        assertEquals(0, rec.moveY);
    }

    @Test public void twoFingerDragScrollsVerticallyNaturally() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        move(0, 100, 130, 40);
        move(1, 200, 130, 40);
        move(0, 100, 200, 80);
        move(1, 200, 200, 80);
        lift(0, 100);
        lift(1, 110);
        assertEquals(0, count("button"));
        assertEquals("scroll begin 0.0 0.0", rec.raw.get(0));
        assertEquals(0f, rec.scrollX, 0.001f);
        // 100 px down at density 1, natural: content follows, wheel up
        assertEquals(-100f / tuning.scrollStepDp, rec.scrollY, 0.01f);
        assertEquals("scroll end 0.0 0.0", rec.raw.get(rec.raw.size() - 1));
    }

    @Test public void scrollDirectionFollowsNaturalSetting() {
        tuning.naturalScroll = false;
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        move(0, 100, 150, 40);
        move(1, 200, 150, 40);
        assertTrue(rec.scrollY > 0);
    }

    @Test public void scrollSpeedSettingApplies() {
        tuning.setScrollSpeed(2);
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        move(0, 100, 156, 40);
        move(1, 200, 156, 40);
        assertEquals(-56f / 14f, rec.scrollY, 0.01f);
    }

    @Test public void twoFingerDragScrollsHorizontally() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        move(0, 150, 105, 40);
        move(1, 250, 105, 40);
        assertTrue(rec.scrollX != 0);
        assertEquals(0f, rec.scrollY, 0.001f);
    }

    @Test public void scrollAxisStaysLocked() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        move(0, 100, 130, 40);
        move(1, 200, 130, 40);
        move(0, 300, 135, 60);
        move(1, 400, 135, 60);
        assertEquals(0f, rec.scrollX, 0.001f);
        assertTrue(rec.scrollY < 0);
    }

    @Test public void scrollAfterTimerWithoutMovingFirst() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        clock.advance(10 + X + 1);
        move(0, 100, 120, 10 + X + 20);
        move(1, 200, 120, 10 + X + 20);
        assertTrue(rec.scrollY < 0);
    }

    @Test public void oneFingerLeftOfAScrollKeepsScrollingWithoutMoving() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        move(0, 100, 130, 40);
        move(1, 200, 130, 40);
        lift(1, 50);
        move(0, 100, 180, 70);
        assertEquals(0, rec.moveY);
        assertEquals(0, count("button"));
        lift(0, 80);
        assertEquals("scroll end 0.0 0.0", rec.raw.get(rec.raw.size() - 1));
    }

    @Test public void threeFingerDragDoesNothing() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 5);
        land(2, 300, 100, 10);
        move(0, 100, 200, 40);
        move(1, 200, 200, 40);
        move(2, 300, 200, 40);
        lift(0, 60);
        lift(1, 70);
        lift(2, 80);
        assertEquals(0, rec.raw.size());
    }

    @Test public void gestureEndsWhenAllFingersAreUp() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(0, 50);
        lift(1, 60);
        rec.raw.clear();
        // Next touch is a new one-finger gesture, not a right click
        land(0, 100, 100, 1000);
        lift(0, 1050);
        assertEquals(Arrays.asList("button 1 down", "button 1 up"), rec.raw);
    }

    @Test public void cancelReleasesAHeldButton() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 100);
        clock.advance(100 + X + 1);
        pad.cancel();
        assertEquals(2, count("button 1 up"));
    }

    @Test public void touchAnywhereIsTheSame() {
        float[][] spots = {{0, 0}, {1070, 0}, {0, 2300}, {1070, 2300}, {540, 1150}};
        for (float[] s : spots) {
            rec.raw.clear();
            land(0, s[0], s[1], 5000);
            lift(0, 5050);
            assertEquals(Arrays.asList("button 1 down", "button 1 up"), rec.raw);
            clock.advance(10000);
        }
    }
}
