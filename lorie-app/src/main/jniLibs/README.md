`arm64-v8a/libburrow.so` is Burrow, the container runtime of XDesk's built-in Linux (GPL-3.0), built from
https://github.com/n2ray/burrow/commit/2fea1d07beeae8e92c2444fabff785b3a60f61b5 with `make` (clang 21.1.8 and LLD 21.1.8, aarch64).
It is a program, not a library: the `lib*.so` name puts it in the app's native library directory, the one place
an app may run a program from.
