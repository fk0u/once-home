"use client";
// ONCE's TV, working, in the browser: a D-pad moves the focus, OK opens. The channels are the public directory's own streams
// (the same list as /watch) and channel 000 is what is on air this second. The look follows the app's four open themes.
import { useCallback, useEffect, useImperativeHandle, useRef, useState, type CSSProperties, type KeyboardEvent, type Ref } from "react";
import type HlsType from "hls.js";
import { useLang, useT } from "../lang";
import { APPS, LOOKS, Mark, type AppId, type Look } from "./apps";
import { probe } from "@/lib/engine";

export type Key = "up" | "down" | "left" | "right" | "ok" | "back" | "home" | "next" | "prev";
export type TvHandle = { press(k: Key): void; key(e: KeyboardEvent | globalThis.KeyboardEvent): void };
export type Did = "move" | "live" | "zap" | "look" | "guide" | "calm";
type Screen = "home" | "live" | "play" | "guide" | "look" | "calm";
type Channel = { name: string; group: string; stream: string; ready?: boolean };
type Slot = { title: string; category?: string; start: string; end: string };
type Zero = { name?: string; now: (Slot & { url: string; offset: number; source?: string }) | null; next: Slot[] } | null;
const INTRO = "/channel/once-000.mp4", COLS = 4, ROWS = 12;
const clean = (n: string) => n.replace(/\s*[([].*$/, "").trim();

export default function Tv({ ref, look, setLook, onDid, onScreen }: { ref: Ref<TvHandle>; look: Look; setLook: (l: Look) => void; onDid: (d: Did) => void; onScreen: (s: Screen) => void }) {
  const t = useT(); const { lang } = useLang();
  const [screen, setScreen] = useState<Screen>("home"), [app, setApp] = useState(0), [at, setAt] = useState(0), [now, setNow] = useState<Date | null>(null);
  const [channels, setChannels] = useState<Channel[] | null | undefined>(undefined), [zero, setZero] = useState<Zero | undefined>(undefined);
  const [playing, setPlaying] = useState<{ name: string; sub: string; url: string; offset?: number; song?: boolean; loop?: boolean } | null>(null), [state, setState] = useState<"wait" | "on" | "fail">("wait"), [banner, setBanner] = useState(true);
  const video = useRef<HTMLVideoElement>(null), box = useRef<HTMLDivElement>(null);
  const loc = lang === "id" ? "id-ID" : "en-GB";
  const time = (d: Date | string) => new Date(d).toLocaleTimeString(loc, { hour: "2-digit", minute: "2-digit" });

  useEffect(() => { setNow(new Date()); const i = setInterval(() => setNow(new Date()), 10_000); return () => clearInterval(i); }, []);
  useEffect(() => { onScreen(screen); }, [screen, onScreen]);

  /* the directory, asked only when ONCE Live opens; then the first servers are tested from here, and those that answer come first */
  const asked = useRef(false);
  const load = useCallback(async () => {
    if (asked.current) return; asked.current = true;
    try {
      const d = await fetch("/api/public/channels/preview?q=&group=").then((r) => (r.ok ? r.json() : Promise.reject()));
      const list: Channel[] = (d.items as Channel[]).filter((c) => c.stream).map((c) => ({ name: clean(c.name), group: c.group === "Undefined" ? "TV" : c.group.split(";")[0], stream: c.stream })).slice(0, COLS * ROWS);
      setChannels(list);
      const res = await Promise.all(list.slice(0, 16).map((c) => probe(c.stream, undefined, 4000)));
      const good = new Map(list.slice(0, 16).map((c, i) => [c.stream, res[i].state === "live" ? res[i].score : 0]));
      setAt((i) => { if (i === 0) setChannels(list.map((c) => ({ ...c, ready: (good.get(c.stream) ?? 0) > 0 })).sort((a, b) => (good.get(b.stream) ?? 0) - (good.get(a.stream) ?? 0))); return i; }); // never re-sorted under a moving focus
    } catch { asked.current = false; setChannels(null); }
  }, []);
  const askZero = useCallback(async (): Promise<Zero> => {
    try { const d = await fetch("/api/public/channel000", { cache: "no-store" }).then((r) => (r.ok ? r.json() : null)); const z = d && { name: d.name, now: d.now, next: d.next || [] }; setZero(z); return z; } catch { setZero(null); return null; }
  }, []);

  const turn = useRef(0); // the latest thing asked for; a slower, older answer is dropped
  const tune = (i: number) => { const c = channels?.[i]; if (!c) return; turn.current++; setAt(i); setState("wait"); setBanner(true); setPlaying({ name: c.name, sub: c.group, url: c.stream }); setScreen("play"); };
  const tuneZero = async () => {
    const mine = ++turn.current;
    setState("wait"); setBanner(true); setPlaying(null); setScreen("play"); const t0 = Date.now(), z = await askZero(), n = z?.now; if (turn.current !== mine) return;
    if (!n) { setPlaying({ name: "000 · ONCE", sub: t({ id: "Sebentar lagi mulai", en: "Starting soon" }), url: INTRO, loop: true }); return; }
    const song = /^https:\/\/www\.youtube\.com\/watch/.test(n.url), hls = /\.m3u8(\?|$)/i.test(n.url);
    setPlaying({ name: n.title, sub: "000 · " + (z?.name || "ONCE"), url: hls ? "/api/public/channel000/hls?u=" + encodeURIComponent(n.url) : n.url, offset: hls ? 0 : n.offset + (Date.now() - t0) / 1000, song });
    if (song) setState("on");
  };

  /* the player: hls.js where the browser needs it */
  useEffect(() => {
    const v = video.current; if (!v || screen !== "play" || !playing || playing.song) return;
    let hls: HlsType | null = null, gone = false; const fail = () => { if (!gone) setState("fail"); };
    const go = () => { v.play().catch(() => { v.muted = true; v.play().catch(() => {}); }); };
    const seek = () => { if (playing.offset && playing.offset > 1) try { v.currentTime = playing.offset; } catch { /* live */ } };
    const on = () => setState("on"); v.muted = false; v.loop = !!playing.loop;
    v.addEventListener("playing", on); v.addEventListener("error", fail); v.addEventListener("loadedmetadata", seek);
    const late = setTimeout(() => { if (v.readyState < 2) fail(); }, 20_000); // the app's own limit for a stream that never starts
    if (!/m3u8/i.test(playing.url) || (!("MediaSource" in window) && !("ManagedMediaSource" in window))) { v.src = playing.url; go(); }
    else import("hls.js").then(({ default: Hls }) => {
      if (gone) return; if (!Hls.isSupported()) return fail();
      hls = new Hls({ enableWorker: false, maxBufferLength: 40, capLevelToPlayerSize: true, liveSyncDuration: 18 }); hls.on(Hls.Events.ERROR, (_e, d) => { if (d.fatal) fail(); });
      hls.loadSource(playing.url); hls.attachMedia(v); hls.on(Hls.Events.MANIFEST_PARSED, go);
    }).catch(fail);
    return () => { gone = true; clearTimeout(late); hls?.destroy(); v.removeEventListener("playing", on); v.removeEventListener("error", fail); v.removeEventListener("loadedmetadata", seek); v.removeAttribute("src"); v.load(); };
  }, [playing, screen]);
  useEffect(() => { if (screen !== "play" || state !== "on" || !banner) return; const i = setTimeout(() => setBanner(false), 5000); return () => clearTimeout(i); }, [screen, state, banner]);

  const open = (id: AppId) => {
    if (id === "live") { load(); setAt(0); setScreen("live"); onDid("live"); }
    else if (id === "zero") { tuneZero(); }
    else if (id === "guide") { askZero(); setAt(0); setScreen("guide"); onDid("guide"); }
    else if (id === "look") { setAt(LOOKS.findIndex((l) => l.id === look)); setScreen("look"); }
    else { setScreen("calm"); onDid("calm"); }
  };
  const pick = (l: Look) => { setLook(l); onDid("look"); setScreen("home"); };
  const fromLive = !!playing && !!channels?.some((c) => c.stream === playing.url);
  const zap = (d: number) => { if (!fromLive || !channels) return; const i = channels.findIndex((c) => c.stream === playing!.url); tune((i + d + channels.length) % channels.length); onDid("zap"); };

  const press = (k: Key) => {
    if (k === "home" || k === "back") turn.current++;
    if (k === "home") { setScreen("home"); return; }
    if (screen === "home") {
      if (k === "left" || k === "right") { setApp((a) => Math.min(APPS.length - 1, Math.max(0, a + (k === "right" ? 1 : -1)))); onDid("move"); }
      else if (k === "ok") open(APPS[app].id);
    } else if (screen === "calm") { setScreen("home"); }
    else if (screen === "play") {
      if (k === "back") { setScreen(fromLive ? "live" : "home"); return; }
      if (k === "up" || k === "next") zap(1); else if (k === "down" || k === "prev") zap(-1); else if (state === "fail" && k === "ok") zap(1); else setBanner((b) => !b);
    } else if (k === "back") setScreen("home");
    else if (screen === "live" || screen === "look") {
      const n = screen === "live" ? channels?.length ?? 0 : LOOKS.length, d = { left: -1, right: 1, up: -COLS, down: COLS, next: 1, prev: -1 }[k as "left"];
      if (k === "ok") { if (screen === "live") tune(at); else pick(LOOKS[at].id); }
      else if (d) setAt((i) => (i + d >= 0 && i + d < n ? i + d : i));
    } else if (screen === "guide") { if (k === "ok") tuneZero(); else if (k === "up" || k === "down") setAt((i) => Math.max(0, Math.min(Math.min(12, (zero?.next.length ?? 0) + (zero?.now ? 1 : 0)) - 1, i + (k === "down" ? 1 : -1)))); }
  };
  useImperativeHandle(ref, () => ({ press, key }));
  function key(e: KeyboardEvent | globalThis.KeyboardEvent) {
    const k = ({ ArrowUp: "up", ArrowDown: "down", ArrowLeft: "left", ArrowRight: "right", Enter: "ok", " ": "ok", Escape: "back", Backspace: "back", PageUp: "next", PageDown: "prev", Home: "home" } as Record<string, Key>)[e.key];
    if (screen === "home" && (k === "up" || k === "down")) return; // nothing there to move to: the page scrolls as usual
    if (k && !e.metaKey && !e.ctrlKey && !e.altKey) { e.preventDefault(); press(k); }
  }
  useEffect(() => { const el = box.current?.querySelector<HTMLElement>(".tv-scroll .on"), p = el?.closest<HTMLElement>(".tv-scroll"); if (el && p) p.scrollTo({ top: el.offsetTop - p.clientHeight / 2 + el.offsetHeight / 2, behavior: "smooth" }); }, [at, screen]);

  const cur = APPS[app], h = now?.getHours() ?? 8;
  const greet = h >= 5 && h < 11 ? { id: "Selamat pagi", en: "Good morning" } : h >= 11 && h < 15 ? { id: "Selamat siang", en: "Good afternoon" } : h >= 15 && h < 18 ? { id: "Selamat sore", en: "Good afternoon" } : { id: "Selamat malam", en: "Good evening" };
  const clock = now ? time(now) : "", date = now ? now.toLocaleDateString(loc, { weekday: "long", day: "numeric", month: "long" }) : "";
  const say = screen === "home" ? t(cur.name) : screen === "live" ? channels?.[at]?.name ?? "" : screen === "look" ? LOOKS[at] ? t(LOOKS[at].name) : "" : screen === "play" ? playing?.name ?? "" : "";
  return (
    <div className="tv-os" data-look={look} data-screen={screen} ref={box} tabIndex={0} role="application" onKeyDown={key}
      aria-label={t({ id: "TV ONCE. Tombol panah untuk pindah, Enter untuk membuka, Escape untuk kembali.", en: "The ONCE TV. Arrow keys move, Enter opens, Escape goes back." })}>
      <div className="sr" aria-live="polite">{say}</div>
      <div className="tv-wall" aria-hidden="true"><i /><i /><i /></div>
      {screen === "home" && <div className="tv-home">
        <header><span className="greet">{t(greet)}</span><nav aria-hidden="true"><b>{t({ id: "Untuk kamu", en: "For you" })}</b><span>{t({ id: "Langsung", en: "Live" })}</span><span>{t({ id: "Aplikasi", en: "Apps" })}</span></nav><span className="date">{date}</span><time>{clock}</time></header>
        <div className="tv-hero" key={cur.id}>
          <small>{t(cur.kicker)}</small><h2>{t(cur.name)}</h2><p>{t(cur.line)}</p><span className="cta">{t(cur.act)}</span>
          <div className="art" aria-hidden="true">{cur.icon}</div>
        </div>
        <div className="dock">
          {APPS.map((a, i) => <button key={a.id} type="button" tabIndex={-1} className={`tile t-${a.id}${i === app ? " on" : ""}`} onClick={() => { setApp(i); if (i === app) open(a.id); else onDid("move"); }}>{a.icon}<span>{t(a.name)}</span></button>)}
        </div>
      </div>}
      {screen === "live" && <div className="tv-page"><header><h2>ONCE Live</h2><time>{clock}</time></header>
        {!channels ? <p className="wait">{channels === null ? t({ id: "Daftar saluran sedang tidak bisa dibuka. Tekan Kembali, lalu coba lagi.", en: "The channel list can't be opened right now. Press Back and try again." }) : t({ id: "Memuat saluran…", en: "Loading channels…" })}</p>
          : <div className="tv-scroll"><div className="grid">{channels.map((c, i) => <button key={c.stream + i} type="button" tabIndex={-1} className={`ch${i === at ? " on" : ""}`} style={{ "--h": (c.name.charCodeAt(0) * 47 + c.name.length * 23) % 360 } as CSSProperties} onClick={() => tune(i)}><b aria-hidden="true">{c.name.slice(0, 2)}</b><span>{c.name}</span><small>{c.ready ? t({ id: "Siap diputar", en: "Ready to play" }) : c.group}</small></button>)}</div></div>}
      </div>}
      {screen === "guide" && <div className="tv-page"><header><h2>{t({ id: "Jadwal saluran 000", en: "Channel 000 guide" })}</h2><time>{clock}</time></header>
        {zero === undefined ? <p className="wait">{t({ id: "Memuat jadwal…", en: "Loading the guide…" })}</p> : !zero || (!zero.now && !zero.next.length) ? <p className="wait">{t({ id: "Jadwalnya belum bisa dibuka sekarang.", en: "The guide can't be opened right now." })}</p>
          : <div className="tv-scroll"><ol className="guide-list">{[...(zero.now ? [zero.now] : []), ...zero.next].slice(0, 12).map((s, i) => <li key={s.start + i} className={i === at ? "on" : ""}><time>{time(s.start)}</time><span>{s.title}</span>{i === 0 && zero.now && <em>{t({ id: "Sekarang", en: "Now" })}</em>}</li>)}</ol></div>}
      </div>}
      {screen === "look" && <div className="tv-page"><header><h2>{t({ id: "Pilih tema", en: "Choose a look" })}</h2><time>{clock}</time></header>
        <div className="looks">{LOOKS.map((l, i) => <button key={l.id} type="button" tabIndex={-1} className={`lk l-${l.id}${i === at ? " on" : ""}`} onClick={() => pick(l.id)}><i aria-hidden="true"><s /><s /><s /><s /></i><span>{t(l.name)}</span><small>{t(l.line)}</small></button>)}</div>
      </div>}
      {screen === "calm" && <div className="tv-calm"><time>{clock}</time><span>{date}</span></div>}
      {screen === "play" && <div className="tv-play" onClick={() => !playing?.song && setBanner((b) => !b)}>
        {playing?.song ? <iframe src={`/channel/music.html?lang=${lang}`} title={t({ id: "Saluran 000", en: "Channel 000" })} allow="autoplay; encrypted-media" /> : <video ref={video} playsInline />}
        {!playing?.song && state !== "on" && <div className="cover"><Mark /><p>{state === "fail" ? (fromLive ? t({ id: "Saluran ini hanya jalan di aplikasi. Tekan OK untuk saluran berikutnya.", en: "This channel only plays in the app. Press OK for the next one." }) : t({ id: "Belum bisa diputar di sini. Tekan Kembali.", en: "It can't be played here yet. Press Back." })) : t({ id: "Menyambung…", en: "Connecting…" })}</p></div>}
        {!playing?.song && playing && <div className={`bar${banner ? " show" : ""}`}><b>{playing.name}</b><span>{playing.sub}</span></div>}
      </div>}
    </div>
  );
}
