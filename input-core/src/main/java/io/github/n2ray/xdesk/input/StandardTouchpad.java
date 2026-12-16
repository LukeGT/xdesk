package io.github.n2ray.xdesk.input;

/**
 * The touchpad as a laptop's: every touch anywhere on the pad counts the same, no edges or zones. Runs inline on the
 * thread that delivers the touches.
 *
 * <ul>
 * <li>One finger moves the cursor, a tap clicks left. A tap then a drag is a click-and-drag.</li>
 * <li>Two fingers: a tap is a right click, a drag scrolls along its dominant axis. Three: a tap is a middle click, a
 * drag does nothing.</li>
 * <li>A touch is a tap until it has lasted DRAG_AFTER_MS or left the slop circle round where it landed; the cursor stays
 * put until then, and the travel so far goes out as one move. A finger landing meanwhile restarts
 * that, and raises the finger count of the gesture for good; lifting never lowers it. All fingers up end it.</li>
 * </ul>
 */
public final class StandardTouchpad {
    /** The two timings of the gestures: a touch longer than DRAG_AFTER_MS is a drag, a touch landing within FOLLOW_UP_MS of a tap may continue it. */
    public static final long DRAG_AFTER_MS = 120, FOLLOW_UP_MS = 200;
    private static final int MAX_FINGERS = 3;

    private enum State {
        IDLE,
        /** Fingers down, tap or drag not known yet. */
        UNDECIDED,
        /** A single tap just ended; a finger landing within FOLLOW_UP_MS is its follow-up. */
        FOLLOW_UP_WAIT,
        /** The follow-up finger is down, undecided: a drag holds the left button, a tap is a second click. */
        FOLLOW_UP_UNDECIDED,
        POINTER_DRAG,
        BUTTON_DRAG,
        /** Two fingers dragging, the axis not chosen yet. */
        SCROLL_UNLOCKED,
        SCROLL_HORIZONTAL,
        SCROLL_VERTICAL,
        /** Nothing more comes of this gesture: a three-finger drag, or a drag a finger was added to. */
        SPENT
    }

    private enum Event { LAND, LIFT, MOVE, DRAG_TIMEOUT, FOLLOW_UP_TIMEOUT, CANCEL }

    private final Tuning tuning;
    private final Scheduler scheduler;
    private final GestureOutput out;
    private final PointerRest rest = new PointerRest();

    private State state = State.IDLE;
    /** Fingers down now, and the most the gesture has had (at most MAX_FINGERS). */
    private int fingers, count;
    private float lastX, lastY, sumX, sumY;

    private final Runnable dragTimeout = new Runnable() {
        @Override public void run() { step(Event.DRAG_TIMEOUT, null); }
    };
    private final Runnable followUpTimeout = new Runnable() {
        @Override public void run() { step(Event.FOLLOW_UP_TIMEOUT, null); }
    };

    public StandardTouchpad(Tuning tuning, Scheduler scheduler, GestureOutput out) {
        this.tuning = tuning;
        this.scheduler = scheduler;
        this.out = out;
    }

