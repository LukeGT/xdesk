// SPDX-License-Identifier: GPL-3.0-only
package com.termux.x11;

import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;
import java.io.File;
import java.util.HashMap;
import java.util.HashSet;

/** Shell-side exclusive access, limited to external keyboard event nodes. Closing the fd returns it to Android. */
final class MacKeyboard extends Thread {
    private static final int BTN_MISC = 256, REL_X = 0, REL_Y = 1, REL_HWHEEL = 6, REL_WHEEL = 8, SYN_REPORT = 0;
    private final IMacKeyboard target;
    private final HashMap<String, Integer> devices = new HashMap<>();
    private final HashMap<Integer, String> names = new HashMap<>();
    /** The devices that are a pointer as well: only taken while combos is on, and let go when it ends. */
    private final HashSet<Integer> combos = new HashSet<>();
    private volatile boolean active = true;
    private volatile boolean takeCombos;
    private int dx, dy, wheel, hwheel;

    MacKeyboard(IMacKeyboard target, boolean takeCombos) {
        super("xdesk-mac-keyboard");
        this.target = target;
        this.takeCombos = takeCombos;
    }

    void setCombos(boolean on) {
        takeCombos = on;
    }

    void finish() {
        active = false;
        interrupt();
        try { join(); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    private void scan() {
        String[] nodes = new File("/dev/input").list();
        if (nodes == null) return;
        for (String node : nodes) {
            if (!node.startsWith("event") || devices.containsKey(node) || devices.size() >= 32) continue;
            int fd = Evdev.open("/dev/input/" + node);
            if (fd < 0) continue;
            String name = Evdev.name(fd);
            // Never take a mouse or a touchscreen away from its existing pointer path. A keyboard with a pointer of its
            // own (CAP_MOUSE too: it has real letters, so it is no plain mouse) only when the target wants its pointer.
            int caps = Evdev.capabilities(fd);
            boolean combo = caps == (Evdev.CAP_KEYBOARD | Evdev.CAP_MOUSE);
            if ((caps == Evdev.CAP_KEYBOARD || combo && takeCombos) && !UhidKeyboard.NAME.equals(name)
                    && Evdev.grabIdleKeyboard(fd)) {
                Log.i("XDeskInjector", "keyboard grabbed: " + node + " " + name + (combo ? " (with pointer)" : ""));
                devices.put(node, fd);
                names.put(fd, name);
                if (combo) combos.add(fd);
            } else Evdev.close(fd);
        }
    }

    /** Back to Android, which also gets the releases of what was held: the target lets go of its own. */
    private void dropCombos() {
        for (int fd : combos) {
            devices.values().remove(fd);
            names.remove(fd);
            Evdev.close(fd);
        }
        combos.clear();
        dx = dy = wheel = hwheel = 0;
        try { target.reset(); } catch (RemoteException e) { active = false; }
    }

    @Override public void run() {
        int[] events = new int[256 * Evdev.STRIDE];
        long nextScan = 0;
        try {
            while (active) {
                long now = SystemClock.uptimeMillis();
                if (now >= nextScan) {
                    scan();
                    nextScan = now + (devices.isEmpty() ? 250 : 2000);
                }
                if (!takeCombos && !combos.isEmpty()) dropCombos();
                Integer[] open = devices.values().toArray(new Integer[0]);
                int[] fds = new int[open.length];
                for (int i = 0; i < open.length; i++) fds[i] = open[i];
                int count = Evdev.poll(fds, fds.length, events, 100);
                if (count < 0) break;
                for (int i = 0; active && i < count; i++) {
                    int offset = i * Evdev.STRIDE, fd = fds[events[offset]];
                    int type = events[offset + 1], code = events[offset + 2];
                    if (type == Evdev.GONE || type == Evdev.EV_SYN && code == 3) {
                        devices.values().remove(fd);
                        names.remove(fd);
                        combos.remove(fd);
                        dx = dy = wheel = hwheel = 0;
                        Evdev.close(fd);
                        target.reset();
                        break;
                    }
                    int value = events[offset + 3];
                    if (type == Evdev.EV_KEY && code >= BTN_MISC && combos.contains(fd)) {
                        if (value != 2) target.button(code, value != 0);
                    } else if (type == Evdev.EV_KEY) {
                        target.key(names.get(fd), code, value);
                    } else if (type == Evdev.EV_REL && combos.contains(fd)) {
                        // The hi-res wheel axes repeat REL_WHEEL and REL_HWHEEL, which are the ones used
                        if (code == REL_X) dx += value;
                        else if (code == REL_Y) dy += value;
                        else if (code == REL_WHEEL) wheel += value;
                        else if (code == REL_HWHEEL) hwheel += value;
                    } else if (type == Evdev.EV_SYN && code == SYN_REPORT && combos.contains(fd)) {
                        if (dx != 0 || dy != 0 || wheel != 0 || hwheel != 0) target.pointer(dx, dy, wheel, hwheel);
                        dx = dy = wheel = hwheel = 0;
                    }
                }
            }
        } catch (RemoteException | LinkageError e) {
            Log.w("XDeskInjector", "Mac keyboard capture ended", e);
        } finally {
            for (int fd : devices.values()) Evdev.close(fd);
        }
    }
}
