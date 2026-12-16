package io.github.n2ray.xdesk.input;

import java.util.Locale;

/**
 * What one gesture of the standard touchpad did, for tuning its timings from real use: one record per gesture, from the
 * first finger landing to the last one lifting. Times in ms, distances in dp from the first finger's landing point.
 */
public final class GestureStats {
    public enum Outcome { TAP1, TAP2, TAP3, TAP4, DRAG, TAPDRAG, SCROLL, PINCH, SWIPE3, SWIPE4, MULTI, SPENT, CANCEL }

    /** What decided tap against drag: the drag timer, leaving the slop circle, the lift of the last finger, or Touchpad recognising a gesture. NONE: nothing did. */
    public enum Trigger { TIMER, SLOP, LIFT, GESTURE, NONE }

    public static final int MAX_GAPS = 3;

    /** CANCEL until the gesture gets anywhere. */
    public Outcome outcome = Outcome.CANCEL;
    public Trigger trigger = Trigger.NONE;
    /** Fingers the gesture counted, and the most that were down at once. */
    public int fingers, maxFingers;
    /** First landing to last lift. */
    public long contactMs;
    /** First landing to the decision. */
    public long decisionMs;
    public float maxDistDp, decisionDistDp;
    /** Ms between one landing and the next, in order. */
    public final long[] landingGapsMs = new long[MAX_GAPS];
    public int gaps;
    /** Whether another gesture came before, and if so how long from its end to this one's first landing. */
    public boolean afterAnother;
    public long sincePreviousMs;
    /** The first finger landed while a tap's button was still down, within the follow-up window. */
    public boolean followUp;
    /** A finger landed after the one-finger drag was decided, this long after the first landing: the gesture went on as a multi-finger one. */
    public boolean late;
    public long lateFingerMs;
    /** The settings in effect. */
    public long dragAfterMs, followUpMs;
    public float slopDp;

    void addGap(long ms) {
        if (gaps < MAX_GAPS) landingGapsMs[gaps++] = ms;
    }

    /** One line of key=value pairs, for logcat and awk. */
    public String format() {
        StringBuilder g = new StringBuilder();
        for (int i = 0; i < gaps; i++) g.append(i > 0 ? "," : "").append(landingGapsMs[i]);
        return String.format(Locale.ROOT,
            "outcome=%s fingers=%d max_fingers=%d contact_ms=%d max_dist_dp=%.1f decision_ms=%d decision_dist_dp=%.1f"
                + " trigger=%s landing_gaps_ms=%s late_finger_ms=%s since_prev_ms=%s follow_up=%d drag_after_ms=%d follow_up_ms=%d slop_dp=%.1f",
            outcome.name().toLowerCase(Locale.ROOT), fingers, maxFingers, contactMs, maxDistDp, decisionMs, decisionDistDp,
            trigger.name().toLowerCase(Locale.ROOT), gaps == 0 ? "-" : g.toString(), late ? Long.toString(lateFingerMs) : "-", afterAnother ? Long.toString(sincePreviousMs) : "-",
            followUp ? 1 : 0, dragAfterMs, followUpMs, slopDp);
    }
}
