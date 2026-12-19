"use client";
// Channel 0 (000), the ONCE channel's own broadcast: everything ONCE Studio can programme, from the browser.
// Edits stay in this tab until Save; the server refuses a save that would undo someone else's newer change.
import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import { AutoLineup, cinemeta, cinemetaDetails, Finder, type Meta } from "./Channel0Auto";

export type Program = { id: string; title: string; description: string; category: string; url: string; duration: number; poster: string; live?: boolean; source?: string };
type Slot = { start: string; program: string };
type Daily = { time: string; days: number[]; program: string };
export type Block = { id: string; name: string; description: string; from: string; to: string; days: number[]; categories: string[]; chart?: string; whole: boolean; max: number; serial?: boolean; open?: boolean; rest?: string[] };
export type Config = { name: string; tagline: string; tz_offset_min: number; programs: Program[]; slots: Slot[]; daily: Daily[]; auto: { on: boolean; blocks: Block[] }; filler: string[]; has_logo: boolean; updated_at: string | null };
type Item = { id: string; title: string; poster?: string; start: string; end: string };
type Loaded = Config & { preview: { logo_url: string; now: (Item & { offset: number }) | null; next: Item[] }; guide: { program: string | null; gap?: boolean; title: string; start: string; end: string }[]; music?: Music };
export type Music = { ready: boolean; at: string | null; songs: Record<string, { id: string; title: string; url: string }[]> };

const DAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
const WEEK = [1, 2, 3, 4, 5, 6, 0]; // Monday first
const ZONES: [number, string][] = [[420, "WIB (UTC+7)"], [480, "WITA (UTC+8)"], [540, "WIT (UTC+9)"], [0, "UTC"]];
const PATH = "/api/admin/channel000";

async function call<T>(path: string, init: RequestInit = {}): Promise<T> {
  const res = await fetch(path, { credentials: "include", cache: "no-store", ...init });
  const data = await res.json().catch(() => ({}));
  if (!res.ok) throw Object.assign(new Error(data.error || `HTTP ${res.status}`), { status: res.status });
  return data as T;
}

const two = (v: number) => String(v).padStart(2, "0");
const len = (s: number) => { const h = Math.floor(s / 3600), m = Math.floor((s % 3600) / 60), r = Math.round(s % 60); return [h && `${h} h`, m && `${m} min`, r && !h && `${r} s`].filter(Boolean).join(" ") || "0 s"; };
/** A moment as the channel's own clock shows it, whatever time zone this browser is in. */
const local = (iso: string | number, off: number) => { const t = typeof iso === "number" ? iso : Date.parse(iso); return Number.isFinite(t) ? new Date(t + off * 60_000).toISOString() : ""; };
const hm = (iso: string, off: number) => local(iso, off).slice(11, 16);
const fromLocal = (v: string, off: number) => { const t = Date.parse(v + ":00Z"); return Number.isFinite(t) ? new Date(t - off * 60_000).toISOString() : ""; };
const dayName = (iso: string, off: number) => { const d = new Date(local(iso, off)); return `${DAYS[d.getUTCDay()]} ${d.getUTCDate()}/${d.getUTCMonth() + 1}`; };
const config = (l: Config): Config => ({ name: l.name, tagline: l.tagline, tz_offset_min: l.tz_offset_min, programs: l.programs, slots: l.slots, daily: l.daily, auto: l.auto || { on: false, blocks: [] }, filler: l.filler, has_logo: l.has_logo, updated_at: l.updated_at });

