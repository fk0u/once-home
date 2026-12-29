#!/bin/sh
# store-check.sh <apk>: what an app store refuses must not be in the store build of the phone app (-PstoreBuild).
set -eu
apk="$1"
sdk="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
tools=$(ls -d "$sdk"/build-tools/* | sort -V | tail -1)
list=$("$tools/aapt2" dump badging "$apk")
bad=0
say() { echo "store-check: $1"; bad=1; }
echo "$list" | grep -q "name='tech.kousozo.once.mobile" || say "wrong package"
echo "$list" | grep -q "REQUEST_INSTALL_PACKAGES" && say "asks to install packages"
echo "$list" | grep -q "application-debuggable" && [ "${ALLOW_DEBUG:-}" != 1 ] && say "is a debug build"
unzip -Z1 "$apk" | grep -Eq '\.apk$' && say "carries another APK inside"
[ "$bad" = 0 ] || exit 1
echo "$list" | sed -n "s/^package: //p;s/^targetSdkVersion/target/p"
echo "store-check: OK, $(wc -c < "$apk" | tr -d ' ') bytes"
