"use client";
// The whole system on one sheet. Pick something you do at home, and the message travels the real route.
import { useEffect, useRef, useState } from "react";
import { useT } from "../lang";
import { SectionHead } from "../parts";

type Two = { id: string; en: string };
const N: Record<string, { x: number; y: number; name: Two; sub: Two }> = {
  lists: { x: 13, y: 16, name: { id: "Daftar publik", en: "Public lists" }, sub: { id: "Saluran dan jadwal", en: "Channels and guides" } },
  streams: { x: 13, y: 50, name: { id: "Server saluran", en: "Channel servers" }, sub: { id: "Milik stasiunnya", en: "The stations' own" } },
  github: { x: 13, y: 84, name: { id: "GitHub", en: "GitHub" }, sub: { id: "Kode dan rilis", en: "Code and releases" } },
  tv: { x: 50, y: 40, name: { id: "TV", en: "TV" }, sub: { id: "ONCE Home", en: "ONCE Home" } },
  server: { x: 50, y: 84, name: { id: "Server ONCE", en: "ONCE server" }, sub: { id: "Kebijakan versi, saluran 000", en: "Version policy, channel 000" } },
  phone: { x: 87, y: 40, name: { id: "HP", en: "Phone" }, sub: { id: "Remote dan pemasang", en: "Remote and installer" } },
};
const FLOWS: { k: string; name: Two; steps: { from: string; to: string; id: string; en: string }[] }[] = [
  { k: "watch", name: { id: "Menonton Live TV", en: "Watching live TV" }, steps: [
    { from: "lists", to: "tv", id: "TV mengambil daftar saluran publik dan jadwal acaranya, lalu menyimpannya.", en: "The TV fetches public channel lists and guides, and keeps them." },
    { from: "tv", to: "streams", id: "Saat saluran dibuka, TV menguji server-servernya dan memilih yang terbaik.", en: "When a channel opens, the TV tests its servers and picks the best." },
    { from: "streams", to: "tv", id: "Video mengalir langsung dari stasiun ke TV. Tidak lewat server ONCE.", en: "Video flows straight from the station to the TV, not through ONCE's server." }] },
  { k: "remote", name: { id: "HP jadi remote", en: "Phone as remote" }, steps: [
    { from: "tv", to: "phone", id: "TV memperkenalkan diri di Wi-Fi rumah, dan HP menemukannya.", en: "The TV introduces itself on the home Wi-Fi, and the phone finds it." },
    { from: "phone", to: "tv", id: "Tiap tekanan tombol dikirim langsung ke TV lewat Wi-Fi yang sama.", en: "Every press goes straight to the TV over the same Wi-Fi." }] },
  { k: "install", name: { id: "Memasang ke TV", en: "Installing on a TV" }, steps: [
    { from: "github", to: "phone", id: "Kamu mengunduh aplikasi HP. Aplikasi untuk TV sudah ada di dalamnya.", en: "You download the phone app. The TV app is already inside it." },
    { from: "phone", to: "tv", id: "HP mengirimnya ke TV lewat Wi-Fi dan memasangnya setelah kamu menyetujui di layar TV.", en: "The phone sends it over Wi-Fi and installs it once you allow it on the TV." }] },
  { k: "update", name: { id: "Pembaruan", en: "Updates" }, steps: [
    { from: "tv", to: "server", id: "TV memberi kabar dengan ID acak, tanpa nama atau email, dan bertanya versi yang berlaku.", en: "The TV checks in with a random ID, no name or email, and asks which version is current." },
    { from: "github", to: "tv", id: "Versi baru diunduh dari GitHub, dan sidik jari filenya dicocokkan sebelum dipasang.", en: "The new version comes from GitHub, and the file's fingerprint is checked before it installs." }] },
];
const line = (a: string, b: string) => { const p = N[a], q = N[b], bend = p.x === q.x ? 0 : (q.y - p.y) * 0.2; return `M${p.x * 10} ${p.y * 5.2} C ${(p.x + (q.x - p.x) * 0.45) * 10} ${(p.y + bend) * 5.2}, ${(p.x + (q.x - p.x) * 0.55) * 10} ${(q.y - bend) * 5.2}, ${q.x * 10} ${q.y * 5.2}`; };
const EDGES = [...new Set(FLOWS.flatMap((f) => f.steps.map((s) => [s.from, s.to].sort().join(">"))))].map((e) => e.split(">"));

