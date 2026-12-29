#!/bin/sh
# Re-enables every package disabled by tools/disable.sh (backup/disabled-by-us.txt),
# or, without that log, everything in debloat-list.txt. For what tools/debloat.sh switched off: tools/debloat.sh restore
cd "$(dirname "$0")"
LIST=backup/disabled-by-us.txt
[ -f "$LIST" ] || LIST=debloat-list.txt
grep -v '^#' "$LIST" | while read -r p rest; do [ -n "$p" ] && .venv/bin/python tools/tv.py "pm enable $p"; done
# also covers the newer Google TV launcher (launcherx); enabling a missing package only prints an error
for p in com.google.android.tvlauncher com.google.android.apps.tv.launcherx; do .venv/bin/python tools/tv.py "pm enable $p"; done
