#!/bin/sh
# Runs tools/debloat.sh against a made-up TV (a stand-in for adb), so that no real TV is needed. Used by pr.yml.
set -eu
cd "$(dirname "$0")/.."
t=$(mktemp -d); trap 'rm -rf "$t"; rm -f backup/debloat-oncetest.txt' EXIT
mkdir "$t/bin"; export FAKE="$t"; PATH="$t/bin:$PATH"
cat > "$t/bin/adb" <<'ADB'
#!/bin/sh
[ "$1" = devices ] && { printf 'List\nfake:5555\tdevice\n'; exit; }
shift 3; c="$*"; f=${c##* }; case "$f" in -d|-e) f=;; esac # -s <tv> shell, then the command; its last word may be a package
pk() { grep -vxF -f "$FAKE/$1" "$FAKE/have" | sed 's/^/package:/' | grep "$2" || true; }
case "$c" in
  "getprop ro.serialno") echo oncetest;; getprop*) echo Fake;;
  "pm list features") cat "$FAKE/feature";;
  "pm list packages -d"*) sed 's/^/package:/' "$FAKE/off" | grep "$f" || true;;
  "pm list packages -e"*) pk off "$f";;
  "pm disable-user --user 0 "*) p=${c##* }; grep -qxF "$p" "$FAKE/locked" || echo "$p" >> "$FAKE/off";;
  "pm enable "*) grep -vxF "${c##* }" "$FAKE/off" > "$FAKE/n" || true; cat "$FAKE/n" > "$FAKE/off";;
  *resolve-activity*) if grep -q tvlauncher "$FAKE/off" && [ -f "$FAKE/takes" ]; then echo tech.kousozo.once.home/.H; else echo com.google.android.tvlauncher/.H; fi;;
  "settings get secure"*) echo "$(cat "$FAKE/inuse")";;
  ps*) echo com.tcl.bi;;
esac
ADB
chmod +x "$t/bin/adb"
tv() { : > "$t/off"; : > "$t/locked"; echo null > "$t/inuse"; rm -f "$t/takes" backup/debloat-oncetest.txt; echo feature:android.software.leanback > "$t/feature"; printf '%s\n' "$@" > "$t/have"; }
run() { sh tools/debloat.sh --en -y "$@" > "$t/out" 2>&1 || { echo "::error::debloat.sh $*: ended with an error"; cat "$t/out"; exit 1; }; }
n=0
is() { n=$((n + 1)); [ "$2" = "$3" ] || { echo "::error::$1: expected [$2], got [$3]"; cat "$t/out"; exit 1; }; }
off() { sort "$t/off" | tr '\n' ' ' | sed 's/ $//'; }
TCL="com.tcl.bi com.tcl.esticker com.tcl.guard com.tcl.tv com.tcl.suspension com.tcl.autopair com.tcl.tvinput com.google.android.tvlauncher"

tv $TCL; run look;                 is "looking changes nothing" "" "$(off)"
grep -q 'com.tcl.bi .*on, running now' "$t/out"; if grep -q 'com.tcl.suspension' "$t/out"; then echo "::error::look offers the Input button"; exit 1; fi
run apply;                         is "apply takes the safe ones only" "com.tcl.bi com.tcl.esticker" "$(off)"
run restore;                       is "restore brings them back" "" "$(off)"
run apply optional;                is "optional is asked for by name" "com.tcl.guard" "$(off)"
tv $TCL; run apply com.tcl.suspension com.tcl.tv com.tcl.tvinput com.netflix.ninja; is "what is not on the list stays" "" "$(off)"
tv $TCL; printf 'com.tcl.suspension | safe | x | x\ncom.tcl.factory.view | safe | x | x\ncom.cltv.mal | safe | x | x\ncom.tcl.bi | safe | x | x\n' > "$t/list"
printf 'com.tcl.factory.view\ncom.cltv.mal\n' >> "$t/have"; export ONCE_DEBLOAT_LIST="$t/list"; run apply; unset ONCE_DEBLOAT_LIST; is "a bad list cannot switch off what the TV needs" "com.tcl.bi" "$(off)"
tv $TCL; echo com.tcl.bi > "$t/locked"; run apply; is "a TV that refuses" "com.tcl.esticker" "$(off)"; grep -q 'com.tcl.bi: this TV refuses' "$t/out"
run look;                          is "a refusal is not blamed on the TV later" "" "$(grep 'switched it back on' "$t/out" || true)"
tv $TCL; echo com.tcl.bi/.Keyboard > "$t/inuse"; run apply; is "in use as the keyboard" "com.tcl.esticker" "$(off)"
tv $TCL; run apply; : > "$t/off"; run look; grep -q 'com.tcl.bi .*the TV switched it back on' "$t/out"
tv $TCL; run apply home;           is "the stock Home stays without ONCE" "" "$(off)"
tv $TCL tech.kousozo.once.home; run apply home; is "the stock Home comes back when ONCE does not take over" "" "$(off)"
: > "$t/takes"; run apply home;    is "ONCE took over" "com.google.android.tvlauncher" "$(off)"
tv $TCL; echo feature:phone > "$t/feature"; if sh tools/debloat.sh --en -y apply > "$t/out" 2>&1; then echo "::error::ran on a phone"; exit 1; fi; is "a phone is left alone" "" "$(off)"
echo "debloat.sh: $n checks passed"
