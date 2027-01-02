# Pasang dan atur

> **Terakhir diperbarui:** 2026-12-04 · **Pemilik:** [@fk0u](https://github.com/fk0u) · **Berlaku untuk:** ONCE 4.0.1

[← Dokumentasi](../README.md) · [English](../INSTALL.md)

**Ringkasnya:** nyalakan USB debugging di TV, pasang aplikasi ONCE di HP Android yang satu Wi-Fi dengan TV, buka tab
**Pasang**, pilih TV, lalu ketuk **Pasang ke Android TV**. Tidak perlu komputer.

## Daftar isi

- [Gambaran](#gambaran)
- [Persiapan](#persiapan)
- [Video](#video)
- [Play Protect](#play-protect)
- [Pasang dari HP](#pasang-dari-hp)
- [Pasang dari komputer](#pasang-dari-komputer)
- [Aplikasi desktop](#aplikasi-desktop)
- [Pengaturan](#pengaturan)
- [Kunci API (opsional)](#kunci-api-opsional)
- [Debloat](#debloat)
- [Mengatasi masalah](#mengatasi-masalah)
- [Kembalikan TV seperti semula](#kembalikan-tv-seperti-semula)

## Gambaran

| Perangkat | Cara | Waktu |
|---|---|---|
| Android TV / TV box | [Dari HP](#pasang-dari-hp) (disarankan) atau [dari komputer](#pasang-dari-komputer) | 5–10 menit |
| HP atau tablet Android | Pasang `ONCE-Phone-and-Tablet.apk` | 1 menit |
| macOS, Windows, Debian/Ubuntu | [Aplikasi desktop](#aplikasi-desktop) | 2 menit |
| LG webOS | Developer Mode, lihat [webos/README.md](../../webos/README.md) | 15 menit |

Semua file ada di halaman [rilis terbaru](https://github.com/fk0u/once-home/releases/latest).

## Persiapan

- Android TV 8.0 atau lebih baru. ONCE Home bukan untuk HP.
- **USB debugging** di TV:
  1. Buka **Setelan → Preferensi Perangkat → Tentang**.
  2. Pilih **Build** 7 kali sampai muncul tulisan Anda sudah menjadi developer.
  3. Buka **Setelan → Preferensi Perangkat → Opsi developer**, lalu nyalakan **USB debugging**.

## Video

Video panduan ±70 detik: memilih file yang tepat, memasang aplikasi HP, melewati peringatan Play Protect, lalu memasang ONCE ke TV dari HP.

[▶️ Tonton video panduan](../readme/install-tutorial.mp4)

## Play Protect

ONCE tidak dari Play Store, jadi Android bisa menampilkan **"Diblokir oleh Play Protect"** atau **"Aplikasi tidak dikenal"**. ONCE gratis dan open source; kodenya bisa dicek di repo ini.

1. Ketuk **Detail lainnya → Tetap instal**. Ini cara yang disarankan: Play Protect tetap menyala.
2. **Hanya jika tombol "Tetap instal" tidak ada:** buka **Play Store → foto profil → Play Protect → ⚙️**, matikan **Pindai aplikasi dengan Play Protect**, pasang ONCE, lalu **nyalakan lagi**. Jangan biarkan mati: Play Protect melindungi HP dari aplikasi berbahaya.
3. Pastikan file diunduh dari [rilis resmi](https://github.com/fk0u/once-home/releases/latest) atau [once.kousozo.tech](https://once.kousozo.tech), bukan dari grup atau situs lain.

## Pasang dari HP

Butuh HP atau tablet Android yang terhubung ke Wi-Fi yang sama dengan TV.

1. Di HP, pasang [`ONCE-Phone-and-Tablet.apk`](https://github.com/fk0u/once-home/releases/latest/download/ONCE-Phone-and-Tablet.apk) lalu buka **ONCE**.
2. Buka tab **Pasang**. Aplikasi memindai Wi-Fi dan menampilkan TV yang ditemukan. Bisa juga ketik alamat IP TV.
3. Pilih TV. Di TV muncul **"Izinkan USB debugging?"**. Centang **Selalu izinkan**, lalu pilih **OK**.
4. Pilih aplikasi bawaan yang ingin dimatikan.
5. Isi nama, kota, foto, aplikasi dock dan kunci API. Semua opsional.
6. Ketuk **Pasang ke Android TV**.
7. Setelah selesai, ketuk **Matikan debugging di TV**.

Hasilnya: ONCE Home terpasang dan jadi layar utama, screensaver aktif, dan HP sudah terhubung.

Tombol Home masih membuka beranda bawaan? Di TV yang menolak beranda bawaannya dimatikan, buka ONCE → Setelan → Tampilan →
**Jadikan ONCE layar utama**. ONCE lalu menjawab tombol Home sendiri lewat izin aksesibilitas Android. Kalau ONCE dipasang dari
HP atau komputer, cukup tekan OK sekali di halaman itu.

Untuk mengubah pengaturan, nyalakan lagi debugging lalu buka tab **Pasang**. **Pulihkan TV ke bawaan…** mengembalikan semuanya
seperti bawaan pabrik.

## Pasang dari komputer

Butuh Python 3, JDK 17, Android SDK (platform 36, build-tools 34+) dan alamat IP TV.

1. Ambil kode dan siapkan:

   ```bash
   git clone https://github.com/fk0u/once-home.git
   cd once-home
   python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
   ```

2. Opsional, isi kunci API:

   ```bash
   cp secrets.example.properties secrets.properties
   ```

3. Build lalu pasang launcher:

   ```bash
   export TV_HOST=192.168.1.50   # IP TV Anda
   ./build-and-install.sh
   ```

4. Beri izin satu kali:

   ```bash
   T=".venv/bin/python tools/tv.py"
   $T 'pm grant tech.kousozo.once.home android.permission.ACCESS_FINE_LOCATION'
   $T 'pm grant tech.kousozo.once.home android.permission.WRITE_SECURE_SETTINGS'
   $T 'pm grant tech.kousozo.once.home android.permission.RECORD_AUDIO'
   $T 'appops set tech.kousozo.once.home SYSTEM_ALERT_WINDOW allow'
   $T 'appops set tech.kousozo.once.home GET_USAGE_STATS allow'
   $T 'appops set tech.kousozo.once.home REQUEST_INSTALL_PACKAGES allow'
   $T 'appops set tech.kousozo.once.home APP_AUTO_START allow'   # hanya TCL: Safety Guard tidak menutup ONCE; TV lain menjawab "Unknown operation"
   $T 'appops write-settings'
   $T 'cmd package set-home-activity tech.kousozo.once.home/tv.clean.home.Home'
   $T 'settings put secure screensaver_components tech.kousozo.once.home/tv.clean.home.Lock'
   $T 'settings put secure screensaver_enabled 1'
   ```

5. Opsional, matikan launcher bawaan (bisa dikembalikan):

   ```bash
   tools/disable.sh com.google.android.tvlauncher com.google.android.apps.tv.launcherx
   ```

   Sebagian merek memasang launcher buatannya sendiri. Perintah ini menyebutkan yang menjawab tombol Home; matikan dengan cara
   yang sama:

   ```bash
   $T 'cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME'
   ```

Sudah punya APK-nya? Pasang, lalu jalankan langkah 4 dan 5 agar jadi layar utama:

```bash
export TV_HOST=192.168.1.50   # dipakai tools/tv.py di langkah 4 dan 5
adb connect $TV_HOST:5555
adb install ONCE-Android-TV.apk
```

## Aplikasi desktop

| Sistem | File | Pertama kali dibuka |
|---|---|---|
| macOS (Apple Silicon) | `ONCE-macos-arm64.dmg` | Klik kanan aplikasi → **Open** → **Open** |
| macOS (Intel) | `ONCE-macos-intel.dmg` | Sama seperti di atas |
| Windows 10/11 | `ONCE-windows.msi` | SmartScreen: **More info → Run anyway** |
| Debian / Ubuntu | `ONCE-linux-amd64.deb` | `sudo apt install ./ONCE-linux-amd64.deb` |

- Data aplikasi: `~/.tahoetv/`. Rekaman: `~/Movies/ONCE` (macOS) atau `~/Videos/ONCE`.
- Server IPTV rumah memakai port **8088**. Nyalakan di Setelan → Server IPTV, atau aktifkan mulai otomatis (bawaannya mati).

## Pengaturan

Kebanyakan diatur dari aplikasi HP. Nilai bawaan ada di
[`launcher/src/main/res/values/config.xml`](../../launcher/src/main/res/values/config.xml): ukuran dock, jumlah kolom
Launchpad, aplikasi dock awal, nama, foto profil, kota, dan jeda ganti wallpaper.

**Saluran sendiri:** tambahkan URL playlist di aplikasi HP, atau file playlist di desktop (Setelan → Tambah file
playlist).

## Kunci API (opsional)

Simpan di `secrets.properties` (jangan pernah di-commit) atau isi dari aplikasi HP. Kunci kosong = fiturnya disembunyikan.

| Kunci | Fitur |
|---|---|
| `gemini.apiKey` | Asisten |
| `youtube.apiKey` | "Trending di YouTube" |
| `tmdb.apiKey` | "Populer di Netflix" |
| `homeassistant.url`, `homeassistant.token` | Panel rumah |
| `account.url` | [Server akun](../ACCOUNTS.md) opsional |

## Debloat

**Dari HP:** di aplikasi HP buka **Profil → Legakan TV**. Isinya aplikasi bawaan yang dikenal ONCE: yang aman dimatikan
dipisah dari yang mungkin masih kamu pakai. Cache semua aplikasi juga bisa dikosongkan dari sini. Tidak ada yang dihapus, dan
semuanya bisa dinyalakan lagi di halaman yang sama. TV butuh USB debugging, sama seperti saat memasang.

**Dari komputer:**

`tools/debloat.sh` membuat TV lebih lega tanpa root dan tanpa menghapus apa pun. Skrip ini hanya mengenal paket di
[`debloat-list.txt`](../../debloat-list.txt), dan cukup dengan `adb`:

```bash
tools/debloat.sh                  # lihat dulu: apa saja yang ada di TV ini. Tidak mengubah apa pun
tools/debloat.sh apply            # pengirim laporan, iklan, dan promo: tidak ada aplikasimu yang hilang
tools/debloat.sh apply optional   # aplikasi seperti YouTube Music, Play Game, atau PatchWall
tools/debloat.sh restore          # nyalakan semuanya lagi
tools/debloat.sh trim             # kosongkan cache aplikasi; login tetap ada
```

- **Aplikasi bawaan pabrikan dikenali** di TV TCL, Xiaomi, Skyworth, Coocaa, Changhong, Hisense, Toshiba, Sony, dan Philips:
  pengenal tontonan untuk iklan, pengirim laporan, promo, dan demo toko.
- Ada TV yang menyalakan lagi sebagian aplikasinya setiap kali dihidupkan. `look` akan menyebutkannya; itu ulah TV-nya, bukan kerusakan.
- **Skrip bertanya dulu** sebelum mengubah apa pun, dan mencatat yang dimatikan di tiap TV dalam folder `backup/`.
- **Yang dibutuhkan TV selalu ditolak**, apa pun isi daftarnya: Layanan Play, Play Store, Pengaturan, papan ketik, Bluetooth,
  input HDMI, pembaruan, TalkBack, serta papan ketik dan layanan aksesibilitas yang sedang dipakai di TV itu.
- `apply home` mematikan Beranda bawaan. ONCE harus sudah terpasang, dan kalau ONCE tidak mengambil alih, Beranda bawaan
  langsung dinyalakan lagi.

Pembaruan firmware bisa menyalakan paketnya lagi; jalankan saja sekali lagi. Di Windows, pakai Git Bash.

## Mengatasi masalah

| Gejala | Solusi |
|---|---|
| HP tidak menemukan TV | Pastikan satu Wi-Fi dan USB debugging menyala; ketik IP TV |
| Pertanyaan "Izinkan USB debugging?" tidak muncul | Bangunkan TV, tekan Home, lalu coba lagi |
| `adb: device offline` | `adb disconnect && adb connect <ip>:5555` |
| Launcher bawaan muncul lagi | Jalankan lagi `tools/debloat.sh apply home` |
| TV box tidak punya opsi debugging | Lihat [#26](https://github.com/fk0u/once-home/issues/26) dan [#36](https://github.com/fk0u/once-home/issues/36) |

## Kembalikan TV seperti semula

Dari aplikasi HP: **Pasang → Pulihkan TV ke bawaan…**. Dari komputer:

```bash
./restore.sh
.venv/bin/python tools/tv.py 'pm enable com.google.android.tvlauncher'
.venv/bin/python tools/tv.py 'pm uninstall tech.kousozo.once.home'
```

Panduan lengkap tiap layar dan tombol: [USER-GUIDE.md](../USER-GUIDE.md) (bahasa Inggris).
