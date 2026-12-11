"use client";
// The editorial building blocks: masthead, footer, section heads, big numbers, the commit strip and people.
import Link from "next/link";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { useLang, useT } from "./lang";
import { fmt, type Person, type Project } from "./data";
import { RELEASES, REPO } from "@/lib/site";

const NAV = [
  { href: "/", id: "Beranda", en: "Home" },
  { href: "/install", id: "Pasang", en: "Install" },
  { href: "/stats", id: "Statistik", en: "Stats" },
  { href: "/help", id: "Bantuan", en: "Help" },
  { href: "/roadmap", id: "Rencana", en: "Roadmap" },
  { href: "/watch", id: "Tonton", en: "Watch" },
];

export function Masthead({ current }: { current: string }) {
  const { lang, setLang } = useLang();
  const t = useT();
  const [solid, setSolid] = useState(false);
  useEffect(() => {
    const on = () => setSolid(window.scrollY > 24);
    on(); window.addEventListener("scroll", on, { passive: true });
    return () => window.removeEventListener("scroll", on);
  }, []);
  return (
    <header className={`ed-mast${solid ? " solid" : ""}`}>
      <Link href="/" className="ed-logo" aria-label="ONCE">
        <img src="/assets/logo-mark.svg" alt="" width={28} height={28} />
        <span>ONCE</span>
      </Link>
      <nav aria-label={t({ id: "Menu utama", en: "Main menu" })}>
        {NAV.map((n) => (
          <Link key={n.href} href={n.href} className={current === n.href ? "on" : ""} aria-current={current === n.href ? "page" : undefined}>{n[lang]}</Link>
        ))}
      </nav>
      <div className="ed-mast-right">
        <button type="button" className="ed-lang" onClick={() => setLang(lang === "id" ? "en" : "id")} aria-label="Language">
          <b className={lang === "id" ? "on" : ""}>ID</b><i>/</i><b className={lang === "en" ? "on" : ""}>EN</b>
        </button>
        <a className="ed-btn small" href="/install#unduh">{t({ id: "Unduh", en: "Download" })}</a>
      </div>
    </header>
  );
}

export function Footer() {
  const t = useT();
  return (
    <footer className="ed-foot">
      <div className="ed-foot-big">ONCE<span>.</span></div>
      <p className="ed-foot-tag">{t({ id: "One Calm Experience. TV yang tenang dan mudah, untuk seisi rumah.", en: "One Calm Experience. Calm, simple TV for the whole home." })}</p>
      <div className="ed-foot-cols">
        <div><small>{t({ id: "Produk", en: "Product" })}</small><Link href="/install">{t({ id: "Panduan pasang", en: "Install guide" })}</Link><a href={RELEASES + "/latest"}>{t({ id: "Rilis terbaru", en: "Latest release" })}</a><Link href="/watch">{t({ id: "Tonton di browser", en: "Watch in the browser" })}</Link></div>
        <div><small>{t({ id: "Terbuka", en: "Open" })}</small><Link href="/stats">{t({ id: "Statistik publik", en: "Public stats" })}</Link><Link href="/roadmap">{t({ id: "Rencana", en: "Roadmap" })}</Link><a href={`https://github.com/${REPO}`}>GitHub</a></div>
        <div><small>{t({ id: "Bantuan", en: "Help" })}</small><a href={`https://github.com/${REPO}/issues/new/choose`}>{t({ id: "Laporkan masalah", en: "Report a problem" })}</a><a href="https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n">WhatsApp</a></div>
        <div><small>{t({ id: "Legal", en: "Legal" })}</small><Link href="/about">{t({ id: "Tentang ONCE", en: "About ONCE" })}</Link><Link href="/privacy">{t({ id: "Kebijakan privasi", en: "Privacy policy" })}</Link><Link href="/terms">{t({ id: "Syarat & ketentuan", en: "Terms of use" })}</Link></div>
      </div>
      <p className="ed-foot-fine">GPL-3.0 · {t({ id: "Tanpa iklan, tanpa akun.", en: "No ads, no account." })} · kousozo · Indonesia</p>
    </footer>
  );
}

/** "§ 03 — Built in the open": numbered kicker, then the headline. */
export function SectionHead({ n, kicker, title, lead }: { n: string; kicker: string; title: ReactNode; lead?: ReactNode }) {
  return (
    <div className="ed-head reveal">
      <div className="ed-kicker"><span>§ {n}</span><i />{kicker}</div>
      <h2>{title}</h2>
      {lead && <p className="ed-lead">{lead}</p>}
    </div>
  );
}

