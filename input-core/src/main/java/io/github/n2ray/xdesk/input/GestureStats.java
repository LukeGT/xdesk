package io.github.n2ray.xdesk.input;

import java.util.Locale;

/**
 * What one gesture of the standard touchpad did, for tuning its timings from real use: one record per gesture, from the
 * first finger landing to the last one lifting. Times in ms, distances in dp from the first finger's landing point.
 */
public final class GestureStats {
    public static final String TAP1 = "tap1", TAP2 = "tap2", TAP3 = "tap3", TAP4 = "tap4", DRAG = "drag", TAPDRAG = "tapdrag",
        SCROLL = "scroll", PINCH = "pinch", SWIPE3 = "swipe3", SWIPE4 = "swipe4", MULTI = "multi", SPENT = "spent", CANCEL = "cancel";
    /** What decided tap against drag: the drag timer, leaving the slop circle, or the lift of the last finger. */
    public static final String TIMER = "timer", SLOP = "slop", LIFT = "lift", NONE = "none";
    public static final int MAX_GAPS = 3;

    public String outcome = NONE, trigger = NONE;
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
    /** Previous gesture's end to this one's first landing, -1 for the first gesture. */
    public long sincePreviousMs = -1;
    /** The first finger landed while a tap's button was still down, within the follow-up window. */
    public boolean followUp;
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
                + " trigger=%s landing_gaps_ms=%s since_prev_ms=%d follow_up=%d drag_after_ms=%d follow_up_ms=%d slop_dp=%.1f",
            outcome, fingers, maxFingers, contactMs, maxDistDp, decisionMs, decisionDistDp, trigger,
            gaps == 0 ? "-" : g.toString(), sincePreviousMs, followUp ? 1 : 0, dragAfterMs, followUpMs, slopDp);
    }
}
