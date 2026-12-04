<p align="right"><a href="README.md">English</a> · <b>Bahasa Indonesia</b> · <a href="README.zh.md">中文</a></p>

<p align="center"><img src="docs/readme/hero.svg" alt="ONCE di TV dan HP" width="100%"></p>

<h1 align="center">ONCE: One Calm Experience</h1>

<p align="center">
  <b>Layar utama TV yang tenang dan TV live gratis untuk seluruh keluarga.</b><br>
  Open source. Tanpa iklan, tanpa akun, tanpa root. Lancar di TV stick Android 1 GB.
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><img alt="Rilis terbaru" src="https://img.shields.io/github/v/release/fk0u/once-home?label=rilis&color=00B8D9"></a>
  <a href="https://github.com/fk0u/once-home/actions/workflows/pr.yml"><img alt="Cek PR" src="https://img.shields.io/github/actions/workflow/status/fk0u/once-home/pr.yml?label=cek"></a>
  <a href="https://github.com/fk0u/once-home/releases"><img alt="Unduhan" src="https://img.shields.io/github/downloads/fk0u/once-home/total?label=unduhan&color=3DDC84"></a>
  <a href="LICENSE"><img alt="Lisensi: GPL-3.0" src="https://img.shields.io/badge/lisensi-GPL--3.0-blue"></a>
  <img alt="9 bahasa" src="https://img.shields.io/badge/bahasa-9-9B5DE5">
</p>

<p align="center">
  <a href="https://github.com/fk0u/once-home/releases/latest"><b>Unduh</b></a> ·
  <a href="https://once.kousozo.tech/?lang=id">Situs</a> ·
  <a href="https://once.kousozo.tech/watch?lang=id">Tonton di browser</a> ·
  <a href="docs/id/INSTALL.md">Panduan pasang</a> ·
  <a href="docs/id/CONTRIBUTING.md">Berkontribusi</a>
</p>

---

## Daftar isi

