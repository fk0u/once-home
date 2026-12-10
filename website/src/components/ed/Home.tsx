"use client";
import Link from "next/link";
import { useEffect, useRef } from "react";
import "./editorial.css";
import { LangProvider, useLang, useT } from "./lang";
import { Page, SectionHead, Figure, CommitStrip, People, Count } from "./parts";
import { usePublicStats, useProject, fmt } from "./data";
import { latestDownload } from "@/lib/site";

const S = "/assets/shots/v4/";

function Hero() {
  const t = useT(); const { lang } = useLang();
  const { data: st } = usePublicStats();
  const tv = useRef<HTMLDivElement>(null);
  useEffect(() => { // the TV leans back and straightens as you scroll
    const on = () => { const k = Math.min(1, window.scrollY / 500); tv.current?.style.setProperty("--tilt", `${6 * (1 - k)}deg`); };
    on(); window.addEventListener("scroll", on, { passive: true }); return () => window.removeEventListener("scroll", on);
  }, []);
  const today = new Date().toLocaleDateString(lang === "id" ? "id-ID" : "en-GB", { day: "numeric", month: "long", year: "numeric" });
  return (
    <section className="ed-hero ed-wrap">
      <div className="ed-issue">
        <span>{t({ id: "Edisi", en: "Issue" })} {(() => { const v = st?.latest_release?.version || st?.downloads?.by_release?.[0]?.tag; return v ? `v${v.replace(/^v/, "")}` : "v4"; })()}</span>
        <span>{today}</span>
        <span className="ed-live">{fmt(st?.online_now, lang)} {t({ id: "TV sedang online", en: "TVs online now" })}</span>
      </div>
      <h1>{t({ id: <>TV yang <em>tenang</em>,<br />untuk seisi rumah.</>, en: <>A <em>calm</em> TV,<br />for the whole home.</> })}</h1>
      <div className="ed-hero-row">
        <p>{t({ id: "ONCE adalah layar utama dan Live TV gratis untuk Android TV, HP, Mac, Windows dan Linux. Tanpa iklan, tanpa akun, cukup 512 MB RAM. Dibuat terbuka, dari Indonesia.", en: "ONCE is a free home screen and live TV app for Android TV, phones, Mac, Windows and Linux. No ads, no account, happy on 512 MB of RAM. Built in the open, from Indonesia." })}</p>
        <div className="ed-cta">
          <Link className="ed-btn" href="/install">{t({ id: "Pasang ONCE", en: "Install ONCE" })} →</Link>
          <Link className="ed-btn ghost" href="/watch">{t({ id: "Tonton di browser", en: "Watch in the browser" })}</Link>
        </div>
      </div>
      <div className="ed-stage">
        <div className="ed-tv" ref={tv}><img src={S + "tv-1.jpg"} alt={t({ id: "Layar utama ONCE di Android TV", en: "ONCE home screen on Android TV" })} width={1920} height={1080} /></div>
        <img className="ed-phone" src={S + "phone-1.jpg"} alt={t({ id: "ONCE di HP", en: "ONCE on a phone" })} width={718} height={1600} />
      </div>
      <div className="ed-caption"><span>{t({ id: "Fig. 1 — Beranda ONCE Home di Android TV, dengan aplikasi HP sebagai remote.", en: "Fig. 1 — ONCE Home on Android TV, with the phone app as its remote." })}</span><span>v4</span></div>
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
      <a href={p?.url || "https://github.com/fk0u/once-home"}><Figure lang={lang} value={p?.stars} label={t({ id: "Bintang GitHub", en: "GitHub stars" })} /></a>
    </div>
  );
}

