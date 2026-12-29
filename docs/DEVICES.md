# Perangkat dan remote yang dikenal ONCE

Semua datanya ada di satu berkas: [`core/src/main/resources/packs/devices.json`](../core/src/main/resources/packs/devices.json).
Aplikasi TV memakainya untuk menggambar remote yang tepat (Setelan → Perangkat → Kenali remote, dan halaman pertama saat ONCE
baru dipasang), untuk menyebut nama perangkatnya, dan untuk log TV. Aplikasi HP memakainya untuk menamai TV yang ditemukan.

ONCE berjalan di Android TV dan Google TV mana pun, juga yang tidak ada di daftar ini. TV yang tidak dikenal memakai gambar
remote umum, dan pemiliknya bisa memilih gambar lain (tahan OK di halaman Kenali remote).

## Daftar perangkat

"Diuji langsung" berarti dicoba di perangkat aslinya. "Dilaporkan pengguna" berarti ada pengguna yang memakainya dan
memberi kabar. "Seharusnya jalan" berarti sistemnya Android TV atau Google TV, tetapi belum ada yang melapor. Gambar remote
dibuat dari foto produk, jadi letak tombolnya bisa berbeda sedikit di model atau negara lain.

| Perangkat | Bentuk | Gambar remote | Cara dikenali | Status |
| --- | --- | --- | --- | --- |
| Mi TV Stick | Stick | Xiaomi | `MiTV-AESP0` | Diuji langsung |
| Xiaomi TV Stick 4K | Stick | Xiaomi | `MiTV-AYFR0` | Seharusnya jalan |
| Xiaomi TV Stick 4K (Gen 2) | Stick | Xiaomi (4 apps) | `MiTV-AFMU1` | Seharusnya jalan |
| Xiaomi TV Stick | Stick | Xiaomi (4 apps) | `MiTV-AXTU0` | Seharusnya jalan |
| Mi Box 3 | Box | Xiaomi | `MIBOX3` | Seharusnya jalan |
| Mi Box S | Box | Xiaomi | `MIBOX4` | Seharusnya jalan |
| Xiaomi TV Box S (Gen 2) | Box | Xiaomi (4 apps) | `MiTV-AFKR0` | Seharusnya jalan |
| Xiaomi TV Box S (Gen 3) | Box | Xiaomi (4 apps) | `MiTV-AFMU0` | Dilaporkan pengguna |
| Xiaomi Smart Projector | Proyektor | Xiaomi (4 apps) | `C025RGN`, `C045RGN`, `MiProj*` | Seharusnya jalan |
| Xiaomi TV | TV | Xiaomi (4 apps) | `MiTV*`, `MITV*` | Dilaporkan pengguna |
| Chromecast with Google TV | Stick | Chromecast | `Chromecast`, `Chromecast HD` | Seharusnya jalan |
| Google TV Streamer | Box | Google TV Streamer | `Google TV Streamer` | Seharusnya jalan |
| IndiHome ZTE B860H | STB | IndiHome (ZTE) | `B860H*` | Dilaporkan pengguna |
| IndiHome ZTE B866F | STB | IndiHome (ZTE) | `B866F*` | Seharusnya jalan |
| IndiHome Fiberhome HG680 | STB | IndiHome (Fiberhome) | `HG680*` | Dilaporkan pengguna |
| MyRepublic ZTE B866V2FA | STB | IndiHome (ZTE) | `B866V2FA*` | Seharusnya jalan |
| Mola Polytron Streaming | Box | Mola Polytron | `PDBM11*` | Seharusnya jalan |
| Polytron Smart Box | Box | Mola Polytron | `PDB-*` | Seharusnya jalan |
| Akari Smart Box | Box | Mola Polytron | `AX-115ATV`, `AX-117ATV` | Seharusnya jalan |
| Polytron Smart TV | TV | Polytron | merek `polytron`, `POLYTRON 2K`, `POLYTRON 4K`, `POLYTRON2K`, `POLYTRON4K` | Seharusnya jalan |
| NVIDIA SHIELD TV | Box | NVIDIA SHIELD | `SHIELD Android TV` | Seharusnya jalan |
| onn. Google TV | Box | Google TV | merek `onn` | Seharusnya jalan |
| realme Google TV Stick | Stick | Google TV | merek `realme`, `4K Google TV Stick` | Seharusnya jalan |
| realme Smart TV | TV | Google TV | merek `realme` | Seharusnya jalan |
| Mecool | Box | Google TV | merek `mecool` | Seharusnya jalan |
| Homatics Box | Box | Google TV | merek `homatics` | Seharusnya jalan |
| Nokia Streaming Box | Box | Google TV 123 | `Nokia Streaming*` | Seharusnya jalan |
| Sony BRAVIA | TV | Sony BRAVIA | merek `sony`, `BRAVIA*` | Seharusnya jalan |
| TCL Android TV / Google TV | TV | TCL | merek `tcl`, merek `iffalcon`, `BeyondTV*` | Dilaporkan pengguna |
| Toshiba Smart TV | TV | Google TV 123 | merek `toshiba` | Dilaporkan pengguna |
| Changhong Google TV | TV | Google TV 123 | merek `changhong`, merek `chiq` | Seharusnya jalan |
| Coocaa / Skyworth | TV | Google TV 123 | merek `coocaa`, merek `skyworth` | Seharusnya jalan |
| Sharp AQUOS | TV | Google TV 123 | merek `sharp`, `AQUOS*` | Seharusnya jalan |
| Aqua / Haier | TV | Google TV 123 | merek `aqua`, merek `haier`, `AQUA *`, `Haier *` | Seharusnya jalan |
| Philips Android TV | TV | Google TV 123 | merek `philips`, merek `tpv`, merek `tp vision` | Seharusnya jalan |
| Hisense Google TV | TV | Google TV 123 | merek `hisense` | Seharusnya jalan |
| Panasonic Android TV | TV | Google TV 123 | merek `panasonic` | Seharusnya jalan |
| Aiwa Google TV | TV | Google TV 123 | merek `aiwa`, `AIWA*` | Seharusnya jalan |
| XGIMI | Proyektor | XGIMI | merek `xgimi` | Seharusnya jalan |
| Anker Nebula | Proyektor | Android TV | merek `anker`, merek `nebula` | Seharusnya jalan |
| BenQ | Proyektor | Android TV | merek `benq`, `QS01` | Seharusnya jalan |
| Epson | Proyektor | Android TV | merek `epson` | Seharusnya jalan |
| Fire TV | Stick | Fire TV | merek `amazon`, `AFT*` | Belum diuji |
| TV box (X96, T95, TX3, H96, MXQ) | Box | TV box (X96, T95, TX3) | `X96*`, `T95*`, `TX3*`, `TX6*`, `H96*`, `MXQ*`, `Q96*`, `HK1*`, `A95*` | Belum diuji |

