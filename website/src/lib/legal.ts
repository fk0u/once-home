// The legal pages (privacy, terms, about) for every ONCE app and this website, in Indonesian and English.
// Kept in one place so the website, the repository copies (docs/legal) and the in-app summaries say the same thing.
// When the apps start sending or storing something new, update the privacy section here first.

export type Para = { id: string; en: string };
export type Section = { h: Para; p: Para[]; list?: Para[] };
export type Doc = { title: Para; lead: Para; sections: Section[] };

export const UPDATED = { id: "29 Desember 2026", en: "29 December 2026" };
export const CONTACT_URL = "https://github.com/fk0u/once-home/issues/new/choose";

export const PRIVACY: Doc = {
  title: { id: "Kebijakan Privasi", en: "Privacy Policy" },
  lead: {
    id: "Kebijakan ini berlaku untuk semua aplikasi ONCE (ONCE Home dan ONCE Live di Android TV, aplikasi HP dan tablet, aplikasi macOS, Windows dan Linux, aplikasi LG webOS), server ONCE, dan situs once.kousozo.tech. Singkatnya: ONCE tidak menampilkan iklan, tidak menjual data, dan bisa dipakai tanpa akun.",
    en: "This policy covers every ONCE app (ONCE Home and ONCE Live on Android TV, the phone and tablet app, the macOS, Windows and Linux apps, the LG webOS app), the ONCE server and the once.kousozo.tech website. In short: ONCE shows no ads, sells no data and works without an account.",
  },
  sections: [
    {
      h: { id: "Siapa kami", en: "Who we are" },
      p: [{
        id: "ONCE (One Calm Experience) adalah perangkat lunak sumber terbuka berlisensi GPL-3.0 yang dibuat oleh kousozo di Indonesia. Kode lengkapnya bisa dibaca siapa saja di GitHub (fk0u/once-home), jadi semua yang dijelaskan di sini bisa diperiksa sendiri.",
        en: "ONCE (One Calm Experience) is open-source software under the GPL-3.0 licence, made by kousozo in Indonesia. All of its code is public on GitHub (fk0u/once-home), so anything described here can be checked.",
      }],
    },
    {
      h: { id: "Data yang dikirim aplikasi secara otomatis", en: "What the apps send on their own" },
      p: [{
        id: "Supaya kami tahu berapa perangkat yang memakai ONCE dan bisa memperbaiki masalah, aplikasi mengirim data teknis ini ke server ONCE:",
        en: "So we know how many devices use ONCE and can fix problems, the apps send this technical data to the ONCE server:",
      }],
      list: [
        { id: "ID perangkat acak yang dibuat oleh aplikasi sendiri. ID ini bukan nomor seri, IMEI, alamat MAC atau ID iklan, dan hilang jika aplikasi dihapus.", en: "A random device ID made by the app itself. It is not a serial number, IMEI, MAC address or advertising ID, and it goes away if the app is removed." },
        { id: "Model perangkat, versi Android atau sistem operasi, arsitektur prosesor, versi aplikasi, dan jenis aplikasi (TV, HP, desktop).", en: "Device model, Android or OS version, processor architecture, app version and which app it is (TV, phone, desktop)." },
        { id: "Bahasa dan negara yang Anda pilih di aplikasi.", en: "The language and country you chose in the app." },
        { id: "Laporan error dan crash (pesan error dan log teknis), agar masalah bisa diperbaiki. Log tidak berisi kata sandi atau isi pesan Anda. Laporan crash bisa dimatikan di pengaturan aplikasi.", en: "Error and crash reports (the error message and a technical log) so problems can be fixed. Logs do not contain passwords or your messages. Crash reports can be turned off in the app's settings." },
      ],
    },
    {
      h: { id: "Berbagi yang sedang diputar (hanya kalau Anda nyalakan)", en: "Sharing what's on (only if you turn it on)" },
      p: [{
        id: "Di pengaturan aplikasi TV, HP, dan desktop ada sakelar \"Bagikan yang sedang diputar ke tim ONCE\". Sakelar ini mati kecuali Anda menyalakannya. Selama menyala, aplikasi mengirim keadaan saat itu saja: nama saluran yang sedang diputar, atau bahwa ONCE sedang memutar rekaman, menampilkan kiriman dari HP, dibuka, atau tidak di depan. Server juga menyimpan alamat IP Anda serta kota dan negara yang diperkirakan dari alamat itu. Perkiraan ini dihitung di server kami sendiri. Data ini hanya dilihat pengelola ONCE untuk mencari dan memperbaiki masalah.",
        en: "The TV, phone and desktop apps have a switch in their settings, \"Share what's on with the ONCE team\". It is off unless you turn it on. While it is on, the app sends only the present state: the name of the channel that is on, or that ONCE is playing a recording, showing something sent from a phone, open, or not in front. The server also keeps your IP address, and the city and country estimated from it. The estimate is made on our own server. Only the people who run ONCE see this, to find and fix problems.",
      }],
      list: [
        { id: "Hanya keadaan terakhir yang disimpan, bukan riwayat. Nama saluran dihapus dari server setelah sekitar 15 menit tanpa kabar, alamat IP dan kota setelah 7 hari.", en: "Only the latest state is kept, never a history. The channel name is removed from the server after about 15 minutes without news, the IP address and city after 7 days." },
        { id: "Tidak ada yang dikirim selama profil Anak dipakai.", en: "Nothing is sent while the Kids profile is in use." },
        { id: "Mematikan sakelar menghapus data ini dari server.", en: "Turning the switch off deletes this data from the server." },
      ],
    },
    {
      h: { id: "Akun ONCE (opsional)", en: "ONCE account (optional)" },
      p: [{
        id: "Akun tidak wajib. Kalau Anda membuat akun, kami menyimpan email, kata sandi dalam bentuk hash (scrypt, bukan teks asli), nama profil, foto profil, wallpaper, dan pilihan tampilan, agar sama di HP dan TV. Profil dan gambar dienkripsi (AES-256-GCM) di server. Enkripsi ini dilakukan di sisi server, jadi pengelola server secara teknis bisa membukanya. Akun dan datanya bisa dihapus kapan saja dengan meminta lewat kontak di bawah.",
        en: "An account is optional. If you make one, we keep your e-mail, your password as a hash (scrypt, never the plain text), profile name, profile photo, wallpaper and display choices, so they match on your phone and TV. Profiles and pictures are encrypted (AES-256-GCM) on the server. This is server-side encryption, so whoever runs the server can technically read it. You can have the account and its data deleted at any time through the contact below.",
      }],
    },
    {
      h: { id: "Data yang tetap di perangkat Anda", en: "What stays on your device" },
      p: [{
        id: "Riwayat tontonan, saluran favorit, profil Anak dan PIN-nya, rekaman, pengingat acara, dan sebagian besar pengaturan disimpan hanya di perangkat Anda. Semuanya tidak dikirim ke kami. Satu-satunya pengecualian adalah saluran yang sedang diputar, itu pun hanya kalau Anda menyalakan sakelar berbagi di atas. Pemasangan dan remote lewat HP berjalan langsung di jaringan rumah Anda, antara HP dan TV. Begitu juga transmisi layar: layar HP, dan suara aplikasinya kalau Anda mengizinkan, dikirim terenkripsi hanya ke TV Anda, dan tidak disimpan di mana pun. Kalau Anda menyalakan izin aksesibilitas ONCE di TV, ONCE menekan tombol, menggerakkan kursor, dan mengetik di aplikasi lain saat HP Anda memintanya. Untuk itu ONCE mencari tombol, daftar, dan kolom teks di layar, di TV itu saja. Isi layarnya tidak disimpan dan tidak dikirim. Halaman Media saya di TV hanya membaca video, musik, dan foto di TV atau di USB setelah Anda mengizinkannya, dan tidak mengirimnya ke mana pun.",
        en: "Watch history, favourite channels, the Kids profile and its PIN, recordings, programme reminders and most settings stay on your device only. None of it is sent to us. The one exception is the channel that is on right now, and only if you turn on the sharing switch above. Installing and remote control from the phone work directly between your phone and TV on your home network. So does screen mirroring: the phone's screen, and the sound of its apps if you allow it, goes encrypted to your TV only and is not kept anywhere. If you turn on ONCE's accessibility permission on the TV, ONCE presses buttons, moves a cursor and types in other apps when your phone asks for it. For that it looks for buttons, lists and text fields on the screen, on that TV only. What is on the screen is not kept or sent. The My media page on the TV reads the videos, music and photos on the TV or a USB drive only after you allow it, and sends them nowhere.",
      }],
    },
    {
      h: { id: "Layanan pihak ketiga", en: "Third-party services" },
      p: [{
        id: "Beberapa fitur mengambil data langsung dari layanan lain. Layanan tersebut bisa melihat alamat IP Anda dan tunduk pada kebijakan privasinya masing-masing:",
        en: "Some features fetch data straight from other services. They can see your IP address and follow their own privacy policies:",
      }],
      list: [
        { id: "Siaran TV: diputar langsung dari server penyiar atau penyedia stream. Daftar saluran dan jadwal acara diambil dari GitHub, iptv-org, dan epg.pw.", en: "TV streams play straight from the broadcaster's or stream provider's servers. Channel lists and the programme guide come from GitHub, iptv-org and epg.pw." },
        { id: "Cuaca dan lokasi kota: Open-Meteo dan OpenStreetMap Nominatim (lokasi kira-kira dari kota yang Anda pilih, bukan GPS).", en: "Weather and city lookup: Open-Meteo and OpenStreetMap Nominatim (a rough location from the city you pick, not GPS)." },
        { id: "Jadwal salat: Aladhan. Tanpa internet, jadwalnya dihitung di perangkat Anda.", en: "Prayer times: Aladhan. Without internet they are worked out on your device." },
        { id: "Poster dan info film: TMDB dan IMDb.", en: "Posters and film details: TMDB and IMDb." },
        { id: "Tonton di mana, lagu, lirik, dan kurs: pencarian Anda dikirim lewat server ONCE ke JustWatch, Apple, LRCLIB, atau Google Finance, tanpa alamat IP atau identitas Anda. Poster dan sampul lagu diambil perangkat Anda langsung dari JustWatch dan Apple.", en: "Where to watch, songs, lyrics and rates: your search goes through the ONCE server to JustWatch, Apple, LRCLIB or Google Finance, without your IP address or identity. Your device loads posters and song covers straight from JustWatch and Apple." },
        { id: "Asisten (jika Anda memakainya): pertanyaan Anda dikirim ke Google Gemini untuk dijawab.", en: "The assistant (if you use it): your question is sent to Google Gemini to be answered." },
        { id: "Aplikasi lain yang Anda buka dari ONCE (YouTube, Netflix, Spotify, dan lainnya) memakai kebijakannya sendiri.", en: "Apps you open from ONCE (YouTube, Netflix, Spotify and others) follow their own policies." },
      ],
    },
    {
      h: { id: "Yang tidak kami lakukan", en: "What we don't do" },
      list: [
        { id: "Tidak ada iklan dan tidak ada pelacak iklan.", en: "No ads and no ad trackers." },
        { id: "Tidak menjual, menyewakan, atau membagikan data Anda untuk pemasaran.", en: "We don't sell, rent or share your data for marketing." },
        { id: "Tidak merekam suara, kamera, atau layar Anda. Transmisi layar hanya berjalan saat Anda memulainya.", en: "We don't record your voice, camera or screen. Screen mirroring only runs when you start it." },
        { id: "Tidak mengumpulkan kontak, SMS, atau lokasi GPS.", en: "We don't collect contacts, SMS or GPS location." },
      ],
      p: [],
    },
    {
      h: { id: "Situs web", en: "The website" },
      p: [{
        id: "once.kousozo.tech tidak memakai cookie iklan atau pelacak pihak ketiga. Server web mencatat log akses standar (alamat IP, waktu, halaman) untuk keamanan, dan log ini dihapus secara berkala. Pilihan bahasa disimpan di browser Anda. Halaman Statistik hanya menampilkan angka gabungan, bukan data per orang.",
        en: "once.kousozo.tech uses no ad cookies or third-party trackers. The web server keeps standard access logs (IP address, time, page) for security, deleted regularly. Your language choice is stored in your browser. The Stats page shows totals only, never data about a person.",
      }],
    },
    {
      h: { id: "Anak-anak", en: "Children" },
      p: [{
        id: "Profil Anak menyaring saluran dan membatasi waktu tonton. Semuanya berjalan di perangkat, tanpa data anak yang dikirim ke kami. Akun ONCE hanya untuk orang dewasa atau orang tua.",
        en: "The Kids profile filters channels and limits watch time. It all runs on the device, and no data about children is sent to us. ONCE accounts are for adults or parents only.",
      }],
    },
    {
      h: { id: "Penyimpanan dan keamanan", en: "Keeping and protecting data" },
      p: [{
        id: "Data teknis disimpan selama diperlukan untuk statistik dan perbaikan, lalu dihapus atau digabung sehingga tidak bisa dikaitkan ke satu perangkat. Data akun disimpan selama akun aktif. Semua koneksi ke server ONCE memakai HTTPS. Tidak ada sistem yang aman sempurna; jika terjadi kebocoran yang memengaruhi Anda, kami akan mengumumkannya.",
        en: "Technical data is kept as long as it's needed for stats and fixes, then deleted or rolled into totals that can't point to one device. Account data is kept while the account exists. Every connection to the ONCE server uses HTTPS. No system is perfectly secure; if a breach affects you, we will say so publicly.",
      }],
    },
    {
      h: { id: "Hak Anda", en: "Your rights" },
      p: [{
        id: "Sesuai UU No. 27 Tahun 2022 tentang Pelindungan Data Pribadi (dan aturan serupa di negara Anda), Anda berhak meminta salinan, perbaikan, atau penghapusan data Anda, serta menarik persetujuan. Anda juga bisa berhenti mengirim data kapan saja dengan menghapus aplikasi.",
        en: "Under Indonesia's Personal Data Protection Law (UU No. 27/2022) and similar laws where you live, you can ask for a copy of your data, have it corrected or deleted, and withdraw consent. You can also stop all sending at any time by removing the app.",
      }],
    },
    {
      h: { id: "Perubahan dan kontak", en: "Changes and contact" },
      p: [{
        id: "Jika kebijakan ini berubah, tanggal di atas ikut diperbarui dan perubahan besar diumumkan di catatan rilis. Pertanyaan atau permintaan data bisa dikirim lewat GitHub (tombol Hubungi di bawah) atau saluran WhatsApp ONCE.",
        en: "If this policy changes, the date above changes with it, and big changes are noted in the release notes. Questions and data requests go through GitHub (the Contact link below) or the ONCE WhatsApp channel.",
      }],
    },
  ],
};

