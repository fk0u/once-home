"use client";
import Link from "next/link";
import "./editorial.css";
import { LangProvider, useLang, useT } from "./lang";
import { Page, SectionHead, Figure, CommitStrip, People } from "./parts";
import { usePublicStats, useProject, fmt } from "./data";
import Meadow from "./meadow/Meadow";
import { latestDownload } from "@/lib/site";

const S = "/assets/shots/v4/";

function Hero() {
  const t = useT();
  return (
    <section className="mw-hero">
      <h1>{t({ id: <>TV yang tenang,<br />untuk seisi rumah.</>, en: <>A calm TV,<br />for the whole home.</> })}</h1>
      <p>{t({ id: "Layar utama dan Live TV gratis. Tanpa iklan, tanpa akun.", en: "A free home screen and live TV. No ads, no account." })}</p>
      <div className="ed-cta">
        <Link className="ed-btn" href="/install">{t({ id: "Pasang ONCE", en: "Install ONCE" })}</Link>
        <Link className="ed-btn glass" href="/try">{t({ id: "Coba di browser", en: "Try it in the browser" })}</Link>
      </div>
    </section>
  );
}

/** One day with ONCE. Each block is an hour; Meadow reads their positions and moves the sun. */
function Day() {
  const t = useT();
  return (
    <section aria-label={t({ id: "Sehari bersama ONCE", en: "A day with ONCE" })}>
      <article className="mw-hour" data-hour="0"><div>
        <h2>{t({ id: "Pagi, TV menyapa duluan.", en: "Morning. The TV says hello first." })}</h2>
        <p>{t({ id: "Jam, saluran favorit, dan aplikasi yang memang kamu pakai. Tidak ada rekomendasi yang tidak kamu minta.", en: "The clock, your channels, and the apps you actually use. No recommendations you never asked for." })}</p>
      </div></article>
      <article className="mw-hour with-phone" data-hour="1"><div>
        <h2>{t({ id: "Siang, remote hilang lagi.", en: "Noon. The remote is gone again." })}</h2>
        <p>{t({ id: "Pakai HP saja. Satu HP mengendalikan semua TV di Wi-Fi yang sama, tanpa kode.", en: "Use your phone. One phone controls every TV on the same Wi-Fi, no code needed." })}</p>
      </div><img src={S + "phone-3.jpg"} alt={t({ id: "Remote ONCE di HP", en: "The ONCE remote on a phone" })} width={718} height={1600} loading="lazy" /></article>
      <article className="mw-hour" data-hour="2"><div>
        <h2>{t({ id: "Sore, semua pulang.", en: "Dusk. Everyone is home." })}</h2>
        <p>{t({ id: "Nyalakan Live TV dan duduk bareng. Saluran nasional, olahraga, film, dan kartun, gratis.", en: "Turn on live TV and sit down together. National channels, sports, films and cartoons, for free." })}</p>
      </div></article>
      <article className="mw-hour" data-hour="3"><div>
        <h2>{t({ id: "Malam, layar ikut tenang.", en: "Night. The screen settles too." })}</h2>
        <p>{t({ id: "Mode tenang menyisakan pemandangan, jam, dan dock kecil. Sisanya istirahat.", en: "Calm mode keeps a landscape, the clock and a small dock. The rest goes to sleep." })}</p>
      </div></article>
    </section>
  );
}

function Ticker() {
  const t = useT(); const { lang } = useLang();
  const { data: st } = usePublicStats(); const { data: p } = useProject();
  return (
    <div className="ed-ticker">
      <Link href="/stats"><Figure lang={lang} value={st?.total_installed} label={t({ id: "Perangkat terpasang", en: "Devices installed" })} /></Link>
      <Link href="/stats"><Figure lang={lang} value={st?.active_7d} label={t({ id: "Aktif 7 hari", en: "Active in 7 days" })} /></Link>
      <Link href="/stats"><Figure lang={lang} value={st?.downloads?.total} label={t({ id: "Unduhan", en: "Downloads" })} /></Link>
      {p && <a href={p.url}><Figure lang={lang} value={p.stars} label={t({ id: "Bintang GitHub", en: "GitHub stars" })} /></a>}
    </div>
  );
}

