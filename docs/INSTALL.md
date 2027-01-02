# Install and configure

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u) · **Applies to:** ONCE 4.0.1

[← Docs](README.md) · [Bahasa Indonesia](id/INSTALL.md)

**TL;DR:** Turn on USB debugging on the TV, install the ONCE phone app on an Android phone on the same Wi-Fi, open
**Install**, pick the TV, and tap **Install on Android TV**. No computer needed.

## Contents

- [Overview](#overview)
- [Prerequisites](#prerequisites)
- [Video](#video)
- [Play Protect](#play-protect)
- [Install from your phone](#install-from-your-phone)
- [Install from a computer](#install-from-a-computer)
- [Desktop app](#desktop-app)
- [LG webOS](#lg-webos)
- [Configuration](#configuration)
- [API keys (optional)](#api-keys-optional)
- [Debloat](#debloat)
- [Troubleshooting](#troubleshooting)
- [Restore the TV](#restore-the-tv)
- [Next steps](#next-steps)

## Overview

| Device | Method | Time |
|---|---|---|
| Android TV / TV box | [From your phone](#install-from-your-phone) (recommended) or [from a computer](#install-from-a-computer) | 5–10 min |
| Android phone or tablet | Install `ONCE-Phone-and-Tablet.apk` | 1 min |
| macOS, Windows, Debian/Ubuntu | [Desktop app](#desktop-app) | 2 min |
| LG webOS | [Developer Mode install](#lg-webos) | 15 min |

All files are on the [latest release](https://github.com/fk0u/once-home/releases/latest) page. `SHA256SUMS` covers the
APKs; the webOS package has `ONCE-webOS.ipk.sha256`.

## Prerequisites

For an Android TV:

- Android TV 8.0 or newer with Android TV support (`android.software.leanback`). ONCE Home is not for phones.
- **USB debugging** on the TV:
  1. Open **Settings → Device Preferences → About**.
  2. Select **Build** 7 times until it says you are a developer.
  3. Open **Settings → Device Preferences → Developer options** and turn on **USB debugging**.

## Video

A ~70 s guide (in Indonesian): picking the right file, installing the phone app, getting past the Play Protect warning, and putting ONCE on the TV from the phone.

[▶️ Watch the install video](readme/install-tutorial.mp4)

## Play Protect

ONCE isn't from the Play Store, so Android may show **"Blocked by Play Protect"** or **"Unknown app"**. ONCE is free and open source; the code is in this repo.

1. Tap **More details → Install anyway**. This is the recommended way: Play Protect stays on.
2. **Only if there is no "Install anyway" button:** open **Play Store → profile picture → Play Protect → ⚙️**, turn off **Scan apps with Play Protect**, install ONCE, then **turn it back on**.
3. Only download from the [official release](https://github.com/fk0u/once-home/releases/latest) or [once.kousozo.tech](https://once.kousozo.tech).

## Install from your phone

You need an Android phone or tablet on the same Wi-Fi as the TV.

1. On the phone, install [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) and open **ONCE**.
2. Open the **Install** tab (*Pasang*). The app scans the Wi-Fi and lists TVs it finds. You can also type the TV's IP address.
3. Pick your TV. The TV asks **"Allow USB debugging?"**. Tick **Always allow** and select **OK**.
4. Choose which built-in apps to turn off.
5. Fill in your name, city, photo, dock apps and API keys. Every field is optional.
6. Tap **Install on Android TV**.
7. When it finishes, tap **Turn off debugging on TV**.

Result: ONCE Home is installed and set as the home screen, the screensaver is on, and the phone is paired.

Does the Home button still open the TV's own home screen? On a TV that refuses to switch that off, open ONCE → Settings →
Display → **Use ONCE as the home screen**. ONCE then answers the Home button itself, with Android's accessibility permission.
If ONCE was installed from the phone or a computer, one press of OK on that page is enough.

To change settings later, turn debugging back on and open the **Install** tab again. **Restore TV to stock…** puts everything
back to stock.

> **How it works:** the phone talks to the TV over ADB on Wi-Fi ([dadb](https://github.com/mobile-dev-inc/dadb)) with
> its own key. Settings go to the receiver `tech.kousozo.once.home/tv.clean.home.Config`, which only the ADB shell can
> call.

## Install from a computer

You need Python 3, JDK 17, the Android SDK (platform 36, build-tools 34+) and the TV's IP address.

1. Clone and set up:

   ```bash
   git clone https://github.com/fk0u/once-home.git
   cd once-home
   python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
   ```

2. Optional: add API keys.

   ```bash
   cp secrets.example.properties secrets.properties
   ```

3. Build and install the launcher:

   ```bash
   export TV_HOST=192.168.1.50   # your TV's IP
   ./build-and-install.sh
   ```

4. Grant the one-time permissions:

   ```bash
   T=".venv/bin/python tools/tv.py"
   $T 'pm grant tech.kousozo.once.home android.permission.ACCESS_FINE_LOCATION'
   $T 'pm grant tech.kousozo.once.home android.permission.WRITE_SECURE_SETTINGS'
   $T 'pm grant tech.kousozo.once.home android.permission.RECORD_AUDIO'
   $T 'appops set tech.kousozo.once.home SYSTEM_ALERT_WINDOW allow'
   $T 'appops set tech.kousozo.once.home GET_USAGE_STATS allow'
   $T 'appops set tech.kousozo.once.home REQUEST_INSTALL_PACKAGES allow'
   $T 'appops set tech.kousozo.once.home APP_AUTO_START allow'   # TCL only, see below
   $T 'appops write-settings'
   $T 'cmd package set-home-activity tech.kousozo.once.home/tv.clean.home.Home'
   $T 'settings put secure screensaver_components tech.kousozo.once.home/tv.clean.home.Lock'
   $T 'settings put secure screensaver_enabled 1'
   ```

   | Permission | Why |
   |---|---|
   | `ACCESS_FINE_LOCATION` | Read the Wi-Fi name |
   | `WRITE_SECURE_SETTINGS` | Keep the Apps key working after a reboot |
   | `RECORD_AUDIO` | Microphone for the assistant |
   | `SYSTEM_ALERT_WINDOW` | Prayer banner and phone notifications over other apps |
   | `GET_USAGE_STATS` | "Recently used" dot and the last app |
   | `REQUEST_INSTALL_PACKAGES` | Install updates from Control Center → About |
   | `APP_AUTO_START` (TCL only) | Keeps TCL's Safety Guard from closing ONCE behind other apps; other TVs answer "Unknown operation" |

5. Optional: turn off the stock launcher (reversible). The package is `com.google.android.tvlauncher` or, on newer
   Google TV devices, `com.google.android.apps.tv.launcherx`:

   ```bash
   tools/disable.sh com.google.android.tvlauncher com.google.android.apps.tv.launcherx
   ```

   Some makers ship their own instead. This names the one that answers the Home button; turn that one off the same way:

   ```bash
   $T 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME'
   ```

Already have the APK? Install it, then run steps 4 and 5 to make it the home screen:

```bash
export TV_HOST=192.168.1.50   # used by tools/tv.py in steps 4 and 5
adb connect $TV_HOST:5555
adb install ONCE-Android-TV.apk
```

## Desktop app

| System | File | First launch |
|---|---|---|
| macOS (Apple Silicon) | `ONCE-macos-arm64.dmg` | Right-click the app → **Open** → **Open** (not notarized yet) |
| macOS (Intel) | `ONCE-macos-intel.dmg` | Same as above |
| Windows 10/11 | `ONCE-windows.msi` | SmartScreen: **More info → Run anyway** |
| Debian / Ubuntu (amd64) | `ONCE-linux-amd64.deb` | `sudo apt install ./ONCE-linux-amd64.deb` |

- App data: `~/.tahoetv/` (playlists in `playlists/`, diagnostic log `diag.log`).
- Recordings: `~/Movies/ONCE` (macOS) or `~/Videos/ONCE`.
- The home IPTV server runs on port **8088**. Start it in Settings → IPTV Server, or turn on auto-start there (off by default).

Build it yourself:

```bash
./gradlew -PpublicBuild :desktop:packageDmg   # macOS
./gradlew -PpublicBuild :desktop:packageMsi   # Windows
./gradlew -PpublicBuild :desktop:packageDeb   # Debian/Ubuntu (needs fakeroot dpkg-dev binutils)
```

## LG webOS

Follow [webos/README.md](../webos/README.md): turn on Developer Mode on the TV, then install `ONCE-webOS.ipk` with
the LG CLI or `webos/install-tv.sh`.

## Configuration

Most settings are set from the phone app. Build defaults live in
[`launcher/src/main/res/values/config.xml`](../launcher/src/main/res/values/config.xml):

| Key | Default | What it does |
|---|---|---|
| `dock_size` | `6` | Dock slots (4–7) |
| `columns` | `5` | Launchpad columns |
| `dock_apps` | YouTube, Netflix, BitTV, Spotify, TikTok, Vidio | First dock (package names). Missing apps are skipped |
| `user_name` | `ONCE` | Name in the greeting, profile and lock screen |
| `avatar_url` | empty | Profile photo |
| `city`, `latitude`, `longitude` | empty | Weather and prayer times (set during first-run setup) |
| `wallpaper_minutes` | `10` | Wallpaper change interval |

**Your own channels:** add a playlist URL in the phone app, or a playlist file on desktop (Settings → Add playlist
file). For another country, add its [iptv-org playlist](https://github.com/iptv-org/iptv#grouped-by-country), for
example `https://iptv-org.github.io/iptv/countries/us.m3u`.

## API keys (optional)

Put keys in `secrets.properties` (gitignored, never commit it) or set them from the phone app. An empty key hides
its feature.

| Key | Feature | Get it at |
|---|---|---|
| `gemini.apiKey`, `gemini.model` | Assistant | [Google AI Studio](https://aistudio.google.com/apikey) |
| `youtube.apiKey` | "Trending on YouTube" hero | Google Cloud → YouTube Data API v3 |
| `tmdb.apiKey` | "Popular on Netflix" hero | [TMDB](https://www.themoviedb.org/settings/api) |
| `homeassistant.url`, `homeassistant.token` | Home panel | Home Assistant → Profile → Long-lived token |
| `account.url` | Optional [account server](ACCOUNTS.md) | Your own server |

## Debloat

**From your phone:** in the phone app open **Profile → Make room on the TV**. It lists the built-in apps ONCE knows, with the
ones that are safe to switch off apart from the ones you may still use, and it can empty the apps' caches. Nothing is
removed, and every switch goes back on the same page. The TV needs USB debugging, as for the install.

**From a computer:**

`tools/debloat.sh` makes room on a TV without root and without removing anything. It only knows the packages in
[`debloat-list.txt`](../debloat-list.txt), and it needs nothing but `adb`:

```bash
tools/debloat.sh --en                  # look: what of the list is on this TV. Changes nothing
tools/debloat.sh --en apply            # reports, ads and promos: nothing you open goes away
tools/debloat.sh --en apply optional   # apps such as YouTube Music, Play Games or PatchWall
tools/debloat.sh --en restore          # everything back on
tools/debloat.sh --en trim             # empty the apps' caches; logins stay
```

- **It knows the makers' own apps** on TCL, Xiaomi, Skyworth, Coocaa, Changhong, Hisense, Toshiba, Sony and Philips TVs: apps
  that recognise what you watch for ads, send usage reports, show promos or run shop demos.
- Some TVs switch a few of their apps back on at every start. `look` then says so; that is the TV, and nothing is broken.
- **It asks before it changes anything** and writes down what it switched off, per TV, in `backup/`.
- **It refuses what a TV needs**, whatever the list says: Play services, Play Store, Settings, the keyboard, Bluetooth, HDMI
  inputs, updates, TalkBack, and the keyboard or accessibility service in use on that TV.
- `apply home` switches off the stock Home. It needs ONCE on the TV, and if ONCE does not take over it switches it straight back on.
- Assistant, Chromecast, Miracast, firmware updates and the setup wizard are not on the script's list, on purpose.

A firmware update may switch packages back on; run it again. On Windows, use Git Bash.

## Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| The phone finds no TV | Different Wi-Fi, or debugging off | Join the same Wi-Fi; check USB debugging; type the IP |
| "Allow USB debugging?" never appears | The TV is asleep or the prompt is behind an app | Wake the TV and press Home, then retry |
| `adb: device offline` | A stale connection | `adb disconnect && adb connect <ip>:5555` |
| The stock launcher comes back | A firmware update re-enabled it | Run `tools/debloat.sh apply home` again |
| My TV box has no debugging option | Firmware limitation | See [#26](https://github.com/fk0u/once-home/issues/26) and [#36](https://github.com/fk0u/once-home/issues/36) |

## Restore the TV

From the phone app: **Install → Restore TV to stock…**. From a computer:

```bash
./restore.sh
.venv/bin/python tools/tv.py 'pm enable com.google.android.tvlauncher'   # or com.google.android.apps.tv.launcherx
.venv/bin/python tools/tv.py 'pm uninstall tech.kousozo.once.home'
```

## Next steps

- Learn the screens and keys in the [user guide](USER-GUIDE.md).
- Pair your phone: Control Center → **Phone**.
