// Channel 000's automatic line-up: the day is cut into blocks ("K-Pop ON" 07:00-09:00, films 21:00-03:00), each block takes
// its programmes from one or more categories of the library, and what no block covers is filled too, so something is always on.
// Nothing random and nothing stored: the same config and the same minute always give the same programme, on every server restart.
const DAY = 86_400_000;

function hash(s) {
  let h = 2166136261;
  for (let i = 0; i < s.length; i++) h = Math.imul(h ^ s.charCodeAt(i), 16777619);
  h ^= h >>> 13; h = Math.imul(h, 0x5bd1e995);
  return (h ^ (h >>> 15)) >>> 0;
}
const minutes = (t) => { const [h, m] = t.split(":").map(Number); return h * 60 + m; };

/** The block's programmes in their own fixed, shuffled order. Walking through it day after day keeps the same film away
 *  for as long as the library allows. */
function order(pool, seed) {
  return pool.map((p) => [hash(`${seed}/${p.id}`), p]).sort((a, b) => a[0] - b[0]).map((x) => x[1]);
}

/** A programme in several videos (an episode uploaded in parts) as the rows that play one after the other. */
export function partsOf(p, start) {
  let t = start;
  return (p.parts || [p]).map((x) => ({ program: p.parts ? { ...p, url: x.url, duration: x.duration } : p, start: t, end: t += x.duration * 1000 }));
}

/** Programmes back to back over [start, end). [whole]: only ones that end in time, at most [max] of them (films).
 *  [serial]: in the library's own order, the next [max] every day (a series). */
function fill(pool, seed, day, start, end, { whole = false, max = 0, serial = false } = {}) {
  const list = serial ? pool : order(pool, seed), n = list.length, out = [];
  const average = pool.reduce((s, p) => s + p.duration * 1000, 0) / n;
  let per = whole && max ? max : Math.max(1, Math.ceil((end - start) / average));
  if (!serial && n > 1 && per % n === 0) per++; // otherwise every day would open with the same one
  let t = start, shown = 0;
  for (let k = day * per, tries = 0; t < end && tries < 5000; k++, tries++) {
    if (whole && shown >= (max || n)) break;
    const p = list[((k % n) + n) % n];
    const until = p.live && n === 1 ? end : t + p.duration * 1000;
    if (whole && until > end && out.length) break; // a lone film longer than its block still starts, cut at the end
    if (p.parts) for (const r of partsOf(p, t)) { if (r.start < end) out.push({ ...r, end: Math.min(r.end, end) }); }
    else out.push({ program: p, start: t, end: Math.min(until, end) });
    shown++;
    t = until;
  }
  return out;
}

const plans = new WeakMap(); // config -> what was worked out for it (a saved change makes a new config)
function plan(cfg, key, make) {
  let m = plans.get(cfg);
  if (!m) plans.set(cfg, m = new Map());
  if (m.size > 400) m.clear();
  if (!m.has(key)) m.set(key, make());
  return m.get(key);
}

