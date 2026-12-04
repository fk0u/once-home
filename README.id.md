<p align="right"><a href="README.md">English</a> · <b>Bahasa Indonesia</b> · <a href="README.zh.md">中文</a></p>

<p align="center"><img src="docs/readme/hero.svg" alt="ONCE di TV dan HP" width="100%"></p>

<h1 align="center">ONCE: One Calm Experience</h1>

<p align="center">
  <b>TV yang tenang dan mudah, untuk seisi rumah.</b><br>
  Beranda dan aplikasi Live TV gratis dan open source untuk Android TV, dengan aplikasi pendamping untuk HP Android,
  macOS, Windows, Debian/Ubuntu, dan LG webOS. Dibuat dan diuji di <b>Xiaomi Mi TV Stick (Android 9, RAM 1 GB)</b>.
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><img alt="Rilis terbaru" src="https://img.shields.io/github/v/release/fk0u/once-home?label=rilis&color=00B8D9"></a>
  <a href="https://github.com/fk0u/once-home/releases"><img alt="Unduhan" src="https://img.shields.io/github/downloads/fk0u/once-home/total?label=unduhan&color=3DDC84"></a>
  <a href="https://github.com/fk0u/once-home/stargazers"><img alt="Bintang" src="https://img.shields.io/github/stars/fk0u/once-home?style=flat&color=F5B301"></a>
  <a href="LICENSE"><img alt="Lisensi GPL-3.0" src="https://img.shields.io/badge/lisensi-GPL--3.0-blue"></a>
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><b>Unduh</b></a> ·
  <a href="https://once.kousozo.tech/?lang=id">Situs web</a> ·
  <a href="https://once.kousozo.tech/watch?lang=id">Nonton di browser</a> ·
  <a href="docs/id/INSTALL.md">Panduan pasang</a> ·
  <a href="docs/id/CONTRIBUTING.md">Kontribusi</a>
</p>

## Apa itu ONCE

ONCE berawal dari proyek iseng karena launcher bawaan TV yang membosankan, penuh iklan, dan susah dipakai orang tua.
Sekarang ONCE adalah beranda TV yang tenang: Live TV berjalan seperti TV biasa (▲ ▼ ganti saluran, jelas "sedang tayang"),
lancar di TV stick 1 GB, dan bebas dipakai, di-fork, dan dikembangkan siapa saja dengan lisensi GPL-3.0.

- **Beranda TV:** ubin bergaya kaca, dock, Launchpad, Pusat Kontrol, jadwal shalat, cuaca, profil keluarga
  (Saya, Tamu, Anak berkunci PIN). Tanpa root, tanpa iklan, tanpa akun.
- **Live TV:** saluran publik gratis dari banyak negara, panduan acara, dan pemilih siaran yang menguji tiap server lalu
  memutar yang terbaik lebih dulu. HLS, DASH, dan DRM (ClearKey, Widevine, PlayReady) di aplikasi.
