#!/bin/sh
# Plays two channels that end on their broadcaster's own web player and prints the app's log. The stations can refuse a
# foreign address, so only a crash fails; read the log for the picture ("pemutar resmi jalan").
P=tech.kousozo.once.mobile.dev
play() { adb shell "am start -n $P/tech.kousozo.tahoetv.MainActivity --activity-single-top --es play '$1' --ez full $2" >/dev/null; }
adb logcat -c
play "Trans TV" false; sleep 70
play "Trans TV" true; sleep 15       # the same page in full screen: it must not start over
play "Trans7" true; sleep 60
play "Indosiar" false; sleep 15      # back to the app's own player
adb shell input keyevent KEYCODE_HOME; sleep 3
F=$(adb shell "run-as $P find . -name '*.txt' -o -name '*.log'" | tr -d '\r' | head -20)
for f in $F; do adb shell "run-as $P cat $f" | grep -E '\[(live|error|crash)\]' | tail -80; done
if adb logcat -d | grep -q "FATAL EXCEPTION"; then adb logcat -d | grep -A 25 "FATAL EXCEPTION" | head -60; echo "::error::the app crashed while playing"; exit 1; fi
echo "no crash while playing"
