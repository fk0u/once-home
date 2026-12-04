<p align="right"><b>English</b> · <a href="README.id.md">Bahasa Indonesia</a> · <a href="README.zh.md">中文</a></p>

<p align="center"><img src="docs/readme/hero.svg" alt="ONCE on a TV and a phone" width="100%"></p>

<h1 align="center">ONCE: One Calm Experience</h1>

<p align="center">
  <b>Calm, simple TV for the whole family.</b><br>
  A free, open-source home screen and live TV app for Android TV, with companion apps for Android phones,
  macOS, Windows, Debian/Ubuntu and LG webOS. Made and tested on a <b>Xiaomi Mi TV Stick (Android 9, 1 GB RAM)</b>.
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/fk0u/once-home?label=release&color=00B8D9"></a>
  <a href="https://github.com/fk0u/once-home/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/fk0u/once-home/total?label=downloads&color=3DDC84"></a>
  <a href="https://github.com/fk0u/once-home/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/fk0u/once-home?style=flat&color=F5B301"></a>
  <a href="https://github.com/fk0u/once-home/graphs/contributors"><img alt="Contributors" src="https://img.shields.io/github/contributors/fk0u/once-home?color=9B5DE5"></a>
  <a href="LICENSE"><img alt="GPL-3.0 license" src="https://img.shields.io/badge/license-GPL--3.0-blue"></a>
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><b>Download</b></a> ·
  <a href="https://once.kousozo.tech">Website</a> ·
  <a href="https://once.kousozo.tech/watch">Watch in your browser</a> ·
  <a href="docs/INSTALL.md">Install guide</a> ·
  <a href="CONTRIBUTING.md">Contribute</a>
</p>

## What ONCE is

ONCE started as a side project against a dull, ad-filled stock TV launcher that older family members found hard to
use. It is now a calm home screen where live TV behaves like a normal TV (▲ ▼ changes channel, a clear "now on"),
that runs well on a 1 GB TV stick, and that anyone can use, fork and improve under the GPL-3.0 license.

- **TV home screen:** glass-style tiles, a dock, Launchpad, Control Center, weather, family profiles (Me, Guest,
  PIN-locked Kids), and three home looks (Modern, Compact, Classic). No root, no ads, no account.
- **Worship reminders:** daily prayer times for Islam; daily prayer plus Sunday service/Mass reminders for Christian
  and Catholic households; daily worship reminders for Buddhist and Hindu households (or none).
- **Languages:** English, Bahasa Indonesia, 中文, العربية, हिन्दी, 한국어, 日本語, Русский and Español.
- **Live TV:** free public channels from many countries, a program guide, and a stream picker that tests each
  channel's servers and plays the best one first. HLS, DASH and DRM (ClearKey, Widevine, PlayReady) in the apps.
- **Your phone as the remote:** full remote, typing on the TV, live TV on the phone, and installing ONCE on the TV over
  Wi-Fi without a computer.
