<p align="right"><b>English</b> · <a href="README.id.md">Bahasa Indonesia</a> · <a href="README.zh.md">中文</a></p>

<p align="center"><img src="docs/readme/hero.svg" alt="ONCE on a TV and a phone" width="100%"></p>

<h1 align="center">ONCE: One Calm Experience</h1>

<p align="center">
  <b>A calm home screen and free live TV for the whole family.</b><br>
  Open source. No ads, no account, no root. Runs well on a 1 GB Android TV stick.
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/fk0u/once-home?label=release&color=00B8D9"></a>
  <a href="https://github.com/fk0u/once-home/actions/workflows/pr.yml"><img alt="PR checks" src="https://img.shields.io/github/actions/workflow/status/fk0u/once-home/pr.yml?label=checks"></a>
  <a href="https://github.com/fk0u/once-home/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/fk0u/once-home/total?label=downloads&color=3DDC84"></a>
  <a href="https://github.com/fk0u/once-home/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/fk0u/once-home?style=flat&color=F5B301"></a>
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-blue"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8%2B-3DDC84?logo=android&logoColor=white">
  <img alt="9 languages" src="https://img.shields.io/badge/languages-9-9B5DE5">
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><b>Download</b></a> ·
  <a href="https://once.kousozo.tech">Website</a> ·
  <a href="https://once.kousozo.tech/watch">Watch in your browser</a> ·
  <a href="docs/README.md">Documentation</a> ·
  <a href="CONTRIBUTING.md">Contribute</a>
</p>

---

## Contents

