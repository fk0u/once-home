# Theme screen drafts (4.0.7 planning)

Last updated: 2026-12-15 · Owner: ONCE design

Each ONCE TV theme restyles the **whole product**, not just a few widgets. Every theme has its own:

- layout
- icon shape
- background
- set of variations

This file is the brief that the Figma drafts follow. The drafts live in the Figma file [ONCE — Theme Screen Drafts](https://www.figma.com/design/b0M24Lv6qXAvMwRvsnOS3g). It has a cover page plus one page per theme. Each theme page holds six 1920×1080 screens and three variations, plus one archived Home v2 frame, dimmed and labelled ARSIP.

## Screens every theme draws

| # | Screen | What it must show |
|---|--------|-------------------|
| 1 | Home | Greeting and clock, focused app, apps, "on now" channels (when the theme shows them) |
| 2 | App library | Every installed app, with search, sort and the focused-app action |
| 3 | ONCE Live guide | Channel list, now/next, categories, a preview of the focused channel |
| 4 | Player overlay | Channel info, progress, latency/source, quick actions |
| 5 | Control Center | Power, sleep timer, Wi-Fi, Bluetooth, volume, quick tiles |
| 6 | Settings | Side menu, one section open (Display & text, with the theme picker) |

## Themes

### tvOS (default): liquid glass
- **Layout:** an editorial hero over the full-bleed artwork of the focused app. A glass dock of wide banners sits at the bottom. Widgets (weather, date, prayer) are on the right.
- **Icons:** wide 16:9 banners with large rounded corners (28 px). The focused banner lifts and gets a soft glow.
- **Background:** the focused app's art, darkened with a flat scrim. The blur is baked into the artwork ahead of time, never computed live, to stay inside the 1 GB RAM budget. Without art, an aurora of deep navy and warm amber.
- **Type:** Quicksand. Eyebrows are spaced caps.
- **Variations:** Day (lighter glass), Night (darker, warmer), Kids (larger banners, no hero text).

### Material: Material 3 Expressive
- **Layout:** a large tonal hero card on the left and a mixed-shape app grid on the right. Rows mix circles, squircles and pill-shaped cards.
- **Icons:** round and "cookie" shapes on tonal containers. The focused item morphs to a larger shape.
- **Background:** a flat tonal surface taken from the wallpaper colour (dynamic colour). No blur.
- **Type:** a bold display size for the clock, and rounded sans for the rest.
- **Variations:** Dynamic colour (teal wallpaper shown), Monochrome, High contrast.

### Klasik: Apple TV 2013
- **Layout:** a poster shelf on top (channels, with a mirror reflection), then a grid of glossy coloured tiles (5 per row). Text is at the top left, the clock at the top right.
- **Icons:** small rectangular tiles with a glossy top highlight. Each tile has a brand colour and a white glyph.
- **Background:** a black-to-graphite gradient with a reflective floor line.
- **Type:** a thin sans for headers and a medium weight for tile labels.
- **Variations:** Linen (grey linen texture), Black, Blue (the 2012 blue, with focus on the shelf).

### Ringkas: One UI compact
- **Layout:** a dense home. There is a row of rounded channel cards, then a grid of 6 apps per row. Below that, an optional widget strip in One UI cards.
- **Icons:** squircle app icons with the label underneath. Focus is a thick outline ring.
- **Background:** a soft gradient with blurred blobs. Cards are opaque at 90 %.
- **Type:** a One UI–like sans with a large clock.
- **Variations:** Light (the default), Dark, Colourful (pastel cards, no widgets).

### Mac: Sonoma / Sequoia desktop
- **Layout:** a desktop with widgets in the top-left grid (weather, calendar, prayer, now playing). A menu bar runs along the top. A centred Dock of square icons sits at the bottom. The app library is a Launchpad: a full-screen icon grid with pages and a search field.
- **Icons:** macOS-style squircles (22 % corner radius) with depth and a shadow.
- **Background:** a large landscape wallpaper (dunes, ocean, hills).
- **Type:** SF-like, with menu bar items at 24 px on TV (15 px on a real Mac is too small at 3 m) and widget numbers large.
- **Variations:** Sonoma (hills), Sequoia (forest), Night (dark wallpaper).

### Clean: cleanyourtv style
- **Layout:** a greeting and a large clock on the left. Pills for Wi-Fi, Control Center, profile and Settings are on the right. A Game Day panel shows live scores, with an app grid below.
- **Icons:** flat line icons on dark rounded squares with a tinted glow on focus.
- **Background:** a near-black solid with a faint vignette and a coloured glow behind the focused app.
- **Type:** Outfit.
- **Variations:** Game Day off, Light (paper white), Kids.

## v2: content-first Home (opt-in)

**Decision:** version 1, the six screens and three variations per theme above, is the default for every theme. v2 is opt-in: when the user turns on **Content first** (Settings → Display & text, pref `content_first`), Home switches to that theme's v2 frame. tvOS keeps Home's own hero: ONCE Live leads with its preview and a Watch button that opens it, the "on now" channel cards always show, and widgets step aside. The other five themes get their own v2 screen, `FirstHome` (native D-pad focus, laid out on the frames' 1920×1080 grid): Mac shows the menu bar, the desktop widgets, an ONCE Live window with category sidebar and "Up next", and the Dock; Ringkas shows the clock, a continue-watching card, live and weather cards, "on now" cards and app chips; Material shows the top tabs, a rotating hero banner, Material 3 Expressive shaped app icons and "on now" cards; Clean shows the clock and status line, a hero card, the Game Day column and numbered "on now" cards; Classic shows a poster shelf with reflections over a grid of glossy tiles. The v2 frames stay in Figma, labelled ARSIP, as the reference for that mode.

**v1 in the app:** with Content first off, Mac, Ringkas and Material draw their v1 Home frame through `FirstHome` (Mac: menu bar, desktop widgets with "on now", the Dock that magnifies; Ringkas: big clock, channel cards, squircle apps, One UI widgets; Material: the tonal clock card, mixed-shape apps, the "All apps" pill and the nav pill). tvOS, Classic and Clean keep Home's own v1 layout, which already follows their frames. Every theme also draws known apps (ONCE Live, YouTube, Netflix, Spotify, Vidio, Prime Video, Disney+, Karkade, Music, browsers, Settings) in its own icon language (`ThemeArt`): tvOS wide colour banners, Material tonal circles, Classic glossy tiles, Ringkas and Mac squircles, Clean line glyphs with the name on dark tiles. Other apps keep their own artwork; in Mac and Ringkas they become squircle icons of their own icon, as before. Settings → Display & text → App icons switches the known apps back to their own banners (Mac and Ringkas still show icons, since that is their look).

**Wallpaper:** by default each theme shows its own background: the drawn navy and amber aurora (tvOS), a drawn flat tonal surface per Material variation, the Ringkas pastel light photo, the Mac Sonoma hills photo and the drawn Clean black with a red glow; variations with a photo in Figma (tvOS Day/Night/Kids, Mac Sequoia/Night, Ringkas Dark/Colourful) keep it. Classic keeps its solid low-power stage and never shows a wallpaper. Settings → Display & text → Wallpaper picks **Follows the theme**, **My photos** (sent with "Wallpaper TV" in the phone remote; the newest shows at once) or **Daily photo** (the free daily photo plus the phone's photos). A guest Home always follows the theme.

The idea behind v2: the first drafts read as wireframes: icons and colour blocks, with no programmes on screen, and most themes repeated the same clock → app row → widgets pattern. Each theme's page got a **Home v2 — content-first** frame below the originals. In each one, real programme art leads, and each theme gets its own use pattern:

| Theme | Home v2 pattern |
|---|---|
| tvOS | A full-bleed top shelf shows the focused app's content (the ONCE Live drama now on air), with the app row on top of it and "Lanjutkan" peeking below. |
| Material | Google TV-style tabs, a hero carousel card (a live Liga 1 match), a row of expressive app shapes and a "Sedang tayang" row. |
| Klasik | Five posters on the top shelf, one over each tile column so ↑/↓ keeps the column, and a 5 × 2 glossy tile grid. |
| Ringkas | A strict 6-column grid: a large "Lanjut tonton" card, a live card, a passive weather and prayer card, a channel row and a compact app row. |
| Mac | The desktop opens with an ONCE Live window (sidebar, live video, "Berikutnya"), darker glass widgets, and a Dock with a white focus ring. |
| Clean | Game Day becomes the content: a featured live match, a passive list of the day's matches, and "Sedang tayang" along the bottom. Apps live behind the Pustaka pill. |

Rules from the Codex (ChatGPT) review, which also apply to version 1:
- Content text is at least 26 px at 1080p; 30 px is the target. Text is white or near-white over dark scrims. System chrome, such as the Mac menu bar, may stay smaller, but no smaller than 24 px.
- Text and focusable UI sit inside the 5 % safe area: 96 px at the sides and 54 px at the top and bottom. Artwork and backgrounds may bleed to the screen edges.
- Focus is always a solid white ring. The selected tab and the live chip use other treatments, so they never read as focus.
- Rows share columns, so D-pad ↑/↓ is predictable. Widgets are passive and never take focus.

ChatGPT image generation made the programme art in [`content-art/`](content-art/):
- `t1`–`t10`: 16:9 thumbnails
- `p1`–`p6`: 2:3 posters
- `h1`–`h3`: hero key art

Every piece is original and fictional, with no text, logos or real people. It is placeholder content for the drafts and does not ship in the app.

## Tools used for drafting

- **Figma:** the drafts themselves (this file's sections map one-to-one to its pages).
- **ChatGPT (Codex image generation):** made the wallpapers in [`theme-backgrounds/`](theme-backgrounds/), 1920 px wide JPEGs:
  - tvOS: `tvos-default`, `-day`, `-night` and `-kids`
  - Klasik: `klasik-linen`
  - Ringkas: `ringkas-light` and `-dark`
  - Mac: `mac-hills`, `-forest` and `-night`

  They are original, with no text or logos. The Figma drafts use them as each screen's background. Material and Clean stay on flat colour by design.
- **Codex (ChatGPT):** reviewed the first drafts for legibility at 3 m, focus visibility, the 5 % safe area and D-pad paths. Its findings, listed under v2, still apply when version 1 is implemented.
- **Gemini (agy):** the same review is still pending. agy keeps asking to re-verify its Google account before it runs.
- **Claude:** this brief and the Figma build. Each theme then gets its own implementation PRs: Android under `launcher/src/main/java/tv/clean/home/theme/<id>/`, tested on the Mi TV, and webOS under `webos/`, tested on the LG TV.

## Material Flow (replaces Material)

Material is gone; **Material Flow** takes its place (pref id stays `material`, so nobody loses their choice). It follows the six Material Flow drafts and feels like a Pixel on current Android: a deep plum surface with soft pink, violet and peach blobs; the selected tab and the main button in lilac; the profile in a peach circle; Outfit as the default font (close to Google Sans); an expressive spring when focus lands.

- **One Home** (Content first does not apply, and its switch is hidden in this look): the ONCE mark and the tab pill (For you, Live, Apps, Library); search, Control Center, profile, and the clock with the date and weather under it (Pixel's At a glance). The hero is the v1 banner: a wide blob with LIVE · category, the programme (or "Live on <channel> right now"), how long is left with a progress line, Watch (or Continue for the channel watched last) and Details, and the channel's picture in a blob; it fades to the next channel every 12 s. Then "Favourite apps" as the apps' real TV banners (sized to fit up to seven), "On now" (or "Pick up where you left off" after watching) and "More channels", with the programme and its progress on each card when the guide knows it. No channels yet: the hero says so and opens Live.
- **All apps:** eight to a row, every app's real icon masked to a Material 3 Expressive shape (circle, cookies, clover, sunny, squircle), as the Pixel launcher does.
- **Settings and search:** the plum surface with blobs; Settings' sections get coloured blob icons and a lilac focus.
- One palette: the Material variations (dynamic colour, monochrome, high contrast) are removed, and the App icons option is hidden in this look.
- The detail page of the drafts has no counterpart (ONCE has no film catalogue); the draft's bell opens Control Center, as there is no notification list.