export const TERMS: Doc = {
  title: { id: "Syarat dan Ketentuan", en: "Terms of Use" },
  lead: {
    id: "Dengan memasang atau memakai aplikasi ONCE, server ONCE, atau situs once.kousozo.tech, Anda setuju dengan syarat berikut. Jika tidak setuju, mohon jangan memakainya.",
    en: "By installing or using any ONCE app, the ONCE server or the once.kousozo.tech website, you agree to these terms. If you don't agree, please don't use them.",
  },
  sections: [
    {
      h: { id: "Lisensi", en: "Licence" },
      p: [{
        id: "ONCE gratis dan bersumber terbuka di bawah GNU General Public License v3.0 (GPL-3.0). Anda boleh memakai, mempelajari, mengubah, dan membagikannya sesuai lisensi itu. Nama ONCE, logo, dan aset merek tidak termasuk dalam lisensi kode dan tidak boleh dipakai untuk membuat orang mengira versi lain adalah versi resmi.",
        en: "ONCE is free and open source under the GNU General Public License v3.0 (GPL-3.0). You may use, study, change and share it under that licence. The ONCE name, logo and brand assets are not part of the code licence and must not be used to pass off another build as the official one.",
      }],
    },
    {
      h: { id: "Konten siaran", en: "Broadcast content" },
      p: [{
        id: "ONCE tidak menyiarkan, menyimpan, atau memiliki acara TV apa pun. Aplikasi hanya memutar siaran yang tersedia untuk umum di internet dari penyiar atau penyedianya. Hak cipta acara tetap milik pemiliknya. Ketersediaan saluran bisa berubah atau hilang sewaktu-waktu tanpa pemberitahuan. Pemilik hak yang keberatan salurannya tercantum bisa menghubungi kami, dan saluran tersebut akan dihapus dari daftar.",
        en: "ONCE does not broadcast, host or own any TV programme. The apps only play streams that are publicly available on the internet from broadcasters or their providers, and copyright stays with the owners. Channels may change or disappear at any time without notice. Rights holders who object to a channel being listed can contact us, and it will be removed from the list.",
      }],
    },
    {
      h: { id: "Pemakaian yang wajar", en: "Fair use" },
      list: [
        { id: "Jangan memakai ONCE untuk melanggar hukum atau hak cipta, termasuk menjual ulang atau menyiarkan ulang siaran.", en: "Don't use ONCE to break the law or copyright, including reselling or rebroadcasting streams." },
        { id: "Jangan menyerang, membebani, atau mencoba membobol server ONCE.", en: "Don't attack, overload or try to break into the ONCE server." },
        { id: "Jangan menyebarkan versi ONCE yang sudah disisipi malware atau iklan dengan nama ONCE.", en: "Don't spread builds with malware or ads added under the ONCE name." },
        { id: "Unduh ONCE hanya dari once.kousozo.tech atau GitHub Releases resmi.", en: "Only download ONCE from once.kousozo.tech or the official GitHub Releases." },
      ],
      p: [],
    },
    {
      h: { id: "Perangkat Anda", en: "Your device" },
      p: [{
        id: "ONCE Home bisa menjadi layar utama TV, dan alat pemasangannya bisa menonaktifkan aplikasi bawaan atas pilihan Anda. Semua perubahan bisa dikembalikan (fitur Pulihkan). Anda tetap bertanggung jawab atas pengaturan perangkat Anda. Membuat cadangan sebelum mengubah sistem sangat disarankan.",
        en: "ONCE Home can become the TV's home screen, and its installer can turn off stock apps if you choose to. Every change can be undone (Restore). You stay responsible for your device's settings, and backing up before changing the system is strongly advised.",
      }],
    },
    {
      h: { id: "Akun", en: "Accounts" },
      p: [{
        id: "Jika Anda membuat akun ONCE, jaga kerahasiaan kata sandi Anda. Akun yang dipakai untuk penyalahgunaan bisa dinonaktifkan.",
        en: "If you make a ONCE account, keep your password private. Accounts used for abuse may be disabled.",
      }],
    },
    {
      h: { id: "Tanpa jaminan", en: "No warranty" },
      p: [{
        id: "ONCE diberikan \"apa adanya\", tanpa jaminan apa pun, sesuai GPL-3.0. Sejauh diizinkan hukum, pembuat ONCE tidak bertanggung jawab atas kerugian akibat pemakaian ONCE, termasuk siaran yang tidak tersedia, data yang hilang, atau masalah pada perangkat.",
        en: "ONCE is provided \"as is\", without any warranty, as the GPL-3.0 says. As far as the law allows, ONCE's makers are not liable for losses from using it, including unavailable streams, lost data or device problems.",
      }],
    },
    {
      h: { id: "Perubahan, hukum, dan kontak", en: "Changes, law and contact" },
      p: [{
        id: "Syarat ini bisa berubah. Tanggal di atas akan diperbarui, dan memakai ONCE setelah perubahan berarti Anda menyetujuinya. Syarat ini tunduk pada hukum Republik Indonesia. Pertanyaan bisa dikirim lewat GitHub atau saluran WhatsApp ONCE.",
        en: "These terms may change; the date above will be updated, and using ONCE after a change means you accept it. These terms are governed by the laws of the Republic of Indonesia. Questions go through GitHub or the ONCE WhatsApp channel.",
      }],
    },
  ],
};

