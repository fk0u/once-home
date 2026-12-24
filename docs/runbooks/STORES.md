# Publikasi ke toko aplikasi

Tempat ONCE dipublikasikan, apa yang sudah siap di repo, dan langkah yang harus dilakukan pemilik akun.
Semua toko memakai APK yang sama dari [rilis GitHub](https://github.com/fk0u/once-home/releases/latest), dengan kunci
rilis yang sama (SHA-256 `30:D6:EE:FB:1A:DD:45:04:E4:85:4F:6F:39:98:85:6C:95:85:1D:63:5D:B6:C2:C2:E3:A2:64:B5:51:BD:36:FC`),
kecuali F-Droid yang membangun dan menandatangani sendiri.

| Aplikasi | Package | File rilis | Android |
|---|---|---|---|
| ONCE untuk TV | `tech.kousozo.once.home` | `ONCE-Android-TV.apk` (±10 MB) | 6+ |
| ONCE untuk HP & tablet | `tech.kousozo.once.mobile` | `ONCE-Phone-and-Tablet.apk` (±27 MB) | 8+ |

`tech.kousozo.once.live` (TV tanpa mengganti layar utama) cukup di GitHub; toko lain cukup dua aplikasi di atas.

## Yang sudah siap di repo

- **Teks toko** (Fastlane): TV di `fastlane/metadata/android/`, HP di `companion/fastlane/metadata/android/`, masing-masing
  `en-US` dan `id`: judul, deskripsi singkat, deskripsi lengkap, catatan rilis per versi, ikon 512 px, tangkapan layar.
- **Resep F-Droid**: `packaging/fdroid/tech.kousozo.once.home.yml` dan `tech.kousozo.once.mobile.yml`.
- **Build F-Droid** (`-PfdroidBuild`): tanpa updater bawaan; dan semua APK tanpa blok "dependency info" Google.
- **Mirror GitLab**: `.github/workflows/gitlab-mirror.yml`, aktif begitu secret `GITLAB_TOKEN` diisi.

Fitur yang wajib diungkapkan di toko yang menanyakannya (F-Droid menyebutnya *anti-feature*):
- **Tracking:** ONCE mengirim ID perangkat anonim, model, versi Android dan aplikasi, negara, dan bahasa ke
  once.kousozo.tech, untuk notifikasi pembaruan dan pengumuman, serta laporan crash (pesan error dan log terakhir yang
  sudah disensor; bisa dimatikan di Pengaturan).
- **NonFreeNet:** saluran TV, panduan acara, dan cuaca berasal dari layanan pihak ketiga.

## 1. GitHub ✅

Sudah berjalan: setiap tag `vX.Y.Z` membangun dan merilis semua file, dengan panduan "file mana yang harus saya unduh?".

## 2. GitLab (mirror kode)

1. Buat project kosong di gitlab.com, misalnya `fk0u/once-home`, visibilitas **Public**.
2. Di project itu: **Settings → Repository → Protected branches**: izinkan force push untuk `main` (mirror menimpa riwayat).
3. **Settings → Access tokens**: buat *project access token*, role **Maintainer**, scope **write_repository**.
4. Di GitHub: **Settings → Secrets and variables → Actions**: secret `GITLAB_TOKEN` = token tadi. Kalau nama project
   bukan `fk0u/once-home`, tambah *variable* `GITLAB_REPO`.
5. Jalankan workflow **Mirror to GitLab** sekali (tab Actions → Run workflow). Setelah itu otomatis di setiap push.

Rilis dan APK tetap di GitHub; GitLab hanya salinan kode (cadangan, dan untuk F-Droid yang berbasis GitLab).

## 3. IzzyOnDroid (paling cepat untuk pengguna F-Droid)

IzzyOnDroid mengambil APK dari rilis GitHub kita, jadi update otomatis.

1. Login ke [codeberg.org](https://codeberg.org), buka [IzzyOnDroid/repodata → Issues → New issue](https://codeberg.org/IzzyOnDroid/repodata/issues),
   pilih template **App Request**.
2. Buat **satu issue per aplikasi** (TV dan HP). Isi:
   - Source: `https://github.com/fk0u/once-home`
   - APK: `ONCE-Android-TV.apk` / `ONCE-Phone-and-Tablet.apk` dari rilis GitHub terbaru
   - Fastlane: `fastlane/metadata/android` (TV) / `companion/fastlane/metadata/android` (HP)
   - Centang bahwa kamu pengembangnya, lisensi GPL-3.0.
   - Jelaskan izin yang sensitif (tempel teks di bawah).
3. Tunggu pemeriksaan manual; jawab pertanyaan di issue.

Teks izin (tempel di issue):

> Sensitive permissions: `REQUEST_INSTALL_PACKAGES` installs ONCE updates and, in the phone app, installs ONCE on the
> user's TV over the local network (ADB). `PACKAGE_USAGE_STATS`, `KILL_BACKGROUND_PROCESSES`, `REQUEST_DELETE_PACKAGES`
> (TV app) power the built-in cleaner and app manager, because ONCE is a home-screen launcher. `RECORD_AUDIO` is voice
> search on the TV; in the phone app it lets screen mirroring send the sound of apps to the user's own TV, never the
> microphone. `CAMERA` (phone) scans the TV pairing QR code, `ACCESS_FINE_LOCATION` (TV) is required by Android to list
> nearby Wi-Fi networks and Bluetooth devices in ONCE's TV settings; ONCE never reads the location. ONCE sends an
> anonymous device ID, model, Android/app version, country and language to its own server (once.kousozo.tech) for
> update notices and announcements; no third-party trackers.

## 4. F-Droid (repo utama)

F-Droid membangun sendiri dari kode sumber, jadi butuh rilis yang sudah memuat `-PfdroidBuild` (versi **4.0.5** ke atas).

1. Setelah 4.0.5 dirilis: ubah `versionName`, `versionCode`, `commit`, `CurrentVersion`, `CurrentVersionCode` di kedua
   resep di `packaging/fdroid/`.
2. Login ke gitlab.com, fork [fdroid/fdroiddata](https://gitlab.com/fdroid/fdroiddata).
3. Salin kedua resep ke `metadata/` di fork itu, commit, lalu buka **Merge Request** ke fdroiddata. CI F-Droid akan mencoba
   membangun; perbaiki kalau ada yang gagal.
4. Risiko yang mungkin ditanya reviewer: `org.jellyfin.media3:media3-ffmpeg-decoder` membawa FFmpeg yang sudah
   dikompilasi. Jika ditolak, alternatifnya build F-Droid tanpa decoder FFmpeg (beberapa format audio jadi tidak jalan).

## 5. Aptoide

1. Daftar di [Aptoide Connect](https://connect.aptoide.com) (akun developer).
2. **Add app → upload APK** (`ONCE-Phone-and-Tablet.apk`, lalu `ONCE-Android-TV.apk` sebagai aplikasi kedua).
3. Isi teks dari `companion/fastlane/metadata/android/id/` (HP) dan `fastlane/metadata/android/id/` (TV), unggah ikon dan
   tangkapan layar dari folder `images/` yang sama. Kategori: Video Players & Editors / Entertainment.
4. Setiap rilis baru: unggah APK baru (versionCode harus naik).

## 6. APKPure

APKPure punya formulir unggah untuk pengembang (menu **Developer / Submit APK** di situsnya). Langkahnya:
login, unggah APK, isi teks dan gambar yang sama seperti Aptoide. Saya belum bisa memastikan alur terbarunya, jadi ikuti
yang tampil di situs. Pastikan memilih bahwa kamu pemilik aplikasinya, supaya halaman resmi tertaut ke akunmu.

## 7. Orion Store

[Orion Store](https://github.com/RookieEnough/Orion-Store) membaca rilis GitHub kita langsung, jadi tidak perlu unggah APK.
Ajukan lewat menu submit di aplikasi Orion Store atau formulir di repo-nya, dengan data:

- Repo: `https://github.com/fk0u/once-home`
- Nama: ONCE · Kategori: Video / Entertainment
- Ikon: `https://raw.githubusercontent.com/fk0u/once-home/main/docs/brand/app-icon-1024.png`
- Deskripsi: isi `fastlane/metadata/android/en-US/short_description.txt`
- APK yang dipakai: `ONCE-Phone-and-Tablet.apk` (HP), `ONCE-Android-TV.apk` (TV)

Pengelola Orion meninjau setiap pengajuan secara manual.

## 8. Galaxy Store (Samsung)

Untuk aplikasi **HP dan tablet**. TV Samsung memakai Tizen, jadi tidak bisa memasang aplikasi ini dari Galaxy Store.

**Versi tokonya berbeda.** Aturan Samsung melarang aplikasi memperbarui dirinya sendiri atau menawarkan APK lain
([aturan 1.1.8, 1.2.8, dan 3.2.2](https://developer.samsung.com/galaxy-store/distribution-guide.html)). Build `-PstoreBuild`
karena itu tidak punya pembaruan bawaan, tidak membawa APK TV, tidak meminta izin memasang aplikasi, dan menyembunyikan
menu "Pasang di TV". Remote, transmisi, dan semua fitur lain tetap ada. `tools/store-check.sh` memeriksanya setiap kali.

### Sekali di awal (hanya pemilik akun)

1. Daftar di [Seller Portal](https://seller.samsungapps.com) dan ajukan **commercial seller**. API-nya
   [hanya untuk status itu](https://developer.samsung.com/galaxy-store/galaxy-store-developer-api/get-started-with-the-gsd-api.html).
2. Di GitHub: **Actions → Galaxy Store → Run workflow** pada `main`, biarkan "upload" mati. Unduh artifact `ONCE-Galaxy-Store`.
3. Di Seller Portal: **Add new application**, unggah APK itu, isi teks dan gambar dari `companion/fastlane/metadata/android/`,
   lalu kirim. Versi pertama [harus lewat tangan](https://developer.samsung.com/galaxy-store/blog/en/2026/11/13/automate-your-galaxy-store-application-deployment-using-the-galaxy-store-fastlane-plugin).
4. Untuk rilis berikutnya: **Assistance → API Service**, buat service account dan access token.
5. Di GitHub: **Settings → Environments → release → Environment secrets**, isi `GALAXY_ACCESS_TOKEN`,
   `GALAXY_SERVICE_ACCOUNT_ID`, dan `GALAXY_CONTENT_ID` (12 angka, ada di halaman aplikasinya).

### Setiap versi baru

Jalankan workflow yang sama dengan "upload" menyala. APK masuk ke Seller Portal sebagai **draf**. Periksa, lalu tekan
**Submit** sendiri. `versionCode` harus naik dari versi di toko. Workflow ini tidak pernah jalan sendiri.

**Risiko penolakan:** peninjau bisa menanyakan hak siar saluran TV. Siapkan penjelasan bahwa salurannya siaran publik dari
penyedianya, dan bahwa pengguna bisa memakai playlist sendiri. Kalau ditanya soal izin `RECORD_AUDIO`: dipakai hanya untuk
suara aplikasi saat transmisi layar ke TV milik pengguna, tidak pernah untuk mikrofon.

## Setiap rilis baru

GitHub, IzzyOnDroid, Orion, dan GitLab ikut otomatis. F-Droid otomatis lewat `AutoUpdateMode` setelah resepnya diterima.
Aptoide dan APKPure perlu unggah manual. Galaxy Store lewat workflow-nya, lalu Submit dengan tangan.