- [Kenapa ONCE](#kenapa-once)
- [Fitur](#fitur)
- [Tangkapan layar](#tangkapan-layar)
- [Pasang](#pasang)
- [Mulai cepat](#mulai-cepat)
- [Cara kerja](#cara-kerja)
- [Build sendiri](#build-sendiri)
- [Dokumentasi](#dokumentasi)
- [Privasi](#privasi)
- [Batasan](#batasan)
- [Berkontribusi](#berkontribusi)
- [Lisensi dan kredit](#lisensi-dan-kredit)

## Kenapa ONCE

Launcher bawaan TV penuh iklan dan membingungkan orang tua. ONCE menggantinya dengan layar utama yang tenang, dan
membuat TV live terasa seperti TV biasa: ▲ ▼ ganti saluran, dan layar menampilkan acara yang sedang tayang.

ONCE dibuat dan diuji di **Xiaomi Mi TV Stick (Android 9, RAM 1 GB)**, jadi tetap lancar di perangkat sederhana.

## Fitur

| | |
|---|---|
| 🏠 **Layar utama TV** | Ubin kaca, dock, Launchpad dan Pusat Kontrol. Tiga tampilan: Modern, Compact, Classic. |
| 📺 **TV live gratis** | Saluran publik dari banyak negara, jadwal acara, dan pemilih siaran yang menguji tiap server lalu memutar yang terbaik. HLS, DASH dan DRM (ClearKey, Widevine, PlayReady). |
| 👨‍👩‍👧 **Profil keluarga** | Saya, Tamu, dan Anak yang dikunci PIN dengan aplikasi dan saluran pilihan. |
| 🕌 **Pengingat ibadah** | Jadwal shalat harian untuk Islam. Doa harian plus ibadah Minggu/Misa untuk Kristen dan Katolik. Pengingat ibadah harian untuk Buddha dan Hindu. Atau tanpa pengingat. |
| 📱 **HP jadi remote** | Remote lengkap, mengetik di TV, TV live di HP, dan memasang ONCE ke TV lewat Wi-Fi tanpa komputer. |
| 🖥️ **Aplikasi desktop** | TV live, rekam (DVR), server IPTV rumah untuk VLC/Kodi/TiviMate, remote TV dan mirroring. |
| 🌐 **Di browser** | [once.kousozo.tech/watch](https://once.kousozo.tech/watch?lang=id) memutar saluran HLS terbuka tanpa instal apa pun. |
| 🌍 **9 bahasa** | English, Bahasa Indonesia, 中文, العربية, हिन्दी, 한국어, 日本語, Русский, Español. |
| 🛡️ **Pembaruan aman** | APK rilis disertai checksum SHA-256. Admin bisa memblokir versi lama, lalu TV menampilkan layar pembaruan. |

## Tangkapan layar

<table>
  <tr>
    <td width="50%"><img src="docs/screenshots/tv/01-home.jpg" alt="ONCE Home di Mi TV Stick"><br><sub>Layar utama TV · Mi TV Stick · v4.0.1</sub></td>
    <td width="50%"><img src="docs/screenshots/web/home-id.jpg" alt="Situs once.kousozo.tech"><br><sub>Situs · once.kousozo.tech</sub></td>
  </tr>
  <tr>
    <td><img src="docs/screenshots/web/watch.jpg" alt="TV live di browser"><br><sub>Pemutar browser · /watch</sub></td>
    <td><img src="docs/screenshots/mobile-v4/01-beranda.jpg" alt="Aplikasi ONCE di HP"><br><sub>Aplikasi HP</sub></td>
  </tr>
</table>

## Pasang

Semua file ada di [rilis terbaru](https://github.com/fk0u/once-home/releases/latest).

| Perangkat | File | Langkah berikutnya |
|---|---|---|
| **Android TV / TV box** (disarankan) | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) di HP Android | Buka **ONCE** → **Pasang** → pilih TV. ONCE Home terpasang sendiri. [Langkah](docs/id/INSTALL.md#pasang-dari-hp) |
| **Android TV**, lewat komputer | [`ONCE-Android-TV.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Android-TV.apk) | `adb install ONCE-Android-TV.apk` |
| **HP atau tablet Android** | [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) | Pasang lalu buka |
| **Mac** | [`ONCE-macos-arm64.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-arm64.dmg) · [`ONCE-macos-intel.dmg`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-macos-intel.dmg) | Pertama kali: klik kanan → **Open** |
| **Windows 10/11** | [`ONCE-windows.msi`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-windows.msi) | Jalankan installer |
| **Debian / Ubuntu** | [`ONCE-linux-amd64.deb`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-linux-amd64.deb) | `sudo apt install ./ONCE-linux-amd64.deb` |
| **TV LG webOS** | [`ONCE-webOS.ipk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-webOS.ipk) | Pasang lewat Developer Mode ([webos/](webos/README.md)) |
| **Browser** | tidak perlu | Buka [once.kousozo.tech/watch](https://once.kousozo.tech/watch?lang=id) |

Cek unduhan dengan checksum rilis:

```bash
FILE=ONCE-Phone-and-Tablet.apk   # APK yang ingin dicek
curl -LO https://github.com/fk0u/once-home/releases/latest/download/$FILE
curl -LO https://github.com/fk0u/once-home/releases/latest/download/SHA256SUMS
shasum -a 256 -c SHA256SUMS --ignore-missing
```

`SHA256SUMS` mencakup file APK. Paket webOS punya `ONCE-webOS.ipk.sha256` sendiri.

## Mulai cepat

1. Pilih bahasa, negara dan kota saat pertama kali menyala.
2. Tekan **OK** di **TV Live** untuk menonton. ▲ ▼ ganti saluran.
3. Tekan **Menu** untuk Pusat Kontrol: Wi-Fi, volume, timer tidur, jadwal shalat, jadwal TV, pengaturan.
4. Buka Pusat Kontrol → **HP** dan pindai kode QR untuk menjadikan HP remote.

Panduan lengkap tiap layar dan tombol remote ada di [panduan pengguna](docs/USER-GUIDE.md) (bahasa Inggris).

## Cara kerja

Aplikasi TV, HP dan desktop memakai modul bersama `:core` untuk daftar saluran, jadwal acara dan pemilihan siaran. Server kontrol
(`server/`) menerima check-in, mengirim notifikasi, dan menyimpan kebijakan versi. Detail:
[docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

| Folder | Isi |
|---|---|
| [`launcher/`](launcher/) | Layar utama Android TV (Java) |
| [`companion/`](companion/) | Aplikasi HP dan tablet (Kotlin, Compose) |
| [`desktop/`](desktop/) | Aplikasi macOS, Windows, Linux |
| [`core/`](core/) | Logika bersama dan tes |
| [`webos/`](webos/) | Aplikasi TV LG webOS |
| [`server/`](server/) | Server kontrol dan API admin |
| [`website/`](website/) | Situs dan dasbor admin |
| [`data/`](data/) | Saluran kurasi dan laporan kesehatan saluran |

## Build sendiri

Butuh JDK 17 dan Android SDK (platform 36).

```bash
git clone https://github.com/fk0u/once-home.git
cd once-home
./gradlew -PpublicBuild :core:test
./gradlew -PpublicBuild :launcher:assembleDebug
```

## Dokumentasi

Mulai dari [indeks dokumentasi](docs/README.md). Dokumen berbahasa Indonesia:
[Panduan pasang](docs/id/INSTALL.md) · [Berkontribusi](docs/id/CONTRIBUTING.md) · [Roadmap](docs/id/ROADMAP.md) ·
[Sumber saluran](docs/SOURCES.md#bahasa-indonesia) · [Keamanan](SECURITY.md#bahasa-indonesia).

## Privasi

Aplikasi mengirim ID perangkat acak, versi aplikasi, platform, versi OS, model perangkat, arsitektur CPU, serta negara
dan bahasa yang dipilih. Check-in ini tidak berisi nama, e-mail, lokasi, riwayat tontonan, atau alamat IP mentah.
Layanan [akun](docs/ACCOUNTS.md) opsional menyimpan e-mail dan profil hanya untuk yang mendaftar. Detail: [docs/ADMIN.md](docs/ADMIN.md#privacy).

## Batasan

- **Tanpa root:** asisten sistem, popup volume dan Pengaturan bawaan tidak bisa diganti.
- **Tidak meng-host video:** saluran berasal dari playlist publik atau URL Anda. Saluran DRM butuh kunci sah dari sumbernya.
- **Pemutar browser** hanya memutar saluran HLS terbuka.

## Berkontribusi

Semua orang boleh ikut: laporan bug, saluran rusak, terjemahan, desain, dokumen dan kode. Mulai dari
[docs/id/CONTRIBUTING.md](docs/id/CONTRIBUTING.md). Masalah keamanan dilaporkan sesuai [SECURITY.md](SECURITY.md).

## Lisensi dan kredit

Kode: [GNU GPL-3.0](LICENSE) © Al-Ghani ([@fk0u](https://github.com/fk0u)) dan kontributor. Kredit pustaka, ikon, font,
sumber saluran dan data ada di [README bahasa Inggris](README.md#license-and-credits).
