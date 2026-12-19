"use client";
import { useEffect, useState } from "react";
import "./editorial.css";
import { LangProvider, useLang, useT } from "./lang";
import { Page, SectionHead } from "./parts";
import { usePublicStats } from "./data";
import { ASSETS, latestDownload, RELEASES, REPO, type AssetKey } from "@/lib/site";

type Tab = "tv" | "stb" | "phone" | "desktop" | "webos" | "tizen";
const TABS: { k: Tab; id: string; en: string; hash: string[] }[] = [
  { k: "tv", id: "Android TV", en: "Android TV", hash: ["tv"] },
  { k: "stb", id: "STB / TV box lama", en: "Older set-top box", hash: ["stb"] },
  { k: "phone", id: "HP Android", en: "Android phone", hash: ["phone"] },
  { k: "desktop", id: "Mac · Windows · Linux", en: "Mac · Windows · Linux", hash: ["macArm", "desktop"] },
  { k: "webos", id: "LG webOS", en: "LG webOS", hash: ["webos"] },
  { k: "tizen", id: "Samsung Tizen", en: "Samsung Tizen", hash: ["tizen"] },
];

function File({ k, label, main }: { k: AssetKey; label: string; main?: boolean }) {
  const { data: st } = usePublicStats();
  const a = st?.latest_release?.assets.find((x) => x.name === ASSETS[k].name);
  return (
    <a className={`ed-file${main ? " main" : ""}`} href={latestDownload(k)}>
      <small>{label}</small><b>{ASSETS[k].name}</b>
      <span>{ASSETS[k].role}{a ? ` · ${(a.size / 1048576).toFixed(1)} MB` : ""}</span>
    </a>
  );
}

