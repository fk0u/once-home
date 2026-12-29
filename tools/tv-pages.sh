#!/bin/sh
# Opens every page of ONCE on the TV in one Home look, uses it with the remote's keys and leaves it with Back. Fails on a crash, a page that
# does not open, or one that Back cannot leave. Usage: tv-pages.sh tvos|material|classic|minimal|nothing  (debug build, clean emulator)
# Used by .github/workflows/tv-pages.yml; pictures and the log go to build/tv-pages.
set -eu
look=$1; out=build/tv-pages/$look; mkdir -p "$out"; bad=0
home=tech.kousozo.once.home
front() { adb shell dumpsys activity activities | grep -E "ResumedActivity" | head -1; }
page() { adb shell am broadcast -n $home/tv.clean.home.TestPages "$@" | sed -n 's/.*data="\(.*\)".*/\1/p'; }
start() { adb shell am start -W -n $home/tv.clean.home.Home > /dev/null; sleep "$1"; }
wrong() { echo "::error::$look · $1"; bad=$((bad + 1)); }
crashed() { # name
    n=$(adb logcat -d -b crash | grep -c "Process: tech.kousozo.once" || true)
    anr=$(adb logcat -d | grep -c "ANR in tech.kousozo.once" || true)
    if [ "$n" != 0 ] || [ "$anr" != 0 ]; then
        wrong "$1: crashed ($n) or froze ($anr)"; adb logcat -d -b crash | grep -A 14 "FATAL" | head -30; adb logcat -c; adb logcat -b crash -c
        adb shell am force-stop $home; start 10
    fi
}
visit() { # name of the picture, then how TestPages opens it
    name=$1; shift
    r=$(page --es open "$@"); sleep 2
    case "$r" in sheet=none|error*|"no home"|"") wrong "$name does not open ($r)"; crashed "$name"; return 0;; esac
    adb exec-out screencap -p > "$out/$name.png"
    adb shell input keyevent 20 20 22 20 19 21; crashed "$name (arrows)"
    adb shell input keyevent 23; sleep 1; crashed "$name (OK)"
    left=0; for n in 1 2 3 4 5 6; do if front | grep -q "$home/tv.clean.home.Home" && [ "$(page)" = "sheet=none" ]; then left=$n; break; fi; adb shell input keyevent 4; sleep 1; done # OK may have closed it already: a look that is chosen draws Home anew
    crashed "$name (Back)"
    if [ $left = 0 ]; then adb exec-out screencap -p > "$out/$name-stuck.png"; wrong "Back does not leave $name (still $(page), $(front))"; page --es open close > /dev/null; start 2; else echo "ok: $name (Back x$((left - 1)))"; fi
}

adb install -r -g launcher/build/outputs/apk/debug/launcher-debug.apk
adb shell am start -W -n $home/tv.clean.home.Home > /dev/null; sleep 8; adb shell am force-stop $home
echo '<map><string name="city">Jakarta</string><string name="province">DKI Jakarta</string><string name="latitude">-6.2</string><string name="longitude">106.8</string><string name="home_style">'"$look"'</string><boolean name="default_home_asked" value="true" /><boolean name="home_key_asked" value="true" /></map>' | adb shell "run-as $home sh -c 'cat > shared_prefs/cfg.xml'"
adb logcat -c || true; adb logcat -b crash -c || true
start 14; adb exec-out screencap -p > "$out/00-home.png"; crashed home
adb shell input keyevent 22 22 20 22 21 20 19 19; sleep 1; adb exec-out screencap -p > "$out/01-home-keys.png"; crashed "home (keys)"

for p in Pengaturan About Bola:flag Cari CastSheet Film Kurs Lirik ModuleBoard 'ModulSheets$Add' MyMedia PhotoSheet Rekaman RemoteSheet SendSheet Tonton \
    'ConnectSheets$Pair' 'ConnectSheets$Phones' 'ConnectSheets$Devices' 'ConnectSheets$DeviceInfo' 'Sheets$Control' 'Sheets$ChannelLanguages' 'Sheets$Popup:0' 'Sheets$Popup:1' 'Sheets$Popup:2' 'Sheets$Popup:3' \
    'Prayer$Panel' 'Weather$Panel' 'ParentalSheets$KidsSetup' 'ParentalSheets$Recap' FindRemote:flag PackSheet:none AppKeysSheet:flag AppKeysSheet:live LegalSheet:text 'Calm$Page'; do
    n=${p%%:*}; how=${p#*:}; [ "$how" != "$p" ] || how=
    pic=$(echo "$n" | tr '$' '-')${how:+-$how}; q="'$n'"
    case "$how" in
        '') visit "$pic" "$q";;
        flag) visit "$pic" "$q" --ez flag false;;
        live) visit "$pic" "$q" --ez flag true;;
        none) visit "$pic" "$q" --ez none true;;
        text) visit "$pic" "$q" --es text privacy;;
        *) visit "$pic" "$q" --ei arg "$how";;
    esac
done

# every group of Settings, by its place in the list
for g in 0 1 2 3 4 5 6 7; do visit "settings-$g" Pengaturan --ei arg "$g"; done

# last: OK on these changes the look every other page is drawn in
visit LookPicker-live LookPicker --ez flag true; visit LookPicker-flag LookPicker --ez flag false; visit ThemeSheet ThemeSheet

adb exec-out screencap -p > "$out/99-end.png"; adb logcat -d > "$out/log.txt"
[ $bad = 0 ] || { echo "$look: $bad problem(s)"; exit 1; }
echo "$look: every page opens, takes the remote's keys and closes with Back"
