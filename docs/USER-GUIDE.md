# User guide

> **Last updated:** 2026-12-04 · **Owner:** [@fk0u](https://github.com/fk0u) · **Applies to:** ONCE 4.0.1

[← Docs](README.md)

**TL;DR:** ONCE Home replaces your TV's home screen. Press **OK** to open things, **Back** to close them, **Menu**
for Control Center and **Apps** for every app. In Live TV, ▲ ▼ changes the channel. Pair your phone from Control
Center → **Phone** to use it as a remote.

## Contents

- [Overview](#overview)
- [Home screen](#home-screen)
- [Remote keys](#remote-keys)
- [Control Center](#control-center)
- [Live TV and the TV guide](#live-tv-and-the-tv-guide)
- [Profiles](#profiles)
- [Kids profile](#kids-profile)
- [Worship reminders](#worship-reminders)
- [Phone app](#phone-app)
- [Desktop app](#desktop-app)
- [Browser player](#browser-player)
- [Updates](#updates)
- [Troubleshooting](#troubleshooting)

## Overview

ONCE has four apps that share the same channels and settings logic:

| App | Runs on | Use it for |
|---|---|---|
| **ONCE Home** | Android TV, TV boxes | The home screen and live TV |
| **ONCE** (phone) | Android phones and tablets | Remote, live TV on the phone, installing ONCE Home on a TV |
| **ONCE** (desktop) | macOS, Windows, Debian/Ubuntu | Live TV, recording, a home IPTV server, TV remote |
| **ONCE** (webOS) | LG TVs | Live TV |

![ONCE Home on a Mi TV Stick](screenshots/tv/01-home.jpg)

## Home screen

The home screen has three parts, top to bottom:

1. **Top bar:** greeting, Control Center button, profile and clock.
2. **Hero:** the focused app or channel, with a large action button (for example **Watch ONCE Live**).
3. **Dock:** your pinned apps. **Hold OK** on a tile to pin, unpin, move, see info or uninstall.

### Home looks

Choose a look in Control Center → **Settings** → **Display & text** → **Home look**. The preview is as large as the screen:

| Look | Description |
|---|---|
| **tvOS** | Glass tiles. The default. |
| **Material Flow** | Organic shapes and soft colours; channels first. |
| **Clean** | A large clock, one button and one row of icons on the wallpaper. |
| **Nothing** | Black, white and one red, in dot letters: an analog clock, the date, prayer times, short cuts for Wi-Fi, inputs and the sleep timer, and one row of apps. No film suggestions. It has a dark and a light side, its icons can be black and white or their own, and its clock is also the screensaver. |
| **Classic** | Flat and square, like the 2013 Apple TV. |

### My media

Control Center → **My media** plays the videos, music and photos on the TV or on a USB drive. The TV asks once whether ONCE may read
them. Files play one after the other, and photos can run as a slide show.

### Wallpaper

- **Personal** (owner profile): photos sent from the phone, plus files in `files/wallpapers`.
- **Default:** the built-in ONCE gradient. The Guest profile always uses Default.
- Change it in Control Center → **Settings**, or send photos from the phone app.

## Remote keys

| Key (remote / gamepad) | Action |
|---|---|
| ◀ ▶ ▲ ▼ / stick | Move one step |
| **OK** / A | Open or select |
| **Hold OK** / X | App menu: pin, unpin, move, info, uninstall |
| **Back** / B | Close the panel and return to the dock |
| **Apps** / Start | Launchpad (every app) |
| **Menu** / Y | Control Center |
| **Select** | Assistant |
| L1 / R1 | Jump 3 rows in Launchpad |

In **Live TV**:

| Key | Action |
|---|---|
| ▲ ▼ | Previous / next channel |
| 0–9 | Go to channel number |
| ⏯ Play/Pause | Pause or resume |
| ⏪ ⏩ | Skip back or forward 30 seconds |
| **Hold OK** or the red key | Mark the current source "not live", or restore marked sources when a channel won't play |

## Control Center

Press **Menu**. Control Center holds:

- **Power off**, **Sleep timer**, **Wi-Fi**, **Bluetooth** and **Volume**.
- Round buttons for **Prayer**, **TV guide**, **Arcade**, **Weather**, **Ask** (assistant), **Phone**, **Find remote** and **Settings**.
- **Where to watch**: find a film or series and see which official services in your country have it. Pick one to open its app, or the store when that app isn't on the TV. Also in **Library** and in the TV's **Search**.
- **Lyrics**, under the song playing on your phone. The lines follow the song when its lyrics have times.
- **Rates and markets**, shown when your country is Indonesia.
- **Picture**: the resolution in use. Opens the TV's own display settings, or its main settings when it has no such page.

Where to watch, lyrics, rates and Picture come with the next release (4.1).

Tips:

- Select **Wi-Fi** or **Bluetooth** to see networks or devices.
- Select **Volume** to pick the audio output (TV/HDMI speaker, Bluetooth speaker, AUX).
- Volume, mute and media keys keep working while a panel is open.

## Live TV and the TV guide

Open **ONCE Live** from the dock, or Control Center → **TV guide**.

- Channels come from free public playlists for the countries you chose, sorted with channels near you first.
- The guide shows what is on now and next. It loads in the background; the channel list appears first.
- Search with the box at the top. Press ▼ to jump from the search box to the list.
- **Sort** cycles between sort orders. **★** adds a channel to Favorites.
- The focused channel plays a quiet preview in the side panel once focus rests on it.
- **Record** records the channel.

How ONCE picks a stream: it tests every server for a channel, skips recordings and dead links, and plays the best one
first. When a stream drops, ONCE reconnects or moves to the next backup by itself.

If the screen says **"Couldn't load channels. Check your internet and reopen."**, check the Wi-Fi, then leave the
screen and open it again. When only the program guide is missing, the channel list still works.

## Profiles

On **Who's watching?** choose a profile:

| Profile | What it does |
|---|---|
| **Me** | The owner. Personal wallpaper, your dock, all settings. |
| **Guest** | Default wallpaper, no personal photos. |
| **Kids** | Locked with a PIN. See below. |

Switch profiles from Control Center → **Switch profile**.

## Kids profile

1. On **Who's watching?**, choose **Kids**. The first time, create a 4-digit PIN with the arrow keys.
2. In Kids, Live TV shows only kids' and documentary channels, and only allowed apps appear.
3. Leaving Kids asks for the PIN.
4. Set the PIN and allowed apps from your own profile: Control Center → **Settings → Kids Profile**.
5. **Forgot the PIN?** On a paired phone: **Remote → Kids PIN** → enter a new PIN.

## Worship reminders

Open Control Center → **Prayer**. The first row picks the faith; press ◀ ▶ to change it.

| Faith | Reminders |
|---|---|
| Islam | The five daily prayer times for your city, with an optional adhan sound |
| Christian | Daily prayer, plus Sunday service |
| Catholic | Daily prayer, plus Sunday Mass |
| Buddhist | Daily worship |
| Hindu | Daily worship |
| None | No reminders |

Prayer times for Islam come from [Aladhan](https://aladhan.com/prayer-times-api) for the city you set.
Upload your own adhan sound from the phone's web remote.

## Phone app

Install [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk).

| Screen | What it does |
|---|---|
| **Home** · **Explore** · **Live TV** | Channels and live TV on the phone, including full-screen landscape |
| **Remote** | D-pad, keyboard, volume, **Send log**, **Kids PIN** |
| **Install** | Finds TVs on your Wi-Fi and installs or reconfigures ONCE Home |
| **Home TV** | TVs you have paired |
| **Recordings** | Recorded programs |
| **Inbox** | Notices from the ONCE service |
| **Settings** · **Profile** | App settings and the optional account |

**Pairing:** on the TV, open Control Center → **Phone** and scan the QR code, or enter the 6-digit code.

**Photos and videos on the TV:** in the phone app open **Profile → Show on TV** and choose them, or press **Share** in
your gallery and pick ONCE. They play straight from the phone and are not saved on the TV, so stay on the same Wi-Fi until
you are done. You can lock the phone. On the TV: ▲ ▼ goes to the previous or next one and Back stops. In a video,
OK pauses and ◀ ▶ jumps 10 seconds; on a photo ◀ ▶ also goes to the previous or next one. It does not work on the Kids profile.

**From an iPhone, iPad or Mac, without an app (from 4.1):** on the TV open **Settings → Network & phone → Cast to this TV →
iPhone, iPad or Mac**. Scan the QR code with the camera, or open the address shown on a Mac or laptop and type the code. Then choose
photos and videos in the browser; on a computer you can also drop them on the page. They play on the TV and are not saved
there. Keep the page open while they play: if the phone locks or the page closes, the TV waits, and goes on when the page is back.
Formats are those your TV can play. It does not work on the Kids profile.

**Your phone's screen on the TV (beta, from 4.1, Android phones):** in the phone app open **Profile → Screen mirroring** and
start it. The TV asks the first time. From Android 10 the sound comes along, except from apps that forbid it, such as Chrome:
theirs stays on the phone. Netflix and similar apps show black. On the TV: OK enlarges the picture of an upright phone, ▲ ▼
then moves it, and Back stops. It is encrypted, stays on your Wi-Fi and does not work on the Kids profile.

**Your phone as a touchpad (beta, from 4.1, TVs with Android 7 or later):** in the phone app open **Remote → Mouse**. The first
time, press **Open it on the TV**: the TV explains the permission, you turn ONCE on there, and the phone goes on by itself. No
developer options are needed. The cursor works on your own Wi-Fi only, and not on the Kids profile.

| On the phone | On the TV |
|---|---|
| Slide one finger | Moves the cursor |
| Tap, or **OK** | Opens what is under the cursor |
| Tap a text field | Opens the phone's keyboard. The text appears on the TV, and Send searches or goes on |
| Slide two fingers up, down or sideways | Scrolls. Where there is no list, it moves the selection, and a tap then opens it |
| Tap with two fingers | Back |
| Hold, then slide | Drags |

The keys of the TV's own keyboard can be tapped too. The phone's keyboard does not open for a password: type that one on the
TV. On Android 10 or earlier, Send needs Google's keyboard on the TV.

Apps made only for a remote may ignore the cursor: use the TV's own remote there.
**Remote → Gamepad** (beta) is for games that take a gamepad. It needs USB debugging on the TV.

**Connecting a phone (from 4.1):** the TV shows a code, you type it on the phone, and that phone stays connected. On Android TV and
Google TV the same code opens the TV's own remote service, so the keys work in every app without the accessibility permission. Only
the touchpad's cursor still needs that permission, once.

**Sources (from 4.1):** on a TV with HDMI ports, **Remote → Sources** lists them with what is connected, such as a game console, and
goes to the one you pick. On the TV, add **TV sources** to Home as a module.

**Playing to the TV from other apps (beta, from 4.1):** apps on Android, iPhone or a computer that can play to DLNA find the TV by its
name on the same Wi-Fi. No code is asked, so anyone on your Wi-Fi can do it; switch it off in **Settings → Network & phone**.
An iPhone's *screen* needs AirPlay, which ONCE can't receive. A link can be sent from the phone app, the desktop app or the send page.

**LG and Samsung TVs (from 4.1):** the Android phone app guides you through the steps on the TV and then installs ONCE itself. LG needs
its free Developer Mode; Samsung (alpha) also needs a certificate made once on a computer with your own Samsung account.

**Casting from other apps:** on the TV, **Settings → Network & phone → Cast to this TV** lists the receivers your TV has,
such as Google Cast or AirPlay, and how to reach each one.

**Phone notifications on the TV:** in the phone app, allow notification access. The TV then shows notifications and
the music that is playing, with play/pause/next in Control Center.

**Films, songs and lyrics:** **Profile → Where to watch** (from 4.1) opens a title at its service on the
phone, or in that service's app on the TV when the app is there. **Profile → Songs and lyrics** finds a song, shows its
lyrics and searches for it in the TV's YouTube app, where you pick the video.

**Make room on the TV (from 4.1):** **Profile → Make room on the TV** switches off built-in apps nobody opens and empties the
apps' caches. Nothing is removed, and every switch goes back on the same page. The TV needs USB debugging; see
[Debloat](INSTALL.md#debloat).

**No app?** Any phone can open the web address shown on the TV for a remote, touchpad, gamepad, app list, sending a link or
photo, and uploading an adhan sound.

## Desktop app

- **Live TV** with the same channels and stream picker as the TV.
- **Recording (DVR):** schedule or record now. Files go to `~/Movies/ONCE` (macOS) or `~/Videos/ONCE`.
- **IPTV server:** start it in Settings → IPTV Server, or turn on auto-start there (off by default). Then point VLC, Kodi or TiviMate at `http://<computer-ip>:8088/playlist.m3u`.
- **Cast (beta, from 4.1):** shows this computer's screen, a window or a browser tab with its sound on a TV with ONCE. Needs a recent Chrome or Edge.
- **Home TVs:** remote control and screen mirroring for TVs on your network.
- App data lives in `~/.tahoetv/`.

On Windows, Live TV opens in a Microsoft Edge app window. On Linux it opens in Chromium/Chrome app mode, or your
default browser.

## Browser player

[once.kousozo.tech/watch](https://once.kousozo.tech/watch) plays open HLS channels with nothing to install. Search or
pick a category on the right. Channels with DRM, DASH or special headers only play in the apps.

![Browser player](screenshots/web/watch.jpg)

## Updates

- The apps check for updates and verify the SHA-256 checksum before installing.
- On the TV: Control Center → **Settings → About** shows the version and release notes.
- If the ONCE service marks your version as blocked or too old, the TV shows an update screen that can't be skipped.
  Install the update to continue.

## Troubleshooting

| Problem | Fix |
|---|---|
| A channel won't play | Wait 20 seconds; ONCE tries the next server. If none works, **hold OK** to restore marked sources. |
| The TV guide stays empty | The guide source may be down. The channel list still works. Try again later. |
| The phone can't find the TV | Both must be on the same Wi-Fi. Type the TV's IP address in the **Install** tab. |
| Forgot the Kids PIN | Phone app → **Remote → Kids PIN**. |
| Something else is wrong | Send a log (below) and [open an issue](https://github.com/fk0u/once-home/issues/new/choose). |

### Send a log

- **Phone:** Remote → **Send log** (phone and TV logs together).
- **TV:** Control Center → **Settings → Send log** marks the moment; send it from the phone.
- **Desktop:** Settings → Help → **Save & copy log**, then **Report on GitHub**.

Logs contain player notes and crashes. Stream addresses are recorded without tokens, keys or passwords.
