"use client";
import "./editorial.css";
import { LangProvider, useT } from "./lang";
import { Page, SectionHead } from "./parts";
import { REPO } from "@/lib/site";

type Item = { id: [string, string]; en: [string, string]; issue?: number };
const COLS: { tag: { id: string; en: string }; title: { id: string; en: string }; items: Item[] }[] = [
  {
    tag: { id: "Baru dirilis · 4.0", en: "Just shipped · 4.0" }, title: { id: "Ringan & terjangkau", en: "Light & reachable" },
    items: [
      { id: ["Mode Ringan untuk TV 512 MB", "Tanpa efek kaca, memori Beranda turun dari ±150 MB ke ±72 MB."], en: ["Lite mode for 512 MB TVs", "No glass effects; home screen memory down from ±150 MB to ±72 MB."] },
      { id: ["STB Android 6", "ZTE B860H, Fiberhome HG680-P dan STB lama lain kini bisa jadi layar utama."], en: ["Android 6 set-top boxes", "ZTE B860H, Fiberhome HG680-P and other older boxes can now run it."] },
      { id: ["Layar sambutan baru", "Pengaturan awal yang lebih jelas, dengan panduan tombol remote."], en: ["New welcome screen", "Clearer first-run setup, with a remote-key guide."] },
      { id: ["Laporan crash opsional", "Membantu memperbaiki masalah di perangkat pengguna. Bisa dimatikan."], en: ["Opt-in crash reports", "Helps fix problems on real devices. Can be turned off."] },
    ],
  },
  {
    tag: { id: "Sedang dikerjakan", en: "In progress" }, title: { id: "Lebih mudah didapat", en: "Easier to get" },
    items: [
      { id: ["Samsung Tizen", "Live TV untuk TV Samsung, sedang dalam pengembangan."], en: ["Samsung Tizen", "Live TV for Samsung TVs, under development."] },
      { id: ["F-Droid & IzzyOnDroid", "Pasang dan perbarui ONCE dari toko aplikasi terbuka."], en: ["F-Droid & IzzyOnDroid", "Install and update ONCE from open app stores."] },
      { id: ["Verifikasi Play Protect", "Supaya peringatan saat memasang tidak muncul lagi."], en: ["Play Protect verification", "So the install warning stops appearing."] },
      { id: ["Saluran 000", "Siaran ONCE sendiri: film dan acara terjadwal untuk seisi rumah."], en: ["Channel 000", "ONCE’s own broadcast: scheduled films and shows for the family."] },
      { id: ["Statistik publik", "Angka pengguna, unduhan, dan pengembangan terbuka di situs ini."], en: ["Public stats", "Users, downloads and development numbers, open on this site."] },
    ],
  },
  {
    tag: { id: "Berikutnya", en: "Next" }, title: { id: "Lebih banyak layar", en: "More screens" },
    items: [
      { id: ["Penerjemahan oleh komunitas", "Bahasa baru lewat berkas terjemahan yang mudah diedit."], en: ["Community translations", "New languages through easy-to-edit translation files."] },
      { id: ["Panduan acara lebih lengkap", "Jadwal acara untuk lebih banyak negara dan saluran."], en: ["Richer TV guide", "Programme schedules for more countries and channels."] },
    ],
  },
];

function Body() {
  const t = useT();
  return (
    <>
      <section className="ed-hero ed-wrap">
        <div className="ed-issue"><span>{t({ id: "Rencana", en: "Roadmap" })}</span><span>{t({ id: "Rilis fitur tiap bulan", en: "Monthly feature releases" })}</span></div>
        <h1>{t({ id: <>Yang <em>berikutnya</em>.</>, en: <>What’s <em>next</em>.</> })}</h1>
        <div className="ed-hero-row"><p>{t({ id: "ONCE merilis fitur baru kira-kira sebulan sekali, dan perbaikan cepat kapan pun dibutuhkan. Rencana bisa berubah; diskusinya terbuka di GitHub.", en: "ONCE ships features about once a month, and quick fixes whenever needed. Plans can change; the discussion is open on GitHub." })}</p></div>
      </section>
      <section className="ed-section ed-wrap">
        <SectionHead n="01" kicker={t({ id: "Peta jalan", en: "The map" })} title={t({ id: <>Dari <em>sekarang</em> ke nanti.</>, en: <>From <em>now</em> to later.</> })} />
        <div className="ed-road reveal">
          {COLS.map((c) => (
            <div key={c.tag.en}>
              <span className="tag">{t(c.tag)}</span><h3>{t(c.title)}</h3>
              <ul>{c.items.map((it) => { const [h, d] = t({ id: it.id, en: it.en }); return <li key={it.en[0]}><b>{h}</b>{d}{it.issue && <> <a href={`https://github.com/${REPO}/issues/${it.issue}`}>#{it.issue}</a></>}</li>; })}</ul>
            </div>
          ))}
        </div>
      </section>
      <section className="ed-section ed-wrap">
        <SectionHead n="02" kicker={t({ id: "Janji kami", en: "Our promise" })} title={t({ id: <>Yang <em>tidak akan</em> kami lakukan.</>, en: <>What we <em>won’t</em> do.</> })} />
        <ol className="ed-steps reveal">
          <li><div><h3>{t({ id: "Tanpa siaran bajakan", en: "No pirated streams" })}</h3><p>{t({ id: "Hanya siaran publik resmi atau playlist milikmu sendiri.", en: "Only official public broadcasts or your own playlists." })}</p></div></li>
          <li><div><h3>{t({ id: "Tanpa membobol DRM", en: "No DRM circumvention" })}</h3><p>{t({ id: "Siaran terenkripsi disaring, bukan dibobol.", en: "Encrypted feeds are filtered out, never bypassed." })}</p></div></li>
          <li><div><h3>{t({ id: "Tanpa iklan, pelacakan, atau akun wajib", en: "No ads, tracking or required accounts" })}</h3><p>{t({ id: "Menonton TV gratis di rumah tidak butuh itu semua.", en: "Watching free TV at home needs none of that." })}</p></div></li>
        </ol>
        <p className="reveal" style={{ marginTop: 40 }}><a className="ed-btn ghost" href={`https://github.com/${REPO}/issues/new/choose`}>{t({ id: "Usulkan fitur →", en: "Suggest a feature →" })}</a></p>
      </section>
    </>
  );
}

export default function Roadmap() {
  return <LangProvider><Page current="/roadmap"><Body /></Page></LangProvider>;
}
