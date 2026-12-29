# Rencana besar 2027: ONCE 5.0

> **Terakhir diubah:** 2026-12-22 · **Pemilik:** [@fk0u](https://github.com/fk0u)

[← Roadmap](ROADMAP.md) · Status: **usulan**. Tanggal di sini adalah target kerja, belum janji rilis.

Tahun 2026 menghasilkan launcher, siaran langsung, saluran 000, remote HP, desktop, dan webOS. Tahun 2027 punya satu tujuan: **ONCE terasa sama bagusnya di setiap TV di rumah**, termasuk TV murah dengan RAM 1 GB dan TV yang bukan Android.

## Tiga pilar

1. **Ringan.** Lancar di TV 1 GB, dan tidak pernah membuat TV memulai ulang.
2. **Di mana-mana.** Android TV, webOS, dan Tizen, dengan akun dan favorit yang sama.
3. **Hidup.** Beranda yang tahu apa yang sedang tayang, dan saluran 000 yang jadi alasan untuk membuka ONCE.

## Jadwal

| Waktu | Versi | Isi utama |
|---|---|---|
| Jan-Mar | 4.1-4.3 | Fondasi: memori, pemasangan, aksesibilitas |
| Apr-Jun | 4.4-4.6 | Platform: Tizen beta, webOS lengkap, sinkron |
| Jul-Sep | **5.0** | Rilis besar: beranda baru yang hidup |
| Okt-Des | 5.1-5.3 | Olahraga, tema komunitas, perapian |

### Januari-Maret: fondasi

- **Mode hemat memori.** Ukur pemakaian RAM Beranda dan ONCE Live di TV 1 GB, lalu tetapkan batasnya. TV uji pernah memulai ulang saat memori hampir habis, dan penyebab pastinya belum diketahui. Ini pekerjaan pertama.
- **Pemasangan yang tidak membingungkan.** Dimulai Desember 2026, rinciannya di [Pemasangan dari HP dan laptop](#pemasangan-dari-hp-dan-laptop).
- **HP, tablet, dan laptop setara.** Rinciannya di [HP, tablet, dan laptop](#hp-tablet-dan-laptop).
- **Tema selesai semua.** Ringkas dan Mac dibuka setelah setara dengan tvOS, Material Flow, Classic, dan Clean.
- **Aksesibilitas, lanjutan** (dasarnya sudah ada lewat [#64](https://github.com/fk0u/once-home/issues/64)): uji TalkBack, teks besar, dan cincin fokus di setiap tema baru.

**Selesai bila:** dua jam menonton di TV 1 GB tanpa mulai ulang dan tanpa ditutup sistem.

### April-Juni: platform

- **Tizen (Samsung), beta.** Mulai dari kode web webOS: siaran langsung, panduan acara, dan saluran 000. Versi alphanya sudah ada di `tizen/`, tetapi belum pernah dicoba di TV Samsung, jadi langkah berikutnya percobaan dua minggu di satu TV Samsung.
- **webOS (LG), sisanya.** Beranda, jadwal, favorit, dan profil anak sudah ada. Yang belum: remote dari HP, akun dan pindah tontonan, notifikasi server, serta pembaruan otomatis.
- **Sinkron antarperangkat.** Akun sudah menyamakan profil, wallpaper, dan tampilan. Tambah favorit, saluran terakhir, dan urutan aplikasi.
- **ONCE Connect, diperluas.** Kendali siaran dari HP sudah ada ([#88](https://github.com/fk0u/once-home/issues/88)) untuk Android TV dan desktop. Tambah LG dan Samsung.

**Selesai bila:** satu orang bisa menonton saluran favorit yang sama di Android TV, LG, dan Samsung tanpa mengatur ulang.

### Juli-September: ONCE 5.0

- **Beranda hidup.** Banner saluran menampilkan acara yang sedang tayang, dan kartu aplikasi menampilkan hal terbaru kalau aplikasinya menyediakan data itu.
- **Pratinjau saat fokus** untuk saluran langsung, dan untuk video lewat pemutar resmi YouTube. Tidak ada yang digambar di atas pemutar itu, dan otomatis mati di mode hemat memori.
- **Cari sekali.** Satu pencarian untuk saluran, acara, film, dan aplikasi, dengan suara atau ketikan dari HP.
- **Saluran 000 musim baru.** Program buatan ONCE sendiri, jadwal mingguan tetap, dan pengingat acara di HP.

**Selesai bila:** dari TV menyala sampai menonton cukup dua kali tekan.

### Oktober-Desember: 5.1 dan seterusnya

- **Olahraga lebih luas:** voli, bulu tangkis, dan basket di samping sepak bola, bila sumber jadwalnya gratis dan andal.
- **Tema komunitas:** warna, wallpaper, dan susunan bisa dibagikan sebagai satu berkas.
- **Perapian:** laporan crash, terjemahan, dan utang teknis dari paruh pertama.

## Rincian per bagian

### Pemasangan dari HP dan laptop

Satu mesin pemasang di `core` dipakai HP, tablet, dan laptop, jadi perbaikannya hanya sekali.

| Tahap | Isi | Status |
|---|---|---|
| 1 | Pasang sekali tekan, daftar tahap dengan persentase, sebab gagal dan langkah berikutnya dalam bahasa biasa | Sudah ditulis, belum dirilis |
| 1 | Pengiriman per 4 MB yang melanjutkan setelah Wi-Fi putus, cek ruang, cek checksum | Sudah ditulis, belum dirilis |
| 1 | ONCE dipastikan berjalan dan tampil (kalau TV tidak mau menyebut aplikasi terdepan, cukup dipastikan berjalan). Kalau tidak, launcher bawaan dikembalikan | Sudah ditulis, belum dirilis |
| 1 | TV Samsung dan LG dikenali dan dijelaskan, bukan sekadar "tidak ditemukan" | Sudah ditulis, belum dirilis |
| 2 | Kode pairing "Wireless debugging" untuk Android TV 11 ke atas yang tidak punya ADB lewat jaringan biasa | Kuartal 1 |
| 2 | Pasang ke beberapa TV sekaligus | Kuartal 1 |
| 3 | Pasang ke LG dari laptop lewat Developer Mode | Kuartal 2, sesudah webOS lengkap |

**Ukuran berhasil:** dari menemukan TV sampai ONCE tampil kurang dari 3 menit di Wi-Fi rumah, dan setiap kegagalan menyebut satu langkah yang bisa dilakukan.

### HP, tablet, dan laptop

- **HP:** pasang dan sambungkan TV langsung dari Beranda, dan tombol utama selalu terjangkau ibu jari.
- **Tablet:** daftar dan isi berdampingan di setiap halaman, bukan tampilan HP yang ditarik lebar.
- **Laptop:** semua teks ikut bahasa pilihan, semua halaman bisa dipakai dari papan ketik, dan pemasangan tetap berjalan saat pindah halaman.

**Ukuran berhasil:** tidak ada halaman yang terpotong di lebar 360, 800, dan 1280 dp dengan teks besar.

### Kelancaran di TV

Diukur dengan `dumpsys gfxinfo` pada versi rilis di TV asli, bukan di emulator.

| Yang diukur | Target |
|---|---|
| Waktu per frame saat pindah fokus (persentil 90) | di bawah 16 ms di TV 2 GB, di bawah 33 ms di TV 1 GB |
| Beranda tampil setelah tombol Home | di bawah 1 detik |
| Memori Beranda saat diam | ditetapkan setelah pengukuran pertama di TV 1 GB |

### Urutan kerja kuartal 1

1. Januari: ukur memori dan frame di TV 1 GB, lalu perbaiki tiga penyebab terbesar.
2. Februari: kode pairing Wireless debugging dan halaman tablet yang tersisa.
3. Maret: tema Ringkas dan Mac dibuka, uji aksesibilitas, lalu rilis 4.3.

## Yang tidak dikerjakan

- **VIDAA dan Coolita:** belum ada jalan resmi yang bisa dipakai untuk memasang ONCE.
- **Mengganti beranda LG atau Samsung:** sistemnya tidak mengizinkan. Di sana ONCE tetap berupa aplikasi.
- **Siaran bajakan, menembus DRM, atau menyiarkan ulang video YouTube dari server ONCE.**

## Risiko

| Risiko | Cara menghadapinya |
|---|---|
| Dikerjakan satu orang | Satu tujuan besar per kuartal. Yang tidak selesai digeser, bukan dipaksakan |
| Tizen butuh TV Samsung dan akun pengembang | Percobaan dua minggu dulu. Kalau gagal, waktunya untuk webOS |
| Sumber siaran berubah atau mati | Pemeriksaan sumber otomatis dan cadangan per saluran tetap jalan sepanjang tahun |
| Biaya server naik | Video tetap dari sumber aslinya, server hanya mengirim jadwal dan data kecil |

## Yang perlu diputuskan pemilik

1. TV Samsung mana yang dipakai untuk uji Tizen, dan siapa yang memilikinya.
2. Tanggal 5.0: Agustus (dekat 17 Agustus) atau September.
3. Mana yang digeser lebih dulu kalau waktu kurang. Usulan: tema komunitas.
