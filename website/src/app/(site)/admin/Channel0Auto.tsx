"use client";
// Channel 0's automatic line-up (blocks that fill themselves from the library) and the film finder: free-to-broadcast films from
// the Internet Archive, described with Cinemeta. Only works that are in the public domain or openly licensed are offered.
import { useState } from "react";
import type { Block, Config, Program, Music } from "./Channel0";

const DAYS = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"];
const WEEK = [1, 2, 3, 4, 5, 6, 0];
const json = async (url: string) => { const r = await fetch(url, { signal: AbortSignal.timeout(20_000) }); if (!r.ok) throw new Error(`HTTP ${r.status}`); return r.json(); };
const mins = (t: string) => Number(t.slice(0, 2)) * 60 + Number(t.slice(3));
const newId = (p: string) => p + crypto.randomUUID().replace(/-/g, "").slice(0, 10);

// ---------------------------------------------------------------- Cinemeta: titles, posters, descriptions
export type Meta = { id: string; type: string; name: string; year: string; poster: string };
export async function cinemeta(query: string): Promise<Meta[]> {
  const q = encodeURIComponent(query.replace(/\(\d{4}\)/, "").trim());
  const lists = await Promise.all(["movie", "series"].map((type) => json(`https://v3-cinemeta.strem.io/catalog/${type}/top/search=${q}.json`).catch(() => ({ metas: [] }))));
  return lists.flatMap((l) => (l.metas || []).slice(0, 6)).map((m: Record<string, string>) => ({ id: m.id, type: m.type, name: m.name, year: String(m.releaseInfo || "").slice(0, 4), poster: m.poster || "" }));
}
export async function cinemetaDetails(m: Meta): Promise<{ title: string; description: string; poster: string }> {
  const d = (await json(`https://v3-cinemeta.strem.io/meta/${m.type}/${m.id}.json`)).meta || {};
  return { title: m.year ? `${m.name} (${m.year})` : m.name, description: String(d.description || "").slice(0, 1000), poster: d.poster || m.poster };
}

