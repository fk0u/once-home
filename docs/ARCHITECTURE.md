# Architecture

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u) · **Audience:** contributors

[← Docs](README.md)

**TL;DR:** One Gradle project builds three apps (TV, phone, desktop) on a shared pure-Kotlin `:core` module. `:core`
loads public playlists, merges and ranks channels, tests stream servers and parses the program guide. A small Node
control plane (`server/`) handles device check-ins, push, version policy and the admin API. The website (`website/`)
is a static Next.js export served by nginx.

## Contents

- [System overview](#system-overview)
- [Modules](#modules)
- [Live TV pipeline](#live-tv-pipeline)
- [TV guide (EPG)](#tv-guide-epg)
- [Phone ↔ TV link](#phone--tv-link)
- [Control plane](#control-plane)
- [Desktop IPTV server](#desktop-iptv-server)
- [Internationalization](#internationalization)
- [Build, CI and release](#build-ci-and-release)
- [Constraints](#constraints)

## System overview

```mermaid
flowchart TB
  subgraph Internet
    PL["Public playlists<br/>iptv-org · dhanytv · yositapjani"]
    EPG["Program guides<br/>epg.pw · per-country XMLTV"]
    GH["GitHub Releases<br/>APK · DMG · MSI · DEB · IPK"]
  end
  subgraph Apps
    TV["ONCE Home<br/>launcher/ · Java Views"]
    PH["ONCE phone<br/>companion/ · Compose"]
    DT["ONCE desktop<br/>desktop/ · Compose MP"]
    WO["ONCE webOS<br/>webos/ · JS"]
  end
  CORE[":core · pure Kotlin/JVM"]
  CP["Control plane<br/>server/ · Node 22 + SQLite"]
  WEB["Website + admin<br/>website/ · Next.js static"]

  PL --> CORE
  EPG --> CORE
  CORE --> TV & PH & DT
  PH <-- "LAN :8765 · WebSocket" --> TV
  PH -- "ADB over Wi-Fi (install)" --> TV
  TV & PH & DT -- "heartbeat · push stream · version policy" --> CP
  WEB -- "/api" --> CP
  TV & PH & DT -- "OTA update + SHA-256" --> GH
```

## Modules

| Module | Language / UI | Package | Responsibility |
|---|---|---|---|
| `core/` | Kotlin, pure JVM | `tech.kousozo.tahoetv.core` | Playlists (`Sources`, `M3u`), guide (`Epg`), channel arrangement (`LocalTv`), stream checks (`HlsProbe`, `StreamSelector`, `SourceHealth`), DASH/DRM (`Drm`, `DashToHls`, `CencDecrypt`), recorder (`HlsRecorder`), i18n (`I18n`, `Region`), faiths (`Faith`), version policy (`VersionPolicy`), control-plane client (`ControlPlane`), updates (`Updates`), ADB (`TvAdb`) |
| `launcher/` | Java, Android Views | `tech.kousozo.once.home` (classes in `tv.clean.home`) | TV home screen, Live TV, guide, Control Center, profiles, prayer, phone server. Release: `ONCE-Android-TV.apk` |
| `companion/` | Kotlin, Jetpack Compose | `tech.kousozo.once.mobile` | Phone/tablet live TV, remote, TV installer, inbox. Release: `ONCE-Phone-and-Tablet.apk` (bundles the TV APK) |
| `desktop/` | Kotlin, Compose Multiplatform + JavaFX | n/a | Live TV, DVR, IPTV server, Home TVs remote and mirroring |
| `webos/` | JavaScript | n/a | LG webOS TV app. Release: `ONCE-webOS.ipk` |
| `server/` | Node.js 22, SQLite, no npm dependencies | n/a | Control plane at `once.kousozo.tech/api` |
| `website/` | Next.js (TypeScript), static export | n/a | Landing page, `/watch`, `/play`, `/admin` |
| `data/` | JSON, M3U | n/a | Curated channels, `health/status.json` |
| `tools/` | Python, shell | n/a | `tv.py` (ADB), `disable.sh` (safe debloat), `health_sentinel.py`, `lean-budget.sh`, art scripts |

Logic used by more than one app belongs in `:core`, with tests. `:core` has no Android APIs.

## Live TV pipeline

```mermaid
sequenceDiagram
  participant UI as Live screen
  participant S as Sources
  participant L as LocalTv
  participant H as SourceHealth / StreamSelector
  participant P as Player (ExoPlayer)
  UI->>S: loadChannels(countries, languages)
  S-->>UI: primary country first (fast render)
  S->>L: all channels
  L-->>UI: merged, categorized, "near you" first
  UI->>H: probe all streams (background)
  UI->>P: play(channel)
  P->>H: rankOnOpen(candidates)
  H-->>P: best server first
  P-->>UI: playing · or next backup on failure
```

1. **Load** (`Sources.loadChannels`): public playlists, the user's playlists and local files. The viewer's primary
   country renders first while the others load. Refreshed every 24 hours (`Sources.scheduleDailyRefresh`).
2. **Arrange** (`LocalTv.arrange`): channels with the same name merge into one channel with backups. Each gets a
   category. Channels in the viewer's province sort first.
3. **Check** (`HlsProbe`, `SourceHealth`):
   - Stage 1, liveness: `ENDLIST`/VOD → **REPLAY**; `PROGRAM-DATE-TIME` older than 15 minutes → **STALE**; HTML or
     4xx/5xx → **DEAD**; otherwise **LIVE**.
   - Stage 2, inspection: latency, maximum height, bandwidth, adaptive bitrate.
   - Stage 3, ranking: `StreamSelector.fuzzyScore` gives each server a 0–100 score. `rankOnOpen` benchmarks
     finalists in parallel when a channel opens.
4. **Play:** ExoPlayer (Media3) with FFmpeg fallback decoders on Android; DASH and ClearKey/Widevine/PlayReady via
   `Drm`. macOS plays through a local `HlsProxy`. Windows plays through the IPTV server's `/watch` page in an Edge
   app window.
5. **Recover:** a stream that drops reconnects. One that never starts within 20 seconds, stalls, or turns out to be
   a recording moves to the next backup.

The channel list is cached in memory for 6 hours and shared between the Live screen and the player.

## TV guide (EPG)

- Sources, in priority order: the user's `epg_url`, the guide URL from the last OTT playlist, then
  `Region.guides(country)` for each chosen country.
- `Epg.loadPriority` downloads each guide to a disk cache (`epg-cache/`), parses XMLTV, and keeps only programmes for
  channels in the current list.
- Errors in one guide skip that guide. An `OutOfMemoryError` propagates so the Live screen shows its error message
  instead of freezing (issue #197).

## Phone ↔ TV link

The TV runs a server on **port 8765** (`Companion.java`, NanoHTTPD + WebSocket) and announces itself over mDNS as
`_tahoetv._tcp`.

| Endpoint | Auth | Purpose |
|---|---|---|
| `GET /`, `/manifest.webmanifest` | none | Web remote (PWA) |
| `GET /info` | none | TV identity, for the phone's scanner |
| `POST /pair` | one-time 6-digit code | Returns a token |
| `GET /apps` | token | App list |
| `POST /upload?kind=photo\|wallpaper\|adzan` | token | Upload a file |
| `GET /log` | token | TV diagnostic report |
| `POST /kids_pin` | token | Reset the Kids PIN (`{"pin":"1234"}`) |
| `WS /ws` | token | Keys, text, volume, launch, notifications, music, TV status, and the cursor (`remote.pointer`, see below) |
| `GET /pad` | token | May this phone be a mouse or gamepad now? 403 on the Kids profile. `touch` says whether ONCE's own cursor works (`true`) or would once allowed on the TV (`false`); it is absent before Android 7 |
| `POST /mirror`, then `WS /mirror?id=…` | token | Screen mirroring (beta): agree on a key, then H.264, sound and control messages, all encrypted (`Mirror.kt` in core). Refused through the relay and on the Kids profile |

**The cursor** (beta). `remote.pointer` carries `x`, `y` (960ths of the screen's width), `w` (scroll up is positive), `h` (sideways,
content to the right is positive) and `a`: `tap`, `down`, `up`, `lift` (the fingers that scrolled are gone) or `bye`. The phone sends at most
one a frame and joins what piles up (`TvPointer` in core; the web remote does the same). On the TV, `Pointer.java` draws the dot
in an accessibility overlay and turns the messages into real touches with `dispatchGesture`. Where a page has no list to
scroll, it presses the D-pad instead. It takes messages only from a local socket, never from the tunnel.

To the phones that point, the TV sends `{"t":"typing","field":N}` when a text field gets the focus (`N` differs per field), and 0 once
none has it. The phone then opens its own keyboard. A password never does this, because the socket is not encrypted. The text comes
as `remote.text`, and the key `enter` presses search, next or done.

The link is LAN-only. Install and first setup use ADB over Wi-Fi (`TvAdb`, dadb) instead. So do the phone's gamepad and Android's real
mouse (`TvPad`), which the phone uses while ONCE's own cursor is not allowed.

## Control plane

`server/` is a single Node 22 process with SQLite and no npm dependencies. It listens on `127.0.0.1:3140` behind
nginx. Main jobs:

- **Check-ins:** `POST /api/devices/heartbeat` stores anonymous device facts and returns update policy, channel
  overrides and pending notifications.
- **Push:** `GET /api/push/stream` (Server-Sent Events). Stream duration feeds the daily active-time totals.
- **Version policy:** `GET /api/public/version-policy`. The TV app shows a locked update screen when it is below `min`
  or in `blocked`. Phone, desktop and webOS don't enforce it yet; webOS doesn't talk to the control plane at all.
- **Admin API:** `/api/admin/*`, cookie session, rate-limited login, audit log.
- **Tunnel and Arcade:** relays for remote access and the phone-as-controller games.

The full endpoint list is in [ADMIN.md](ADMIN.md#control-plane-api).

## Desktop IPTV server

`IptvServer.kt`, port **8088**:

| Path | Purpose |
|---|---|
| `/` | Dashboard and web player |
| `/playlist.m3u` (`?live=1` = live only) | Master playlist for VLC, Kodi, TiviMate |
| `/epg.xml` | Program guide (6-hour cache) |
| `/live/<id>.m3u8`, `/live/<id>.mpd`, `/segment` | Relay with the headers each source needs (signed URLs) |
| `/watch`, `/api/watch` | Windows player window (same-origin, this computer only) |
| `/api/status`, `/api/channels`, `/api/health` | Server status, channels, source health |
| `/api/recordings`, `/recordings/<id>` | Recordings (schedule/delete only from this computer) |

## Internationalization

- Languages: `en`, `id`, `zh` (built into `I18n.kt`) and `ar`, `hi`, `ko`, `ja`, `ru`, `es` (JSON in
  `core/src/main/resources/i18n/`). `Region.LANGUAGES` is the source of truth.
- Missing keys fall back to English. `I18nTest` checks every language file.
- The website has its own table in `website/src/lib/i18n.ts`.
- How to add a language: [TRANSLATING.md](TRANSLATING.md).

## Build, CI and release

| Item | Value |
|---|---|
| JDK / Android SDK | 17 / compileSdk 36, targetSdk 34, minSdk 26 |
| Version | `tahoe.version` and `tahoe.versionCode` in `gradle.properties` |
| Node | 22 (server, website) |

GitHub Actions workflows:

| Workflow | Trigger | What it does |
|---|---|---|
| [`pr.yml`](../.github/workflows/pr.yml) | Pull request | webOS tests and package, website build, server tests, `:core:test :desktop:test`, Android build and lint, lean budget, fresh-install smoke test on an emulator |
| [`desktop.yml`](../.github/workflows/desktop.yml) | `v*` tag or manual | Builds DMGs, MSI, DEB, APKs and IPK; attaches them to the release |
| [`website.yml`](../.github/workflows/website.yml) | Push to `main` touching `website/` or `docs/screenshots/`, or manual | Builds the site; deploys over SSH when `DEPLOY_*` secrets exist |
| [`channel-sentinel.yml`](../.github/workflows/channel-sentinel.yml) | Cron every 15 min (one check per half hour) | Checks channels and servers, commits `data/health/status.json` |
| [`selftest.yml`](../.github/workflows/selftest.yml) | Manual, or push to a `windows-*` branch | Runs the packaged desktop app's `--selftest` on Windows and macOS |

Releases follow [runbooks/RELEASE.md](runbooks/RELEASE.md). APKs share one signing key so OTA updates install in place.

## Constraints

- **1 GB RAM target.** The launcher uses Android Views, not Compose. No real-time blur, no heavy polling. Measure
  before adding a dependency. `tools/lean-budget.sh` fails CI if an ads/analytics SDK appears or the APK grows too much.
- **minSdk 26.** Guard newer APIs with a version check.
- **No hosted streams.** ONCE never serves video it doesn't relay for the user's own device. See [SOURCES.md](SOURCES.md).
- **Privacy.** Never log tokens, keys or personal data. URLs in logs go through `DiagLog.redact`.

Design decisions and their reasons are recorded in [adr/](adr/).
