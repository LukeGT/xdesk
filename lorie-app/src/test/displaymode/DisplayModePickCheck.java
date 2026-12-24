package com.termux.x11;

import java.util.Arrays;
import java.util.List;

public class DisplayModePickCheck {
    private static DisplayModePick.Mode m(int id, int w, int h, float hz) {
        return new DisplayModePick.Mode(id, w, h, hz);
    }

    public static void main(String[] args) {
        List<DisplayModePick.Mode> monitor = Arrays.asList(
            m(1, 3840, 2160, 30), m(2, 3840, 2160, 25), m(3, 3840, 2160, 24), m(4, 2560, 1600, 60),
            m(5, 2560, 1440, 60), m(6, 1920, 1080, 60), m(7, 1920, 1080, 50), m(8, 1366, 768, 60));
        String A = DisplayModePick.AUTO, S = DisplayModePick.SMOOTH, F = DisplayModePick.FIXED;
        assert DisplayModePick.pick(monitor, A, null) == 0;
        // 4K is too slow, 2560x1600 is 16:10 on a 16:9 panel: the highest 16:9 mode that is smooth
        assert DisplayModePick.pick(monitor, S, null) == 5;
        // Ties in resolution go to the higher rate
        assert DisplayModePick.pick(Arrays.asList(m(1, 1920, 1080, 50), m(2, 1920, 1080, 60), m(3, 1920, 1080, 30)), S, null) == 2;
        // Slightly off 16:9 (1366x768) is the same shape as the panel
        assert DisplayModePick.pick(Arrays.asList(m(1, 3840, 2160, 30), m(2, 1366, 768, 60)), S, null) == 2;
        // Nothing smooth in the panel's shape: Automatic
        assert DisplayModePick.pick(Arrays.asList(m(1, 3840, 2160, 30), m(2, 2560, 1600, 60)), S, null) == 0;
        assert DisplayModePick.pick(Arrays.asList(m(1, 3840, 2160, 30), m(2, 3840, 2160, 24)), S, null) == 0;
        assert DisplayModePick.pick(java.util.Collections.emptyList(), S, null) == 0;
        // 59.94 counts as 60
        assert DisplayModePick.pick(Arrays.asList(m(1, 1920, 1080, 59.94f)), S, null) == 1;
        // An explicit mode, by its key; one this display lacks (or none stored) is Automatic
        assert DisplayModePick.pick(monitor, F, "1920x1080@6000") == 6;
        assert DisplayModePick.pick(monitor, F, m(0, 2560, 1440, 60).key()) == 5;
        assert DisplayModePick.pick(monitor, F, "1280x720@6000") == 0;
        assert DisplayModePick.pick(monitor, F, null) == 0;
        assert DisplayModePick.pick(monitor, "bogus", null) == 0;
        assert m(0, 1, 1, 60).hzText().equals("60");
        assert m(0, 1, 1, 59.94f).hzText().equals("59.94");
        System.out.println("DisplayModePickCheck ok");
    }
}