- **Desktop:** live TV, recording (DVR), a home IPTV server for VLC/Kodi/TiviMate, and TV remote + mirroring.
- **On the web:** [once.kousozo.tech](https://once.kousozo.tech) with a browser player for open HLS channels.

## Screenshots

| TV launcher (Mi TV Stick, v4.0.1) | Website |
|---|---|
| ![ONCE Home on a Mi TV Stick](docs/screenshots/tv/01-home.jpg) | ![once.kousozo.tech](docs/screenshots/web/home.jpg) |
| **Browser player** | **Phone app** |
| ![Live TV in the browser](docs/screenshots/web/watch.jpg) | ![ONCE on a phone](docs/screenshots/mobile-v4/01-beranda.jpg) |

More: [`docs/screenshots/`](docs/screenshots/README.md).

## Get started

| I have… | Download | Then |
|---|---|---|
| **Android TV / TV box** (Mi TV Stick, Chromecast, …) | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) on an Android phone | Open **ONCE** → **Setup** → pick your TV on the same Wi-Fi; **ONCE Home** installs itself ([steps](docs/INSTALL.md)) |
| **Android TV**, over USB / ADB | [`ONCE-Android-TV.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Android-TV.apk) | Install on the TV (needs Android TV `leanback`; not for phones) |
| **Android phone or tablet** | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) | Live TV, remote and TV installer |
| **Mac** | [`ONCE-macos-arm64.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-arm64.dmg) · [`ONCE-macos-intel.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-intel.dmg) | First open: right-click → **Open** (not notarized yet) |
| **Windows 10/11** | [`ONCE-windows.msi`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-windows.msi) | Install → Live TV |
| **Debian / Ubuntu** (64-bit) | [`ONCE-linux-amd64.deb`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-linux-amd64.deb) | `sudo apt install ./ONCE-linux-amd64.deb` |
| **LG webOS TV** | [`ONCE-webOS.ipk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-webOS.ipk) | Developer Mode install ([webos/](webos/README.md)) |
| **Just a browser** | — | [once.kousozo.tech/watch](https://once.kousozo.tech/watch) |

Release files are named `ONCE-*` from v4.0.1 on. Every release lists SHA-256 checksums (`SHA256SUMS`), and the apps
check them before installing an update.

## How it fits together

```mermaid
flowchart LR
  Sources["Public playlists & guides<br/>(iptv-org, dhanytv, …)"] --> Core[":core<br/>M3U · EPG · StreamSelector · DASH/DRM"]
  Core --> TV["TV launcher"]
  Core --> Phone["Phone app"]
  Core --> Desktop["Desktop app"]
  Phone <-- "Wi-Fi / encrypted tunnel" --> TV
  TV & Phone & Desktop -- "check-in, push" --> CP["Control plane<br/>server/ (Node)"]
  Web["Website + admin<br/>website/ (Next.js)"] -- "/api" --> CP
```

| Folder | What |
|---|---|
| [`launcher/`](launcher/) | Android TV home screen (Java) |
| [`companion/`](companion/) | Android phone & tablet app (Kotlin, Compose) |
| [`desktop/`](desktop/) | macOS, Windows and Linux app (Kotlin, Compose) |
| [`core/`](core/) | Shared logic: playlists, guide, stream picking, control-plane client |
| [`webos/`](webos/) | LG webOS TV app |
| [`server/`](server/) | Control plane: device check-ins, push notifications, admin API, tunnel relay |
| [`website/`](website/README.md) | [once.kousozo.tech](https://once.kousozo.tech) and the admin dashboard (Next.js) |
| [`data/`](data/) | Curated channels and the scheduled health report |

Details in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Privacy

Apps check in with a random device ID, the app version, platform, OS version, device model, CPU architecture, and the
country and language picked in the app.
No name, e-mail or location lookup is stored, and no raw IP address: only a truncated, unsalted SHA-256 of the last
one (an IPv4 address could still be recovered from it by trying every address). The admin audit log does keep the raw IP address of admin sign-in attempts.
Active time is summed per day and platform from how long apps keep their push connection open, with no per-device
history. The admin dashboard shows only these totals: see [docs/ADMIN.md](docs/ADMIN.md).

## Documentation

| Topic | English | Bahasa Indonesia |
|---|---|---|
| Install & configure | [INSTALL.md](docs/INSTALL.md) | [INSTALL.md](docs/id/INSTALL.md) |
| Architecture | [ARCHITECTURE.md](docs/ARCHITECTURE.md) | [ARCHITECTURE.md](docs/id/ARCHITECTURE.md) |
| Website & admin dashboard | [ADMIN.md](docs/ADMIN.md) · [website/README.md](website/README.md) | |
| Accounts (optional) | [ACCOUNTS.md](docs/ACCOUNTS.md) | |
| Translating | [TRANSLATING.md](docs/TRANSLATING.md) | |
| Channel sources & takedown | [SOURCES.md](docs/SOURCES.md) | [SOURCES.md](docs/SOURCES.md#bahasa-indonesia) |
| Roadmap | [ROADMAP.md](docs/ROADMAP.md) · [4.0.2 plan](docs/ROADMAP-4.0.2.md) | [ROADMAP.md](docs/id/ROADMAP.md) |
| Contributing | [CONTRIBUTING.md](CONTRIBUTING.md) | [CONTRIBUTING.md](docs/id/CONTRIBUTING.md) |
| Security | [SECURITY.md](SECURITY.md) | [SECURITY.md](SECURITY.md#bahasa-indonesia) |
| Release notes | [CHANGELOG.md](CHANGELOG.md) | |

## Limitations

- **No root:** the system assistant, volume popup and Settings can't be replaced.
- **Notifications from the TV itself** are blocked by low-RAM firmware; the phone app shows them instead.
- **No hosted streams:** ONCE hosts no video. Channels come from public playlists or URLs you add; DRM channels need
  valid keys from their source. The browser player plays open HLS channels only.

## Contributing

Pull requests are welcome from anyone, in English, Bahasa Indonesia or 中文. Translate the apps or docs, add your
country's channels, pick a [`good first issue`](https://github.com/fk0u/once-home/labels/good%20first%20issue), or report
a bug with **Send log** in the app and a [new issue](https://github.com/fk0u/once-home/issues/new/choose). Start with
[CONTRIBUTING.md](CONTRIBUTING.md); security issues go to [SECURITY.md](SECURITY.md). Service news:
[ONCE on WhatsApp](https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n).

<a href="https://github.com/fk0u/once-home/graphs/contributors">
  <img alt="Contributors" src="https://contrib.rocks/image?repo=fk0u/once-home&max=100&columns=12">
</a>

## Credits & license

- Code: [GPL-3.0](LICENSE) © Al-Ghani ([@fk0u](https://github.com/fk0u)) and contributors.
- Icons: [Lucide](https://lucide.dev) (ISC). Fonts: [Outfit](https://github.com/Outfitio/Outfit-Fonts), [Quicksand](https://github.com/andrew-paglinawan/QuicksandFamily) (SIL OFL 1.1).
- Players: [Media3/ExoPlayer](https://github.com/androidx/media), FFmpeg decoder from [Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media) (FFmpeg: LGPL 2.1+), [hls.js](https://github.com/video-dev/hls.js), [Shaka Player](https://github.com/shaka-project/shaka-player). Also [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd), [dadb](https://github.com/mobile-dev-inc/dadb), [ZXing](https://github.com/zxing/zxing), [Next.js](https://nextjs.org).
- Channels & guides: [iptv-org](https://github.com/iptv-org/iptv), [yositapjani/iptv-indonesia](https://github.com/yositapjani/iptv-indonesia), [dhanytv](https://github.com/dhasap/dhanytv) by @dhasap, [epg.pw](https://epg.pw). ONCE hosts no streams.
- Data: [Open-Meteo](https://open-meteo.com/) · [Aladhan](https://aladhan.com/prayer-times-api) · [TMDB](https://www.themoviedb.org/) (not endorsed or certified by TMDB) · YouTube Data API · Gemini API.
- Inspired by [cleanyourtv](https://github.com/Gathin23/cleanyourtv). Independent project; not affiliated with Apple Inc.
