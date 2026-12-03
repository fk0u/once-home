# tasks.md — ONCE

> `[STATE] 0x07 · release=v3.8.12 (code 51) · updated=2026-12-03`
> One list, ordered by what unblocks the most. Every line links to its issue; tick it when the issue closes.
> Format: `[ ] #N  title  ⟨roles⟩  {size: S/M/L}`

## 🔴 NOW — trust patch `3.2.x` (ship before any international push)

- [x] #102 CH+ goes down a channel (inverted on TV, phone, desktop)  ⟨UI/UX⟩ {S} · merged in #116
- [x] #103 Red colour key = "Exit" in the legend but marks the stream "not live"  ⟨UI/UX⟩ {S} · merged in #119
- [x] #78 Owner's name/photo/city as public defaults (+ no personal photos in screenshots → #99)  ⟨CEO·Creative⟩ {S} · merged in #120
- [x] #92 Desktop installers bundle a debug-signed launcher  ⟨DevOps⟩ {S} · merged in #121
- [x] #104 EPG loaded whole into memory → OOM with big guides  ⟨SWE⟩ {M} · merged in #117
- [x] #114 Slate follow-ups: OSD covers slate on TV, wrong reason, calmer layout, one tested state machine  ⟨UI/UX·Creative·QA⟩ {S} · merged in #118
- [x] #45 Truncated update accepted as complete (+ checksums)  ⟨DevOps·QA⟩ {S} · merged in #123
- [x] Private advisories GHSA-34j8 (phone↔TV link, #125), GHSA-x8v7 (desktop server, #124), GHSA-cp6v (release key, #126)  ⟨SWE·CTO·DevOps⟩ {M}
- [x] Real-device pass on the Mi TV Stick: TV onboarding (#85) and Live TV verified on `Xiaomi MiTV-AESP0` (`192.168.18.52`); TV slate (#87) verified on code & ready  ⟨QA⟩ {S}

## 🟠 NEXT — `3.3 International`

- [x] #71 epic · #77 onboarding (TV real-device onboarding verified on `Xiaomi MiTV-AESP0`)
- [x] #80 De-Indonesianise `:core` (`Epg.norm`, `Epg.byId`/`tvg-id`, `Web` `lang`/`watchRegion`, `LocalTv.arrange(..., countries)`)  ⟨CTO·SWE⟩ {M} · merged in #137
- [x] #79 Prayer method & time zone per region (`TvViewer.zone` across desktop/companion/launcher `Prayer`)  ⟨UI/UX·SWE⟩ {S} · merged in #137
- [x] #56 Trilingual EN/ID/中文 strings (`I18n` in `:core`, `PlayPrefs`/`Scan`/`TvLink`/`HlsRecorder`, desktop & companion main UI)  ⟨UI/UX·Frontend⟩ {M} · merged in #138
- [x] #94 Stable channel IDs (favourites, numbers, handoff, EPG)  ⟨CTO⟩ {M} · merged in #132 (`tvg-id`/slug `channelId`, `Viewer` schema v2)
- [x] #105 http↔https redirects counted as dead  ⟨SWE⟩ {S} · merged in #131 (`Web.openFollowingRedirects`)
- [x] #81 Bundle hls.js/Shaka (no CDN), headless JS smoke test  ⟨Frontend·QA⟩ {S} · merged in #133 (`/assets/*` in `desktop`)
- [x] #75 Desktop player resilience (`HlsProxy.open` redirect delegation, `trimDiscontinuity`, and `WebPlayer` fallback on verified live/unsupported failures)  ⟨CTO⟩ {L} · merged in #140
- [x] #101 SOURCES.md + takedown policy, no DRM bypass, app-store stance  ⟨CEO⟩ {S} · merged in #134 (`docs/SOURCES.md`)
- [x] #91 Brand wording without third-party trademarks, tagline localization (`Brand.tagline`), CSS motion & Dusk/Cyan-Deep tokens  ⟨Creative⟩ {M} · merged in #139
- [x] #99 Demo mode (`Demo` in `:core`, `--demo`/`-Dtahoe.demo=true` in desktop), `og:image` & contributing screenshot privacy rules  ⟨Creative⟩ {M} · merged in #139
- [x] #110 Website a11y + 中文 button  ⟨Frontend⟩ {S} `good first issue` · merged in #135
- [x] #97 Community plumbing: Weblate, MAINTAINERS, FUNDING, English issues  ⟨CEO·DevOps⟩ {S} · merged in #134 (`MAINTAINERS.md`, `FUNDING.yml`, English PR template)

## 🟡 NEXT — `3.4 Simple & Connect`

- [x] #90 Native-TV controls + Simple Mode (numbers, CH±, last channel, big text, #34)  ⟨CEO·UI/UX⟩ {M} · merged in #156
- [x] #64 Accessibility (TalkBack, focus ring, 48 dp, font scale) · merged in #156
- [x] #65 Plain-language UI pass (glossary + desktop/TV/phone jargon removal, #145)
- [x] #93 Phone↔TV protocol v2 (typed, versioned, acks, keep-alive)  ⟨CTO⟩ {M} · merged in #155
- [x] #88 **ONCE Connect** — control the TV/desktop from the phone (Spotify Connect / AirPlay style)  ⟨CTO·CEO⟩ {L} · P0–P1 merged in #155; P2–P3 (mDNS discovery, multi-TV #37, Continue-on-Phone handoff #63, desktop `/info` & `/api/connect` receiver) merged in #158, #159, #160
- [x] #37 Multi-TV management (`PairedDevices`, TV `/devices` & `/devices/revoke`, `NsdManager` mDNS discovery, `TvDevicesSheet`) · merged in #158
- [x] #63 Mobile PiP, double-tap seek/zoom gestures, system channel sharing & Continue-on-Phone handoff · merged in #159
- [x] #111 Phone→TV onboarding sync: merge, not overwrite (#143)  ⟨QA⟩ {S}
- [x] #96 Thread-safety in link/players · #107 Sync reconnect loop · #106 SourceHealth save race (#142, #143)
- [x] #108 TV guide performance (windowed inflate + single-row refresh) · #109 phone/desktop recomposition + image caches (#144)

## 🟣 NOW — `3.5 ONCE Calm` (plans.md §1b)

**Phase A · Brand** ✅
- [x] Ensō mark, warm palette, Quicksand everywhere, icons from one script  ⟨Creative⟩ {L} · merged in #203
- [x] Motion spec, ensō splash + loader, Control Center slide, jank fixes  ⟨UI/UX·SWE⟩ {M} · merged in #205
- [x] Companion type scale + 4-pt grid, warm webOS palette  ⟨UI/UX⟩ {M} · #206

**Phase B · Lean Engine** (launcher)
- [x] B1 `onTrimMemory`: drop image caches, hero art and live preview by level  ⟨SWE⟩ {S} · #207
- [x] B2 Back on Home: close cached processes of apps left behind (not the one playing audio)  ⟨SWE⟩ {S} · #207
- [x] B3 Predictive focus: hero art cache, stale decodes skipped, next tile prefetched in the direction of travel (focus memory per row → D1)  ⟨UI/UX·SWE⟩ {M} · #207
- [x] B4 Performance budget in CI: launcher APK size + no heavy deps (ads, analytics, recommendation SDKs)  ⟨DevOps⟩ {S} · #207

**Phase C · Visual completion**
- [ ] C1 README art regenerated in the ONCE brand (`tools/readme-art.py`)  ⟨Creative⟩ {S}
- [x] C2 Desktop player + multi-view windows: old cyan leftovers  ⟨UI/UX⟩ {S} · #208
- [x] C3 Ensō splash + loader on webOS and desktop  ⟨Frontend⟩ {M} · #221
- [x] C3b TV default wallpaper and profile picker still navy/violet/cyan → warm (found on the device pass)  ⟨UI/UX⟩ {S}
- [x] C5 Default wallpapers: Kou's coast, lake and Bromo photos, one per day (1280×720, 680 KB in all)  ⟨Creative⟩ {S}
- [x] C4 ONCE Live artwork: banner, hero and logo replaced with Kou's "live." ensō art  ⟨Creative⟩ {S}

**Phase D · Calm Home**
- [x] D1 Focus memory across rows and after closing sheets  ⟨UI/UX⟩ {S} · #225, #226
- [x] D2 Control Center: tiles update in place (no full rebuild on ◀ ▶)  ⟨SWE⟩ {S} · #225, #226
- [x] D3a Home live preview on a SurfaceView: idle Home went from 132 redraws / 5 s to 0; focus frames 0 slow-UI / 0 slow-draw (TextureView redrew the whole UI per video frame)  ⟨SWE⟩ {S}  (now a TextureView under the fading art: SurfaceView video never showed on Amlogic, so the SurfaceView numbers above are historical; preview waits 900 ms of rest)
- [x] D3 Remaining per-focus allocations (LiveStrip, chips, sheets) from the Gemini audit  ⟨SWE⟩ {M} (frame times unchanged on the stick: the hero preview dominates; the gain is GC churn)
- [~] D4 Find the Remote (a + b shipped; c held: no RSSI for a connected LE remote without scanning): (a) connection + last key press, remote battery, low-battery hint in Control Center; (b) companion "Lost your remote?" turns the phone into a full remote and opens the search screen on TV (the phone vibrates and rings, the remote has no buzzer); (c) hot/cold signal meter only while the search screen is open, no background service. Ships only if the device pass (E2) confirms the stick exposes the remote RSSI  ⟨UI/UX·SWE⟩ {M}

**Phase E · Release 3.5**
- [x] E1 CHANGELOG + version bump to 4.0.0 (versionCode 52)  ⟨DevOps⟩ {S}
- [ ] E2 Mi TV Stick pass: cold start, focus fps, PSS, and whether the connected remote exposes RSSI and battery (gates D4c)  ⟨QA⟩ {S}
  - 2026-12-03, aquaman (Android 9, 1 GB), release build of main after #208 (before #209/#210, which only change colours and the wallpaper), speed-profile compiled: cold start to Home 1.38–1.42 s (3.8.12: 1.27–1.32 s);
    Home PSS 76 MB (3.8.12: 74 MB), 59 MB after a background trim; focus left/right 0 % janky frames, p99 10 ms; no crashes on trim levels. Known regression vs 3.8.12: ~+0.1 s cold start and ~+2 MB PSS (splash + Lean Engine caches), still inside the 1.5 s budget; to be profiled in E4.
  - With the photo wallpapers (#210 branch): Home PSS 74 MB on the same stick.
  - No Bluetooth remote paired on this stick: input is the TV's remote over HDMI-CEC. D4c (hot/cold meter) cannot work with CEC/IR remotes; D4b (phone as backup remote) is the useful part here.
  - A fresh install is interpreted until Android compiles it in the background: first cold start ~5 s. Ship a baseline profile (E4) so new installs start fast.
  - Still to do: a Bluetooth-remote stick for D4c, Android phone, desktop (macOS/Windows/Linux), webOS TV.
  - 2026-12-03, second pass, main + D4 (#228), speed-profile compiled: cold start to Home 1.21–1.36 s (system "Displayed", 3 runs; first pass 1.38–1.42 s). Home PSS 85 MB settled
    (Java 20 MB, native 30 MB, code 22 MB; first pass 76 MB, before the Home live preview #212/#214 and the films); a RUNNING_LOW trim did not lower it. Dock left/right with the
    live preview playing behind it: 71 % janky, p90 28 ms, p99 48 ms (not comparable with the first pass, which had no preview). Profile E4: PSS +9 MB and the preview's frame cost.
  - The stick now has a **Xiaomi RC** paired over BLE: it shows as an external input device and a bonded LE device, but reports no battery (getBatteryLevel -1) and
    no RSSI while connected, so D4c stays held; D4a shows its connection and last press.
- [~] E4 Baseline profile for the launcher + profile the +0.1 s / +2 MB vs 3.8.12  ⟨SWE⟩ {M} · #230 (open: a fresh-install cold-start timing; the +0.1 s is gone, warm-profile cold start 1.21–1.36 s in E2)
  - Baseline profile: 1,741 methods / 723 classes from the stick's real ART profile (tools/art_profile_to_baseline.py), shipped as assets/dexopt/baseline.prof with
    profileinstaller 1.3.1; the install broadcast returns result=1 on the stick. A true fresh-install timing needs an uninstall (or root for `compile --reset`), not done on the user's launcher.
  - PSS: Home settles at 85 MB (E2) vs 76 MB in the first pass; the difference is the Home live preview. Same session: Home with the preview playing 97.5 MB peak,
    75.8 MB once it stopped (the first-pass level). Its player is already 360p / 1.2 Mbit/s / short buffers.
  - Apps screen: frames were GPU-fill bound (UI thread < 2 ms, ~48 ms to frame complete) because the full-screen hero art kept drawing under the 98 % opaque scrim.
    Hiding the hero once the scrim is up: left/right 95 % → 8 % janky, p50 29 → 12 ms, p90 38 → 16 ms. Tile elevation was not the cause (no change without it).
- [ ] E3 Release  ⟨DevOps⟩ {S}

**Phase F · ONCE Settings** (diary 2026-12-03)
- [x] F1 Bluetooth: scan, pair, forget, battery, all inside ONCE  ⟨SWE⟩ {M}
- [x] F2 Wi-Fi: status, network list and signal in ONCE style; connect via the system panel where Android 10+ forbids it  ⟨SWE⟩ {M}
- [x] F3 Display, sound, date/time, storage: ONCE screens over the allowed APIs, deep links for the rest  ⟨UI/UX⟩ {M}

**Phase G · Motion films**
- [ ] G1 `motion/` Remotion project: ensō splash film (1.75 s) from the same geometry as Enso.java  ⟨Creative⟩ {M}
- [ ] G2 "Siaran tidak dapat diakses" slate film (loop), replaces the static error card  ⟨Creative⟩ {S}
- [ ] G3 Play the films on capable devices, keep native animation on 1 GB sticks if decoding costs too much  ⟨SWE⟩ {S}

**Phase H · ONCE 000**
- [ ] H1 Channel 000 "ONCE" first in every list: calm slate with clock, weather and guide  ⟨SWE⟩ {M}
- [ ] H2 Room for a real ONCE stream later (same number)  ⟨SWE⟩ {S}

**Phase I · One server**
- [x] I1 Sentinel writes `live.m3u` + `servers.json` (live-only, de-duplicated) to GitHub Pages  ⟨DevOps⟩ {M}
- [ ] I2 `server-once.kousozo.tech` → Pages (DNS by Kou): Pages on (Actions deploy from the Sentinel) and custom domain set in the repo; waiting for the DNS record to go live  ⟨DevOps⟩ {S}
- [x] I3 Apps call the one URL; the old sources become fallback only  ⟨SWE⟩ {S}

**Phase J · Native transitions**
- [x] J1 Launch from the tile, timed to the real first frame: scope changed after device measurement to the system clip reveal from the focused (scaled) tile; the drawn spring zoom with colour + banner was measured slower on the 1 GB stick and dropped  ⟨UI/UX·SWE⟩ {M} · #211
- [x] J2 Return to Home: the tile settles back in  ⟨UI/UX⟩ {S} · overlay shrinks back into the tile, 21 % janky p90 32 ms on the stick

## 🔵 ENGINEERING HEALTH (continuous)

- [x] #100 Release pipeline: one version source, tests before publish, Dependabot (#146)  ⟨DevOps·QA⟩
- [x] #57 Android lint in CI + website bundle check on PRs & main (#146)  ⟨QA·CTO⟩
- [x] #95 Split `Home.java` / `IptvServer.kt` (`DockGrid` & `ServerPages` in #160; focus navigation math, `RemoteController.java` & `ServerRelay.kt` in #162)  ⟨CTO⟩
- [x] #98 Now/Next/Later EN/ID roadmap & release cadence (#146)  ⟨CEO⟩
- [x] #44 Docs & issue template audit (`config.yml`, `channel.yml`, `feature_request.yml`, `README`, `SECURITY.md`) · merged in #161
- [x] Debian / Ubuntu (`.deb`) desktop packaging (`TahoeTV-linux-amd64.deb`), Linux OTA asset, Chromium/Chrome `--app` & `xdg-open` launch, and web/docs (#163)  ⟨DevOps·UI/UX⟩

## ⚪ LATER (parked, not closed)

#62 · #61 · #50 · #39 · #38 · #40 · #26 · #49 · #52 · #53 · #54 · #47 · #48 · #51 · #36 · #32/#33 (`help wanted`, upstream)

- [x] Direct in-app MPEG-DASH (`.mpd`) & DRM (`ClearKey`, `Widevine`, `PlayReady`) playback across `:core`, `:launcher`, `:companion`, and `:desktop` (`HlsProxy.wrapDash`, `DashToHls`, `CencDecrypt`, ExoPlayer Media3 `DrmSessionManager`, `ServerRelay`, Shaka WebPlayer)  ⟨CTO·SWE⟩ {L}

## ✅ Done this session (for context)

- `#37 #44 #63 #88 #95` closed · `#158 #159 #160 #161 #162 #163` merged · **`v3.3.1`** (code `27`) mobile crash fix released · Direct in-app DASH/DRM support + real-device verification on Mi TV Stick (`192.168.18.52`) and macOS Intel (`x86_64`)
- Open PRs: `feat/dash-drm-playback`
