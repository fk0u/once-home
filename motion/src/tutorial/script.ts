// Narration for each install path, one line per scene. The voiceover (ElevenLabs, voice "Nara") is generated from
// these exact lines into public/vo/<video>/<nn>.mp3; scene lengths follow the audio (see vo.json).
export type Scene = {id: string; vo: string};
export const VIDEOS: Record<string, {title: string; sub: string; scenes: Scene[]}> = {
  tv: {
    title: 'Pasang ONCE di Android TV', sub: 'Lewat HP · tanpa kabel · ± 5 menit',
    scenes: [
      {id: 'intro', vo: 'Halo! Di video ini kita pasang ONCE di Android TV, cukup pakai HP. Tanpa kabel, tanpa root, sekitar lima menit.'},
      {id: 'need', vo: 'Siapkan tiga hal: Android TV atau TV box, HP Android, dan satu Wi-Fi yang sama untuk keduanya.'},
      {id: 'dev', vo: 'Di TV, buka Setelan, Preferensi Perangkat, lalu Tentang. Pilih Build tujuh kali sampai muncul tulisan: Anda sudah menjadi developer.'},
      {id: 'usb', vo: 'Kembali satu langkah, buka Opsi developer, lalu nyalakan USB debugging.'},
      {id: 'apk', vo: 'Sekarang di HP, buka once dot kousozo dot tech, lalu unduh ONCE untuk HP dan tablet.'},
      {id: 'protect', vo: 'Kalau muncul peringatan Play Protect, ketuk Detail lainnya, lalu Tetap instal. Play Protect tetap aman menyala.'},
      {id: 'scan', vo: 'Buka ONCE, masuk ke tab Pasang. Aplikasi akan mencari TV di Wi-Fi rumahmu. Pilih TV-nya.'},
      {id: 'allow', vo: 'Di layar TV muncul pertanyaan izinkan USB debugging. Centang Selalu izinkan, lalu tekan OK di remote.'},
      {id: 'setup', vo: 'Isi nama, kota, dan aplikasi favorit untuk dock. Semuanya opsional. Lalu ketuk Pasang ke Android TV.'},
      {id: 'done', vo: 'Selesai! ONCE sekarang jadi layar utama TV, dan HP-mu sudah jadi remote. Terakhir, matikan lagi debugging dari aplikasi.'},
      {id: 'outro', vo: 'Selamat menonton dengan tenang. Butuh bantuan? Kunjungi once dot kousozo dot tech.'},
    ],
  },
  stb: {
    title: 'Pasang di STB / TV box lama', sub: 'Tanpa HP · lewat flashdisk atau Downloader',
    scenes: [
      {id: 'intro', vo: 'Punya STB atau TV box lama, misalnya ZTE atau Fiberhome? ONCE bisa jalan mulai Android enam, bahkan dengan RAM lima ratus dua belas mega.'},
      {id: 'pick', vo: 'Pilih file yang tepat. ONCE Android TV untuk menjadikannya layar utama, atau ONCE Live kalau kamu hanya ingin aplikasi TV-nya saja.'},
      {id: 'usbdisk', vo: 'Cara pertama: salin file APK ke flashdisk, colokkan ke STB, lalu buka lewat aplikasi pengelola file.'},
      {id: 'downloader', vo: 'Cara kedua: pasang aplikasi Downloader, ketik alamat once dot kousozo dot tech, lalu pilih file untuk TV.'},
      {id: 'unknown', vo: 'Kalau diminta, izinkan pemasangan dari sumber tidak dikenal untuk aplikasi itu, lalu pilih Pasang.'},
      {id: 'home', vo: 'Tekan tombol Home di remote, lalu pilih ONCE Home dan Selalu. Kalau pilihan itu tidak muncul, pakai cara lewat HP di video lain.'},
      {id: 'lite', vo: 'Di perangkat kecil, ONCE otomatis memakai Mode Ringan: tanpa efek kaca, hemat memori, tetap lancar.'},
      {id: 'outro', vo: 'Selesai. Selamat menonton!'},
    ],
  },
  phone: {
    title: 'Pasang ONCE di HP Android', sub: 'Tonton TV dan jadikan HP remote · 1 menit',
    scenes: [
      {id: 'intro', vo: 'ONCE juga ada di HP. Kamu bisa nonton TV, dan sekaligus menjadikan HP sebagai remote semua TV di rumah.'},
      {id: 'apk', vo: 'Buka once dot kousozo dot tech di browser HP, lalu unduh ONCE untuk HP dan tablet.'},
      {id: 'protect', vo: 'Buka file-nya. Kalau Play Protect memperingatkan, ketuk Detail lainnya, lalu Tetap instal.'},
      {id: 'open', vo: 'Pilih bahasa dan negara. Tidak perlu akun, langsung bisa menonton.'},
      {id: 'remote', vo: 'Buka tab Remote. Semua TV ONCE di Wi-Fi yang sama langsung terhubung, tanpa kode.'},
      {id: 'outro', vo: 'Itu saja. Selamat menonton!'},
    ],
  },
  desktop: {
    title: 'ONCE di komputer', sub: 'macOS · Windows · Linux',
    scenes: [
      {id: 'intro', vo: 'ONCE juga ada untuk komputer: Mac, Windows, dan Linux. Lengkap dengan rekam siaran dan tampilan multi-layar.'},
      {id: 'mac', vo: 'Di Mac, buka file DMG, lalu seret ONCE ke folder Applications. Saat pertama dibuka, klik kanan lalu pilih Buka.'},
      {id: 'win', vo: 'Di Windows, jalankan file MSI. Kalau SmartScreen muncul, klik Info selengkapnya, lalu Tetap jalankan.'},
      {id: 'linux', vo: 'Di Debian atau Ubuntu, pasang file deb lewat terminal dengan perintah apt install.'},
      {id: 'outro', vo: 'Semua versi gratis dan open source. Unduh di once dot kousozo dot tech.'},
    ],
  },
};
