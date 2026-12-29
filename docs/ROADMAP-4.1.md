# Rencana ONCE 4.1: HP jadi remote, mouse, dan layar kedua

> **Terakhir diubah:** 2026-12-25 · **Pemilik:** [@fk0u](https://github.com/fk0u) · **Target rilis:** 30 Desember 2026

[← Roadmap](ROADMAP.md) · Status: **usulan**. Rencana jangka panjangnya di [ROADMAP-2027.md](ROADMAP-2027.md).

Tujuannya satu: **semua yang ingin dilakukan di TV bisa dilakukan dari HP**, termasuk mengganti foto, menggeser kursor, mengirim layar, dan mengendalikan TV saat Wi-Fi mati.

## Ringkasan

| Fitur | 30 Desember | Batasnya |
|---|---|---|
| Foto profil dan wallpaper lewat QR | **Siap** | HP dan TV di Wi-Fi yang sama |
| Foto profil dan wallpaper dari aplikasi HP | **Siap** | Sama |
| D-pad: tahan untuk mengulang, tahan OK, geser, angka | **Siap** | Penuh di ONCE, seadanya di aplikasi lain tanpa ADB |
| Kirim foto dan video dari HP ke TV | **Siap** | File milik sendiri, bukan video dari aplikasi ber-DRM |
| Foto dan video dari Safari di iPhone, iPad, atau Mac ke TV, tanpa aplikasi | **Siap**, belum diuji dengan iPhone asli | Halamannya harus tetap terbuka. Hanya berkas milik sendiri, bukan layar atau aplikasi lain |
| Tonton di mana, lirik, dan kurs | **Siap** | Datanya dari layanan luar yang bisa berubah atau berhenti. Kurs hanya tampil untuk Indonesia |
| Tema di semua halaman, tema buatan sendiri, bola dan pengingat, 16 bahasa | **Siap** | Terjemahan mesin, belum dicek penutur asli |
| Tema Nothing, dan Media saya (video, musik, foto di TV atau USB) | **Siap**, diuji di emulator | Belum diuji di TV asli dan dengan USB asli. Nama temanya perlu dipilih ulang sebelum masuk toko aplikasi |
| Paket ikon dan banner, gambar remote per perangkat | **Siap**, diuji di emulator | 98 aplikasi. Banner asli tetap jadi bawaan |
| Jadwal sholat tanpa internet | **Siap** | Dihitung di TV, dan cocok sampai ke menit dengan jadwal daring yang biasa dipakai ONCE |
| Legakan TV dari HP, dan skrip debloat | **Siap**, diuji di emulator | Butuh USB debugging. Pembaruan firmware bisa menyalakan aplikasinya lagi |
| Google Cast, AirPlay, Miracast | **Siap sebagai pintasan** | Memakai penerima yang sudah ada di TV |
| Mouse | **Beta**. Kursor ONCE tanpa ADB lulus di emulator (Android 9 dan 16), belum diuji di TV asli. Mouse lewat ADB bekerja di Mi TV Stick (24 Des) | Butuh satu izin di TV Android 7 ke atas, atau ADB. Aplikasi yang hanya dibuat untuk remote bisa mengabaikannya |
| Gamepad dari HP | **Beta**, bekerja di Mi TV Stick (24 Des), belum diuji dengan HP asli | Butuh ADB. Hanya permainan yang menerima gamepad |
| Transmisi layar HP Android ke TV | **Beta**, kodenya selesai, belum diuji di TV asli | Jeda kecil tetap ada, targetnya paling lama 200 ms |
| Sambungan HP dengan kode, dan remote di semua aplikasi | **Beta**, kodenya selesai, belum diuji di TV asli | Memakai layanan remote bawaan Android TV; kursor touchpad tetap butuh izin Aksesibilitas sekali |
| Transmisi layar dari Mac atau laptop | **Beta**, diuji dari Chrome ke TV tiruan | Butuh Chrome atau Edge versi baru |
| Penerima DLNA dan kirim tautan | **Beta**, kodenya selesai, belum diuji dengan aplikasi asli | Tidak termasuk layar iPhone, yang butuh AirPlay |
| Sumber TV (HDMI, konsol, antena) di Beranda | **Beta**, belum diuji di TV yang punya port | Mi TV Stick tidak punya port |
| Pasang ONCE di LG dan Samsung dari HP | **Beta** (LG) dan **alpha** (Samsung), diuji dengan TV tiruan | LG butuh Developer Mode, Samsung butuh sertifikat atas akun sendiri |
| Remote lewat Bluetooth, tanpa Wi-Fi | **Beta**, kodenya selesai, belum diuji di TV asli | HP Android 9 ke atas, dan tidak semua merek |

Beta berarti mati secara bawaan, diberi label, dan **ditarik dari rilis kalau tidak lulus uji di TV asli**. Isi yang sudah ada di `main` sejak 4.0.9 (tema Clean, pemasangan dari HP, saluran 000 tanpa layar kosong) ikut dirilis.

## Yang tidak bisa dijanjikan

- **"Tanpa delay" tidak mungkin.** Layar harus direkam, dikirim, dan dibuka lagi. Perkiraan untuk ONCE 100-200 ms di Wi-Fi 5 GHz, dan bisa 200-500 ms di 2,4 GHz yang ramai. Angka ini belum diukur. Sebut "jeda rendah".
- **ONCE tidak bisa menjadi penerima Google Cast.** Pengirimnya memeriksa sertifikat perangkat dari Google. Yang bisa: membuka penerima resmi yang sudah ada di TV.
- **ONCE tidak bisa menjadi penerima Miracast.** Android hanya memberi izinnya kepada aplikasi sistem.
- **ONCE tidak bisa menjadi penerima AirPlay.** Sudah dicoba dengan macOS 15.8 (24 Des): penerima percobaan tampil di daftar AirPlay dan berhasil dipasangkan, lalu Mac menolaknya sebelum mengirim gambar karena tidak ada autentikasi Apple (FairPlay, RSA, atau chip MFi). Kode terbuka yang meniru FairPlay status hukumnya tidak jelas, jadi tidak dipakai. Sebagai gantinya, foto dan video dari iPhone, iPad, dan Mac dikirim lewat Safari, dan aplikasi penerima AirPlay yang sudah ada di TV tetap bisa dibuka dari ONCE.
- **iPhone tidak bisa menjadi remote Bluetooth.** Apple tidak mengizinkannya. iPhone tetap memakai remote lewat Wi-Fi.
- **Netflix dan aplikasi sejenis tampil hitam** saat layar HP dikirim.

## Keadaan TV uji

Dibaca dari Mi TV Stick (Android 9, RAM 1 GB) pada 23 Desember, tanpa mengubah apa pun:

| Yang dicek | Hasil | Artinya |
|---|---|---|
| Bluetooth dan Bluetooth LE | Ada | Remote Bluetooth layak dicoba |
| Perintah `hid` dan izinnya untuk ADB | Ada | Mouse dan gamepad sungguhan layak dicoba tanpa aplikasi tambahan |
| Bantuan aksesibilitas ONCE | Mati | Remote HP sekarang tidak bisa menekan tombol di aplikasi lain |
| Google Cast bawaan | Ada | Pintasan Cast bisa langsung dipakai |
| Aplikasi penerima AirPlay dan DLNA | Ada | Pintasan AirPlay bisa langsung dipakai |
| Ruang kosong | 727 MB | Unggahan harus dibatasi |

## Rincian

### 1. Foto profil dan wallpaper

Halaman QR sudah bisa mengirim wallpaper. Foto profil, pemotongan gambar, dan pengiriman langsung dari aplikasi HP belum ada.

- **QR khusus foto.** QR yang sekarang memberi kendali penuh atas TV. QR baru hanya bisa mengunggah foto, berlaku 10 menit, dan mati saat halamannya ditutup.
- **Halaman foto** di browser apa pun: pilih, geser, perbesar, lihat hasilnya, kirim. Dalam semua bahasa ONCE.
- **Aplikasi HP:** tombol "Kirim ke TV" di Profil, tanpa perlu akun.
- **TV merapikan setiap gambar:** ukuran, arah foto, dan lokasi GPS dibuang. Tersimpan di TV saja, kecuali pengguna memilih menyimpannya ke akun.
- **Tema:** Classic tidak memakai wallpaper, jadi halaman foto mengatakannya. Clean dan Ringkas mendapat lapisan terang supaya tulisan tetap terbaca di atas foto gelap.
- **Anak dan tamu:** memakai wallpaper tema, dan unggahan ditolak saat profil itu aktif.

Yang harus diperbaiki lebih dulu, karena sudah ada di versi sekarang:

1. Unggahan yang terputus tetap disimpan dan dilaporkan berhasil.
2. Gambar yang sangat tinggi bisa menghabiskan memori, dan berisiko membuat Beranda gagal terbuka berulang kali.
3. Foto profil yang tidak persegi jadi gepeng.
4. Foto tegak dari HP bisa tampil miring.
5. Wallpaper dari akun terunduh tetapi tidak dipakai.
6. Wallpaper pilihan diganti sendiri setelah beberapa menit.

### 2. D-pad

- **Tahan arah** untuk bergerak terus dan makin cepat. **Tahan OK** untuk menu aplikasi.
- **Mode geser:** satu bidang besar, dengan getaran di setiap langkah.
- **Angka 0-9** untuk nomor saluran.
- **Tekanan lama tidak disimpan.** Sekarang, tombol yang ditekan saat sambungan putus dikirim semua ketika tersambung lagi. TV jadi bergerak sendiri.
- **Tombol tidak macet.** TV berhenti sendiri kalau kabar dari HP hilang setengah detik.
- **Aplikasi lain:** ONCE menawarkan bantuan aksesibilitas dengan penjelasan yang jelas. Tidak pernah dinyalakan diam-diam.

### 3. Mouse dan gamepad

- **Kursor ONCE, tanpa ADB:** titik di layar yang mengetuk, menahan, menyeret, dan menggulir lewat aksesibilitas. Dipakai lebih dulu kalau TV sudah mengizinkannya. Kalau belum, HP membuka halaman izinnya di TV dan lanjut sendiri. Di halaman yang tidak punya daftar, dua jari memindahkan pilihan seperti tombol panah. Kolom teks yang diketuk membuka papan ketik HP, kecuali untuk kata sandi.
- **Mouse asli sistem, lewat ADB:** HP membuat mouse virtual di TV memakai perintah `hid` bawaan Android. Dipakai kalau kursor ONCE belum diizinkan dan debugging menyala.
- **Gamepad dari HP** hanya lewat ADB, dengan perintah yang sama. Debugging di TV harus menyala dan mengizinkan HP itu, jadi pengguna yang mematikannya di akhir pemasangan perlu menyalakannya lagi.
- **Gamepad fisik** yang tersambung ke TV: X, Y, L1, R1, dan Start dirapikan di Beranda dan ONCE Live.
- Mati di profil anak, dan hanya lewat Wi-Fi rumah, bukan lewat server.

Banyak aplikasi TV mengabaikan mouse. Rilisnya harus menulis "di aplikasi yang mendukung".

### 4. Transmisi layar

- **Halaman "Transmisikan" di TV** menampilkan penerima yang benar-benar ada: Google Cast, AirPlay, atau Miracast, dengan langkah singkat untuk iPhone, Android, dan laptop.
- **Kirim foto dan video** dari menu Bagikan di HP. Diputar oleh pemutar ONCE, jadi jeda jaringan tidak terasa.
- **Dari Safari, tanpa aplikasi:** TV menampilkan kode QR (atau alamat dan kode untuk Mac), dan halaman itu menyerahkan potongan berkas yang diminta TV. Foto diubah dulu di HP menjadi JPEG seukuran TV, jadi HEIC terbuka dan data lokasinya tidak ikut.
- **Transmisi layar (beta)** dari HP Android: 720p, 30 gambar per detik, atau 60 kalau dekoder TV sanggup. Kalau HP tidak sanggup, gambarnya diperkecil supaya tetap tepat waktu. Suara butuh Android 10 ke atas dan izin aplikasi asalnya; suara Chrome, misalnya, tetap keluar dari HP. TV meminta persetujuan pertama kali, dan tombol Kembali selalu menghentikannya.
- Tidak pernah lewat server ONCE. Transmisi layar dienkripsi. Foto dan video dibaca TV lewat HTTP biasa di Wi-Fi rumah, dengan alamat acak yang hanya berlaku selama ditampilkan.

### 5. Remote tanpa Wi-Fi

- HP menyamar sebagai **keyboard dan mouse Bluetooth**. Ini bekerja di aplikasi apa pun, dan ONCE di TV tidak perlu melakukan apa-apa.
- Teknisnya Bluetooth klasik, bukan BLE. Jalur BLE hanya bisa mengendalikan ONCE, sehingga di Android 9 kurang berguna untuk aplikasi lain. Jalur itu menyusul.
- Dipasangkan lewat layar Bluetooth di ONCE. Pertama kali tetap butuh remote yang berfungsi.
- Halaman remote di HP harus terbuka selama dipakai.
- HP yang tidak mendukung mendapat pesan yang jujur, bukan tombol yang diam saja.
- Yang tidak bisa tanpa Wi-Fi: siaran, kirim foto, dan transmisi layar.

## Urutan kerja

| Tanggal | Pekerjaan | Harus terbukti sebelum lanjut |
|---|---|---|
| 23 Des | Uji penentu di TV asli: mouse `hid` dan pasangan Bluetooth | Kursor muncul, dan tombol dari HP bekerja di YouTube |
| 23-24 Des | Perbaikan enam bug foto, QR foto, foto profil | 20 unggahan berturut-turut tanpa TV memulai ulang |
| 24-25 Des | D-pad baru, angka, tekanan lama tidak dikirim ulang | Wi-Fi diputus saat tombol ditahan: TV berhenti |
| 25-26 Des | Kirim foto dan video, halaman Transmisikan | Video 1080p diputar 10 menit |
| 26-27 Des | Beta: mouse, gamepad, remote Bluetooth | Lulus di TV asli dan minimal satu HP |
| 27-28 Des | Beta: transmisi layar | Jeda tengah paling lama 200 ms, 30 menit tanpa crash |
| **28 Des malam** | **Fitur dikunci.** Yang belum lulus ditarik | |
| 29 Des | Uji semua di emulator (aplikasi TV: Android 6, 9, 14; aplikasi HP: Android 8 ke atas) dan TV asli, terjemahan, catatan rilis, tanggal di kebijakan privasi (`legal.ts` dan `legal.updated`) | Semua pemeriksaan hijau |
| 30 Des | Rilis 4.1.0 | Persetujuan pemilik |

**Kalau waktu kurang, yang digeser lebih dulu:** gamepad dari HP, lalu transmisi layar, lalu remote Bluetooth. Perbaikan bug foto dan D-pad tidak boleh digeser.

## Aturan keamanan

| Risiko | Penjaganya |
|---|---|
| Orang lain di Wi-Fi mengambil alih layar | Hanya HP yang sudah dipasangkan, dan TV bertanya saat pertama kali |
| QR foto dipotret orang lain | Hanya bisa mengunggah, 10 menit, paling banyak 5 kali |
| QR kirim foto dan video dipotret orang lain | Hanya bisa menampilkan berkas, tidak bisa mengendalikan TV. Berhenti berlaku saat layarnya ditutup, dan hanya dari Wi-Fi yang sama |
| Layar HP menampilkan pesan pribadi | Peringatan sebelum mulai |
| HP Bluetooth menjadi keyboard penuh | Dipasangkan hanya atas permintaan. Untuk memutusnya, hapus HP itu di setelan Bluetooth TV; ONCE menunjukkan caranya |
| Transmisi atau kursor lewat internet | Ditolak kalau datang lewat server |

## Yang dibutuhkan dari pemilik

1. Izin memasang versi uji di Mi TV dan membuat mouse virtual sementara untuk uji penentu.
2. Satu HP Android 9 ke atas untuk uji Bluetooth dan transmisi layar, dan satu iPhone untuk foto HEIC dan AirPlay.
3. Persetujuan rilis pada 30 Desember.

## Sesudah 4.1

- Jalur BLE ke ONCE.
- Foto dan wallpaper berbeda untuk setiap profil.

## Sumber

- [Batas profil Bluetooth HID di Android](https://developer.android.com/reference/android/bluetooth/BluetoothHidDevice)
- [Perintah `hid` di Android 9](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/pie-release/cmds/hid/README.md)
- [Pemeriksaan sertifikat Google Cast](https://chromium.googlesource.com/openscreen/+/refs/heads/main/cast/sender/channel/cast_auth_util.cc)
- [Izin Miracast di Android 9](https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-9.0.0_r1/core/res/AndroidManifest.xml)
- [Batas perekaman layar Android](https://developer.android.com/media/grow/media-projection)
- [UxPlay, penerima AirPlay sumber terbuka](https://github.com/FDH2/UxPlay)
