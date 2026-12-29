"use client";
// Two benches that run the app's own rules (lib/engine.ts): which server wins, and what happens on a bad connection.
import { useEffect, useRef, useState } from "react";
import { useLang, useT } from "../lang";
import { SectionHead } from "../parts";
import { fuzzyScore, probe, SimPlayer, SmoothPlay, LADDER, type Note, type Probe } from "@/lib/engine";

type Server = { id: string; ms: number; h: number; mbps: number; abr: boolean };
const START: Server[] = [{ id: "A", ms: 180, h: 720, mbps: 2.5, abr: true }, { id: "B", ms: 900, h: 1080, mbps: 5, abr: false }, { id: "C", ms: 2400, h: 1080, mbps: 6, abr: true }];
const HEIGHTS = [240, 360, 480, 720, 1080];
const still = () => matchMedia("(prefers-reduced-motion: reduce)").matches;

export function ServerLab() {
  const t = useT(), [servers, setServers] = useState(START), box = useRef<HTMLDivElement>(null);
  const scored = servers.map((s) => ({ ...s, score: fuzzyScore(s.ms, s.h, s.mbps * 1e6, s.abr) })), best = scored.reduce((a, b) => (b.score > a.score ? b : a)).id;
  const set = (id: string, p: Partial<Server>) => setServers((x) => x.map((s) => (s.id === id ? { ...s, ...p } : s)));
  const first = useRef(best);
  useEffect(() => { if (first.current === best) return; first.current = best; if (still()) return; import("gsap").then(({ gsap }) => { const el = box.current?.querySelector(`[data-s="${best}"]`); if (el) gsap.fromTo(el, { y: -10 }, { y: 0, duration: 0.8, ease: "elastic.out(1, .5)" }); }); }, [best]);
  return (
    <section className="ed-section ed-wrap" id="server">
      <SectionHead title={t({ id: "Tiga server, satu saluran. Siapa yang menang?", en: "Three servers, one channel. Which one wins?" })} lead={t({ id: "Geser angkanya. Rumus penilaiannya sama persis dengan yang ada di aplikasi.", en: "Move the sliders. The scoring is exactly the one in the app." })} />
      <div className="lb-servers" ref={box}>{scored.map((s) => (
        <div key={s.id} data-s={s.id} className={`lb-server${s.id === best ? " win" : ""}`}>
          <div className="lb-score"><h3>Server {s.id}</h3><b>{Math.round(s.score)}</b></div><div className="lb-bar"><i style={{ width: `${s.score}%` }} /></div>
          <p className="lb-verdict">{s.id === best ? t({ id: "Diputar duluan", en: "Plays first" }) : t({ id: "Cadangan", en: "Backup" })}</p>
          <label>{t({ id: "Waktu jawab", en: "Response time" })}<output>{s.ms} ms</output><input type="range" min={50} max={4000} step={50} value={s.ms} onChange={(e) => set(s.id, { ms: +e.target.value })} /></label>
          <label>{t({ id: "Resolusi", en: "Resolution" })}<output>{s.h}p</output><input type="range" min={0} max={4} step={1} value={HEIGHTS.indexOf(s.h)} aria-valuetext={`${s.h}p`} onChange={(e) => set(s.id, { h: HEIGHTS[+e.target.value] })} /></label>
          <label>{t({ id: "Kecepatan data", en: "Data rate" })}<output>{s.mbps} Mbps</output><input type="range" min={0.5} max={8} step={0.5} value={s.mbps} onChange={(e) => set(s.id, { mbps: +e.target.value })} /></label>
          <label className="lb-check"><input type="checkbox" checked={s.abr} onChange={(e) => set(s.id, { abr: e.target.checked })} />{t({ id: "Kualitas bisa menyesuaikan", en: "Quality can adapt" })}</label>
        </div>))}</div>
      <RealTest />
    </section>
  );
}