function Essay() {
  const t = useT();
  return (
    <section className="ed-section ed-wrap">
      <SectionHead n="01" kicker={t({ id: "Kenapa ONCE", en: "Why ONCE" })} title={t({ id: <>Kamu yang pilih <em>mau nonton apa</em>.</>, en: <>You choose <em>what to watch</em>.</> })} />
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

function Gallery() {
  const t = useT();
  const shot = (src: string, n: string, cap: string, cls: string, phone = false) => (
    <figure className={`ed-shot reveal ${cls}${phone ? " phone" : ""}`}><img src={S + src} alt={cap} loading="lazy" width={phone ? 718 : 1920} height={phone ? 1600 : 1080} /><figcaption><b>{n}</b>{cap}</figcaption></figure>
  );
  return (
    <section className="ed-section ed-wrap" id="layar">
      <SectionHead n="02" kicker={t({ id: "Di layar", en: "On screen" })} title={t({ id: <>Satu rumah untuk <em>semua tontonan</em>.</>, en: <>One home for <em>everything you watch</em>.</> })} lead={t({ id: "Tangkapan layar terbaru dari versi 4: TV, HP, dan saluran sendiri.", en: "Fresh captures from version 4: the TV, the phone, and our own channel." })} />
      <div className="ed-spread">
        {shot("tv-3.jpg", "02", t({ id: "Mode tenang: foto alam, jam, dan dock kecil.", en: "Calm mode: a landscape, the clock and a small dock." }), "c-8")}
        {shot("phone-2.jpg", "03", t({ id: "Live TV di HP, per kategori.", en: "Live TV on the phone, by category." }), "c-4 off-1", true)}
        {shot("phone-3.jpg", "04", t({ id: "Satu HP jadi remote semua TV di Wi-Fi yang sama.", en: "One phone becomes the remote for every TV on the Wi-Fi." }), "c-4", true)}
        {shot("tv-4.jpg", "05", t({ id: "Saluran 000: siaran ONCE sendiri.", en: "Channel 000: ONCE’s own broadcast." }), "c-8 off-1")}
      </div>
    </section>
  );
}

const PLATFORMS = [
  { k: "tv", id: ["Android TV & Google TV", "Layar utama + Live TV. Jalan di stick 512 MB."], en: ["Android TV & Google TV", "Home screen + live TV. Runs on 512 MB sticks."] },
  { k: "phone", id: ["HP & tablet Android", "Tonton, jadi remote, dan pasang ONCE ke TV lewat Wi-Fi."], en: ["Android phone & tablet", "Watch, use it as a remote, and install ONCE on the TV over Wi-Fi."] },
  { k: "macArm", id: ["Mac, Windows & Linux", "Live TV, rekam, multi-view dan pintasan keyboard."], en: ["Mac, Windows & Linux", "Live TV, recording, multi-view and keyboard shortcuts."] },
  { k: "webos", id: ["LG webOS", "Live TV untuk TV LG lewat Developer Mode."], en: ["LG webOS", "Live TV for LG TVs via Developer Mode."] },
] as const;

function Platforms() {
  const t = useT(); const { lang } = useLang();
  return (
    <section className="ed-section ed-wrap">
      <SectionHead n="03" kicker={t({ id: "Tersedia untuk", en: "Available for" })} title={t({ id: <>Di mana pun <em>layarnya</em>.</>, en: <>Wherever the <em>screen</em> is.</> })} />
      <div className="ed-list reveal">
        {PLATFORMS.map((p, i) => (
          <Link key={p.k} href={`/install#${p.k}`} className="ed-row">
            <span className="num">0{i + 1}</span><h3>{p[lang][0]}</h3><p>{p[lang][1]}</p><span className="go">{t({ id: "Cara pasang →", en: "How to install →" })}</span>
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
      <SectionHead n="04" kicker={t({ id: "Dibangun terbuka", en: "Built in the open" })} title={t({ id: <>Setiap minggu, <em>ada yang dikirim</em>.</>, en: <>Every week, <em>something ships</em>.</> })} lead={t({ id: "Angka langsung dari GitHub: bintang, commit per minggu, dan orang-orang yang menulis kode atau melaporkan masalah.", en: "Live from GitHub: stars, commits per week, and the people who wrote code or reported problems." })} />
      <div className="ed-grid-figs reveal">
        <Figure lang={lang} value={p?.stars} label={t({ id: "Bintang", en: "Stars" })} />
        <Figure lang={lang} value={p?.commits_year} label={t({ id: "Commit, 12 bulan", en: "Commits, 12 months" })} />
        <Figure lang={lang} value={p?.merged_prs} label={t({ id: "Pull request digabung", en: "Pull requests merged" })} />
        <Figure lang={lang} value={p?.closed_issues} label={t({ id: "Issue diselesaikan", en: "Issues closed" })} />
      </div>
      <div className="reveal"><CommitStrip p={p} /></div>
      <div className="ed-two reveal">
        <div><h3>{t({ id: "Kontributor kode", en: "Code contributors" })}</h3><People people={p?.contributors || []} unit={(x) => `${fmt(x.contributions, lang)} commit`} /></div>
        <div><h3>{t({ id: "Pelapor issue", en: "Issue reporters" })}</h3><People people={p?.reporters || []} unit={(x) => `${x.issues} issue`} /></div>
      </div>
      <p className="reveal" style={{ marginTop: 40 }}><Link className="ed-btn ghost" href="/stats">{t({ id: "Lihat semua statistik →", en: "See all stats →" })}</Link></p>
    </section>
  );
}

function Closing() {
  const t = useT(); const { lang } = useLang();
  const { data: st } = usePublicStats();
  return (
    <section className="ed-section ed-wrap" style={{ textAlign: "center" }}>
      <h2 className="reveal">{t({ id: <>Bergabung dengan <em><Count value={st?.total_installed} lang={lang} /></em> rumah.</>, en: <>Join <em><Count value={st?.total_installed} lang={lang} /></em> homes.</> })}</h2>
      <p className="ed-lead reveal" style={{ margin: "26px auto 40px" }}>{t({ id: "Lima menit dari HP. Tanpa root, tanpa kabel.", en: "Five minutes from your phone. No root, no cables." })}</p>
      <div className="ed-cta reveal" style={{ justifyContent: "center" }}>
        <Link className="ed-btn" href="/install">{t({ id: "Mulai pasang", en: "Start installing" })} →</Link>
        <a className="ed-btn ghost" href={latestDownload("phone")}>{t({ id: "Unduh APK HP", en: "Get the phone APK" })}</a>
      </div>
    </section>
  );
}

export default function Home() {
  return (
    <LangProvider>
      <Page current="/"><Hero /><div className="ed-wrap"><Ticker /></div><Essay /><Gallery /><Platforms /><OpenSource /><Closing /></Page>
    </LangProvider>
  );
}
