"use client";
// /try: ONCE before you install it. A TV on the meadow, its remote in your hand, and six small things worth trying.
import Link from "next/link";
import { useCallback, useEffect, useRef, useState } from "react";
import "../editorial.css";
import "./try.css";
import { LangProvider, useT } from "../lang";
import { Page } from "../parts";
import Tv, { type Did, type Key, type TvHandle } from "./Tv";
import type { Look } from "./apps";

const TASKS: { k: Did; id: [string, string]; en: [string, string] }[] = [
  { k: "move", id: ["Geser fokus di Dock", "Tekan kanan. Hanya satu hal yang menyala, jadi tidak ada yang tersesat."], en: ["Move along the Dock", "Press right. Only one thing lights up, so nobody gets lost."] },
  { k: "live", id: ["Buka ONCE Live", "Browsermu langsung menguji server saluran, yang menjawab naik ke depan."], en: ["Open ONCE Live", "Your browser tests the channels' servers at once; those that answer move to the front."] },
  { k: "zap", id: ["Ganti saluran", "Saat menonton, tekan CH + atau CH −. Seperti TV biasa."], en: ["Change the channel", "While watching, press CH + or CH −. Like any TV."] },
  { k: "look", id: ["Ganti tema", "Empat wajah, tombolnya tetap sama."], en: ["Change the look", "Four faces, the same buttons."] },
  { k: "guide", id: ["Intip jadwal 000", "Ini jadwal asli yang sedang disiarkan sekarang."], en: ["Peek at the 000 guide", "The real schedule, on air right now."] },
  { k: "calm", id: ["Tenangkan layar", "Coba malam hari. Bukit di belakang TV ikut gelap."], en: ["Settle the screen", "Made for the night. The hills behind the TV darken too."] },
];

function Remote({ press }: { press: (k: Key) => void }) {
  const t = useT();
  const B = ({ k, label, children, c = "" }: { k: Key; label: string; children: React.ReactNode; c?: string }) => <button type="button" className={`rk ${k} ${c}`} aria-label={label} onClick={() => { navigator.vibrate?.(8); press(k); }}>{children}</button>;
  const A = ({ r }: { r: number }) => <svg viewBox="0 0 24 24" style={{ rotate: `${r}deg` }} aria-hidden="true"><path d="m6 15 6-6 6 6" fill="none" stroke="currentColor" strokeWidth="2.4" strokeLinecap="round" strokeLinejoin="round" /></svg>;
  return (
    <div className="tr-remote" role="group" aria-label={t({ id: "Remote", en: "Remote" })}>
      <div className="pad">
        <B k="up" label={t({ id: "Atas", en: "Up" })}><A r={0} /></B><B k="left" label={t({ id: "Kiri", en: "Left" })}><A r={-90} /></B><B k="ok" label="OK">OK</B><B k="right" label={t({ id: "Kanan", en: "Right" })}><A r={90} /></B><B k="down" label={t({ id: "Bawah", en: "Down" })}><A r={180} /></B>
      </div>
      <div className="row"><B k="back" label={t({ id: "Kembali", en: "Back" })}>{t({ id: "Kembali", en: "Back" })}</B><B k="home" label={t({ id: "Beranda", en: "Home" })}>{t({ id: "Beranda", en: "Home" })}</B></div>
      <div className="row"><B k="prev" label={t({ id: "Saluran sebelumnya", en: "Previous channel" })}>CH −</B><B k="next" label={t({ id: "Saluran berikutnya", en: "Next channel" })}>CH +</B></div>
    </div>
  );
}