- [Why ONCE](#why-once)
- [Features](#features)
- [Screenshots](#screenshots)
- [Install](#install)
- [Quick start](#quick-start)
- [How it works](#how-it-works)
- [Build from source](#build-from-source)
- [Documentation](#documentation)
- [Privacy](#privacy)
- [Limitations](#limitations)
- [Contributing](#contributing)
- [License and credits](#license-and-credits)

## Why ONCE

Stock TV launchers are full of ads and hard for older family members to use. ONCE replaces the home screen with a
calm one, and makes live TV behave like a normal TV: ▲ ▼ changes the channel, and the screen shows what is on now.

ONCE is built and tested on a **Xiaomi Mi TV Stick (Android 9, 1 GB RAM)**, so it runs on modest hardware.

## Features

| | |
|---|---|
| 🏠 **TV home screen** | Glass-style tiles, a dock, Launchpad and Control Center. Three looks: Modern, Compact and Classic. |
| 📺 **Free live TV** | Public channels from many countries, a program guide, and a stream picker that tests every server and plays the best one first. Supports HLS, DASH and DRM (ClearKey, Widevine, PlayReady). |
| 👨‍👩‍👧 **Family profiles** | Me, Guest and a PIN-locked Kids profile with allowed apps and channels. |
| 🕌 **Worship reminders** | Daily prayer times for Islam. Daily prayer plus Sunday service/Mass for Christian and Catholic households. Daily worship reminders for Buddhist and Hindu households. Or none. |
| 📱 **Phone as remote** | Full remote, typing on the TV, live TV on the phone, and installing ONCE on the TV over Wi-Fi without a computer. |
| 🖥️ **Desktop apps** | Live TV, recording (DVR), a home IPTV server for VLC, Kodi or TiviMate, and TV remote with mirroring. |
| 🌐 **In the browser** | [once.kousozo.tech/watch](https://once.kousozo.tech/watch) plays open HLS channels with nothing to install. |
| 🌍 **9 languages** | English, Bahasa Indonesia, 中文, العربية, हिन्दी, 한국어, 日本語, Русский, Español. |
| 🛡️ **Safe updates** | Release APKs ship with SHA-256 checksums. The admin can block old versions, and the TV then shows an update screen. |

## Screenshots

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/tv/01-home.jpg" alt="ONCE Home on a Mi TV Stick"><br><sub>TV home screen · Mi TV Stick · v4.0.1</sub></td>
    <td width="50%"><img src="docs/screenshots/web/home.jpg" alt="once.kousozo.tech landing page"><br><sub>Website · once.kousozo.tech</sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/web/watch.jpg" alt="Live TV in the browser"><br><sub>Browser player · /watch</sub></td>
    <td><img src="docs/screenshots/mobile-v4/01-beranda.jpg" alt="ONCE phone app"><br><sub>Phone app</sub></td>
  </tr>
</table>

More in [`docs/screenshots/`](docs/screenshots/README.md).

## Install

Pick the row that matches your device. Every file comes from the
[latest release](https://github.com/fk0u/once-home/releases/latest).

| Device | File | Next step |
|---|---|---|
| **Android TV or TV box** (recommended path) | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) on an Android phone | Open **ONCE** → **Install** → pick your TV. ONCE Home installs itself. [Steps](docs/INSTALL.md#install-from-your-phone) |
| **Android TV**, with a computer | [`ONCE-Android-TV.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Android-TV.apk) | `adb install ONCE-Android-TV.apk` ([steps](docs/INSTALL.md#install-from-a-computer)) |
| **Android phone or tablet** | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) | Install and open |
| **Mac** (Apple Silicon / Intel) | [`ONCE-macos-arm64.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-arm64.dmg) · [`ONCE-macos-intel.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-intel.dmg) | First launch: right-click → **Open** |
| **Windows 10/11** | [`ONCE-windows.msi`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-windows.msi) | Run the installer |
| **Debian / Ubuntu** (amd64) | [`ONCE-linux-amd64.deb`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-linux-amd64.deb) | `sudo apt install ./ONCE-linux-amd64.deb` |
| **LG webOS TV** | [`ONCE-webOS.ipk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-webOS.ipk) | Developer Mode install ([webos/](webos/README.md)) |
| **Any browser** | none | Open [once.kousozo.tech/watch](https://once.kousozo.tech/watch) |

Check an APK against the release checksums:

```bash
FILE=ONCE-Phone-and-Tablet.apk   # the APK you want
curl -LO https://github.com/fk0u/once-home/releases/latest/download/$FILE
curl -LO https://github.com/fk0u/once-home/releases/latest/download/SHA256SUMS
shasum -a 256 -c SHA256SUMS --ignore-missing
```

`SHA256SUMS` covers the APKs. The webOS package has its own `ONCE-webOS.ipk.sha256`.

## Quick start

After ONCE Home is installed on the TV:

1. Choose your language, country and city in the first-run setup.
2. Press **OK** on **Live TV** to start watching. ▲ ▼ changes the channel.
3. Press **Menu** for Control Center: Wi-Fi, volume, sleep timer, prayer times, the TV guide and settings.
4. Open Control Center → **Phone** and scan the QR code to pair your phone as a remote.

To see what the ONCE service tells apps right now, run this from any terminal. It needs no login:

```bash
curl -s https://once.kousozo.tech/api/public/version-policy
```

The [user guide](docs/USER-GUIDE.md) covers every screen and remote key.

## How it works

```mermaid
flowchart LR
  Sources["Public playlists and guides<br/>(iptv-org, dhanytv, epg.pw …)"] --> Core[":core (Kotlin)<br/>playlists · guide · stream picker · DRM"]
  Core --> TV["TV launcher<br/>launcher/ (Java)"]
  Core --> Phone["Phone app<br/>companion/ (Compose)"]
  Core --> Desktop["Desktop app<br/>desktop/ (Compose)"]
  Phone <-- "Wi-Fi: remote, setup" --> TV
  TV & Phone & Desktop -- "check-in, push" --> CP["Control plane<br/>server/ (Node + SQLite)"]
  Web["Website + admin<br/>website/ (Next.js)"] -- "/api" --> CP
```

| Folder | Contents |
|---|---|
| [`launcher/`](launcher/) | Android TV home screen (Java, Android Views, kept light for 1 GB RAM) |
| [`companion/`](companion/) | Android phone and tablet app (Kotlin, Jetpack Compose) |
| [`desktop/`](desktop/) | macOS, Windows and Linux app (Kotlin, Compose Multiplatform) |
| [`core/`](core/) | Shared logic used by all apps, with tests |
| [`webos/`](webos/) | LG webOS TV app |
| [`server/`](server/) | Control plane: device check-ins, push, admin API, version policy |
| [`website/`](website/) | [once.kousozo.tech](https://once.kousozo.tech) and the admin dashboard |
| [`data/`](data/) | Curated channels and the scheduled channel health report |
| [`tools/`](tools/) | ADB helpers, safe debloat, art and health scripts |

Read [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the full design.

## Build from source

You need JDK 17 and the Android SDK (platform 36). The Gradle wrapper downloads Gradle.

```bash
git clone https://github.com/fk0u/once-home.git
cd once-home
./gradlew -PpublicBuild :core:test                          # run the shared tests
./gradlew -PpublicBuild :launcher:assembleDebug             # TV app
./gradlew -PpublicBuild :companion:assembleDebug            # phone app
./gradlew :desktop:run                                      # desktop app
```

Website and server need Node 22:

```bash
cd website && npm ci && npm run dev                         # http://localhost:3000
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for the full setup and checks.

## Documentation

Start at the [documentation index](docs/README.md).

| Topic | Document |
|---|---|
| Using ONCE | [User guide](docs/USER-GUIDE.md) |
| Installing and configuring | [Install guide](docs/INSTALL.md) · [Bahasa Indonesia](docs/id/INSTALL.md) |
| Design and code | [Architecture](docs/ARCHITECTURE.md) · [Decisions (ADRs)](docs/adr/) |
| Website, admin and API | [Admin and API](docs/ADMIN.md) · [Accounts](docs/ACCOUNTS.md) |
| Running the service | [Deploy runbook](docs/runbooks/DEPLOY.md) · [Release runbook](docs/runbooks/RELEASE.md) |
| Channels | [Sources and takedown policy](docs/SOURCES.md) |
| Translating | [Translating guide](docs/TRANSLATING.md) |
| Plans | [Roadmap](docs/ROADMAP.md) · [4.0.2 plan](docs/ROADMAP-4.0.2.md) · [Changelog](CHANGELOG.md) |

## Privacy

Apps check in with a random device ID, app version, platform, OS version, device model, CPU architecture, and the
country and language chosen in the app. These check-ins contain no names, e-mail addresses, locations, viewing history
or raw IP addresses. The optional [account service](docs/ACCOUNTS.md) stores an e-mail and profile only for people who
sign up. Details: [docs/ADMIN.md](docs/ADMIN.md#privacy).

## Limitations

- **No root.** ONCE can't replace the system assistant, volume popup or Settings app.
- **No hosted video.** Channels come from public playlists or URLs you add. DRM channels need valid keys from their source.
- **Browser player** plays open HLS channels only.
- **TV notifications** are blocked by some low-RAM firmware. The phone app shows them instead.

## Contributing

Everyone is welcome: bug reports, broken channels, translations, design, docs and code, in English, Bahasa Indonesia
or 中文.

1. Read [CONTRIBUTING.md](CONTRIBUTING.md).
2. Pick a [`good first issue`](https://github.com/fk0u/once-home/labels/good%20first%20issue) or open a [new issue](https://github.com/fk0u/once-home/issues/new/choose).
3. Report security problems privately, as described in [SECURITY.md](SECURITY.md).

<a href="https://github.com/fk0u/once-home/graphs/contributors">
  <img alt="Contributors" src="https://contrib.rocks/image?repo=fk0u/once-home&max=100&columns=12">
</a>

Service news: [ONCE on WhatsApp](https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n).

## License and credits

- **Code:** [GNU GPL-3.0](LICENSE) © Al-Ghani ([@fk0u](https://github.com/fk0u)) and contributors. Third-party code keeps its own license ([THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).
- **Icons:** [Lucide](https://lucide.dev) (ISC). **Fonts:** [Outfit](https://github.com/Outfitio/Outfit-Fonts), [Quicksand](https://github.com/andrew-paglinawan/QuicksandFamily) (SIL OFL 1.1).
- **Players:** [Media3/ExoPlayer](https://github.com/androidx/media), FFmpeg decoder from [Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media) (LGPL 2.1+), [hls.js](https://github.com/video-dev/hls.js), [Shaka Player](https://github.com/shaka-project/shaka-player). Also [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd), [dadb](https://github.com/mobile-dev-inc/dadb), [ZXing](https://github.com/zxing/zxing), [Next.js](https://nextjs.org).
- **Channels and guides:** [iptv-org](https://github.com/iptv-org/iptv), [yositapjani/iptv-indonesia](https://github.com/yositapjani/iptv-indonesia), [dhanytv](https://github.com/dhasap/dhanytv), [epg.pw](https://epg.pw). ONCE hosts no streams.
- **Data:** [Open-Meteo](https://open-meteo.com/), [Aladhan](https://aladhan.com/prayer-times-api), [TMDB](https://www.themoviedb.org/) (not endorsed or certified by TMDB), YouTube Data API, Gemini API.
- Inspired by [cleanyourtv](https://github.com/Gathin23/cleanyourtv). Independent project, not affiliated with Apple Inc.