/** The length of a video link: the browser reads it from the file; for a playlist it cannot play, from the playlist itself. */
async function measure(url: string): Promise<number> {
  const viaVideo = new Promise<number>((ok, no) => {
    const v = document.createElement("video"), t = setTimeout(() => no(new Error("timeout")), 12_000);
    const end = (run: () => void) => { clearTimeout(t); run(); v.removeAttribute("src"); v.load(); };
    v.preload = "metadata"; v.muted = true;
    v.onloadedmetadata = () => { const d = v.duration; end(() => (Number.isFinite(d) && d >= 5 ? ok(d) : no(new Error("no length")))); };
    v.onerror = () => end(() => no(new Error("cannot open")));
    v.src = url;
  });
  return viaVideo.catch(async () => {
    if (!/\.m3u8(\?|$)/i.test(url)) throw new Error("cannot open");
    const text = async (u: string) => (await fetch(u, { signal: AbortSignal.timeout(12_000) })).text();
    let list = await text(url);
    const variant = /#EXT-X-STREAM-INF[^\n]*\n\s*([^#\s][^\n]*)/.exec(list);
    if (variant) list = await text(new URL(variant[1].trim(), url).href);
    const sum = [...list.matchAll(/#EXTINF:([\d.]+)/g)].reduce((s, m) => s + Number(m[1]), 0);
    if (sum < 5 || !list.includes("#EXT-X-ENDLIST")) throw new Error("no length");
    return sum;
  });
}

function Section({ title, sub, action, children }: { title: string; sub: ReactNode; action?: ReactNode; children: ReactNode }) {
  return (
    <section className="card c0-sec">
      <div className="c0-head"><div><h3>{title}</h3><p className="dl-sub">{sub}</p></div>{action}</div>
      {children}
    </section>
  );
}

const Poster = ({ p }: { p?: { title: string; poster?: string } }) => (
  <span className="c0-poster" aria-hidden>{p?.poster ? <img src={p.poster} alt="" loading="lazy" /> : (p?.title || "0").slice(0, 1).toUpperCase()}</span>
);

const BLANK: Program = { id: "", title: "", description: "", category: "", url: "", duration: 0, poster: "", live: false, source: "" };

/** Adds or edits one programme. The length decides when the next one starts, so it is read from the video when possible. */
function ProgramForm({ value, onDone, onCancel }: { value: Program; onDone: (p: Program) => void; onCancel: () => void }) {
  const [p, setP] = useState(value);
  const [t, setT] = useState({ h: Math.floor(value.duration / 3600), m: Math.floor((value.duration % 3600) / 60), s: value.duration % 60 });
  const [note, setNote] = useState("");
  const [metas, setMetas] = useState<Meta[] | null>(null);
  const first = useRef<HTMLInputElement>(null);
  useEffect(() => { first.current?.focus(); }, []);
  const set = (k: keyof Program) => (e: { target: { value: string } }) => setP((x) => ({ ...x, [k]: e.target.value }));
  const total = t.h * 3600 + t.m * 60 + t.s;
  async function read(url = p.url) {
    if (!/^https?:\/\/\S+$/i.test(url)) return;
    setNote("Reading the length…");
    try { const d = Math.round(await measure(url)); setT({ h: Math.floor(d / 3600), m: Math.floor((d % 3600) / 60), s: d % 60 }); setNote(`Length read from the video: ${len(d)}.`); }
    catch { setNote("This browser could not read the length. Type it in below."); }
  }
  async function lookUp() {
    setNote("Looking it up…");
    try { const m = await cinemeta(p.title); setMetas(m); setNote(m.length ? "" : "Cinemeta knows nothing by that title."); } catch { setNote("Cinemeta did not answer. Try again in a moment."); }
  }
  async function use(m: Meta) {
    try { const d = await cinemetaDetails(m); setP((x) => ({ ...x, ...d })); setMetas(null); setNote(`Title, picture and description filled in from ${m.name}.`); } catch { setNote("Cinemeta did not answer. Try again in a moment."); }
  }
  const unit = (k: "h" | "m" | "s", label: string, max: number) => (
    <label className="c0-unit"><input className="input" type="number" inputMode="numeric" min={0} max={max} value={t[k]} onChange={(e) => setT({ ...t, [k]: Math.max(0, Math.min(max, Math.floor(Number(e.target.value) || 0))) })} />{label}</label>
  );
  return (
    <form className="c0-form" onSubmit={(e) => {
      e.preventDefault();
      if (total < 5 || total > 86_400) { setNote("The length must be between 5 seconds and 24 hours."); return; }
      onDone({ ...p, id: p.id || "p" + crypto.randomUUID().replace(/-/g, "").slice(0, 12), title: p.title.trim(), url: p.url.trim(), poster: p.poster.trim(), duration: total });
    }}>
      <div className="field wide"><label htmlFor="c0-url">Video link</label><input ref={first} className="input" id="c0-url" type="url" required pattern="https?://.+" placeholder="https://…/film.mp4 or .m3u8" value={p.url} onChange={set("url")} onBlur={() => { if (p.url !== value.url && !total && !p.live) read(); }} /></div>
      <div className="field"><label htmlFor="c0-title">Title</label><input className="input" id="c0-title" required maxLength={120} value={p.title} onChange={set("title")} /><button className="btn small c0-look" type="button" disabled={!p.title.trim()} onClick={lookUp}>Fill in from Cinemeta</button></div>
      <div className="field"><label htmlFor="c0-cat">Category</label><input className="input" id="c0-cat" list="c0-cats" maxLength={40} placeholder="Film, News, Kids…" value={p.category} onChange={set("category")} /></div>
      {!!metas?.length && <div className="c0-metas wide">{metas.map((m) => <button key={m.type + m.id} type="button" onClick={() => use(m)}><Poster p={{ title: m.name, poster: m.poster }} /><span>{m.name}<small>{[m.year, m.type === "series" ? "Series" : "Film"].filter(Boolean).join(", ")}</small></span></button>)}</div>}
      <div className="field wide"><label htmlFor="c0-poster">Picture link (optional)</label><input className="input" id="c0-poster" type="url" pattern="https?://.+" value={p.poster} onChange={set("poster")} /></div>
      <div className="field wide"><label htmlFor="c0-source">Courtesy of (shown on screen)</label><input className="input" id="c0-source" maxLength={80} placeholder={p.live ? p.title || "The channel's name" : "For example: Internet Archive"} value={p.source || ""} onChange={set("source")} /></div>
      <div className="field wide"><label htmlFor="c0-desc">Description (optional)</label><textarea className="input c0-text" id="c0-desc" rows={3} maxLength={1000} value={p.description} onChange={set("description")} /></div>
      <div className="field wide"><label className="c0-check"><input type="checkbox" checked={!!p.live} onChange={(e) => setP({ ...p, live: e.target.checked })} />This is a live channel to relay, not a file</label><span className="c0-label">{p.live ? "Stay on it for" : "Length"}</span>
        <div className="c0-len">{unit("h", "h", 24)}{unit("m", "min", 59)}{unit("s", "s", 59)}<button className="btn small" type="button" disabled={!p.url || p.live} onClick={() => read()}>Read from the video</button></div>
        <p className="dl-sub" role="status">{note}</p>
      </div>
      <div className="c0-acts wide"><button className="btn primary small" type="submit">{value.id ? "Update programme" : "Add programme"}</button><button className="btn small" type="button" onClick={onCancel}>Cancel</button></div>
    </form>
  );
}

export default function Channel0({ active = true }: { active?: boolean }) {
  const [saved, setSaved] = useState<Loaded | null>(null);
  const [cfg, setCfg] = useState<Config | null>(null);
  const [err, setErr] = useState("");
  const [status, setStatus] = useState("");
  const [busy, setBusy] = useState(false);
  const [stale, setStale] = useState(false);
  const [editing, setEditing] = useState<string | null>(null); // a programme id, or "" for a new one
  const [clock, setClock] = useState(() => Date.now());
  const [show, setShow] = useState({ cat: "", all: false });
  const logo = useRef<HTMLInputElement>(null);

  const dirty = useMemo(() => !!saved && !!cfg && JSON.stringify(config(saved)) !== JSON.stringify(cfg), [saved, cfg]);
  const dirtyRef = useRef(dirty); dirtyRef.current = dirty;

  /** Reads the channel. [keep] refreshes only what is on air, so it never drops unsaved edits. */
  const load = useCallback(async (keep = false) => {
    try {
      const l = await call<Loaded>(PATH);
      setErr("");
      if (keep && dirtyRef.current) { setSaved((s) => (s ? { ...s, preview: l.preview, guide: l.guide, music: l.music } : l)); return; }
      setSaved(l); setCfg(config(l)); setStale(false);
    } catch (e) { if (!keep) setErr((e as { status?: number }).status === 404 ? "This server is older than the Channel 0 page: update server/ first." : (e as Error).message); }
  }, []);
  useEffect(() => { load(); }, [load]);
  useEffect(() => { if (!active) return; const a = setInterval(() => setClock(Date.now()), 10_000), b = setInterval(() => { if (!document.hidden) load(true); }, 60_000); return () => { clearInterval(a); clearInterval(b); }; }, [load, active]);
  useEffect(() => {
    if (!dirty) return;
    const stop = (e: BeforeUnloadEvent) => e.preventDefault();
    window.addEventListener("beforeunload", stop);
    return () => window.removeEventListener("beforeunload", stop);
  }, [dirty]);

  if (err) return <div className="card"><p className="admin-err">Could not load Channel 0: {err}</p><button className="btn small" type="button" onClick={() => load()}>Try again</button></div>;
  if (!saved || !cfg) return <div className="card"><p className="dl-sub">Loading Channel 0…</p></div>;

  const off = cfg.tz_offset_min;
  const byId = new Map(cfg.programs.map((p) => [p.id, p]));
  const put = (patch: Partial<Config>) => { setCfg({ ...cfg, ...patch }); setStatus(""); };
  // a library of thousands of clips belongs to its blocks: the menus list the rest, and what is already chosen
  const key = (c: string) => c.trim().toLowerCase();
  const sizes = new Map<string, number>(); for (const p of cfg.programs) if (key(p.category)) sizes.set(key(p.category), (sizes.get(key(p.category)) || 0) + 1);
  const chosen = new Set([...[...cfg.slots, ...cfg.daily].map((x) => x.program), ...cfg.filler]);
  const isSmall = (p: (typeof cfg.programs)[number]) => (sizes.get(key(p.category)) || 0) <= 400, anySmall = cfg.programs.some(isSmall);
  const menu = cfg.programs.filter((p, i) => (anySmall ? isSmall(p) : i < 400) || chosen.has(p.id));
  const options = menu.map((p) => <option key={p.id} value={p.id}>{p.title} ({len(p.duration)})</option>);
  const upcoming = cfg.slots.map((s, i) => ({ s, i })).filter(({ s }) => Date.parse(s.start) + (byId.get(s.program)?.duration || 0) * 1000 > clock).sort((a, b) => Date.parse(a.s.start) - Date.parse(b.s.start));
  const past = cfg.slots.length - upcoming.length;
  const now = saved.preview.now;
  const part = now ? Math.min(100, Math.max(0, ((clock - Date.parse(now.start)) / (Date.parse(now.end) - Date.parse(now.start))) * 100)) : 0;
  const fillerLength = cfg.filler.reduce((s, id) => s + (byId.get(id)?.duration || 0), 0);

  async function save(next: Config = cfg!) {
    setBusy(true); setStatus("Saving…");
    try {
      await call(PATH, { method: "PUT", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ ...next, base_updated_at: next.updated_at }) });
      dirtyRef.current = false;
      await load(); setStatus("Saved. TVs follow within a minute.");
    } catch (e) {
      const st = (e as { status?: number }).status;
      setStale(st === 409); setStatus(st === 409 ? "Someone changed the channel after you opened it, so nothing was saved." : "Not saved: " + (e as Error).message);
    } finally { setBusy(false); }
  }
  async function setLogo(file: File | null) {
    if (file && file.size > 512 * 1024) { setStatus("The logo must be 512 KB or less."); return; }
    if (!file && !window.confirm("Remove the channel logo?")) return;
    setBusy(true);
    try {
      const r = await call<{ updated_at: string }>(PATH + "/logo", file ? { method: "PUT", body: file } : { method: "DELETE" });
      const l = await call<Loaded>(PATH);
      // unsaved edits stay, and the next save goes on top of this logo, unless someone else changed the channel meanwhile
      const rest = (x: Config) => JSON.stringify({ ...config(x), has_logo: false, updated_at: "" });
      const same = !!saved && rest(l) === rest(saved) && l.updated_at === r.updated_at;
      setSaved(l); setCfg((c) => (c ? { ...c, has_logo: l.has_logo, updated_at: same ? r.updated_at : c.updated_at } : c));
      if (!same) { setStale(true); setStatus("Logo updated, but someone else changed the channel too."); return; }
      setStatus(file ? "Logo updated." : "Logo removed.");
    } catch (e) { setStatus("Logo not changed: " + (e as Error).message); } finally { setBusy(false); if (logo.current) logo.current.value = ""; }
  }
  function removeProgram(p: Program) {
    const uses = cfg!.slots.filter((s) => s.program === p.id).length + cfg!.daily.filter((d) => d.program === p.id).length + cfg!.filler.filter((f) => f === p.id).length;
    if (uses && !window.confirm(`“${p.title}” is used ${uses} time${uses > 1 ? "s" : ""} in the schedule. Remove it from there too?`)) return;
    put({ programs: cfg!.programs.filter((x) => x.id !== p.id), slots: cfg!.slots.filter((s) => s.program !== p.id), daily: cfg!.daily.filter((d) => d.program !== p.id), filler: cfg!.filler.filter((f) => f !== p.id) });
  }
  function playNow(p: Program) {
    if (!window.confirm(`Put “${p.title}” on air now, on every TV watching Channel 0?${dirty ? " Your other unsaved changes are saved too." : ""}`)) return;
    save({ ...cfg!, slots: [...cfg!.slots, { start: new Date().toISOString(), program: p.id }] });
  }
  const setDaily = (i: number, patch: Partial<Daily>) => put({ daily: cfg.daily.map((d, j) => (j === i ? { ...d, ...patch } : d)) });
  const setSlot = (i: number, patch: Partial<Slot>) => put({ slots: cfg.slots.map((s, j) => (j === i ? { ...s, ...patch } : s)) });
  const moveFiller = (i: number, d: number) => { const f = [...cfg.filler], [x] = f.splice(i, 1); f.splice(i + d, 0, x); put({ filler: f }); };
  const nextHour = () => { const t = new Date(Date.now() + off * 60_000); t.setUTCMinutes(0, 0, 0); return new Date(t.getTime() + 3_600_000 - off * 60_000).toISOString(); };
  const firstProgram = menu[0]?.id;
  const categories = [...new Set(cfg.programs.map((p) => p.category))].sort();
  const listed = cfg.programs.filter((p) => !show.cat || p.category === show.cat), shown = show.all ? listed : listed.slice(0, 12);
  const needs = <p className="dl-sub">Add a programme first, then it can be scheduled here.</p>;

  return (
    <div className="c0" inert={busy}>
      <section className="c0-now">
        <div className="c0-logo">{saved.preview.logo_url ? <img src={saved.preview.logo_url} alt={`${saved.name} logo`} /> : <b>000</b>}</div>
        <div className="c0-air">
          <p>On air now</p>
          <h2>{now ? now.title : "ONCE intro"}</h2>
          {now ? <>
            <div className="c0-bar" role="progressbar" aria-label="Programme progress" aria-valuemin={0} aria-valuemax={100} aria-valuenow={Math.round(part)}><i style={{ width: `${part}%` }} /></div>
            <span>{hm(now.start, saved.tz_offset_min)} to {hm(now.end, saved.tz_offset_min)}</span>
          </> : <span>Nothing is scheduled and there is no filler, so TVs loop the ONCE intro.</span>}
        </div>
        <ol className="c0-next" aria-label="Coming up">
          {saved.preview.next.slice(0, 4).map((x) => <li key={x.start}><b>{hm(x.start, saved.tz_offset_min)}</b>{x.title}</li>)}
          {!saved.preview.next.length && <li>Nothing else is planned.</li>}
        </ol>
      </section>

      <div className={"c0-save" + (dirty || stale ? " on" : "")}>
        <span role="status">{status || (dirty ? "You have unsaved changes." : "Everything is saved.")}</span>
        {stale && <button className="btn small" type="button" onClick={() => { if (window.confirm("Load the newer version and drop your changes?")) { setStatus(""); load(); } }}>Load the newer version</button>}
        {dirty && !stale && <button className="btn small" type="button" disabled={busy} onClick={() => { setCfg(config(saved)); setStatus(""); setEditing(null); }}>Discard</button>}
        {!stale && <button className="btn primary small" type="button" disabled={!dirty || busy} onClick={() => save()}>Save and publish</button>}
      </div>

      <AutoLineup cfg={cfg} put={put} music={saved?.music} />
      <Finder cfg={cfg} add={(p) => { setCfg((c) => (c ? { ...c, programs: [...c.programs, p] } : c)); setStatus(""); }} />

      <Section title="Programmes" sub="The videos this channel can play. A link to an .mp4 file or an .m3u8 playlist." action={editing !== "" && <button className="btn small" type="button" onClick={() => setEditing("")}>Add programme</button>}>
        {editing === "" && <ProgramForm value={BLANK} onCancel={() => setEditing(null)} onDone={(p) => { put({ programs: [...cfg.programs, p] }); setEditing(null); }} />}
        {!cfg.programs.length && editing !== "" && <p className="dl-sub">No programmes yet.</p>}
        {categories.length > 1 && <div className="c0-days c0-filter" role="group" aria-label="Show a category">{["", ...categories.filter(Boolean)].map((c) => <button key={c} type="button" aria-pressed={show.cat === c} onClick={() => setShow({ cat: c, all: false })}>{c || "All"} {c ? cfg.programs.filter((p) => p.category === c).length : cfg.programs.length}</button>)}</div>}
        {shown.map((p) => editing === p.id
          ? <ProgramForm key={p.id} value={p} onCancel={() => setEditing(null)} onDone={(x) => { put({ programs: cfg.programs.map((y) => (y.id === p.id ? x : y)) }); setEditing(null); }} />
          : (
            <div className="c0-row" key={p.id}>
              <Poster p={p} />
              <div className="c0-what"><b>{p.title}</b><span className="dl-sub">{[p.category, p.live ? "live relay" : len(p.duration)].filter(Boolean).join(", ")}</span></div>
              <div className="c0-acts">
                <button className="nav-pill" type="button" disabled={busy || stale} onClick={() => playNow(p)}>Play now</button>
                <button className="nav-pill" type="button" onClick={() => setEditing(p.id)}>Edit</button>
                <button className="nav-pill" type="button" aria-label={`Remove ${p.title}`} onClick={() => removeProgram(p)}>Remove</button>
              </div>
            </div>
          ))}
        {listed.length > shown.length && <button className="btn small c0-more" type="button" onClick={() => setShow({ ...show, all: true })}>Show all {listed.length}</button>}
      </Section>

      <Section title="Every week" sub="One programme at the same time on the days you pick. It wins over the automatic line-up." action={firstProgram && <button className="btn small" type="button" onClick={() => put({ daily: [...cfg.daily, { time: "19:00", days: [0, 1, 2, 3, 4, 5, 6], program: firstProgram }] })}>Add a time</button>}>
        {!firstProgram ? needs : !cfg.daily.length && <p className="dl-sub">No weekly times yet.</p>}
        {cfg.daily.map((d, i) => (
          <div className="c0-row c0-rule" key={i}>
            <input className="input" type="time" aria-label="Start time" required value={d.time} onChange={(e) => e.target.value && setDaily(i, { time: e.target.value })} />
            <select className="input" aria-label="Programme" value={d.program} onChange={(e) => setDaily(i, { program: e.target.value })}>{options}</select>
            <div className="c0-days" role="group" aria-label="Days">
              {WEEK.map((w) => { const on = d.days.includes(w); return <button key={w} type="button" aria-pressed={on} onClick={() => { const days = on ? d.days.filter((x) => x !== w) : [...d.days, w].sort(); if (days.length) setDaily(i, { days }); }}>{DAYS[w]}</button>; })}
            </div>
            <button className="nav-pill" type="button" aria-label={`Remove the ${d.time} time`} onClick={() => put({ daily: cfg.daily.filter((_, j) => j !== i) })}>Remove</button>
          </div>
        ))}
      </Section>

      <Section title="One time only" sub="For a premiere or an event. It wins over the weekly times." action={firstProgram && <button className="btn small" type="button" onClick={() => put({ slots: [...cfg.slots, { start: nextHour(), program: firstProgram }] })}>Add a date</button>}>
        {!firstProgram ? needs : !upcoming.length && <p className="dl-sub">No dates planned.</p>}
        {upcoming.map(({ s, i }) => (
          <div className="c0-row c0-slot" key={i}>
            <input className="input" type="datetime-local" aria-label="Start" required value={local(s.start, off).slice(0, 16)} onChange={(e) => { const v = fromLocal(e.target.value, off); if (v) setSlot(i, { start: v }); }} />
            <select className="input" aria-label="Programme" value={s.program} onChange={(e) => setSlot(i, { program: e.target.value })}>{options}</select>
            <span className="dl-sub">ends {hm(new Date(Date.parse(s.start) + (byId.get(s.program)?.duration || 0) * 1000).toISOString(), off)}</span>
            <button className="nav-pill" type="button" aria-label="Remove this date" onClick={() => put({ slots: cfg.slots.filter((_, j) => j !== i) })}>Remove</button>
          </div>
        ))}
        {past > 0 && <p className="dl-sub c0-past">{past} finished {past > 1 ? "dates are" : "date is"} kept. <button className="nav-pill" type="button" onClick={() => put({ slots: upcoming.map(({ s }) => s) })}>Clear</button></p>}
      </Section>

      <Section title="In between" sub={cfg.filler.length ? `Loops whenever nothing is scheduled, ${len(fillerLength)} per round.` : cfg.auto.on ? "Not needed while the automatic line-up is on." : "Loops whenever nothing is scheduled. Without it, TVs show the ONCE intro."}
        action={firstProgram && <select className="input c0-add" aria-label="Add a programme to the loop" value="" onChange={(e) => e.target.value && put({ filler: [...cfg.filler, e.target.value] })}><option value="">Add a programme…</option>{options}</select>}>
        {!firstProgram && needs}
        <ol className="c0-list">
          {cfg.filler.map((id, i) => (
            <li className="c0-row" key={id + i}>
              <Poster p={byId.get(id)} />
              <div className="c0-what"><b>{byId.get(id)?.title}</b><span className="dl-sub">{len(byId.get(id)?.duration || 0)}</span></div>
              <div className="c0-acts">
                <button className="nav-pill" type="button" disabled={!i} aria-label={`Move ${byId.get(id)?.title} up`} onClick={() => moveFiller(i, -1)}>↑</button>
                <button className="nav-pill" type="button" disabled={i === cfg.filler.length - 1} aria-label={`Move ${byId.get(id)?.title} down`} onClick={() => moveFiller(i, 1)}>↓</button>
                <button className="nav-pill" type="button" aria-label={`Remove ${byId.get(id)?.title} from the loop`} onClick={() => put({ filler: cfg.filler.filter((_, j) => j !== i) })}>Remove</button>
              </div>
            </li>
          ))}
        </ol>
      </Section>

      <div className="split-2">
        <Section title="Channel" sub="What TVs show beside number 000.">
          <div className="field"><label htmlFor="c0-name">Name</label><input className="input" id="c0-name" maxLength={40} value={cfg.name} onChange={(e) => put({ name: e.target.value })} /></div>
          <div className="field"><label htmlFor="c0-tag">Tagline</label><input className="input" id="c0-tag" maxLength={120} value={cfg.tagline} onChange={(e) => put({ tagline: e.target.value })} /></div>
          <div className="field"><label htmlFor="c0-tz">Time zone of the schedule</label>
            <select className="input" id="c0-tz" value={off} onChange={(e) => put({ tz_offset_min: Number(e.target.value) })}>
              {!ZONES.some(([z]) => z === off) && <option value={off}>UTC{off < 0 ? "−" : "+"}{two(Math.floor(Math.abs(off) / 60))}:{two(Math.abs(off) % 60)}</option>}
              {ZONES.map(([z, l]) => <option key={z} value={z}>{l}</option>)}
            </select>
          </div>
          <div className="field"><span className="c0-label">Logo</span>
            <div className="c0-acts">
              <input ref={logo} type="file" hidden accept="image/png,image/jpeg,image/webp" onChange={(e) => e.target.files?.[0] && setLogo(e.target.files[0])} />
              <button className="btn small" type="button" disabled={busy} onClick={() => logo.current?.click()}>{saved.has_logo ? "Replace logo" : "Upload logo"}</button>
              {saved.has_logo && <button className="btn small" type="button" disabled={busy} onClick={() => setLogo(null)}>Remove logo</button>}
            </div>
            <p className="dl-sub">PNG, JPEG or WebP, up to 512 KB. The logo changes straight away.</p>
          </div>
        </Section>
        <Section title="The next 24 hours" sub={dirty ? "As published now. Save to see your changes here." : "As TVs see it."}>
          <ol className="c0-guide">
            {saved.guide.slice(0, 60).map((g, i) => (
              <li key={g.start} className={g.gap ? "gap" : ""}>
                <b>{hm(g.start, saved.tz_offset_min)}</b><span>{g.gap ? "ONCE intro" : g.title}</span>
                {(!i || dayName(g.start, saved.tz_offset_min) !== dayName(saved.guide[i - 1].start, saved.tz_offset_min)) && <small>{dayName(g.start, saved.tz_offset_min)}</small>}
              </li>
            ))}
          </ol>
        </Section>
      </div>
    </div>
  );
}
