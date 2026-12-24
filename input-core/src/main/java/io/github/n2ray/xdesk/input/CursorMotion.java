package io.github.n2ray.xdesk.input;

/**
 * A touch's travel into pointer moves, for both pads: the pointer mode Tuning selects (the target's own acceleration,
 * Mac tracking, the desktop pad's curve) or the classic and smooth-acceleration gain.
 */
final class CursorMotion {
    private final PointerRest rest;
    private final PointerSpeed speed;
    private float trackingSpeed; // dp/ms, smoothed across one stroke

    CursorMotion(PointerRest rest, PointerSpeed speed) {
        this.rest = rest;
        this.speed = speed;
    }

    /** A new stroke: the desktop pad's smoothed speed starts again. */
    void beginStroke() {
        trackingSpeed = 0;
    }

    /**
     * interval: ms since the previous move, at least 1. dtMs: the same without the floor, for the pace.
     * Returns true when whole pixels were emitted to out (readable from rest.dx and rest.dy).
     */
    boolean move(Tuning tuning, GestureOutput out, float dxDp, float dyDp, long interval, long dtMs) {
        if (tuning.systemPointerAcceleration) {
            // Relative HID counts at constant gain; Android owns the HDMI pointer curve.
            if (rest.add(dxDp * tuning.pointerSpeed, dyDp * tuning.pointerSpeed)) {
                out.move(rest.dx, rest.dy);
                return true;
            }
            return false;
        }
        if (tuning.macTracking) {
            float x = dxDp * tuning.physicalX, y = dyDp * tuning.physicalY;
            float gain = tuning.pointerSpeed * MacTracking.gain(Math.hypot(x, y) / interval);
            if (rest.add(x * gain, y * gain)) {
                out.move(rest.dx, rest.dy);
                return true;
            }
            return false;
        }
        // The user choosing the smooth acceleration outranks the desktop pad curve
        if (tuning.desktopPad && !tuning.richards) {
            // Gain in output counts per dp. Slow corrections stay precise on high-density phones.
            float pace = (float) Math.hypot(dxDp, dyDp) / interval;
            // Filter only the gain, so the pointer still responds to each movement immediately.
            float weight = (float) -Math.expm1(-interval / 35.0);
            trackingSpeed += weight * (pace - trackingSpeed);
            // Leave headroom for the HDMI mouse seat's own acceleration.
            float excess = Math.max(0f, trackingSpeed - 1f);
            float fast = excess / (1f + excess);
            // Squaring the fast portion keeps the slope continuous at the start of a flick.
            float gain = tuning.pointerSpeed * (1f + 1.25f * trackingSpeed / (1f + trackingSpeed)
                    - 0.15f * fast * fast);
            if (rest.add(dxDp * gain, dyDp * gain)) {
                out.move(rest.dx, rest.dy);
                return true;
            }
            return false;
        }
        float gain = speed.gain(tuning, tuning.paceDp((float) Math.hypot(dxDp, dyDp), dtMs), out), d = tuning.density;
        // Moves are in pixels of the touched screen, as the touchpad has always sent them
        if (rest.add(dxDp * d * gain, dyDp * d * gain)) {
            out.move(rest.dx, rest.dy);
            return true;
        }
        return false;
    }
}
