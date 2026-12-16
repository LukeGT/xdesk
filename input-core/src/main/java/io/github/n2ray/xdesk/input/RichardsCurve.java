package io.github.n2ray.xdesk.input;

import java.util.Locale;

/**
 * The smooth pointer acceleration: a Richards (generalized logistic) curve of finger speed in mm/s,
 * G(v) = gMin + (gMax - gMin) / (1 + nu e^(-k (v - vc)))^(1 / nu). Immutable, and it can only be made valid:
 * nu and k above 0, gMax above gMin.
 */
public final class RichardsCurve {
    public static final RichardsCurve DEFAULT = of(Tuning.G_MIN, Tuning.G_MAX, Tuning.VC_MM_S, Tuning.K_PER_MM_S, Tuning.NU);

    public final float gMin, gMax, vc, k, nu;

    private RichardsCurve(float gMin, float gMax, float vc, float k, float nu) {
        this.gMin = gMin;
        this.gMax = gMax;
        this.vc = vc;
        this.k = k;
        this.nu = nu;
    }

    /** @throws IllegalArgumentException when a value is not a number, nu or k is not above 0, or gMax is not above gMin */
    public static RichardsCurve of(float gMin, float gMax, float vc, float k, float nu) {
        for (float v : new float[]{gMin, gMax, vc, k, nu}) {
            if (Float.isNaN(v) || Float.isInfinite(v)) throw new IllegalArgumentException("not a finite number: " + v);
        }
        if (gMin < 0) throw new IllegalArgumentException("gMin " + gMin + " is below 0");
        if (gMax <= gMin) throw new IllegalArgumentException("gMax " + gMax + " is not above gMin " + gMin);
        if (k <= 0) throw new IllegalArgumentException("k " + k + " is not above 0");
        if (nu <= 0) throw new IllegalArgumentException("nu " + nu + " is not above 0");
        return new RichardsCurve(gMin, gMax, vc, k, nu);
    }

    /** The gain at this finger speed, without the pointer speed setting. */
    public float gain(float mmPerSecond) {
        double e = Math.exp(-k * (mmPerSecond - vc));
        return (float) (gMin + (gMax - gMin) / Math.pow(1 + nu * e, 1 / nu));
    }

    @Override public String toString() {
        return String.format(Locale.ROOT, "gmin=%.2f gmax=%.2f vc=%.0f k=%.3f nu=%.2f", gMin, gMax, vc, k, nu);
    }
}
