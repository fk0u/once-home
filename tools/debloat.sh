#!/bin/sh
# Makes room on a TV, safely: switches off what debloat-list.txt names and nothing else. No root, only adb.
#
#   tools/debloat.sh                      look: what of the list is on this TV. Changes nothing
#   tools/debloat.sh apply                switch off the "safe" ones (or: apply safe optional home, apply <package>…)
#   tools/debloat.sh restore              switch everything back on that this script switched off (or: restore <package>…)
#   tools/debloat.sh trim                 empty the apps' caches; logins and settings stay
#
#   -s <tv>   which TV, as in `adb devices`      -y   do not ask first      --en   English
#
# Nothing is removed: a package is disabled for the user (pm disable-user), its data stays, and a factory reset brings
# it back too. Each one is written to backup/debloat-<tv>.txt first, so restore knows what to undo.
cd "$(dirname "$0")/.." || exit 1
LIST=${ONCE_DEBLOAT_LIST:-debloat-list.txt}; ONCE=tech.kousozo.once.home
TV=; YES=; EN=; DO=; WHAT=
while [ $# -gt 0 ]; do case "$1" in
  -s) TV=$2; shift;; -y) YES=1;; --en) EN=1;; -h|--help) sed -n '2,14s/^# \{0,1\}//p' "$0"; exit;;
  look|apply|restore|trim) [ -z "$DO" ] && DO=$1 || WHAT="$WHAT $1";;
  -*) echo "? $1"; exit 2;; *) WHAT="$WHAT $1";;
esac; shift; done
[ -n "$DO" ] || DO=look
if [ -n "$WHAT" ] && { [ "$DO" = look ] || [ "$DO" = trim ]; }; then echo "?$WHAT"; exit 2; fi
say() { [ -n "$EN" ] && echo "$2" || echo "$1"; }
die() { say "$1" "$2" >&2; exit 1; }
tv() { adb -s "$TV" shell "$@" </dev/null 2>/dev/null | tr -d '\r'; }
ask() { [ -n "$YES" ] && return; [ -n "$EN" ] && printf '%s [y/N] ' "$2" || printf '%s [y/T] ' "$1"; read -r a || a=; case "$a" in y|Y|ya|Ya|yes) ;; *) die "Dibatalkan, tidak ada yang berubah." "Cancelled, nothing changed.";; esac; }

command -v adb >/dev/null || die "adb belum terpasang." "adb is not installed."
if [ -z "$TV" ]; then
  TV=$(adb devices | awk 'NR > 1 && $2 == "device" {print $1}')
  case $(echo "$TV" | grep -c .) in
    0) die "Tidak ada TV yang tersambung. Coba: adb connect <IP TV>:5555" "No TV is connected. Try: adb connect <TV's IP>:5555";;
    1) ;; *) die "Ada lebih dari satu perangkat. Pilih dengan -s: $(echo $TV)" "More than one device. Pick one with -s: $(echo $TV)";;
  esac
fi
ID=$(tv getprop ro.serialno | tr -cd 'A-Za-z0-9._-'); [ -n "$ID" ] || die "$TV tidak menjawab." "$TV does not answer."
tv "pm list features" | grep -q 'android.software.leanback\|hardware.type.television' || die "$TV bukan TV; skrip ini cuma untuk TV." "$TV is not a TV; this script is for TVs only."
LOG=backup/debloat-$ID.txt

row() { awk -F ' *[|] *' -v p="$1" -v n="$2" '$1 == p {print $n; exit}' "$LIST"; }          # one field of a package's line
listed() { awk -F ' *[|] *' -v l="$1" '!/^#/ && NF > 2 && (l == "" || $2 == l) {print $1}' "$LIST"; }
there() { tv "pm list packages $2 $1" | grep -qxF "package:$1"; }                              # there <package> [-e|-d]
home() { tv "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME" | tail -1 | cut -d/ -f1; }
room() { tv "df -k /data; cat /proc/meminfo" | awk -v en="$EN" '$NF == "/data" {d = $(NF - 2)} $1 == "MemAvailable:" {m = $2} END {printf (en ? "Free: %d MB of memory, %d MB of storage\n" : "Lega: RAM %d MB, penyimpanan %d MB\n"), m / 1024, d / 1024}'; }

# Never, whatever the list says: without these a TV does not start, cannot be controlled, or loses its inputs or updates.
kept() {
  case "$1" in
    android|$ONCE|com.android.systemui*|*.settings|com.android.shell|com.android.phone|com.android.providers.*|com.android.bluetooth*|\
    com.android.location.fused|com.android.keychain|com.android.certinstaller|com.android.inputdevices|com.android.tv|*tvinput*|*.tv.input*|\
    *permissioncontroller*|*packageinstaller*|*.ext.services|*.ext.shared|*modulemetadata*|*networkstack*|*captiveportal*|*webview*|*trichrome*|\
    com.google.android.overlay.*|com.android.vending|com.google.android.gms*|com.google.android.gsf*|*inputmethod*|*.tv.remote.service|\
    *setupwraith*|*talkback*|*.tts|*mediashell*|com.mediatek.*|com.droidlogic.*|com.amlogic.*|com.realtek.*|*rcu*|*autopair*|\
    *factory*|com.tcl.tv|com.tcl.suspension|com.tcl.keyhelp|com.tcl.system.server|com.tcl.ttvs|com.tcl.initsetup|\
    com.xiaomi.android.tvsetup.partnercustomizer|com.cltv.mal) return 0;;
  esac
  # in use as the keyboard or as an accessibility service on this very TV
  echo "$INUSE" | tr ':' '\n' | cut -d/ -f1 | grep -qxF "$1"
}