// ---------------------------------------------------------------- Internet Archive: films anyone may show
type Found = { identifier: string; title: string; year?: string; licenseurl?: string };
async function archive(query: string): Promise<Found[]> {
  const words = query.replace(/[^\p{L}\p{N} ]/gu, " ").trim();
  const q = `title:(${words}) AND mediatype:movies AND licenseurl:*`;
  const p = new URLSearchParams({ q, rows: "60", output: "json", "sort[]": "downloads desc" });
  for (const f of ["identifier", "title", "year", "licenseurl"]) p.append("fl[]", f);
  const docs: Found[] = (await json("https://archive.org/advancedsearch.php?" + p)).response.docs;
  return docs.filter((d) => /publicdomain|\/licenses\/by(-sa)?\//.test(d.licenseurl || "")).slice(0, 12); // not the "no commercial use" or "no changes" ones
}
/** The item's best .mp4 a TV on home internet can stream. */
async function archiveFile(id: string): Promise<{ url: string; duration: number } | null> {
  const files: { name: string; length?: string; size?: string; height?: string }[] = (await json(`https://archive.org/metadata/${id}`)).files || [];
  const secs = (l: string) => (l.includes(":") ? l.split(":").reduce((s, x) => s * 60 + Number(x), 0) : Number(l));
  const ok = files.filter((f) => /\.mp4$/i.test(f.name) && f.length).map((f) => ({ f, d: Math.round(secs(f.length!)) }))
    .filter(({ f, d }) => d >= 5 && d <= 86_400 && (Number(f.size) * 8) / d < 7e6).sort((a, b) => b.d - a.d);
  const best = ok.filter((x) => x.d > ok[0].d * 0.9).sort((a, b) => Number(b.f.height || 0) - Number(a.f.height || 0))[0];
  return best ? { url: `https://archive.org/download/${id}/${best.f.name.split("/").map(encodeURIComponent).join("/")}`, duration: best.d } : null;
}

export function Finder({ cfg, add: addProgram }: { cfg: Config; add: (p: Program) => void }) {
  const films = [...cfg.auto.blocks].filter((b) => b.whole).sort((a, b) => b.max - a.max)[0]?.categories[0] || "Film Malam";
  const [q, setQ] = useState(""), [cat, setCat] = useState(films), [found, setFound] = useState<Found[] | null>(null), [note, setNote] = useState(""), [busy, setBusy] = useState("");
  const has = (id: string) => cfg.programs.some((p) => p.url.includes(`/download/${id}/`));
  async function search() {
    if (!q.trim()) return;
    setBusy("search"); setNote("Searching…");
    try { const r = await archive(q); setFound(r); setNote(r.length ? "" : "Nothing free to broadcast with that name."); } catch { setNote("The Internet Archive did not answer. Try again in a moment."); } finally { setBusy(""); }
  }
  async function add(f: Found) {
    if (!cat.trim()) { setNote("Pick the category to add it to first."); return; }
    setBusy(f.identifier); setNote(`Adding ${f.title}…`);
    try {
      const file = await archiveFile(f.identifier);
      if (!file) { setNote(`${f.title} has no video file TVs can stream.`); return; }
      const year = f.year || /\b(19|20)\d\d\b/.exec(f.title)?.[0] || "";
      const norm = (s: string) => s.normalize("NFD").toLowerCase().replace(/\(.*?\)|[^\p{L}\p{N}]/gu, "").replace(/^the/, "");
      const meta = (await cinemeta(f.title).catch(() => [])).find((m) => norm(f.title) && norm(m.name) === norm(f.title) && (!year || Math.abs(Number(m.year) - Number(year)) <= 1));
      const d = meta ? await cinemetaDetails(meta).catch(() => null) : null;
      const p: Program = { id: newId("p"), title: (d?.title || f.title).slice(0, 120), description: d?.description || "", category: cat.trim(), poster: d?.poster || `https://archive.org/services/img/${f.identifier}`, live: false, source: "Internet Archive", ...file };
      addProgram(p);
      setNote(`${p.title} added to ${cat}. Save to publish it.`);
    } catch { setNote(`${f.title} could not be added. Try again in a moment.`); } finally { setBusy(""); }
  }
  return (
    <section className="card c0-sec">
      <div className="c0-head"><div><h3>Find films</h3><p className="dl-sub">Public domain and openly licensed films from the Internet Archive, with posters and descriptions from Cinemeta.</p></div></div>
      <form className="c0-find" onSubmit={(e) => { e.preventDefault(); search(); }}>
        <input className="input" aria-label="Film title" placeholder="Film title" value={q} onChange={(e) => setQ(e.target.value)} />
        <input className="input" aria-label="Add to category" list="c0-cats" maxLength={40} required value={cat} onChange={(e) => setCat(e.target.value)} />
        <button className="btn small" type="submit" disabled={!!busy || !q.trim()}>Search</button>
      </form>
      <p className="dl-sub" role="status">{note}</p>
      {found?.map((f) => (
        <div className="c0-row" key={f.identifier}>
          <span className="c0-poster" aria-hidden><img src={`https://archive.org/services/img/${f.identifier}`} alt="" loading="lazy" /></span>
          <div className="c0-what"><b>{f.title}</b><span className="dl-sub">{[f.year, f.licenseurl?.includes("publicdomain") ? "Public domain" : "Open license, credit needed"].filter(Boolean).join(", ")}</span></div>
          <div className="c0-acts"><button className="nav-pill" type="button" disabled={!!busy || has(f.identifier)} onClick={() => add(f)}>{has(f.identifier) ? "Added" : "Add"}</button></div>
        </div>
      ))}
    </section>
  );
}

// ---------------------------------------------------------------- the line-up
const CHARTS: Record<string, string> = { id: "Most played in Indonesia", kr: "K-Pop chart", viral: "Viral Hits (Apple Music)", viralk: "Viral K-Pop (Apple Music)", kpopwrld: "KPOPWRLD (Apple Music)" };
export function AutoLineup({ cfg, put, music }: { cfg: Config; put: (p: Partial<Config>) => void; music?: Music }) {
  const [open, setOpen] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const { on, blocks } = cfg.auto;
  const cats = [...new Set([...cfg.programs.map((p) => p.category).filter(Boolean), ...blocks.flatMap((b) => b.categories)])].sort();
  const inCats = (b: Block) => cfg.programs.filter((p) => b.categories.some((c) => c.toLowerCase() === p.category.toLowerCase()));
  const setBlock = (id: string, patch: Partial<Block>) => put({ auto: { on, blocks: blocks.map((b) => (b.id === id ? { ...b, ...patch } : b)) } });
  const covered = new Set(blocks.flatMap((b) => { const a = mins(b.from), z = mins(b.to) > a ? mins(b.to) : mins(b.to) + 1440; return Array.from({ length: z - a }, (_, i) => (a + i) % 1440); })).size;

  async function starter() {
    setBusy(true);
    try {
      const s = (await import("./channel0-starter.json")).default as unknown as { programs: Program[]; blocks: Block[] };
      const ids = new Set(cfg.programs.map((p) => p.id)), used = new Set(blocks.map((b) => b.id));
      put({ programs: [...cfg.programs, ...s.programs.filter((p) => !ids.has(p.id)).map((p) => ({ ...p, live: !!p.live }))], auto: { on: true, blocks: [...blocks, ...s.blocks.filter((b) => !used.has(b.id))] } });
    } finally { setBusy(false); }
  }
  function addBlock() {
    const id = newId("b");
    put({ auto: { on, blocks: [...blocks, { id, name: "New block", description: "", from: "19:00", to: "21:00", days: [0, 1, 2, 3, 4, 5, 6], categories: cats.slice(0, 1), whole: false, max: 0 }] } });
    setOpen(id);
  }
  const summary = (b: Block) => {
    if (b.chart) {
      const k = music?.songs[b.chart]?.length || 0;
      if (k) return `${CHARTS[b.chart]}, from YouTube: ${k} songs, new every day`;
      return music && !music.ready ? "The server has no YouTube key yet, so other programmes play here" : `${CHARTS[b.chart]}, from YouTube: the songs arrive a moment after you save`;
    }
    const n = inCats(b).length;
    if (!n) return "No programmes in this category yet, so the block is skipped";
    if (b.whole) return `${b.categories.join(", ")}: up to ${b.max || n} a day from ${n}${b.max && n > b.max ? `, a film returns after ${Math.floor(n / b.max)} days` : ""}`;
    if (inCats(b).every((p) => p.live)) return `Live from ${inCats(b).map((p) => p.title).join(", ")}`;
    return `${b.categories.join(", ")}: ${n} programme${n > 1 ? "s" : ""}, a new order every day`;
  };
  return (
    <section className="card c0-sec">
      <datalist id="c0-cats">{cats.map((c) => <option key={c} value={c} />)}</datalist>
      <div className="c0-head">
        <div><h3>Automatic line-up</h3><p className="dl-sub">{on ? `On air around the clock. Blocks cover ${Math.round(covered / 60)} of 24 hours, and the rest is filled from the library.` : "Fills the whole day by itself from your programmes. Weekly times and one-time dates still win."}</p></div>
        <div className="c0-acts">
          <button className="c0-switch" type="button" role="switch" aria-checked={on} aria-label="Automatic line-up" disabled={!blocks.length} onClick={() => put({ auto: { on: !on, blocks } })}><i /></button>
          {!!cats.length && <button className="btn small" type="button" onClick={addBlock}>Add a block</button>}
        </div>
      </div>
      {!blocks.length && (
        <div className="c0-starter">
          <p>Start from a ready-made day: K-Pop ON, Indonesia Daily Hits, cartoons, documentaries, an afternoon film, and two or three films every night from 21:00 to 03:00. The music is today's chart, played by YouTube's own player. It adds 107 free-to-broadcast programmes, and you can change everything before saving.</p>
          <button className="btn primary small" type="button" disabled={busy} onClick={starter}>Use the ready-made day</button>
        </div>
      )}
      {[...blocks].sort((a, b) => mins(a.from) - mins(b.from)).map((b) => (
        <div className="c0-block" key={b.id}>
          <div className="c0-row">
            <b className="c0-time">{b.from}<small>to {b.to}</small></b>
            <div className="c0-what"><b>{b.name}</b><span className="dl-sub">{summary(b)}{b.days.length < 7 ? `. ${WEEK.filter((d) => b.days.includes(d)).map((d) => DAYS[d]).join(", ")}` : ""}</span></div>
            <div className="c0-acts">
              <button className="nav-pill" type="button" aria-expanded={open === b.id} onClick={() => setOpen(open === b.id ? null : b.id)}>{open === b.id ? "Close" : "Edit"}</button>
              <button className="nav-pill" type="button" aria-label={`Remove ${b.name}`} onClick={() => put({ auto: { on: on && blocks.length > 1, blocks: blocks.filter((x) => x.id !== b.id) } })}>Remove</button>
            </div>
          </div>
          {open === b.id && (
            <div className="c0-form">
              <div className="field"><label htmlFor={b.id + "n"}>Name</label><input className="input" id={b.id + "n"} maxLength={60} value={b.name} onChange={(e) => setBlock(b.id, { name: e.target.value })} /></div>
              <div className="field"><label htmlFor={b.id + "d"}>Description in the guide (optional)</label><input className="input" id={b.id + "d"} maxLength={300} value={b.description} onChange={(e) => setBlock(b.id, { description: e.target.value })} /></div>
              <div className="field"><label htmlFor={b.id + "f"}>From</label><input className="input" id={b.id + "f"} type="time" required value={b.from} onChange={(e) => e.target.value && setBlock(b.id, { from: e.target.value })} /></div>
              <div className="field"><label htmlFor={b.id + "t"}>To</label><input className="input" id={b.id + "t"} type="time" required value={b.to} onChange={(e) => e.target.value && setBlock(b.id, { to: e.target.value })} /></div>
              <div className="field wide"><label htmlFor={b.id + "c"}>Music videos from YouTube</label><select className="input" id={b.id + "c"} value={b.chart || ""} onChange={(e) => setBlock(b.id, { chart: e.target.value, ...(e.target.value ? { whole: false, max: 0 } : b.categories.length ? {} : { categories: cats.slice(0, 1) }) })}>
                <option value="">None, use the categories below</option>{Object.entries(CHARTS).map(([k, v]) => <option key={k} value={k}>{v}, new every day</option>)}</select></div>
              <div className="field wide"><span className="c0-label">{b.chart ? "Until there are songs, programmes from" : "Takes programmes from"}</span>
                <div className="c0-days" role="group" aria-label="Categories">{cats.map((c) => { const yes = b.categories.includes(c); return <button key={c} type="button" aria-pressed={yes} onClick={() => { const next = yes ? b.categories.filter((x) => x !== c) : [...b.categories, c]; if (next.length || b.chart) setBlock(b.id, { categories: next }); }}>{c}</button>; })}</div></div>
              {b.whole && <div className="field wide"><span className="c0-label">Time left over, programmes from (none: the next block starts early)</span>
                <div className="c0-days" role="group" aria-label="Categories for the time left over">{cats.map((c) => { const yes = !!b.rest?.includes(c); return <button key={c} type="button" aria-pressed={yes} onClick={() => setBlock(b.id, { rest: yes ? b.rest!.filter((x) => x !== c) : [...(b.rest || []), c] })}>{c}</button>; })}</div></div>}
              <div className="field wide"><span className="c0-label">Days</span>
                <div className="c0-days" role="group" aria-label="Days">{WEEK.map((w) => { const yes = b.days.includes(w); return <button key={w} type="button" aria-pressed={yes} onClick={() => { const days = yes ? b.days.filter((x) => x !== w) : [...b.days, w].sort(); if (days.length) setBlock(b.id, { days }); }}>{DAYS[w]}</button>; })}</div></div>
              <div className="field wide"><label className="c0-check"><input type="checkbox" checked={b.whole} disabled={!!b.chart} onChange={(e) => setBlock(b.id, { whole: e.target.checked, max: e.target.checked ? b.max || 3 : 0 })} />Films: show each one in full and list it by name</label>
                {b.whole && <label className="c0-unit">At most <input className="input" type="number" min={1} max={12} key={b.max} defaultValue={b.max || 3} onBlur={(e) => { const max = Math.max(1, Math.min(12, Math.floor(Number(e.target.value) || 1))); e.target.value = String(max); if (max !== b.max) setBlock(b.id, { max }); }} /> a day</label>}
                {b.whole && <label className="c0-check"><input type="checkbox" checked={!!b.serial} onChange={(e) => setBlock(b.id, { serial: e.target.checked })} />A series: in the library&apos;s order, the next episodes every day</label>}
                {b.whole && <label className="c0-check"><input type="checkbox" checked={!!b.open} onChange={(e) => setBlock(b.id, { open: e.target.checked })} />Ends when its last programme does; the next block waits for it</label>}</div>
            </div>
          )}
        </div>
      ))}
      {!!blocks.length && <p className="dl-sub c0-past">Adding or removing programmes in a category reshuffles its blocks, including the one on air.</p>}
    </section>
  );
}
