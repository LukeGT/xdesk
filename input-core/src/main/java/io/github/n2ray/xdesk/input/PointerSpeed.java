package io.github.n2ray.xdesk.input;

/**
 * Finger speed in mm/s from displacement over event time, smoothed with a 1€ (One Euro) adaptive low-pass filter whose
 * cutoff rises with |dv/dt| so steady motion is jitter-free while fast ramps respond with low lag, independent of sample
 * rate. Initialised to 0 on landing so a noisy first sample cannot spike the gain. Events with the same time as the
 * last one (batched) hold their travel for the next step.
 */
final class PointerSpeed {
    /** Minimum cutoff frequency in Hz when speed is steady. */
    static final float MIN_CUTOFF_HZ = 1.5f;
    /** Adaptive cutoff slope: raises cutoff by BETA * |dv/dt| (Hz per mm/s²) during accelerations. */
    static final float BETA = 0.03f;
    /** Cutoff frequency in Hz for smoothing the speed derivative dv/dt. */
    static final float D_CUTOFF_HZ = 1.0f;
    /** At most one XDeskAccel report in this many ms. */
    static final long REPORT_MS = 250;

    private static final float TWO_PI = (float) (2 * Math.PI);

    private long lastTime, lastReport;
    private float pendX, pendY, speed, dSpeed;

    /** A new touch, or fingers that landed or lifted: the travel so far is not this finger's speed. */
    void reset(long time) {
        lastTime = time;
        pendX = pendY = speed = dSpeed = 0;
    }

    /** Smoothing factor for a first-order low-pass filter at cutoff fc (Hz) over dtSec seconds. */
    private static float alpha(float dtSec, float fc) {
        float r = TWO_PI * fc * dtSec;
        return r / (1f + r);
    }

    /** The finger moved by this much in dp, now. */
    void add(long time, float dxDp, float dyDp, float mmPerDp) {
        pendX += dxDp * mmPerDp;
        pendY += dyDp * mmPerDp;
        long dt = time - lastTime;
        if (dt <= 0) return;
        float dtSec = dt / 1000f;
        float instant = (float) Math.hypot(pendX, pendY) / dtSec;
        float dv = (instant - speed) / dtSec;
        dSpeed += alpha(dtSec, D_CUTOFF_HZ) * (dv - dSpeed);
        float fc = MIN_CUTOFF_HZ + BETA * Math.abs(dSpeed);
        speed += alpha(dtSec, fc) * (instant - speed);
        pendX = pendY = 0;
        lastTime = time;
    }

    float mmPerSecond() {
        return speed;
    }

    /** The gain for a move of this many dp: Tuning's choice. The speed and gain go to out now and then, for tuning. */
    float gain(Tuning tuning, float paceDp, GestureOutput out) {
        if (!tuning.richards) return tuning.gain(paceDp);
        float g = tuning.pointerSpeed * tuning.curve.gain(speed);
        if (lastTime - lastReport >= REPORT_MS) {
            lastReport = lastTime;
            out.accel(speed, g);
        }
        return g;
    }
}