## Menambah perangkat

1. Cari nama yang dilaporkan Android: `adb shell getprop ro.product.manufacturer` dan `adb shell getprop ro.product.model`.
   Nama yang sama ada di log TV, baris "Perangkat". Google juga menerbitkan
   [daftar perangkat resminya](https://storage.googleapis.com/play_public/supported_devices.html).
2. Tambahkan satu baris di `devices`:

   ```json
   {"id": "merek-model", "brand": "Merek", "name": "Nama di kardusnya", "form": "tv", "remote": "gtv", "makers": ["merek"], "models": ["MODEL-1", "KELUARGA*"], "status": "users"}
   ```

   - `form`: `tv`, `stick`, `box`, `stb`, atau `projector`.
   - `models`: nama persis, atau awalan dengan `*`. Nama persis selalu menang.
   - `makers`: huruf kecil semua. Pakai kalau semua produk merek itu memakai remote yang sama, atau kalau nama modelnya
     terlalu umum (banyak merek menjual TV bernama "Smart TV").
   - `status`: `tested`, `users`, `should` (bawaan), atau `untested`.
3. Tambahkan barisnya di tabel atas, lalu jalankan `./gradlew :core:test --tests '*DeviceBookTest'`.

## Menambah remote

Remote ditulis per baris tombol, dari atas ke bawah. Ukurannya milimeter, jadi bisa diukur langsung dengan penggaris.

```json
"contoh": {"name": "Merek", "link": "bt", "size": [40, 150], "round": 12, "body": "#26282C", "ring": 30, "key": 9,
  "rows": [[10, "power . input"], [40, "ring"], [64, "back home menu"], [76, "netflix~ youtube~"], [95, "vol:22 . ch:22"]]}
```

- `size`: lebar dan tinggi. `round`: lengkung sudut. `body`: warna badan. `ring`: garis tengah lingkaran arah. `key`: garis
  tengah tombol. `link`: `bt` atau `ir`. Boleh juga `keys`, `ink`, dan `ringfill` untuk warna tombol, lambang, dan lingkaran.
- Tiap baris berisi jarak dari atas dan nama tombolnya, dibagi rata selebar remote. `.` mengosongkan satu tempat, `nama~`
  tombol lebar, `ring` lingkaran arah dengan OK di tengah, `vol:22` dan `ch:22` tombol naik-turun setinggi 22 mm.
- `"side": [32, 24]` menaruh tombol volume di sisi kanan.

Tesnya memastikan tidak ada tombol yang keluar dari badan remote atau bertumpuk.

## Menambah tombol

Tombol yang belum dikenal muncul di halaman Kenali remote sebagai "kode 190/183": kode tombol Android, lalu kode pindainya.
Kode itu juga tercatat di log TV, baris "Remote". Tambahkan di `keys`:

```json
"guide": {"codes": [172], "glyph": "guide", "help": "guide"}
```

- `codes`: kode [KeyEvent](https://developer.android.com/reference/android/view/KeyEvent). Satu kode hanya milik satu tombol.
- Lambangnya salah satu dari `glyph` (path SVG 24 × 24 di `glyphs`), `text`, `app` (id dari
  [`apps.json`](../core/src/main/resources/packs/apps.json)), atau `fill` (tombol warna).
- `help`: teks `rk.<help>` yang menjelaskan fungsinya. Pakai `tv` kalau TV memegang tombol itu sendiri, dan `free` kalau ONCE
  belum memakainya. Teks baru ditambahkan di `I18nTv.kt` dan di semua berkas `core/src/main/resources/i18n/`.

## Menambah aplikasi ke paket ikon

Aplikasinya ada di [`core/src/main/resources/packs/apps.json`](../core/src/main/resources/packs/apps.json): `id`, `name`, `kind`,
`pkgs` (nama paket), `names` (nama lain, huruf kecil), warna `a`, `b`, `ink`, `hue`, dan lambangnya (`path` SVG 24 × 24, atau
`mark` 2 sampai 5 huruf). `AppPackTest` memeriksa ukuran lambang dan kontras warnanya di setiap gaya.
