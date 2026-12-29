# Berkontribusi ke ONCE

[← README](../../README.md) · [English](../../CONTRIBUTING.md)

Terima kasih sudah mau membantu! ONCE adalah proyek open source (GPL-3.0) milik komunitas dan **siapa pun boleh ikut**. Kontribusi apa pun diterima: laporan bug, saluran yang bermasalah, terjemahan, desain, dokumentasi, atau kode.

## Melapor bug atau saluran bermasalah
1. Cek dulu [issue yang sudah ada](https://github.com/fk0u/once-home/issues).
2. Ambil log dari app: **Kirim log** (HP: Remote · TV: Pusat Kontrol · Desktop: Setelan → Bantuan).
3. Buka [issue baru](https://github.com/fk0u/once-home/issues/new/choose) dan pilih templatnya.

Celah keamanan **jangan** dilaporkan lewat issue publik: lihat [SECURITY.md](../../SECURITY.md#bahasa-indonesia).

## Menyiapkan proyek
- JDK 17, Android SDK (platform 36, build-tools 34+). Gradle diunduh otomatis.
- `cp secrets.example.properties secrets.properties` (opsional; API key **tidak pernah** di-commit).
- Tes: `./gradlew :core:test :desktop:test`
- Jalankan desktop: `./gradlew :desktop:run`
- APK: `./gradlew :launcher:assembleDebug :companion:assembleDebug`

Struktur dan alur kode: [docs/ARCHITECTURE.md](../ARCHITECTURE.md) (bahasa Inggris). Semua dokumen: [docs/README.md](../README.md).

## Panduan kode
- **Ringan untuk TV 1 GB RAM:** launcher memakai Android Views (bukan Compose), tanpa blur real-time, tanpa polling berat. Ukur sebelum menambah dependensi.
- **Aplikasi TV `minSdk 23` (Android 6, dengan core library desugaring), aplikasi HP `minSdk 26` (Android 8); diuji di Android 6 dan 9.** API Android 7+ di `:launcher` wajib dicek `Build.VERSION.SDK_INT`; `java.time` aman (di-desugar). Hindari API yang lebih baru tanpa pengecekan versi (misalnya `InputStream.readNBytes` baru ada di Android 13).
- Logika yang dipakai lebih dari satu app taruh di `:core` (JVM murni, tanpa Android API), lengkap dengan tes.
- Teks UI singkat dan jelas. Teks berada di `:core` (`I18n`, `OnboardingText`) dan `core/src/main/resources/i18n/*.json` untuk 16 bahasa; layar baru wajib memakai string terlokalisasi.
- Screenshot & media PR: pakai aplikasi asli dengan data asli, tetapi jangan menyertakan foto wajah asli, foto pribadi, atau nama pribadi — pangkas atau buramkan dulu ([#99](https://github.com/fk0u/once-home/issues/99)).
- Privasi: jangan mencatat token, kunci, atau data pribadi; URL di log melewati `DiagLog.redact`.

## Terjemahan
- **Aplikasi:** ikuti [docs/TRANSLATING.md](../TRANSLATING.md): satu file JSON per bahasa, diperiksa oleh `I18nTest`.
- **Dokumentasi:** salin file ke `docs/<kode-bahasa>/` (misalnya `docs/es/INSTALL.md`), terjemahkan, lalu tautkan dari tabel dokumentasi di README.
- **README:** tambahkan `README.<kode-bahasa>.md` dan tautannya di pemilih bahasa di atas setiap README.
- **Situs web:** tambahkan bahasamu di tabel `I18N` pada `website/src/lib/i18n.ts` (salin blok `id` sebagai contoh; kunci yang kosong memakai bahasa Inggris).
- **App:** ikuti [#56](https://github.com/fk0u/once-home/issues/56) dan [#71](https://github.com/fk0u/once-home/issues/71).

## Mengirim PR
1. Fork, buat branch dari `main`.
2. Satu PR untuk satu perubahan; jelaskan *kenapa*, bukan hanya *apa*.
3. Tambahkan catatan di `CHANGELOG.md` untuk perubahan yang terasa oleh pengguna.
4. Pastikan tes lolos. PR akan direview (termasuk review otomatis).

Issue yang cocok untuk mulai: [`good first issue`](https://github.com/fk0u/once-home/labels/good%20first%20issue) · [`help wanted`](https://github.com/fk0u/once-home/labels/help%20wanted).

## Saluran & sumber
ONCE hanya memakai siaran **gratis** dari sumber publik dan tidak meng-host siaran apa pun. Jangan usulkan sumber berbayar, hasil curian, atau yang melanggar hak siar.

## Lisensi
Dengan berkontribusi, kamu setuju kontribusimu berlisensi [GPL-3.0](../../LICENSE). Semua peserta mengikuti [Kode Etik](../../CODE_OF_CONDUCT.md#bahasa-indonesia).
