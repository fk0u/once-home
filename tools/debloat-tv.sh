#!/bin/sh
# tools/debloat.sh for real, on the connected (empty) Android TV emulator: what it says is off must be off, and restore must put
# the TV back exactly as it was. Used by .github/workflows/pr.yml.   tools/debloat-tv.sh <folder for the log> [off|on]
set -eu
out=$1; do=${2:-both}; mkdir -p "$out"
case "$do" in off|on|both) ;; *) echo "? $do"; exit 2;; esac
bad() { echo "::error::$1"; exit 1; }
off() { adb shell pm list packages -d > "$out/raw.txt" || bad "the TV does not answer"; tr -d '\r' < "$out/raw.txt" | sort > "$1"; } # what is off now, into a file
run() { sh tools/debloat.sh --en "$@" > "$out/last.txt" 2>&1 || { cat "$out/last.txt"; bad "debloat.sh $*: ended with an error"; }; tee -a "$out/debloat.txt" < "$out/last.txt"; }
id=$(adb shell getprop ro.serialno) || bad "the TV does not answer"
id=$(printf %s "$id" | tr -cd 'A-Za-z0-9._-'); [ -n "$id" ] || bad "the TV does not say its serial number"
log=backup/debloat-$id.txt
if [ "$do" != on ]; then
    rm -f "$log"; off "$out/before.txt"
    run look; off "$out/now.txt"
    cmp "$out/now.txt" "$out/before.txt" || bad "looking changed the TV"
    run -y apply safe optional; off "$out/now.txt"
    [ -s "$log" ] || bad "debloat found nothing to switch off on an Android TV"
    while read -r p; do grep -qxF "package:$p" "$out/now.txt" || bad "$p is still on"; done < "$log"
fi
if [ "$do" != off ]; then
    run -y restore; off "$out/now.txt"
    cmp "$out/now.txt" "$out/before.txt" || bad "restore did not put the TV back as it was"
fi
echo "debloat on a TV: $do, fine"