type Row = { name: string; url: string } & Probe;
function RealTest() {
  const t = useT(), [rows, setRows] = useState<Row[]>([]), [run, setRun] = useState<"idle" | "busy" | "done" | "fail">("idle");
  const start = async () => {
    setRun("busy"); setRows([]);
    try {
      const d = await fetch("/api/public/channels/preview?q=&group=").then((r) => (r.ok ? r.json() : Promise.reject())); const hosts = new Set<string>();
      const pick = (d.items as { name: string; stream: string }[]).filter((c) => { if (!c.stream) return false; const h = new URL(c.stream).host; if (hosts.has(h) || hosts.size >= 12) return false; hosts.add(h); return true; });
      await Promise.all(pick.map(async (c) => { const p = await probe(c.stream); setRows((r) => [...r, { name: c.name.replace(/\s*[([].*$/, ""), url: c.stream, ...p }].sort((a, b) => b.score - a.score || Number(b.state === "replay") - Number(a.state === "replay"))); }));
      setRun("done");
    } catch { setRun("fail"); }
  };
  const live = rows.filter((r) => r.state === "live");
  const word = (r: Row) => r.state === "live" ? [`${r.ms} ms`, r.height ? `${r.height}p` : "", r.abr ? t({ id: "menyesuaikan", en: "adaptive" }) : ""].filter(Boolean).join(" · ") : r.state === "replay" ? t({ id: "Rekaman ulang, dilewati", en: "A replay, skipped" }) : r.state === "dead" ? t({ id: "Tidak menjawab dengan siaran", en: "Did not answer with a stream" }) : t({ id: "Tidak bisa dites dari browser", en: "Can't be tested from a browser" });
  return (
    <div className="lb-real">
      <div><h3>{t({ id: "Sekarang dengan server sungguhan", en: "Now with real servers" })}</h3><p>{t({ id: "Browsermu menghubungi sampai 12 server saluran publik, lalu menilainya dari koneksimu sendiri. Hasilnya tidak dikirim ke mana pun.", en: "Your browser contacts up to 12 public channel servers and scores them over your own connection. The results are not sent anywhere." })}</p>
        <button type="button" className="ed-btn" onClick={start} disabled={run === "busy"}>{run === "busy" ? t({ id: "Sedang menguji…", en: "Testing…" }) : run === "done" ? t({ id: "Uji lagi", en: "Test again" }) : t({ id: "Uji koneksiku", en: "Test my connection" })}</button>
        <p className="lb-note" role="status">{run === "done" ? t({ id: `${live.length} dari ${rows.length} server siap diputar dari browser ini.${live[0] ? ` Terbaik: ${live[0].name}.` : ""}`, en: `${live.length} of ${rows.length} servers can play from this browser.${live[0] ? ` Best: ${live[0].name}.` : ""}` }) : run === "fail" ? t({ id: "Daftar saluran tidak bisa dibuka. Coba lagi sebentar lagi.", en: "The channel list can't be opened. Try again in a moment." }) : ""}</p></div>
      <ol className="lb-rows">{rows.length ? rows.map((r) => <li key={r.url} className={r.state}><span>{r.name}</span><small>{word(r)}</small><b>{r.state === "live" ? Math.round(r.score) : "–"}</b></li>) : <li className="empty">{t({ id: "Hasilnya muncul di sini.", en: "Results show up here." })}</li>}</ol>
    </div>
  );
}

const NETS = {
  good: { id: "Lancar", en: "Smooth", f: () => 6e6 },
  swing: { id: "Naik turun", en: "Up and down", f: (ms: number) => (ms % 36000 < 20000 ? 8e6 : 0.25e6) },
  cut: { id: "Putus-nyambung", en: "On and off", f: (ms: number) => (ms % 45000 > 30000 ? 0 : 4e6) },
  thin: { id: "Lemah", en: "Weak", f: (ms: number) => (ms % 40000 < 22000 ? 1.3e6 : 0.1e6) },
} as const;
type Net = keyof typeof NETS;
const RATE = 10, SPAN = 120_000, DT = 250; // ten pretend seconds a second, two minutes on the chart
type Sample = { t: number; a: number; b: number; as: boolean; bs: boolean };

export function BufferLab() {
  const t = useT(), { lang } = useLang(), [net, setNet] = useState<Net>("cut"), [log, setLog] = useState<{ n: number; at: number; k: Note; v?: number }[]>([]), [sum, setSum] = useState({ a: 0, b: 0, an: 0, bn: 0, behind: 12, q: 2 }), [round, setRound] = useState(0), [run, setRun] = useState(true);
  const cv = useRef<HTMLCanvasElement>(null), sec = useRef<HTMLElement>(null), netRef = useRef(net), runRef = useRef(run), again = useRef(() => {}), wakeRef = useRef(() => {}); netRef.current = net; runRef.current = run;
  useEffect(() => {
    const c = cv.current!, g = c.getContext("2d")!; const font = `600 13px ${getComputedStyle(c).fontFamily}`; let raf = 0, seen = false, last = 0, now = 1, carry = 0, shown = 0, n = 0; const data: Sample[] = [];
    const a = new SimPlayer(new SmoothPlay(), (k, v) => { if (k === "stall") return; const x = { n: ++n, at: now, k, v }; setLog((l) => [x, ...l].slice(0, 6)); }), b = new SimPlayer(null); setLog([]);
    again.current = () => { a.reopen(now); b.reopen(now); };
    const step = () => { now += DT; const bps = NETS[netRef.current].f(now); a.step(now, DT, bps); b.step(now, DT, bps); data.push({ t: now, a: a.buffer / 1000, b: b.buffer / 1000, as: a.stalling, bs: b.stalling }); while (data[0].t < now - SPAN) data.shift(); };
    const draw = () => {
      const r = Math.min(2, devicePixelRatio || 1), w = c.clientWidth, h = c.clientHeight; if (c.width !== Math.round(w * r)) { c.width = Math.round(w * r); c.height = Math.round(h * r); } g.setTransform(r, 0, 0, r, 0, 0); g.clearRect(0, 0, w, h);
      const L = 34, B = 34, top = Math.max(20, ...data.map((d) => Math.max(d.a, d.b))) * 1.08, x = (ms: number) => L + ((ms - (now - SPAN)) / SPAN) * (w - L - 6), y = (v: number) => 8 + (1 - v / top) * (h - B - 8);
      g.font = font; g.fillStyle = "#5d6b61"; g.strokeStyle = "rgba(28,42,33,.12)"; g.lineWidth = 1; g.textBaseline = "middle";
      for (let v = 0; v <= top; v += top > 45 ? 20 : 10) { g.beginPath(); g.moveTo(L, y(v)); g.lineTo(w, y(v)); g.stroke(); g.fillText(String(v), 4, y(v)); }
      for (const [k, s, col, row] of [["b", "bs", "#7a6a9c", 1], ["a", "as", "#9a4014", 0]] as const) {
        g.strokeStyle = col; g.lineWidth = 2.5; g.lineJoin = "round"; g.beginPath(); data.forEach((d, i) => (i ? g.lineTo(x(d.t), y(d[k])) : g.moveTo(x(d.t), y(d[k])))); g.stroke();
        g.fillStyle = col; for (const d of data) if (d[s]) g.fillRect(x(d.t), h - 20 + row * 10, Math.max(1, ((w - L) * DT) / SPAN + 0.6), 7); // when the picture stood still
      }
    };
    for (let i = 0; i < 480; i++) step(); // the chart opens with two minutes on it
    draw(); setSum({ a: a.stallMs, b: b.stallMs, an: a.stallCount, bn: b.stallCount, behind: a.behind / 1000, q: a.q });
    const loop = (ts: number) => {
      raf = 0; if (!seen || document.hidden || !runRef.current) { last = 0; return; } const d = last ? Math.min(100, ts - last) : 16; last = ts;
      { carry += d * RATE; while (carry >= DT) { carry -= DT; step(); } draw(); if (ts - shown > 250) { shown = ts; setSum({ a: a.stallMs, b: b.stallMs, an: a.stallCount, bn: b.stallCount, behind: a.behind / 1000, q: a.q }); } }
      raf = requestAnimationFrame(loop);
    };
    if (still()) setRun(false);
    const wake = wakeRef.current = () => { if (seen && !raf) raf = requestAnimationFrame(loop); }, io = new IntersectionObserver(([e]) => { seen = e.isIntersecting; wake(); }); io.observe(sec.current!); document.addEventListener("visibilitychange", wake); addEventListener("resize", draw);
    return () => { cancelAnimationFrame(raf); seen = false; io.disconnect(); document.removeEventListener("visibilitychange", wake); removeEventListener("resize", draw); };
  }, [round]);
  useEffect(() => { if (run) wakeRef.current(); }, [run]);
  const nf = (v: number, d = 0) => v.toLocaleString(lang === "id" ? "id-ID" : "en-US", { maximumFractionDigits: d }), mb = (v = 0) => nf(v / 1e6, 1) + " Mbps";
  const say = (k: Note, v?: number) => k === "lighter" ? t({ id: `Kualitas diturunkan, paling tinggi ${mb(v)}`, en: `Quality lowered, ${mb(v)} at most` }) : k === "raise" ? t({ id: "Tenang cukup lama, kualitas dinaikkan lagi", en: "Calm for a while, quality raised again" }) : k === "slow" ? t({ id: `Diputar ${nf((1 - (v ?? 1)) * 100)}% lebih pelan supaya tidak berhenti`, en: `Playing ${nf((1 - (v ?? 1)) * 100)}% slower instead of stopping` }) : k === "next" ? t({ id: "Pindah ke server cadangan", en: "Moving to the backup server" }) : t({ id: `Belajar dari tadi: mulai ${nf((v ?? 0) / 1000)} detik lebih belakang`, en: `Learned from before: starts ${nf((v ?? 0) / 1000)} s further behind` });
  return (
    <section className="ed-section ed-wrap" id="jaringan" ref={sec}>
      <SectionHead title={t({ id: "Rusak jaringannya. Lihat siapa yang macet.", en: "Break the network. See who stalls." })} lead={t({ id: "Dua pemutar, satu jaringan pura-pura. Satu memakai aturan ONCE, satu lagi selalu kembali ke detik paling baru setelah macet.", en: "Two players on one pretend network. One follows ONCE's rules; the other always jumps back to the newest second after a stall." })} />
      <div className="ed-tabs" role="group" aria-label={t({ id: "Jaringan", en: "Network" })}>{(Object.keys(NETS) as Net[]).map((k) => <button key={k} type="button" className={net === k ? "on" : ""} aria-pressed={net === k} onClick={() => { netRef.current = k; setNet(k); setRound((r) => r + 1); }}>{NETS[k][lang]}</button>)}</div>
      <div className="lb-buffer">
        <div><div className="lb-legend"><span className="a">ONCE</span><span className="b">{t({ id: "Pemutar biasa", en: "Plain player" })}</span></div>
          <canvas ref={cv} role="img" aria-label={t({ id: `Persediaan video kedua pemutar. ONCE macet ${nf(sum.a / 1000)} detik, pemutar biasa ${nf(sum.b / 1000)} detik.`, en: `Video in hand for both players. ONCE stalled ${nf(sum.a / 1000)} s, the plain player ${nf(sum.b / 1000)} s.` })} />
          <p className="lb-note">{t({ id: "Garis: detik video yang sudah tersimpan. Balok di bawah: saat gambar berhenti. Simulasi, dipercepat 10 kali.", en: "Lines: seconds of video in hand. Blocks below: when the picture stood still. A simulation, ten times faster than real." })}</p></div>
        <aside>
          <dl><div className="a"><dt>ONCE</dt><dd>{nf(sum.a / 1000)} {t({ id: "dtk", en: "s" })}<small>{t({ id: `macet, ${sum.an}×`, en: `stalled, ${sum.an}×` })}</small></dd></div><div className="b"><dt>{t({ id: "Pemutar biasa", en: "Plain player" })}</dt><dd>{nf(sum.b / 1000)} {t({ id: "dtk", en: "s" })}<small>{t({ id: `macet, ${sum.bn}×`, en: `stalled, ${sum.bn}×` })}</small></dd></div></dl>
          <p>{t({ id: `Gantinya, ONCE menonton ${nf(sum.behind)} detik di belakang siaran langsung, dengan kualitas ${mb(LADDER[sum.q])}.`, en: `The price: ONCE watches ${nf(sum.behind)} s behind live, at ${mb(LADDER[sum.q])}.` })}</p>
          <div className="ed-cta"><button type="button" className="ed-btn small" onClick={() => again.current()}>{t({ id: "Buka ulang salurannya", en: "Open the channel again" })}</button><button type="button" className="ed-btn small ghost" onClick={() => setRun(!run)}>{run ? t({ id: "Jeda", en: "Pause" }) : t({ id: "Jalankan", en: "Run" })}</button></div>
          <ul className="lb-log">{log.map((l) => <li key={l.n}><time>{Math.floor(l.at / 60000)}:{String(Math.floor(l.at / 1000) % 60).padStart(2, "0")}</time>{say(l.k, l.v)}</li>)}</ul>
        </aside>
      </div>
    </section>
  );
}
