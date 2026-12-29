#!/bin/sh
# Opens the TV apps on the connected (empty) Android TV emulator and fails when one crashes or does not come to the front.
# Used by .github/workflows/pr.yml; pictures and the log go to build/tv-smoke.
set -eu
out=build/tv-smoke; mkdir -p "$out"
home=tech.kousozo.once.home; cast=tech.kousozo.once.cast

fail() { adb logcat -d > "$out/log.txt"; echo "::error::$1"; grep -A 25 "FATAL EXCEPTION" "$out/log.txt" | head -60 || true; exit 1; }
check() { # package, name of the picture
    adb exec-out screencap -p > "$out/$2.png"
    if adb logcat -d -b crash | grep -q "Process: tech.kousozo.once"; then fail "$2 crashed"; fi
    adb shell pidof "$1" > /dev/null || fail "$2 is not running"
    adb shell dumpsys activity activities | grep -E "ResumedActivity" | grep -q "$1/" || fail "$2 is not in front"
    echo "$2: open"
}
answers() { # what it serves on the network, asked from inside the TV's own network
    adb forward tcp:18765 tcp:8765 > /dev/null
    curl -fsS -m 10 http://127.0.0.1:18765/info | grep -q '"app":"tahoe"' || fail "$1 does not answer phones"
    echo "$1: answers phones"
}

plays() { # a video sent the way another app sends it (DLNA); the emulator reaches this computer at 10.0.2.2
    adb forward tcp:18766 tcp:8766 > /dev/null
    python3 tools/dlna-send.py http://127.0.0.1:18766/dlna.xml http://10.0.2.2:18900/tutorial-desktop.mp4 || { adb exec-out screencap -p > "$out/$2.png"; fail "$2: a sent video does not play"; }
    check "$1" "$2"
    adb shell input keyevent 4; sleep 2 # Back ends it
}
python3 -m http.server 18900 --directory docs/readme > /dev/null 2>&1 &
web=$!; trap 'kill $web' EXIT

adb logcat -c || true
# ONCE Cast on a TV without ONCE Home
adb install -r launcher/build/outputs/apk/cast/launcher-cast.apk
adb shell am start -W -n $cast/tv.clean.home.CastHome; sleep 8
check $cast cast-app; answers cast-app
adb shell input keyevent 23; sleep 2; check $cast cast-app-ok
plays $cast cast-app-plays
adb shell am force-stop $cast

# ONCE Home: the first start (set-up), then as someone who is set up, then ONCE Cast's page in it, opened by the ONCE Cast app
adb install -r launcher/build/outputs/apk/debug/launcher-debug.apk
adb shell am start -W -n $home/tv.clean.home.Home; sleep 12
check $home home-first; answers home-first
adb shell am force-stop $home
echo '<map><string name="city">Jakarta</string><boolean name="default_home_asked" value="true" /><boolean name="home_key_asked" value="true" /></map>' | adb shell "run-as $home sh -c 'cat > shared_prefs/cfg.xml'"
adb shell am start -W -n $home/tv.clean.home.Home; sleep 12
check $home home
for k in 22 22 20 21 19 20; do adb shell input keyevent $k; sleep 1; done
check $home home-keys
adb shell am start -W -n $cast/tv.clean.home.CastHome; sleep 5
check $home cast-page
adb shell input keyevent 23; sleep 2; check $home cast-steps
plays $home home-plays
adb shell input keyevent 4; sleep 2; adb shell input keyevent 4; sleep 2; check $home home-back

# The pages people use most, on a TV with nothing personal on it: docs/screenshots/tv is taken from these pictures.
# The Home button opens the emulator's own launcher, so ONCE is opened by name.
keys() { for k in "$@"; do adb shell input keyevent "$k"; sleep 1; done; }
open() { adb shell am start -W -n $home/tv.clean.home.Home "$@" > /dev/null; sleep 3; }
open; check $home shot-home
open -a android.intent.action.ALL_APPS; check $home shot-apps
open; keys 82; sleep 1; check $home shot-control
keys 20 20 20 22 22 22; check $home shot-control-gear
keys 23; sleep 3; check $home shot-settings
keys 22 20 23; sleep 3; check $home shot-look
keys 20 23; sleep 2; check $home shot-customise
open; check $home shot-end
adb logcat -d > "$out/log.txt"
echo "no crash"
