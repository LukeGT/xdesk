package com.termux.x11;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import com.termux.x11.app.R;
import io.github.n2ray.xdesk.input.GestureOutput;
import io.github.n2ray.xdesk.input.GestureStats;
import io.github.n2ray.xdesk.input.Input;
import io.github.n2ray.xdesk.input.RichardsCurve;
import io.github.n2ray.xdesk.input.StandardTimings;
import io.github.n2ray.xdesk.input.StandardTouchpad;
import io.github.n2ray.xdesk.input.Touches;
import io.github.n2ray.xdesk.input.Touchpad;
import io.github.n2ray.xdesk.input.Tuning;

/** 触摸板（INPUT.md §3.1）。手势都在 input-core 的 Touchpad 里，这里只是界面、震动和把 MotionEvent 交过去。 */
final class TouchpadView extends View {
    static final float TAP_SLOP_DP = Tuning.SLOP_DP;
    static final float BASE_GAIN = Tuning.BASE_GAIN;
    static final float ACCEL_PER_DP = Tuning.ACCEL_PER_DP;
    static final float MAX_GAIN = Tuning.MAX_GAIN;

    private static final String STATS_TAG = "XDeskPadStats";
    private final Paint hint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final String[] hints;
    private final float density;
    private final Tuning tuning;
    private final Touchpad pad;
    private final StandardTouchpad standardPad;
    private boolean standard;
    private final Touches touches = new Touches();
    private boolean used;
    private final long normalLongPress;

    void setDesktop(boolean desktop, boolean mac) {
        if (tuning.desktopPad == desktop && tuning.macTracking == mac) return;
        pad.cancel();
        tuning.desktopPad = desktop;
        tuning.macTracking = mac;
        tuning.longPressMs = desktop ? Math.max(600, normalLongPress) : normalLongPress;
    }

    TouchpadView(Context c, final GestureOutput output) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        tuning = MotionTouches.tuning(this);
        normalLongPress = tuning.longPressMs;
        // Vibrations are the view's, the rest goes on as it is
        GestureOutput sink = new GestureOutput() {
            @Override public void move(int dx, int dy) { output.move(dx, dy); }
            @Override public void button(int b, boolean down) { output.button(b, down); }
            @Override public void click(int b) { output.click(b); }
            @Override public void scroll(int phase, float dx, float dy) { output.scroll(phase, dx, dy); }
            @Override public void action(int a, int arg) { output.action(a, arg); }
            @Override public void feedback(int kind) { haptic(TouchpadView.this, kind); }
            @Override public void accel(float v, float g) { Log.i("XDeskAccel", String.format(java.util.Locale.ROOT, "v_mm_s=%.0f gain=%.2f %s", v, g, tuning.curve)); }
            @Override public void stats(GestureStats s) { Log.i(STATS_TAG, s.format()); }
        };
        pad = new Touchpad(tuning, MotionTouches.scheduler(this), sink);
        standardPad = new StandardTouchpad(tuning, MotionTouches.scheduler(this), sink);
        setBackground(new PadBackground(c, 16));
        hint.setColor(Style.TEXT_DIM);
        hint.setTextSize(15 * density);
        hint.setTextAlign(Paint.Align.CENTER);
        hints = new String[]{c.getString(R.string.xd_pad_hint_move), c.getString(R.string.xd_pad_hint_drag), c.getString(R.string.xd_pad_hint_two)};
    }

    /** INPUT.md §13: a light tick for clicks, the long press as before, a firmer one for three- and four-finger gestures. */
    static void haptic(View v, int kind) {
        int h = kind == Input.FEEDBACK_LONG_PRESS ? HapticFeedbackConstants.LONG_PRESS
            : kind == Input.FEEDBACK_GESTURE ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.CLOCK_TICK;
        v.performHapticFeedback(h);
    }

    @Override protected void onDraw(Canvas c) {
        if (used) return;
        float x = getWidth() / 2f, y = getHeight() / 2f;
        Style.fitText(hint, 15 * density, getWidth() * 0.92f, hints);
        c.drawText(hints[0], x, y - 26 * density, hint);
        c.drawText(hints[1], x, y, hint);
        c.drawText(hints[2], x, y + 26 * density, hint);
    }

    /** 双指滚动的速度：1 是默认。手指走的距离不变，每一格变短。 */
    void setScrollSpeed(float s) {
        tuning.setScrollSpeed(s);
    }

    /** 1 = 默认灵敏度。 */
    void setSpeed(float s) {
        tuning.pointerSpeed = s;
    }

    /** The smooth (Richards) pointer acceleration instead of the old gain. */
    void setSmoothAccel(boolean on) {
        tuning.richards = on;
    }

    /** The smooth acceleration's parameters, at once. */
    void setCurve(RichardsCurve curve) {
        tuning.curve = curve;
    }

    /** The standard gestures' timings and slop circle, at once. */
    void setStandardTimings(StandardTimings timings) {
        tuning.standard = timings;
    }

    /** 自然滚动（内容跟着手指走），所有设备共用一个设置。 */
    void setNaturalScroll(boolean on) {
        tuning.naturalScroll = on;
    }

    /** Laptop-style gestures on the whole pad instead of XDesk's own. */
    void setStandard(boolean on) {
        if (on == standard) return;
        cancel();
        standard = on;
    }

    private void feed(Touches t) {
        if (standard) standardPad.onTouch(t);
        else pad.onTouch(t);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!used && e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            used = true;
            invalidate();
        }
        // Deliver touches as they happen, not batched to the vsync (as KeyInputView and the X view do)
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) requestUnbufferedDispatch(e);
        // Each batched sample is a step of its own, so nothing is smeared into one big move
        MotionTouches.fill(touches, e);
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
            for (int h = 0, n = e.getHistorySize(); h < n; h++) feed(MotionTouches.fillHistorical(touches, e, h));
            MotionTouches.fill(touches, e);
        }
        feed(touches);
        return true;
    }

    /** 手势做不完了（INPUT.md §2 cancel）：按着的都松开。 */
    void cancel() {
        pad.cancel();
        standardPad.cancel();
    }

    @Override protected void onDetachedFromWindow() {
        cancel();
        super.onDetachedFromWindow();
    }
}
