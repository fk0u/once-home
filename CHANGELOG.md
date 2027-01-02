# Changelog

Catatan rilis ONCE (dulu Tahoe TV). Bagian versi yang dirilis otomatis menjadi catatan rilis GitHub, dan tampil di aplikasi
(TV: Pusat Kontrol → Tentang · HP: Setelan · Desktop: Setelan → Tentang & pembaruan).

## Unreleased

- **Legakan TV kini mengenal jauh lebih banyak merek.** Daftar aplikasi bawaan yang aman dimatikan bertambah 73, untuk TCL, Xiaomi, Skyworth, Coocaa, Changhong, Hisense, Toshiba, Sony, dan Philips: pelacak tontonan, pengirim laporan, iklan, dan mode demo toko. Tombol Input, HDMI, remote, dan pembaruan TV dijaga supaya tidak ikut mati. Semuanya bisa dinyalakan lagi.
- **Trans TV dan Trans7 tidak lagi buram parah.** Salah satu alamat siarannya hanya mengirim gambar 160×90, tetapi dipilih lebih dulu karena paling cepat menjawab. TV dan HP kini mendahulukan pemutar resmi stasiunnya (720p), dan sumber di bawah 360p hanya dipakai kalau yang lain gagal.
- **TV: daftar saluran tidak lagi hilang dan menyisakan saluran 000 saja.** Kalau server saluran tidak menjawab, misalnya tepat setelah pembaruan, ONCE dulu menganggap daftar kosong itu benar selama 6 jam. Kini daftar terakhir tetap dipakai, disimpan di tempat yang tidak ikut terhapus saat cache dibersihkan, dan ONCE mencoba lagi sendiri.
- **TV: kalau ONCE terus menutup, selalu ada jalan keluar.** Halaman pemulihan kini juga muncul saat yang bermasalah adalah pengaturan awal, bisa membuka layar utama bawaan merek TV apa pun, dan tombol Home tidak lagi menarik TV kembali ke ONCE selama ONCE belum berjalan normal.
- **TV: layar pembuka tidak lagi membuat TV beku.** Di sebagian TV dan TV box, animasi pembuka ONCE menunggu pemutar video TV yang tidak pernah menjawab, sehingga layar dan remote ikut macet. Kini ONCE tidak menunggunya, dan TV yang pernah macet di situ memakai animasi ringan.
- **TV: halaman jadwal bola tidak lagi macet** di TV dengan daftar saluran yang panjang. Jadwal tampil dulu, lalu saluran penayangnya menyusul.
- **TV: ONCE kembali sendiri setelah TV dinyalakan.** Kalau TV melupakan ONCE sebagai layar utama saat dimatikan, ONCE kini terbuka sendiri dan menawarkan diri lagi. Kalau itu terulang, ONCE menawarkan agar tombol Home langsung membukanya.
- **HP: siaran yang hanya terdengar suaranya kini diperbaiki sendiri.** Kalau gambarnya berhenti atau gelap, pemutar disiapkan ulang, lalu sumber lain dicoba.
- TV: ONCE tidak lagi menutup saat menerima notifikasi di Android 6 dan 7, atau saat HP terhubung tepat ketika Beranda ditutup.
- **TCL: ONCE tidak lagi ditutup oleh Safety Guard bawaan TV.** Penjaga memori TCL menutup ONCE begitu aplikasi lain dibuka, sehingga tombol Home dan remote HP berhenti menjawab. Pemasangan dari HP kini memberi ONCE izin untuk tetap berjalan. TV yang sudah terpasang cukup membuka Legakan TV sekali di HP.

## 4.1.1

**ONCE v4.1.1** · Trans TV dan Trans7 lebih tajam dan terbuka lagi di HP, saluran nasional kembali di TV LG, dan ONCE Live kini aplikasi sendiri di TV.

- **Trans TV dan Trans7 lebih tajam.** Di HP, siaran yang mulai dari kualitas rendah kini naik sendiri begitu jaringan sanggup. Di TV, pemutar resminya tidak lagi tertahan di 480p setelah jaringan sempat tersendat: gambarnya kembali ke 720p, kualitas tertinggi yang disediakan stasiunnya.
- **HP: Trans TV dan Trans7 tidak lagi berakhir di "belum ada sinyal".** Kalau alamat siarannya menolak, HP kini memutar pemutar resmi stasiunnya, seperti di TV. RCTI, MNCTV, GTV, dan iNews punya cadangan yang sama.
- HP dan TV: setelah kualitas diturunkan karena jaringan tersendat, kualitasnya kembali naik lebih cepat.
- **LG: saluran nasional kembali terisi.** Indosiar, tvOne, Kompas TV, MDTV, Moji, dan RTV kini ada di LG, dan daftar saluran punya alamat cadangan untuk TV lama yang menolak alamat utamanya.
- LG keluaran 2021 ke bawah: RCTI, MNCTV, dan GTV tidak lagi membuka layar hitam. Pemutar resminya membutuhkan LG keluaran 2022 ke atas.
- Garuda TV tidak lagi memutar siaran RTV.
- **TV: ONCE Live kini aplikasi sendiri.** Ada di daftar aplikasi TV, dan memilihnya langsung membuka siaran, bukan lapisan di atas Beranda. Halaman Film, Rekaman, dan Jadwal ada di menu tahan OK pada ONCE Live.
- **Pesan saat siaran gangguan lebih jelas.** Layarnya menyebut saluran yang bermasalah dan mengingatkan untuk mengecek koneksi internet, di TV, HP, LG, Samsung, dan komputer.
- **Internet mati? ONCE bilang.** Membuka siaran tanpa internet kini menampilkan "Internetmu mati", dan siarannya terbuka sendiri begitu internet menyala. Wi-Fi yang tersambung tetapi tidak ada internetnya juga ketahuan.

## 4.1.0

**ONCE v4.1.0** · Trans TV dan Trans7 kini lewat server ONCE yang baru, dengan cadangan otomatis; layar HP dan laptop bisa tampil di TV, dan ada tema Nothing serta Clean.

### Tampilan TV
- **TV: tema berlaku untuk seluruh ONCE.** Pengaturan, Pusat Kontrol, pilih profil, layar PIN, jadwal, cuaca, dan halaman lainnya kini punya tata letak dan warna sendiri di Material Flow, Clean, dan Classic.
- **TV: Beranda Clean yang baru.** Isinya jam besar di tengah, satu tombol Pusat Kontrol di pojok, dan satu baris ikon aplikasi di atas wallpaper. Bilah atas yang lama sudah tidak ada: Wi-Fi ada di Pusat Kontrol, Pengaturan ada di dock.
- **Tema saya.** Pilih tema siap pakai atau rancang sendiri di Setelan → Tampilan → Tema saya. Dari HP atau laptop, atur warna, sudut, huruf, dan bagian yang tampil, atau tulis CSS-nya dari template. Temanya bisa disimpan, diunduh, dan dibagikan sebagai berkas .css.
- **TV: paket ikon dan banner ONCE.** 98 aplikasi populer, dari YouTube, Netflix, dan Vidio sampai VLC dan Plex, digambar ulang dengan satu gaya. Pilih ONCE Warna, Gelap, atau Terang di Setelan → Tampilan → Ikon dan banner, dan lihat contohnya langsung dengan aplikasi di TV-mu. Satu aplikasi juga bisa diatur sendiri: tahan OK di aplikasinya. Bawaannya tetap banner asli; paket ini mengisi aplikasi yang tidak punya.
- TV: aplikasi yang sedang dipilih tampil dengan latar berwarna dan lambangnya yang besar, dan warna ubinnya tidak lagi memudar.
- TV: aplikasi yang tidak punya banner mendapat banner dengan warna dan ikonnya sendiri. ONCE Live, Music, dan Karkade punya gambar khas masing-masing. Banner asli aplikasi tetap dipakai.
- TV: Material Flow lebih rapi. Banner utama, kartu saluran, dan halaman detail memakai warna logo salurannya, dan banner aplikasi tampil utuh.
- **Modul Beranda.** Tambah kartu ke Beranda TV: jam negara lain, hitung mundur, catatan, berita dari situs pilihanmu (RSS atau JSON), jadwal bola, acara yang sedang tayang, dan kurs. Urutkan, ubah, atau lepas dari TV atau dari HP. Berlaku di semua tema.
- **Pilih tampilan dengan pratinjau besar.** Tema Beranda dan tampilan ONCE Live kini dipilih dari pratinjau sebesar layar, jadi hasilnya terlihat sebelum dipakai.
- **TV: tema Nothing.** Hitam putih, huruf titik, dan satu warna merah. Beranda berisi jam analog, tanggal, jadwal sholat, status Wi-Fi, pintasan input, Timer tidur, dan satu deret aplikasi; tanpa rekomendasi film. Ada sisi gelap dan terang, dan ikon aplikasi bisa hitam putih atau asli. Pilih di Setelan → Tampilan → Tampilan Beranda, atau di awal pemasangan.
- TV: tema Nothing punya jam layar penuh, yang juga jadi screensaver-nya. Jamnya bergeser tiap menit supaya layar OLED aman.
- TV: tema Clean kini juga bisa dipilih di awal pemasangan.
- **TV: mode tenang.** Screensaver baru: jam redup di layar hitam dengan cahaya lembut yang warnanya ikut waktu, bergeser sedikit tiap menit. Buka dari Pusat Kontrol, atau pilih di Setelan → Tampilan → Screensaver supaya terbuka sendiri setelah 5 menit Beranda tidak disentuh.
- TV: setelan tampilan kini berlaku di semua layar. Jam 12/24 jam dipakai juga di jadwal, panduan TV, dan pencarian, ukuran jam dan sapaan berlaku di tema Clean dan Nothing, ukuran teks berlaku di Setelan, pencarian, dan ONCE Live, dan kurangi gerakan mematikan animasi yang tadinya terlewat.
- TV: kontras tinggi langsung berlaku begitu dinyalakan.
- TV: tombol **Gambar** di Pusat Kontrol membuka setelan layar TV, lengkap dengan resolusi yang sedang dipakai.

### Privasi
- **Bagikan yang sedang diputar, kalau Anda mau.** Sakelar baru di pengaturan TV, HP, dan desktop, mati dari awal. Kalau dinyalakan, tim ONCE bisa melihat saluran yang sedang diputar, alamat IP, dan perkiraan kota untuk membantu mencari masalah. Tidak ada riwayat, tidak ada data dari profil Anak, dan datanya dihapus begitu sakelar dimatikan.

### Dari HP ke TV
- **Tampilkan foto dan video dari HP di TV.** Pilih di aplikasi HP (Profil → Tampilkan di TV), atau tekan Bagikan di galeri lalu pilih ONCE. Berkasnya diputar langsung dari HP lewat Wi-Fi yang sama, tidak disalin ke TV. Jeda, geser, dan pindah berkas bisa dari HP maupun remote TV, dan HP boleh dikunci.
- **Foto dan video dari iPhone, iPad, atau Mac ke TV, tanpa aplikasi.** Pindai kode QR di TV (Setelan → Jaringan & HP → Transmisikan ke TV ini), lalu pilih foto dan video di Safari. Di Mac, buka alamat yang tampil di TV, ketik kodenya, dan bisa langsung taruh berkasnya di halaman itu. Tidak ada yang disimpan di TV, dan halamannya perlu tetap terbuka selama diputar. HP Android dan laptop Windows juga bisa.
- TV: halaman **Transmisikan ke TV ini** di Setelan → Jaringan & HP. Isinya cara menampilkan foto dan video lewat ONCE, dan penerima yang ditemukan di TV itu, seperti Google Cast atau AirPlay, dengan langkah untuk iPhone, Android, dan laptop.
- **Transmisi layar dari HP Android (beta).** Apa pun yang tampil di HP ikut tampil di TV, lengkap dengan suaranya di Android 10 ke atas. Buka dari tab Remote, atau dari Profil → Transmisi layar. Cukup masukkan kode dari TV sekali, dan tombol Kembali di TV selalu menghentikannya. Gambarnya terenkripsi dan tidak keluar dari Wi-Fi rumah. Netflix dan sejenisnya tampil hitam, dan suara Chrome tetap keluar dari HP, karena aplikasinya melarang. Tidak bisa di profil Anak.
- **Foto profil dan wallpaper dari HP**, lewat aplikasi atau kode QR di TV tanpa memasang aplikasi.
- **Skrip debloat yang aman** (`tools/debloat.sh`). Menampilkan dulu apa yang bisa dimatikan di TV-mu, lalu mematikannya kalau kamu minta. Paket penting selalu ditolak, dan semuanya bisa dinyalakan lagi dengan satu perintah.
- **HP: Legakan TV.** Matikan aplikasi bawaan TV yang tidak pernah dibuka, langsung dari HP (Profil → Legakan TV). Yang aman dimatikan dipisah dari yang mungkin masih kamu pakai, tidak ada yang dihapus, dan semuanya bisa dinyalakan lagi di halaman yang sama. Bisa juga mengosongkan cache semua aplikasi. Butuh USB debugging di TV.

- **Transmisi layar dari MacBook dan laptop (beta).** Di aplikasi komputer, buka Cast, pilih TV, lalu pilih layar, jendela, atau tab di browser. Gambar dan suaranya tampil di TV lewat Wi-Fi yang sama. Butuh Chrome atau Edge versi baru.
- **Mac: transmisi layar tanpa browser.** Di macOS 14 ke atas, pilih TV di Cast, lalu pilih layar, jendela, atau aplikasi di jendela pemilih bawaan macOS. Tidak perlu Chrome dan tidak perlu izin Perekaman Layar. Suaranya ikut. Tombol "Pakai browser saja" tetap ada.
- **Terima cast dari aplikasi lain (beta).** ONCE kini penerima DLNA: aplikasi di Android, iPhone, dan komputer yang bisa memutar ke DLNA menemukan TV-mu dan mengirim video, musik, atau foto. Bisa dimatikan di Setelan → Jaringan & HP.
- **Aplikasi baru: ONCE Cast.** Satu layar penerima dengan nama TV, kode QR, dan alamat untuk mengirim dari HP atau komputer. Ada sebagai ubin di Beranda ONCE, dan sebagai APK sendiri untuk TV yang tetap memakai layar utama bawaannya. APK itu menerima selama aplikasinya terbuka, dan menawarkan versi baru sendiri.
- **Kirim tautan ke TV.** Tempel tautan video atau halaman di aplikasi HP, aplikasi komputer, atau halaman kirim di browser. Di Android bisa juga lewat Bagikan → ONCE.
- Layar iPhone belum bisa ditransmisikan lewat ONCE karena Apple hanya mengizinkannya lewat AirPlay; foto, video, dan tautan dari iPhone tetap bisa.

