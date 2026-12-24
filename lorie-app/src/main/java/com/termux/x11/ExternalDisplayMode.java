package com.termux.x11;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.hardware.display.DisplayManager;
import android.hardware.display.DeviceProductInfo;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.WindowManager;
import com.termux.x11.app.R;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The mode (size and refresh rate) XDesk's windows ask the external display for, with the "External display mode"
 * setting. Android picks the mode a monitor starts in, a 4K one at 30 Hz when its 4K modes go no higher; the system
 * follows what the top window on the display asks for (preferredDisplayModeId). DisplayModePick chooses, this applies it
 * to the windows: the desktop's and the other full-screen ones (watch), the cover and the dock's edge (requested).
 * Main thread only. The X desktop's own size is another setting (XDeskActivity.applySize) and follows the display.
 */
public final class ExternalDisplayMode {
    private static final String TAG = "XDesk", PREFS = "display_mode", PREF_SETTING = "setting", PREF_FIXED = "fixed.";

    private static final Set<Activity> windows = Collections.newSetFromMap(new WeakHashMap<>());
    /** The mode last asked for on each display, to log a change once. */
    private static final Map<Integer, Integer> logged = new HashMap<>();
    /** Set by the dock while its edge window is there. */
    private static Runnable dockRefresh;
    private static boolean listening;

    private ExternalDisplayMode() { }

    /** One entry of the setting's list: a kind of choice, or one mode of the display. */
    static final class Choice {
        final String setting, key, label;

        Choice(String setting, String key, String label) {
            this.setting = setting;
            this.key = key;
            this.label = label;
        }
    }

    /** An activity's window on an external display asks for the mode from now on, and again when it changes. */
    public static void watch(Activity a) {
        if (!listening) {
            listening = true;
            Context app = a.getApplicationContext();
            app.getSystemService(DisplayManager.class).registerDisplayListener(new DisplayManager.DisplayListener() {
                @Override public void onDisplayAdded(int id) { refresh(); }
                @Override public void onDisplayRemoved(int id) { logged.remove(id); }
                @Override public void onDisplayChanged(int id) { refresh(); }
            }, new Handler(Looper.getMainLooper()));
        }
        windows.add(a);
        apply(a);
    }

    static void setDockRefresh(Runnable r) {
        dockRefresh = r;
    }

    /** Every window asks again: the setting or a display changed. */
    static void refresh() {
        for (Activity a : new ArrayList<>(windows)) if (!a.isFinishing() && !a.isDestroyed()) apply(a);
        if (dockRefresh != null) dockRefresh.run();
    }

    private static void apply(Activity a) {
        Display d = a.getDisplay();
        int id = d != null ? requested(a, d) : 0;
        WindowManager.LayoutParams p = a.getWindow().getAttributes();
        if (p.preferredDisplayModeId == id) return;
        p.preferredDisplayModeId = id;
        a.getWindow().setAttributes(p);
    }

    /** The mode id a window on d asks for, 0 for none (Automatic, a display that is not an external one, nothing fits). */
    static int requested(Context c, Display d) {
        if (!eligible(d)) return 0;
        String setting = setting(c);
        List<DisplayModePick.Mode> modes = modes(d);
        int id = DisplayModePick.pick(modes, setting, stored(c, d));
        if (logged.getOrDefault(d.getDisplayId(), 0) != id) {
            logged.put(d.getDisplayId(), id);
            String what = "automatic";
            for (DisplayModePick.Mode m : modes) if (m.id == id) what = describe(m);
            Log.i(TAG, "external display " + d.getDisplayId() + " (" + d.getName() + "), mode setting " + setting + ": asking for " + what);
        }
        return id;
    }

    /** A real display of its own: not the phone, not the car's, and not the wireless one, whose size XDesk makes itself. */
    private static boolean eligible(Display d) {
        return d != null && TargetDisplay.isReal(d) && d.getDisplayId() != WirelessDisplay.displayId();
    }

    private static List<DisplayModePick.Mode> modes(Display d) {
        List<DisplayModePick.Mode> out = new ArrayList<>();
        for (Display.Mode m : d.getSupportedModes()) {
            out.add(new DisplayModePick.Mode(m.getModeId(), m.getPhysicalWidth(), m.getPhysicalHeight(), m.getRefreshRate()));
        }
        return out;
    }

    private static String describe(DisplayModePick.Mode m) {
        return m.width + "x" + m.height + " @ " + m.hzText() + " Hz";
    }

    /**
     * Which monitor d is: its EDID (name, maker, product) where Android gives it, otherwise its name and its panel's size.
     * Not the display's unique id: that is the port, and another monitor on it would inherit the choice.
     */
    static String displayKey(Display d) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            DeviceProductInfo i = d.getDeviceProductInfo();
            if (i != null) return "edid:" + i.getName() + ":" + i.getManufacturerPnpId() + ":" + i.getProductId();
        }
        int w = 0, h = 0;
        for (Display.Mode m : d.getSupportedModes()) {
            if ((long) m.getPhysicalWidth() * m.getPhysicalHeight() > (long) w * h) {
                w = m.getPhysicalWidth();
                h = m.getPhysicalHeight();
            }
        }
        return "name:" + d.getName() + ":" + w + "x" + h;
    }

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String setting(Context c) {
        return prefs(c).getString(PREF_SETTING, DisplayModePick.AUTO);
    }

    private static String stored(Context c, Display d) {
        return prefs(c).getString(PREF_FIXED + displayKey(d), null);
    }

    /** The setting's list: Automatic, Smoothest, then the modes of d when there is one, by size and rate, highest first. */
    static List<Choice> choices(Context c, Display d) {
        List<Choice> out = new ArrayList<>();
        out.add(new Choice(DisplayModePick.AUTO, null, c.getString(R.string.xd_display_mode_auto)));
        out.add(new Choice(DisplayModePick.SMOOTH, null, c.getString(R.string.xd_display_mode_smooth)));
        if (!eligible(d)) return out;
        List<DisplayModePick.Mode> modes = new ArrayList<>();
        for (DisplayModePick.Mode m : modes(d)) {
            boolean seen = false;
            for (DisplayModePick.Mode o : modes) seen |= o.key().equals(m.key());
            if (!seen) modes.add(m);
        }
        modes.sort((a, b) -> {
            long pa = (long) a.width * a.height, pb = (long) b.width * b.height;
            return pa != pb ? Long.compare(pb, pa) : Float.compare(b.hz, a.hz);
        });
        for (DisplayModePick.Mode m : modes) {
            out.add(new Choice(DisplayModePick.FIXED, m.key(), c.getString(R.string.xd_display_mode_item, m.width, m.height, m.hzText())));
        }
        return out;
    }

    /** Index in choices(c, d) of what is in force: a stored mode the display lacks is Automatic. */
    static int selected(Context c, Display d, List<Choice> choices) {
        String setting = setting(c), stored = eligible(d) ? stored(c, d) : null;
        for (int i = 0; i < choices.size(); i++) {
            Choice x = choices.get(i);
            if (!x.setting.equals(setting)) continue;
            if (!DisplayModePick.FIXED.equals(setting) || x.key.equals(stored)) return i;
        }
        return 0;
    }

    /** Remembers the choice (a mode only for d's monitor) and applies it to the windows at once. */
    static void select(Context c, Display d, Choice x) {
        SharedPreferences.Editor e = prefs(c).edit().putString(PREF_SETTING, x.setting);
        if (x.key != null && d != null) e.putString(PREF_FIXED + displayKey(d), x.key);
        e.apply();
        refresh();
    }
}
