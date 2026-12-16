package io.github.n2ray.xdesk.input;

import io.github.n2ray.xdesk.input.GestureStats.Outcome;
import io.github.n2ray.xdesk.input.GestureStats.Trigger;

/**
 * The touchpad as a laptop's: every touch anywhere on the pad counts the same, no edges or zones. Runs inline on the
 * thread that delivers the touches.
 *
 * <ul>
 * <li>One finger moves the cursor, a tap clicks left. A tap then a drag is a click-and-drag.</li>
 * <li>Two fingers: a tap is a right click. Three: a tap is a middle click. Four: a tap does nothing, as in Touchpad.</li>
 * <li>A touch is a tap until it has lasted DRAG_AFTER_MS or left the slop circle round where it landed; the cursor stays
 * put until then, and the travel so far goes out as one move. A finger landing meanwhile restarts the wait, and raises
 * the finger count of the gesture for good; lifting never lowers it. All fingers up end it.</li>
 * <li>With two or more fingers everything but the taps is Touchpad's own: scroll with momentum, pinch, and the three-
 * and four-finger swipes. It takes the fingers over when the second lands, and tells what it decided.</li>
 * </ul>
 */
public final class StandardTouchpad {
    /** The two timings of the gestures: a touch longer than DRAG_AFTER_MS is a drag, a tap's button stays down FOLLOW_UP_MS for a follow-up. */
    public static final long DRAG_AFTER_MS = 120, FOLLOW_UP_MS = 200;
    private static final int MAX_FINGERS = 4;

    private enum State {
        IDLE,
        /** One finger down, tap or drag not known yet. */
        UNDECIDED,
        /** A single tap ended and its button is still down; a finger landing within FOLLOW_UP_MS is its follow-up. */
        FOLLOW_UP_WAIT,
        /** The follow-up finger is down, undecided: a drag carries on with the button down, a tap releases it and taps again. */
        FOLLOW_UP_UNDECIDED,
        POINTER_DRAG,
        BUTTON_DRAG,
        /** Two or more fingers down, no gesture recognised yet and no drag timer yet. */
        MULTI_UNDECIDED,
        /** Two or more fingers dragging or recognised as a gesture: Touchpad's. */
        MULTI,
        /** Nothing more comes of this gesture: a finger was added to a one-finger drag. */
        SPENT
    }

    private enum Event {
        LAND, LIFT, MOVE, DRAG_TIMEOUT, FOLLOW_UP_TIMEOUT, CANCEL,
        /** Touchpad decided, one for each GestureKind. */
        SCROLL_DECIDED, PINCH_DECIDED, SWIPE3_DECIDED, SWIPE4_DECIDED
    }

    /** Touchpad's output, forwarded; what it decides becomes an event. */
    private final class MultiOutput extends GestureOutput {
        @Override public void scroll(int phase, float dx, float dy) { out.scroll(phase, dx, dy); }
        @Override public void action(int action, int arg) { out.action(action, arg); }
        @Override public void feedback(int kind) { out.feedback(kind); }

        @Override public void decided(GestureKind kind) {
            Event e = kind == GestureKind.SCROLL ? Event.SCROLL_DECIDED : kind == GestureKind.PINCH ? Event.PINCH_DECIDED
                : kind == GestureKind.SWIPE3 ? Event.SWIPE3_DECIDED : Event.SWIPE4_DECIDED;
            step(e, noTouches, scheduler.now());
        }
    }

    private final Tuning tuning;
    private final Scheduler scheduler;
    private final GestureOutput out;
    private final Touchpad multiPad;
    private final PointerRest rest = new PointerRest();
    private final PointerSpeed speed = new PointerSpeed();
    /** For the events that come from no touch. */
    private final Touches noTouches = new Touches();

    private State state = State.IDLE;
    /** Fingers down now, and the most the gesture has had (at most MAX_FINGERS). */
    private int fingers, count;
    private float lastX, lastY, sumX, sumY, originX, originY;
    /** Event time of the last step, and the time it took: the finger's pace, whatever the sampling rate. */
    private long lastT, stepMs;
    private long firstTime, lastLandAt, lastEnd;
    private boolean ended;
    private GestureStats stats = new GestureStats();

