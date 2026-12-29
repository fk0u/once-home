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
    i=0; while [ $i -lt "$2" ]; do [ "$(front)" = "$1" ] && { echo "ok: $3 (${i}s)"; return 0; }; sleep 1; i=$((i + 1)); done; fail "$3"
}
booted() { adb wait-for-device; until [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; do sleep 2; done; }
remote_home() { for v in 1 0; do adb emu event send EV_KEY:$key:$v EV_SYN:0:0 > /dev/null || true; sleep 0.1; done; } # the emulator's console: the same way in as its own Home button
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
fresh; own=
for key in KEY_HOME KEY_HOMEPAGE 102 172; do
    other; was=$(front); remote_home; sleep 4; own=$(front); [ "$own" = "$was" ] || break; own=
done
[ -n "$own" ] || fail "no Home key reaches this emulator"
echo "Home ($key) opens $own"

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
other; remote_home; expect $home 6 "the Home button after a restart"
shot restarted

echo "--- an update keeps it"
adb install -r launcher/build/outputs/apk/debug/launcher-debug.apk; sleep 5
other; remote_home; expect $home 10 "the Home button after an update"
adb logcat -d > "$out/log.txt"
if adb logcat -d -b crash | grep -q "Process: tech.kousozo.once"; then fail "ONCE crashed"; fi
