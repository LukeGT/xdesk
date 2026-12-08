package com.termux.x11;

/** Only while an external keyboard belongs to a visible Mac Screen Sharing session. */
oneway interface IMacKeyboard {
    void key(String device, int scan, int value);
    void reset();
    /**
     * A keyboard that is also a pointer (only taken while IInjector.macKeyboardPointers is on): one report of its
     * relative axes, motion in device units and wheel notches, positive down-right and up-right as evdev has them.
     */
    void pointer(int dx, int dy, int wheel, int hwheel);
    /** The same device's button, an evdev BTN_ code. */
    void button(int code, boolean down);
}