/** A number that counts up the first time it scrolls into view. */
export function Count({ value, lang }: { value: number | null | undefined; lang: string }) {
  const ref = useRef<HTMLSpanElement>(null);
  const [shown, setShown] = useState<number | null>(null);
  useEffect(() => {
    if (value == null) return;
    const el = ref.current;
    if (!el || matchMedia("(prefers-reduced-motion: reduce)").matches) { setShown(value); return; }
    const io = new IntersectionObserver(([e]) => {
      if (!e.isIntersecting) return;
      io.disconnect();
      const t0 = performance.now(), dur = 1100;
      const step = (t: number) => { const k = Math.min(1, (t - t0) / dur); setShown(Math.round(value * (1 - Math.pow(1 - k, 3)))); if (k < 1) requestAnimationFrame(step); };
      requestAnimationFrame(step);
    });
    io.observe(el);
    return () => io.disconnect();
  }, [value]);
  return <span ref={ref}>{value == null ? "—" : fmt(shown ?? 0, lang)}</span>;
}

export function Figure({ value, label, note, lang }: { value: number | null | undefined; label: string; note?: string; lang: string }) {
  return (
    <div className="ed-fig">
      <b><Count value={value} lang={lang} /></b>
      <span>{label}</span>
      {note && <small>{note}</small>}
    </div>
  );
}

/** 52 weeks of commits, one bar each (GitHub's own weekly totals). */
export function CommitStrip({ p }: { p: Project | null }) {
  const t = useT();
  const { lang } = useLang();
  if (!p?.weeks) return <p className="ed-muted">{t({ id: "GitHub masih menghitung aktivitas mingguan. Coba lagi sebentar lagi.", en: "GitHub is still computing weekly activity. Check back shortly." })}</p>;
  const max = Math.max(1, ...p.weeks.map((w) => w.commits));
  return (
    <figure className="ed-strip">
      <div className="ed-strip-bars" role="img" aria-label={t({ id: "Commit per minggu, 52 minggu terakhir", en: "Commits per week, last 52 weeks" })}>
        {p.weeks.map((w) => <i key={w.week} title={`${w.week}: ${w.commits}`} style={{ height: `${Math.max(w.commits ? 6 : 2, (w.commits / max) * 100)}%` }} className={w.commits ? "" : "zero"} />)}
      </div>
      <figcaption>
        <span>{p.weeks[0].week}</span>
        <span>{t({ id: `${fmt(p.commits_year, lang)} commit dalam 12 bulan · aktif ${p.active_weeks} dari ${p.weeks_since_start} minggu sejak proyek dimulai`, en: `${fmt(p.commits_year, lang)} commits in 12 months · active ${p.active_weeks} of ${p.weeks_since_start} weeks since the project began` })}</span>
        <span>{p.weeks[p.weeks.length - 1].week}</span>
      </figcaption>
    </figure>
  );
}

export function People({ people, unit }: { people: Person[]; unit: (p: Person) => string }) {
  if (!people.length) return <p className="ed-muted">—</p>;
  return (
    <ul className="ed-people">
      {people.map((p) => (
        <li key={p.login}>
          <a href={`https://github.com/${p.login}`} title={`${p.login} · ${unit(p)}`}>
            <img src={`${p.avatar}${p.avatar.includes("?") ? "&" : "?"}s=96`} alt="" width={48} height={48} loading="lazy" />
            <span>{p.login}</span><small>{unit(p)}</small>
          </a>
        </li>
      ))}
    </ul>
  );
}

/** Fades blocks in as they scroll into view (CSS .reveal / .in). */
export function useReveal() {
  useEffect(() => {
    const els = document.querySelectorAll(".reveal:not(.in)");
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) { els.forEach((e) => e.classList.add("in")); return; }
    const io = new IntersectionObserver((es) => es.forEach((e) => { if (e.isIntersecting) { e.target.classList.add("in"); io.unobserve(e.target); } }), { rootMargin: "0px 0px -8% 0px" });
    els.forEach((e) => io.observe(e));
    return () => io.disconnect();
  });
}

export function Page({ current, children }: { current: string; children: ReactNode }) {
  useReveal();
  return (
    <div className="ed">
      <Masthead current={current} />
      <main>{children}</main>
      <Footer />
    </div>
  );
}
