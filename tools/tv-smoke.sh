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

# The emulator goes into a group of its own before ONCE opens any connection: a connection belongs to the group it was opened in,
# so one opened earlier would go on working when net() below refuses the group's traffic, and ONCE would rightly find the internet there.
box=/sys/fs/cgroup/once-offline; sudo mkdir -p $box
for p in $(pgrep -f qemu-system); do echo "$p" | sudo tee $box/cgroup.procs > /dev/null; done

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

# Making room on the TV: everything off and on again, and Home still opens in between
sh tools/debloat-tv.sh "$out" off || fail "debloat did not do what it says"
open; check $home debloated
sh tools/debloat-tv.sh "$out" on || fail "debloat did not undo what it did"

# ONCE Live from the TV's own app list: the player itself, not Home. Then without internet: it says so, and goes in by itself once it is back.
says() { # a text that must come up on the screen within about half a minute
    for i in 1 2 3 4 5 6 7 8; do
        adb shell uiautomator dump /sdcard/once.xml > /dev/null 2>&1 || true
        if adb shell cat /sdcard/once.xml 2> /dev/null | grep -q "$1"; then return 0; fi; sleep 2
    done; return 1
}
net() { # the emulator lets no shell cut its line, so the computer it runs on refuses its traffic: Wi-Fi up, internet gone, as with a dead router
    op=-I; [ "$1" = enable ] && op=-D
    for t in iptables ip6tables; do
        [ $op = -D ] && sudo $t -vnL OUTPUT | grep once-offline || true # how much was refused
        for m in "! -o lo" "-p udp --dport 53" "-p tcp --dport 53"; do sudo $t $op OUTPUT $m -m cgroup --path once-offline -j REJECT; done
    done
    sleep 2; echo "network $1: $(sudo iptables -S OUTPUT | grep -c once-offline || true) rules, emulator in $(tail -n1 "/proc/$(pgrep -f qemu-system | head -n1)/cgroup")"
}
adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LEANBACK_LAUNCHER | grep -q "$home/tv.clean.home.LiveApp" || fail "ONCE Live is not in the TV's app list"
adb shell am force-stop $home
adb shell am start -W -n $home/tv.clean.home.LiveApp; sleep 12
check $home live-app
adb shell dumpsys activity activities | grep -E "ResumedActivity" | grep -q "LiveTv" || fail "ONCE Live opens something else than the player"
adb shell input keyevent 4; sleep 2
net disable
adb shell am start -W -n $home/tv.clean.home.LiveApp; sleep 5
says "Your internet is off" || { check $home live-offline; fail "ONCE Live does not say that the internet is off"; }
check $home live-offline
net enable; sleep 25
check $home live-back
if says "Your internet is off"; then fail "ONCE Live stays out although the internet is back"; fi
adb shell input keyevent 4; sleep 2
adb logcat -d > "$out/log.txt"
echo "no crash"
