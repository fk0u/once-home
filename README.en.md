<p align="right"><a href="README.md">Bahasa Indonesia</a> · <b>English</b> · <a href="README.zh.md">中文</a> · <a href="README.ar.md">العربية</a> · <a href="README.hi.md">हिन्दी</a> · <a href="README.ko.md">한국어</a> · <a href="README.ja.md">日本語</a> · <a href="README.ru.md">Русский</a> · <a href="README.es.md">Español</a></p>

<p align="center"><img src="docs/readme/once-hero.gif" alt="ONCE: the ensō bumper, then real screenshots on a TV, a phone and a browser" width="100%"></p>

<h1 align="center">ONCE: One Calm Experience</h1>

<p align="center">
  <b>A calm TV home screen and free live TV for the whole family.</b><br>
  Open source. No ads, no account, no root. Runs well on a 1 GB Android TV stick.
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/fk0u/once-home?label=release&color=00B8D9"></a>
  <a href="https://github.com/fk0u/once-home/actions/workflows/pr.yml"><img alt="Checks" src="https://img.shields.io/github/actions/workflow/status/fk0u/once-home/pr.yml?label=checks"></a>
  <a href="https://github.com/fk0u/once-home/releases"><img alt="Downloads" src="https://img.shields.io/github/downloads/fk0u/once-home/total?label=downloads&color=3DDC84"></a>
  <a href="https://github.com/fk0u/once-home/stargazers"><img alt="Stars" src="https://img.shields.io/github/stars/fk0u/once-home?style=flat&color=F5B301"></a>
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/license-GPL--3.0-blue"></a>
  <img alt="Android TV 6+" src="https://img.shields.io/badge/Android%20TV-6%2B-3DDC84?logo=android&logoColor=white">
  <img alt="16 languages" src="https://img.shields.io/badge/languages-16-9B5DE5">
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><b>⬇️ Download</b></a> ·
  <a href="https://once.kousozo.tech">🌐 Website</a> ·
  <a href="https://once.kousozo.tech/watch">▶️ Watch in your browser</a> ·
  <a href="docs/README.md">📚 Docs</a> ·
  <a href="https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n">📣 WhatsApp channel</a>
</p>

<p align="center"><sub>⭐ If ONCE helps your family, a star helps more people find it.</sub></p>

---

## Contents

