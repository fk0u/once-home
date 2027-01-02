# Third-party notices

## GTA Times Square (MIT)

The tilt steering in `website/public/assets/play.js` (the `tilt` object used by the `drive` layout of the ONCE Arcade
phone controller) is ported from `phone/tilt.js` of [GTA Times Square](https://github.com/pattssun/GTA-Times-Square)
by Patrick Sun. Only the code is used, under the licence below; none of that project's names or assets.

```
MIT License

Copyright (c) 2026 Patrick Sun

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## cleanyourtv (MIT)

The Clean look of the TV home (`launcher/src/main/java/tv/clean/home/CleanHome.java`: header, pills, menus, grid, dock
band, glass highlight, ambient glow, app library and Game Day panel) follows the layout, sizes and colours of
[cleanyourtv](https://github.com/Gathin23/cleanyourtv) by Gathin, re-implemented on ONCE's home. The `clean_ic_*`
drawables in `launcher/src/main/res/drawable/` come from that project. The makers' package names in `debloat-list.txt` and
in `TvAdb.CATALOG` come from its per-model lists (`examples/*/debloat.txt`); the descriptions are ONCE's own. Only that code,
those icons and those package names are used, under the licence below; none of that project's own names.

```
MIT License

Copyright (c) 2026 Gathin

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

## Outfit (SIL Open Font License 1.1)

`launcher/src/main/assets/Outfit.ttf` is the Outfit typeface by the Outfit Project Authors, used under the SIL Open Font
License 1.1; the full licence is in `launcher/src/main/assets/OFL-Outfit.txt`.

`OnceSans.ttf` and `OnceRound.ttf` in the same folder are one fixed weight of Outfit and of Quicksand, for Android 6 and 7. They
are made by `tools/static_font.py`, carry a new name as the licence asks, and stay under the same licence (`OFL-Outfit.txt` and
`OFL.txt`).

## TheSportsDB

Fixtures and results in the Clean look's Game Day panel come from [TheSportsDB](https://www.thesportsdb.com)'s free API,
read once by the ONCE server and shared with every TV (`server/src/sports.mjs`).