    private final Runnable dragTimeout = new Runnable() {
        @Override public void run() { step(Event.DRAG_TIMEOUT, noTouches, scheduler.now()); }
    };
    private final Runnable followUpTimeout = new Runnable() {
        @Override public void run() { step(Event.FOLLOW_UP_TIMEOUT, noTouches, scheduler.now()); }
    };

    public StandardTouchpad(Tuning tuning, Scheduler scheduler, GestureOutput out) {
        this.tuning = tuning;
        this.scheduler = scheduler;
        this.out = out;
        multiPad = new Touchpad(tuning, scheduler, new MultiOutput(), false);
    }

    /** One touch event. Returns true while a stroke is on the pad. */
    public boolean onTouch(Touches t) {
        switch (t.action) {
            case Touches.DOWN:
            case Touches.POINTER_DOWN:
                fingers = t.count;
                step(Event.LAND, t, t.time);
                break;
            case Touches.MOVE:
                step(Event.MOVE, t, t.time);
                break;
            case Touches.POINTER_UP:
            case Touches.UP:
                fingers = t.count - 1;
                step(Event.LIFT, t, t.time);
                break;
            case Touches.CANCEL:
                cancel();
                break;
            default:
                break;
        }
        return state != State.IDLE;
    }

    /** The stroke cannot finish: whatever it holds goes up, without a click. */
    public void cancel() {
        step(Event.CANCEL, noTouches, scheduler.now());
    }

    /**
     * The one transition function. Fingers have been counted already. A tap presses the left button and holds it for
     * FOLLOW_UP_MS: a follow-up drag carries on with it, a second tap lets go and presses again, and with nothing it
     * is let go when the time is up. Touchpad's decisions come back in as events while it is fed the touches.
     */
    private void step(Event e, Touches t, long now) {
        if (e == Event.CANCEL) {
            scheduler.cancel(dragTimeout);
            scheduler.cancel(followUpTimeout);
            if (holdsButton(state)) out.button(Input.LEFT, false);
            if (state != State.IDLE && state != State.FOLLOW_UP_WAIT) {
                stats.outcome = Outcome.CANCEL;
                finish(now);
            }
            multiPad.cancel();
            enter(State.IDLE);
            fingers = count = 0;
            return;
        }
        // The centroid moves when a finger lands or lifts: later travel counts from here
        if (e == Event.LAND || (e == Event.LIFT && fingers > 0)) rebase(t);
        if (e == Event.LAND && state != State.IDLE && state != State.FOLLOW_UP_WAIT) landed(now);
        if (e == Event.MOVE) track(t);
        if ((e == Event.LAND || e == Event.LIFT || e == Event.MOVE) && (state == State.MULTI_UNDECIDED || state == State.MULTI)) multiPad.onTouch(t);
        switch (state) {
            case IDLE:
                if (e == Event.LAND) {
                    multiPad.stopMomentum();
                    begin(t);
                    enter(State.UNDECIDED);
                }
                break;
            case FOLLOW_UP_WAIT:
                if (e == Event.LAND) {
                    scheduler.cancel(followUpTimeout);
                    multiPad.stopMomentum();
                    begin(t);
                    enter(State.FOLLOW_UP_UNDECIDED);
                } else if (e == Event.FOLLOW_UP_TIMEOUT) {
                    out.button(Input.LEFT, false);
                    enter(State.IDLE);
                }
                break;
            case UNDECIDED:
            case FOLLOW_UP_UNDECIDED:
            case MULTI_UNDECIDED:
                undecided(e, t, now);
                break;
            case POINTER_DRAG:
                if (e == Event.MOVE) moveCursor(delta(t, false));
                else if (e == Event.LAND) lateFinger(t, now);
                else if (e == Event.LIFT) liftOr(State.POINTER_DRAG, now);
                break;
            case BUTTON_DRAG:
                if (e == Event.MOVE) moveCursor(delta(t, false));
                else if (e == Event.LAND) {
                    out.button(Input.LEFT, false);
                    spend();
                } else if (e == Event.LIFT) {
                    if (fingers == 0) out.button(Input.LEFT, false);
                    liftOr(State.BUTTON_DRAG, now);
                }
                break;
            case MULTI:
                if (e == Event.LIFT) liftOr(State.MULTI, now);
                else if (outcomeOf(e) != null) stats.outcome = outcomeOf(e);
                break;
            case SPENT:
                if (e == Event.MOVE) delta(t, false);
                else if (e == Event.LIFT) liftOr(State.SPENT, now);
                break;
            default:
                break;
        }
    }