    /** One touch event. Returns true while a stroke is on the pad. */
    public boolean onTouch(Touches t) {
        switch (t.action) {
            case Touches.DOWN:
            case Touches.POINTER_DOWN:
                fingers = t.count;
                step(Event.LAND, t);
                break;
            case Touches.MOVE:
                step(Event.MOVE, t);
                break;
            case Touches.POINTER_UP:
            case Touches.UP:
                fingers = t.count - 1;
                step(Event.LIFT, t);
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
        step(Event.CANCEL, null);
    }

    /**
     * The one transition function. Fingers have been counted already; the touch is null for timers and cancel. The
     * follow-up strategy: the left button goes down when the follow-up touch becomes a drag. The alternative, down
     * on landing and up again if it was a tap, changes only the FOLLOW_UP_WAIT LAND case and the FOLLOW_UP_UNDECIDED
     * LIFT case.
     */
    private void step(Event e, Touches t) {
        if (e == Event.CANCEL) {
            scheduler.cancel(dragTimeout);
            scheduler.cancel(followUpTimeout);
            if (state == State.BUTTON_DRAG) out.button(Input.LEFT, false);
            else if (isScroll(state)) out.scroll(Input.END, 0, 0);
            enter(State.IDLE);
            fingers = count = 0;
            return;
        }
        // The centroid moves when a finger lands or lifts: later travel counts from here
        if (e == Event.LAND || (e == Event.LIFT && fingers > 0)) rebase(t);
        switch (state) {
            case IDLE:
                if (e == Event.LAND) {
                    begin(t);
                    enter(State.UNDECIDED);
                }
                break;
            case FOLLOW_UP_WAIT:
                if (e == Event.LAND) {
                    scheduler.cancel(followUpTimeout);
                    begin(t);
                    enter(State.FOLLOW_UP_UNDECIDED);
                } else if (e == Event.FOLLOW_UP_TIMEOUT) {
                    enter(State.IDLE);
                }
                break;
            case UNDECIDED:
            case FOLLOW_UP_UNDECIDED:
                undecided(e, t);
                break;
            case POINTER_DRAG:
                if (e == Event.MOVE) moveCursor(delta(t, false));
                else if (e == Event.LAND) enter(State.SPENT);
                else if (e == Event.LIFT) liftOr(State.POINTER_DRAG);
                break;
            case BUTTON_DRAG:
                if (e == Event.MOVE) moveCursor(delta(t, false));
                else if (e == Event.LAND) {
                    out.button(Input.LEFT, false);
                    enter(State.SPENT);
                } else if (e == Event.LIFT) {
                    if (fingers == 0) out.button(Input.LEFT, false);
                    liftOr(State.BUTTON_DRAG);
                }
                break;
            case SCROLL_UNLOCKED:
            case SCROLL_HORIZONTAL:
            case SCROLL_VERTICAL:
                if (e == Event.MOVE) scroll(delta(t, true));
                else if (e == Event.LIFT) {
                    if (fingers == 0) out.scroll(Input.END, 0, 0);
                    liftOr(state);
                }
                break;
            case SPENT:
                if (e == Event.LAND) enter(State.SPENT);
                else if (e == Event.MOVE) delta(t, false);
                else if (e == Event.LIFT) liftOr(State.SPENT);
                break;
            default:
                break;
        }
    }

    private void undecided(Event e, Touches t) {
        switch (e) {
            case LAND:
                // A finger more: the wait starts over, and this is no follow-up any longer
                scheduler.cancel(dragTimeout);
                scheduler.post(dragTimeout, DRAG_AFTER_MS);
                count = Math.min(MAX_FINGERS, count + 1);
                sumX = sumY = 0;
                enter(State.UNDECIDED);
                break;
            case MOVE:
                delta(t, true);
                // The cursor waits so that a tap lands where it was; leaving the slop circle round the landing point is a drag
                if (Math.hypot(sumX, sumY) >= tuning.slopDp) decideDrag();
                break;
            case DRAG_TIMEOUT:
                decideDrag();
                break;
            case LIFT:
                if (fingers > 0) break;
                scheduler.cancel(dragTimeout);
                tap();
                break;
            default:
                break;
        }
    }

    /** Undecided becomes a drag of whatever the finger count says. */
    private void decideDrag() {
        scheduler.cancel(dragTimeout);
        if (count == 1) {
            boolean followUp = state == State.FOLLOW_UP_UNDECIDED;
            if (followUp) {
                out.button(Input.LEFT, true);
                out.feedback(Input.FEEDBACK_LONG_PRESS);
            }
            // The travel held back goes out as one move
            move[0] = sumX;
            move[1] = sumY;
            moveCursor(move);
            enter(followUp ? State.BUTTON_DRAG : State.POINTER_DRAG);
        } else if (count == 2) {
            out.scroll(Input.BEGIN, 0, 0);
            enter(State.SCROLL_UNLOCKED);
            scroll(new float[]{sumX, sumY});
        } else {
            enter(State.SPENT);
        }
    }

    /** Every finger is up before the drag decision: a click by finger count. */
    private void tap() {
        int button = count == 1 ? Input.LEFT : count == 2 ? Input.RIGHT : Input.MIDDLE;
        out.feedback(Input.FEEDBACK_CLICK);
        out.click(button);
        if (count == 1) {
            scheduler.post(followUpTimeout, FOLLOW_UP_MS);
            enter(State.FOLLOW_UP_WAIT);
        } else {
            enter(State.IDLE);
        }
        fingers = count = 0;
    }

    private void begin(Touches t) {
        count = 1;
        sumX = sumY = 0;
        rest.clear();
        scheduler.post(dragTimeout, DRAG_AFTER_MS);
    }

    /** A finger lifts from a decided drag: the gesture ends with the last one. */
    private void liftOr(State stay) {
        enter(fingers == 0 ? State.IDLE : stay);
        if (fingers == 0) count = 0;
    }

    private void enter(State s) {
        state = s;
    }

    private static boolean isScroll(State s) {
        return s == State.SCROLL_UNLOCKED || s == State.SCROLL_HORIZONTAL || s == State.SCROLL_VERTICAL;
    }

    private void rebase(Touches t) {
        if (t == null || t.count == 0) return;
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
        if (sum) {
            sumX += move[0];
            sumY += move[1];
        }
        return move;
    }

    private void moveCursor(float[] dp) {
        float gain = tuning.gain((float) Math.hypot(dp[0], dp[1])), d = tuning.density;
        if (rest.add(dp[0] * d * gain, dp[1] * d * gain)) out.move(rest.dx, rest.dy);
    }

    /** Scrolls along the axis the first slop's worth of travel leaned to; until then the travel waits. */
    private void scroll(float[] dp) {
        float dx = dp[0], dy = dp[1];
        if (state == State.SCROLL_UNLOCKED) {
            if (Math.abs(sumX) + Math.abs(sumY) < tuning.slopDp) return;
            boolean horizontal = Math.abs(sumX) > Math.abs(sumY);
            enter(horizontal ? State.SCROLL_HORIZONTAL : State.SCROLL_VERTICAL);
            // What waited goes out, along the axis chosen
            dx = sumX;
            dy = sumY;
        }
        if (state == State.SCROLL_HORIZONTAL) dy = 0;
        else dx = 0;
        float sign = tuning.naturalScroll ? -1 : 1;
        out.scroll(Input.CHANGE, sign * dx / tuning.scrollStepDp, sign * dy / tuning.scrollStepDp);
    }
}
