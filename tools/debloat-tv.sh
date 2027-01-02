#!/bin/sh
# tools/debloat.sh for real, on the connected (empty) Android TV emulator: what it says is off must be off, and restore must put
# the TV back exactly as it was. Used by .github/workflows/pr.yml.   tools/debloat-tv.sh <folder for the log> [off|on]
set -eu
out=$1; mkdir -p "$out"; do=${2:-both}
disabled() { adb shell pm list packages -d | tr -d '\r' | sort; }
bad() { echo "::error::$1"; exit 1; }
if [ "$do" != on ]; then
    rm -f backup/debloat-*.txt; disabled > "$out/debloat-before.txt"
    sh tools/debloat.sh --en | tee "$out/debloat.txt"
    disabled | cmp - "$out/debloat-before.txt" || bad "looking changed the TV"
    sh tools/debloat.sh --en -y apply safe optional | tee -a "$out/debloat.txt"
    gone=$(cat backup/debloat-*.txt 2> /dev/null || true)
    [ -n "$gone" ] || bad "debloat found nothing to switch off on an Android TV"
    for p in $gone; do disabled | grep -qxF "package:$p" || bad "$p is still on"; done
fi
if [ "$do" != off ]; then
    sh tools/debloat.sh --en -y restore | tee -a "$out/debloat.txt"
    disabled | cmp - "$out/debloat-before.txt" || bad "restore did not put the TV back as it was"
fi
echo "debloat on a TV: $do, fine"