function Steps({ tab }: { tab: Tab }) {
  const t = useT();
  if (tab === "tv") return (
    <>
      <div className="ed-files"><File k="phone" main label={t({ id: "1 · Untuk HP (pemasang)", en: "1 · For the phone (installer)" })} /><File k="tv" label={t({ id: "Atau langsung untuk TV", en: "Or straight for the TV" })} /><File k="tvLive" label={t({ id: "Live TV saja, tanpa ganti layar utama", en: "Live TV only, keeps your launcher" })} /></div>
      <ol className="ed-steps" style={{ marginTop: 50 }}>
        <li><div><h3>{t({ id: "Nyalakan USB debugging di TV", en: "Turn on USB debugging on the TV" })}</h3><p>{t({ id: "Setelan → Preferensi Perangkat → Tentang → pilih Build 7 kali. Lalu Opsi developer → nyalakan USB debugging.", en: "Settings → Device Preferences → About → select Build 7 times. Then Developer options → turn on USB debugging." })}</p></div></li>
        <li><div><h3>{t({ id: "Pasang aplikasi ONCE di HP", en: "Install the ONCE app on your phone" })}</h3><p>{t({ id: <>Unduh <code>ONCE-Phone-and-Tablet.apk</code>. Jika muncul Play Protect, lihat catatan di bawah.</>, en: <>Download <code>ONCE-Phone-and-Tablet.apk</code>. If Play Protect appears, see the note below.</> })}</p></div></li>
        <li><div><h3>{t({ id: "Buka tab Pasang dan pilih TV", en: "Open the Install tab and pick your TV" })}</h3><p>{t({ id: "HP dan TV harus di Wi-Fi yang sama. Di TV, centang Selalu izinkan lalu OK.", en: "Phone and TV must share the Wi-Fi. On the TV, tick Always allow, then OK." })}</p></div></li>
        <li><div><h3>{t({ id: "Atur sesukamu, lalu Pasang ke Android TV", en: "Set it up, then Install to Android TV" })}</h3><p>{t({ id: "Nama, kota, foto, dock dan aplikasi bawaan yang dimatikan. Semua opsional dan bisa dikembalikan.", en: "Name, city, photo, dock and which stock apps to turn off. All optional, all reversible." })}</p></div></li>
        <li><div><h3>{t({ id: "Matikan debugging, selesai", en: "Turn debugging off, done" })}</h3><p>{t({ id: "ONCE Home sekarang layar utama TV, dan HP-mu sudah jadi remote.", en: "ONCE Home is now the TV’s home screen, and your phone is its remote." })}</p></div></li>
      </ol>
      <p className="ed-muted">{t({ id: "Lebih suka dari komputer (adb)? ", en: "Prefer a computer (adb)? " })}<a href={`https://github.com/${REPO}/blob/main/docs/INSTALL.md#install-from-a-computer`}>{t({ id: "Panduan lengkap di GitHub →", en: "Full guide on GitHub →" })}</a></p>
    </>
  );
  if (tab === "stb") return (
    <>
      <div className="ed-files"><File k="tv" main label={t({ id: "Jadi layar utama", en: "As the home screen" })} /><File k="tvLive" label={t({ id: "Aplikasi TV saja", en: "TV app only" })} /></div>
      <ol className="ed-steps" style={{ marginTop: 50 }}>
        <li><div><h3>{t({ id: "Lewat flashdisk", en: "From a USB stick" })}</h3><p>{t({ id: "Salin APK ke flashdisk, colokkan ke STB, buka lewat pengelola file.", en: "Copy the APK to a USB stick, plug it into the box, open it from the file manager." })}</p></div></li>
        <li><div><h3>{t({ id: "Atau lewat Downloader", en: "Or with Downloader" })}</h3><p>{t({ id: <>Pasang aplikasi Downloader, ketik <code>once.kousozo.tech</code>, pilih file untuk TV.</>, en: <>Install the Downloader app, type <code>once.kousozo.tech</code>, pick the TV file.</> })}</p></div></li>
        <li><div><h3>{t({ id: "Izinkan sumber tidak dikenal", en: "Allow unknown sources" })}</h3><p>{t({ id: "Untuk aplikasi yang membuka APK tadi, lalu pilih Pasang.", en: "For the app that opened the APK, then choose Install." })}</p></div></li>
        <li><div><h3>{t({ id: "Tekan Home → ONCE Home → Selalu", en: "Press Home → ONCE Home → Always" })}</h3><p>{t({ id: "Tidak muncul pilihannya? Pakai cara lewat HP di tab Android TV.", en: "No such choice? Use the phone method in the Android TV tab." })}</p></div></li>
      </ol>
      <p className="ed-muted">{t({ id: "Jalan mulai Android 6 dan RAM 512 MB; Mode Ringan menyala otomatis.", en: "Runs from Android 6 and 512 MB of RAM; Lite mode turns on by itself." })}</p>
    </>
  );
  if (tab === "phone") return (
    <>
      <div className="ed-files"><File k="phone" main label={t({ id: "HP & tablet", en: "Phone & tablet" })} /></div>
      <ol className="ed-steps" style={{ marginTop: 50 }}>
        <li><div><h3>{t({ id: "Unduh APK", en: "Download the APK" })}</h3><p>{t({ id: "Buka dari notifikasi unduhan. Izinkan browser memasang aplikasi jika diminta.", en: "Open it from the download notification. Allow the browser to install apps if asked." })}</p></div></li>
        <li><div><h3>{t({ id: "Lewati Play Protect dengan aman", en: "Get past Play Protect safely" })}</h3><p>{t({ id: "Detail lainnya → Tetap instal.", en: "More details → Install anyway." })}</p></div></li>
        <li><div><h3>{t({ id: "Buka ONCE", en: "Open ONCE" })}</h3><p>{t({ id: "Pilih bahasa dan negara, lalu langsung tonton. Tidak perlu akun.", en: "Pick a language and country, then start watching. No account needed." })}</p></div></li>
      </ol>
    </>
  );
  if (tab === "desktop") return (
    <>
      <div className="ed-files"><File k="macArm" label="macOS" /><File k="macIntel" label="macOS" /><File k="windows" label="Windows" /><File k="linux" label="Linux" /></div>
      <ol className="ed-steps" style={{ marginTop: 50 }}>
        <li><div><h3>macOS</h3><p>{t({ id: "Buka DMG, seret ONCE ke Applications. Pertama kali: klik kanan → Buka.", en: "Open the DMG and drag ONCE to Applications. First launch: right-click → Open." })}</p></div></li>
        <li><div><h3>Windows</h3><p>{t({ id: "Jalankan MSI. Jika SmartScreen muncul: Info selengkapnya → Tetap jalankan.", en: "Run the MSI. If SmartScreen appears: More info → Run anyway." })}</p></div></li>
        <li><div><h3>Debian / Ubuntu</h3><pre><code>sudo apt install ./ONCE-linux-amd64.deb</code></pre><p>{t({ id: <>Pernah memasang versi lama bernama <code>tahoe-tv</code>? Hapus dulu: <code>sudo apt remove tahoe-tv</code>.</>, en: <>Had the old <code>tahoe-tv</code> package? Remove it first: <code>sudo apt remove tahoe-tv</code>.</> })}</p></div></li>
      </ol>
    </>
  );
  if (tab === "tizen") return (
    <ol className="ed-steps">
      <li><div><h3>{t({ id: "Sedang dalam pengembangan", en: "Under development" })}</h3><p>{t({ id: "Versi ONCE untuk TV Tizen (Samsung dan beberapa merek lain) belum bisa dipasang. Kabarnya akan muncul di halaman Rencana.", en: "ONCE for Tizen TVs (Samsung and a few other brands) can’t be installed yet. News will appear on the Roadmap page." })}</p></div></li>
      <li><div><h3>{t({ id: "Sementara itu", en: "Meanwhile" })}</h3><p>{t({ id: "Colokkan TV stick atau TV box Android ke HDMI TV-mu, lalu pasang ONCE di situ.", en: "Plug an Android TV stick or box into the TV’s HDMI port and install ONCE on that." })}</p></div></li>
    </ol>
  );
  return (
    <>
      <div className="ed-files"><File k="webos" main label="LG webOS" /></div>
      <ol className="ed-steps" style={{ marginTop: 50 }}>
        <li><div><h3>{t({ id: "Aktifkan Developer Mode", en: "Enable Developer Mode" })}</h3><p>{t({ id: "Pasang aplikasi Developer Mode dari LG Content Store dan masuk dengan akun developer LG.", en: "Install the Developer Mode app from the LG Content Store and sign in with an LG developer account." })}</p></div></li>
        <li><div><h3>{t({ id: "Pasang ipk", en: "Install the ipk" })}</h3><pre><code>ares-install --device tv ONCE-webOS.ipk</code></pre></div></li>
      </ol>
      <p className="ed-muted"><a href={`https://github.com/${REPO}/blob/main/webos/README.md`}>{t({ id: "Panduan webOS lengkap →", en: "Full webOS guide →" })}</a></p>
    </>
  );
}