- [Why ONCE](#why-once)
- [Features](#features)
- [Screenshots](#screenshots)
- [Install in 3 minutes (tutorial)](#install-in-3-minutes)
- [Your first day with ONCE](#your-first-day-with-once)
- [Channel 000: the ONCE broadcast](#channel-000-the-once-broadcast)
- [Remote keys](#remote-keys)
- [Troubleshooting](#troubleshooting)
- [How it works](#how-it-works)
- [Build from source](#build-from-source)
- [Documentation](#documentation)
- [Privacy](#privacy)
- [Limitations](#limitations)
- [Contributing](#contributing)
- [Support ONCE](#support-once)
- [License and credits](#license-and-credits)

## Why ONCE

Stock TV launchers are full of ads and confusing for the older people at home. ONCE replaces the home screen with a
calm, tidy one and makes online TV feel like ordinary TV: ▲ ▼ changes the channel, the screen shows what is on now,
and there is nothing to learn.

ONCE is built and tested every day on a **Xiaomi Mi TV Stick (Android 9, 1 GB RAM)**, so modest hardware runs it well.

## Features

| | |
|---|---|
| 🏠 **TV home screen** | Three looks: **Modern** (glass tiles, dock, Launchpad, Control Center), **Compact** (big clock, "For you" posters, round dock), **Classic** (the TV turns on straight to live TV, channel banner, taskbar). |
| 📺 **Free live TV** | Public channels from many countries, a programme guide (EPG), and a stream picker that tests every source and plays the best one first. HLS, DASH and DRM (ClearKey, Widevine, PlayReady). |
| 0️⃣ **Channel 000** | ONCE's own broadcast: programmes run on a schedule and every TV watches the same second. [More](#channel-000-the-once-broadcast). |
| 🎵 **Music & Karkade** | Built-in modules shown dimmed in the dock until installed; press OK and ONCE downloads and installs them. |
| 👨‍👩‍👧 **Family profiles** | Me, Guest, and a PIN-locked Kids profile with allowed apps and channels. |
| 🕌 **Worship reminders** | Prayer times for Islam; daily prayer and Sunday service/Mass for Christians and Catholics; reminders for Buddhists and Hindus; or none. |
| 📱 **Phone as remote** | Full remote, typing on the TV, live TV on the phone, and installing ONCE on the TV over Wi-Fi without a computer. |
| 🖥️ **Desktop apps** | Live TV, recording (DVR), a home IPTV server for VLC/Kodi/TiviMate, and a TV remote with mirroring. |
| 🌐 **In the browser** | [once.kousozo.tech/watch](https://once.kousozo.tech/watch) plays open HLS channels with nothing to install. |
| 🪶 **Lite mode** | Fewer animations and effects for slow TVs and boxes. |
| 🌍 **16 languages** | Bahasa Indonesia, English, 中文, العربية, हिन्दी, 한국어, 日本語, Русский, Español, Bahasa Melayu, ไทย, Tiếng Việt, Français, Português, Deutsch, Türkçe. |
| 🛡️ **Safe updates** | Release APKs ship with SHA-256 checksums. The admin can block old versions; the TV then shows an update screen. |

## Screenshots

Every image below is a real screenshot from a running device or site, not a mockup.

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/tv/01-home.jpg" alt="ONCE Home on a Mi TV Stick"><br><sub>📺 TV home screen · Mi TV Stick</sub></td>
    <td width="50%"><img src="docs/screenshots/web/watch.jpg" alt="Live TV in the browser"><br><sub>🌐 Browser player · /watch</sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/web/home.jpg" alt="once.kousozo.tech"><br><sub>🌐 Website · once.kousozo.tech</sub></td>
    <td><img src="docs/screenshots/mobile-v4/04-tv-live.jpg" alt="Live TV on a phone"><br><sub>📱 Live TV on the phone</sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/mobile-v4/01-beranda.jpg" alt="Phone app home"><br><sub>📱 Phone app home</sub></td>
    <td><img src="docs/screenshots/v3/mitv-live-guide-v34.png" alt="Programme guide on the TV"><br><sub>📺 Programme guide (EPG) on the TV</sub></td>
  </tr>
</table>

More in [`docs/screenshots/`](docs/screenshots/README.md).

## Install in 3 minutes

> 🎬 **[Watch the install video (~70 s, Indonesian)](docs/readme/install-tutorial.mp4)**, including how to get past the Play Protect warning.

> **Pick your device**, then open its steps. Every file comes from the
> [latest release](https://github.com/fk0u/once-home/releases/latest).

```mermaid
flowchart TD
  A([Where do you want ONCE?]) --> B{Android TV / TV box?}
  B -- "I have an Android phone" --> C["① Install from the phone<br/>(easiest)"]
  B -- "I have a computer" --> D["② Install with ADB"]
  A --> E["③ Android phone / tablet"]
  A --> F["④ Mac · Windows · Linux"]
  A --> G["⑤ LG webOS TV"]
  A --> H["⑥ Just the browser"]
```

<details open>
<summary><b>① Android TV or TV box, from your phone (recommended) · ~3 min</b></summary>

<br>

**You need:** an Android phone and the TV on the same Wi-Fi.

> **Android version:** the TV app runs on **Android 6 and newer**, including older set-top boxes like the ZTE B860H and Fiberhome HG680-P. The phone app needs Android 8 or newer. On very old boxes some channels (HEVC or high bitrate) may not play because of the hardware.

| Step | On the TV 📺 | On the phone 📱 |
|---|---|---|
| 1 | Open **Settings → Device Preferences → About** and press **Build** 7 times until "You are now a developer" appears. | |
| 2 | Open **Developer options** and turn on **USB debugging** (and **Network debugging** if present). | |
| 3 | | Download and install [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk). Allow "Install unknown apps" if asked. |
| 4 | | Open **ONCE → Install**. TVs on your network show up; pick yours. |
| 5 | **"Allow USB debugging?"** appears → tick **Always allow** → **OK**. | |
| 6 | | Wait for the progress to finish. ONCE Home is installed and set as the home screen. |
| 7 | Press **Home** on the remote. Welcome to ONCE! 🎉 | |

- [ ] Developer options are on
- [ ] Phone and TV are on the same Wi-Fi
- [ ] The debugging prompt on the TV was accepted

Full guide: [docs/INSTALL.md](docs/INSTALL.md).
</details>

<details>
<summary><b>② Android TV, from a computer (ADB) · ~5 min</b></summary>

<br>

1. Turn on **USB debugging** on the TV (steps 1–2 above) and note the TV's IP address (**Settings → Network**).
2. Install [Android platform-tools](https://developer.android.com/tools/releases/platform-tools) on the computer.
3. Download [`ONCE-Android-TV.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Android-TV.apk) and run:

```bash
adb connect 192.168.1.20:5555        # your TV's IP; accept the prompt on the TV
adb install -r ONCE-Android-TV.apk
```

4. Press **Home** on the remote and choose **ONCE** → **Always**.
</details>

<details>
<summary><b>③ Android phone or tablet · ~1 min</b></summary>

<br>

1. Download [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) on the phone.
2. Open it, allow "Install unknown apps", and tap **Install**.
3. Open ONCE: the **Live** tab for TV, **Remote** to control your TV.
</details>

<details>
<summary><b>④ Mac, Windows or Linux · ~2 min</b></summary>

<br>

| System | File | How |
|---|---|---|
| Mac Apple Silicon | [`ONCE-macos-arm64.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-arm64.dmg) | Open it and drag ONCE to Applications. First launch: right-click → **Open**. |
| Mac Intel | [`ONCE-macos-intel.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-intel.dmg) | Same as above. |
| Windows 10/11 | [`ONCE-windows.msi`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-windows.msi) | Run the installer. If SmartScreen appears: **More info → Run anyway**. |
| Debian/Ubuntu | [`ONCE-linux-amd64.deb`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-linux-amd64.deb) | `sudo apt install ./ONCE-linux-amd64.deb` |
</details>

<details>
<summary><b>⑤ LG webOS TV · ~10 min</b></summary>

<br>

1. Install the **Developer Mode** app from the LG Content Store and sign in with an LG Developer account.
2. Turn on **Dev Mode Status** and **Key Server**, then restart the TV.
3. Download [`ONCE-webOS.ipk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-webOS.ipk) and install it with `ares-install` or webOS Dev Manager.

Details: [webos/README.md](webos/README.md).
</details>

<details>
<summary><b>⑥ Just the browser · 0 min</b></summary>

<br>

Open **[once.kousozo.tech/watch](https://once.kousozo.tech/watch)**. ▲ ▼ changes the channel, **F** full screen, **M** mute.
</details>

<details>
<summary><b>🔐 Verify the files (optional)</b></summary>

<br>

```bash
FILE=ONCE-Phone-and-Tablet.apk
curl -LO https://github.com/fk0u/once-home/releases/latest/download/$FILE
curl -LO https://github.com/fk0u/once-home/releases/latest/download/SHA256SUMS
shasum -a 256 -c SHA256SUMS --ignore-missing    # should print: OK
```

`SHA256SUMS` covers the APKs. The webOS package has its own `ONCE-webOS.ipk.sha256`.
</details>

## Your first day with ONCE

1. **First-run setup:** choose your language, country, city, and religion for worship reminders (or none).
2. **Pick a home look:** Settings → Appearance → Modern, Compact or Classic.
3. **Watch:** press **OK** on **Live TV**. ▲ ▼ changes the channel; ◀ ▶ opens the list and guide.
4. **Control Center:** press **Menu** for Wi-Fi, volume, sleep timer, worship times, the TV guide and settings.
5. **Pair your phone:** Control Center → **Phone**, then scan the QR code from the ONCE phone app.
6. **Kids:** create a Kids profile with a PIN and choose the apps and channels it may open.

The [user guide](docs/USER-GUIDE.md) covers every screen.

## Channel 000: the ONCE broadcast

Channel 000 is ONCE's own broadcast. Its schedule lives on the ONCE server, and every TV joins at the same second,
like real TV.

- **On the TV (4.0.3+):** Classic Home starts on 000; in Live TV, 000 is at the top. The banner shows the programme.
- With nothing scheduled, 000 plays the ONCE intro.

The broadcast data is open to anyone:

```bash
curl -s https://once.kousozo.tech/api/public/channel000          # on now + next
curl -s https://once.kousozo.tech/api/public/channel000/epg.xml  # XMLTV guide
```

## Remote keys

| Key | On Home | While watching |
|---|---|---|
| ▲ ▼ | Move between rows | Previous / next channel |
| ◀ ▶ | Move between tiles | Channel list and guide |
| OK | Open | Programme info |
| Menu | Control Center | Source, subtitle and audio options |
| Back | Back | Back to Home |
| Home | ONCE home screen | ONCE home screen |

## Troubleshooting

<details>
<summary><b>The TV doesn't show up in the phone app</b></summary>

Check that the phone and TV are on the same Wi-Fi (not a guest network) and **USB debugging** is on. Try typing the TV's IP on the Install screen.
</details>

<details>
<summary><b>A channel won't play</b></summary>

Wait a moment: ONCE switches to a backup source on its own. DRM channels need valid keys from their source.
</details>

<details>
<summary><b>Home still opens the old launcher</b></summary>

Open TV Settings → Apps → Default apps → Home app → **ONCE**. On some TVs, press Home and choose ONCE → **Always**.
</details>

<details>
<summary><b>The TV feels slow</b></summary>

Turn on **Lite mode** in Settings → Appearance.
</details>

Still stuck? [Open an issue](https://github.com/fk0u/once-home/issues/new/choose).

## How it works

```mermaid
flowchart LR
  Sources["Public playlists and guides<br/>(iptv-org, dhanytv, epg.pw …)"] --> Core[":core (Kotlin)<br/>playlists · guide · stream picker · DRM"]
  Core --> TV["TV launcher<br/>launcher/ (Java)"]
  Core --> Phone["Phone app<br/>companion/ (Compose)"]
  Core --> Desktop["Desktop app<br/>desktop/ (Compose)"]
  Phone <-- "Wi-Fi: remote, setup" --> TV
  TV & Phone & Desktop -- "check-in, push, channel 000" --> CP["Server<br/>server/ (Node + SQLite)"]
  Web["Website + admin<br/>website/ (Next.js)"] -- "/api" --> CP
```

| Folder | Contents |
|---|---|
| [`launcher/`](launcher/) | Android TV home screen (Java, light enough for 1 GB RAM) |
| [`companion/`](companion/) | Phone and tablet app (Kotlin, Jetpack Compose) |
| [`desktop/`](desktop/) | macOS, Windows and Linux app (Compose Multiplatform) |
| [`core/`](core/) | Shared logic for every app, with tests |
| [`webos/`](webos/) | LG webOS app |
| [`server/`](server/) | Server: check-ins, push, admin API, version policy, channel 000 |
| [`website/`](website/) | [once.kousozo.tech](https://once.kousozo.tech) and the admin dashboard |
| [`motion/`](motion/) | Remotion films: the channel 000 intro, splash, README banner |
| [`data/`](data/) | Curated channels and the channel health report |
| [`tools/`](tools/) | ADB helpers, safe debloat, art and health scripts |

Full design: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Build from source

You need JDK 17 and the Android SDK (platform 36). The Gradle wrapper downloads Gradle.

```bash
git clone https://github.com/fk0u/once-home.git
cd once-home
./gradlew -PpublicBuild :core:test                 # shared tests
./gradlew -PpublicBuild :launcher:assembleDebug    # TV app
./gradlew -PpublicBuild :companion:assembleDebug   # phone app
./gradlew :desktop:run                             # desktop app
```

The website and server need Node 22:

```bash
cd website && npm ci && npm run dev                # http://localhost:3000
cd server && npm test
```

See [CONTRIBUTING.md](CONTRIBUTING.md) for the full setup and checks.

## Documentation

| Topic | Document |
|---|---|
| Using ONCE | [User guide](docs/USER-GUIDE.md) |
| Installing | [Install guide](docs/INSTALL.md) · [Bahasa Indonesia](docs/id/INSTALL.md) |
| Design and code | [Architecture](docs/ARCHITECTURE.md) · [Decisions (ADRs)](docs/adr/) |
| Website, admin, API | [Admin and API](docs/ADMIN.md) · [Accounts](docs/ACCOUNTS.md) |
| Hotels and stays | [Hospitality](docs/HOSPITALITY.md) |
| Running the service | [Deploy](docs/runbooks/DEPLOY.md) · [Release](docs/runbooks/RELEASE.md) |
| Channels | [Sources and takedown policy](docs/SOURCES.md) |
| Translating | [Translating guide](docs/TRANSLATING.md) |
| Plans | [Roadmap](docs/ROADMAP.md) · [Changelog](CHANGELOG.md) |

## Privacy

Apps check in with a random device ID, app version, platform, OS version, device model, CPU architecture, and the
country and language chosen in the app. Check-ins contain no names, e-mail addresses, locations, viewing history or raw
IP addresses. The optional [account service](docs/ACCOUNTS.md) stores an e-mail and profile only for people who sign up.
Details: [docs/ADMIN.md](docs/ADMIN.md#privacy).

## Limitations

- **No root.** ONCE can't replace the system assistant, volume popup or Settings app.
- **No hosted video.** Channels come from public playlists or URLs you add. DRM channels need valid keys from their source.
- **The browser player** plays open HLS channels only.
- **TV notifications** are blocked by some low-RAM firmware; the phone app shows them instead.

## Contributing

Everyone is welcome: bug reports, broken channels, translations, design, docs and code, in any language.

1. Read [CONTRIBUTING.md](CONTRIBUTING.md).
2. Pick a [`good first issue`](https://github.com/fk0u/once-home/labels/good%20first%20issue) or [open a new issue](https://github.com/fk0u/once-home/issues/new/choose).
3. Report security problems privately, as described in [SECURITY.md](SECURITY.md).

<a href="https://github.com/fk0u/once-home/graphs/contributors">
  <img alt="Contributors" src="https://contrib.rocks/image?repo=fk0u/once-home&max=100&columns=12">
</a>

Service news: [ONCE on WhatsApp](https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n).

## Support ONCE

ONCE stays free, with every feature for everyone. Your support helps keep it going.

- [GitHub Sponsors](https://github.com/sponsors/fk0u)
- [Trakteer](https://trakteer.id/kousozo)

| Tier | Shown in the README and on the About screen |
|---|---|
| **Supporter** | Name |
| **Sponsor** (larger support) | Name, logo and link |

No tier unlocks any feature. Want to be listed? Write the name to show in your support message; without one, we don't
show your name.

### Supporters

<!-- supporters:start -->
No names here yet. Yours could be the first.
<!-- supporters:end -->

## License and credits

- **Code:** [GNU GPL-3.0](LICENSE) © Al-Ghani ([@fk0u](https://github.com/fk0u)) and contributors. Third-party code keeps its own license ([THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)).
- **Icons:** [Lucide](https://lucide.dev) (ISC). **Fonts:** [Outfit](https://github.com/Outfitio/Outfit-Fonts), [Quicksand](https://github.com/andrew-paglinawan/QuicksandFamily) (SIL OFL 1.1).
- **Players:** [Media3/ExoPlayer](https://github.com/androidx/media), FFmpeg decoder from [Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media) (LGPL 2.1+), [hls.js](https://github.com/video-dev/hls.js), [Shaka Player](https://github.com/shaka-project/shaka-player). Also [NanoHTTPD](https://github.com/NanoHttpd/nanohttpd), [dadb](https://github.com/mobile-dev-inc/dadb), [ZXing](https://github.com/zxing/zxing), [Next.js](https://nextjs.org), [Remotion](https://www.remotion.dev).
- **Channels and guides:** [iptv-org](https://github.com/iptv-org/iptv), [yositapjani/iptv-indonesia](https://github.com/yositapjani/iptv-indonesia), [dhanytv](https://github.com/dhasap/dhanytv), [epg.pw](https://epg.pw). ONCE hosts no streams.
- **Data:** [Open-Meteo](https://open-meteo.com/), [Aladhan](https://aladhan.com/prayer-times-api), [TMDB](https://www.themoviedb.org/) (not endorsed or certified by TMDB), YouTube Data API, Gemini API.
- Inspired by [cleanyourtv](https://github.com/Gathin23/cleanyourtv). Independent project, not affiliated with Apple Inc.
