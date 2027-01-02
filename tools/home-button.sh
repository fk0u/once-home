#!/bin/sh
# Does the Home button open ONCE on a TV whose own Home always wins? Tried on a clean Android TV emulator, with a key that comes from the
# hardware side (what `input keyevent` sends goes past the accessibility filter a remote's key goes through).
# Used by .github/workflows/home-button.yml; pictures and the log go to build/home-button.
set -eu
out=build/home-button; mkdir -p "$out"
home=tech.kousozo.once.home; keys=$home/tv.clean.home.Keys
front() { adb shell dumpsys activity activities | grep -E "ResumedActivity" | head -1 | sed -E 's/.* u[0-9]+ ([^ /]+)\/.*/\1/'; }
shot() { adb exec-out screencap -p > "$out/$1.png" || true; }
fail() { shot failed; adb logcat -d > "$out/log.txt" || true; echo "::error::$1 (in front: $(front))"; exit 1; }
expect() { # package, seconds, what is tried
    i=0; while [ $i -lt "$2" ]; do [ "$(front)" = "$1" ] && sleep 3 && [ "$(front)" = "$1" ] && { echo "ok: $3 (${i}s, and it stays)"; return 0; }; sleep 1; i=$((i + 1)); done; fail "$3"
}
booted() { adb wait-for-device; until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do sleep 2; done; }
# A remote plugged in through Android's own `hid` command: its Home button (consumer page, AC Home) takes the way a real one takes
plug() {
    pipe=$(mktemp -u); mkfifo "$pipe"; adb shell hid - < "$pipe" &
    exec 3> "$pipe"
    echo '{"id":1,"command":"register","name":"Test remote","vid":6353,"pid":11437,"bus":"usb","descriptor":[5,12,9,1,161,1,21,0,38,255,3,25,0,42,255,3,117,16,149,1,129,0,192]}' >&3; sleep 5
}
remote_home() { echo '{"id":1,"command":"report","report":[35,2]}' >&3; sleep 0.2; echo '{"id":1,"command":"report","report":[0,0]}' >&3; }
other() { adb shell am start -W -a android.settings.SETTINGS > /dev/null; sleep 3; [ "$(front)" != $home ] || fail "the TV's settings do not open"; }
fresh() { # as someone who is set up; nothing asked yet
    adb shell pm clear $home > /dev/null; adb shell am start -W -n $home/tv.clean.home.Home > /dev/null; sleep 8; adb shell am force-stop $home
    echo '<map><string name="city">Jakarta</string></map>' | adb shell "run-as $home sh -c 'cat > shared_prefs/cfg.xml'"
}

booted
echo "Android $(adb shell getprop ro.build.version.release); Home screens:"
adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME || true
adb install -r launcher/build/outputs/apk/debug/launcher-debug.apk
adb logcat -c || true

echo "--- before"
fresh; plug; other; was=$(front); remote_home; sleep 4; own=$(front)
[ "$own" != "$was" ] || { adb shell getevent -lp || true; fail "no Home key reaches this emulator"; }
echo "Home opens $own"

echo "--- the page that asks"
adb shell am start -W -n $home/tv.clean.home.Home > /dev/null; sleep 14; shot asked
adb shell input keyevent 23; sleep 5; shot permission; echo "OK opens $(front)"
[ "$(front)" != $home ] || fail "OK on the page leads nowhere"

echo "--- with the grant the phone app gives while it installs"
fresh; adb shell pm grant $home android.permission.WRITE_SECURE_SETTINGS # after: clearing the data may take it back
adb shell am start -W -n $home/tv.clean.home.Home > /dev/null; sleep 14; shot asked-granted
adb shell input keyevent 23; sleep 5; shot granted
adb shell settings get secure enabled_accessibility_services | grep -q "$home" || fail "the helper is not on"
echo "ok: one press switches the helper on"
other; remote_home; expect $home 6 "the remote's Home button opens ONCE"
other; adb shell input keyevent 3; expect $home 12 "ONCE comes back when the TV opens its own Home"
for n in 1 2 3; do other; remote_home; expect $home 6 "Home again, $n"; done

echo "--- after a restart"
adb reboot; sleep 10; booted
expect $home 90 "ONCE is in front after a restart"
plug
other; remote_home; expect $home 6 "the Home button after a restart"
shot restarted

echo "--- an update keeps it"
adb install -r launcher/build/outputs/apk/debug/launcher-debug.apk; sleep 5
other; remote_home; expect $home 10 "the Home button after an update"

echo "--- ONCE was the TV's Home, and the TV forgot it while it was off"
fresh; adb shell appops set $home SYSTEM_ALERT_WINDOW allow; adb shell appops write-settings # as the phone app does: Android saves it only every half hour
echo '<map><string name="city">Jakarta</string><boolean name="was_home" value="true" /></map>' | adb shell "run-as $home sh -c 'cat > shared_prefs/cfg.xml'"
adb shell am broadcast -f 32 -n $home/tv.clean.home.Config > /dev/null # an app that was stopped by force hears no restart
sleep 3; adb reboot; sleep 10; booted
expect $home 90 "ONCE opens by itself after the restart"; shot forgotten
adb logcat -d > "$out/log.txt"
if adb logcat -d -b crash | grep -q "Process: tech.kousozo.once"; then fail "ONCE crashed"; fi