type Vid = "tv" | "stb" | "phone" | "desktop";
const VIDS: { k: Vid; id: string; en: string }[] = [
  { k: "tv", id: "Android TV (lewat HP)", en: "Android TV (from a phone)" }, { k: "stb", id: "STB / TV box lama", en: "Older set-top box" },
  { k: "phone", id: "HP Android", en: "Android phone" }, { k: "desktop", id: "Komputer", en: "Computer" },
];

function Body() {
  const t = useT(); const { lang } = useLang();
  const [tab, setTabState] = useState<Tab>("tv");
  const [vid, setVid] = useState<Vid>("tv");
  const setTab = (k: Tab) => { setTabState(k); setVid(k === "webos" || k === "tizen" ? "tv" : k); };
  useEffect(() => {
    const h = location.hash.slice(1);
    const m = TABS.find((x) => x.hash.includes(h));
    if (m) setTab(m.k);
  }, []);
  return (
    <>
      <section className="ed-hero ed-wrap">
        <div className="ed-issue"><span>{t({ id: "Panduan", en: "Guide" })}</span><span>{t({ id: "± 5 menit", en: "± 5 minutes" })}</span></div>
        <h1>{t({ id: <>Pasang dalam <em>lima menit</em>.</>, en: <>Installed in <em>five minutes</em>.</> })}</h1>
        <div className="ed-hero-row"><p>{t({ id: "Tanpa root, tanpa kabel. Pilih perangkatmu, ikuti langkahnya, atau tonton videonya dulu.", en: "No root, no cables. Pick your device and follow the steps, or watch the video first." })}</p></div>
      </section>
      <section className="ed-section ed-wrap">
        <SectionHead n="01" kicker={t({ id: "Video", en: "Video" })} title={t({ id: <>Tonton <em>sekali</em>, langsung paham.</>, en: <>Watch <em>once</em>, and you’re set.</> })} />
        <div className="ed-tabs" role="tablist">{VIDS.map((x) => <button key={x.k} role="tab" aria-selected={vid === x.k} className={vid === x.k ? "on" : ""} onClick={() => setVid(x.k)}>{x[lang]}</button>)}</div>
        <div className="ed-video reveal"><video key={vid} src={`/assets/tutorial-${vid}.mp4`} controls preload="metadata" playsInline /></div>
        <p className="ed-muted" style={{ marginTop: 14, fontSize: 13 }}>{t({ id: "Dengan narasi suara dan teks. Suara: ElevenLabs.", en: "Narrated, with captions (Indonesian). Voice: ElevenLabs." })}</p>
      </section>
      <section className="ed-section ed-wrap" id="unduh">
        <SectionHead n="02" kicker={t({ id: "Langkah demi langkah", en: "Step by step" })} title={t({ id: <>Pilih <em>perangkatmu</em>.</>, en: <>Pick your <em>device</em>.</> })} />
        <div className="ed-tabs" role="tablist">{TABS.map((x) => <button key={x.k} role="tab" aria-selected={tab === x.k} className={tab === x.k ? "on" : ""} onClick={() => setTab(x.k)}>{x[lang]}</button>)}</div>
        <Steps tab={tab} />
      </section>
      <section className="ed-section ed-wrap" id="play-protect">
        <SectionHead n="03" kicker="Play Protect" title={t({ id: <>Muncul <em>peringatan</em>?</>, en: <>Seeing a <em>warning</em>?</> })} lead={t({ id: "ONCE tidak dari Play Store, jadi Android bisa memperingatkan. Kodenya terbuka dan bisa dicek siapa saja.", en: "ONCE isn’t from the Play Store, so Android may warn you. The code is open for anyone to check." })} />
        <ol className="ed-steps reveal">
          <li><div><h3>{t({ id: "Detail lainnya → Tetap instal", en: "More details → Install anyway" })}</h3><p>{t({ id: "Cara yang disarankan. Play Protect tetap menyala.", en: "The recommended way. Play Protect stays on." })}</p></div></li>
          <li><div><h3>{t({ id: "Tidak ada tombolnya?", en: "No such button?" })}</h3><p>{t({ id: "Play Store → foto profil → Play Protect → ⚙️ → matikan pemindaian, pasang ONCE, lalu nyalakan lagi segera.", en: "Play Store → profile photo → Play Protect → ⚙️ → turn scanning off, install ONCE, then turn it straight back on." })}</p></div></li>
          <li><div><h3>{t({ id: "Hanya dari sumber resmi", en: "Only from official sources" })}</h3><p>{t({ id: <>Unduh dari <a href={RELEASES + "/latest"}>GitHub Releases</a> atau situs ini, bukan dari grup lain.</>, en: <>Download from <a href={RELEASES + "/latest"}>GitHub Releases</a> or this site, not from groups elsewhere.</> })}</p></div></li>
        </ol>
      </section>
      <section className="ed-section ed-wrap">
        <SectionHead n="04" kicker={t({ id: "Kalau ada masalah", en: "If something goes wrong" })} title={t({ id: <>Kami <em>membantu</em>.</>, en: <>We’ll <em>help</em>.</> })} />
        <div className="ed-note reveal"><b>{t({ id: "TV tidak ditemukan?", en: "TV not found?" })}</b> {t({ id: "Pastikan satu Wi-Fi, lalu ketik alamat IP TV (Setelan → Jaringan) di tab Pasang.", en: "Check you’re on one Wi-Fi, then type the TV’s IP (Settings → Network) in the Install tab." })}</div>
        <div className="ed-note reveal"><b>{t({ id: "Ingin kembali seperti semula?", en: "Want the old TV back?" })}</b> {t({ id: "Tab Pasang → Pulihkan TV ke bawaan. Semua bisa dikembalikan.", en: "Install tab → Restore the TV to stock. Everything is reversible." })}</div>
        <div className="ed-note reveal"><b>{t({ id: "Layar hitam di Google TV?", en: "Black screen on Google TV?" })}</b> {t({ id: "Ada langkah lengkapnya di ", en: "Full steps on the " })}<a href="/help#masalah">{t({ id: "halaman Bantuan", en: "Help page" })}</a>.</div>
        <div className="ed-note reveal"><b>{t({ id: "Masih macet?", en: "Still stuck?" })}</b> {t({ id: "Kirim log dari menu Profil di aplikasi, atau ", en: "Send a log from the app’s Profile menu, or " })}<a href={`https://github.com/${REPO}/issues/new/choose`}>{t({ id: "buka issue di GitHub", en: "open a GitHub issue" })}</a>.</div>
      </section>
    </>
  );
}

export default function Install() {
  return <LangProvider><Page current="/install"><Body /></Page></LangProvider>;
}
