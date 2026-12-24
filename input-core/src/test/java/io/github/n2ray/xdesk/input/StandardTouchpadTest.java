package io.github.n2ray.xdesk.input;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import org.junit.Before;
import org.junit.Test;

public class StandardTouchpadTest {
    private static final long X = StandardTimings.DRAG_AFTER_MS, Y = StandardTimings.FOLLOW_UP_MS;
    private static final int FINGERS = 4;

    private final Tuning tuning = new Tuning();
    private final FakeScheduler clock = new FakeScheduler();
    private final Recorder rec = new Recorder();
    private final Touches e = new Touches();
    private StandardTouchpad pad;
    private final float[] xs = new float[FINGERS], ys = new float[FINGERS];
    private final boolean[] down = new boolean[FINGERS];

    @Before public void setUp() {
        pad = new StandardTouchpad(tuning, clock, rec);
    }

    private void send(int action, int index, long time) {
        e.set(action, index, time);
        for (int i = 0; i < FINGERS; i++) if (down[i]) e.pointer(i, xs[i], ys[i]);
        pad.onTouch(e);
    }

    private int indexOf(int id) {
        int index = 0;
        for (int i = 0; i < id; i++) if (down[i]) index++;
        return index;
    }

    private void land(int id, float x, float y, long time) {
        boolean first = true;
        for (boolean d : down) if (d) first = false;
        down[id] = true;
        xs[id] = x;
        ys[id] = y;
        clock.advance(time);
        send(first ? Touches.DOWN : Touches.POINTER_DOWN, indexOf(id), time);
    }

    private void move(int id, float x, float y, long time) {
        xs[id] = x;
        ys[id] = y;
        clock.advance(time);
        send(Touches.MOVE, 0, time);
    }

    /** Moves every finger that is down by the same amount, in one event. */
    private void moveAll(float dx, float dy, long time) {
        for (int i = 0; i < FINGERS; i++) if (down[i]) { xs[i] += dx; ys[i] += dy; }
        clock.advance(time);
        send(Touches.MOVE, 0, time);
    }

    private void lift(int id, long time) {
        clock.advance(time);
        int others = 0;
        for (int i = 0; i < FINGERS; i++) if (down[i] && i != id) others++;
        send(others == 0 ? Touches.UP : Touches.POINTER_UP, indexOf(id), time);
        down[id] = false;
    }

    private int count(String prefix) {
        int n = 0;
        for (String s : rec.raw) if (s.startsWith(prefix)) n++;
        return n;
    }

    private void assertRaw(String... expected) {
        assertEquals(Arrays.asList(expected), rec.raw);
    }

    // One finger

    @Test public void oneFingerTapPressesAndReleasesAfterTheWindow() {
        land(0, 100, 100, 0);
        lift(0, 60);
        assertRaw("button 1 down");
        clock.advance(60 + Y - 1);
        assertRaw("button 1 down");
        clock.advance(60 + Y);
        assertRaw("button 1 down", "button 1 up");
    }

    @Test public void tapWarpsBackToOriginBeforeClicking() {
        land(0, 100, 100, 0);
        move(0, 104, 103, 20);
        // Immediate movement during UNDECIDED
        assertTrue(rec.moveX > 0 && rec.moveY > 0);
        int movesBeforeLift = count("move");
        lift(0, 60);
        // Warp-back happened before button 1 down, leaving net displacement 0
        assertEquals(movesBeforeLift + 1, count("move"));
        assertEquals(0, rec.moveX);
        assertEquals(0, rec.moveY);
        assertEquals("button 1 down", rec.raw.get(rec.raw.size() - 1));
        clock.advance(1000);
        assertEquals("button 1 up", rec.raw.get(rec.raw.size() - 1));
        assertEquals(1, count("button 1 down"));
        assertEquals(1, count("button 1 up"));
    }