function Body() {
  const t = useT();
  const tv = useRef<TvHandle>(null), stage = useRef<HTMLElement>(null), gs = useRef<typeof import("gsap").gsap | null>(null);
  const [look, setLook] = useState<Look>("tvos"), [done, setDone] = useState<Did[]>([]), [night, setNight] = useState(false), [calm, setCalm] = useState(false);
  const did = useCallback((d: Did) => setDone((x) => (x.includes(d) ? x : [...x, d])), []);
  const screen = useCallback((s: string) => setCalm(s === "calm"), []);
  const still = () => matchMedia("(prefers-reduced-motion: reduce)").matches;

  useEffect(() => {
    const h = new Date().getHours(); setNight(h >= 18 || h < 5); if (still()) return; let off = () => {};
    import("gsap").then(({ gsap }) => {
      gs.current = gsap; const el = stage.current; if (!el) return; const shell = el.querySelector(".tr-shell"), remote = el.querySelector(".tr-remote");
      // the TV turns a little toward the pointer, like something that stands there
      if (!matchMedia("(pointer: fine)").matches) return;
      const rx = gsap.quickTo(shell, "rotationX", { duration: 0.9, ease: "power3" }), ry = gsap.quickTo(shell, "rotationY", { duration: 0.9, ease: "power3" }), y = gsap.quickTo(remote, "y", { duration: 1.2, ease: "power3" });
      const move = (e: PointerEvent) => { const x = e.clientX / innerWidth - 0.5, v = e.clientY / innerHeight - 0.5; ry(x * 7); rx(v * -4); y(v * -12); };
      el.addEventListener("pointermove", move); off = () => el.removeEventListener("pointermove", move);
    });
    return () => { off(); gs.current?.killTweensOf("*"); };
  }, []);

  useEffect(() => { // the arrow keys work without a click first, while the TV is in view and nothing else has the keyboard
    const on = (e: KeyboardEvent) => {
      const a = document.activeElement, free = !a || a === document.body || (!!a.closest(".tr-remote") && e.key.startsWith("Arrow")); if (e.defaultPrevented || !free) return;
      const r = stage.current?.querySelector(".tv-glass")?.getBoundingClientRect(); if (!r || r.top < 0 || r.bottom > innerHeight || !/^(Arrow|Enter$|Escape$)/.test(e.key)) return;
      tv.current?.key(e);
    };
    addEventListener("keydown", on); return () => removeEventListener("keydown", on);
  }, []);

  const press = (k: Key) => {
    tv.current?.press(k); const g = gs.current; if (!g) return;
    const d = { left: { x: -5 }, right: { x: 5 }, up: { y: -4 }, down: { y: 4 } }[k as "left"];
    if (d) g.fromTo(".tr-shell .tv-glass", d, { x: 0, y: 0, duration: 0.5, ease: "elastic.out(1, .5)" }); // the picture leans with the press
    else if (k === "ok") g.fromTo(".tr-knob", { scale: 1.8 }, { scale: 1, duration: 0.7, ease: "power3.out" });
  };
  useEffect(() => { // a finished task lands with a small bounce
    const g = gs.current; if (!g || !done.length) return; g.fromTo(`[data-task="${done[done.length - 1]}"] i`, { scale: 0.2, rotate: -40 }, { scale: 1, rotate: 0, duration: 0.8, ease: "elastic.out(1, .45)" });
    if (done.length === TASKS.length) g.fromTo(".tr-done", { y: 18, opacity: 0 }, { y: 0, opacity: 1, duration: 0.9, ease: "power3.out" });
  }, [done]);

  return (
    <Page current="/try">
      <section className={`tr-stage${night || calm ? " night" : ""}`} ref={stage}>
        <i className="tr-sky" aria-hidden="true" />
        <div className="tr-head"><h1>{t({ id: "Coba dulu, baru pasang.", en: "Try it before you install." })}</h1><p>{t({ id: "TV ini sungguhan jalan. Pakai remotenya, klik layarnya, atau tekan tombol panah.", en: "This TV really works. Use the remote, click the screen, or press the arrow keys." })}</p></div>
        <div className="tr-room">
          <div className="tr-shell"><div className="tr-case"><div className="tv-glass"><Tv ref={tv} look={look} setLook={setLook} onDid={did} onScreen={screen} /></div><div className="tr-chin" aria-hidden="true"><s /><s /><s /><s /><s /><i className="tr-knob" /></div></div><span className="tr-leg" /><span className="tr-leg r" /></div>
          <Remote press={press} />
        </div>
      </section>
      <section className="ed-section ed-wrap">
        <div className="ed-head"><h2>{t({ id: "Enam hal, dua menit.", en: "Six things, two minutes." })}</h2><p className="ed-lead">{t({ id: "Daftar ini tercentang sendiri selagi kamu mencoba.", en: "The list ticks itself off while you try." })}</p></div>
        <ol className="tr-tasks">{TASKS.map((x) => <li key={x.k} data-task={x.k} className={done.includes(x.k) ? "ok" : ""}><i aria-hidden="true"><svg viewBox="0 0 24 24"><path d="m5 12.5 4.5 4.5L19 7.5" /></svg></i><div><h3>{t({ id: x.id[0], en: x.en[0] })}{done.includes(x.k) && <span className="sr"> ({t({ id: "sudah", en: "done" })})</span>}</h3><p>{t({ id: x.id[1], en: x.en[1] })}</p></div></li>)}</ol>
        <div className="tr-done"><p>{done.length === TASKS.length ? t({ id: "Kamu sudah bisa memakai ONCE. Tinggal pasang di TV-mu.", en: "You already know ONCE. Now put it on your TV." }) : t({ id: "Di TV asli ada lebih banyak: aplikasimu sendiri, cuaca, jadwal salat, profil anak, dan rekaman.", en: "The real TV has more: your own apps, the weather, prayer times, kids' profiles and recordings." })}</p>
          <div className="ed-cta"><Link className="ed-btn" href="/install">{t({ id: "Pasang ONCE", en: "Install ONCE" })}</Link><Link className="ed-btn ghost" href="/engine">{t({ id: "Lihat cara kerjanya", en: "See how it works" })}</Link></div></div>
      </section>
    </Page>
  );
}
export default function Try() { return <LangProvider><Body /></LangProvider>; }
