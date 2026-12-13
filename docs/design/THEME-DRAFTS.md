# Theme screen drafts (4.0.7 planning)

Each ONCE TV theme restyles the **whole product**, not just a few widgets. Every theme has its own:

- layout
- icon shape
- background
- set of variations

This file is the brief that the Figma drafts follow. The drafts live in the Figma file [ONCE — Theme Screen Drafts](https://www.figma.com/design/b0M24Lv6qXAvMwRvsnOS3g). It has a cover page plus one page per theme. Each theme page holds six 1920×1080 screens and three variations.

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
- **Background:** the focused app's art, blurred and darkened. Without art, an aurora of deep navy and warm amber.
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
- **Type:** SF-like, with menu bar items at 15 px and widget numbers large.
- **Variations:** Sonoma (hills), Sequoia (forest), Night (dark wallpaper).

### Clean: cleanyourtv style
- **Layout:** a greeting and a large clock on the left. Pills for Wi-Fi, Control Center, profile and Settings are on the right. A Game Day panel shows live scores, with an app grid below.
- **Icons:** flat line icons on dark rounded squares with a tinted glow on focus.
- **Background:** a near-black solid with a faint vignette and a coloured glow behind the focused app.
- **Type:** Outfit.
- **Variations:** Game Day off, Light (paper white), Kids.

## Tools used for drafting

- **Figma:** the drafts themselves (this file's sections map one-to-one to its pages).
- **ChatGPT (Codex image generation):** made the wallpapers in [`theme-backgrounds/`](theme-backgrounds/), 1920 px wide JPEGs:
  - tvOS: `tvos-default`, `-day`, `-night` and `-kids`
  - Klasik: `klasik-linen`
  - Ringkas: `ringkas-light` and `-dark`
  - Mac: `mac-hills`, `-forest` and `-night`

  They are original, with no text or logos. The Figma drafts use them as each screen's background. Material and Clean stay on flat colour by design.
- **Gemini (agy):** will review layout, legibility at 3 m, focus visibility and D-pad paths per theme. That review is pending until the Google account behind agy is verified again.
- **Claude:** this brief and the Figma build. Each theme then gets its own implementation PR under `launcher/src/main/java/tv/clean/home/theme/<id>/`, tested on the Mi TV and the LG webOS TV.
