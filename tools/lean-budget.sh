#!/bin/sh
# ONCE Lean budget (agents/plans.md §1b, phase B4). Run after `:launcher:assembleDebug`.
# 1. No ads, analytics, tracking or recommendation SDKs in the launcher, not even transitively.
# 2. The launcher APK stays under its size budget (MB), so it installs and starts fast on a 1 GB stick.
set -e
cd "$(dirname "$0")/.."
BUDGET_MB=${LEAN_APK_BUDGET_MB:-70}

deps=""
for cfg in debugRuntimeClasspath releaseRuntimeClasspath; do
  out=$(./gradlew --no-daemon -q -PpublicBuild :launcher:dependencies --configuration "$cfg")
  printf '%s\n' "$out" | grep -q -- '---' || { echo "Lean budget: no dependency tree for $cfg (gradle output changed?)"; exit 1; }
  deps="$deps
$out"
done
# Maven groups/artifacts of ad, analytics, tracking and recommendation SDKs.
banned='play-services-ads|com\.google\.android\.gms:play-services-measurement|play-services-analytics|firebase-analytics|firebase-measurement|firebase-perf|firebase-crashlytics|google-analytics|com\.facebook\.|com\.appsflyer|com\.adjust\.sdk|com\.mixpanel|com\.amplitude|com\.segment\.analytics|io\.branch\.sdk|com\.onesignal|com\.unity3d\.ads|com\.applovin|com\.ironsource|androidx\.recommendation|androidx\.tvprovider'
hits=$(printf '%s\n' "$deps" | grep -Ei "$banned" | sort -u || true)
if [ -n "$hits" ]; then
  echo "Lean budget: banned SDK in the launcher's runtime classpath:"; printf '%s\n' "$hits"
  exit 1
fi
echo "Lean budget: no ads / analytics / recommendation SDKs ✓"

apk=launcher/build/outputs/apk/debug/launcher-debug.apk
[ -f "$apk" ] || { echo "Lean budget: $apk not found (build :launcher:assembleDebug first)"; exit 1; }
bytes=$(wc -c < "$apk" | tr -d ' ')
mb=$(( (bytes + 1048575) / 1048576 ))
echo "Lean budget: launcher-debug.apk = ${mb} MB (budget ${BUDGET_MB} MB)"
[ "$mb" -le "$BUDGET_MB" ] || { echo "Lean budget: APK over budget"; exit 1; }