function Essay() {
  const t = useT();
  return (
    <section className="ed-section ed-wrap">
      <SectionHead title={t({ id: <>Kamu yang pilih mau nonton apa.</>, en: <>You choose what to watch.</> })} />
      <div className="ed-essay reveal">
        <aside>{t({ id: "Catatan pembuat", en: "A note from the maker" })}</aside>
        <div className="body">
          <p>{t({ id: "TV di rumah kita penuh iklan, rekomendasi yang tidak diminta, dan menu yang membingungkan orang tua. ONCE menggantinya dengan satu layar yang tenang: jam, cuaca, saluran favorit, dan aplikasi yang memang kamu pakai.", en: "Our TVs are full of ads, recommendations nobody asked for, and menus that confuse our parents. ONCE replaces all that with one calm screen: the clock, the weather, your channels, and the apps you actually use." })}</p>
          <p>{t({ id: "Semuanya gratis dan kodenya terbuka di GitHub. Tidak ada akun, tidak ada pelacakan. Yang dihitung hanya ID acak per perangkat, supaya angka di halaman ini jujur.", en: "It is all free, and the code is open on GitHub. No account, no tracking. The only thing counted is a random per-device ID, so the numbers on this page are honest." })}</p>
        </div>
      </div>
      <blockquote className="ed-quote reveal">{t({ id: "“Remote ada di tangan ibu, dan ibu tahu harus menekan apa.”", en: "“Mum holds the remote, and she knows what to press.”" })}<cite>{t({ id: "Prinsip desain ONCE", en: "The ONCE design rule" })}</cite></blockquote>
    </section>
  );
}

function Pocket() {
  const t = useT();
  const phone = (src: string, alt: string) => <img src={S + src} alt={alt} loading="lazy" width={718} height={1600} />;
  return (
    <section className="ed-section ed-wrap" id="layar">
      <SectionHead title={t({ id: "TV-nya di ruang tengah. Sisanya di saku.", en: "The TV stays in the living room. The rest fits your pocket." })} lead={t({ id: "Aplikasi HP memutar Live TV, menyimpan tontonan, jadi remote, dan memasang ONCE ke TV lewat Wi-Fi.", en: "The phone app plays live TV, keeps your watchlist, works as a remote, and installs ONCE on the TV over Wi-Fi." })} />
      <div className="ed-window reveal">
        {phone("phone-1.jpg", t({ id: "Beranda ONCE di HP", en: "ONCE home on a phone" }))}
        {phone("phone-2.jpg", t({ id: "Live TV di HP, per kategori", en: "Live TV on the phone, by category" }))}
        {phone("phone-3.jpg", t({ id: "Remote di HP", en: "Remote on the phone" }))}
      </div>
    </section>
  );
}

/** Two ways to get your hands on it before installing. */
function Hands() {
  const t = useT();
  return (
    <section className="ed-section ed-wrap">
      <SectionHead title={t({ id: "Pegang dulu, sebelum percaya.", en: "Get your hands on it first." })} />
      <div className="ed-hands reveal">
        <Link href="/try" className="a"><div><h3>{t({ id: "Coba TV-nya di sini", en: "Try the TV right here" })}</h3><p>{t({ id: "Remote di tanganmu, saluran sungguhan, empat tema.", en: "The remote in your hand, real channels, four looks." })}</p></div>
          <span className="mini-tv" aria-hidden="true"><i /><i /><i /><i /><i /></span></Link>
        <Link href="/engine" className="b"><div><h3>{t({ id: "Bongkar mesinnya", en: "Open up the engine" })}</h3><p>{t({ id: "Lihat ONCE memilih server, lalu rusak jaringannya.", en: "Watch ONCE choose a server, then break the network." })}</p></div>
          <span className="mini-layers" aria-hidden="true"><i /><i /><i /><i /></span></Link>
      </div>
    </section>
  );
}

const PLATFORMS = [
  { k: "tv", id: ["Android TV & Google TV", "Layar utama + Live TV. Jalan di stick 512 MB."], en: ["Android TV & Google TV", "Home screen + live TV. Runs on 512 MB sticks."] },
  { k: "phone", id: ["HP & tablet Android", "Tonton, jadi remote, dan pasang ONCE ke TV lewat Wi-Fi."], en: ["Android phone & tablet", "Watch, use it as a remote, and install ONCE on the TV over Wi-Fi."] },
  { k: "macArm", id: ["Mac, Windows & Linux", "Live TV, rekam, multi-view dan pintasan keyboard."], en: ["Mac, Windows & Linux", "Live TV, recording, multi-view and keyboard shortcuts."] },
  { k: "webos", id: ["LG webOS", "Live TV untuk TV LG lewat Developer Mode."], en: ["LG webOS", "Live TV for LG TVs via Developer Mode."] },
  { k: "tizen", soon: true, id: ["Samsung Tizen", "Live TV untuk TV Samsung. Sedang dalam pengembangan, belum bisa dipasang."], en: ["Samsung Tizen", "Live TV for Samsung TVs. Under development, not available yet."] },
] as const;

