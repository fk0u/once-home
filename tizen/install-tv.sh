#!/bin/sh
# Signs ONCE with your Samsung certificate and installs it on a Samsung TV in Developer Mode:
#   tizen/install-tv.sh <TV IP address> <certificate profile>
# Needs Tizen Studio (its "tizen" and "sdb" commands) and a Samsung certificate profile made in its Certificate Manager
# with your own Samsung account and this TV's DUID. See tizen/README.md.
set -e
IP="$1"; PROFILE="$2"
[ -n "$IP" ] && [ -n "$PROFILE" ] || { echo "usage: $0 <TV IP address> <certificate profile>"; exit 1; }
cd "$(dirname "$0")"
PATH="$PATH:$HOME/tizen-studio/tools:$HOME/tizen-studio/tools/ide/bin"
command -v tizen >/dev/null 2>&1 && command -v sdb >/dev/null 2>&1 || { echo "Tizen Studio is not installed (or not in PATH): https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html"; exit 1; }
./package.sh
rm dist/ONCE-Tizen-alpha-unsigned.wgt
tizen package -t wgt -s "$PROFILE" -o dist -- dist/app
sdb connect "$IP"
WGT=$(ls dist/*.wgt | head -1)
tizen install -s "$IP:26101" -n "$(basename "$WGT")" -- dist
tizen run -s "$IP:26101" -p OnceTVid01.ONCE
