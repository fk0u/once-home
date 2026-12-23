"use client";
// The TV opens as you scroll: five layers, one for each thing that happens between OK and the picture. GSAP drives one timeline
// from the scroll position; the layers are plain elements in CSS 3D, so there is no 3D library to load. With reduced
// motion or without JavaScript the same five steps are a normal list.
import { useEffect, useRef, useState } from "react";
import { useT } from "../lang";
import { Mark } from "../try/apps";

const SRC = "https://github.com/fk0u/once-home/blob/main/core/src/main/kotlin/tech/kousozo/tahoetv/core/";
const STEPS = [
  { id: ["Muat", "Daftar saluran publik diambil dari beberapa sumber sekaligus. Saluran negaramu muncul duluan, sisanya menyusul."], en: ["Load", "Public channel lists come from several sources at once. Your country's channels show first, the rest follow."], src: "Sources" },
  { id: ["Susun", "Saluran yang sama dari sumber berbeda jadi satu. Yang lain disimpan sebagai cadangan, bukan muncul dobel di layar."], en: ["Arrange", "The same channel from different sources becomes one. The others are kept as backups instead of showing up twice."], src: "LocalTv" },
  { id: ["Periksa", "Tiap server ditanya: masih siaran, rekaman ulang, atau mati? Yang hidup diberi nilai 0 sampai 100."], en: ["Check", "Every server is asked: live, a replay, or dead? The live ones get a score from 0 to 100."], src: "StreamSelector" },
  { id: ["Putar", "Server terbaik diputar. ONCE menyimpan persediaan video, dan belajar server mana yang sering tersendat."], en: ["Play", "The best server plays. ONCE keeps video in hand, and learns which servers tend to stall."], src: "SmoothPlay" },
  { id: ["Pulihkan", "Gambar tidak muncul dalam 20 detik, atau siarannya putus? Cadangan berikutnya langsung dicoba."], en: ["Recover", "No picture within 20 seconds, or the stream drops? The next backup is tried at once."], src: "SourceHealth" },
];

const ART = [
  <div key="0" className="b-load">{[92, 64, 78, 50, 86, 70].map((w, i) => <s key={i} style={{ width: `${w}%` }} />)}</div>,
  <div key="1" className="b-merge"><s /><s /><s><Mark /></s></div>,
  <div key="2" className="b-check">{[["91", 91], ["74", 74], ["38", 38], ["×", 6]].map(([l, w]) => <p key={l}><s style={{ width: `${w}%` }} /><b>{l}</b></p>)}</div>,
  <div key="3" className="b-play"><s /><svg viewBox="0 0 24 24"><path d="M8 5.5v13l11-6.5Z" /></svg></div>,
  <div key="4" className="b-back"><s>1</s><s>2</s><s>3</s></div>,
];