- **HP jadi remote:** remote lengkap, ketik ke TV, nonton di HP, dan pasang ONCE ke TV lewat Wi-Fi tanpa komputer.
- **Desktop:** Live TV, rekam (DVR), server IPTV rumah untuk VLC/Kodi/TiviMate, serta remote dan cermin layar TV.
- **Di web:** [once.kousozo.tech](https://once.kousozo.tech/?lang=id) dengan pemutar browser untuk saluran HLS terbuka.

## Tangkapan layar

| Launcher TV (Mi TV Stick, v4.0.1) | Situs web |
|---|---|
| ![ONCE Home di Mi TV Stick](docs/screenshots/tv/01-home.jpg) | ![once.kousozo.tech](docs/screenshots/web/home-id.jpg) |
| **Pemutar browser** | **Aplikasi HP** |
| ![Live TV di browser](docs/screenshots/web/watch.jpg) | ![ONCE di HP](docs/screenshots/mobile-v4/01-beranda.jpg) |

## Mulai

| Saya punya… | Unduh | Lalu |
|---|---|---|
| **Android TV / TV box** | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) di HP Android | Buka **ONCE** → **Setup** → pilih TV di Wi-Fi yang sama; **ONCE Home** terpasang otomatis ([langkah](docs/id/INSTALL.md)) |
| **Android TV**, lewat USB / ADB | [`ONCE-Android-TV.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Android-TV.apk) | Pasang di TV (butuh Android TV `leanback`; bukan untuk HP) |
| **HP / tablet Android** | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) | Live TV, remote, dan pemasang TV |
| **Mac** | [`ONCE-macos-arm64.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-arm64.dmg) · [`ONCE-macos-intel.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-intel.dmg) | Pertama kali: klik kanan → **Open** |
| **Windows 10/11** | [`ONCE-windows.msi`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-windows.msi) | Pasang → Live TV |
| **Debian / Ubuntu** (64-bit) | [`ONCE-linux-amd64.deb`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-linux-amd64.deb) | `sudo apt install ./ONCE-linux-amd64.deb` |
| **TV LG webOS** | [`ONCE-webOS.ipk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-webOS.ipk) | Pasang lewat Developer Mode ([webos/](webos/README.md)) |
| **Cuma browser** | — | [once.kousozo.tech/watch](https://once.kousozo.tech/watch?lang=id) |

Mulai v4.0.1 nama file rilis diawali `ONCE-*`. Setiap rilis menyertakan checksum SHA-256 (`SHA256SUMS`) yang dicek aplikasi sebelum memasang pembaruan.

## Privasi

Aplikasi melapor dengan ID perangkat acak, versi aplikasi, platform, versi OS, model perangkat, arsitektur CPU, serta
negara dan bahasa yang dipilih di aplikasi.
Tidak ada nama, e-mail, pelacakan lokasi, atau alamat IP mentah yang disimpan; hanya SHA-256 tanpa salt yang dipotong
dari IP terakhir (alamat IPv4 tetap bisa ditebak dengan mencoba semua alamat). Log audit admin menyimpan alamat IP asli dari percobaan login admin.
Waktu aktif dijumlahkan per hari dan platform dari lamanya koneksi push terbuka, tanpa riwayat per perangkat.
Lihat [docs/ADMIN.md](docs/ADMIN.md).

## Dokumentasi

[INSTALL](docs/id/INSTALL.md) · [ARSITEKTUR](docs/id/ARCHITECTURE.md) · [ROADMAP](docs/id/ROADMAP.md) ·
[KONTRIBUSI](docs/id/CONTRIBUTING.md) · [Situs & dasbor admin](docs/ADMIN.md) · [Sumber saluran](docs/SOURCES.md#bahasa-indonesia) ·
[Keamanan](SECURITY.md#bahasa-indonesia) · [Catatan rilis](CHANGELOG.md)

## Batasan

- **Tanpa root:** asisten sistem, popup volume, dan Pengaturan tidak bisa diganti.
- **Notifikasi dari TV** diblokir firmware RAM kecil; aplikasi HP yang menampilkannya.
- **Tidak meng-host siaran:** saluran berasal dari playlist publik atau URL yang kamu tambahkan. Pemutar browser hanya memutar HLS terbuka.

## Kontribusi

PR dari siapa saja dipersilakan, dalam bahasa Indonesia, Inggris, atau 中文: terjemahkan aplikasi, tambah saluran negaramu,
ambil [`good first issue`](https://github.com/fk0u/once-home/labels/good%20first%20issue), atau laporkan bug dengan **Kirim log**
di aplikasi. Mulai dari [docs/id/CONTRIBUTING.md](docs/id/CONTRIBUTING.md). Kabar layanan: [ONCE di WhatsApp](https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n).

## Lisensi

[GPL-3.0](LICENSE) © Al-Ghani ([@fk0u](https://github.com/fk0u)) dan kontributor. Kredit lengkap di [README bahasa Inggris](README.md#credits--license).
