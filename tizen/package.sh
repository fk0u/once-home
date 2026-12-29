#!/bin/sh
# Builds tizen/dist/app (the webOS app plus tizen/app) and tizen/dist/ONCE-Tizen-alpha-unsigned.wgt, version from
# gradle.properties. A TV only installs a signed package: tizen/install-tv.sh signs it with your own Samsung certificate.
set -e
cd "$(dirname "$0")"
VERSION=$(sed -n 's/^tahoe.version=//p' ../gradle.properties)
node --test test/*.test.js
rm -rf dist
mkdir -p dist
cp -R ../webos/app dist/app
rm dist/app/icon.png dist/app/largeIcon.png
cp app/config.xml app/tizen.js app/icon.png dist/app/
echo "{\"version\":\"$VERSION\"}" > dist/app/appinfo.json # the app reads its version here
sed -i.bak "s/version=\"0\.0\.0\"/version=\"${VERSION%%-*}\"/" dist/app/config.xml
# Samsung's own API and tizen.js come before the starter, so the app finds window.TahoeTV from its first line
sed -i.bak 's#<script src="boot.js"></script>#<script src="$WEBAPIS/webapis/webapis.js"></script>\
<script src="tizen.js"></script>\
<script src="boot.js"></script>#' dist/app/index.html
rm dist/app/*.bak
grep -q 'tizen.js' dist/app/index.html && grep -q "version=\"${VERSION%%-*}\"" dist/app/config.xml
(cd dist/app && zip -q -r -X ../ONCE-Tizen-alpha-unsigned.wgt .)
echo "tizen/dist/ONCE-Tizen-alpha-unsigned.wgt (${VERSION%%-*})"