export default function Anatomy() {
  const t = useT(), root = useRef<HTMLElement>(null), [at, setAt] = useState(0), [flat, setFlat] = useState(false), [still, setStill] = useState(true);
  useEffect(() => { // same query as engine.css; a phone that is turned upright gets the animation after all
    const m = matchMedia("(prefers-reduced-motion: reduce), (max-height: 520px)"), on = () => setStill(m.matches);
    on(); m.addEventListener("change", on); return () => m.removeEventListener("change", on);
  }, []);
  useEffect(() => {
    if (still) return; const el = root.current!; let undo = () => {}, gone = false;
    const io = new IntersectionObserver(([e]) => { // GSAP is fetched when the section comes near
      if (!e.isIntersecting) return; io.disconnect();
      Promise.all([import("gsap"), import("gsap/ScrollTrigger")]).then(([{ gsap }, { ScrollTrigger }]) => {
        if (gone) return; gsap.registerPlugin(ScrollTrigger);
        const ctx = gsap.context(() => {
          const q = gsap.utils.selector(el), layers = q(".an-layer"), n = layers.length, small = innerWidth < 881, gap = small ? 58 : 92;
          const tl = gsap.timeline({ defaults: { ease: "power2.inOut" }, scrollTrigger: { trigger: el, start: "top top", end: "bottom bottom", scrub: 0.7, onUpdate: (s) => setAt(Math.min(n - 1, Math.max(0, Math.floor(s.progress * tl.duration() - 0.85)))) } });
          // 1: turn and open
          tl.to(q(".an-tv"), { rotationY: small ? -34 : -40, rotationX: small ? 14 : 10, scale: small ? 0.66 : 0.76, duration: 0.9 }, 0)
            .to(q(".an-front"), { z: gap * 3.5, duration: 0.9 }, 0).to(q(".an-front"), { x: "-16%", opacity: 0.35, duration: 0.4 }, 0.95).to(q(".an-shell"), { z: -gap * 3.1, duration: 0.9 }, 0);
          layers.forEach((l, i) => tl.to(l, { z: gap * (2.3 - i), opacity: 0.5, duration: 0.9 }, 0));
          // 2…6: each layer comes forward and faces the reader, then goes back
          layers.forEach((l, i) => {
            const s = 1 + i; tl.to(l, { x: "80%", y: small ? "14%" : "20%", scale: small ? 0.86 : 0.84, z: gap * 5.2, rotationY: small ? 30 : 34, rotationX: small ? -12 : -8, opacity: 1, duration: 0.45 }, s).from(l.querySelectorAll("s, b, svg"), { scaleX: 0.15, opacity: 0, stagger: 0.05, duration: 0.35 }, s + 0.1);
            if (i < n - 1) tl.to(l, { x: 0, y: 0, scale: 1, z: gap * (2.3 - i), rotationY: 0, rotationX: 0, opacity: 0.5, duration: 0.4 }, s + 0.75);
          });
          // 7: closed again, playing
          tl.to(layers, { x: 0, y: 0, scale: 1, z: 0, rotationY: 0, rotationX: 0, opacity: 0, duration: 0.8 }, n + 1).to(q(".an-front, .an-shell"), { x: 0, z: 0, opacity: 1, duration: 0.8 }, n + 1).to(q(".an-tv"), { rotationY: -10, rotationX: 3, scale: 0.92, duration: 0.8 }, n + 1).to(q(".an-screen"), { backgroundColor: "#1b120d", duration: 0.4 }, n + 1.3).fromTo(q(".an-screen svg"), { opacity: 0, scale: 0.5 }, { opacity: 1, scale: 1, duration: 0.5 }, n + 1.4);
        }, el);
        undo = () => ctx.revert();
      }).catch(() => { if (!gone) setFlat(true); }); // no animation: the steps become a list
    }, { rootMargin: "60% 0px" });
    io.observe(el); return () => { gone = true; io.disconnect(); undo(); setAt(0); };
  }, [still]);
  return (
    <section className={`an${flat ? " flat" : ""}`} ref={root} aria-label={t({ id: "Lima langkah di dalam TV", en: "Five steps inside the TV" })}>
      <div className="an-pin">
        <ol className="an-text">{STEPS.map((s, i) => <li key={s.src} className={i === at ? "on" : ""}><h2>{t({ id: s.id[0], en: s.en[0] })}</h2><p>{t({ id: s.id[1], en: s.en[1] })}</p><a href={`${SRC}${s.src}.kt`}>{s.src}.kt</a></li>)}</ol>
        <div className="an-view" aria-hidden="true"><div className="an-tv">
          <div className="an-shell" />
          {[...ART].reverse().map((a, i) => <div key={i} className={`an-layer l${ART.length - i}`}>{a}</div>).reverse()}
          <div className="an-front"><div className="an-screen"><Mark /></div></div>
        </div></div>
        <div className="an-dots" aria-hidden="true">{STEPS.map((s, i) => <i key={s.src} className={i === at ? "on" : ""} />)}</div>
      </div>
    </section>
  );
}
