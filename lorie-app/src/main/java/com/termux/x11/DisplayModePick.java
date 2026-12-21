package com.termux.x11;

import java.util.List;
import java.util.Locale;

/** Which of a display's modes XDesk's windows ask for (ExternalDisplayMode), apart from Android so it can be tested. */
final class DisplayModePick {
    /** The three kinds of choice: ask for nothing, the smoothest at the highest resolution, or a mode chosen per display. */
    static final String AUTO = "auto", SMOOTH = "smooth", FIXED = "fixed";
    /** Below this a mode is not smooth (24, 25 and 30 Hz are what 4K over a weak link offers). */
    private static final float SMOOTH_HZ = 50f;
    /** Aspect ratios this close (relative) are the same shape: 1366x768 is 16:9. */
    private static final float RATIO_TOLERANCE = 0.02f;

    private DisplayModePick() { }

    static final class Mode {
        final int id, width, height;
        final float hz;

        Mode(int id, int width, int height, float hz) {
            this.id = id;
            this.width = width;
            this.height = height;
            this.hz = hz;
        }

        /** What a stored choice is: the size and the rate to 0.01 Hz, as the mode ids change when the display does. */
        String key() {
            return width + "x" + height + "@" + Math.round(hz * 100);
        }

        /** The rate for a label: "30", "59.94". */
        String hzText() {
            float r = Math.round(hz);
            return Math.abs(hz - r) < 0.005f ? String.valueOf((int) r) : String.format(Locale.ROOT, "%.2f", hz);
        }
    }

    /**
     * The id of the mode to ask for, 0 for no request.
     * @param stored the mode key chosen for this display, or null
     */
    static int pick(List<Mode> modes, String setting, String stored) {
        Mode best = null, largest = null;
        // The panel's shape is that of its largest mode: Android names no native mode of its own, and the mode it starts in
        // is the very one being replaced
        for (Mode m : modes) if (largest == null || (long) m.width * m.height > (long) largest.width * largest.height) largest = m;
        for (Mode m : modes) {
            if (FIXED.equals(setting)) {
                if (m.key().equals(stored)) return m.id;
            } else if (SMOOTH.equals(setting) && m.hz >= SMOOTH_HZ - 0.01f && sameShape(m, largest) && (best == null || better(m, best))) {
                best = m;
            }
        }
        return best != null ? best.id : 0;
    }

    private static boolean sameShape(Mode m, Mode of) {
        float a = (float) m.width / m.height, b = (float) of.width / of.height;
        return Math.abs(a - b) <= RATIO_TOLERANCE * b;
    }

    private static boolean better(Mode m, Mode than) {
        long a = (long) m.width * m.height, b = (long) than.width * than.height;
        return a != b ? a > b : m.hz > than.hz;
    }
}
