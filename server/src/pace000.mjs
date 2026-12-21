// Channel 000's running order: the line-up (channel000.mjs, auto000.mjs) says what belongs when, this says what really plays.
//  - every video plays to its end; what follows waits for it (a few minutes late at most),
//  - a video that would end much too late makes room for a shorter one of the same kind,
//  - what is left over, every change of programme and every break between an episode's parts is ONCE's own: advertisements
//    and what comes next, shown by the player page.
// Worked out a day at a time from the line-up alone: the same config always gives the same seconds, also after a restart.
const DAY = 86_400_000, LATE = 5 * 60_000, SHORTEST = 45_000, LONG = 4 * 60_000;
/** Between two programmes: an advertisement, the schedule, then the bumper ("Sesaat lagi…", website/public/channel/music.html).
 *  Also the time a screen on a slow line has to finish its video. */
export const BUMPER = 45_000;
/** Between two parts of an episode: the jingle, two advertisements and "we're back" (`rundown` in website/public/channel/music.html). */
export const BREAK = 52_000;
/** Not a video: the apps hand YouTube addresses to our player page, which shows the promo itself. */
export const PROMO_URL = "https://www.youtube.com/watch?once=promo";

const name = (r) => (r.block && !r.block.whole ? r.block.name : r.program.title);
const promo = (start, end) => ({ start, end, program: { id: "once-promo", promo: true, live: false, url: PROMO_URL, title: "ONCE", description: "", category: "", poster: "", source: "" } });
/** What people see as one programme. */
const groupOf = (r) => (r.block && !r.block.whole ? `b:${r.block.id || r.block.name}` : r.program ? `p:${r.program.id}` : "song");

/** The line-up's rows as what they stand for: a video, or an episode with all its parts. [from]: when it may start. */
function unitsOf(rows) {
  const out = [];
  let seen = -Infinity;
  for (const r of rows) {
    const from = Math.max(r.start, seen), last = out.at(-1);
    seen = Math.max(seen, r.end);
    if (last && last.program?.parts && last.program.id === r.program?.id) { last.to = r.end; continue; }
    const p = r.program, videos = p?.parts || [p];
    out.push({ program: p, block: r.block, from, to: r.end, joined: r.start < from - 1000 || (p?.parts && p.url !== p.parts[0].url),
      still: !p || p.live, ms: p ? videos.reduce((s, x) => s + x.duration * 1000, (videos.length - 1) * BREAK) : 0 });
  }
  return out;
}

/** Local day [mid, mid + 24 h) as it plays, beginning when the day before is over. [lineup](mid) gives the plan, [pool](row)
 *  the programmes of a row's own kind, [songs] what a long break may hold. */
function day(mid, begin, lineup, pool, songs) {
  const out = [], recent = [];
  let t = begin;
  const last = () => out.at(-1);
  const breakUntil = (end) => { if (end <= t) return; if (last()?.program?.promo) last().end = end; else out.push(promo(t, end)); t = end; };
  /** A change of programme gets a bumper first. */
  const lead = (u) => (last()?.program && !last().program.promo && !last().program.live && groupOf(last()) !== groupOf(u) ? BUMPER : 0);
  const place = (u) => {
    breakUntil(t + lead(u));
    for (const [i, v] of (u.program.parts || [null]).entries()) {
      if (i) { breakUntil(t + BREAK); last().program.part = [i + 1, u.program.parts.length]; }
      const program = v ? { ...u.program, url: v.url, duration: v.duration } : u.program;
      out.push({ program, start: t, end: t += program.duration * 1000, block: u.block });
    }
    recent.push(u.program.id); if (recent.length > 40) recent.shift();
  };
  /** Shorter videos of the same kind, the longest that fit first, for what is left of a block. */
  const fit = (u, kind, least = 0) => {
    for (;;) {
      const room = u.to - t - lead(u);
      const best = kind.filter((p) => !p.live && !p.parts && p.duration * 1000 <= room && p.duration * 1000 >= SHORTEST && !recent.includes(p.id)).reduce((a, b) => (!a || b.duration > a.duration ? b : a), null);
      if (!best || room < least) return;
      place({ program: best, block: u.block });
    }
  };
  for (const u of unitsOf(lineup(mid))) {
    if (u.to <= t || (u.joined && u.from <= mid && t > mid)) continue; // the day before played it, or the one before ran into it
    if (!u.program) { out.push({ program: null, start: t, end: u.to }); t = u.to; continue; } // nothing planned: the ONCE intro
    if (u.from - t > LONG) fit({ to: u.from }, songs, LONG);
    if (u.from - t >= 5_000) breakUntil(u.from);
    if (u.still) { out.push({ program: u.program, start: t, end: u.to, block: u.block }); t = u.to; continue; }
    const room = u.to - t - lead(u), over = u.ms - room, most = u.block?.whole || u.program.parts ? Math.max(LATE, u.ms * 0.15) : LATE;
    if (!u.joined && (over <= 1000 || (over <= most && room >= u.ms / 2))) { place(u); continue; }
    if (!u.block?.whole) fit(u, pool(u));
    fit({ to: u.to }, songs, LONG);
    breakUntil(u.to);
  }
  out.forEach((r, i) => { // a promo announces what follows it
    if (!r.program?.promo) return;
    const next = out.slice(i + 1, i + 3).find((x) => x.program) || (i === out.length - 1 ? lineup(mid + DAY).find((x) => x.program) : null);
    r.program.duration = Math.round((r.end - r.start) / 1000);
    if (next) { r.program.title = `${r.program.part ? "Lanjut" : "Segera"}: ${r.program.part ? next.program.title : name(next)}`; r.program.poster = next.program.poster || ""; }
  });
  return { rows: out, end: t };
}

const days = new WeakMap(); // config -> day -> what was worked out (a saved change makes a new config)

/** The running order of the local day that begins at [mid]. */
function dayAt(cfg, mid, lineup, pool, songs, back = 2) {
  let m = days.get(cfg);
  if (!m) days.set(cfg, m = new Map());
  const key = `${mid}/${back}`;
  if (m.has(key)) return m.get(key);
  if (m.size > 60) m.clear();
  const begin = back ? Math.max(mid, dayAt(cfg, mid - DAY, lineup, pool, songs, back - 1).end) : mid;
  const made = day(mid, begin, lineup, pool, songs);
  m.set(key, made);
  return made;
}

/** Everything that plays from [from] on for [hours], in order and without holes. */
export function running(cfg, from, hours, lineup, pool, songs = []) {
  const off = cfg.tz_offset_min * 60_000, until = from + hours * 3_600_000, out = [];
  for (let mid = Math.floor((from + off) / DAY) * DAY - off - DAY; mid < until; mid += DAY)
    for (const r of dayAt(cfg, mid, lineup, pool, songs).rows) {
      const last = out.at(-1), start = Math.max(r.start, last?.end ?? -Infinity);
      if (r.end <= from || start >= until || r.end <= start) continue;
      if (last && start > last.end) out.push(promo(last.end, start));
      out.push(start === r.start ? r : { ...r, start });
    }
  return out;
}