    @Test public void oneFingerMoveEmitsImmediatelyWithNoCatchUpJumpOnSlopExit() {
        land(0, 100, 100, 0);
        move(0, 103, 100, 10);
        assertEquals(1, count("move"));
        assertTrue(rec.moveX > 0);
        move(0, 105, 104, 20);
        assertEquals(2, count("move"));
        int xBeforeExit = rec.moveX, yBeforeExit = rec.moveY;
        // Leaves slop circle: only this step's move is emitted, no catch-up flush
        move(0, 109, 104, 30);
        assertEquals(3, count("move"));
        float stepGain = tuning.gain(tuning.paceDp(4, 10));
        assertEquals(xBeforeExit + (int) (4 * stepGain), rec.moveX, 1);
        assertEquals(yBeforeExit, rec.moveY);
        assertEquals(0, count("button"));
    }

    @Test public void slopIsDistanceFromTheLandingPointNotPathLength() {
        land(0, 100, 100, 0);
        move(0, 106, 100, 10);
        move(0, 100, 100, 20);
        move(0, 102, 100, 30);
        lift(0, 60);
        // Still a tap, with net cursor displacement warped back to 0
        assertEquals(0, rec.moveX);
        assertEquals(0, rec.moveY);
        assertEquals("button 1 down", rec.raw.get(rec.raw.size() - 1));
        assertEquals(1, count("button 1 down"));
    }

    @Test public void timerExitTransitionsToDragWithNoCatchUpJump() {
        land(0, 100, 100, 0);
        move(0, 103, 102, 20);
        assertEquals(1, count("move"));
        int xAtMove = rec.moveX, yAtMove = rec.moveY;
        clock.advance(X + 1);
        // Already at the right position: timer exit emits no extra move
        assertEquals(1, count("move"));
        assertEquals(xAtMove, rec.moveX);
        assertEquals(yAtMove, rec.moveY);
        move(0, 113, 102, X + 20);
        assertEquals(2, count("move"));
    }

    @Test public void secondFingerLandingWhileUndecidedWarpsBackBeforeMulti() {
        land(0, 100, 100, 0);
        move(0, 104, 102, 10);
        assertTrue(rec.moveX > 0 && rec.moveY > 0);
        land(1, 200, 100, 20);
        // Warped back to exact starting pixel before entering multi-finger
        assertEquals(0, rec.moveX);
        assertEquals(0, rec.moveY);
        lift(0, 50);
        lift(1, 60);
        assertEquals(0, rec.moveX);
        assertEquals(0, rec.moveY);
        assertEquals(1, count("button 3 down"));
        assertEquals(1, count("button 3 up"));
    }

    @Test public void dragDoesNotClick() {
        land(0, 100, 100, 0);
        move(0, 160, 100, 16);
        move(0, 220, 100, 32);
        lift(0, 300);
        clock.advance(1000);
        assertEquals(0, count("button"));
        assertTrue(rec.moveX > 0);
    }

    @Test public void aLongerDragAfterKeepsALongerTouchATap() {
        tuning.standard = StandardTimings.of(300, Y, 8);
        land(0, 100, 100, 0);
        lift(0, X + 100);
        clock.advance(X + 100 + Y + 50);
        assertEquals(1, count("button 1 down"));
        assertEquals(0, count("move"));
    }

    @Test public void aShorterDragAfterMakesTheSameTouchADrag() {
        tuning.standard = StandardTimings.of(40, Y, 8);
        land(0, 100, 100, 0);
        clock.advance(60);
        move(0, 103, 100, 70);
        lift(0, 100);
        clock.advance(1000);
        assertEquals(0, count("button"));
        assertTrue(rec.moveX > 0);
    }

    @Test public void aSmallerSlopCircleStartsTheDragSooner() {
        tuning.standard = StandardTimings.of(X, Y, 3);
        land(0, 100, 100, 0);
        move(0, 104, 100, 10);
        lift(0, 20);
        clock.advance(1000);
        assertEquals(0, count("button"));
        assertTrue(rec.moveX > 0);
    }

