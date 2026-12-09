# ONCE+ Hospitality

[← Docs](README.md)

**TL;DR:** `./gradlew :launcher:assembleHospitality` builds **ONCE+**, a room-oriented home screen for hotels and guest
houses (`tech.kousozo.once.hospitality`). Games (Karkade) and OnMusic are separate apps: their tiles are dimmed until
installed, and pressing one downloads and installs it. Provision the TV as **device owner** for fully silent installs
and a locked default launcher.

## What's in the variant

| Piece | Where |
|---|---|
| Build type `hospitality` (initWith release, own applicationId) | `launcher/build.gradle` |
| Guest home screen: greeting + room, hotel, Wi-Fi, clock; tiles LIVE TV · GAMES · OnMusic · Aplikasi · Pengaturan | `launcher/src/hospitality/java/tv/clean/home/GuestHome.java` |
| Download + PackageInstaller session install | `AppInstaller.java` |
| Device-owner receiver | `HotelAdmin.java`, `res/xml/hotel_admin.xml` |
| Staff room setup over adb | `RoomConfig.java` |
| Manifest: `GuestHome` takes HOME/LAUNCHER; the normal ONCE `Home` loses them (still opens from "Aplikasi") | `launcher/src/hospitality/AndroidManifest.xml` |

Hospital mode is not built yet.

## APK URLs (control plane)

The launcher reads `GET /api/public/hospitality-apps` (cached on the TV, refreshed at start):

```json
{ "karkade": { "url": "https://…/Karkade.apk", "sha256": "" }, "onmusic": { "url": "https://…/OnMusic.apk", "sha256": "" } }
```

Set them with the admin API (`PUT /api/admin/config`, https only; `sha256` optional, 64 hex chars, verified after download):

```bash
curl -X PUT https://once.kousozo.tech/api/admin/config -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"hospitality_apps":{"onmusic":{"url":"https://github.com/fk0u/mochy-tv-lite/releases/download/vX/OnMusic.apk"}}}'
```

Built-in fallbacks: Karkade = latest `fk0u/tahoe-arcade` release (`TahoeArcade-Android-TV.apk`); OnMusic = the
`-Ponmusic.apkUrl=…` Gradle property (empty by default: `fk0u/mochy-tv-lite` has no release yet). Karkade is
recognised under `tech.kousozo.once.arcade` and the older `tech.kousozo.tahoe.arcade`; OnMusic is
`com.mochyy.mochymusic.tv`.

## Install behaviour

| Device state | What the guest sees |
|---|---|
| **Device owner** (recommended for hotels) | Nothing: install is silent, tile lights up. |
| Normal install, "unknown apps" allowed | Android's one-screen install confirmation. |
| Normal install, not allowed yet | ONCE+ opens the "install unknown apps" switch first. |

Android TV 9 without root cannot skip the confirmation unless the app is device owner (or a system app).

## Default launcher

- The banner "Jadikan ONCE+ layar utama" opens the Home role dialog (Android 10+), the Home settings page, or the
  system chooser, whichever the TV has.
- Stock launchers (e.g. `com.google.android.tvlauncher`) are system apps with a higher priority and often win anyway.
  Device owner fixes this: ONCE+ calls `addPersistentPreferredActivity` for HOME on start. Without device owner,
  disable the stock launcher: `adb shell pm disable-user --user 0 com.google.android.tvlauncher` (re-enable with
  `pm enable`).

## Hotel provisioning (per TV, over adb)

Device owner can only be set on a TV with **no Google account** signed in (factory reset, skip sign-in).

```bash
adb install ONCE-Hospitality.apk
adb shell dpm set-device-owner tech.kousozo.once.hospitality/tv.clean.home.HotelAdmin
adb shell am broadcast -n tech.kousozo.once.hospitality/tv.clean.home.RoomConfig \
  --es room 101 --es hotel "Hotel Kenanga" --es wifi "Kenanga-Guest / sandi"
adb shell input keyevent KEYCODE_HOME
```

Remove device owner (before uninstalling): `adb shell dpm remove-active-admin tech.kousozo.once.hospitality/tv.clean.home.HotelAdmin`
(works on debuggable builds; on release builds factory-reset the TV).

## Tested

Android TV 9 emulator (x86): HOME → ONCE+ once device owner (or stock launcher disabled); pressing GAMES downloaded
the Karkade APK and committed a silent session with no prompt. The emulator then refused it only because the Karkade
APK has no x86 native code; the Mi TV Stick is ARM. Not yet tried on the Mi TV Stick itself.
