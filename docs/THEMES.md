# Your own theme

> **Last updated:** 2026-12-23 · **Owner:** [@fk0u](https://github.com/fk0u) · **Applies to:** the next release (4.1)

Everything on the TV can wear colours, light and shapes of your own. There are three ways to make a theme, from easiest to most free:

1. **Pick one.** On the TV: Settings → Display & text → My themes. Eight ready-made ones; the whole screen shows each as you move.
2. **Design one.** Scan the QR code on that page (or tap *Design a TV theme* in the phone app's Profile tab). The editor opens in the browser of any phone or laptop on the same Wi-Fi. Change colours, drag the lights on the preview, pick a layout and a font.
3. **Write the CSS.** The same editor has a CSS tab. You can also download a theme as a `.css` file, change it anywhere, open it again and share it.

*Put on the TV* shows it at once; *Save* keeps it on the TV (up to 12). *Back to the built-in look* brings back the look, font and background you had before.

## The template

```css
@once { name: "Aurora"; layout: flow; }

:root {
  --accent: #7ff0c8;
  --accent-text: #0b2019;
}

body {
  color: #ffffff;
  font-family: outfit;
  background:
    radial-gradient(circle at 12% 8%, #3a5bffb3, transparent 52%),
    linear-gradient(160deg, #0a1030, #06121c);
}

.surface { background: #16233f; backdrop-filter: blur(24px); }
.card { border-radius: 30px; }
.button { background: #7ff0c8; color: #0b2019; border-radius: 45px; }
.focus { outline-color: #7ff0c8; transform: scale(1.06); }
.live { background: #d92d20; }

.greeting { display: block; }
.hero { display: block; }
.channels { display: block; }
.clock { display: block; }
.widgets { display: none; }
```

| Name | What it changes | Values |
|---|---|---|
| `@once` | the theme's name and its Home layout | `layout: dock`, `flow` or `clean` |
| `:root` | accent colour and the text on it | `--accent`, `--accent-text` |
| `body` | text colour, font, background | `quicksand`, `outfit`, `system`, `serif`; one `linear-gradient` or plain colour, plus soft lights as `radial-gradient(circle at X% Y%, colour, transparent SIZE%)` |
| `.surface` | cards, panels and sheets | a colour; `backdrop-filter: blur(…)` makes them glass |
| `.card`, `.button` | corners and button colours | `px` on a 1920 × 1080 screen |
| `.focus` | the ring round the chosen item and how much it grows | `outline-color`, `transform: scale(…)` |
| `.live` | the live badge | a colour |
| `.greeting`, `.hero`, `.channels`, `.clock`, `.widgets` | what Home shows | `display: block` or `none` |

Colours can be `#rgb`, `#rrggbb`, `#rrggbbaa`, `rgb()`, `rgba()`, `white`, `black` or `transparent`. Transparency counts only in the soft lights; every other colour is drawn solid, so text stays readable. For a see-through surface use `backdrop-filter: blur(…)`.

## What is not possible, on purpose

- The TV reads only the names above and says which lines it skipped. There is no `url()`, no script and no web page: a theme from someone else can never load anything or run anything.
- Text that would be too close to its background is lightened or darkened, so a theme can never make the TV unreadable.
- The background is still, soft light, because the smallest TVs ONCE runs on have 1 GB of memory.
- Children's and guest profiles keep the TV's look; themes are made from the main profile.

## In the code

`core/…/MyTheme.kt` reads and writes the CSS and paints the background, `launcher/…/Skin.java` puts it on, `ThemeSheet.java` is the TV page, `ThemeHttp.java` with `assets/web/theme.html` the editor. The editor's address works for an hour and opens nothing but themes.