    @Test public void aLongerFollowUpWindowStillCarriesTheDragOn() {
        tuning.standard = StandardTimings.of(X, 400, 8);
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 50 + Y + 100);
        move(0, 150, 100, 50 + Y + 130);
        lift(0, 50 + Y + 150);
        clock.advance(2000);
        assertEquals(1, count("button 1 down"));
        assertEquals(1, count("button 1 up"));
    }

    @Test public void theDefaultFollowUpWindowEndsBeforeALaterTouch() {
        land(0, 100, 100, 0);
        lift(0, 50);
        clock.advance(50 + Y + 50);
        assertEquals(1, count("button 1 up"));
    }

    @Test public void tapThenDragCarriesOnWithTheButtonAlreadyDown() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 50 + Y - 20);
        move(0, 100 + tuning.standard.slopDp + 2, 100, 50 + Y - 4);
        assertEquals(Arrays.asList("button 1 down"), rec.raw.subList(0, 1));
        assertEquals(1, count("move"));
        move(0, 200, 100, 50 + Y + 20);
        lift(0, 50 + Y + 40);
        clock.advance(2000);
        assertEquals(1, count("button 1 down"));
        assertEquals("button 1 up", rec.raw.get(rec.raw.size() - 1));
        assertEquals(1, count("button 1 up"));
    }

    @Test public void followUpDragFromTheTimerAlone() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 100);
        clock.advance(100 + X + 1);
        assertRaw("button 1 down");
        lift(0, 100 + X + 10);
        assertRaw("button 1 down", "button 1 up");
    }

    @Test public void followUpWaitsForTheFingerNotForTheDrag() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 50 + Y - 1);
        clock.advance(50 + Y + 500);
        move(0, 150, 100, 50 + Y + 520);
        assertEquals(1, count("button 1 down"));
        assertEquals(0, count("button 1 up"));
    }

    @Test public void touchAfterTheWindowIsAFreshTouch() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 50 + Y + 10);
        assertRaw("button 1 down", "button 1 up");
        move(0, 150, 100, 50 + Y + 30);
        assertEquals(1, count("button 1 down"));
        assertTrue(rec.moveX > 0);
    }

    @Test public void doubleTapReleasesThenPressesAgain() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 150);
        // Slight finger jitter inside slop during FOLLOW_UP_UNDECIDED must not emit drag motion while button is down
        move(0, 104, 102, 170);
        assertEquals(0, count("move"));
        lift(0, 200);
        assertRaw("button 1 down", "button 1 up", "button 1 down");
        clock.advance(200 + Y);
        assertRaw("button 1 down", "button 1 up", "button 1 down", "button 1 up");
        assertEquals(0, rec.moveX);
        assertEquals(0, rec.moveY);
    }

    @Test public void secondFingerOnAFollowUpReleasesTheButton() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 100);
        land(1, 200, 100, 110);
        assertRaw("button 1 down", "button 1 up");
        lift(1, 150);
        lift(0, 160);
        assertEquals("button 3 up", rec.raw.get(rec.raw.size() - 1));
        assertEquals(1, count("button 1 down"));
    }

    @Test public void cancelReleasesAHeldButton() {
        land(0, 100, 100, 0);
        lift(0, 50);
        pad.cancel();
        assertRaw("button 1 down", "button 1 up");
        clock.advance(1000);
        assertEquals(1, count("button 1 up"));
    }

    @Test public void cancelDuringAButtonDragReleases() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 100);
        clock.advance(100 + X + 1);
        pad.cancel();
        assertEquals(1, count("button 1 up"));
    }

    @Test public void touchAnywhereIsTheSame() {
        float[][] spots = {{0, 0}, {1070, 0}, {0, 2300}, {1070, 2300}, {540, 1150}};
        long at = 5000;
        for (float[] s : spots) {
            rec.raw.clear();
            land(0, s[0], s[1], at);
            lift(0, at + 50);
            at += 10000;
            clock.advance(at);
            assertRaw("button 1 down", "button 1 up");
        }
    }

    // Taps with more fingers

    @Test public void twoFingerTapRightClicks() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(0, 60);
        lift(1, 70);
        clock.advance(1000);
        assertRaw("button 3 down", "button 3 up");
    }

    @Test public void threeFingerTapMiddleClicks() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        land(2, 300, 100, 20);
        lift(0, 60);
        lift(1, 65);
        lift(2, 70);
        assertRaw("button 2 down", "button 2 up");
    }

    @Test public void fourFingerTapDoesNothing() {
        for (int i = 0; i < 4; i++) land(i, 100 + 100 * i, 100, 5 * i);
        for (int i = 0; i < 4; i++) lift(i, 60 + i);
        clock.advance(1000);
        assertRaw();
    }

    @Test public void threeFingersNeverAllDownStillCountThree() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(0, 30);
        land(2, 300, 100, 40);
        lift(1, 60);
        lift(2, 70);
        assertRaw("button 2 down", "button 2 up");
    }

    @Test public void liftingFingersDoesNotLowerTheCount() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(1, 30);
        lift(0, 50);
        assertRaw("button 3 down", "button 3 up");
    }

    @Test public void aFingerLandingRestartsTheTimer() {
        land(0, 100, 100, 0);
        land(1, 200, 100, X - 10);
        // Past X from the first finger, not from the second
        clock.advance(X + 50);
        lift(1, X + 60);
        lift(0, X + 70);
        assertRaw("button 3 down", "button 3 up");
    }

    @Test public void noPointerMotionWithManyFingers() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        move(0, 110, 100, 20);
        move(1, 210, 100, 30);
        clock.advance(X + 100);
        move(0, 140, 100, 300);
        move(1, 240, 100, 310);
        assertEquals(0, count("move"));
    }

    @Test public void nextGestureIsFreshAfterAllFingersUp() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(0, 50);
        lift(1, 60);
        rec.raw.clear();
        land(0, 100, 100, 1000);
        lift(0, 1050);
        assertRaw("button 1 down");
    }

    // Stats

    private GestureStats lastStats() {
        return rec.stats.get(rec.stats.size() - 1);
    }

    @Test public void tapStats() {
        land(0, 100, 100, 1000);
        lift(0, 1060);
        GestureStats s = lastStats();
        assertEquals(GestureStats.Outcome.TAP1, s.outcome);
        assertEquals(GestureStats.Trigger.LIFT, s.trigger);
        assertEquals(1, s.fingers);
        assertEquals(1, s.maxFingers);
        assertEquals(60, s.contactMs);
        assertEquals(60, s.decisionMs);
        assertTrue(!s.afterAnother);
        assertEquals(0, s.gaps);
        assertTrue(!s.followUp);
        assertEquals(X, s.dragAfterMs);
        assertEquals(Y, s.followUpMs);
        assertEquals(tuning.standard.slopDp, s.slopDp, 0.001f);
    }

    @Test public void slopDragStats() {
        land(0, 100, 100, 0);
        move(0, 103, 100, 10);
        move(0, 111, 100, 20);
        move(0, 150, 100, 30);
        lift(0, 40);
        GestureStats s = lastStats();
        assertEquals(GestureStats.Outcome.DRAG, s.outcome);
        assertEquals(GestureStats.Trigger.SLOP, s.trigger);
        assertEquals(20, s.decisionMs);
        assertEquals(11f, s.decisionDistDp, 0.01f);
        assertEquals(50f, s.maxDistDp, 0.01f);
        assertEquals(40, s.contactMs);
    }

    @Test public void timerDragStats() {
        land(0, 100, 100, 0);
        move(0, 103, 100, 10);
        clock.advance(X + 5);
        lift(0, 300);
        GestureStats s = lastStats();
        assertEquals(GestureStats.Outcome.DRAG, s.outcome);
        assertEquals(GestureStats.Trigger.TIMER, s.trigger);
        assertEquals(X, s.decisionMs);
        assertEquals(3f, s.decisionDistDp, 0.01f);
    }

    @Test public void followUpAndGapStats() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 130);
        move(0, 160, 100, 140);
        lift(0, 200);
        assertEquals(2, rec.stats.size());
        GestureStats s = lastStats();
        assertEquals(GestureStats.Outcome.TAPDRAG, s.outcome);
        assertTrue(s.followUp);
        assertEquals(80, s.sincePreviousMs);
        assertEquals(70, s.contactMs);
    }

    @Test public void tapAfterTheWindowIsNoFollowUp() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 50 + Y + 100);
        lift(0, 50 + Y + 150);
        GestureStats s = lastStats();
        assertEquals(GestureStats.Outcome.TAP1, s.outcome);
        assertTrue(!s.followUp);
        assertEquals(Y + 100, s.sincePreviousMs);
    }

    @Test public void multiFingerStats() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        land(2, 300, 100, 35);
        lift(0, 60);
        lift(1, 65);
        lift(2, 70);
        GestureStats s = lastStats();
        assertEquals(GestureStats.Outcome.TAP3, s.outcome);
        assertEquals(3, s.fingers);
        assertEquals(3, s.maxFingers);
        assertEquals(2, s.gaps);
        assertEquals(10, s.landingGapsMs[0]);
        assertEquals(25, s.landingGapsMs[1]);
        assertEquals(70, s.contactMs);
    }

    @Test public void liftedFingersKeepTheCountButNotMaxFingers() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        lift(0, 30);
        land(2, 300, 100, 40);
        lift(1, 60);
        lift(2, 70);
        GestureStats s = lastStats();
        assertEquals(3, s.fingers);
        assertEquals(2, s.maxFingers);
    }

    @Test public void gestureKindsAreNamed() {
        for (int i = 0; i < 3; i++) land(i, 100 + 100 * i, 500, 5 * i);
        for (int k = 1; k <= 5; k++) moveAll(0, -30, 20 + 16 * k);
        for (int i = 0; i < 3; i++) lift(i, 130 + i);
        assertEquals(1, rec.stats.size());
        assertEquals(GestureStats.Outcome.SWIPE3, lastStats().outcome);
    }

    @Test public void cancelStats() {
        land(0, 100, 100, 0);
        pad.cancel();
        assertEquals(GestureStats.Outcome.CANCEL, lastStats().outcome);
    }

    @Test public void formatIsKeyValue() {
        land(0, 100, 100, 0);
        lift(0, 60);
        String line = lastStats().format();
        assertTrue(line, line.startsWith("outcome=tap1 fingers=1 max_fingers=1 contact_ms=60 "));
        assertTrue(line, line.contains(" trigger=lift landing_gaps_ms=- late_finger_ms=- since_prev_ms=- follow_up=0 drag_after_ms=120 follow_up_ms=150 slop_dp=8.0"));
    }

    // Two fingers: Touchpad's scroll, pinch and momentum

    @Test public void twoFingerDragScrollsNaturallyWithPhases() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        for (int k = 1; k <= 4; k++) moveAll(0, 40, 10 + 40 * k);
        lift(0, 400);
        lift(1, 410);
        clock.advance(5000);
        assertEquals(0, count("button"));
        assertEquals(0, count("move"));
        assertTrue(count("scroll begin") == 1 && count("scroll end") == 1);
        assertTrue(rec.scrollY < 0);
        assertEquals(0f, rec.scrollX, 0.001f);
    }

    @Test public void scrollFollowsTheNaturalSetting() {
        tuning.naturalScroll = false;
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        for (int k = 1; k <= 4; k++) moveAll(0, 40, 10 + 40 * k);
        assertTrue(rec.scrollY > 0);
    }

    @Test public void quickTwoFingerFlickCoasts() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        for (int k = 1; k <= 8; k++) moveAll(0, 40, 10 + 16 * k);
        lift(0, 150);
        lift(1, 152);
        assertTrue(count("scroll momentumBegin") == 1);
        clock.advance(5000);
        assertEquals(1, count("scroll momentumEnd"));
    }

    @Test public void touchingStopsMomentum() {
        land(0, 100, 100, 0);
        land(1, 200, 100, 10);
        for (int k = 1; k <= 8; k++) moveAll(0, 40, 10 + 16 * k);
        lift(0, 150);
        lift(1, 152);
        land(0, 100, 100, 200);
        assertEquals(1, count("scroll momentumEnd"));
    }

    @Test public void twoFingersApartPinchToZoom() {
        land(0, 300, 100, 0);
        land(1, 400, 100, 10);
        for (int k = 1; k <= 6; k++) {
            move(0, 300 - 30 * k, 100, 10 + 16 * k);
            move(1, 400 + 30 * k, 100, 10 + 16 * k);
        }
        lift(0, 200);
        lift(1, 210);
        assertTrue(rec.raw.contains("action zoom 1"));
        assertEquals(0, count("button"));
    }

    @Test public void aPinchFastEnoughToStayUnderTheTimerIsNoRightClick() {
        land(0, 300, 100, 0);
        land(1, 400, 100, 5);
        move(0, 200, 100, 15);
        move(1, 500, 100, 15);
        move(0, 100, 100, 25);
        move(1, 600, 100, 25);
        lift(0, 40);
        lift(1, 45);
        assertEquals(0, count("button"));
    }

    // Three and four fingers: Touchpad's swipes

    @Test public void threeFingerSwipeUpIsOverview() {
        for (int i = 0; i < 3; i++) land(i, 100 + 100 * i, 500, 5 * i);
        for (int k = 1; k <= 5; k++) moveAll(0, -30, 20 + 16 * k);
        for (int i = 0; i < 3; i++) lift(i, 130 + i);
        assertTrue(rec.raw.contains("action overview 0"));
        assertEquals(0, count("button"));
    }

    @Test public void threeFingerSwipeDownIsHome() {
        for (int i = 0; i < 3; i++) land(i, 100 + 100 * i, 500, 5 * i);
        for (int k = 1; k <= 5; k++) moveAll(0, 30, 20 + 16 * k);
        for (int i = 0; i < 3; i++) lift(i, 130 + i);
        assertTrue(rec.raw.contains("action home 0"));
    }

    @Test public void threeFingerSwipeSidewaysSwitchesApps() {
        for (int i = 0; i < 3; i++) land(i, 100 + 100 * i, 500, 5 * i);
        for (int k = 1; k <= 6; k++) moveAll(30, 0, 20 + 16 * k);
        for (int i = 0; i < 3; i++) lift(i, 140 + i);
        assertTrue(rec.raw.contains("action switchApp 1"));
        assertEquals("action switchApp 0", rec.raw.get(rec.raw.size() - 1));
    }

    @Test public void fourFingerSwipeUpIsSwitcher() {
        for (int i = 0; i < 4; i++) land(i, 100 + 100 * i, 500, 5 * i);
        for (int k = 1; k <= 5; k++) moveAll(0, -30, 30 + 16 * k);
        for (int i = 0; i < 4; i++) lift(i, 150 + i);
        assertTrue(rec.raw.contains("action switcher 0"));
    }

    @Test public void fourFingerSwipeSidewaysSwitchesScreen() {
        for (int i = 0; i < 4; i++) land(i, 100 + 100 * i, 500, 5 * i);
        for (int k = 1; k <= 5; k++) moveAll(30, 0, 30 + 16 * k);
        for (int i = 0; i < 4; i++) lift(i, 150 + i);
        assertTrue(rec.raw.contains("action switchScreen 1"));
    }

    @Test public void swipesMoveNoPointerAndClickNothing() {
        for (int i = 0; i < 3; i++) land(i, 100 + 100 * i, 500, 5 * i);
        for (int k = 1; k <= 5; k++) moveAll(0, -30, 20 + 16 * k);
        for (int i = 0; i < 3; i++) lift(i, 130 + i);
        clock.advance(2000);
        assertEquals(0, count("move"));
        assertEquals(0, count("button"));
    }

    // Smooth acceleration

    /** A slow drag, 2 px every 16 ms (about 20 mm/s); how far the pointer went after the drag was decided. */
    private int slowDragTravel() {
        land(0, 100, 100, 0);
        move(0, 130, 100, 10);
        // The speed average settles first, over the entry's fast first move
        for (int k = 1; k <= 40; k++) move(0, 130 + 2 * k, 100, 10 + 16 * k);
        int before = rec.moveX;
        for (int k = 41; k <= 60; k++) move(0, 130 + 2 * k, 100, 10 + 16 * k);
        return rec.moveX - before;
    }

    @Test public void smoothAccelerationScalesTheDrag() {
        int old = slowDragTravel();
        setUp();
        tuning.richards = true;
        rec.moveX = 0;
        down[0] = false;
        int smooth = slowDragTravel();
        float v = 2 * Tuning.NOMINAL_MM_PER_DP / 0.016f;
        assertEquals(40 * RichardsCurve.DEFAULT.gain(v), smooth, 3f);
        assertTrue(smooth < old * 0.6f);
    }

    /** A drag of 60 px at 125 px/s, in steps of this many ms; how far the pointer went. */
    private int dragAt(long stepMs) {
        setUp();
        rec.moveX = 0;
        land(0, 100, 100, 0);
        move(0, 130, 100, 10);
        int before = rec.moveX;
        long t0 = 10;
        for (long k = stepMs; k <= 480; k += stepMs) move(0, 130 + 0.125f * k, 100, t0 + k);
        return rec.moveX - before;
    }

    @Test public void theDragGoesTheSameDistanceAtAnySamplingRate() {
        // 60 Hz and 240 Hz samples of one motion, as the unbuffered dispatch delivers them
        assertEquals(dragAt(16), dragAt(4), dragAt(16) * 0.1f);
    }

    // A second finger after the drag was decided

    private void lateSecondFinger(long after) {
        land(0, 100, 100, 0);
        move(0, 130, 100, 10);
        // Decided as a drag already; the pointer went
        assertTrue(count("move") > 0);
        land(1, 200, 130, after);
        rec.raw.clear();
        for (int k = 1; k <= 4; k++) moveAll(0, 40, after + 10 * k);
        lift(0, after + 100);
        lift(1, after + 110);
        clock.advance(after + 5000);
    }

    @Test public void aSecondFingerSoonAfterTheDragDecisionScrolls() {
        lateSecondFinger(80);
        assertEquals(0, count("move"));
        assertEquals(0, count("button"));
        assertTrue(count("scroll begin") == 1 && count("scroll end") == 1);
        GestureStats s = lastStats();
        assertEquals(GestureStats.Outcome.SCROLL, s.outcome);
        assertTrue(s.late);
        assertEquals(80, s.lateFingerMs);
        assertEquals(2, s.fingers);
        assertEquals(2, s.maxFingers);
        assertEquals(GestureStats.Trigger.SLOP, s.trigger);
        assertTrue(s.format(), s.format().contains("late_finger_ms=80"));
        assertEquals(1, s.gaps);
        assertEquals(80, s.landingGapsMs[0]);
    }

    @Test public void aSecondFingerMuchLaterScrollsToo() {
        // No time cap: a finger that comes down on a moving one is a scroll whenever it comes
        lateSecondFinger(300);
        assertEquals(0, count("move"));
        assertTrue(count("scroll begin") == 1 && count("scroll end") == 1);
        assertEquals(GestureStats.Outcome.SCROLL, lastStats().outcome);
        assertEquals(300, lastStats().lateFingerMs);
    }

    @Test public void aLateFingerThatLiftsQuicklyIsNotATap() {
        land(0, 100, 100, 0);
        move(0, 130, 100, 10);
        land(1, 200, 100, 80);
        rec.raw.clear();
        lift(1, 100);
        lift(0, 110);
        clock.advance(2000);
        assertEquals(0, count("button"));
        assertEquals(GestureStats.Outcome.MULTI, lastStats().outcome);
    }

    @Test public void aSecondFingerOnAButtonDragReleasesTheButton() {
        land(0, 100, 100, 0);
        lift(0, 50);
        land(0, 100, 100, 100);
        move(0, 140, 100, 110);
        assertEquals(1, count("button 1 down"));
        land(1, 200, 100, 150);
        assertEquals("button 1 up", rec.raw.get(rec.raw.size() - 1));
        lift(1, 200);
        lift(0, 210);
        assertEquals(GestureStats.Outcome.SPENT, lastStats().outcome);
    }
}
