# Rencana backend 4.0.7: penguatan dan optimisasi

> **Last updated:** 2026-12-13 · **Owner:** [@fk0u](https://github.com/fk0u)

[← Roadmap](ROADMAP.md) · Status: **rencana**, belum dirilis. Tidak ada rilis atau kenaikan versi sampai rencana ini disetujui.

Dokumen ini memetakan kondisi server ONCE saat ini, lalu langkah penguatan (keamanan, keandalan) dan optimisasi (beban, biaya, akurasi data) untuk 4.0.7. Angka di bawah diambil dari kode di `server/` dan dasbor admin per 12 Des 2026.

## Kondisi sekarang

| Bagian | Saat ini | Risiko |
|---|---|---|
| Proses | Satu proses Node 22 (`server/src`, tanpa dependensi npm) di belakang Caddy, systemd dengan sandbox | Satu titik gagal; restart = semua stream push putus |
| Data | SQLite (WAL) di `/var/lib/tahoe-server`, cadangan manual | Kehilangan data bila disk rusak; tidak ada uji pemulihan |
| Identitas perangkat | UUID acak per instalasi, dikirim di body/query, hanya dicek panjangnya | Siapa pun bisa mengarang ID, statistik bisa dicemari |
| Batas laju | Per IP: heartbeat 120/10 mnt, laporan 30/jam, login admin terkunci 15 mnt setelah 6 gagal | Semua rumah di balik satu IP operator (CGNAT) berbagi kuota |
| Push | SSE, maks 5.000 koneksi, ping 25 dtk | Setiap putus-sambung dihitung 1 sesi pemakaian |
| Statistik publik | `/api/public/stats` menghitung ulang GROUP BY tabel `devices` di setiap permintaan | Beban naik seiring jumlah pengunjung situs |
| Playlist | `live.m3u` dari GitHub Pages (Sentinel, 2×/jam) | Bergantung pada GitHub Actions; OTT Semar sedang offline (404) |
| Pemantauan | `journalctl`, `/api/health` | Tidak ada alarm saat server mati atau crash melonjak |

## Fase A: identitas perangkat (dikerjakan di cabang ini)

Sudah diimplementasikan dan diuji, belum dirilis:

1. **`POST /api/devices/register`**: server membalas `device_token = HMAC-SHA256(secret, "once-device:v1:" + id)`. Token tidak disimpan, jadi verifikasi tidak butuh baca database. Batas 30 registrasi per IP per jam.
2. **Header di setiap panggilan perangkat** (heartbeat, laporan, push pending/ack/stream):
   `X-Once-Device`, `X-Once-Token`, `X-Once-App` (peran/versi). Semua lewat `ControlPlane` di `:core`, jadi TV, HP, dan desktop ikut sekaligus. Token disimpan di berkas `device_token` di samping `device_id`.
3. **Mode server** `ONCE_DEVICE_AUTH`: `off` · `soft` (bawaan: dihitung, tetap dilayani) · `enforce` (401 tanpa token sah). Token juga harus cocok dengan `device_id` di body/query.
4. **Pemulihan otomatis**: kalau server menjawab `device_auth_required` (hanya di mode `enforce`, mis. setelah rahasia diganti), aplikasi mendaftar ulang dan mencoba sekali lagi. Di mode `soft` token lama hanya tercatat sebagai `invalid`.
5. **Admin**: `GET /api/admin/device-auth` (hitungan ok/missing/invalid/mismatch/blocked/registered + daftar blokir), `POST /api/admin/devices/:id/block` dan `/unblock`. ID yang diblokir mendapat 403 dan stream push-nya diputus (di mode `soft` dan `enforce`; mode `off` mengabaikan blokir).
6. **Batas laju per perangkat**: 240 panggilan / 10 menit per ID yang tokennya sah, di atas batas per IP.
7. **Nilai mode salah** (mis. `enforced`) membuat server menolak start, dan log start menyebut asal rahasia (khusus, turunan, atau acak).

Yang sengaja **tidak** dikunci: `/api/public/*` (situs, `/watch`, saluran 000 di browser) dan `live.m3u` (salinannya publik di GitHub). webOS belum memanggil API perangkat, jadi belum perlu header.

**Peluncuran bertahap**

| Langkah | Syarat lanjut |
|---|---|
| 1. Deploy server dengan `ONCE_DEVICE_AUTH=soft` dan `ONCE_DEVICE_SECRET` baru | `GET /api/admin/device-auth` menunjukkan `registered` naik |
| 2. Rilis 4.0.7 (setelah disetujui) | — |
| 3. Pantau rasio `ok ÷ (ok + missing)` | ≥ 90% selama 7 hari |
| 4. Version-policy: minimum 4.0.7 untuk TV/HP/desktop | Layar wajib-update sudah tampil di versi lama |
| 5. `ONCE_DEVICE_AUTH=enforce` | Laporan 401 tidak melonjak di 24 jam pertama |

Batasannya: kode dan registrasi sama-sama terbuka, jadi token hanya membuktikan bahwa pemanggil sudah mendaftarkan ID itu, bukan bahwa ia aplikasi asli atau pemilik perangkat. Siapa pun yang tahu sebuah ID bisa mendaftarkannya; yang membuatnya sulit ditebak adalah ID berupa UUID acak yang tidak pernah ditampilkan publik. Gunanya untuk statistik yang bersih, batas laju per perangkat (hanya panggilan bertoken sah yang dihitung), dan blokir, bukan kontrol akses. Mengganti rahasia di mode `soft` tidak memicu daftar ulang; aplikasi baru mendaftar ulang saat server menolak tokennya (mode `enforce`).

## Fase B: penguatan

| # | Pekerjaan | Kenapa | Ukuran selesai |
|---|---|---|---|
| B1 | **Cadangan otomatis** SQLite: `VACUUM INTO` tiap 6 jam ke folder cadangan + salinan harian di luar server, simpan 14 hari | Sekarang manual | Uji pulih ke server kosong < 15 menit, tertulis di runbook |
| B2 | **Header keamanan** di Caddy: HSTS, `X-Content-Type-Options`, `Referrer-Policy`, CSP untuk halaman admin | Belum diset di contoh Caddyfile | Skor securityheaders.com A |
| B3 | **Rotasi rahasia**: `TAHOE_SESSION_SECRET` dan `ONCE_DEVICE_SECRET` terpisah, prosedur ganti tertulis | Token perangkat sekarang turunan session secret bila kosong | Runbook rotasi; aplikasi daftar ulang otomatis (sudah ada) |
| B4 | **Batas ukuran laporan**: log 48 KB → kompres gzip di klien, 16 KB setelah redaksi untuk ANR/LMK | Laporan v4.0.6 melonjak (74/hari) | Ukuran DB per 1.000 laporan turun ≥ 50% |
| B5 | **Retensi data**: perangkat tidak terlihat > 90 hari dihapus; ringkasan harian tetap | Tabel `devices` tidak pernah dipangkas | Job harian, tercatat di audit |
| B6 | **Audit admin lengkap**: login gagal, ubah config, blokir, hapus, dengan IP ter-hash | Sebagian sudah ada | Semua rute `/api/admin/*` yang mengubah data tercatat |
| B7 | **Uji ketahanan** rute publik: body 64 KB, header aneh, 5.000 SSE | Ada tes unit, belum uji beban | Skrip `server/test/load.mjs`, hasil di PR |

## Fase C: optimisasi

| # | Pekerjaan | Kenapa | Target |
|---|---|---|---|
| C1 | **Cache `/api/public/stats`** 60 dtk (dan `getFleetOverview` untuk admin 15 dtk) | GROUP BY tabel penuh per pengunjung | p95 < 20 ms, 1 query per menit |
| C2 | **Sesi pemakaian yang benar**: satu sesi = perangkat aktif terus-menerus; sambung ulang < 2 menit digabung | 11 Des tercatat 25.155 sesi (putus-sambung) | Rata-rata sesi mencerminkan lama menonton |
| C3 | **Pisahkan emulator CI** dari statistik (`sdk_gphone*` dan build debug ditandai `ci`) | 205 dari 406 HP adalah emulator | Armada publik hanya perangkat nyata |
| C4 | **Heartbeat tidak di setiap sambung ulang**: sekarang `startPushStream` mengirim heartbeat setiap kali stream push tersambung lagi (jeda awal 2 dtk); beri jarak minimal 5 menit | Wi-Fi yang putus-sambung menghasilkan rentetan heartbeat | Panggilan heartbeat/hari turun ≥ 40% |
| C5 | **ETag/`Cache-Control`** untuk poster, katalog, version-policy | Klien mengunduh ulang JSON yang sama | Respons 304 untuk ≥ 70% permintaan berulang |
| C6 | **Indeks** `device_reports(device_id, created_at)` dan `notification_deliveries(device_id)` | Cek batas harian laporan memindai per perangkat | Query cek < 1 ms di 100 ribu baris |
| C7 | **Metrik ringan** `/api/admin/metrics`: permintaan/menit per rute, p95, SSE aktif, ukuran DB | Belum ada angka beban | Dasbor admin menampilkan grafik 24 jam |

## Fase D: keandalan saluran

| # | Pekerjaan | Kenapa |
|---|---|---|
| D1 | Sumber cadangan untuk OTT Semar (404) dan relay astatv yang sering basi | GTV dan RCTI bergantung pada relay ini |
| D2 | Sentinel menguji **semua** sumber RCTI, MNCTV, GTV, Trans TV, Trans7 setiap run, bukan hanya sampel 80 | Saluran nasional paling sering ditonton |
| D3 | Alarm (push ke admin) bila jumlah saluran hidup turun > 30% antar run, atau Sentinel tidak jalan > 2 jam | Pagi ini hanya 31/80 hidup |
| D4 | Cermin `live.m3u` di server ONCE sendiri selain GitHub Pages, dengan ETag | Satu titik gagal di GitHub |

## Urutan yang diusulkan

1. **Sekarang (cabang ini):** Fase A di mode `soft`, tanpa rilis.
2. **Berikutnya:** C1, C2, C3 (data admin langsung lebih akurat), B1 (cadangan), D3 (alarm).
3. **Sebelum 4.0.7 dirilis:** B2, B3, B4, C4, D2.
4. **Setelah rilis:** langkah 3–5 peluncuran Fase A, lalu B5–B7, C5–C7, D1, D4.

Setiap butir dikerjakan dalam PR sendiri dengan tes server (`npm test` di `server/`) dan tidak menaikkan versi aplikasi.
