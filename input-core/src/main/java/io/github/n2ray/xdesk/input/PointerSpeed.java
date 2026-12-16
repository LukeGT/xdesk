package io.github.n2ray.xdesk.input;

/**
 * Finger speed in mm/s from displacement over event time, smoothed with an exponential average whose weight depends on
 * the time between events, so the same motion gives the same speed at any sample rate. Events with the same time as
 * the last one (batched) hold their travel for the next step.
 */
final class PointerSpeed {
    /** Time constant of the smoothing, ms. */
    static final float TAU_MS = 40;
    /** At most one XDeskAccel report in this many ms. */
    static final long REPORT_MS = 250;

    private long lastTime, lastReport;
    private float pendX, pendY, speed;
    /** False from a landing until the first step, which is taken as it is. */
    private boolean known;

    /** A new touch, or fingers that landed or lifted: the travel so far is not this finger's speed. */
    void reset(long time) {
        lastTime = time;
        pendX = pendY = speed = 0;
        known = false;
    }

    /** The finger moved by this much in dp, now. */
    void add(long time, float dxDp, float dyDp, float mmPerDp) {
        pendX += dxDp * mmPerDp;
        pendY += dyDp * mmPerDp;
        long dt = time - lastTime;
        if (dt <= 0) return;
        float instant = (float) Math.hypot(pendX, pendY) * 1000f / dt;
        if (known) speed += (1 - (float) Math.exp(-dt / TAU_MS)) * (instant - speed);
        else speed = instant;
        known = true;
        pendX = pendY = 0;
        lastTime = time;
    }

    float mmPerSecond() {
        return speed;
    }

    /** The gain for a move of this many dp: Tuning's choice. The speed and gain go to out now and then, for tuning. */
    float gain(Tuning tuning, float paceDp, GestureOutput out) {
        if (!tuning.richards) return tuning.gain(paceDp);
        float g = tuning.pointerSpeed * Tuning.richardsGain(speed);
        if (lastTime - lastReport >= REPORT_MS) {
            lastReport = lastTime;
            out.accel(speed, g);
        }
        return g;
    }
}