export default function SystemMap() {
  const t = useT(), [flow, setFlow] = useState(0), [step, setStep] = useState(0), dot = useRef<SVGCircleElement>(null), path = useRef<SVGPathElement>(null), box = useRef<HTMLElement>(null), touched = useRef(false);
  const f = FLOWS[flow], s = f.steps[step];
  useEffect(() => { // the message travels, then the next step begins
    if (matchMedia("(prefers-reduced-motion: reduce)").matches) return; let kill = () => {}, off = false;
    const io = new IntersectionObserver(([e]) => {
      if (!e.isIntersecting) return; io.disconnect();
      import("gsap").then(({ gsap }) => {
        const p = path.current, d = dot.current; if (off || !p || !d) return; const len = p.getTotalLength(), o = { k: 0 };
        const place = () => { const q = p.getPointAtLength(o.k * len); d.setAttribute("cx", String(q.x)); d.setAttribute("cy", String(q.y)); };
        const tl = gsap.timeline({ onComplete: () => setStep((x) => (x + 1) % f.steps.length) });
        tl.set(p, { strokeDasharray: len, strokeDashoffset: len }).to(p, { strokeDashoffset: 0, duration: 1.1, ease: "power2.inOut" }).to(o, { k: 1, duration: 1.5, repeat: 1, repeatDelay: 0.2, ease: "power1.inOut", onUpdate: place }, 0.15).to({}, { duration: 1.6 }); place(); kill = () => tl.kill();
      });
    }, { threshold: 0.35 });
    io.observe(box.current!); return () => { off = true; io.disconnect(); kill(); };
  }, [flow, step, f.steps.length]);
  return (
    <section className="ed-section ed-wrap" id="peta" ref={box}>
      <SectionHead title={t({ id: "Siapa bicara dengan siapa.", en: "Who talks to whom." })} lead={t({ id: "Pilih satu kegiatan, lalu ikuti perjalanannya.", en: "Pick one thing you do, and follow it." })} />
      <div className="ed-tabs" role="group" aria-label={t({ id: "Kegiatan", en: "Activity" })}>{FLOWS.map((x, i) => <button key={x.k} type="button" className={i === flow ? "on" : ""} aria-pressed={i === flow} onClick={() => { touched.current = true; setFlow(i); setStep(0); }}>{t(x.name)}</button>)}</div>
      <div className="mp">
        <div className="mp-sheet" aria-hidden="true">
          <svg viewBox="0 0 1000 520">{EDGES.map(([a, b]) => <path key={a + b} className="edge" d={line(a, b)} />)}<path key={flow + "-" + step} ref={path} className="go" d={line(s.from, s.to)} /><circle ref={dot} r="11" cx={N[s.from].x * 10} cy={N[s.from].y * 5.2} /></svg>
          {Object.entries(N).map(([k, n]) => <div key={k} className={`mp-node ${k}${k === s.from || k === s.to ? " on" : ""}`} style={{ left: `${n.x}%`, top: `${n.y}%` }}><b>{t(n.name)}</b><small>{t(n.sub)}</small></div>)}
        </div>
        <ol className="mp-steps">{f.steps.map((x, i) => <li key={i} className={i === step ? "on" : ""}><button type="button" aria-current={i === step ? "step" : undefined} onClick={() => setStep(i)}><small>{t(N[x.from].name)} → {t(N[x.to].name)}</small><span>{t({ id: x.id, en: x.en })}</span></button></li>)}</ol>
      </div>
    </section>
  );
}
