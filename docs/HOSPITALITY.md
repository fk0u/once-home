# ONCE+ Hospitality

[← Docs](README.md)

**TL;DR:** ONCE+ Hospitality is the Enterprise plan for hotels and guest houses. `./gradlew :launcher:assembleHospitality`
builds **ONCE+** (`tech.kousozo.once.hospitality`), the room's home screen: the hotel's branding, a personal greeting,
Channel 0 (the hotel's own channel), Live TV, Video on demand, Games, Music, Info & Promo, Facilities, Menu & ordering
and Call for help. The owner runs the **Command Center** (`/admin/hospitality`); each hotel gets its own **dashboard
link** (`/hospitality/dashboard?t=…`) to edit content, set guest names per room and handle orders and help calls live.

## How the pieces fit

```mermaid
flowchart LR
  O["Owner · /admin/hospitality<br/>admin cookie"] -- "create client · rotate tokens" --> CP
  H["Hotel staff · /hospitality/dashboard?t=hm_…<br/>X-Hotel-Token"] -- "branding · Channel 0 · VOD · promo<br/>facilities · menu · guests · requests" --> CP
  TV["ONCE+ TV in room 1204<br/>X-Hotel-Token: ht_…"] -- "GET bundle (every 5 min)<br/>POST order / help" --> CP
  CP["Control plane<br/>server/src/hospitality.mjs · SQLite"]
```

| Token | Who | Can |
|---|---|---|
| `hm_…` manage | hotel management (dashboard link) | edit the hotel's content and rooms, update requests |
| `ht_…` TV | every TV of that hotel | read its room bundle, send orders and help calls |

Both are random, shown once by the Command Center, stored only as SHA-256, and can be rotated (the old one stops
working at once). A TV token cannot open the dashboard and the other way round. Order prices always come from the
hotel's menu on the server, never from the TV.

## Guest features (TV)

| Feature | Where it comes from |
|---|---|
| Personal greeting ("Selamat datang, Bapak Andi Pratama"), room, check-out, Wi-Fi | Dashboard → Kamar & tamu, Branding |
| Branding: hotel name, subtitle, logo, accent colour | Dashboard → Branding |
| **Channel 0**: looped playlist of videos, images and streams (key `0` or the home card) | Dashboard → Channel 0 |
| LIVE TV | the regular ONCE live TV |
| VIDEO (on demand) | Dashboard → Video |
| INFO & PROMO, FASILITAS (with "Reservasi" for bookable ones) | Dashboard → Info & promo, Fasilitas |
| MENU & PESAN: cart, billed to the room | Dashboard → Menu; orders appear under Ringkasan |
| BANTUAN: reception, housekeeping, technician, transport + **emergency**; shows status and staff name | Dashboard → Bantuan; handled under Ringkasan |
| GAMES (Karkade), MUSIC (OnMusic): install on tap | see below |

The remote's TV button is taken by the system on Android TV, so Channel 0 is on `0` and on the home card.

## What's in the variant

| Piece | Where |
|---|---|
| Build type `hospitality` (initWith release, own applicationId) | `launcher/build.gradle` |
| Guest home screen | `launcher/src/hospitality/java/tv/clean/home/GuestHome.java` |
| Room bundle, orders, help calls (control-plane client) | `Hosp.java` |
| Info & Promo, Facilities, Menu & order, Help, Video screens | `HospScreen.java` |
| Channel 0 / VOD player (ExoPlayer, no extra UI library) | `HospPlayer.java` |
| Control plane: clients, tokens, rooms, content, requests | `server/src/hospitality.mjs` (+ `server/test/hospitality.test.mjs`) |
| Owner Command Center · hotel dashboard | `website/src/app/(site)/admin/hospitality/` · `website/src/app/(site)/hospitality/dashboard/` |
| Download + PackageInstaller session install | `AppInstaller.java` |
| Device-owner receiver | `HotelAdmin.java`, `res/xml/hotel_admin.xml` |
| Staff room setup over adb (TV token, room, server) | `RoomConfig.java` |
| Manifest: `GuestHome` takes HOME/LAUNCHER; the normal ONCE `Home` loses them (still opens from "Aplikasi") | `launcher/src/hospitality/AndroidManifest.xml` |

Hospital mode is not built yet.

## APK URLs (control plane)

TVs install these silently when ONCE+ is device owner, so the TV refuses any APK without a SHA-256, any non-https
URL, and any file whose package is not the expected app (checked before the install session is committed). An empty pair means "use the built-in default"; a pair saved before
checksums were required is served as empty until it is re-entered with its SHA-256. Downloads never drop from https
to http on a redirect.

The launcher reads `GET /api/public/hospitality-apps` (cached on the TV, refreshed at start):

```json
{ "karkade": { "url": "https://github.com/fk0u/tahoe-arcade/releases/download/v2.0.0/TahoeArcade-Android-TV.apk", "sha256": "9352909a228bef5ef136b324bdcc5f7904ee5e91d3a1234a08d748ef830787a3" }, "onmusic": { "url": "https://github.com/fk0u/mochy-tv-lite/releases/download/tv-v1.0.0/Music-Android-TV.apk", "sha256": "e53b910ad21e03457cc9399ce43e6465daf617c6ec2f6c7b9385d69c0e018ea1" } }
```

Set them with the admin API (`PUT /api/admin/config`, https only; `sha256` **required** with every URL, 64 hex chars; a new URL never keeps the old hash):

```bash
curl -X PUT https://once.kousozo.tech/api/admin/config -H "Authorization: Bearer $TOKEN" -H "Content-Type: application/json" \
  -d '{"hospitality_apps":{"onmusic":{"url":"https://github.com/fk0u/mochy-tv-lite/releases/download/vX/OnMusic.apk","sha256":"<64 hex>"}}}'
```

Built-in fallbacks: Karkade = `fk0u/tahoe-arcade` **v2.0.0** `TahoeArcade-Android-TV.apk`, pinned with its SHA-256
(bump both in `launcher/build.gradle` for a new release); OnMusic = the `-Ponmusic.apkUrl=…` and `-Ponmusic.apkSha256=…`
Gradle properties (default: the `tv-v1.0.0` release of `fk0u/mochy-tv-lite`, `Music-Android-TV.apk`, SHA-256 `e53b910ad21e03457cc9399ce43e6465daf617c6ec2f6c7b9385d69c0e018ea1`). Karkade is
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
  --es token "ht_…(TV token from the Command Center)" --es room 101
# optional, for a self-hosted control plane (https only; http:// is ignored): --es server https://hotel-cp.example
adb shell input keyevent KEYCODE_HOME
```

Remove device owner (before uninstalling): `adb shell dpm remove-active-admin tech.kousozo.once.hospitality/tv.clean.home.HotelAdmin`
(works on debuggable builds; on release builds factory-reset the TV).

## Staff alerts (dashboard)

The dashboard keeps one live connection (`GET /api/hospitality/manage/events`, manage token in `X-Hotel-Token`). A new
order or help call appears the moment the TV sends it; status changes made on one staff screen show on all others.
Press **Aktifkan suara & notifikasi** once per browser (it is remembered; allow notifications when the browser asks,
and after a reload click anywhere once so the browser lets the sound play): new requests then chime, and an emergency rings every 4 s
until someone presses **Kerjakan**. With the tab in the background, the browser shows a notification and the tab title
counts waiting requests, e.g. `(2) 🚨`. If the connection drops, the list still refreshes every 15 s.

## Onboarding a new hotel

1. Owner: `/admin/hospitality` → **+ Buat klien**. Copy the dashboard link and the TV token (shown once).
2. Hotel: open the dashboard link, fill in Branding, Channel 0, Menu, Fasilitas, Info & promo, Video.
3. Per TV: the provisioning steps below with the TV token and its room number.
4. At check-in the front desk enters the guest's title and name under **Kamar & tamu**; at check-out, **Check-out**
   clears it. The TV shows changes instantly: it keeps one event stream open (`GET /api/hospitality/tv/events`) and reloads its room data when the hotel saves content, edits that room's guest or updates one of its requests. A 15-minute poll is the fallback. Behind nginx, keep buffering off for that path (the server sends `X-Accel-Buffering: no`).

## Tested

Phase 2, end to end against a local control plane on the Android TV 9 emulator: the dashboard set branding, a
guest for room 1204 and content; the TV showed "Selamat datang, Bapak Andi Pratama" with check-out and Wi-Fi; a menu
order (Rp 181.000) and a housekeeping call appeared in the dashboard; marking the call "Dikerjakan · Dewi" showed on
the TV; a greeting change saved in the dashboard reached the TV's bundle; Channel 0 played its video; the Command
Center listed the client with its online TV and open requests. Server tests: 26/26.

Phase 1, Android TV 9 emulator (x86): HOME → ONCE+ once device owner (or stock launcher disabled); pressing GAMES downloaded
the Karkade APK and committed a silent session with no prompt. The emulator then refused it only because the Karkade
APK has no x86 native code; the Mi TV Stick is ARM. Not yet tried on the Mi TV Stick itself.