look() {
  say "$(tv getprop ro.product.model), Android $(tv getprop ro.build.version.release)" "$(tv getprop ro.product.model), Android $(tv getprop ro.build.version.release)"; room
  RUN=$(tv "ps -A -o NAME 2>/dev/null || ps"); ON=$(tv "pm list packages -e"); OFF=$(tv "pm list packages -d"); none=1
  for l in safe optional home; do
    case $l in
      safe) h='\nAman dimatikan (apply):'; e='\nSafe to switch off (apply):';;
      optional) h='\nOpsional, kamu kehilangan aplikasinya (apply optional):'; e='\nOptional, you lose the app (apply optional):';;
      home) h='\nBeranda bawaan, cuma kalau ONCE jadi Beranda (apply home):'; e="\nThe stock Home, only when ONCE is your Home (apply home):";;
    esac
    first=1
    for p in $(listed $l); do
      if echo "$ON" | grep -qxF "package:$p"; then
        if grep -qxF "$p" "$LOG" 2>/dev/null; then s=$(say 'dinyalakan lagi oleh TV' 'the TV switched it back on')
        else s=$(echo "$RUN" | grep -qxF "$p" && say 'nyala, sedang berjalan' 'on, running now' || say 'nyala' 'on'); fi
      elif echo "$OFF" | grep -qxF "package:$p"; then s=$(say 'sudah mati' 'already off'); else continue; fi
      [ -n "$first" ] && { [ -n "$EN" ] && printf "$e\n" || printf "$h\n"; first=; none=; }
      printf '  %-40s %s (%s)\n' "$p" "$(row "$p" $([ -n "$EN" ] && echo 4 || echo 3))" "$s"
    done
  done
  [ -z "$none" ] || say "Tidak ada paket di daftar yang terpasang di TV ini." "None of the packages on the list are on this TV."
  echo; say "Belum ada yang diubah. Paket di luar daftar ini tidak disentuh." "Nothing has been changed. Packages that are not on this list are left alone."
}

forget() { [ ! -f "$LOG" ] || { grep -vxF "$1" "$LOG" > "$LOG.new"; mv "$LOG.new" "$LOG"; }; } # off the log

off() { # off <package>
  l=$(row "$1" 2)
  [ -n "$l" ] || { say "  $1: tidak ada di daftar, dilewati" "  $1: not on the list, skipped"; return; }
  kept "$1" && { say "  $1: dibutuhkan TV, tidak dimatikan" "  $1: the TV needs it, left on"; return; }
  there "$1" -e || return 0
  if [ "$l" = home ]; then there "$ONCE" -e || { say "  $1: ONCE belum terpasang, Beranda bawaan dibiarkan" "  $1: ONCE is not installed, the stock Home stays"; return; }
  elif [ "$(home)" = "$1" ]; then say "  $1: ini Beranda yang sedang dipakai, dilewati" "  $1: this is the Home in use, skipped"; return; fi
  mkdir -p backup; grep -qxF "$1" "$LOG" 2>/dev/null || echo "$1" >> "$LOG"
  tv "pm disable-user --user 0 $1" >/dev/null
  there "$1" -d || { there "$1" -e && forget "$1" # still on for certain: nothing to undo
    say "  $1: TV ini menolak" "  $1: this TV refuses"; return; }
  if [ "$l" = home ]; then sleep 1; if [ "$(home)" != "$ONCE" ]; then on "$1" >/dev/null; say "  $1: ONCE tidak mengambil alih, dinyalakan lagi" "  $1: ONCE did not take over, switched back on"; return; fi; fi
  say "  $1: mati" "  $1: off"
}

on() { # on <package>: also taken off the log
  tv "pm enable $1" >/dev/null
  if there "$1" -e; then say "  $1: nyala lagi" "  $1: on again"; forget "$1"
  else say "  $1: tidak bisa dinyalakan" "  $1: could not be switched on"; fi
}

case "$DO" in
  look) look;;
  apply)
    INUSE=$(tv "settings get secure enabled_input_methods; settings get secure default_input_method; settings get secure enabled_accessibility_services")
    P=; for w in ${WHAT:-safe}; do case "$w" in safe|optional|home) P="$P $(listed "$w")";; *) P="$P $w";; esac; done
    say "Akan dimatikan di $TV, kalau terpasang:" "To be switched off on $TV, where present:"; for p in $P; do echo "  $p"; done
    ask "Lanjut?" "Go on?"; room; for p in $P; do off "$p"; done; room
    say "Tunggu 2 menit sebelum TV dimatikan: ada TV yang baru menyimpannya setelah itu." "Wait 2 minutes before you turn the TV off: some TVs save this only then."
    say "Balikkan kapan saja: tools/debloat.sh restore" "Undo at any time: tools/debloat.sh restore";;
  restore)
    P=$WHAT; [ -n "$P" ] || P=$(cat "$LOG" 2>/dev/null)
    [ -n "$P" ] || die "Tidak ada catatan paket yang dimatikan skrip ini di TV itu." "Nothing on record that this script switched off on that TV."
    for p in $P; do on "$p"; done;;
  trim) room; tv "pm trim-caches 999G" >/dev/null; room;;
esac
