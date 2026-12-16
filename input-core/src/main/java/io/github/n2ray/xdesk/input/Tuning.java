package io.github.n2ray.xdesk.input;

/**
 * Timings and speeds of the gestures. Time limits come from the system (ViewConfiguration on Android: they follow the
 * accessibility settings); distances are in dp, so a gesture feels the same on every screen.
 */
public final class Tuning {
    /** The pointer gain of XDesk's touchpad since 0.1: BASE + ACCEL × finger speed in dp per event, at most MAX. */
    public static final float BASE_GAIN = 1.3f, ACCEL_PER_DP = 0.09f, MAX_GAIN = 5f;
    /** The frame the classic gain was tuned at: events came batched to a 60 Hz vsync. */
    public static final float FRAME_MS = 1000f / 60;
    /** Event times are whole milliseconds: below this the interval is rounding noise. */
    static final float MIN_DT_MS = 2;
    /** Finger travel for one wheel step at scroll speed 1. */
    public static final float SCROLL_STEP_DP = 28;
    public static final float SLOP_DP = 8;
    /** The smooth acceleration, a Richards curve of finger speed (mm/s): the gain runs from G_MIN to G_MAX, halfway-ish at VC, as steep as K, skewed by NU (1 is a plain logistic). */
    public static final float G_MIN = 0.35f, G_MAX = 3.20f, VC_MM_S = 110, K_PER_MM_S = 0.045f, NU = 0.20f;
    /** Android's dp is 1/160 inch: 25.4 / 160 mm. Nominal, a screen's real size differs; the app sets the physical value where the system knows it. */
    public static final float NOMINAL_MM_PER_DP = 25.4f / 160;

    /** Pixels per dp of the touched screen. */
    public float density = 1;
    /** ViewConfiguration.getLongPressTimeout(). */
    public long longPressMs = 400;
    /** ViewConfiguration.getDoubleTapTimeout(): how soon after a tap a press continues it as a drag. */
    public long doubleTapMs = 300;
    public float slopDp = SLOP_DP;
    /** The pointer speed setting, 1 by default. */
    public float pointerSpeed = 1;
    /** Desktop pad reports logical movement; Android may accelerate the virtual mouse again. */
    public boolean desktopPad;
    public boolean systemPointerAcceleration;
    public boolean macTracking;
    /** Convert a logical Android dp to 1/160 physical inch, separately for each display axis. */
    public float physicalX = 1, physicalY = 1;
    /** Finger travel per wheel step: shorter is faster scrolling. */
    public float scrollStepDp = SCROLL_STEP_DP;
    /** Content follows the fingers (§3.1). Off is the old wheel direction. */
    public boolean naturalScroll = true;
    /** The Richards curve instead of BASE_GAIN, ACCEL_PER_DP and MAX_GAIN. */
    public boolean richards;
    public float mmPerDp = NOMINAL_MM_PER_DP;

    /** 1 is the default. The finger travels the same distance, each step is shorter. */
    public void setScrollSpeed(float speed) {
        scrollStepDp = SCROLL_STEP_DP / (speed > 0 ? speed : 1);
    }

    /**
     * Pace for the gain: dp the finger moved, scaled to one 60 Hz frame so that unbuffered events (240 Hz and more)
     * accelerate as the batched ones did. No usable interval (first sample, equal times) counts as one frame.
     */
    public float paceDp(float distDp, long dtMs) {
        if (dtMs <= 0) return distDp;
        return distDp * FRAME_MS / Math.max(MIN_DT_MS, Math.min(dtMs, 4 * FRAME_MS));
    }

    /** Gmin + (Gmax - Gmin) / (1 + nu e^(-k (v - vc)))^(1 / nu), without the pointer speed setting. */
    public static float richardsGain(float mmPerSecond) {
        return richardsGain(mmPerSecond, G_MIN, G_MAX, VC_MM_S, K_PER_MM_S, NU);
    }

    static float richardsGain(float v, float gMin, float gMax, float vc, float k, float nu) {
        double e = Math.exp(-k * (v - vc));
        return (float) (gMin + (gMax - gMin) / Math.pow(1 + nu * e, 1 / nu));
    }

    /** Pointer gain for a finger that moved this many dp since the last event. */
    public float gain(float paceDp) {
        return pointerSpeed * Math.min(MAX_GAIN, BASE_GAIN + ACCEL_PER_DP * paceDp);
    }
}
