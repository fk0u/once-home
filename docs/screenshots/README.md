# Screenshots

| Folder | What | Taken |
|---|---|---|
| [`tv/`](tv/) `01-home` | ONCE Home on a Xiaomi Mi TV Stick (MiTV-AESP0), v4.0.1 | 2026-12-04, `adb exec-out screencap` |
| [`tv/`](tv/) `02`–`07` | Home, apps, Control Centre, Settings, look picker, ONCE Cast; next version | 2026-12-29, the `tv-smoke` job's clean Android TV emulator (`tools/tv-smoke.sh`): nothing personal on them |
| [`web/`](web/) | once.kousozo.tech: landing page (EN, ID), browser player, admin sign-in (1440×900), and the landing page on a phone (390×844) | 2026-12-04, headless Chrome; `home.jpg`, `home-id.jpg` retaken 2026-12-09 (v4.0.3) |
| [`mobile-v4/`](mobile-v4/) | Phone app: home, mini player, channel page, live TV | earlier release |
| [`v3/`](v3/) | Older TV launcher screens (home, guide) | earlier releases |

The website copies these into `public/assets/shots/` at build time (`website/scripts/copy-assets.mjs`).
Desktop screenshots are still missing: add them under `desktop/` (macOS, Windows, Linux).
