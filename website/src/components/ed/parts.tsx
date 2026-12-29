"use client";
// The editorial building blocks: masthead, footer, section heads, big numbers, the commit strip and people.
import Link from "next/link";
import { useEffect, useRef, useState, type CSSProperties, type ReactNode } from "react";
import { useLang, useT } from "./lang";
import { fmt, type Person, type Project } from "./data";
import { RELEASES, REPO } from "@/lib/site";

const NAV = [
  { href: "/try", id: "Coba", en: "Try it" },
  { href: "/engine", id: "Cara kerja", en: "How it works" },
  { href: "/watch", id: "Tonton", en: "Watch" },
  { href: "/install", id: "Pasang", en: "Install" },
  { href: "/help", id: "Bantuan", en: "Help" },
  { href: "/stats", id: "Statistik", en: "Stats" },
  { href: "/roadmap", id: "Rencana", en: "Roadmap" },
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
        <button type="button" className="ed-lang" onClick={() => setLang(lang === "id" ? "en" : "id")} aria-label={lang === "id" ? "ID / EN, ganti bahasa" : "ID / EN, change language"}>
          <b className={lang === "id" ? "on" : ""}>ID</b><i>/</i><b className={lang === "en" ? "on" : ""}>EN</b>
        </button>
        <a className="ed-btn small" href="/install#unduh">{t({ id: "Unduh", en: "Download" })}</a>
        <Menu current={current} />
      </div>
    </header>
  );
}

const HINT: Record<string, { id: string; en: string }> = {
  "/try": { id: "TV-nya di browsermu", en: "The TV, in your browser" },
  "/engine": { id: "Bongkar mesinnya", en: "Open the engine" },
  "/install": { id: "Lima menit dari HP", en: "Five minutes from your phone" },
  "/stats": { id: "Angka yang jujur", en: "Honest numbers" },
  "/help": { id: "Tanya jawab", en: "Questions, answered" },
  "/roadmap": { id: "Yang berikutnya", en: "What comes next" },
  "/watch": { id: "Live TV di browser", en: "Live TV in the browser" },
};

/** Phones: the whole meadow becomes the menu, in the light of the visitor's own hour. A <dialog> brings focus and Esc handling. */
function Menu({ current }: { current: string }) {
  const { lang, setLang } = useLang();
  const t = useT();
  const box = useRef<HTMLDialogElement>(null);
  const [hour, setHour] = useState(8);
  const open = () => { setHour(new Date().getHours()); box.current?.showModal(); };
  const close = () => box.current?.close();
  useEffect(() => { // turned to landscape or widened: the full navigation is back
    const wide = matchMedia("(min-width: 1081px)"), on = () => wide.matches && box.current?.close();
    wide.addEventListener("change", on); return () => wide.removeEventListener("change", on);
  }, []);
  const night = hour >= 18 || hour < 5;
  const hello = hour >= 5 && hour < 11 ? { id: "Selamat pagi.", en: "Good morning." } : hour >= 11 && hour < 15 ? { id: "Selamat siang.", en: "Good afternoon." } : hour >= 15 && hour < 18 ? { id: "Selamat sore.", en: "Good afternoon." } : { id: "Selamat malam.", en: "Good evening." };
  return (
    <>
      <button type="button" className="ed-burger" onClick={open} aria-haspopup="dialog" aria-label={t({ id: "Buka menu", en: "Open menu" })}><i /><i /></button>
      <dialog ref={box} className={`ed-menu ${night ? "night" : "day"}`} aria-label={t({ id: "Menu", en: "Menu" })}>
        <div className="top">
          <Link href="/" className="ed-logo" onClick={close}><img src="/assets/logo-mark.svg" alt="" width={28} height={28} /><span>ONCE</span></Link>
          <button type="button" className="ed-burger x" onClick={close} aria-label={t({ id: "Tutup menu", en: "Close menu" })}><i /><i /></button>
        </div>
        <p className="hello">{t(hello)}</p>
        <nav aria-label={t({ id: "Menu utama", en: "Main menu" })}>
          {NAV.map((n, i) => (
            <Link key={n.href} href={n.href} onClick={close} className={current === n.href ? "on" : ""} aria-current={current === n.href ? "page" : undefined} style={{ "--i": i } as CSSProperties}>
              <b>{n[lang]}</b>{HINT[n.href] && <small>{t(HINT[n.href])}</small>}
            </Link>
          ))}
        </nav>
        <div className="end">
          <a className="ed-btn" href="/install#unduh" onClick={close}>{t({ id: "Unduh ONCE", en: "Download ONCE" })}</a>
          <button type="button" className="ed-btn glass" onClick={() => setLang(lang === "id" ? "en" : "id")}>{lang === "id" ? "English" : "Indonesia"}</button>
        </div>
      </dialog>
    </>
  );
}