### Remote dan kendali
- **Sambungkan HP cukup dengan kode.** TV menampilkan kode, HP memasukkannya, dan HP itu langsung tersambung. Cukup sekali, tanpa menunggu izin di TV.
- **Remote HP berfungsi di semua aplikasi (beta).** Di Android TV dan Google TV, HP dan layanan remote bawaan TV disambungkan sekali dengan kode. Setelah itu tombol arah, OK, Kembali, Home, volume, dan daya berfungsi di aplikasi mana pun, tanpa izin Aksesibilitas. Kursor touchpad tetap butuh izin itu sekali.
- **Sumber TV di Beranda.** Port HDMI, konsol game, dekoder, dan antena tampil sebagai modul di Beranda beserta yang sedang tersambung, dan bisa dipilih dari remote HP. TV Box dan stick tidak punya port seperti ini.
- **TV: Kenali remote.** ONCE mengenali perangkatmu dan menggambar remote aslinya, dari Xiaomi, Chromecast, TCL, Sony, dan Polytron sampai STB IndiHome dan TV box. Tekan tombolnya, dan tombol itu menyala di gambar beserta fungsinya di ONCE. Ada di Setelan → Perangkat, dan remote yang sama menyambut saat ONCE baru dipasang. Tombol yang belum dikenal tercatat di log TV.
- **HP lebih cepat menemukan TV dan tersambung.** Di sebagian jaringan rumah, TV butuh lebih dari 4 detik untuk menjawab setiap permintaan dari HP, sampai kadang tidak ditemukan. Sekarang langsung dijawab.
- Remote HP: tahan tombol arah untuk mengulang, tahan OK untuk opsi, dan mode geser.
- **Cari remote yang hilang.** Dari HP, TV memancing remote dan memberi tahu begitu remotenya bergerak atau ditekan, dan HP mencatat di mana terakhir ditemukan. Remote inframerah tidak bisa dilacak; HP bisa dipakai sebagai gantinya. Sebaliknya, TV bisa membunyikan HP yang hilang.
- **HP jadi touchpad untuk TV (beta).** Geser untuk menggerakkan kursor, ketuk untuk membuka, dan pakai dua jari untuk menggulir, ke samping juga bisa. Ketuk kolom teks di TV, dan papan ketik HP langsung terbuka. Cukup izinkan ONCE sekali di TV, tanpa opsi pengembang; HP membuka halaman izinnya dan lanjut sendiri. Bisa juga dari browser HP, tanpa memasang aplikasi. Butuh TV Android 7 ke atas. Aplikasi yang hanya dibuat untuk remote bisa mengabaikannya, dan kursor tidak bisa dipakai di profil Anak.
- **HP jadi gamepad untuk TV (beta).** Berlaku di permainan yang menerima gamepad. Butuh debugging di TV.
- HP: tombol Ketik di tab Remote langsung membuka papan ketik, dan tombol kirimnya menekan cari atau lanjut di TV.
- **Remote Bluetooth (beta).** HP bisa mengendalikan TV tanpa Wi-Fi, di aplikasi apa pun. Pasangkan sekali lewat setelan Bluetooth TV. Butuh Android 9 ke atas, dan tidak semua merek HP mendukungnya.
- HP: remote ONCE lebih cepat dibuka lewat widget, tombol di panel cepat, dan menu tahan di ikon aplikasi.
- TV: **tombol Kembali mundur satu langkah.** Dari halaman di dalam halaman, Kembali membuka halaman sebelumnya, tidak lagi langsung ke Beranda.
- TV: **port HDMI dan AV jadi ubin** di Semua aplikasi, jadi PS4 atau dekoder bisa disematkan ke Dock dan dibuka sekali tekan (#323). TV Box dan stick tidak punya port seperti ini.

### ONCE di TV LG dan Samsung
- **Pasang ONCE di TV LG dari HP (beta).** Aplikasi HP memandu langkah di TV satu per satu, lalu mengirim dan memasang ONCE sendiri. Tidak perlu komputer.
- **Pasang ONCE alpha di TV Samsung dari HP.** Panduannya lengkap di aplikasi HP. Samsung mewajibkan sertifikat atas akunmu sendiri, yang dibuat sekali di komputer; setelah itu cukup dari HP. Belum dicoba di TV Samsung sungguhan.

### Film, musik, dan info harian
- **Tonton di mana.** Cari film atau serial dan lihat layanan resmi yang menayangkannya di negaramu: gratis, langganan, sewa, atau beli. Pilih layanannya, dan ONCE membuka aplikasinya. Ada di Pusat Kontrol, di Pustaka, dan di Pencarian TV. Di HP ada di Profil, dan judulnya bisa langsung dibuka di TV.
- TV: **lirik lagu yang sedang diputar di HP**, berjalan mengikuti lagunya. Buka dari Pusat Kontrol saat HP memutar musik.
- HP: halaman **Lagu dan lirik** untuk mencari lagu, membaca liriknya, dan mencarinya di YouTube TV.
- TV dan HP: **Kurs dan pasar** berisi dolar AS, dolar Singapura, ringgit, riyal, dan Bitcoin dalam rupiah, serta angka IHSG. Hanya tampil kalau negaramu Indonesia.
- **TV: Media saya.** Putar video, musik, dan foto yang ada di TV atau di USB, lengkap dengan antrean dan slide show. Ada di Pusat Kontrol. TV bertanya dulu sebelum ONCE boleh membaca berkasnya, dan tidak ada yang dikirim ke mana pun.
- **TV: jadwal sholat tetap ada tanpa internet.** ONCE menghitungnya sendiri di TV, dengan metode Kemenag RI atau metode lain pilihanmu. Pilihan kota Indonesia bertambah jadi 40.

### Bola
- **Utamakan bola.** Kalau dinyalakan, pertandingan terdekat dan saluran yang menayangkannya tampil duluan di Beranda. Ada juga halaman Jadwal bola di Pusat Kontrol.
- **Pengingat tayang.** TV mengingatkan 10 menit sebelum pertandingan mulai, lengkap dengan salurannya. Untuk film dan serial, TV memberi tahu saat judulnya sudah ada di layanan resmi, lengkap dengan nama layanannya.
- **Jadwal dan hasil bola voli** di panel pertandingan: liga putri Korea, serta liga putra dan putri Italia (#272). Pertandingan selesai yang skornya belum ada tidak lagi ditampilkan sebagai hasil.

### Saluran 000
- Saluran 000: film dan dokumenter yang tidak bisa diputar kini diganti iklan, jadwal, dan musik ONCE sampai acara berikutnya. Layarnya tidak lagi kosong.
- Saluran 000: sebelum setiap acara ada pengantar "Sesaat lagi Anda akan menyaksikan" dengan nama acaranya, suara penyiar, musik, dan beberapa detik cuplikan acaranya.

### Bahasa
- **16 bahasa.** Tambahan: Melayu, Thai, Vietnam, Prancis, Portugis (Brasil), Jerman, dan Turki. Bahasa Arab, Hindi, Korea, Jepang, Rusia, dan Spanyol kini lengkap, tidak lagi bercampur bahasa Inggris. Terjemahannya dibuat mesin; kalau ada yang janggal, laporkan ya.
- TV: pesan saat memasang Musik dan Karkade, perangkat rumah, dan kiriman dari HP ikut bahasa TV, tidak lagi selalu bahasa Indonesia.
- **TV dalam bahasa Arab: Beranda dan semua halaman kini tertata rapi.** Sebelumnya ubin aplikasi, Pengaturan, dan Pencarian bertumpuk di tepi kanan layar.
- TV dan desktop: nama waktu sholat mengikuti bahasa yang dipilih, di 16 bahasa. Sebelumnya selalu Subuh, Dzuhur, Ashar.
- Sapaan malam di bahasa lain sekarang sapaan saat bertemu, misalnya "Good evening", bukan ucapan sebelum tidur.
- Jam 11 siang, sapaan di bahasa seperti Inggris masih "Good morning". Sebelumnya sudah "Good afternoon".

### ONCE Live
- **Live TV di browser: semua saluran yang ada di aplikasi.** Daftar di [once.kousozo.tech/watch](https://once.kousozo.tech/watch) kini sama dengan TV, dari saluran nasional sampai TV daerah, dengan sumber cadangan yang dicoba otomatis. Saluran yang tidak bisa diputar di browser diberi tanda, dan yang punya pemutar resmi langsung diarahkan ke situsnya.
- **Trans TV, Trans7, RCTI, MNCTV, GTV, dan iNews punya cadangan baru: pemutar resmi stasiunnya.** Kalau sumber biasa tidak bisa diputar, ONCE pindah ke situ sendiri, di Android TV dan LG keluaran 2020 ke atas. RCTI+ membatasi lama menonton tanpa akun di sebagian acara, dan ONCE mengikuti batas itu.
- **Daftar saluran ONCE sendiri (server-once.kousozo.tech) kini benar-benar diambil lebih dulu** di TV, HP, desktop, LG, dan Samsung. Sebelumnya server luar masih mendahuluinya. Server itu sekarang jadi cadangan. Kalau kamu memasukkan playlist sendiri, playlist-mu tetap yang pertama.
- TV: sumber yang menolak TV-mu tidak lagi dicoba berulang-ulang. ONCE langsung ke sumber berikutnya, dan mengingatnya selama seminggu.
- Android TV: RCTI, MNCTV, GTV, dan iNews selalu mencoba semua siaran langsungnya dulu. Pemutar resmi baru dipakai kalau semuanya gagal, jadi internet yang sempat putus tidak lagi memindahkanmu ke sana.
- LG keluaran 2020 ke atas: keenam saluran itu selalu ada di daftar, juga saat salah satu server daftarnya sedang mati.
- LG keluaran 2022 ke atas: pemutar resmi RCTI, MNCTV, GTV, dan iNews mulai tanpa suara. Arahkan pointer remote ke "CLICK TO UNMUTE" lalu tekan OK.

### Samsung
- **ONCE untuk TV Samsung, versi alpha.** Untuk TV keluaran 2018 ke atas, dipasang dari komputer dengan akun Samsung-mu sendiri (lihat `tizen/README.md`). Belum pernah dicoba di TV Samsung sungguhan, jadi belum ada di halaman rilis.

### TV: perbaikan
- **Layar TV hitam setelah ONCE dipasang dari HP.** Di sebagian TV, launcher bawaan dimatikan padahal ONCE tidak berhasil jadi layar utama, jadi yang tersisa layar hitam, juga setelah TV dimulai ulang. Sekarang launcher bawaan langsung dinyalakan lagi. Kalau HP terputus di tengah pemasangan, TV menyalakannya sendiri dalam 4 menit.
- **Kalau ONCE terus menutup sendiri, TV menampilkan halaman bantuan**, bukan layar hitam. Dari situ kamu bisa mencoba lagi atau menyalakan layar utama bawaan TV.
- TV yang kotanya diatur dari aplikasi HP: mengganti bahasa saluran tidak lagi menghapus kota dan memulai pengaturan awal dari nol.
- ONCE bisa menerima kiriman dari aplikasi lain begitu TV menyala. Sebelumnya menunggu daftar saluran dan jadwal selesai dimuat.
- Panel Input di Pusat Kontrol memberi tahu kalau TV tidak punya port HDMI, antena, atau drive. Sebelumnya kosong.
- Kode QR di Kebijakan privasi tidak lagi menempel di tepi layar.
- Pesan jaringan, Kirim log, Rumah pintar, dan ONCE Arcade kini mengikuti bahasa yang dipilih.
- **ONCE tidak lagi kehabisan memori di belakang aplikasi lain.** Saat kamu pindah dari ONCE Live ke aplikasi lain, saluran yang dijeda melepas memorinya setelah 30 detik (lebih cepat kalau memori TV menipis), lalu kembali ke siaran langsung saat kamu balik. Logo saluran yang tidak muat dilewati, tidak lagi menutup aplikasi.
- **ONCE Live menyisakan lebih banyak ruang untuk siaran berikutnya di TV bermemori kecil.** Video yang sudah ditonton tidak lagi ikut memenuhi penyangga siaran.
- **TV: tombol Home kini bisa membuka ONCE di TV yang selalu kembali ke beranda bawaannya.** Di banyak TV Google dan Android TV, Android selalu mendahulukan beranda bawaan dan tidak pernah menampilkan pilihan. Buka Setelan → Tampilan → Jadikan ONCE layar utama. ONCE menjawab tombol Home sendiri lewat izin aksesibilitas, juga setelah TV dinyalakan. Bisa dimatikan di tempat yang sama.
- **TV: "Jadikan ONCE layar utama" selalu punya jalan lanjutan.** Kalau TV tidak menampilkan pilihan layar utama, atau pilihannya tidak tersimpan, ONCE langsung menawarkan tombol Home lewat izin aksesibilitas. Kalau ONCE dipasang dari HP, izinnya cukup satu kali OK, tanpa mencari di setelan TV. Setelah ONCE diperbarui dan TV lupa pilihannya, ONCE bertanya lagi.
- TV: saat mengunduh pembaruan, Setelan → Tentang kini menampilkan persentasenya. Sebelumnya yang tampil nomor versi.
- TV Android 11 ke atas: ONCE tidak lagi mengira dirinya sudah jadi layar utama padahal belum.
- TV: tidak lagi menutup saat menekan favorit sebelum daftar saluran siap, atau saat membuka aplikasi yang baru saja dihapus.
- TV: daftar saluran disusun lebih ringan, supaya TV yang lambat tidak tersendat saat ONCE dibuka.
- TV: Music dan Karkade sekarang bisa dilepas dari Dock, dan tidak kembali sendiri. Pasang lagi kapan saja dari Semua aplikasi.
- TV: tahan OK di aplikasi untuk melepas, menggeser, atau melihat infonya, sekarang juga di tema Material Flow dan Classic.
- TV: di Setelan, tombol atas dan bawah tidak lagi melompat ke daftar sebelah. Kanan selalu ke baris pertama.
- TV: tanggal Hijriah di halaman Shalat kini ikut berganti setiap hari, sama dengan yang di Beranda.
- TV: App library di tema Clean dirapikan. Ikon tidak lagi bertumpuk, dan setelah membuka aplikasi, Kembali membawamu ke App library lagi.
- TV: halaman cuaca saat hujan tidak lagi tembus ke Beranda di belakangnya, dan warna langitnya kembali terang.
- TV: roda mouse, dan geser dua jari di mouse HP, menggulir halaman semua aplikasi.
- TV: setelah mencari di Jadwal TV, papan ketik TV menutup sendiri, jadi hasilnya langsung terlihat.
- TV: tekanan arah gamepad yang cepat tetap terhitung di Beranda walau layarnya sedang sibuk, misalnya saat pratinjau saluran mulai tampil. Menahan arah atau stik sekarang terus bergerak, seperti di remote.
- TV: hitungan mundur sholat dan cuaca di sapaan Beranda ikut berjalan saat TV didiamkan. Sebelumnya angkanya berhenti sampai tombol remote ditekan.
- TV: pindah otomatis ke HDMI saat konsol dinyalakan kini juga jalan setelah TV baru dicolok atau dimulai ulang. Sebelumnya fitur ini mati kalau ONCE lebih dulu siap daripada port HDMI-nya (#323).
- TV: kalau kota belum diatur, membuka Cuaca langsung mengajakmu memilih kota. Sebelumnya hanya muncul tulisan memuat yang tidak pernah selesai.
- TV: sapaan di ONCE Live kini sama dengan yang di Beranda, termasuk lewat tengah malam.
- **TV Android 6 dan 7: tulisan lebih tebal dan mudah dibaca.** Sebelumnya semua huruf tampil sangat tipis.
- TV Android 6: ikon Bluetooth, centang, silang, panah kembali, dan sebelas ikon lain kini tampil utuh.
- TV: di tema Nothing, tombol Wi-Fi dan Bluetooth langsung hilang dari Beranda begitu pindah ke profil Anak.
- TV: kota yang dikirim dari aplikasi pemasang kini juga dipakai untuk jadwal sholat besok.
- TV: di awal pemasangan, tombol kanan dari kolom pencarian langsung ke Lanjut.

### HP: perbaikan
- HP: saat memasang ONCE, beranda bawaan buatan merek TV juga dimatikan, tidak hanya buatan Google. Kalau TV menolak atau hasilnya tidak membantu, semuanya dinyalakan lagi, dan HP menunjukkan langkah berikutnya. Pulihkan TV mengembalikannya dari HP mana pun.
- HP: TV yang ditemukan tampil dengan nama yang dikenal, misalnya Mi TV Stick, bukan MiTV-AESP0.
- HP: tidak lagi crash saat TV dimatikan sewaktu ONCE punya akses notifikasi. Lagu yang diputar di HP dan pemberitahuan dari TV juga sampai lagi; sebelumnya TV menolak sambungannya.
- HP sebagai gamepad: tekanan arah yang cepat tidak lagi hilang di Wi-Fi yang tersendat, termasuk tekanan pertama setelah halamannya dibuka.
- HP: Profil terbuka jauh lebih cepat, dan daftar saluran yang panjang diurutkan lebih ringan di HP maupun TV.
- HP: saat mengetik IP TV, tombol di papan ketik langsung menyambungkan.
- HP: tombol **Kirim laporan** menunjukkan bahwa laporannya sedang dikirim, jadi satu laporan tidak lagi terkirim berkali-kali.
- HP: pemberitahuan ONCE kini juga masuk saat aplikasinya tertutup. Sebelumnya pengecekannya di latar belakang tidak pernah berjalan.
- HP Android 8: halaman Remote Bluetooth menampilkan keterangan bahwa HP-nya belum didukung, tidak lagi menutup aplikasi.

## 4.0.9

**ONCE v4.0.9** · Saluran 000 lebih jarang tersendat, dan TV pindah sendiri ke HDMI saat konsol dinyalakan.

### Saluran 000
- Jadwal baru: SpongeBob siang hari, Viral Hits, On The Spot, dan K-Pop ON dari playlist Apple Music yang sedang ramai.
- **Video diputar sampai selesai.** Tidak ada lagi acara yang terpotong di tengah. Acara berikutnya menunggu, dan jam di jadwal mengikuti durasi video yang sebenarnya.
- **Jeda iklan dengan musik.** Hitam Putih, On The Spot, dan acara lain yang punya beberapa sesi kini berhenti sebentar di antara sesinya. Iklannya milik ONCE sendiri: ONCE, Tipack, AortaLink, dan jasa kousozo.tech, dengan kode QR yang bisa dipindai. Sesudah itu sesi berikutnya langsung lanjut.
- **Promo acara** tampil di antara dua acara dan saat ada waktu kosong: acara berikutnya, jadwal hari ini, dan acara nanti malam. Pergantian acara jadi lebih halus.
- **Lebih jarang tersendat.** Di jaringan yang lambat, layar boleh tertinggal sampai 90 detik dari jadwal, tidak lagi meloncat dan memuat ulang videonya. Setelah tersendat, pemutar mengisi cadangan dulu, dan gambarnya diringankan kalau masih berulang.
- Jadwal saluran 000 muncul di panduan acara TV dan HP, dan judulnya ikut berganti saat acara berikutnya mulai.

### TV
- TV: **Pindah ke HDMI otomatis.** Saat konsol atau pemutar dinyalakan dan Home sedang tampil, TV membuka port HDMI-nya. Bisa dimatikan di Setelan → Tampilan. (#323)
- TV: Port HDMI dan AV bisa dibuka dari Pusat Kontrol.
- TV: Memperbaiki crash saat HP membuka aplikasi bawaan yang belum terpasang.
- TV: Di panduan grid, pilihanmu tidak lagi berpindah saat jadwal dimuat ulang.

### Semua siaran, lebih tahan jaringan lambat
- **Pemutar belajar dari jaringanmu.** Kecepatan terakhir dan server yang sering tersendat diingat. Siaran berikutnya langsung mulai dengan kualitas yang pas dan cadangan video lebih banyak.
- TV: Saluran tidak lagi dimulai ulang beberapa detik setelah TV dibuka.
- TV dan webOS: Setelah tersendat, siaran tidak lagi buru-buru mengejar siaran langsung dan membuang video cadangan yang sudah dimuat.
- TV dan HP: Kualitas turun sendiri **saat gambar masih tersendat**, tidak menunggu potongan video yang berat selesai dimuat, lalu naik lagi saat lancar. Saat cadangan menipis, siaran diputar sedikit lebih pelan supaya tidak berhenti.
- TV dan HP: Saluran yang hanya punya satu kualitas dan terus tersendat pindah ke sumber lain.
- webOS dan web: Siaran yang sering tersendat diputar sedikit lebih jauh dari siaran langsung.

### TV dan HP
- Trans TV, Trans7, dan saluran lain yang punya sumber terbuka langsung memakainya, tidak lagi menunggu sumber berlisensi yang gagal dulu.

## 4.0.8

**ONCE v4.0.8** · Saluran 000 kini siaran 24 jam, lengkap dengan lagu-lagu yang sedang populer hari ini.

### Saluran 000
- **Siaran 24 jam**: kartun, dokumenter, musik, dan film di malam hari. Film tiap malam berganti-ganti, selama pilihannya masih ada.
- **K-Pop ON dan Indonesia Daily Hits** memutar lagu yang sedang populer hari ini lewat pemutar resmi YouTube, dengan judul dan sumbernya di bawah video. YouTube bisa menampilkan iklan. Di perangkat yang WebView-nya terlalu lama, yang tampil adalah putaran ONCE.
- Keterangan acara dan sumbernya muncul di bagian bawah layar saat acara mulai, lalu setiap 10 menit.
- TV dan HP pindah ke acara berikutnya tanpa kembali dulu ke pembuka.

### TV
- TV: Memperbaiki penyebab beberapa crash dan macet yang dilaporkan dari v4.0.7: Home yang dibuka saat layar mati, kota yang tercatat dua kali, panduan acara yang disusun sekaligus, dan catatan tontonan yang ditulis di jalur utama.
- TV: Logo saluran yang sudah dihapus dari imgur diganti dari sumber berikutnya, dan panduan acara yang panjang dibaca lebih cepat.

### webOS
- webOS: Tampilan baru yang lebih tenang. Saluran 000 punya rak dan jadwal sendiri, dan mengetik 000 di remote langsung membukanya.

## 4.0.7

### TV
- TV: **Three Home looks for now: tvOS (default), Material Flow and Klasik.** Ringkas, Mac and Clean show as "Not available yet" in Settings and setup; a TV that was on one of them switches to tvOS.
- TV: tvOS Home shows each app's own TV banner (YouTube, Netflix, Spotify and others) instead of a redrawn tile.
- TV: Klasik opens with its first row and the shelf's places already up right after an install or update; the other apps and the channels fill in as they load.
- TV: Fixed RCTI, MNCTV and GTV looping on Android TV, a memory leak in the player, guide requests piling up, and prayer-time errors.
- TV: Each look has its own wallpaper and app icon style.
- TV: National channels come first in ONCE Live. In every sort (popular, A–Z, Z–A) the national broadcasters (RCTI, SCTV, Trans TV, Trans7, MNCTV, ANTV, Indosiar, tvOne, Metro TV, Kompas TV, iNews, NET, TVRI and the rest) form the first block, ahead of local and foreign channels; more spellings of their names from playlists are recognised. The ONCE Live list shows its first rows sooner on slow boxes.
- TV: Broadcast latency (Realtime / Standard / Stable) now really changes how far behind live you watch. Changing it in Settings rebuilds the player at once (the buffer size used to stay as it was when the player opened), Stable gets a buffer big enough for its 35 s distance from live, every mode may catch up slightly faster than real time after a stall, and when playback drifts well past the chosen distance (after stalls) it jumps back to it, never after you paused or rewound. Streams without a broadcast clock (TVRI, CNN Indonesia and many others) now show their delay in Info teknis (I) and are kept on target too; a stream whose server keeps only a short window plays as far back as the window allows. RCTI, MNCTV, GTV and iNews follow the chosen latency too (they were always played at the stream's own live edge because of their names; only the MNC group's own short-window servers still are), and the delay is measured from the stream's window, so a server with a wrong clock no longer shows a channel as minutes behind. A source whose server can't keep up (its playlist freezes or segments come too slowly, so the channel keeps stalling and ends up minutes behind) is left for the channel's next source; a server whose clock is merely wrong is kept.
- TV: Live channels recover by themselves. When the picture froze after a network drop, the automatic reconnect did nothing until the channel was given up (only pressing Try again helped); it now restarts the stream the same way, with a growing pause between tries, and a channel that already played starts over quietly up to three times before the no-signal card appears. Live segments get more retries inside the buffer, and a channel that keeps buffering steps down its video quality until you change channel.
- TV: Lower memory in the player: the buffer is capped by the TV's RAM (about 32 MB on 1 GB, up to 144 MB in Stable), the player drops logos and hidden guide rows when Android runs low, and low-memory kill reports now carry the minute of diagnostics before the kill.
- TV: Fixed the top crashes and freezes reported from v4.0.6: opening the channel guide or the ONCE Live list no longer freezes slow boxes (setup choices are read once instead of re-parsed for every row, guide lookups are faster, the guide is not rebuilt on every open, channel monograms are cached); a crash when a reconnect fired after leaving the player; Home crashes when the channel list was dropped. Kills while ONCE sat in the background (Android freeing memory for another app) are no longer reported as crashes.
- TV: Setup search boxes (countries, favourites, time zone) no longer trap the remote: the keyboard opens on OK instead of on focus, and ▼ hides the keyboard and moves to the first result, or to the buttons when there are none.
- TV: Setup and the TV player follow the look too. Onboarding, the ONCE Live first-run picker and the splash take the look's page colour, accent, buttons and card shapes, and picking a look in setup restyles setup right away so you see it before you finish. The full-screen player's control bar, channel number boxes, LIVE badge, channel list and the Grid guide's focused programme use the look's colours and shapes. The rendered splash film plays only in the default look; other looks get the drawn splash in their own colours.
- TV: The ONCE Live home follows the look too: tab bar, buttons, cards, focus ring, glow and page tint per theme (Material 3 Expressive lilac, Mac segmented control and system blue, 2013 flat menu, One UI blue). Theme widgets no longer cover it.
- TV: ONCE now installs on 32-bit Intel (x86) boxes and Android TV emulators (it was refused with "no matching ABIs").
- TV: Looks now restyle the whole app, not just a few parts. Each look sets its own accent, focus ring, corner radius and full-screen page colours, so Settings and every sheet follow it.
  - **Material Flow**: organic blob shapes, soft colours and a lilac focus ring, with its own Home (Untuk kamu, Langsung, Aplikasi, Pustaka) and detail pages for channels and library titles.
  - **Klasik**: the 2013 Apple TV main menu with ONCE branding: a silver Top Shelf of channels (or posters, on Pustaka and Music) with mirrored reflections, and glossy tiles five to a row going down: ONCE Live, Pustaka, Music, Karkade, Settings, then every installed app. Apps with their own TV banner show it under the 2013 glass; others get a 2013-style tile drawn for ONCE. Focus is a blue glow.
- TV: Widgets (weather, calendar, prayer, now playing) now work in tvOS and Material Flow too, each in its own style. New options under Display & text: widget side, widget size, and a switch per widget. The look picker in Settings shows a sketch of each look.
- TV: ONCE Live asks once which look to use (Modern, Grid, Classic TV) with sketches, and can be skipped. Onboarding gains "Choose your look" and "ONCE Live" steps with previews, "Skip the rest" on optional steps, "Skip setup" on the welcome screen, and ▶ jumps from a list to Next.
- **Tiga tampilan ONCE Live** (Pengaturan → Saluran & wilayah → Tampilan ONCE Live):
  - **Modern**: daftar dengan panel detail, seperti sebelumnya.
  - **Grid**: jadwal acara per jam. Pratinjau dan info acara di atas, satu baris per saluran dengan acara di garis waktu 2 jam, dan garis "sekarang". ◀ ▶ menggeser jendela waktu per jam, OK menonton.
  - **TV Klasik**: langsung ke saluran terakhir, ramah lansia. Satu band besar berisi nomor, nama saluran, acara dan garis progres. ▲ = CH+, ▼ = CH−, OK membuka daftar saluran.
- **Kebijakan privasi, Syarat & ketentuan, dan Tentang**: ada di semua aplikasi dan di situs. Di TV: Pengaturan → Tentang (ringkasan + QR ke teks lengkap). Di HP: halaman Bantuan. Di desktop: Pengaturan. Di webOS: Tentang. Di situs: once.kousozo.tech/privacy, /terms, /about, dengan link di footer setiap halaman.
- **Lebih ringan di TV stick 1 GB**: pemutar pratinjau langsung dilepas saat Home tertutup aplikasi lain atau saat pratinjau dimatikan, jam dan karusel berhenti di latar belakang, data Home tidak dimuat ulang setiap kali kembali (maksimal sekali per menit), dan baris poster tidak dimuat di Mode ringan. Pratinjau langsung kini mati secara default di perangkat kelas ringan (bisa dinyalakan di Pengaturan → Saluran & wilayah; di Mode ringan video di Home tetap mati; tampilan Klasik tetap memutar TV seperti biasa). Memperbaiki crash Home saat daftar saluran belum termuat.
- **Dock menyesuaikan layar**: maksimal 6 aplikasi di TV Stick 1080p (lebih banyak di layar lebih lebar), termasuk aplikasi bawaan. Jumlahnya bisa diatur di Pengaturan → Tampilan & teks.
- **Profil lebih sederhana**: bawaannya cukup satu profil, dan TV langsung masuk ke Home tanpa ditanya "Siapa yang menonton?". Profil Anak baru muncul setelah disiapkan (PIN). Profil Tamu bisa dinyalakan sendiri. Di Pengaturan → Profil & anak sekarang ada Ganti profil, Nama profil (bisa diubah langsung dari TV), Pakai profil Anak/Tamu, dan Tanya siapa yang menonton saat TV menyala.
- **Komponen per tema**: sapaan, info aplikasi (judul & tombol), daftar saluran, jam, dan widget bisa dinyalakan atau dimatikan per tema di Pengaturan → Tampilan & teks. Tiap tema punya bawaan sendiri; Mac misalnya tanpa info aplikasi dan tanpa daftar saluran.
- **Pusat Kontrol lebih rapi**: kini satu kartu solid di kanan, dan Home di belakangnya diredupkan.
- **Pilihan huruf**: Quicksand, Sistem, atau Serif untuk Home, Pengaturan dan menu launcher (belum termasuk Arcade).

### webOS
- webOS: Script errors are sent to the ONCE team, like the Android apps, so freezes and crashes can be fixed faster.
- webOS: Channels whose server stops adding to its playlist no longer freeze for 15–20 s every few minutes. The player sees the buffer stop growing and reloads just before the picture runs out, and a feed that freezes twice in ten minutes gives way to the channel's next feed, which is then tried first for half an hour.
- webOS: Broadcast latency setting (Realtime ±8 s, Standard ±20 s, Stable ±35 s) in Settings, like the Android apps: a live channel lines up at that distance once it plays and comes back to it when stalls push it further behind (not after you pause). The A–Z and Z–A channel orders start with the national channels too.

### Desktop
- Desktop: Fixed a crash in the guide timeline when a programme starts in the last minutes of the window.

## 4.0.6

**ONCE v4.0.6** · Perbaikan untuk Google TV (TCL, Xiaomi TV Box S Gen 3): layar tidak lagi tertinggal hitam, dan launcher bawaan selalu bisa dikembalikan.

### Pasang lewat HP
- Pasang ulang kini selalu menyalakan kembali launcher bawaan TV terlebih dahulu.
- Setelah dipasang, HP memeriksa apakah ONCE benar-benar tampil di TV. Kalau tidak (layar hitam, macet, atau crash), launcher bawaan otomatis dikembalikan dan ONCE tetap bisa dibuka dari daftar aplikasi. Log TV hanya dikirim bila kamu menekan "Kirim log TV".
- Tombol "Pulihkan TV ke bawaan" kini selalu ada, juga setelah ONCE dihapus dari TV.
- Tombol baru "Kirim log TV ke tim ONCE" untuk membantu kami memperbaiki masalah di TV kamu.

### Laporan masalah
- Di Android 11 ke atas, aplikasi yang macet (ANR), crash native, atau ditutup karena memori penuh kini ikut terlaporkan otomatis (bisa dimatikan di Setelan).

## 4.0.5

**ONCE v4.0.5** · Mode Ringan tanpa efek kaca dan jauh lebih hemat memori (cocok untuk TV/STB RAM 512 MB), layar sambutan baru saat pertama pasang, dan perbaikan crash di Android 6.

### Mode Ringan
- Semua panel kini datar dan padat (tanpa efek kaca/liquid glass), wallpaper tidak berganti-ganti.
- TV/STB dengan RAM 512–768 MB otomatis selalu memakai Mode Ringan, dengan buffer video dan cache gambar yang lebih kecil. Pemakaian memori Beranda turun dari ±150 MB ke ±72 MB.

### Pengaturan awal
- Layar sambutan baru: logo ONCE, perkiraan waktu (± 2 menit) dan panduan tombol remote.
- Bilah kemajuan per langkah dan petunjuk tombol di bawah layar, dengan latar foto yang menenangkan.

### Desktop
- Paket Linux kini bernama `once` (dulu `tahoe-tv`) dan otomatis menggantikan paket lama saat dipasang.

### Perbaikan Android 6
- Unduh pembaruan dari dalam aplikasi tidak lagi membuat aplikasi tertutup sendiri.
- Beberapa fungsi (logo, cuaca, avatar, kesehatan sumber) yang membutuhkan Android 7+ kini punya jalur untuk Android 6.

## 4.0.4

**ONCE v4.0.4** · Aplikasi TV kini jalan di Android 6, dan saluran 000 benar-benar memutar film.

### STB Android 6
- Aplikasi TV sekarang bisa dipasang di **Android 6 ke atas** (sebelumnya Android 8). STB lama seperti ZTE B860H dan Fiberhome HG680-P kini bisa jadi layar utama ONCE. Aplikasi HP tetap Android 8 ke atas.
- Android 6–7.0 tidak mengenal sertifikat Let's Encrypt, jadi koneksi HTTPS selalu gagal. ONCE kini membawa sertifikat akarnya sendiri untuk versi itu.
- Ikon, huruf, suara adzan, dan notifikasi punya jalur cadangan untuk Android lama.
- Di STB tua, beberapa saluran (HEVC atau bitrate tinggi) bisa tidak jalan karena batas hardware-nya.

### Saluran 000
- Di HP dan TV, film terjadwal tidak lagi dianggap "rekaman" lalu dilewati, jadi tidak muncul "tidak ada sinyal" lagi.
- Bergabung di tengah film diberi waktu 60 detik untuk mulai (saluran lain tetap 20 detik).
- HP: coba ulang otomatis kini menanyakan server apa yang sedang tayang.

## 4.0.3

**ONCE v4.0.3** · Saluran 000 kini siaran ONCE sendiri.

### Saluran 000
- Acara tayang sesuai jadwal dari ONCE: semua TV menonton momen yang sama, langsung dari detik yang sedang tayang.
- Acara berikutnya otomatis menyusul saat acara selesai; banner saluran menampilkan nama acara.
- Saat tidak ada acara atau server tidak terjangkau, intro ONCE tetap tayang seperti biasa.
- Saluran 000 juga ada di aplikasi HP (paling atas di tab Live) dan di browser ([once.kousozo.tech/watch](https://once.kousozo.tech/watch)), di detik yang sama dengan TV.
- README baru: Bahasa Indonesia lebih dulu, lengkap dalam 9 bahasa, dengan tutorial pemasangan per perangkat.

## 4.0.2

**ONCE v4.0.2** · Home lebih ringan, tiga gaya Home baru, dan modul Music serta Karkade bawaan.

### Home
- **Compact** bergaya tablet: jam besar di tengah, tanggal dan cuaca, baris poster "Untukmu" (Netflix dan YouTube), dan dock bulat.
- **Classic** bergaya smart TV 2017: TV menyala langsung ke siaran langsung layar penuh, saluran 000 adalah ONCE, banner saluran saat pindah saluran, dan taskbar semua aplikasi.
- Poster kini datang dari server ONCE, jadi semua versi (termasuk F-Droid) tidak perlu API key.
- **Music** dan **Karkade** tampil redup di dock sampai dipasang; tekan OK untuk mengunduh dan memasangnya otomatis.
- **JioStream**: isi alamat server JioTV Go di rumah (halaman setelan di HP) untuk menambah salurannya ke Live TV.
- ONCE bisa jadi layar utama di lebih banyak TV dan box Android, termasuk box AOSP.
- **Mode ringan** untuk TV dan box lambat.

### Baru
- Tiga tampilan Home: Modern, Compact, Classic (Pengaturan → Tampilan).
- Pengingat ibadah lintas agama: Islam, Kristen, Katolik, Buddha, Hindu, atau tanpa pengingat.
- Bahasa baru: हिन्दी, 한국어, 日本語, Русский, Español.
- Saluran berbahasa daerah India: Telugu, Marathi, Malayalam, Kannada, Gujarati, Punjabi (Pengaturan → Bahasa saluran).
- Admin bisa memblokir versi lama; TV menampilkan layar pembaruan wajib.
- Lisensi kini GPL-3.0.

### Perbaikan
- Jadwal TV menampilkan pesan gagal, bukan layar hitam, saat memori habis memuat panduan program (#197).
- Jadwal TV kini membaca panduan program besar yang ditulis dalam satu baris (umum di panduan India) tanpa kehabisan memori (#197).
- Tombol **Coba lagi** di Jadwal TV saat daftar saluran gagal dimuat.
- Jeda sekitar 1 detik setiap tekan tombol remote sudah hilang.
- Trans TV, Trans7, dan siaran lain yang sempat tidak bisa diputar kini jalan lagi.
- Semua pilihan di Pengaturan kini berfungsi; yang belum selesai ditandai eksperimental.
- Peringatan Play Protect berkurang; tersedia build F-Droid.

## 4.0.1

**ONCE v4.0.1** · Home lebih bersih, Pusat Kontrol bergaya tvOS, dan semua rilis kini bernama ONCE.

### Home dan Pusat Kontrol
- Pil Shalat, Jadwal TV, Arcade, AI, dan HP dipindah ke Pusat Kontrol; cuaca tampil di bawah tanggal, dan tidak ada ubin yang terpilih saat TV baru menyala.
- Pusat Kontrol baru: Matikan, Timer tidur, Wi-Fi, Bluetooth, volume, dan tombol bundar untuk Shalat, Jadwal TV, Arcade, Cuaca, Tanya, HP, Cari remote, Pengaturan.
- Ketuk Wi-Fi atau Bluetooth untuk membuka daftar jaringan/perangkat; ketuk volume untuk memilih output audio (speaker TV/HDMI, speaker Bluetooth, AUX).
- Tombol volume, mute, dan media di remote tetap bekerja saat lembar terbuka; ubin Wi-Fi menampilkan "Terhubung" walau nama jaringan disembunyikan Android 9.

### Perbaikan
- Mode anak: waktu tambahan dari orang tua kini benar-benar membuka jadwal, dan layar blokir tidak bisa dilewati.
- Bahasa saluran, favorit, nama TV di HP, suara klik, dan urutan dock tersimpan dengan benar.
- Halaman Kontributor di HP memakai data asli dari GitHub.
- Semua aset rilis bernama `ONCE-*`; sisa nama Tahoe di aplikasi diganti ONCE.

## 4.0.0

**ONCE v4.0.0 (Stable)** · Tahoe TV kini bernama **ONCE (One Calm Experience)**: identitas baru yang hangat (ensō, Quicksand), Home yang lebih tenang, satu server saluran, Pengaturan Wi-Fi/Bluetooth langsung di ONCE, dan **Cari remote**.

### Penting: pasang ulang sekali
- ID aplikasi berganti ke `tech.kousozo.once.*` (TV `once.home`, ONCE Live `once.live`, HP `once.mobile`, desktop `once.desktop`, webOS `once.webos`). **Aplikasi Tahoe TV lama tidak bisa update otomatis ke ONCE:** pasang ONCE, lalu hapus Tahoe TV. Di TV, memasang ONCE ikut membersihkan launcher lama.
- Website pindah ke **once.kousozo.tech** (alamat lama dialihkan otomatis), repositori kini `fk0u/once-home`.

### Tampilan dan gerak
- Identitas ONCE: tanda ensō, palet hangat, huruf Quicksand, skala huruf dan jarak 4 pt di TV, HP, desktop, dan webOS.
- Splash ensō di TV, desktop, dan webOS; di perangkat yang lebih kuat (RAM ≥ 1,5 GB) splash dan layar "saluran tidak tersedia" diputar sebagai film, stik 1 GB tetap memakai animasi ringan.
- Transisi buka dan kembali dari aplikasi, wallpaper bawaan ONCE, dan artwork ONCE Live baru.
- Kartu "saluran tidak tersedia" yang dirancang ulang dengan QR dukungan; Saluran 000, putaran tenang milik ONCE.

### Home yang tenang
- Fokus diingat: Launchpad kembali ke ubin terakhir, deret "sedang tayang" ingat salurannya, dan fokus mengikuti aplikasi yang baru dipindah atau disematkan.
- Pusat Kontrol memperbarui ubin di tempat (volume, timer tidur, media HP) tanpa membangun ulang lembar.
- **Cari remote:** status remote Bluetooth, baterai (bila remote melaporkannya), dan tekanan tombol terakhir; peringatan baterai lemah di Pusat Kontrol. Dari HP, ketuk **Remote hilang?** untuk membuka layar ini di TV sambil memakai HP sebagai remote.
- Wi-Fi, Bluetooth (pasangkan, lupakan dengan dua kali OK), dan Perangkat kini ada di Pengaturan ONCE.
- Pratinjau siaran langsung di Home, tombol pemutar yang bisa dijangkau remote.

### Saluran
- **Satu server:** Sentinel menerbitkan satu playlist gabungan yang hanya berisi siaran hidup di **server-once.kousozo.tech**; TV, HP, dan webOS mengambilnya lebih dulu, dengan cadangan GitHub dan sumber lama.

### Lebih ringan dan stabil
- ONCE Lean Engine: pemangkasan memori, penutupan aplikasi latar, fokus prediktif, anggaran CI.
- Tanpa alokasi baru di setiap gerakan fokus (deret saluran, chip, lembar), perbaikan crash dan kebocoran memori dari audit.
- Server: batas memori rate-limiter akun, notifikasi per negara melewati perangkat tanpa negara.
- Layar Aplikasi jauh lebih mulus di stik 1 GB: wallpaper di belakangnya tidak lagi digambar ulang (frame tersendat 95 % → 8 %, median 29 → 12 ms).
- Profil awal (baseline profile) ikut di APK, jadi pemasangan baru langsung cepat setelah Android mengompilasinya.
- Mi TV Stick (Android 9, 1 GB): buka dingin ke Home 1,2–1,4 detik.

## 3.8.12

**Tahoe TV v3.8.12 (Stable)** · perbaikan dari audit Desember 2026 (temuan #1–#13): notifikasi saat offline tidak lagi hilang, mode streaming HP langsung berlaku, layar "internet terputus" lebih cepat, server dan Nginx diperkuat, kode mati dibersihkan. Plus **Tahoe Arcade 2.0**: main bareng di TV dengan HP sebagai stik lewat **tahoe.kousozo.tech/play**.

### Tahoe Arcade
- **Room party:** TV membuat kode 6 karakter (huruf dan angka, tanpa 0/O dan 1/I/L yang mirip), sampai 8 HP bergabung lewat server Tahoe (SSE, kunci host, dibatasi laju, tidak ada yang disimpan).
- **Kontroler HP di `/play`:** mendatar, tampilan mengikuti layar TV (lobi, pilihan, tombol, stik, pad, kartu, papan catur), gaya kartun Tahoe Arcade, kartu karakter (nama, warna unik, topi, mata), emote, remote TV untuk pemandu room, dan tombol tambah/kurangi lawan AI. Kembali ke kursinya sendiri saat dimuat ulang.
- Aplikasi TV-nya rilis terpisah: **Tahoe Arcade v2.0.0** di `fk0u/tahoe-arcade` (16 game, lawan AI, Android TV GLES2).

### Perbaikan
- **Notifikasi yang dikirim saat perangkat offline kini muncul** di TV, HP, dan desktop, dan tercatat terkirim (#1). Sebelumnya semuanya dianggap sudah tampil dan hilang diam-diam.
- **HP: ganti mode Realtime / Standar / Stabil langsung berlaku** pada ukuran buffer, tanpa menutup aplikasi (#6). Pemutar dibangun ulang dan tampilan serta kontrol media ikut pindah ke pemutar baru.
- **HP: layar "Koneksi internet terputus" langsung muncul** saat Wi-Fi/data hilang, tanpa menunggu semua percobaan ulang dan sumber cadangan (#7).
- **LG webOS:** manifest pembaruan otomatis kembali sesuai versi aplikasi, dan CI kini menguji berkas yang di-commit sebelum paket dibuat, jadi manifest basi tertangkap (#5).
- **Server:** batas percobaan login tidak bisa lagi diakali dengan `X-Forwarded-For` palsu dan memorinya terbatas (#2); rute akun menolak HTTP tanpa header HTTPS dari proxy (#3); menyimpan pengaturan dari Admin Web tidak lagi menghapus `blocked_urls`, `featured_notice`, dan `min_version` (#4); cookie rusak tidak lagi menyebabkan error 500, dan ganti password admin tidak lagi mengeluarkan sesi sendiri (#8); stream tunnel tidak lagi di-buffer Nginx, satu perangkat satu stream push, batas total stream, dan batas laju heartbeat per alamat (#9). Sudah aktif di server produksi.
- **Android TV:** tunnel remote dan thread pengirim ditutup saat Home dimulai ulang (#11).

### Pembersihan & CI
- Kode mati server Arcade lama dihapus dari `:core` (sekitar 2.680 baris, tidak lagi ikut di APK dan installer desktop) (#10).
- `tools/iptv_server.py` (server IPTV Python, 1.320 baris) dan `tools/start-iptv-server.sh` dipensiunkan; server IPTV LAN kini hanya yang di aplikasi desktop (`IptvServer.kt`) (#13).
- **Pemantau kesehatan saluran & server** kini mengecek **2 kali per jam** (sekali tiap slot :00 dan :30 UTC) tanpa bergantung pada cron GitHub, yang membuang sebagian besar jadwalnya (hanya 5 run dalam ±30 jam). Tiap run memicu run berikutnya sendiri; cron hanya menyambung ulang bila rantainya putus.
- CI kini menjalankan tes server Node, ada tes baru untuk alur push `startPushStream`, dan `actions/download-artifact` di-pin; APK Tahoe Arcade di Suite Bundle dicek SHA-256-nya (#12, #13).

## 3.8.11

**Tahoe TV v3.8.11 (Stable)** · perbaikan permanen pembaruan OTA (anti gagal rename/alokasi file), deteksi koneksi internet terputus dengan tombol Cek Koneksi & sambung ulang otomatis, penguatan stabilitas 3 mode streaming (**Realtime · Standar · Stabil**), serta pemisahan modul Tahoe Arcade ke repositori publik terpisah (`fk0u/tahoe-arcade`).

### Perbaikan
- **Pembaruan OTA Andal (Anti Gagal Rename / Alokasi File):**
  - Membersihkan otomatis file `.part` dan APK pembaruan lama sebelum mengunduh, memastikan direktori cache tersedia (`mkdirs`), serta memeriksa kapasitas ruang penyimpanan (`usableSpace`) dengan pesan jelas bila memori hampir penuh.
  - Menggunakan nama file unik per versi (`update-<versi>.apk`), `fd.sync()`, *auto-retry* untuk gangguan jaringan sesaat, serta komit file atomik bebas ruang ganda (`Files.move` `REPLACE_EXISTING` / `ATOMIC_MOVE`).
  - Memperbaiki alur pemasangan OTA di Android Companion (`FileProvider` `ACTION_VIEW` dari konteks *foreground* dan ekspos direktori cache di `file_paths.xml`).
- **Tampilan Koneksi Internet Terputus + Auto-Reconnect:**
  - Mendeteksi otomatis saat Wi-Fi / internet terputus (`Slate.Reason.NoInternet`) sehingga layar langsung menampilkan panduan koneksi daripada berputar mencari server cadangan.
  - Menambahkan tombol **Cek Koneksi** (tekan `◀` di remote TV atau ketuk **Cek Koneksi** di HP/Tablet/Smartboard) untuk mengecek jaringan atau membuka Pengaturan Wi-Fi perangkat, di samping **Coba Lagi**.
  - **Auto-Reconnect otomatis (`NetworkCallback`) di Android TV:** siaran langsung otomatis tersambung kembali begitu internet aktif lagi.
- **Penguatan 3 Mode Streaming (Realtime · Standar · Stabil):**
  - **Realtime (`±8 detik`):** responsif mendekati siaran langsung (`minBuffer 10–14 dtk`).
  - **Standar (`±20 detik, seimbang & halus`):** buffer diperluas (`minBuffer 18–26 dtk`, `rebuf 6 dtk`) dan `maxPlaybackSpeed = 1.00f` agar tidak menguras buffer sendiri.
  - **Stabil (`±35 detik, buffer maksimal anti-jeda`):** buffer ekstra tebal (`minBuffer 26–40 dtk`, `maxBuffer 48–85 dtk`, `rebuf 10 dtk`) untuk jaringan Wi-Fi yang tidak stabil.

### Perubahan Arsitektur
- **Tahoe Arcade Dipisah ke Repositori Publik Sendiri (`fk0u/tahoe-arcade`):**
  - Tahoe TV kini tetap ramping & fokus pada stabilitas siaran TV, menampilkan status **Segera Hadir (Coming Soon)** pada menu Arcade sambil pengembangan Tahoe Arcade dimatangkan secara terpisah di [`fk0u/tahoe-arcade`](https://github.com/fk0u/tahoe-arcade).
  - Rilis CI turut menyediakan paket **`Tahoe-TV-Suite-Bundle.zip`** bagi pengguna yang ingin mengunduh paket lengkap sekaligus.

## 3.8.10

**Tahoe TV v3.8.10 (Stable)** · perbaikan pemutaran saluran berjendela live pendek (RCTI, MNCTV, GTV) di Smartboard & Android, peningkatan antarmuka layar lebar untuk Tablet & Smartboard, perbaikan crash native macOS Intel (#191), serta otomatisasi pemantauan kesehatan saluran & server.

### Perbaikan
- **Pemutaran Stabil RCTI, MNCTV, GTV (Smartboard & Android):**
  - Mendeteksi stream berjendela live pendek (*short-window HLS* seperti grup MNC / `rplus.inisemar.my.id`) dan menyerahkan posisi live edge secara alami ke manifest HLS (`C.TIME_UNSET`) alih-alih memaksa offset 20 detik yang memicu loop *"memuat saluran → stabil 0,1 detik → memuat lagi"*.
  - Mencegah *infinite loop* `ERROR_CODE_BEHIND_LIVE_WINDOW` pada pemutar Android HP/Tablet/Smartboard (`:companion`) maupun Android TV (`:launcher`): beralih adaptif ke *native live edge* pada kejadian pertama dan berpindah ke sumber cadangan bila tetap berulang.
  - Mengaktifkan `prioritizeTimeOverSizeThresholds` pada `DefaultLoadControl` agar buffer tidak berosilasi di layar besar.
- **Desktop macOS (#191):**
  - Memaksa pipeline rendering **Metal** (`-Dsun.java2d.metal=true`, `-Dsun.java2d.opengl=false`) untuk mencegah crash `SIGABRT / Abort trap: 6` di `Java2D Queue Flusher` (`AMDRadeonX5000GLDriver`) pada macOS Intel.

### Baru & Diperbarui
- **UI Lebih Baik untuk Tablet & Smartboard Android:**
  - **Two-Pane Theater Layout di Live TV** (`>= 840 dp`): pemutar video 16:9 besar bersudut membulat + info acara & EPG di sisi kiri, serta panel *sidebar glass* (pencarian, kategori, daftar saluran) yang dapat digulir independen di sisi kanan.
  - **Tahoe Glass Navigation Rail**: lebar lebih ergonomis (`88 dp` Tablet / `104 dp` Smartboard) lengkap dengan header monogram Tahoe, indikator aktif beraksen, dan pemisah *hairline*.
  - **Beranda Proporsional**: tinggi hero dan lebar teks disesuaikan agar tampil sinematik di layar *landscape* besar, serta menonaktifkan auto-fullscreen saat rotasi pada Tablet & Smartboard.
- **Channel & Server Health Sentinel:**
  - Penambahan pemantauan otomatis ketersediaan server OTT/M3U/EPG serta kesehatan siaran setiap 30 menit ke `data/health/STATUS.md` dan `data/health/status.json`.

## 3.8.9

**Tahoe TV v3.8.9 (Stable)** · Tahoe TV di TV LG (webOS) kini memperbarui dirinya sendiri dan tampil lebih imersif. Aplikasi Android TV, HP, dan desktop tidak berubah fiturnya di rilis ini.

### Baru (LG webOS, dicek di webOS 4.10)
- **Pembaruan otomatis:** aplikasi mengambil kode rilis terbaru dari GitHub (tiap berkas dicek SHA-256), bertanya dulu (Perbarui sekarang / Nanti) atau mengunduh diam-diam sesuai pengaturan, dan kembali sendiri ke versi paket bila pembaruan gagal menyala. **Pasang `TahoeTV-webOS.ipk` rilis ini sekali lagi dari komputer**; pembaruan berikutnya berjalan sendiri.
- **Lebih imersif:** saluran yang disorot diputar tanpa suara di latar halaman, poster film jadi latar, halaman dan dialog beranimasi, sorotan bercahaya, jam/tanggal/cuaca di samping, panel info pemutar dengan logo, label LIVE, dan jam.
- **Riwayat** tontonan, **rasio layar** Pas/Penuh/Zoom, pilihan **audio dan subtitel** bila siaran menyediakannya, kartu **cuaca** dengan prakiraan 5 hari, kartu **waktu salat** dan pemberitahuan saat masuk waktunya.

## 3.8.8

**Tahoe TV v3.8.8 (Stable)** · Tahoe TV di TV LG (webOS) kini jauh lebih setara dengan versi Android TV. Aplikasi Android TV, HP, dan desktop tidak berubah fiturnya di rilis ini.

### Baru (LG webOS)
- **Beranda:** sorotan saluran terakhir, lanjutkan menonton, favorit, sedang tayang, film; jam, cuaca, dan waktu salat.
- **Jadwal acara** dengan pengingat, dan **Cari** saluran, acara, serta film.
- **Pemutar:** daftar saluran, pilihan sumber, saluran sebelumnya, pengatur tidur, dan layar siaran gagal dengan nada Tahoe.
- **Film & Series:** daftar episode dan lanjutkan dari posisi terakhir.
- **Profil** Saya, Anak (PIN dan batas waktu), dan Tamu; pengaturan awal; Pengaturan; Indonesia, Inggris, Mandarin.
- **`TahoeTV-webOS.ipk`** ikut di rilis ini. Pasang dari komputer lewat Developer Mode (`ares-install`), lihat `webos/README.md`. Dicek di webOS 4.10.

### Perbaikan (LG webOS)
- Posisi film tidak lagi tertimpa saat pindah episode, memutar dari awal, atau menyambung ulang.
- Pengingat untuk saluran di luar profil Anak tidak lagi terhapus; angka tidak lagi mengetik di kolom Cari saat fokus ada di menu.
- Notifikasi tidak menutupi jam, dan panel info tidak menumpang di layar siaran gagal.

## 3.8.7

**Tahoe TV v3.8.7 (Stable)** · pembaruan selalu bisa ditunda, dan Tahoe TV kini ada untuk TV LG (webOS).

### Perbaikan
- **Pembaruan selalu bisa ditunda:** modal pembaruan di TV, HP, dan desktop kini selalu punya tombol Nanti/Tutup (juga Back), termasuk untuk rilis perbaikan dan saat sedang mengunduh. Rilis wajib diingatkan lagi setelah 24 jam; onboarding tidak lagi tertahan.

### Baru
- **Tahoe TV untuk LG webOS** (folder `webos/`): TV langsung dengan kategori, favorit, cari, sumber cadangan otomatis, serta Film & Series berposter. Sudah dicoba di webOS 4.10. Dipasang dari kode sumber lewat Developer Mode (`webos/install-tv.sh`); belum menjadi berkas unduhan rilis ini.

## 3.8.6

**Tahoe TV v3.8.6 (Stable)** · film dan series kini punya bagian sendiri, tidak lagi bercampur dengan TV langsung.

### Baru
- **Film & Series** di TV (Tahoe Live), HP (Profil → Aktivitas) dan desktop (menu samping). Semua yang sumbernya pixeldrain, serta file atau judul rilisan di grup film/series, masuk ke sini dan tidak muncul di Live TV.
- **Poster dari judul:** "Nama.Film.2021.1080p.mkv" dibersihkan menjadi judul dan tahun, lalu posternya dicari (TMDB bila ada kunci; selain itu iTunes, TVMaze, IMDb, Wikipedia). Bila tidak ada kecocokan yang pasti, tampil kartu berisi judul, bukan gambar yang salah.
- **Series:** episode satu serial digabung dalam satu kartu dan diputar berurutan; di TV, Atas/Bawah pindah episode.

### Catatan
- Saluran TV 24 jam di grup "Movies" (mis. AMC, BBC First) tetap di Live TV.
- Layar Film di TV memuat poster saat kartu didekati agar ringan di TV 1 GB.

## 3.8.5

**Tahoe TV v3.8.5 (Stable)** · perbaikan tampilan Android TV yang ditemukan langsung di TV nyata.

### Perbaikan
- **Pemilih profil:** judul "Siapa yang menonton?" tidak lagi terpotong (sebelumnya terbaca "menontor").
- **Beranda:** sapaan tidak lagi tertimpa chip cuaca di baris atas (chip Tanya dan Pembaruan kini hanya ikon). Teks hero lebih mudah dibaca di atas video terang.
- **Tahoe Live:** sapaan mengikuti waktu setiap kali dibuka (sebelumnya bisa tetap "pagi" sampai sore).
- **Pemutar:** nama saluran panjang tampil utuh ("The Indonesia Channel", bukan "The In…"); lencana LIVE dan kategori kini berada di baris di bawah nama.
- **Logo saluran yang belum termuat:** huruf pengganti kini membedakan saluran sejenis (TVRI, TVRI Sport, TVRI World tampil TVR, TS, TW; sebelumnya semuanya "TVR").
- **Tentang & pembaruan:** latarnya nyaris buram sehingga beranda tidak terlihat tembus di belakang teks.

## 3.8.4

**Tahoe TV v3.8.4 (Stable)** · penyesuaian untuk Android TV dan Google TV.

### Perbaikan
- **Google TV: Back.** Saat Tahoe berjalan sebagai aplikasi (Google TV tidak mengizinkan launcher pihak ketiga menjadi layar Beranda), Back di layar utama kini kembali ke Beranda Google TV; sebelumnya tombol itu tertelan.
- **Tombol remote.** Guide dan TV membuka Tahoe Live, Search membuka pencarian.
- **Pembaruan di TV.** Langkah izin pemasangan kini mencoba halaman izin khusus Tahoe, lalu halaman "sumber tidak dikenal", lalu Keamanan, lalu Pengaturan, karena firmware TV berbeda-beda.

### Pengembangan
- Tes asap instalasi-baru di CI (pasang, hapus data, jalankan, monkey di emulator) supaya crash seperti di onboarding 3.8.0 tertangkap sebelum rilis.

## 3.8.3

**Tahoe TV v3.8.3 (Stable)** · perbaikan pembaruan: aplikasi kini memandu pengguna mengaktifkan izin pemasangan sebelum mengunduh.

### Perbaikan
- **Pembaruan gagal di HP dan TV.** Android menolak memasang pembaruan kalau izin "pasang aplikasi tidak dikenal" untuk Tahoe TV belum aktif, dan aplikasi tidak memberi petunjuk. Sekarang, sebelum mengunduh, aplikasi memeriksa izin itu, menjelaskan langkahnya (tiga bahasa), dan membuka halaman pengaturannya; setelah kembali, tekan Perbarui sekali lagi. Pada firmware TV tanpa halaman itu, penjelasannya tetap tampil.
- Catatan rilis di dialog pembaruan tidak lagi berakhir dengan titik kosong.

### Catatan
- Perangkat yang masih memakai 3.8.2 atau lebih lama perlu mengaktifkan izin itu satu kali di Setelan (Aplikasi → Tahoe TV → Pasang aplikasi tidak dikenal) sebelum bisa memperbarui ke versi ini.

## 3.8.2

**Tahoe TV v3.8.2 (Stable)** · perbaikan pembaruan, kontrol media, dan PiP di HP, ditambah tampilan beranda HP yang lebih imersif.

### Perbaikan
- **Pembaruan:** pembaruan resmi tidak lagi ditolak hanya karena sistem tidak bisa membaca tanda tangan APK baru atau memparse berkasnya; Android tetap memeriksa tanda tangan sendiri. Kalau aplikasi yang terpasang memakai kunci tanda tangan lain (build uji coba), pesannya kini jelas: hapus aplikasi lalu pasang rilis resmi. Alasan kegagalan pemasangan tercatat di log.
- **HP: PiP.** Menutup jendela PiP (✕) sekarang menghentikan siaran, tidak lagi terus berjalan.
- **HP: kontrol media.** Saluran yang diputar tampil di bayangan notifikasi dan layar kunci dengan judul acara, nama saluran, dan logo; tombol play/jeda dari sana dan dari headset bekerja, dan TalkBack bisa membacanya.
- **HP: macet 2-3 detik.** Percobaan ulang segmen yang gagal dibuat lebih cepat (0,5 sampai 2,5 detik, hingga 8 kali) agar gangguan kecil dari server publik tidak berujung pada pemuatan ulang stream. Setiap macet kini tercatat di log (lama, jarak dari siaran langsung, bandwidth) supaya penyebabnya terlihat di laporan.

### Baru
- **HP: beranda lebih imersif.** Gambar langsung di hero beranda memenuhi seluruh hero dari tepi ke tepi, tidak lagi sebatas strip 16:9.
- **HP: hemat kuota.** Pratinjau langsung tidak diputar otomatis di jaringan seluler; bisa dinyalakan di Pengaturan ("Pratinjau langsung di data seluler").

## 3.8.1

**Tahoe TV v3.8.1 (Stable)** · perbaikan cepat untuk aplikasi HP, ditambah Handoff (lanjutkan tontonan di perangkat lain).

### Perbaikan
- **HP: crash setelah data aplikasi direset.** Di langkah terakhir onboarding, aplikasi langsung tertutup sendiri pada instalasi baru karena daftar saluran masih kosong. Sekarang layar itu menunggu saluran termuat.
- **HP:** dialog pembaruan menampilkan catatan rilis sebagai teks biasa, tidak lagi dengan tanda Markdown mentah.
- **HP:** baris Akun selalu tampil, sehingga build tanpa alamat server tertanam tetap bisa mengisi alamatnya.

### Baru
- **Lanjutkan di perangkat lain (Handoff):** saat masuk ke akun Tahoe, TV menawarkan "Lanjutkan: <saluran>" untuk apa yang tadi ditonton di HP, dan HP menawarkan kebalikannya. Ada sakelar untuk mematikannya. Data tersimpan terenkripsi di server dan kedaluwarsa setelah 6 jam.
- **TV:** Pengaturan → Network & phone menampilkan daftar HP yang terhubung; OK pada satu HP langsung mencabut aksesnya.
- **Desktop:** Cmd/Ctrl+, membuka Pengaturan dan Cmd/Ctrl+F menuju pencarian saluran.
- **Pengemasan:** penandatanganan macOS dan Windows aktif otomatis begitu secret tersedia, ditambah manifest Homebrew dan winget (`packaging/`).

## 3.8.0

**Tahoe TV v3.8.0 (Stable) · Reaching The New Era of Tahoe TV v4** · rilis besar: Tahoe Live (Media Center) yang imersif, tunnel bawaan agar semua perangkat selalu sinkron, akun Tahoe pribadi, cache dan transisi yang jauh lebih mulus, layar siaran tidak tersedia yang baru, serta pembaruan yang lebih aman, di Android TV, HP, dan desktop.

### Baru & Diperbarui
- **Tahoe Live (Media Center):** beranda imersif di dalam launcher dengan baris saluran, panduan langsung, jam besar, sapaan beranimasi, dan pemutar layar penuh. Beranda Tahoe yang lama tetap ada; layar splash beranimasi muncul saat TV dinyalakan.
- **Tunnel bawaan:** HP, TV, dan desktop tetap tersinkron walau di luar Wi-Fi rumah, lewat relay terenkripsi ujung ke ujung (AES-256-GCM, relay hanya melihat data acak). Aktif secara bawaan, bisa dimatikan di Pengaturan.
- **Akun Tahoe (opsional, server pribadi):** masuk dengan e-mail + kata sandi agar nama, foto profil, wallpaper, dan pilihan tampilan (format jam, detik, ukuran jam, sapaan, tema, ukuran teks, kurangi gerakan) ikut di semua perangkat; perubahan dari TV juga naik ke akun. Kata sandi di-hash scrypt, sesi bertoken ber-hash, percobaan login dibatasi, HTTPS wajib, dan profil serta foto dienkripsi AES-256-GCM di server. Pendaftaran tertutup kecuali ada kode undangan. Lihat `docs/ACCOUNTS.md`.
- **Layar siaran tidak tersedia:** logo Tahoe TV, pesan dalam bahasa pengguna saja (Inggris, Indonesia, Mandarin, Arab) dengan redaksi yang berganti tiap percobaan, alasan gangguan, ajakan mengikuti saluran WhatsApp, dan nada khas Tahoe yang panjang dan lembut (berhenti begitu gambar kembali).
- **Cache dan transisi:** cache disk untuk daftar dan gambar, transisi antarhalaman yang mulus, dan back-buffer anti-buffering tanpa menurunkan kualitas siaran.
- **Pembaruan lebih aman:** layar "Apa yang baru" setelah update, chip pembaruan di beranda, dan APK dicocokkan dengan sertifikat tanda tangan aplikasi sebelum dipasang.
- **Data nyata, bukan tiruan:** riwayat tontonan, kontributor, jumlah bintang, angka katalog di website, dan layar lain kini memakai data sebenarnya; mode demo dihapus.
- **Tampilan:** ikon vektor menggantikan emoji di semua perangkat, kontras mengikuti WCAG, menu samping desktop kini berlabel, Pusat Kontrol TV disederhanakan, dan jadwal, pengaturan, serta layar aplikasi dirapikan.
- **Adzan** diputar pada volume 60 %. Tidak ada lagi siaran atau suara langsung selama onboarding dan pemilihan profil.
- **Ikuti saluran TahoeTV OFFICIAL di WhatsApp:** https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n
- **Repositori kini bernama `fk0u/tahoe-tv`;** tautan lama tetap diteruskan oleh GitHub.

### Server
- Rute baru `/api/account/*`, `/api/tunnel/*`, dan `/api/public/catalog`; paket deploy di `server/deploy/`.

## 3.7.0

**Tahoe TV v3.7.0 (Stable)** · rilis stabil resmi dengan arsitektur Hybrid Provider yang mengombinasikan server IPTV OTT Semar (`https://plsemar.pages.dev`) dan server siaran bawaan (`val DEFAULT`: iptv-org, dhanytv, windozalmi, yositapjani), sistem penentuan saluran paling stabil & minim buffering otomatis, serta integrasi penuh panduan acara EPG Indonesia terbaru di seluruh platform (Android HP, Android TV, macOS Intel/Apple Silicon, Windows, Linux).

### Baru & Diperbarui
- **Kombinasi Sumber Siaran Hybrid (OTT Semar + Built-in DEFAULT):**
  - Menggabungkan daftar saluran dari server IPTV OTT Semar (`https://plsemar.pages.dev`) dan kumpulan server siaran bawaan (`Sources.DEFAULT`) secara otomatis (*out-of-the-box*).
  - Menyajikan katalog saluran yang jauh lebih lengkap mencakup siaran nasional, berita, olahraga, hiburan, religi, hingga saluran lokal/daerah tanpa ada yang terlewat.
- **Seleksi Cerdas Saluran Paling Stabil & Minim Buffering:**
  - Ketika sebuah saluran tersedia di lebih dari satu server (duplikat antar-sumber), sistem secara cerdas mengevaluasi performa jaringan, latensi, responsivitas CDN edge, dan metrik stabilitas siaran (`StreamSelector` & `SourceHealth`).
  - Stream yang paling stabil, berlatensi rendah, dan minim buffering otomatis ditetapkan sebagai saluran utama (*primary stream*), sedangkan stream lainnya disimpan sebagai cadangan siaga (*alternates*).
  - Peralihan otomatis (*seamless failover*) langsung aktif jika stream utama mengalami gangguan.
- **Server EPG Baru Indonesia Prioritas Utama:**
  - Sumber panduan acara XMLTV `https://raw.githubusercontent.com/AqFad2811/epg/refs/heads/main/indonesia.xml` aktif sebagai prioritas nomor 1 untuk seluruh platform, menghadirkan jadwal siaran real-time yang akurat.

## 3.6.0-beta.4

**Tahoe TV v3.6.0-beta.4 (Beta-Dev)** · penambahan server panduan acara XMLTV EPG baru (`https://raw.githubusercontent.com/AqFad2811/epg/refs/heads/main/indonesia.xml`) sebagai sumber EPG utama (#1 prioritas) secara bawaan (*out-of-the-box*) untuk seluruh platform (Android HP, Android TV, macOS Intel/Apple Silicon, Windows, Linux).

### Baru & Diperbarui
- **Server EPG Indonesia Baru sebagai Prioritas Utama:**
  - Menambahkan repositori EPG `https://raw.githubusercontent.com/AqFad2811/epg/refs/heads/main/indonesia.xml` ke dalam daftar prioritas utama (`Sources.EPG` indeks 0 dan `OttEngine.DEFAULT_PRIMARY_EPG_URL`).
  - Jadwal siaran TV nasional dan lokal Indonesia kini lebih lengkap, akurat, dan terbarui secara otomatis di Beranda, TV Live, dan Mini Player tanpa memerlukan konfigurasi manual dari pengguna.
- **Integrasi Penuh Multi-Platform:**
  - Android TV (`:launcher`), Android Mobile & Tablet (`:companion`), serta Desktop macOS/Windows/Linux (`:desktop`) secara otomatis memprioritaskan server EPG baru ini dengan fallback ke EPG sekunder (DhanyTV & iptv-org EPG) bila terjadi kendala jaringan.
  - Server IPTV lokal (`tools/iptv_server.py`) juga diperbarui untuk menyajikan EPG baru ini secara default.

## 3.6.0-beta.3

**Tahoe TV v3.6.0-beta.3 (Beta-Dev)** · server IPTV OTT Semar (`https://plsemar.pages.dev`) kini aktif secara bawaan (*out-of-the-box*) sebagai penyedia siaran utama di seluruh platform (Android HP, Android TV, macOS, Windows, Linux). Pengguna tidak perlu lagi melakukan pengaturan URL secara manual. Jika server OTT sedang tidak dapat diakses, sistem otomatis beralih ke server siaran cadangan bawaan (*built-in*).

### Baru & Diperbarui
- **Server IPTV OTT Semar Aktif Bawaan (Default Primary Provider):**
  - Seluruh aplikasi di HP, Android TV, dan Desktop kini langsung menggunakan server `https://plsemar.pages.dev` secara bawaan tanpa perlu memasukkan URL atau menyetel konfigurasi awal.
  - Pengguna langsung disajikan 1.100+ siaran langsung berkualitas tinggi dan panduan acara XMLTV EPG secara otomatis saat pertama kali membuka aplikasi.
- **Failover Otomatis Tanpa Gangguan:**
  - Bila server OTT utama tidak dapat diakses, offline, atau mengalami gangguan jaringan, sistem secara otomatis (*seamlessly*) memutar saluran dari server cadangan bawaan (*built-in* seperti iptv-org, dhanytv, windozalmi, dll.) tanpa layar hitam atau penghentian pemutaran.
- **Opsi Kustom Tetap Tersedia:**
  - Pengguna tingkat lanjut tetap dapat memasukkan URL playlist atau server OTT kustom mereka sendiri melalui menu Pengaturan jika diinginkan untuk menggantikan server utama bawaan.

## 3.6.0-beta.2

**Tahoe TV v3.6.0-beta.2 (Beta-Dev)** · perbaikan dan penyempurnaan menyeluruh mesin IPTV OTT Engine (`OttEngine`) multi-format dan multi-platform (Android HP, Android TV, macOS Intel, Windows, Linux) dengan negosiasi User-Agent bertingkat, parser OTT JSON base64, dukungan manifest DASH/headers untuk server `https://plsemar.pages.dev`, serta penambahan kontrol playlist kustom pada aplikasi HP.

### Diperbaiki & Ditingkatkan
- **Dukungan Server IPTV OTT Multi-Format & Negosiasi User-Agent Bertingkat:**
  - **Dukungan Penuh Server OTT (`https://plsemar.pages.dev`):** Mengatasi kegagalan pemuatan playlist di macOS Intel dan ponsel Android yang sebelumnya terkena redirect HTTP 302 ke halaman landing HTML ("Akses Channel lewat OTT Navigator yak").
  - **Negosiasi User-Agent Otomatis:** `OttEngine` kini secara dinamis menegosiasikan header User-Agent bertingkat (`TiviMate/4.7.0`, `OTT Navigator/1.7.5.1`, dan custom UA). Server yang mendeteksi TiviMate akan menyajikan 1.100+ baris playlist `#EXTM3U` lengkap, sedangkan server yang merespons dengan JSON OTT Navigator akan diparsing secara transparan.
  - **Parser OTT Navigator JSON (`M3u.parseOttJson`):** Mendukung parsing struktur JSON khusus OTT Navigator yang menggunakan encoding Base64 (`categories`, `channels`, `provider` dengan atribut `name`, `url`, `icon`, `user_agent`, `referrer`, dan `source_format`).
  - **Injeksi Header & DASH Manifest:** Saluran nasional seperti ANTV (`.mpd` DASH), GTV (`rplus.inisemar.my.id`), dan MNCTV kini otomatis mendapatkan header yang diperlukan (`http-user-agent=android-R+`, `http-referrer=https://www.rctiplus.com/`) sehingga pemutaran video berjalan lancar.
- **Pengaturan Server OTT / Playlist Kustom di Android HP (`:companion`):**
  - Menambahkan menu dan dialog interaktif **Playlist / Server OTT kustom** di Pengaturan › Saluran & wilayah pada aplikasi ponsel.
  - Memungkinkan pengguna memasukkan URL playlist M3U atau server OTT langsung di ponsel, otomatis tersinkronisasi ke `OttEngine` sebagai server siaran utama, dan memuat ulang saluran secara instan.
- **Failover Otomatis & Pembebasan Saluran Terkonfigurasi:**
  - Saluran dari server OTT utama yang dikonfigurasi pengguna tidak lagi disaring oleh aturan filter domain restream bawaan (`pages.dev`, `inisemar`, dll.).
  - Jika server OTT utama offline atau bermasalah, loader dan pemutar otomatis beralih ke saluran built-in cadangan (*graceful fallback*).
- **Desktop (macOS Intel, Windows, Linux):**
  - Sinkronisasi otomatis konfigurasi playlist dengan `OttEngine.setPrimaryServer` pada saat inisialisasi maupun saat setelan playlist diubah pengguna.

## 3.6.0-beta.1

**Tahoe TV v3.6.0-beta.1 (Beta-Dev)** · rilis beta pengembang Redesign 4.0 & Sistem IPTV OTT Engine (`OttEngine`) dengan prioritas server utama dan failover otomatis ke server cadangan. Belum untuk pemakaian sehari-hari; laporkan masalah lewat Profil → Laporkan masalah.

### Baru
- **Sistem IPTV OTT Provider & Failover Otomatis (`OttEngine`).** Dukungan server IPTV/OTT eksternal (termasuk server berorientasi OTT Navigator dan header spesifik) sebagai server siaran utama dengan mekanisme failover cerdas:
  - **Prioritas Server Utama & Auto-Fallback:** Aplikasi secara otomatis memprioritaskan server OTT utama yang dikonfigurasi. Bila server utama sedang tidak dapat diakses, offline, atau kosong, sistem secara mulus beralih (*fallback*) ke saluran cadangan bawaan (*built-in*) tanpa menghentikan pengalaman menonton.
  - **Stream-Level Failover:** Jika stream siaran dari server OTT utama mengalami gangguan jaringan atau galat pemutaran (403, 404, atau terputus), pemutar di HP, TV, dan Desktop otomatis mencari dan beralih ke stream cadangan yang cocok dari pool fallback.
  - **Parser Direktif `#EXTM3U` & Header OTT:** Mendukung ekstraksi otomatis panduan acara EPG XMLTV (`url-tvg`, `x-tvg-url`), penanganan `catchup`/`catchup-source`, dan injeksi header per-provider (`User-Agent: OTTNavigator/...`, Referer) pada seluruh permintaan segmen video.
- **TV: pratinjau Beranda yang selalu menemukan gambar.** Pratinjau mencoba semua sumber saluran (utama, cadangan, lalu saluran berikutnya) bila satu gagal atau diam 7 detik, mulai dalam 0,35 detik, menjaga rasio asli gambar (muat di bingkai, tidak ter-crop atau melar), dan kini juga jalan di TV stick 1 GB pada 360p (sebelumnya mati). Beranda memuat daftar saluran di latar belakang, jadi pratinjau muncul sebelum Live TV pernah dibuka. Di sheet saluran, Rekam dan Favorit menjadi tombol ikon bulat; namanya tampil di bawah saat difokus. Diuji di Mi TV Stick asli (RAM 1 GB).
- **Beranda lebih hidup: pratinjau cepat, rasio benar, gambar nyata.** Pratinjau saluran kini tampil di bingkai 16:9 (tidak lagi ter-crop atau melar), mencoba semua sumber saluran termasuk DASH/DRM sebelum menyerah, mulai dalam 0,25 detik, dan hero menunggu gambarnya siap (dulu hero berganti tiap 4 detik dan membatalkan pratinjau sebelum sempat tampil). Pratinjau berhenti saat digulir dan saat hero di luar layar. Gambar: cache disk untuk logo dan foto, logo dari playlist lalu Wikipedia/web (hanya halaman yang judulnya cocok), dan satu frame nyata per saluran disimpan dari pratinjau lalu dipakai di kartu, poster, dan ubin kategori Jelajahi.
- **Buffering mendadak berkurang.** Pemeriksaan kesehatan stream untuk semua saluran kini menunggu selama ada video yang diputar atau dipratinjau, dan berjalan di prioritas terendah.
- **Hubungkan ke TV dengan radar hidup.** Riak, sapuan radar, debu melayang, ponsel yang "bernapas", TV muncul dengan pegas, dan denyut cahaya di sepanjang sinar ke tiap TV; diam bila "Kurangi gerakan" aktif. Judul baris yang terpotong vertikal diperbaiki.
- **Desktop minimalis.** Tombol sekunder di Live TV, Rekaman, Pasang TV, dan onboarding menjadi ikon bulat dengan tooltip saat kursor diam.
- **Redesign 4.0 · HP lebih minimalis dan mudah diakses.** Tombol teks sekunder diganti tombol ikon bulat 48 dp (Favorit, Info, Bagikan, Pindai QR, Masukkan PIN, Timer tidur, Numpad, Kirim log, PIN anak, Daftar TV, Pengaturan TV, Ganti wilayah, Tentang, Hapus rekap, dan langkah Pasang TV). Aksi utama tiap layar tetap berlabel (Tonton, Lanjut, Coba lagi, Bagikan Kartu Story). Setiap ikon punya nama untuk TalkBack, status (aktif/mati), dan tekan lama menampilkan namanya, jadi ikon tidak membingungkan. Diuji di HP asli dengan build rilis dan data nyata.
- **HP (`:companion`) · Live preview, transisi, Now Playing, & aksesibilitas lengkap (#179).**
  - **Pratinjau langsung (`MobileLivePreview` & `LivePreviewSurface`):** saluran di Hero Beranda dan Detail Saluran memutar pratinjau bisu (maks. 480p, jeda diam 700 ms, timeout 8 detik) dengan tombol nyalakan/matikan suara dan sakelar **Pratinjau langsung** di Pengaturan; otomatis nonaktif pada mode demo, offline, DRM/DASH, Kurangi gerakan, PiP, dan saat pemutaran penuh aktif.
  - **Transisi gerak Redesign 4.0:** seluruh perpindahan tab, halaman dorong (sadar RTL), lembar detail saluran, langkah onboarding (`WelcomeScreen`), accordion FAQ (`HelpCenterPage`), `MiniPlayer`, dan `PushBannerBar` mengikuti kurva `EASE_OUT`/`EASE_DRAWER` dan durasi `Brand.MOTION_*`, serta otomatis beralih ke fade saat **Kurangi gerakan** aktif.
  - **Now Playing & scrubbar interaktif (`LiveSeek`):** `MiniPlayer` dengan progres acara real-time dan indikator status (berputar/jeda/memuat), `NowPlayingInfo` dan daftar saluran/Watchlist menandai saluran yang sedang diputar, serta scrubbar tekan-geser di `PlayerStage` dengan lencana `-mm:ss` dan pil **Kembali ke LIVE**.
  - **Aksesibilitas menyeluruh:** heading TalkBack (`a11yHeading`), penggabungan semantik baris (`mergeDescendants`), status & `liveRegion` sopan, target sentuh minimum 48 dp, perlindungan arah `KeepLtr` pada D-Pad/scrubbar/progres untuk bahasa Arab (RTL), dan garis tepi 2 dp pada mode Kontras Tinggi.
- **TV (`:launcher`) · Pratinjau langsung di Hero Beranda & gerak/fokus Redesign 4.0 (#181).** Hero Beranda kini memutar pratinjau langsung (Java Views murni, memakai `LivePreview.java`) saat ubin Live TV difokus, lengkap dengan cincin fokus (`Ui.focusRing`), kurva `Ui.out()`/`Ui.drawer()` sadar `Ui.dur()`, pelokalan layar pilih profil (`Lock.Profiles`), dan pengumuman TalkBack/D-Pad.
- **Desktop (`:desktop`) · Pintasan keyboard, pratinjau Beranda, & Multi-View (#182).** Tambahan pintasan `Ctrl/Cmd+1..6` untuk pindah halaman, pratinjau pilihan saluran di Beranda (klik sekali pilih, klik lagi/dua kali tonton), batas fokus kontras tinggi 2 dp, serta bingkai cyan `#5CD0FF` dan tombol angka `1`–`4` untuk fokus audio di Multi-View 2×2.
- **Website (`website/`) · Penyelarasan landing Figma (#183).** Hero rata tengah, showcase 7 tile bergelombang, bagian **Saluran dari 200+ negara** dengan 4 kartu kategori, serta 3 kartu unduh (TV, HP, Desktop gabungan) dengan terjemahan lengkap EN/ID/ZH/AR.

## 3.5.0-beta.1

**Tahoe TV v3.5.0-beta.1 (Beta)** · rilis beta pengembang Redesign 4.0 (seluruh layar HP selaras dengan Figma, terverifikasi di perangkat fisik). Belum untuk pemakaian sehari-hari; laporkan masalah lewat Profil → Laporkan masalah.

### Baru
- **Redesign 4.0 · 18 layar HP lanjutan mengikuti Figma (#179).**
  - **Onboarding 3 langkah cepat:** Bahasa → Wilayah (negara & kota beserta lokasi saat ini) → Siap (mozaik saluran miring + tanda konfirmasi), lengkap dengan indikator progres pil dan tombol kembali melingkar.
  - **Halaman baru di HP:** Cari saluran & acara (`SearchPage`), Hubungkan ke TV dengan radar Wi-Fi & QR/PIN (`ConnectTvPage`), Laporkan masalah beserta pilihan jenis gangguan & kirim log (`ReportPage`), Pusat bantuan dengan pencarian & FAQ (`HelpCenterPage`), Kontributor (`ContributorsPage`), Rekap bulanan (`RecapPage`), serta pembaruan Detail saluran (`ChannelScreen`).
  - **Penyempurnaan layar HP lain:** Pengaturan baru (pencarian setelan, kartu Disarankan, 4 kelompok setelan dengan dialog pemilih & ikon disk 40 dp), Riwayat tontonan (filter HP/TV, Hari ini/Kemarin, progres di thumbnail, hapus riwayat), Notifikasi (data demo otomatis), Keadaan offline dengan pintasan Watchlist, pemutar potret/lanskap (`PlayerStage` 5 tombol transport & pratinjau usap, strip saluran lain di `NowPlayingInfo`), `MiniPlayer` baru, Beranda tema terang (`Theme.Mode.LIGHT`), serta dukungan mode demo bahasa Arab (`ar`).

### Perbaikan
- Menghapus blok setelan bahasa saluran, tampilan, dan pembaruan yang terduplikasi di `:desktop` (`SettingsScreen`).
- Menyelaraskan tipografi hero, efek kartu kaca landing, dan versi awal di `website/` dengan token Redesign 4.0.
- Memastikan tampilan offline (`OfflineState`) di Live TV HP tidak lagi tertutup oleh rak pilihan dan kategori.

## 3.5.0-alpha.12

**v3.500.12 Alpha Dev** · rilis uji (prerelease) redesign 4.0. Belum untuk pemakaian sehari-hari; laporkan masalah lewat Profil → Laporkan masalah.

### Baru
- **Redesign 4.0 · HP mengikuti Figma (#179).** Beranda, Live TV, Remote, Watchlist, dan Profil kini sama dengan layar Figma: latar `#0D0F14` tanpa rona, chip/tombol/ikon sesuai komponen Figma, hero 520 dp dengan "Mau nonton apa?" dan label LIVE, kartu saluran 280 × 158 dengan progres acara, poster "Pilihan untukmu" dan grid Kategori di Live TV, kartu unggulan dan daftar ber-thumbnail di Watchlist, serta panel Remote baru (kartu TV, OK cyan, tombol berlabel, pil VOL/CH, mikrofon, dan kartu "TV di jaringan lain?" dengan Scan QR / Masukkan PIN).
- **Redesign 4.0 · token brand & gerak (#178).** Teks sekunder 80% dan tersier 62% (lebih terbaca untuk lansia), garis tepi lebih tegas, cyan diperbarui, aksen hangat jingga (`Brand.WARM`) dan cincin fokus TV, serta konstanta gerak (`MOTION_*`, kurva `EASE_OUT`/`EASE_IN_OUT`/`EASE_DRAWER`, skala tekan 0,97). `tokens.json` dan CSS situs ikut disinkronkan.
- **Redesign 4.0 · HP (#179, bagian 1).** Dock mengambang baru: Beranda · Live TV · **Remote bulat menonjol** · Watchlist · Profil. Tab **Watchlist** (saluran tersimpan + acara yang sedang tayang) dan **Profil** (kartu profil, total tonton bulan ini → rekap, Riwayat tontonan, Hubungkan ke TV, Pasang Tahoe ke TV, Jelajahi kategori, Laporkan masalah, Pusat bantuan, GitHub, Kontributor, Pengaturan). **Pengaturan** pindah dari Beranda ke halaman sendiri. Hero Beranda bergeser otomatis tiap 6 detik (mati saat "Kurangi gerakan"), dan halaman masuk dengan transisi geser.
- **Redesign 4.0 · HP (#179, bagian 2).** **Notifikasi** kini halaman sendiri (dikelompokkan Hari ini / Sebelumnya, ikon per jenis, tombol Periksa pembaruan). Saat saluran gagal dimuat, Beranda dan Live TV menampilkan **keadaan offline** dengan tombol Coba lagi, bukan sekadar catatan satu baris.
- **Redesign 4.0 · Desktop (#182).** Di Live TV (Daftar & Grid), **klik sekali** memilih saluran dan menampilkannya di panel detail sebagai pratinjau; **klik lagi atau klik dua kali** membuka siaran. Pratinjau tidak lagi berganti hanya karena kursor lewat (hover).
- **Redesign 4.0 · HP (#179, bagian 3).** **Onboarding 3 langkah**: Bahasa → Wilayah (negara lalu kota) → Siap, dengan indikator pil, ringkasan "Saluran dari … siap ditonton", dan sakelar jadwal shalat langsung di langkah terakhir. Zona waktu, metode shalat, negara tambahan, kategori, favorit, dan urutan tetap ada di balik tombol **Atur saluran & jadwal shalat**. **Rekap** memakai kartu bergradasi danau → cyan → jingga dengan total waktu tonton besar (gambar Story ikut).
- **Redesign 4.0 · TV (#181, bagian 1).** **Pratinjau langsung** di Jadwal TV: saluran yang difokus diputar pelan (maks. 480p, buffer pendek) di panel detail setelah fokus diam 0,7 detik; mati otomatis di perangkat LIGHT, untuk saluran DRM/DASH, dan bisa dimatikan di Pusat Kontrol. Satu pemutar saja: berhenti saat membuka Live TV layar penuh atau keluar layar. **Cincin fokus** putih 3 dp (kuning saat kontras tinggi) di baris jadwal. Pengaturan **Ukuran teks** Normal / Besar / Sangat besar di Pusat Kontrol.
- **Redesign 4.0 · TV (#181, bagian 2).** **Detail saluran** kini sheet kaca dari sisi kanan (logo besar, acara sekarang, deskripsi, berikutnya) dengan tombol besar **Tonton / Rekam / Favorit** bercincin fokus; Back menutup sheet. **Cari saluran** di Jadwal TV memakai keyboard TV dan menyaring daftar saat mengetik. Teks kartu Pusat Kontrol lebih besar, dan animasi TV memakai kurva ease-out/drawer redesign 4.0.
- **Redesign 4.0 · Remote multi-TV tanpa kode (#180).** HP di Wi-Fi yang sama cukup mengetuk TV yang ditemukan: TV menampilkan "Izinkan … mengontrol TV ini?" dan penonton menekan **OK sekali**, lalu HP langsung terhubung, tanpa mengetik kode. Permintaan hanya diterima dari alamat jaringan lokal, kedaluwarsa dalam 60 detik, satu per HP, maksimal tiga sekaligus, dan token hanya diberikan sekali. Kalau TV menolak atau tidak menjawab, HP kembali ke kode/QR. Di layar Remote ada **pemilih TV**: TV tersimpan berganti dengan satu ketukan, TV baru di Wi-Fi bisa ditambah dari situ.
- **Redesign 4.0 · Website (#183).** Landing baru: hero dengan panggung TV + HP di atas cahaya cyan/jingga, carousel tangkapan layar dengan tombol sebelumnya/berikutnya, kartu unduh berwarna per perangkat, kartu saluran lebih besar, dan footer empat kolom. Bahasa 中文 dan العربية kini menerjemahkan seluruh halaman (tidak lagi kembali ke Inggris), dan tampilan Arab tetap dicerminkan (RTL).
- **Web player `/watch` (#183).** Tonton saluran HLS publik langsung di browser: panggung video 16:9 dengan label LIVE, tombol saluran sebelumnya/berikutnya, daftar saluran dengan pencarian dan kategori, tombol ↑/↓, M (bisu), F (layar penuh), serta tautan langsung `?ch=`. Saluran DRM/DASH tetap tampil dengan tanda "app" dan arahan ke aplikasi. Server hanya mengirim alamat siaran untuk HLS https tanpa DRM yang tidak diblokir admin. Kartu saluran di landing kini langsung membuka player.

## 3.4.1

### Baru
- **Bahasa saluran tambahan di HP (#71):** pilih bahasa di Beranda → kartu *Bahasa saluran tambahan*; saluran dimuat ulang dan pilihan ikut tersinkron ke TV.
- **Tata letak 2 panel di tablet (#41):** pada layar ≥ 840 dp, detail saluran terbuka sebagai panel samping di sebelah daftar.
- **Rekam dari Detail saluran TV (#41):** tombol *Rekam* di dialog detail panduan membuka Live TV dan mulai merekam lokal (maks. 1 jam).
- **Bahasa saluran tambahan di TV (#71):** Pusat Kontrol → *Bahasa saluran tambahan* (pilih dengan remote; tersimpan di `Viewer`, sama seperti HP/Desktop).
- **Terjemahan Arab lengkap:** seluruh 936 string aplikasi (HP, TV, desktop) kini tersedia dalam bahasa Arab, termasuk menu TV, cuaca, jadwal shalat, asisten, dan pembaruan.
- **Snapshot Desktop:** `:desktop:snapshots` kini juga merender Beranda & Setelan dalam tema Terang dan tata letak RTL (`*-light.png`, `*-rtl.png`).

### Perbaikan
- Pesan "DRM/DASH tidak mendukung rekam" di TV kini mengikuti bahasa aplikasi.

## 3.4.0

### Baru
- **Bahasa Arab & kesiapan RTL, paket saluran per bahasa, dan alur terjemahan komunitas (#71).**
  - **Core (`:core`)**: `Region.isRtl`/`I18n.isRtl`, `"ar"` di `Region.LANGUAGES` (onboarding Arab lengkap; string aplikasi dari `resources/i18n/ar.json` dengan fallback Inggris per kunci), `Region.languagePlaylist` (ISO 639-1 → 639-3, `iptv-org/languages/*.m3u`), `Viewer.channelLanguages`, dan `Sources.loadChannels`.
  - **Aplikasi**: `android:supportsRtl` di HP & TV; Compose HP/Desktop mengikuti arah bahasa (video & seekbar tetap LTR); TV memakai `setLayoutDirection`, margin *start/end*, dan chevron *auto-mirrored*; situs web mengatur `dir="rtl"`.
  - **Dokumentasi**: [docs/TRANSLATING.md](docs/TRANSLATING.md); `I18nTest` memeriksa semua bahasa (kunci, teks kosong, placeholder).
- **Tema Gelap/Terang/Ikuti sistem, Kontras tinggi, & Kurangi gerakan (#41).**
  - `Brand` + `tokens.json` punya palet Light & High Contrast; `Theme` di `:core` (dengan uji kontras WCAG). HP & Desktop memakai tema reaktif (pemutar tetap gelap), bilah sistem HP mengikuti tema, dan `ANIMATOR_DURATION_SCALE = 0` dihormati.
  - **HP**: `NavigationRail` di layar ≥ 600 dp, usap kiri/kanan untuk ganti saluran (di luar tepi gestur kembali), cubit untuk Pas ↔ Zoom, target sentuh 48 dp, dan string hardcoded dipindah ke `I18n`.
  - **TV**: toggle Kontras tinggi, Kurangi gerakan, dan Suara klik remote di Pusat Kontrol; dialog **Detail saluran** di panduan (tahan OK / tombol Info: Tonton, Tambah/Hapus favorit).
- **Control Plane terpusat, Notifikasi Push Real-Time, & Pop-up Modal Update (`server/`, `website/`, `:core`, `:launcher`, `:companion`, `:desktop`).**
  - **Server Control Plane & Situs Web (`https://tahoe.kousozo.tech`)**: Menambahkan backend Node.js/SQLite (`server/`) yang melayani statistik instalasi anonim, stream **Push Notification** real-time via Server-Sent Events (`/api/push/stream` & polling `/api/push/poll`), kebijakan **Pop-up Modal Pembaruan** (`/api/config`), serta pembaruan situs web di `website/`.
  - **Pop-up Modal Update & Inbox Notifikasi di Semua Aplikasi**: Menambahkan modal kaca pembaruan otomatis saat ada rilis baru (terverifikasi SHA-256 sebelum pemasangan) serta ikon lonceng & riwayat notifikasi di TV (`:launcher`), HP (`:companion`), dan Desktop (`:desktop` dengan notifikasi sistem macOS/Tray).
- **Pemisahan tegas aplikasi TV vs HP/Tablet & penamaan artefak rilis bahasa awam.**
  - Memisahkan peran dan penamaan artefak rilis APK secara tegas: `TahoeTV-Android-TV.apk` (**Tahoe TV Launcher** — khusus Android TV & Google TV dengan penjagaan runtime `TvGuard`) dan `TahoeTV-Phone-and-Tablet.apk` (**Tahoe TV** — khusus HP & tablet Android untuk setup launcher TV via Wi-Fi, remote TV, serta Live TV potret/PiP), sembari mempertahankan fallback kompatibilitas aset lama di alur pembaruan.
- **Katalog kota global (`CountryCatalog`), popularitas saluran (`PopularityScraper`), filter wilayah, & lokalisasi penuh.**
  - Menambahkan katalog negara/zona waktu/kata kunci lokal (`CountryCatalog`), penyusunan saluran berdasarkan negara prioritas (negara pilihan dimuat lebih dulu), opsi urut **Popularitas**, **A–Z**, dan **Z–A** (`LocalTv.SortMode`), serta lokalisasi menyeluruh termasuk salam beranda dan dialog sistem lintas EN, ID, dan 中文.
- **Kontrol Subtitle (CC) & Track Audio, serta UI Sentuh Potret Penuh untuk HP.**
  - Menambahkan tombol & pintasan `C`/`A` untuk mengganti subtitle (`C.TRACK_TYPE_TEXT` + `Player.Listener.onCues` di launcher) dan bahasa audio (`C.TRACK_TYPE_AUDIO`) di Android TV (`:launcher`), HP (`:companion`), dan web player (`/watch` di `:desktop`).
  - Memperbaiki dukungan layar sentuh potret penuh pada pemilih profil (`Lock.Profiles`), onboarding (`Onboarding`), beranda, dan `LiveTv` agar `Tahoe TV` nyaman dipakai langsung di HP maupun TV.
- **Seleksi server multi-tahap & *fuzzy scoring* (`StreamSelector`) lintas platform.**
  - **Core (`:core`)**: Menambahkan `StreamSelector` dengan alur 3 tahap saat membuka saluran (`rankOnOpen`): (1) verifikasi keaktifan (*liveness*) HLS & DASH, (2) inspeksi paralel latensi, resolusi maksimum, bandwidth, dan dukungan ABR, serta (3) penghitungan skor kelayakan fuzzy (`fuzzyScore`, 0–100) beserta pencocokan nama berbasis bigram (`fuzzySimilarity`). `SourceHealth` kini menyimpan metrik kualitas (`height`, `bandwidth`, `score`) dalam format TSV 7 kolom (kompatibel mundur dengan 4 kolom) dan mengurutkan server live berdasarkan skor terbaik.
  - **Desktop (`:desktop`), HP (`:companion`), & Android TV (`:launcher`)**: Mengintegrasikan `StreamSelector.rankOnOpen` secara asinkron di `PlayerWindow`, `Playback`, dan `LiveTv` agar server finalis dengan kualitas dan latensi terbaik langsung dipilih setiap kali saluran dibuka atau dicoba ulang.
- **Perluasan sumber IPTV, auto-refresh harian, & scraping logo/thumbnail acara (`MediaScraper`).**
  - **Sumber lengkap (`Sources`)**: Membuka sumber penuh `dhasap/dhanytv` (`playlist.m3u`, `ott.m3u`, `epg.xml`), `windozalmi/Playlist_IPTV_Pribadi` (`m3u-ipvt`), dan `iptv-org/index.m3u` untuk wilayah asal (`HOME`), serta menambahkan `Sources.scheduleDailyRefresh` untuk pembaruan daftar putar otomatis setiap 24 jam.
  - **Scraping media (`MediaScraper`)**: Mengambil logo saluran dan thumbnail pratinjau program yang sedang berlangsung secara otomatis dari internet.
- **Pemutaran DASH (`.mpd`) & DRM (`ClearKey`, `Widevine`, `PlayReady`) langsung di dalam aplikasi.**
  - **Core (`:core`)**: Menambahkan `Drm` untuk mendeteksi `.mpd` serta skema/kunci/lisensi DRM dari `#KODIPROP`, `#EXTVLCOPT`, `#EXTHTTP`, dan parameter URL bertanda pipa (`|`), `DashToHls` untuk konversi manifes DASH (`SegmentTemplate`/`SegmentList`/`SegmentBase`) ke HLS fMP4 atau penulisan ulang MPD, serta `CencDecrypt` untuk dekripsi segmen fMP4 `cenc` (AES-128-CTR) dan `cbcs` (AES-128-CBC) ClearKey secara langsung.
  - **Android TV (`:launcher`) & HP (`:companion`)**: Menambahkan konfigurasi `MimeTypes.APPLICATION_MPD` dan `DrmSessionManager` (`LocalMediaDrmCallback` untuk ClearKey inline serta `DefaultDrmSessionManagerProvider` untuk URL lisensi Widevine/PlayReady/ClearKey) langsung di `LiveTv` dan `Playback` (ExoPlayer Media3).
  - **Desktop (`:desktop`)**: Menambahkan konversi dan dekripsi DASH/ClearKey on-the-fly melalui `HlsProxy.wrapDash` agar siaran `.mpd` dan ClearKey diputar langsung di `PlayerWindow` tanpa memaksa keluar ke browser; memperbarui `WebPlayer`, `IptvServer`, dan `ServerRelay` (`/live/{id}.mpd` dan `/live/{id}.m3u8` untuk DASH/DRM via Shaka Player & `DashToHls`).
- **Panel info teknis (*Stats for Nerds*) lintas platform (`:core`, `:launcher`, `:companion`, `:desktop`) (#61).**
  - Menambahkan `PlayerStats` di `:core` (ringkasan statistik dengan host URL tersaring, format salin teks, dan pencatatan ke `DiagLog`), panel interaktif di Android TV (`LiveTv`, pintasan `KEYCODE_INFO` / `I` / tombol OSD), lembar statistik di HP (`Live` / `Playback` lewat badge format & tombol info), serta kartu statistik di pemutar Desktop (`PlayerWindow`, pintasan `I` / tombol info).
- **Preferensi trek audio/subtitle per saluran & ukuran subtitle (`PlayPrefs`, `:launcher`, `:companion`) (#51).**
  - Menyimpan bahasa audio dan subtitle pilihan per saluran (`PlayPrefs.channelTrackKey`) beserta ukuran teks subtitle (`Normal`, `Besar`, `Ekstra besar`) di Pusat Kontrol TV dan setelan pemutar HP.
- **Profil perangkat keras TV & optimisasi adaptif (`DeviceProfile`, `DeviceProfiler`, `:launcher`) (#38).**
  - Mendeteksi kelas perangkat keras TV (`Light`, `Standard`, `Full`) dari RAM, inti CPU, ABI, refresh rate, serta dekoder media untuk menskalakan efek/animasi `Hero`, konkurensi probe `SourceHealth`, mencatat latensi startup/zap, dan menampilkan kartu info perangkat serta override manual di Pusat Kontrol TV (`Sheets`).
- **Gerbang dewasa soal matematika (`MathGate`, `Kids`, `Sheets`) (#47).**
  - Menambahkan mode verifikasi orang dewasa berbasis soal matematika (`PIN`, `Matematika`, atau `PIN + Matematika`), pilihan tingkat kesulitan (`Mudah`, `Sedang`, `Sulit`), panel `Sheets.MathPad`, dan opsi cadangan soal matematika saat lupa PIN.
- **Notifikasi & pengingat acara TV → HP (`Companion`, `Reminder`, `Sync`) (#52).**
  - Mengirim peringatan pengingat acara dari TV ke HP melalui WebSocket (`tv_notif` dengan replay 10 menit untuk klien baru tersambung) dan menampilkannya melalui kanal notifikasi Android khusus pengingat & status pemutaran.
- **Profil Anak lanjutan: batas waktu harian, jadwal tonton, saluran khusus, & laporan (`KidsPolicy`, `:core`, `:launcher`, `:companion`) (#54).**
  - Menambahkan kebijakan lengkap Profil Anak (`KidsPolicy`): batas durasi menonton harian dengan banner peringatan 5 menit sebelum habis, perpanjangan +30 menit oleh orang dewasa, jendela jadwal jam boleh menonton, daftar saluran tambahan & blokir khusus Anak, pemantauan pemakaian app pihak ketiga saat mode Anak aktif, serta ringkasan statistik harian/mingguan lewat endpoint `/kids/report`.
- **Pusat Pengaturan TV Lengkap dari HP & API setelan TV (`TvSettings`, `:core`, `:launcher`, `:companion`) (#35).**
  - Menambahkan endpoint `GET/POST /settings`, `POST /viewer`, dan `GET /kids/report` di `:launcher` dengan penyimpanan kunci API tulis-saja (`write-only`), serta layar `TvSettingsSheet` 4 tab di aplikasi HP (`Tampilan`, `Dock`, `Anak`, dan `Perangkat & Kunci`) untuk mengatur wallpaper, rotasi latar, Mode Sederhana, skala huruf, bahasa, kota, slot dock/aplikasi tersembunyi, profil perangkat keras TV, dan kebijakan Anak dari jarak jauh.
- **Setup Awal TV Tanpa HP (`/setup`) & Pemindai QR Di Dalam Aplikasi (`QrScanner`, `Onboarding`, `:launcher`, `:companion`) (#36).**
  - Menambahkan wizard web `/setup` di `:launcher` yang dapat diakses langsung lewat kode QR dari langkah bahasa onboarding TV (tanpa perlu memasang aplikasi HP), serta pemindai QR berbasis Camera2 + ZXing (`QrCodeScannerDialog` + fallback tempel tautan) langsung di aplikasi HP dan parser payload QR terstruktur (`TvLink.parseQrPayload`).
- **Desktop Imersif: Mini-player, Ketik Angka Saluran, Pintasan Keyboard, Timeline EPG, Laci Saluran, & Grid (`:desktop`) (#49, #41).**
  - Menambahkan mode **Mini-player** mengambang selalu di atas (`P` / tombol mini-player) lengkap dengan drag posisi, lompat saluran cepat via angka keyboard `0–9`, pintasan keyboard di daftar saluran (`/` cari, `↑`/`↓`, `Enter`), mode tampilan **Daftar** / **Grid** / **Timeline EPG 5 jam** dengan indikator waktu berjalan, pengecekan kesehatan saluran periodik tiap 5 menit, bilah navigasi kiri yang bisa diciutkan, serta kartu **Lanjut tonton** dan baris **Sedang ramai** di Beranda (`Home`).
  - Menambahkan laci saluran & EPG terintegrasi `[L]` / `☰` dan tombol bisu `[M]` di jendela pemutar (`PlayerWindow`) serta pratinjau hover langsung (`LIVE hover preview`) di halaman Siaran Langsung (`Live`).
- **Wallpaper Foto Gratis API & Timer Tidur (`WallpaperProvider`, `:core`, `:launcher`, `:companion`) (#39, #35).**
  - Menambahkan sumber wallpaper foto gratis dari Wikimedia Commons Picture of the Day (tanpa API key) serta dukungan opsional Unsplash dan Pexels (kunci tulis-saja di `TvSettingsSheet` & `/setup`), pilihan tema (`Alam`, `Kota & Malam`, `Indonesia`, `Minimalis Gelap`, `Aman Anak`), penegakan filter aman saat Profil Anak aktif, pemilihan resolusi adaptif sesuai profil perangkat, cache LRU 10 foto beserta atribusi fotografer di `Hero`, serta pengaturan Timer Tidur (`sleepMinutes`) dari HP.
- **Rekap Tontonan Bulanan Privat Lokal & Ekspor Story PNG (`WatchRecap`, `:core`, `:launcher`, `:companion`, `:desktop`) (#62).**
  - Menambahkan pelacakan riwayat durasi tonton bulanan yang 100% tersimpan lokal per profil (`WatchRecap`, dapat dimatikan atau dihapus kapan saja) pada Android TV (`Sheets.Recap`), Desktop (`Home`), dan HP (`RecapSheet` dengan ekspor gambar Story PNG 900×1600 via `FileProvider`).
- **Multi-view Desktop 2×2 / 1+1 (`MultiViewWindow`, `:desktop`) (#50).**
  - Menambahkan jendela Multi-view untuk memutar hingga 4 saluran sekaligus dalam tampilan Grid 2×2 atau Belah 1+1 dengan pemilihan saluran per kotak dan perpindahan fokus suara satu klik.
- **Subtitle Bergaya ASS/SSA (`AssSubtitleParser`, `:core`, `:launcher`, `:desktop`) (#51).**
  - Menambahkan parser ASS/SSA beserta konversi WebVTT terposisi (`PlayResX/Y`, gaya warna, tebal/miring, `\an1..9`, `\pos`) yang digunakan pada overlay pemutar Android TV (`LiveTv`) dan pemutar Desktop (`PlayerWindow`, pintasan `C`).
- **Rekam Terjadwal Latar Tanpa GUI, Kontrol LAN, & Rekam Lokal TV (`BackgroundRecorder`, `--recorder`, `LiveTv`, `:desktop`, `:launcher`) (#53, #52).**
  - Menambahkan mode daemon `--recorder` beserta pengelola layanan latar tingkat pengguna (`LaunchAgent` macOS / Task Scheduler Windows) di `RecordingsScreen` agar jadwal DVR tetap berjalan walau jendela app ditutup, notifikasi selesai rekam (`DesktopPush` & banner TV), otorisasi Bearer LAN `/api/recordings`, serta tombol rekam HLS langsung di `LiveTv` (`REC`).
- **Varian APK TV Mandiri Non-Launcher (`standalone`, `:launcher`) (#26).**
  - Menambahkan varian build `standalone` (`TahoeTV-Android-TV-Standalone.apk`) tanpa intent `CATEGORY_HOME` sehingga Tahoe TV dapat dipasang pada TV box tanpa ADB/root sebagai aplikasi biasa tanpa mengambil alih layar Home.
- **Adzan Lanjutan: Pencarian Kecamatan/Kelurahan & Bangunkan Layar Standby (`Web.searchPlaces`, `Prayer.WakeActivity`, `Onboarding`, `:core`, `:launcher`) (#48).**
  - Memperluas pencarian lokasi ke tingkat kecamatan/kelurahan/desa pada `Web.searchPlaces` serta menambahkan toggle **Bangunkan layar saat Adzan** di onboarding dan `Prayer.WakeActivity` agar layar standby menyala sejenak saat waktu sholat tiba.
- **Refaktor Arsitektur & Pemisahan Modul Besar (`:launcher`) (#95).**
  - Memisahkan `HomeDock` dan `HomeSettingsBridge` dari `Home`, `CompanionHttp` dari `Companion`, serta `ParentalSheets` dan `ConnectSheets` dari `Sheets`; memisahkan pengambilan bitmap `Logos` (lapisan data) dari pengikatan tampilan `Ui.bindLogo` (lapisan UI); menghapus kode mati (`Notif.nextPrayer`, `GlassDrawable.glow`); menguraikan siklus ketergantungan pada `Lock`, `Live`, `Onboarding`, dan `LiveTv`; serta mendefinisikan aturan batas lapisan pada `architecture.json`.

### Perbaikan
- **Perbaikan pemuatan saluran & pemutar Desktop macOS/Windows (`Live.kt`, `IptvServer`, `WebPlayer`, `desktop/build.gradle`, `Web.kt`).**
  - Menghilangkan hambatan pemuatan berurutan di belakang `IptvServer.start` pada `Live.kt` sehingga saluran langsung dimuat dari `Sources.loadCountriesPriority` dan dikirimkan ke `IptvServer.seedFromApp` secara asinkron serta menampilkan pesan kosong/offline & tombol muat ulang (`live.retry_load`).
  - Memperbaiki kunci cache `IptvServer.loadedFor` agar hasil unduhan 0 saluran tidak dikunci permanen, menambahkan `registerAdHoc` di `IptvServer` & fallback otomatis di `WebPlayer.open` (mencegah pesan *"Saluran ini tidak ada di daftar server"* di Windows), menambahkan retry 1× pada `IOException` di `Web.get` (`Sources`), serta menyertakan modul runtime `jdk.localedata`, `jdk.charsets`, `jdk.naming.dns`, dan `jdk.zipfs` pada paket `.dmg`/`.msi`/`.deb` (`desktop/build.gradle`).
- **Keandalan & penyortiran siaran lokal Indonesia serta mitigasi stall jendela live rapat (#33, #32).**
  - Menambahkan deteksi aliran salah label (`LocalTv.isMismatchedSource`, misalnya `dens.tv/h207` untuk Indosiar) dan penurunan prioritas sumber usang (`LocalTv.isDeprioritizedSource`), serta optimisasi kunci prakomputasi `LocalTv.sort`, `PopularityScraper`, dan filter bitmask 128-bit pada `LocalTv.arrange`.
  - Mendeteksi jendela live HLS yang sangat rapat pada `HlsProbe.inspectMedia` (`tightLiveWindow`), meneruskan penalti stabilitas di `StreamSelector`/`SourceHealth`, serta menerapkan konfigurasi `DefaultLoadControl` dan `LiveConfiguration` terukur (`PlayPrefs.tuningFor`) di `:launcher` dan `:companion` guna menekan stutter ±2 detik.
- **Keamanan jaringan, SSRF, CSP Nonce, & autentikasi lokal:**
  - Memblokir redirect SSRF dari sumber publik ke alamat jaringan privat/loopback di `ServerRelay` (`Web.openFollowingRedirects` + `blockPrivateNetwork`), memindahkan `/api/connect` LAN di `IptvServer` ke autentikasi Bearer per sesi (`connectToken`), mengganti script inline web dashboard/watch dengan token CSP `nonce-` acak per respons (tanpa `'unsafe-inline'` di `script-src`), menambahkan sesi cookie `HttpOnly` untuk WebSocket companion PWA di `:launcher`, dan menegakkan TLS lewat `network_security_config.xml` untuk domain `tahoe.kousozo.tech`.
- **Stabilitas perangkat nyata & *race condition* pergantian saluran:**
  - Memisahkan executor pemuatan aplikasi lokal (`Net.local`) dari unduhan playlist/EPG (`Net.bg`) sehingga dock launcher TV langsung tampil tanpa tertahan antrean jaringan; mempercepat pergantian saluran dengan `StreamSelector.newZapGeneration()` agar probe lama dibatalkan saat pindah cepat (`zapping`).
- **Status saluran desktop (`Live.kt`) & perbaikan kontrol/fokus remote Android TV:**
  - Memperbaiki `isChannelLive` di desktop agar saluran tidak ditandai `OFFLINE` selama masih ada sumber cadangan yang aktif/live.
  - Memperbaiki fokus Android TV pada modul `:launcher` (`Home`, `LiveTv`, `Live`, `Onboarding`, `Sheets`, `About`, `Weather`, `Prayer`, `Lock`, `RemoteController`) agar tombol `OK`/gamepad/`NUMPAD_ENTER` selalu membuka aplikasi/saluran/pengaturan yang sedang disorot (tidak ter-hijack chip Cuaca di bar atas).

## 3.3.1

### Perbaikan
- **Perbaikan *force close* berulang di aplikasi HP (`:companion`) & rilis Android.** Menonaktifkan minifikasi/obfuskasi R8 pada build rilis Android (`companion/build.gradle`, `launcher/build.gradle`) yang sebelumnya merusak metadata Kotlin 2.4, mengaburkan konstruktor `SetupModel` (`ViewModel`), menghapus kelas API 34 `androidx.graphics.path` serta kelas dasar `androidx.media3.decoder` yang dipanggil JNI FFmpeg, dan menyertakan ABI `x86_64` bersama `armeabi-v7a`/`arm64-v8a` dengan aturan ProGuard penuh (`-dontobfuscate` & `-keep`).
- **Keamanan *main thread*, pencatatan diagnostik, & siklus hidup layanan Android HP.** Memastikan pembaruan status Compose (`Sync.status`) dan callback mDNS (`TvDiscovery`) berjalan aman di *main thread*, membersihkan listener `MediaSessionManager` saat layanan berhenti (`onListenerDisconnected`/`onDestroy`), mencatat kegagalan `enableEdgeToEdge`/`wifiAddress`/NSD ke `DiagLog`, serta menyetel nama paket secara eksplisit pada `PendingIntent` OTA Android 14+.

## 3.3.0

### Baru
- **Dukungan desktop Debian & Ubuntu (`.deb`) (#163).** Menambahkan konfigurasi paket `.deb` (`TahoeTV-linux-amd64.deb`) di `desktop/build.gradle` dan workflow rilis `ubuntu-latest`, dukungan aset `.deb` serta fallback `xdg-open`/Chrome/Chromium `--app` di pemutar web dan pemeriksa pembaruan desktop (`SettingsScreen`, `WebPlayer`), serta kartu unduh & panduan instalasi di situs web, `README`, dan `INSTALL.md`.
- **Tahoe Connect P2–P3, penemuan mDNS otomatis, & manajemen Multi-TV (#88, #37, #158, #160).** Menambahkan penyimpanan `PairedDevices` serta dukungan multi-TV pada aplikasi pendamping HP (`TvDevicesSheet`, ganti nama/hapus perangkat, `TvLink.pairWithInfo`), endpoint manajemen perangkat `/devices` dan `/devices/revoke` di launcher TV (`Companion`), penemuan TV di Wi-Fi via `NsdManager` (`TvDiscovery`), serta endpoint penerima desktop `GET /info` dan `GET/POST /api/connect` berbasis `Protocol` v2 di `IptvServer`.
- **Picture-in-Picture (PiP) HP, gestur ketuk ganda, berbagi saluran, & Lanjut di HP (#63, #88, #159).** Mengaktifkan mode Picture-in-Picture Android pada pemutar Live TV di aplikasi HP (`MainActivity` & `Live`), gestur ketuk ganda untuk mundur/maju 10 detik dan toggle Zoom/Fit, tombol cepat PiP serta Zoom/Fit, tombol berbagi tautan saluran, dan kontrol **Lanjut di HP** (*Continue on Phone*) pada `TvConnectBar` serta `ChannelScreen`.
- **Mode Sederhana, kontrol native TV, & aksesibilitas TalkBack (#90, #64, #34, #156).** Menambahkan setelan `Viewer.simpleMode` di Pusat Kontrol TV untuk membatasi kolom beranda, memperbesar kartu dan tipografi beranda/Live TV, menambahkan overlay nomor saluran besar di tengah layar dengan konfirmasi `OK`/`Enter` instan serta `KEYCODE_DEL`/`KEYCODE_LAST_CHANNEL`, dan melengkapi label TalkBack serta kontrol pemutar HP ramah pembaca layar.
- **Protokol HP ↔ TV v2 & Tahoe Connect P0–P1 (#93, #88, #155).** Menambahkan `Protocol` berversi (ack, keep-alive, dan payload terstruktur) pada `TvLink`, lembar pemilih perangkat target & pil status aktif di aplikasi pendamping HP, serta alih tonton (`watch`/`stop`) dan sinkronisasi status putar.
- **Satu sumber versi rilis, gerbang CI, & roadmap Now/Next/Later (#100, #57, #98, #60).** Mengelola versi dan `versionCode` terpusat dari `gradle.properties` (`tahoe.version`/`tahoe.versionCode`) melalui kode `:core` yang dihasilkan otomatis (`TahoeVersion`), memperketat `pr.yml` dengan pemeriksaan `website/build.sh` serta `:launcher:lintDebug` dan `:companion:lintDebug`, menambahkan job `verify` (tes JVM + validasi tag rilis) sebelum build rilis di `desktop.yml`, mengaktifkan Dependabot Gradle, menyelaraskan `website/Dockerfile` dua tahap dengan `website/build.sh`, serta menata ulang `docs/ROADMAP.md` dan `docs/id/ROADMAP.md` dengan pembagian **Now / Next / Later**, ruang lingkup yang tidak dikerjakan, dan ritme rilis bulanan.
- **Antarmuka dengan bahasa awam & ramah penonton (#65).** Menambahkan glosarium EN/ID/中文 di `docs/brand/BRAND.md`, kunci terjemahan status saluran dan badge `WEB` di `I18n`, mengganti teks teknis di desktop (`Server LIVE & Aktif`, `DRM`/`DASH`/`RELAY`, `relay header`), dasbor web IPTV, pesan pemulihan sumber di TV (`LiveTv.java`), serta panduan izin sambungan TV di HP (`Setup.kt`).
- **Dukungan inti multibahasa & multi-negara (#80, #79, #56).** Menghapus normalisasi hardcoded Indonesia di `Epg.norm`, menambah pencocokan EPG berbasis `tvg-id` (`Epg.byId`), memparameterkan bahasa dan wilayah di `Web` serta `LocalTv`, menyambungkan `TvViewer.zone` untuk jadwal shalat di launcher/desktop/HP, dan menambahkan `I18n` tiga bahasa (English, Bahasa Indonesia, 中文) pada `:core`, desktop, serta aplikasi pendamping HP.
- **Mode demo terprogram & panduan privasi screenshot (#99).** Menambahkan `Demo` (`--demo` / `-Dtahoe.demo=true`) di `:core` dan desktop dengan profil netral (`Alex` / `Rina` / `小林`), daftar saluran serta jadwal contoh tanpa menyentuh preferensi pengguna, mengganti pratinjau `og:image` situs web dari foto pribadi ke ikon brand, serta memperbarui aturan kontribusi di `CONTRIBUTING.md`.
- **Penyelarasan brand & token gerak (#91).** Menambahkan `Brand.tagline(lang)` dalam tiga bahasa, memperbarui deskripsi antarmuka tanpa mengacu pada merek dagang sistem operasi pihak ketiga di README dan situs web, mengekspor variabel CSS `--motion-fast`/`--motion-med`/`--motion-slow` serta mengganti palet warisan dengan `--cyan-deep`/`--lake-deep`.
- **ID saluran stabil lintas rotasi URL (#94).** Menambahkan `M3u.Channel.channelId` (`tvg-id` ternormalisasi atau slug nama bersih), dukungan migrasi favorit pada `Viewer` (`schema = 2`), dan ID rute konsisten di server IPTV desktop.
- **Aset web player bundel lokal tanpa CDN (#81).** `hls.min.js` dan `shaka-player.compiled.js` kini dibundel langsung di `:desktop` dan disajikan dari `/assets/` sehingga pemutar web tetap berjalan di jaringan lokal tanpa internet/CDN eksternal.
- **Situs web bahasa 中文 & peningkatan aksesibilitas (#110).** Menambahkan tombol bahasa 中文 (`zh-Hans`) beserta terjemahan lengkap di `website/`, fallback font CJK, navigasi keyboard pada tab fitur (`ArrowLeft`/`ArrowRight`/`Home`/`End`), serta jeda otomatis karusel saat hover atau fokus keyboard.
- **Kebijakan sumber saluran & tata kelola komunitas (#101, #97).** Menambahkan `docs/SOURCES.md` (aturan siaran gratis/tanpa DRM dan kebijakan penghapusan 7 hari dalam tiga bahasa), `MAINTAINERS.md`, `.github/FUNDING.yml`, serta templat PR berbahasa Inggris.

### Perbaikan
- **Modularisasi `Home.java` & `IptvServer.kt` serta penyelarasan templat issue & dokumentasi (#95, #44, #160, #161, #162).** Memisahkan templat HTML/JS `/watch` dan dasbor `/` ke `ServerPages.kt`, handler stream relay HLS/DASH, EPG cache, dan rekaman DVR ke `ServerRelay.kt`, kendali remote companion, timer tidur, serta tool asisten ke `RemoteController.java`, mengekstrak logika kolom, batas fokus, dan navigasi beranda ke model murni teruji unit (`DockGrid`), menonaktifkan issue kosong dan merapikan templat issue GitHub (`config.yml`, `channel.yml`, `feature_request.yml`), memperjelas alur instalasi pembaruan di `README.md`/`README.id.md`, serta menetapkan target respons 7 hari di `SECURITY.md`.
- **Rantai alarm adzan standby & pengerasan PIN Profil Anak (#43, #46, #154).** Menambah cache jadwal shalat hari ini & esok di `Prayer` agar pergantian tengah malam langsung menjadwalkan Subuh berikutnya lewat alarm `00:05`, retry bertingkat (`5m`/`15m`/`60m`), `goAsync()`, serta `MediaPlayer.setWakeMode`; menerapkan penguncian eksponensial (`2s -> 30s -> 300s`) saat PIN Profil Anak salah dan menonaktifkan cadangan (`android:allowBackup="false"`) pada launcher dan aplikasi HP.
- **Penyelarasan pembaruan dependensi Actions & build (#153).** Memperbarui dependensi GitHub Actions dan pustaka Kotlin/Compose sesuai antrean Dependabot.
- **Sinkronisasi HP ↔ TV tahan putus & penggabungan konfigurasi (#111, #96, #107).** Menambahkan nomor revisi dan penggabungan delta `Viewer.diff`/`applyPatch` (mempertahankan favorit TV ketika wilayah diperbarui dari HP) beserta konfirmasi sinkronisasi setelah onboarding HP, antrean pesan offline terbatas (`TvLink`) dan instans bersama (`TvLink.shared`), penjaga henti reconnect di layanan pendamping (`Sync`), batas tunggu 2 detik `/apps` di TV (`Companion`), serta pembacaan/penulisan snapshot yang aman di server IPTV desktop (`IptvServer`).
- **Penyimpanan cache status saluran yang atomik (#106).** Memulihkan `SourceHealth` per baris bila ada entri rusak dan menyinkronkan penulisan lewat file sementara atomik agar cache status saluran tidak korup saat penulisan paralel.
- **Performa panduan TV, filter daftar saluran, & cache gambar (#108, #109).** Menunda inflasi baris panduan TV di `LiveTv.java` dengan render bertahap (`ROW_WINDOW = 60`, `ROW_STEP = 40`) dan pembaruan satu baris di tempat, mememoisasi pencarian serta penyaringan saluran di HP dan desktop agar tidak terseret pembaruan waktu 30 detik, membatasi cache bitmap jaringan di HP (8 MB `LruCache`) dan desktop (16 MB LRU sinkron), serta menurunkan skala decoding bitmap berlebih (`inSampleSize`) di HP dan TV (`Avatar.java`).
- **Ketahanan pemutar desktop & relay HLS (#75).** Mengalihkan `HlsProxy.open` ke `Web.openFollowingRedirects` agar pengalihan lintas domain dengan header khusus berjalan lancar, menambahkan `HlsProxy.trimDiscontinuity` untuk memangkas segmen pra-rol sebelum `#EXT-X-DISCONTINUITY` yang sering membuat JavaFX macet, dan menambahkan fallback otomatis satu kali ke `WebPlayer` saat siaran live terverifikasi atau kodek tak didukung gagal di JavaFX.
- **Dukungan pengalihan lintas protokol http ↔ https (#105).** Menambahkan `Web.openFollowingRedirects` (hingga 5 hop, mendukung `Location` relatif dan perpindahan skema `http`/`https`) di `:core` untuk `Web`, `HlsProbe`, `Sources`, dan `HlsRecorder`.
- **Pengamanan alur CI rilis dan dependensi aksi (GHSA-cp6v-7p8f-hpvx).** Mengunci semua third-party GitHub Actions ke commit SHA permanen, menambahkan konfigurasi Dependabot mingguan untuk pembaruan Actions otomatis, serta membatasi akses rahasia penandatanganan keystore rilis hanya pada environment rilis (tag versi resmi atau branch main).
- **Pengamanan link HP ↔ TV Companion (GHSA-34j8-5cp5-rcmv).** Membatasi ukuran body endpoint pairing `/pair` maksimal 1 KB sebelum parsing guna mencegah serangan penghabisan memori/penyimpanan TV, mengalihkan pengiriman token autentikasi dari query parameter URL ke header HTTP `Authorization: Bearer` / handshake WebSocket, serta menyediakan fungsi pencabutan token (`revoke`).
- **Pengamanan server IPTV desktop (GHSA-x8v7-r42c-7qqj).** Membatasi CORS hanya untuk origin lokal tepercaya, memvalidasi header Host terhadap alamat lokal komputer guna mencegah serangan DNS rebinding, menerapkan Content-Security-Policy (CSP) serta sanitasi DOM (textContent) pada dasbor pemutar, dan melindungi URL serta kunci DRM pribadi agar tidak terekspos ke halaman web pihak ketiga.
- **Verifikasi ukuran dan checksum pembaruan aplikasi OTA (#45).** Pengunduhan pembaruan di TV, ponsel, dan desktop kini memeriksa integritas ukuran unduhan terhadap header `Content-Length` (menghapus file `.part` dan membatalkan jika koneksi terputus di tengah jalan), mendukung resolusi pengalihan (redirect) URL relatif, memverifikasi hash SHA-256 dari aset rilis, serta menerbitkan `SHA256SUMS` di alur rilis GitHub.
- **Launcher release-signed di installer desktop (#92).** Memperbaiki alur CI build desktop (`desktop.yml`) agar mendekode keystore rilis sebelum mem-bundle `launcher-release.apk` ke dalam installer desktop (DMG & MSI), sehingga APK launcher yang dikirimkan ke TV selalu ditandatangani release key resmi (bukan debug key).
- **Hapus data pribadi pemilik dari nilai default publik (#78).** Menghapus nama pribadi, URL foto avatar, kota, dan koordinat geografis dari nilai bawaan launcher dan aplikasi desktop agar privasi pemilik terjaga dan seluruh data lokasi diatur murni via onboarding pengguna.
- **Legenda tombol warna merah remote (#103).** Memperbaiki legenda di banner OSD Live TV: tombol merah fisik remote kini tertulis jelas sebagai penanda siaran rekaman / "Bukan live" (sesuai aksi tombol merah fisik `PROG_RED`), sedangkan tombol `↩` (Back) tetap menjadi petunjuk untuk keluar siaran.
- **Arah ganti saluran CH+/CH− (#102).** Tombol CHANNEL UP (CH+) di remote fisik TV dan tombol rocker CH atas di remote HP kini menaikkan nomor saluran (saluran berikutnya), dan CHANNEL DOWN (CH−) / rocker bawah menurunkan nomor saluran. Tombol arah D-pad ▲/▼ di TV tetap berfungsi alami sesuai daftar saluran (▲ ke item sebelumnya di atas, ▼ ke item berikutnya di bawah).
- **Penyempurnaan tampilan siaran tidak tersedia (Slate #114).** Teks status OSD dan banner TV disembunyikan agar tidak menutupi slate saat saluran gagal. Alasan kegagalan kini melacak siaran rekaman (`sawRecording`) secara akurat di TV dan desktop. Tata letak disederhanakan agar lebih tenang: pesan utama berukuran besar, dua bahasa lainnya ditampilkan dalam baris statis yang tenang tanpa animasi berkedip, teks status 'Mencoba lagi otomatis…' menggantikan hitungan detik, petunjuk remote TV disajikan sebagai tombol kapsul (pill) dengan glif yang jelas, target sentuh tombol HP diperbesar minimal 48 dp, dan judul laporan masalah disesuaikan dengan bahasa pilihan.
- **Streaming parser panduan acara EPG mencegah kehabisan memori (#104).** Pengunduhan dan pembacaan XMLTV kini dilakukan secara streaming langsung dari koneksi jaringan HTTP (mendukung kompresi gzip) tanpa memuat seluruh teks XML ke memori. Panduan disaring hanya untuk saluran yang ada di daftar putar serta rentang waktu yang relevan (-6 jam sampai +24 jam), deskripsi panjang dipotong maksimal 160 karakter, dan batas aman diterapkan agar perangkat seperti Android TV stick 1 GB dan ponsel tidak mengalami crash out-of-memory saat memuat panduan berukuran besar.

## 3.2.0

### Baru
- **Tampilan "siaran tidak tersedia" (#76).** Saat semua sumber sebuah saluran gagal, TV, HP, desktop, dan Web Player menampilkan slate Tahoe dengan permintaan maaf dalam **tiga bahasa sekaligus** (Indonesia, English, 中文; bahasa pilihanmu paling atas) beserta alasannya. Tahoe terus mencoba lagi otomatis setiap 30 detik (sampai ±10 menit) dan langsung kembali ke siaran begitu ada sumber yang hidup. Tombolnya: **Coba lagi**, **Saluran berikutnya**, dan di HP layar penuh juga **Laporkan saluran**. Di TV: OK untuk coba lagi, ▼ untuk saluran berikutnya.
- **Onboarding lengkap di HP dan desktop (#77).** Saat pertama dibuka (atau lewat **Wilayah & bahasa** → Ubah), Tahoe menanyakan 10 langkah, dimulai dari bahasa:
  1. **Bahasa:** English, Bahasa Indonesia, atau 中文（简体）.
  2. **Negara tempat tinggal.**
  3. **Kota** untuk cuaca dan jadwal shalat (dicari otomatis; boleh dilewati).
  4. **Zona waktu:** otomatis dari kota, atau pilih sendiri. Dipakai jam dan jadwal shalat di desktop (jadwal acara menyusul).
  5. **Jadwal shalat:** tampil atau tidak (bawaan sesuai negara) dan metode perhitungannya (Kemenag, JAKIM, MUIS, MWL, ISNA, Umm al-Qura, Diyanet, dll.). Di TV, mematikannya juga menghentikan adzan.
  6. **Negara saluran:** boleh lebih dari satu.
  7. **Kategori** yang ingin ditonton.
  8. **Favorit awal.**
  9. **Urutan favorit.**
  10. **Ringkasan.**

  Hasilnya langsung dipakai TV Live: kategori pilihan yang tampil (favorit selalu tetap tampil), dan favorit muncul paling depan sesuai urutan.
- **Onboarding juga di TV (#77).** Saat pertama menyala, launcher menanyakan 10 langkah yang sama, dengan baris besar yang mudah dipilih memakai remote. Untuk mengurutkan favorit: OK untuk mengangkat, ▲ ▼ untuk memindah, OK lagi untuk menaruh. Bisa dibuka lagi dari Pusat Kontrol → **Wilayah & bahasa**.
  - Lebih mudah dari HP: pilihan onboarding di HP yang sudah dipasangkan langsung dikirim ke TV, dan TV melewati onboarding-nya sendiri.
  - TV Live di TV memakai negara saluran, kategori, dan urutan favorit pilihan.
  - Jadwal shalat bisa dimatikan dan memakai metode pilihan (sebelumnya selalu Kemenag RI).
  - TV yang sudah diatur sebelumnya (kota dari app HP) tidak ditanya lagi. Teks onboarding tersedia dalam tiga bahasa; teks aplikasi lainnya menyusul (#56).

- **Saluran untuk semua negara (#71, tahap 1).** Saat pertama dibuka, app HP dan desktop menanyakan **bahasa** lalu **negara** (disarankan dari setelan perangkat, nama negara dalam bahasa yang dipilih). Daftar saluran dan jadwal acara mengikuti negara itu: Indonesia tetap dengan sumber pilihannya, negara lain memakai daftar per negara dari iptv-org dan jadwal dari epg.pw. Ganti kapan saja: HP lewat kartu **Wilayah & bahasa** di Beranda, desktop lewat Setelan → Wilayah & bahasa. "Dekat kamu" hanya muncul untuk Indonesia. Teks aplikasi lainnya masih berbahasa Indonesia (terjemahan: #56); TV ikut lewat onboarding di atas.

### Perbaikan
- **Desktop: saluran yang servernya "hidup tapi kosong" tidak lagi ditunggu 20 detik.** Sebagian sumber menjawab dengan halaman HTML (mis. Metro TV) atau playlist utama yang hidup sementara semua kualitasnya ditolak (403/404). Dulu sumber seperti ini tetap ditandai LIVE dan pemutar menunggu sampai habis waktu; sekarang langsung dianggap mati dan pindah ke sumber cadangan, di TV, HP, dan desktop (#75).
- **Kualitas yang mati dilewati.** Server IPTV desktop (Web Player Windows, VLC/TiviMate di LAN) membuang varian kualitas yang tidak menjawab. Pemutar macOS melakukan hal yang sama untuk sumber yang lewat relay, dan otomatis memakai relay bila varian pertama sumber itu mati, sehingga tidak berhenti di varian yang rusak.
- User-Agent bawaan untuk permintaan siaran kini sama di TV, HP, pengecekan sumber, relay desktop, dan server IPTV (`TahoeTV/<versi>`); sumber yang meminta User-Agent sendiri tetap memakai miliknya. Pemutar desktop yang memutar langsung (tanpa relay) masih memakai User-Agent bawaan Java.

### Diketahui
- Tombol **CH+** di remote masih pindah ke nomor saluran sebelumnya (dan CH− ke berikutnya); diperbaiki di rilis berikutnya (#102).
- Saluran dengan audio MP2/AAC-LATM atau iklan sisipan rapat belum bisa diputar di pemutar desktop macOS (#75).
- Teks aplikasi di luar onboarding dan layar "siaran tidak tersedia" masih berbahasa Indonesia (#56).

## 3.1.0

### Perbaikan
- **Windows: siaran tidak bisa ditonton sama sekali.** Pemutar desktop (JavaFX) gagal memutar siaran HLS di Windows 10/11 ("Could not create player!"), jadi tidak ada satu saluran pun yang tayang, dan jendela pemutar bisa macet. Di Windows, saluran sekarang diputar di **Web Player** dalam satu jendela Edge mode aplikasi (tanpa tab dan address bar; bila Edge tidak ada, di browser bawaan) memakai hls.js lewat relay server Tahoe, yang ikut mengirim header yang dibutuhkan sumber dan pindah ke sumber cadangan sendiri. Jendela itu mengikuti app: ganti saluran memakai jendela yang sama, **Stop** menghentikannya, dan tombol ◀ ▶ (atau ↑ ↓) di pemutar mengganti saluran. Saluran DASH/DRM tetap lewat Web Player di dashboard server. macOS tetap memakai pemutar bawaan.
- **Server IPTV desktop berisi 0 saluran.** Server dulu hanya membaca file playlist lokal, sehingga dashboard web, playlist LAN untuk TV/HP/VLC, dan Web Player kosong bagi hampir semua pengguna. Sekarang server memuat daftar yang sama dengan TV Live: ±1.000 saluran bawaan, atau playlist Anda sendiri bila sudah diatur (dimuat ulang saat setelan playlist berubah).
- **Uji mandiri desktop** (`Tahoe TV --selftest`): memeriksa internet, daftar saluran, server, dan pemutar tanpa membuka jendela. Workflow "Desktop selftest" (manual, atau di branch `windows-*`) menjalankannya pada app terpaket di Windows dan macOS, dan gagal bila langkah wajib gagal (pemutaran JavaFX di Windows hanya dicatat sebagai info).

### Baru
- **Kualitas video dan latensi siaran** di HP, TV, dan desktop:
  - **Kualitas:** Otomatis, 1080p, 720p, 480p (batas tertinggi; kalau siaran tidak punya, dipakai yang terdekat di bawahnya).
  - **Latensi:** Rendah (±8 detik di belakang siaran), Standar (±20 detik), atau Stabil (±35 detik, paling sedikit jeda).
  - Tempat mengatur: HP lewat ⚙ di pemutar, TV lewat Pusat Kontrol (◀ ▶), desktop lewat Setelan → TV Live.
  - Di macOS kualitas diterapkan lewat proxy pemutar; latensi diatur otomatis oleh pemutar bawaan.
- **Tampilan baru app HP** (terinspirasi Mochy Music, #60):
  - **Warna:** latar gelap hangat, dan warna aplikasi mengikuti logo saluran yang sedang ditonton.
  - **Navigasi:** tab bar berbentuk pil yang melayang.
  - **Beranda:** hero besar "Lanjut nonton", rak kartu persegi (Terakhir ditonton, Favorit), chip kategori, dan kartu angka.
  - **Mini-player:** siaran tetap jalan saat pindah tab; ⏯, saluran berikutnya, dan ✕ ada di mini-player di atas tab bar.
  - **Halaman saluran:** logo bulat, nama besar, Tonton + ♥, acara yang sedang tayang, jadwal berikutnya, dan status siaran dalam bahasa sehari-hari.
  - **Pemutar:**
    - kontrol besar ⏪30 ⏯ ⏩30 yang tersembunyi sendiri setelah 3 detik (ketuk untuk menampilkan);
    - badge format siaran (mis. "720p · H.264 · AAC");
    - kolom cari berbentuk pil.
- **Proyek internasional (#71):** README, dokumentasi, dan situs [tahoe.kousozo.tech](https://tahoe.kousozo.tech) kini dalam bahasa Inggris dan Indonesia, lengkap dengan screenshot beranimasi dan daftar kontributor. Saluran untuk semua negara serta pilihan bahasa + negara saat setup awal sedang dikerjakan.
- **Saluran favorit di HP:** tekan ♥ di pemutar atau halaman saluran; muncul di Beranda dan sebagai chip "♥ Favorit" di Live.

## 3.0.2

### Keamanan
- **Pairing HP ↔ TV lebih aman:** kode 6 digit kini kedaluwarsa setelah 10 menit, dan beberapa kode salah berturut-turut membuat pairing dikunci sementara (waktunya bertambah tiap kali). Tekan **OK** di layar Hubungkan HP untuk kode baru dan membuka kunci.
- **Server IPTV desktop** (aplikasi dan `tools/iptv_server.py`) hanya meneruskan alamat siaran yang ia tulis sendiri ke playlist, dan dashboard web tidak lagi menampilkan teks dari playlist sebagai HTML.

### Perbaikan
- `tools/iptv_server.py`: setiap respons error (404/403/502) dulu membuat server memutus koneksi tanpa jawaban; sekarang dijawab dengan benar.
- **Desktop: hanya sekitar seperempat saluran yang terdeteksi LIVE.** Pengecekan status semua saluran dihentikan paksa setelah ±10 detik, padahal butuh sekitar setengah menit. Sekitar tiga perempat saluran tidak pernah mendapat status: tertahan di "Memeriksa koneksi…", hilang dari filter LIVE, dan pemutar tidak tahu sumber mana yang hidup. Sebagian hasil juga hilang karena ditulis bersamaan dari banyak thread. Sekarang setiap saluran selesai dicek: di Mac uji, saluran dengan sumber LIVE naik dari 240 menjadi 732 dari 942.
- **Desktop: playlist terkompresi.** Beberapa server siaran, di antaranya CNBC/detik untuk Trans TV dan Trans7, mengirim playlist dalam bentuk terkompresi (gzip) walau tidak diminta. Pemutar TV dan HP membukanya otomatis, tetapi app desktop membacanya mentah. Akibatnya playlist rusak: saluran gagal diputar dan ditandai OFFLINE. Sekarang playlist dibuka dengan benar di pemutar desktop, pengecek status, server IPTV LAN, dan perekam.
- **Header Referer/Origin bertanda kutip** dari playlist (misalnya `"https://20.detik.com/"`) kini dikirim tanpa tanda kutip, sehingga server tidak lagi menolak sumber tersebut.


## 3.0.1

> **Rilis stabil pertama seri 3.0.** Selain yang di bawah, versi ini juga berisi semua isi 3.0.0 (beta): profil Anak dengan PIN, rekaman acara di desktop, perbaikan siaran Trans7 yang berulang dan layar hitam di desktop, loading baru, tunda siaran langsung, dan sambung HP lewat QR.

### Baru
- **Dekoder FFmpeg (TV & HP):** saluran yang suaranya memakai AC-3/Dolby Digital, E-AC-3, DTS, atau MP2 kini tetap bersuara walau dekoder bawaan perangkat tidak mendukungnya. FFmpeg baru dipakai setelah dekoder bawaan menolak, jadi saluran yang sudah lancar tidak berubah. Hanya audio; format video tetap memakai dekoder perangkat. APK hanya berisi pustaka ARM (TV stick dan HP) dan terkompresi: APK TV naik sekitar 1,5 MB, APK HP sekitar 3 MB karena ikut membawa APK TV untuk fitur pasang ke TV.
- **Kirim log:** untuk melaporkan saluran yang gagal diputar atau aplikasi yang tertutup sendiri.
  - HP: Remote → **Kirim log** mengirim log HP sekaligus log TV yang tersambung lewat WhatsApp, email, dan sejenisnya.
  - TV: Pusat Kontrol → **Kirim log** menandai momen masalah di log; HP yang sedang membuka Remote langsung menawarkan pengiriman.
  - Desktop: Setelan → Bantuan → **Simpan & salin log** (file di Downloads + clipboard) dan **Laporkan di GitHub**.
  - Isinya catatan pemutar (saluran, sumber, dekoder, error) dan crash. Alamat siaran dicatat tanpa token, kunci, atau kata sandi.
- **Atur ulang PIN Anak dari HP:** lupa PIN? Di HP yang sudah dipasangkan dengan TV: Remote → **PIN Anak**, masukkan PIN baru dua kali. PIN lama tidak diperlukan; HP yang sudah dipasangkan menjadi buktinya.

### Perbaikan
- Tes server IPTV desktop memakai playlist uji sendiri, tidak lagi gagal saat `koutv.m3u` tidak ada.

## 3.0.0

> **Beta:** rilis uji coba. Laporkan masalah di GitHub Issues sebelum versi ini dijadikan rilis stabil.

### Perbaikan
- **Siaran rekaman / "siaran kemarin yang berulang"** (misalnya Trans7): sumber yang playlist-nya sudah selesai (`ENDLIST`/VOD) atau segmen terbarunya bertanggal lama kini terdeteksi dan dilewati, di TV, HP, dan desktop, lalu pindah ke sumber cadangan. Sebelumnya cukup "menjawab 200" untuk dianggap LIVE. Jika ada sumber yang tidak terdeteksi otomatis: TV tahan **OK** (atau tombol merah) dan desktop tombol **⚑ Bukan live** untuk melewatinya. Salah tandai? Saat saluran tak bisa diputar, tahan OK lagi (TV) atau **Pulihkan sumber yang ditandai** (desktop).
- **Desktop, layar hitam di Live TV:** pemutar tidak lagi menganggap "sedang memutar" hanya karena ada track suara; gambar hitam terus-menerus atau stream tanpa gambar terdeteksi, sumber berikutnya dicoba, dan jika semua gagal muncul pilihan **Buka di Web Player**.
- **Desktop, tidak bisa pindah saluran:** pemutar lama dilepas di latar sehingga tidak menahan saluran baru, dan satu klik pada kartu saluran langsung memindah saluran saat pemutar terbuka.

### Baru
- **Profil Anak dengan PIN (TV):** kartu ketiga **Anak** di layar "Siapa yang menonton?". Saat pertama dipilih, orang tua membuat PIN 4 angka (diketik dengan tombol arah, karena remote Mi tidak punya tombol angka). Di profil Anak, Live TV dan Jadwal TV hanya menampilkan saluran **Anak & Animasi** dan **Dokumenter**, dan hanya aplikasi yang diizinkan yang muncul (bawaan: Live TV dan YouTube Kids). Asisten, pairing HP, Rumah, Setelan, dan menu aplikasi (sematkan/uninstall) disembunyikan, dan perintah "setelan" dari HP diabaikan. Pindah ke profil lain (Pusat Kontrol → **Ganti profil**, atau saat menyalakan TV) meminta PIN; setelah salah memasukkan PIN ada jeda 2 detik. Atur PIN dan aplikasi yang boleh dibuka di profil Saya: Pusat Kontrol → **Profil Anak**.
- **Rekaman acara (desktop):** di TV Live, tekan **Rekam acara ini** untuk acara yang sedang tayang (sampai selesai, +2 menit), atau ikon ○ di daftar "Berikutnya" untuk menjadwalkan acara nanti (mulai 1 menit lebih awal). Menu baru **Rekaman** berisi daftar terjadwal, sedang merekam, dan selesai, dengan tombol Putar, Hentikan, Batalkan, dan Hapus. File disimpan di `~/Movies/Tahoe TV` (Windows: `Videos`). Perekaman dimulai dari ujung live, mencoba sumber cadangan bila sumber gagal, dan menolak siaran terenkripsi. Rekaman berjalan selama app desktop terbuka.
- **Server IPTV:** `GET /api/recordings` (daftar, untuk perangkat mana pun di LAN) dan `/recordings/<id>` (file rekaman dengan dukungan Range, jadi bisa ditonton dan di-seek dari TV/HP/VLC). Menjadwalkan, menghentikan, dan menghapus rekaman (`POST`/`DELETE /api/recordings`) hanya diterima dari komputer itu sendiri.
- **Loading ala Apple TV / Netflix** di TV, HP, dan desktop: logo (HP: inisial) dan nama saluran dengan spinner 12 garis; tidak ada lagi teks "Mencoba sumber cadangan…".
- **Tunda siaran langsung (TV & HP):** ⏪/⏩ 30 detik di dalam jendela siaran, jeda, dan kembali ke live. Di TV tombol media (Play/Pause, Rewind, Fast Forward) bekerja; label LIVE berubah jadi "⏪ -1 mnt" saat tertinggal.
- **Dekoder cadangan** di TV dan HP: jika dekoder utama menolak sebuah stream, dekoder lain dicoba sebelum sumber dianggap gagal.
- **Server IPTV (desktop dan `tools/iptv_server.py`):** `/api/health` (live / rekaman / basi / mati per saluran), `?live=1` pada playlist dan `/api/channels` untuk menyembunyikan rekaman dan saluran mati, serta cache EPG 6 jam.
- **Sambungkan HP lewat QR:** pindai QR di TV (Pusat Kontrol → HP) dengan kamera HP, pilih Tahoe TV, dan app langsung tersambung dan membuka Remote. Tidak perlu lagi mengetik alamat dan kode.
- **Cari saluran atau acara** (HP & desktop): pencarian kini juga mencocokkan jadwal acara, misalnya "bola", "berita", atau judul acara, dan menampilkan acaranya sedang tayang atau pukul berapa.

## 2.9.5
- **Remote HP tidak lagi force close** saat koneksi ke TV terputus (misalnya TV masuk standby atau Wi-Fi tersendat) ketika tombol ditekan, saat menyambung ulang, atau saat meneruskan notifikasi/musik.
- **Lebih sedikit buffering di Live TV** (TV & HP): siaran diputar sekitar 20 detik di belakang siaran langsung (sebelumnya ~12 detik), jadi potongan video yang lambat dari server (misalnya Trans7) tidak langsung membuat siaran berhenti. Saluran yang servernya hanya menyimpan sedikit video (misalnya Trans TV, 9 detik) tetap bisa sesekali buffering.

## 2.9.4

### Perbaikan
- **Siaran tidak lagi memuat ulang dan mundur ~15 detik** setelah sekitar satu menit menonton (TV, HP, desktop). Saat tersendat, siaran lanjut dari posisi yang sama; buffering biasa diberi waktu 30 detik, dan jeda tidak lagi dianggap macet.
- **HP & tablet:** layar penuh benar-benar penuh, memutar HP ke landscape langsung layar penuh, dan memutar layar tidak lagi kembali ke Beranda.
- **Aksesibilitas HP:** tombol pemutar menyebut fungsinya, pesan memuat/gagal dibacakan TalkBack.

### Adzan
- Saat adzan berbunyi, Live TV, YouTube, dan musik **dijeda**, lalu lanjut setelah doa selesai.
- **Suara adzan asli bawaan**: adzan Subuh khusus untuk waktu Subuh, adzan Masjid Mesir untuk waktu shalat lainnya, lalu **doa sesudah adzan**. File yang diunggah dari HP tetap bisa menggantikannya.
- Panel Shalat & adzan punya dua tombol tes: adzan biasa dan adzan Subuh.

### Live TV
- **Favorit**: tekan ▶ pada saluran di daftar untuk menambah/menghapus. Favorit dan **saluran yang terakhir ditonton** tampil paling atas.
- **Titik hidup/mati** di setiap saluran, dari pengecekan server.
- **Saluran sebelumnya**: tombol LAST di remote TV, atau ⟲ di remote HP.
- **Pengingat acara**: tekan Menu pada saluran di daftar untuk diingatkan saat acara berikutnya mulai. Jika Live TV sedang terbuka, langsung pindah ke saluran itu.

### Timer tidur
- TV masuk standby setelah 15/30/60/90/120 menit, dengan peringatan 1 menit sebelumnya. Atur dari Pusat Kontrol (◀ ▶) atau remote HP.

## 2.9.3

### Lebih cepat
- **Saluran langsung tayang.** Saat aplikasi dibuka, semua server IPTV dicek di latar (hasilnya disimpan 15 menit). Saat pindah saluran, sumber yang sudah diketahui hidup dan paling cepat langsung diputar, tanpa menunggu sumber mati gagal dulu. Saluran yang sedang ditonton dan tetangganya dicek lebih dulu.
- **Animasi saat memuat** di TV, HP, dan desktop: logo saluran dengan cincin yang berputar, bukan layar hitam.

### Remote HP lengkap
- Tombol **power**: TV masuk standby. (Menyalakan lagi tetap pakai remote TV, karena banyak TV mematikan Wi-Fi saat standby.)
- **Slider volume** dengan angka % yang mengikuti volume TV.
- **Nomor saluran** 0–9 (juga dari remote TV): ketik nomor, Live TV pindah setelah 1,5 detik.
- **Ketik ke TV**: teks dari keyboard HP masuk ke kolom yang dipilih di TV (misalnya pencarian YouTube).
- Remote HP menampilkan saluran yang sedang diputar di TV.

### Pembaruan dalam aplikasi
- **OTA**: TV, HP, dan desktop memberi tahu jika ada versi baru dan bisa memasangnya langsung (TV: Pusat Kontrol → Tentang).
- **Tentang** & **catatan rilis** di semua aplikasi.

## 2.9.2
- Live TV tidak lagi bolak-balik "Saluran ini sedang tidak bisa diputar": sumber yang tersendat sebentar disambung ulang.
- Remote HP berfungsi di semua aplikasi, dan menyambung ulang otomatis.
- APK ditandatangani dengan satu kunci rilis, jadi versi berikutnya bisa diperbarui langsung.
- Brand baru: logo, ikon, banner TV, font Outfit.

## 2.9.1
- Identitas brand dan design system (token bersama di `core/Brand.kt`, `docs/brand/`).

## 2.9.0
- Akses saluran multi-platform (Android TV, HP, Mac, Windows) dan installer lengkap.
