# dri3-export-test

Run it against an XDesk X server with glamor on: it redirects a window, draws a known pattern, asks for the window pixmap's dma-buf over DRI3 and compares the pixels (`DISPLAY=:0 ./dri3-export-test`). With `TERMUX_X11_DRI3_EXPORT=0` on the server use `--refused`. Build line is at the top of the source; needs libxcb, libxcb-composite and libxcb-dri3 development files.