    private void undecided(Event e, Touches t, long now) {
        switch (e) {
            case LAND:
                // A finger more: the wait starts over. A follow-up gives its button up, Touchpad takes the fingers over
                scheduler.cancel(dragTimeout);
                scheduler.post(dragTimeout, DRAG_AFTER_MS);
                if (state == State.FOLLOW_UP_UNDECIDED) out.button(Input.LEFT, false);
                boolean first = state != State.MULTI_UNDECIDED;
                count = Math.min(MAX_FINGERS, count + 1);
                sumX = sumY = 0;
                enter(State.MULTI_UNDECIDED);
                if (first) multiPad.beginMulti(t);
                break;
            case MOVE:
                delta(t, true);
                // The cursor waits so that a tap lands where it was; leaving the slop circle round the landing point is a drag
                if (Math.hypot(sumX, sumY) >= tuning.slopDp) decideDrag(Trigger.SLOP, now);
                break;
            case DRAG_TIMEOUT:
                decideDrag(Trigger.TIMER, now);
                break;
            case LIFT:
                if (fingers > 0) break;
                scheduler.cancel(dragTimeout);
                tap(now);
                break;
            case SCROLL_DECIDED:
            case PINCH_DECIDED:
            case SWIPE3_DECIDED:
            case SWIPE4_DECIDED:
                decideDrag(Trigger.GESTURE, now);
                stats.outcome = outcomeOf(e);
                break;
            default:
                break;
        }
    }

    private static Outcome outcomeOf(Event e) {
        switch (e) {
            case SCROLL_DECIDED: return Outcome.SCROLL;
            case PINCH_DECIDED: return Outcome.PINCH;
            case SWIPE3_DECIDED: return Outcome.SWIPE3;
            case SWIPE4_DECIDED: return Outcome.SWIPE4;
            default: return null;
        }
    }

    /** Undecided becomes a drag. */
    private void decideDrag(Trigger trigger, long now) {
        scheduler.cancel(dragTimeout);
        decided(trigger, now);
        if (state == State.MULTI_UNDECIDED) {
            stats.outcome = Outcome.MULTI;
            enter(State.MULTI);
            return;
        }
        // The travel held back goes out as one move, with the button down already in a follow-up
        flush[0] = sumX;
        flush[1] = sumY;
        // One move for the whole held-back travel: no interval to speak of
        stepMs = 0;
        moveCursor(flush);
        boolean followUp = state == State.FOLLOW_UP_UNDECIDED;
        stats.outcome = followUp ? Outcome.TAPDRAG : Outcome.DRAG;
        enter(followUp ? State.BUTTON_DRAG : State.POINTER_DRAG);
    }

    private final float[] flush = new float[2];

    /** Every finger is up before the drag decision. */
    private void tap(long now) {
        decided(Trigger.LIFT, now);
        if (state == State.MULTI_UNDECIDED) {
            // Fingers that join a drag are not a tap
            int button = stats.late ? 0 : count == 2 ? Input.RIGHT : count == 3 ? Input.MIDDLE : 0;
            if (button != 0) {
                out.feedback(Input.FEEDBACK_CLICK);
                out.click(button);
            }
            stats.outcome = stats.late ? Outcome.MULTI : count == 2 ? Outcome.TAP2 : count == 3 ? Outcome.TAP3 : Outcome.TAP4;
            finish(now);
            enter(State.IDLE);
        } else {
            // The previous tap's button comes up before this one's goes down
            if (state == State.FOLLOW_UP_UNDECIDED) out.button(Input.LEFT, false);
            out.feedback(Input.FEEDBACK_CLICK);
            out.button(Input.LEFT, true);
            scheduler.post(followUpTimeout, FOLLOW_UP_MS);
            stats.outcome = Outcome.TAP1;
            finish(now);
            enter(State.FOLLOW_UP_WAIT);
        }
        fingers = count = 0;
    }

