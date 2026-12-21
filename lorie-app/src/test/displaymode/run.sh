#!/bin/sh
set -eu
here=$(cd "$(dirname "$0")" && pwd)
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
javac -d "$out" "$here/../../main/java/com/termux/x11/DisplayModePick.java" "$here/DisplayModePickCheck.java"
java -ea -cp "$out" com.termux.x11.DisplayModePickCheck