function Platforms() {
  const t = useT(); const { lang } = useLang();
  return (
    <section className="ed-section ed-wrap">
      <SectionHead title={t({ id: <>Di mana pun layarnya.</>, en: <>Wherever the screen is.</> })} />
      <div className="ed-list reveal">
        {PLATFORMS.map((p, i) => (
          <Link key={p.k} href={`/install#${p.k}`} className="ed-row">
            <h3>{p[lang][0]}</h3><p>{p[lang][1]}</p><span className="go">{"soon" in p ? t({ id: "Dalam pengembangan", en: "Under development" }) : t({ id: "Cara pasang", en: "How to install" })}</span>
          </Link>
        ))}
      </div>
    </section>
  );
}

function OpenSource() {
  const t = useT(); const { lang } = useLang();
  const { data: p } = useProject();
  return (
    <section className="ed-section ed-wrap">
      <SectionHead title={t({ id: <>Setiap minggu, ada yang dikirim.</>, en: <>Every week, something ships.</> })} lead={t({ id: "Angka langsung dari GitHub: bintang, commit per minggu, dan orang-orang yang menulis kode atau melaporkan masalah.", en: "Live from GitHub: stars, commits per week, and the people who wrote code or reported problems." })} />
      {p && <>
      <div className="ed-grid-figs">
        <Figure lang={lang} value={p.stars} label={t({ id: "Bintang", en: "Stars" })} />
        <Figure lang={lang} value={p.commits_year} label={t({ id: "Commit, 12 bulan", en: "Commits, 12 months" })} />
        <Figure lang={lang} value={p.merged_prs} label={t({ id: "Pull request digabung", en: "Pull requests merged" })} />
        <Figure lang={lang} value={p.closed_issues} label={t({ id: "Issue diselesaikan", en: "Issues closed" })} />
      </div>
      <CommitStrip p={p} />
      <div className="ed-two">
        <div><h3>{t({ id: "Kontributor kode", en: "Code contributors" })}</h3><People people={p.contributors} unit={(x) => `${fmt(x.contributions, lang)} commit`} /></div>
        <div><h3>{t({ id: "Pelapor issue", en: "Issue reporters" })}</h3><People people={p.reporters} unit={(x) => `${x.issues} issue`} /></div>
      </div>
      </>}
      <p className="reveal ed-cta" style={{ marginTop: 40 }}><a className="ed-btn ghost" href={p?.url || "https://github.com/fk0u/once-home"}>{t({ id: "Buka di GitHub", en: "Open on GitHub" })}</a><Link className="ed-btn ghost" href="/stats">{t({ id: "Lihat semua statistik", en: "See all stats" })}</Link></p>
    </section>
  );
}

function Night({ online }: { online: number | null | undefined }) {
  const t = useT(); const { lang } = useLang();
  return (
    <section className="mw-night" data-night="">
      <h2>{online
        ? t({ id: <>{fmt(online, lang)} layar sedang menyala.</>, en: <>{fmt(online, lang)} screens are lit right now.</> })
        : t({ id: "Selamat malam.", en: "Good night." })}</h2>
      <p>{online
        ? t({ id: "Tiap rumah yang menyala dan tiap lentera di bukit ini adalah satu perangkat ONCE yang sedang online. Tambahkan punyamu, lima menit dari HP.", en: "Each lit home and each lantern on these hills is one ONCE device that is online. Add yours in five minutes, from your phone." })
        : t({ id: "Pasang ONCE dalam lima menit dari HP. Tanpa root, tanpa kabel.", en: "Install ONCE in five minutes from your phone. No root, no cables." })}</p>
      <div className="ed-cta">
        <Link className="ed-btn" href="/install">{t({ id: "Pasang ONCE", en: "Install ONCE" })}</Link>
        <a className="ed-btn glass" href={latestDownload("phone")}>{t({ id: "Unduh APK HP", en: "Get the phone APK" })}</a>
      </div>
    </section>
  );
}

function Body() {
  const { data: st } = usePublicStats();
  return (
    <Page current="/" sky>
      <Meadow homes={st?.online_now ?? null} />
      <Hero /><Day />
      <div className="ed-sheet" data-sheet=""><div className="ed-wrap"><Ticker /></div><Hands /><Essay /><Pocket /><Platforms /><OpenSource /></div>
      <Night online={st?.online_now} />
    </Page>
  );
}

export default function Home() {
  return <LangProvider><Body /></LangProvider>;
}
