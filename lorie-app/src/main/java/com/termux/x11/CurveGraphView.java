package com.termux.x11;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ScrollView;
import io.github.n2ray.xdesk.input.RichardsCurve;
import java.util.Locale;

/** The smooth acceleration's response, gain over finger speed, drawn from the current curve. */
final class CurveGraphView extends View {
    static final float MAX_MM_S = 300, TICK_MM_S = 50;
    private static final int POINTS = 120;

    private final Paint axis = new Paint(Paint.ANTI_ALIAS_FLAG), curvePaint = new Paint(Paint.ANTI_ALIAS_FLAG),
        ref = new Paint(Paint.ANTI_ALIAS_FLAG), text = new Paint(Paint.ANTI_ALIAS_FLAG), mark = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float density;
    private RichardsCurve curve;

    CurveGraphView(Context c, RichardsCurve curve) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        axis.setColor(Style.LINE);
        axis.setStrokeWidth(density);
        curvePaint.setColor(Style.ACCENT);
        curvePaint.setStyle(Paint.Style.STROKE);
        curvePaint.setStrokeWidth(2.5f * density);
        ref.setColor(Style.TEXT_DIM);
        ref.setStyle(Paint.Style.STROKE);
        ref.setStrokeWidth(density);
        ref.setPathEffect(new DashPathEffect(new float[]{4 * density, 4 * density}, 0));
        mark.setColor(Style.ACCENT_2);
        mark.setStrokeWidth(density);
        text.setColor(Style.TEXT_DIM);
        text.setTextSize(10 * density);
        // Opaque and above the rows: it stays on top of the sliders that scroll under it
        setBackgroundColor(Style.SURFACE);
        setElevation(density);
        setCurve(curve);
    }

    private ScrollView scroller;
    private final ViewTreeObserver.OnScrollChangedListener onScroll = this::pin;

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        for (android.view.ViewParent p = getParent(); p != null; p = p.getParent()) {
            if (p instanceof ScrollView) { scroller = (ScrollView) p; break; }
        }
        if (scroller != null) scroller.getViewTreeObserver().addOnScrollChangedListener(onScroll);
    }

    @Override protected void onDetachedFromWindow() {
        if (scroller != null) scroller.getViewTreeObserver().removeOnScrollChangedListener(onScroll);
        scroller = null;
        super.onDetachedFromWindow();
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        pin();
    }

    /** Like CSS position: sticky: held at the top of the scrolling page while the card's rows pass under it, and carried off with the card's end. */
    private void pin() {
        if (scroller == null || !(getParent() instanceof ViewGroup)) return;
        ViewGroup card = (ViewGroup) getParent();
        // Positions in the scrolled content from the layout tops, which a translation does not move
        int natural = getTop();
        for (View v = card; v != scroller && v.getParent() instanceof View; v = (View) v.getParent()) natural += v.getTop();
        float room = card.getHeight() - card.getPaddingBottom() - getHeight() - getTop();
        setTranslationY(Math.max(0, Math.min(scroller.getScrollY() - natural, room)));
    }

    /** Draws this curve from now on. */
    void setCurve(RichardsCurve curve) {
        this.curve = curve;
        setContentDescription(String.format(Locale.ROOT, "Pointer acceleration curve: gain %.2f at rest, %.2f at 300 mm/s, midpoint %.0f mm/s",
            curve.gain(0), curve.gain(MAX_MM_S), curve.vc));
        invalidate();
    }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(getDefaultSize(0, w), Math.round(180 * density));
    }

    @Override protected void onDraw(Canvas c) {
        float left = 34 * density, right = getWidth() - 12 * density, top = 10 * density, bottom = getHeight() - 22 * density;
        float yMax = RichardsCurve.graphTop(curve);
        // Gridlines and the speed ticks
        for (float v = 0; v <= MAX_MM_S; v += TICK_MM_S) {
            float x = left + (right - left) * v / MAX_MM_S;
            c.drawLine(x, top, x, bottom, axis);
            text.setTextAlign(Paint.Align.CENTER);
            c.drawText(String.format(Locale.ROOT, "%.0f", v), x, bottom + 14 * density, text);
        }
        text.setTextAlign(Paint.Align.RIGHT);
        for (int g = 0; g <= yMax; g++) {
            float y = bottom - (bottom - top) * g / yMax;
            c.drawLine(left, y, right, y, axis);
            c.drawText(String.valueOf(g), left - 4 * density, y + 4 * density, text);
        }
        // G = 1: where the pointer moves as far as the finger
        float one = bottom - (bottom - top) / yMax;
        path.reset();
        path.moveTo(left, one);
        path.lineTo(right, one);
        c.drawPath(path, ref);
        // The midpoint speed
        float vcX = left + (right - left) * Math.min(curve.vc, MAX_MM_S) / MAX_MM_S;
        c.drawLine(vcX, top, vcX, bottom, mark);
        // The curve
        float[] gains = curve.sample(MAX_MM_S, POINTS);
        path.reset();
        for (int i = 0; i < gains.length; i++) {
            float x = left + (right - left) * i / (gains.length - 1), y = bottom - (bottom - top) * gains[i] / yMax;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        c.drawPath(path, curvePaint);
    }
}
