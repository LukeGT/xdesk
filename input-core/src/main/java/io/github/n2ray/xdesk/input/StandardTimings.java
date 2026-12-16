package io.github.n2ray.xdesk.input;

import java.util.Locale;

/**
 * The timings and the slop circle of StandardTouchpad's gestures: a touch longer than dragAfterMs, or leaving the
 * circle of slopDp round where it landed, is a drag; a tap's button stays down followUpMs for a follow-up. Immutable,
 * and it can only be made valid: inside the ranges the settings offer.
 */
public final class StandardTimings {
    public static final long DRAG_AFTER_MS = 120, FOLLOW_UP_MS = 150;
    public static final long MIN_DRAG_AFTER_MS = 40, MAX_DRAG_AFTER_MS = 300, MIN_FOLLOW_UP_MS = 50, MAX_FOLLOW_UP_MS = 400;
    public static final float MIN_SLOP_DP = 2, MAX_SLOP_DP = 20;
    public static final StandardTimings DEFAULT = of(DRAG_AFTER_MS, FOLLOW_UP_MS, Tuning.SLOP_DP);

    public final long dragAfterMs, followUpMs;
    public final float slopDp;

    private StandardTimings(long dragAfterMs, long followUpMs, float slopDp) {
        this.dragAfterMs = dragAfterMs;
        this.followUpMs = followUpMs;
        this.slopDp = slopDp;
    }

    /** @throws IllegalArgumentException when a value is outside its range or the slop is not a number */
    public static StandardTimings of(long dragAfterMs, long followUpMs, float slopDp) {
        if (dragAfterMs < MIN_DRAG_AFTER_MS || dragAfterMs > MAX_DRAG_AFTER_MS) {
            throw new IllegalArgumentException("dragAfterMs " + dragAfterMs + " is outside " + MIN_DRAG_AFTER_MS + ".." + MAX_DRAG_AFTER_MS);
        }
        if (followUpMs < MIN_FOLLOW_UP_MS || followUpMs > MAX_FOLLOW_UP_MS) {
            throw new IllegalArgumentException("followUpMs " + followUpMs + " is outside " + MIN_FOLLOW_UP_MS + ".." + MAX_FOLLOW_UP_MS);
        }
        if (!(slopDp >= MIN_SLOP_DP && slopDp <= MAX_SLOP_DP)) {
            throw new IllegalArgumentException("slopDp " + slopDp + " is outside " + MIN_SLOP_DP + ".." + MAX_SLOP_DP);
        }
        return new StandardTimings(dragAfterMs, followUpMs, slopDp);
    }

    @Override public String toString() {
        return String.format(Locale.ROOT, "dragAfter=%d followUp=%d slop=%.1f", dragAfterMs, followUpMs, slopDp);
    }
}