    private void begin(Touches t) {
        count = 1;
        sumX = sumY = 0;
        rest.clear();
        firstTime = lastLandAt = t.time;
        boolean followUp = state == State.FOLLOW_UP_WAIT;
        stats = new GestureStats();
        stats.maxFingers = 1;
        stats.followUp = followUp;
        stats.afterAnother = ended;
        stats.sincePreviousMs = ended ? t.time - lastEnd : 0;
        stats.dragAfterMs = DRAG_AFTER_MS;
        stats.followUpMs = FOLLOW_UP_MS;
        stats.slopDp = tuning.slopDp;
        originX = t.centroidX();
        originY = t.centroidY();
        scheduler.post(dragTimeout, DRAG_AFTER_MS);
    }

    /**
     * A finger lands on a one-finger drag that was already decided (the first finger got going before the second came
     * down): the pointer stops and Touchpad decides what the fingers do, as for fingers that landed together.
     */
    private void lateFinger(Touches t, long now) {
        scheduler.cancel(dragTimeout);
        scheduler.post(dragTimeout, DRAG_AFTER_MS);
        stats.late = true;
        stats.lateFingerMs = now - firstTime;
        count = Math.min(MAX_FINGERS, count + 1);
        sumX = sumY = 0;
        enter(State.MULTI_UNDECIDED);
        multiPad.beginMulti(t);
    }

    private void spend() {
        stats.outcome = Outcome.SPENT;
        enter(State.SPENT);
    }

    /** A finger lifts from a decided drag: the gesture ends with the last one. */
    private void liftOr(State stay, long now) {
        if (fingers == 0) {
            finish(now);
            count = 0;
        }
        enter(fingers == 0 ? State.IDLE : stay);
    }

    private void enter(State s) {
        state = s;
    }

    private static boolean holdsButton(State s) {
        return s == State.FOLLOW_UP_WAIT || s == State.FOLLOW_UP_UNDECIDED || s == State.BUTTON_DRAG;
    }

    private void rebase(Touches t) {
        if (t.count == 0) return;
        speed.reset(t.time);
        lastT = t.time;
        lastX = t.stayingX();
        lastY = t.stayingY();
    }

    private final float[] move = new float[2];

    /** The centroid's travel since the last event, in dp. Sums it up too when asked: from the landing point, for the drag decision. */
    private float[] delta(Touches t, boolean sum) {
        float d = tuning.density, x = t.centroidX(), y = t.centroidY();
        move[0] = (x - lastX) / d;
        move[1] = (y - lastY) / d;
        lastX = x;
        lastY = y;
        stepMs = t.time - lastT;
        lastT = t.time;
        speed.add(t.time, move[0], move[1], tuning.mmPerDp);
        if (sum) {
            sumX += move[0];
            sumY += move[1];
        }
        return move;
    }

    private void moveCursor(float[] dp) {
        float gain = speed.gain(tuning, tuning.paceDp((float) Math.hypot(dp[0], dp[1]), stepMs), out), d = tuning.density;
        if (rest.add(dp[0] * d * gain, dp[1] * d * gain)) out.move(rest.dx, rest.dy);
    }

    // Stats

    private void landed(long now) {
        stats.addGap(now - lastLandAt);
        lastLandAt = now;
        stats.maxFingers = Math.max(stats.maxFingers, fingers);
    }

    private void track(Touches t) {
        float d = tuning.density;
        stats.maxDistDp = Math.max(stats.maxDistDp, (float) Math.hypot((t.centroidX() - originX) / d, (t.centroidY() - originY) / d));
    }

    private void decided(Trigger trigger, long now) {
        // The drag's own decision stays on record for a late finger
        if (stats.late) return;
        stats.trigger = trigger;
        stats.decisionMs = now - firstTime;
        stats.decisionDistDp = (float) Math.hypot(sumX, sumY);
    }

    private void finish(long end) {
        stats.fingers = count;
        stats.contactMs = end - firstTime;
        lastEnd = end;
        ended = true;
        out.stats(stats);
    }
}
