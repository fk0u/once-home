# ONCE untuk Samsung Tizen (alpha)

Versi percobaan untuk TV Samsung keluaran 2018 ke atas (Tizen 4.0+). Isinya aplikasi webOS yang sama (`webos/app`), ditambah
`tizen/app`: tombol remote Samsung, cara keluar aplikasi, dan pemutar bawaan Samsung (AVPlay) untuk siaran langsung.

**Status:** belum pernah dicoba di TV Samsung sungguhan. Yang sudah diuji hanya di komputer, dengan pemutar Samsung tiruan.
Belum ada di halaman rilis maupun di toko aplikasi Samsung.

## Yang berbeda dari webOS
- Siaran langsung diputar lewat AVPlay. Pemutar ini bisa mengirim User-Agent yang diminta playlist, jadi sumber yang di HP
  bisa diputar ikut bisa dicoba di sini. Di LG aplikasi web tidak diberi jalan untuk itu.
- Kalau semua sumber gagal, enam saluran (Trans TV, Trans7, RCTI, MNCTV, GTV, iNews) pindah ke pemutar resmi stasiunnya.
- Saluran yang disorot tidak diputar di latar Beranda, supaya pemutar TV tidak dipakai dua kali.

## Memasang di TV

Kalau sudah punya sertifikat Samsung (`author.p12` dan `distributor.p12` yang memuat DUID TV), pemasangan dan pembaruan bisa dari HP Android:
aplikasi ONCE → pasang ke TV → **Samsung Tizen**. HP menandatangani paketnya dan mengirimnya sendiri (`core/TizenTv.kt`);
di Developer mode TV, isi alamat IP HP itu. Sudah diuji dengan TV tiruan, belum di TV Samsung sungguhan.

Dari komputer, sekaligus cara membuat sertifikatnya:
TV Samsung hanya menerima paket yang ditandatangani dengan sertifikat dari akun Samsung-mu sendiri, untuk TV itu saja.

1. Di komputer, pasang [Tizen Studio dan TV Extension](https://developer.samsung.com/smarttv/develop/getting-started/setting-up-sdk/installing-tv-sdk.html).
2. Di TV, buka Apps, masuk ke pengaturannya, ketik `12345`, nyalakan **Developer mode**, dan isi alamat IP komputermu.
   Mulai ulang TV.
3. Di Certificate Manager, buat profil **Samsung** untuk **TV**. Masuk dengan akun Samsung-mu dan masukkan DUID TV
   (di TV: Menu → Support → Contact Samsung → Unique Device ID).
4. Jalankan:

```bash
tizen/install-tv.sh <alamat IP TV> <nama profil sertifikat>
```

`tizen/package.sh` membuat paketnya saja, tanpa tanda tangan: `tizen/dist/ONCE-Tizen-alpha-unsigned.wgt`. Paket itu juga
dibuat di setiap PR dan bisa diunduh dari halaman pemeriksaannya.

## Isi folder
| Berkas | Isi |
|---|---|
| `app/config.xml` | Nama aplikasi, versi minimum, dan izin |
| `app/tizen.js` | `window.TahoeTV`: tombol, keluar, dan AVPlay. Skrip webOS memakainya kalau ada |
| `test/` | Tes dengan TV tiruan: `node --test tizen/test/*.test.js` |

Rujukan: [AVPlay](https://developer.samsung.com/smarttv/develop/api-references/samsung-product-api-references/avplay-api.html),
[tombol remote](https://developer.samsung.com/smarttv/develop/guides/user-interaction/remote-control.html),
[versi mesin web](https://developer.samsung.com/smarttv/develop/specifications/web-engine-specifications.html).