export const ABOUT: Doc = {
  title: { id: "Tentang ONCE", en: "About ONCE" },
  lead: {
    id: "ONCE (One Calm Experience) adalah layar utama dan Live TV yang tenang untuk Android TV, dengan aplikasi pendamping untuk HP, macOS, Windows, Linux dan LG webOS.",
    en: "ONCE (One Calm Experience) is a calm home screen and live TV for Android TV, with companion apps for phones, macOS, Windows, Linux and LG webOS.",
  },
  sections: [
    {
      h: { id: "Kenapa ONCE dibuat", en: "Why ONCE exists" },
      p: [{
        id: "Banyak TV murah penuh iklan, lambat, dan membingungkan untuk orang tua. ONCE dibuat agar TV kembali sederhana: langsung menonton, huruf jelas, tanpa iklan. Semuanya ringan, sehingga tetap lancar di TV stick dengan RAM 1 GB.",
        en: "Many low-cost TVs are full of ads, slow, and confusing for older people. ONCE makes the TV simple again: straight to watching, clear text, no ads. It's light enough to run smoothly on 1 GB TV sticks.",
      }],
    },
    {
      h: { id: "Yang ada di ONCE", en: "What's inside" },
      list: [
        { id: "ONCE Home: layar utama TV dengan enam tema, widget, dan dock aplikasi.", en: "ONCE Home: a TV home screen with six themes, widgets and an app dock." },
        { id: "ONCE Live: saluran TV gratis, jadwal acara, rekaman, dan tampilan TV klasik untuk lansia.", en: "ONCE Live: free TV channels, a programme guide, recordings and a classic TV view for older viewers." },
        { id: "Aplikasi HP: remote, pemasangan ke TV lewat Wi-Fi, dan menonton di HP.", en: "Phone app: remote control, Wi-Fi install to the TV, and watching on the phone." },
        { id: "Profil Anak, profil Tamu, mode Ringan, dan dukungan bahasa Indonesia, Inggris, dan Mandarin.", en: "Kids and Guest profiles, Lite mode, and Indonesian, English and Chinese." },
      ],
      p: [],
    },
    {
      h: { id: "Terbuka dan gratis", en: "Open and free" },
      p: [{
        id: "ONCE gratis, tanpa iklan, dan seluruh kodenya terbuka di GitHub (fk0u/once-home) di bawah GPL-3.0. Siapa pun bisa memeriksa, melaporkan masalah, atau ikut membantu menerjemahkan dan mengembangkan.",
        en: "ONCE is free, ad-free, and all of its code is open on GitHub (fk0u/once-home) under GPL-3.0. Anyone can check it, report problems, or help translate and build it.",
      }],
    },
    {
      h: { id: "Pembuat", en: "Made by" },
      p: [{
        id: "Dibuat oleh kousozo di Indonesia, bersama para kontributor dan pengguna yang memberi masukan.",
        en: "Made by kousozo in Indonesia, with contributors and everyone who sends feedback.",
      }],
    },
  ],
};

export const DOCS = { privacy: PRIVACY, terms: TERMS, about: ABOUT } as const;
export type DocKey = keyof typeof DOCS;