export function Footer() {
  const t = useT();
  return (
    <footer className="ed-foot">
      <img className="ed-foot-mark" src="/assets/logo-mark.svg" alt="ONCE" width={72} height={72} />
      <p className="ed-foot-tag">{t({ id: "One Calm Experience. TV yang tenang dan mudah, untuk seisi rumah.", en: "One Calm Experience. Calm, simple TV for the whole home." })}</p>
      <div className="ed-foot-cols">
        <div><small>{t({ id: "Produk", en: "Product" })}</small><Link href="/install">{t({ id: "Panduan pasang", en: "Install guide" })}</Link><a href={RELEASES + "/latest"}>{t({ id: "Rilis terbaru", en: "Latest release" })}</a><Link href="/try">{t({ id: "Coba di browser", en: "Try it in the browser" })}</Link><Link href="/watch">{t({ id: "Tonton di browser", en: "Watch in the browser" })}</Link></div>
        <div><small>{t({ id: "Terbuka", en: "Open" })}</small><Link href="/engine">{t({ id: "Cara kerja", en: "How it works" })}</Link><Link href="/stats">{t({ id: "Statistik publik", en: "Public stats" })}</Link><Link href="/roadmap">{t({ id: "Rencana", en: "Roadmap" })}</Link><a href={`https://github.com/${REPO}`}>GitHub</a></div>
        <div><small>{t({ id: "Bantuan", en: "Help" })}</small><a href={`https://github.com/${REPO}/issues/new/choose`}>{t({ id: "Laporkan masalah", en: "Report a problem" })}</a><a href="https://whatsapp.com/channel/0029VbE4YqRBvvsozUIyJ42n">WhatsApp</a></div>
        <div><small>{t({ id: "Legal", en: "Legal" })}</small><Link href="/about">{t({ id: "Tentang ONCE", en: "About ONCE" })}</Link><Link href="/privacy">{t({ id: "Kebijakan privasi", en: "Privacy policy" })}</Link><Link href="/terms">{t({ id: "Syarat & ketentuan", en: "Terms of use" })}</Link></div>
      </div>
      <p className="ed-foot-fine">GPL-3.0 · {t({ id: "Tanpa iklan, tanpa akun.", en: "No ads, no account." })} · kousozo · Indonesia</p>
    </footer>
  );
}

/** The top of every page but the home page: the hills as a still. The picture is asked for with the HTML, not after the CSS. */
export function Hero({ title, children, issue, note }: { title: ReactNode; children?: ReactNode; issue?: ReactNode; note?: ReactNode }) {
  return (
    <section className="ed-hero ed-wrap">
      <Sky />
      {issue && <div className="ed-issue">{issue}</div>}
      <h1>{title}</h1>
      <div className="ed-hero-row"><p>{children}</p></div>
      {note}
    </section>
  );
}
export function Sky() {
  return <><link rel="preload" as="image" href="/meadow/field-s.webp" media="(max-width: 880px)" fetchPriority="high" /><link rel="preload" as="image" href="/meadow/field.webp" media="(min-width: 881px)" fetchPriority="high" /></>;
}

export function SectionHead({ kicker, title, lead }: { n?: string; kicker?: string; title: ReactNode; lead?: ReactNode }) {
  return (
    <div className="ed-head reveal">
      {kicker && <div className="ed-kicker">{kicker}</div>}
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

/** sky: the home page, where the masthead floats over the meadow (Meadow keeps data-sky current). */
export function Page({ current, children, sky }: { current: string; children: ReactNode; sky?: boolean }) {
  useReveal();
  return (
    <div className="ed" data-sky={sky ? "light" : undefined}>
      <Masthead current={current} />
      <main>{children}</main>
      <Footer />
    </div>
  );
}