/** What the automatic line-up plays at [t]: { program, start, end, block } or null when it is off or the library is empty. */
export function autoAt(cfg, t) {
  const auto = cfg.auto;
  if (!auto?.on || !cfg.programs.length) return null;
  const off = cfg.tz_offset_min * 60_000;
  const midnight = Math.floor((t + off) / DAY) * DAY - off;
  const pools = plan(cfg, "pools", () => {
    const of = (cats) => cfg.programs.filter((p) => cats.includes(p.category.toLowerCase()));
    const blocks = auto.blocks.map((b) => (b.chart && cfg.music?.[b.chart]?.length ? cfg.music[b.chart] : of(b.categories.map((c) => c.toLowerCase()))));
    // between blocks: everything that is neither a film block's nor a live relay, if there is anything
    const films = new Set(auto.blocks.flatMap((b, i) => (b.whole ? blocks[i] : [])));
    const mix = [cfg.programs.filter((p) => !films.has(p) && !p.live), cfg.programs.filter((p) => !p.live), cfg.programs].find((x) => x.length);
    const rest = auto.blocks.map((b) => (b.rest?.length ? of(b.rest.map((c) => c.toLowerCase())) : []));
    return { blocks, mix, rest };
  });
  const dayOf = (ms) => Math.floor((ms + off) / DAY);
  const rowsOf = (o, end) => plan(cfg, `b${o.i}/${o.start}`, () => fill(pools.blocks[o.i], o.b.id, dayOf(o.start), o.start, end, o.b));
  const times = plan(cfg, `day${midnight}`, () => {
    const out = [];
    for (const mid of [midnight - DAY, midnight, midnight + DAY]) {
      const dow = new Date(mid + off).getUTCDay();
      auto.blocks.forEach((b, i) => {
        if (!pools.blocks[i].length || !b.days.includes(dow)) return;
        const from = minutes(b.from), to = minutes(b.to);
        out.push({ b, i, start: mid + from * 60_000, end: mid + (to > from ? to : to + 1440) * 60_000 });
      });
    }
    out.sort((x, y) => x.start - y.start);
    // an open block ends with its last programme, and whatever comes after it waits for that
    for (const o of out) if (o.b.open) {
      const set = o.end;
      o.end = rowsOf(o, o.start + DAY / 2).at(-1).end;
      for (const x of out) if (x !== o && x.start >= o.start && x.start < o.end && x.end > set) x.start = o.end;
    }
    return out.filter((o) => o.end > o.start).sort((x, y) => x.start - y.start);
  });
  const next = times.find((o) => o.start > t)?.start ?? Infinity;
  const on = times.filter((o) => o.start <= t && t < o.end).pop(); // the one that started last
  let from = midnight; // where the stretch we are in began
  for (const o of times) if (o.end <= t && o.end > from) from = o.end;
  if (on) {
    const rows = rowsOf(on, on.end);
    const row = rows.find((r) => r.start <= t && t < r.end);
    if (row) return { program: row.program, start: row.start, end: Math.min(row.end, next), block: on.b };
    from = Math.max(from, rows[rows.length - 1].end); // the films ended early
  }
  // films over early: the block's own choice for what is left, or else the block after them starts early
  const rest = on && pools.rest[on.i].length ? pools.rest[on.i] : null;
  const after = on && !rest && times.find((o) => o.start >= on.end && o.start - on.end < 60_000 && !o.b.whole);
  const until = Math.min(next, on ? on.end : Infinity, after ? Infinity : midnight + DAY);
  const rows = plan(cfg, `m${from}/${until}`, () => fill(rest || (after ? pools.blocks[after.i] : pools.mix), rest ? `${on.b.id}-` : after ? `${after.b.id}+` : `mix${Math.floor(((from + off) % DAY) / 3_600_000)}`, dayOf(from), from, until));
  const row = rows.find((r) => r.start <= t && t < r.end);
  return row ? { program: row.program, start: row.start, end: row.end, ...(after ? { block: after.b } : {}) } : null;
}

/** The programmes a row's block takes its own from; without a block, those of the same category. */
export function kindOf(cfg, row) {
  const b = row.block;
  if (b?.chart && cfg.music?.[b.chart]?.length) return cfg.music[b.chart];
  const cats = (b ? b.categories : [row.program.category]).map((c) => c.toLowerCase());
  return plan(cfg, `kind ${cats.join("|")}`, () => cfg.programs.filter((p) => cats.includes(p.category.toLowerCase())));
}

/** Guide rows for people: a block of songs or shorts is one programme ("K-Pop ON"), a film is itself. One that was already
 *  running behind a scheduled programme is listed from when it shows. */
export function grouped(entries) {
  const out = [];
  for (const e of entries) {
    const last = out[out.length - 1];
    if (e.program?.promo) { if (last) last.end = e.end; continue; } // a promo belongs to the programme before it
    const name = e.block && !e.block.whole ? e.block.name : "";
    if (last && name && last.group === e.block.id && e.start <= last.end) { last.end = e.end; continue; }
    if (last && e.program?.parts && last.program?.id === e.program.id && e.start === last.end) { last.end = e.end; continue; }
    out.push({ group: name ? e.block.id : "", title: name || e.program?.title || "", description: name ? e.block.description || "" : e.program?.description || "",
      category: e.program?.category || "", poster: e.program?.poster || "", program: name ? null : e.program, start: last ? Math.max(e.start, last.end) : e.start, end: e.end });
  }
  return out;
}
