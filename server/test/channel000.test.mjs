import test from "node:test";
import assert from "node:assert/strict";
import { grouped } from "../src/auto000.mjs";
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { onAir, guide, paced, playing, sanitizeChannel, toXmltv, createChannel000 } from "../src/channel000.mjs";
import { rewritePlaylist } from "../src/channel000.mjs";
import { createStream, line, playlist, posixZone, trackAt } from "../src/stream000.mjs";
import { openDb } from "../src/db.mjs";
import { createTahoeServer } from "../src/app.mjs";
import { ensureBootstrapAdmin } from "../src/auth.mjs";

const P = (id, duration) => ({ id, title: id.toUpperCase(), url: `https://cdn.example/${id}.mp4`, duration });
const base = { name: "ONCE", tz_offset_min: 480, programs: [P("news", 1800), P("film", 5400), P("clip", 600)], slots: [], daily: [], filler: [] };
const at = (iso) => Date.parse(iso);

test("channel 000: nothing scheduled and no filler means the ONCE intro (null)", () => {
  assert.equal(onAir(base, at("2026-12-10T00:00:00Z")), null);
});

test("channel 000: a daily rule plays at local time with the right offset", () => {
  const cfg = { ...base, daily: [{ time: "08:00", days: [0, 1, 2, 3, 4, 5, 6], program: "news" }] };
  // 08:10 WITA = 00:10 UTC
  const a = onAir(cfg, at("2026-12-10T00:10:00Z"));
  assert.equal(a.program.id, "news");
  assert.equal(a.start, at("2026-12-10T00:00:00Z"));
  assert.equal(onAir(cfg, at("2026-12-10T00:31:00Z")), null);
});

test("channel 000: a one-off slot wins over a daily rule; filler fills the gaps and stops at the next show", () => {
  const cfg = { ...base, daily: [{ time: "08:00", days: [3], program: "news" }], slots: [{ start: "2026-12-10T00:05:00Z", program: "film" }], filler: ["clip"] };
  assert.equal(onAir(cfg, at("2026-12-10T00:06:00Z")).program.id, "film"); // 2026-12-10 is a Thursday locally? the slot wins anyway
  const f = onAir(cfg, at("2026-12-09T23:58:00Z"));
  assert.equal(f.program.id, "clip");
  assert.ok(f.end <= at("2026-12-10T00:05:00Z"));
});

test("channel 000: the guide is continuous and XMLTV escapes titles", () => {
  const cfg = { ...base, programs: [{ ...P("a", 3600), title: "Tom & Jerry <live>" }], filler: ["a"] };
  const g = guide(cfg, at("2026-12-10T00:00:00Z"), 3);
  for (let i = 1; i < g.length; i++) assert.equal(g[i].start, g[i - 1].end);
  const x = toXmltv(cfg, g, "");
  assert.match(x, /Tom &amp; Jerry &lt;live&gt;/);
});

test("channel 000: Studio input is validated", () => {
  assert.match(sanitizeChannel({ programs: [{ id: "x", url: "ftp://a", duration: 60 }] }).error, /http/);
  assert.match(sanitizeChannel({ programs: [P("x", 60)], daily: [{ time: "25:00", program: "x" }] }).error, /HH:MM/);
  assert.match(sanitizeChannel({ programs: [P("x", 60)], slots: [{ start: "2026-12-10T00:00:00Z", program: "nope" }] }).error, /unknown/);
  const ok = sanitizeChannel({ name: "ONCE TV", programs: [P("x", 60)], filler: ["x", "ghost"] });
  assert.deepEqual(ok.cfg.filler, ["x"]);
});

test("channel 000 over HTTP: public read, key-protected edits, logo, wrong-key lockout", async () => {
  const dir = mkdtempSync(join(tmpdir(), "c000-"));
  const db = openDb(":memory:");
  const channel000 = createChannel000({ dataDir: dir, token: "studio-key", now: () => at("2026-12-10T00:10:00Z") });
  const srv = createTahoeServer({ db, sessionSecret: "s".repeat(40), secureCookies: false, channel000, fetchCatalog: async () => ({}) });
  await new Promise((r) => srv.listen(0, "127.0.0.1", r));
  const url = `http://127.0.0.1:${srv.address().port}`;
  try {
    assert.equal((await fetch(url + "/api/studio/channel000")).status, 401);
    assert.equal((await fetch(url + "/api/studio/channel000", { headers: { Authorization: "Bearer wrong" } })).status, 401);
    const put = await fetch(url + "/api/studio/channel000", { method: "PUT", headers: { Authorization: "Bearer studio-key", "Content-Type": "application/json" },
      body: JSON.stringify({ ...base, name: "ONCE TV", daily: [{ time: "08:00", days: [0, 1, 2, 3, 4, 5, 6], program: "news" }] }) });
    assert.equal(put.status, 200);
    const pub = await (await fetch(url + "/api/public/channel000")).json();
    assert.equal(pub.name, "ONCE TV");
    assert.equal(pub.now.id, "news");
    assert.equal(pub.now.offset, 600);
    assert.equal(JSON.stringify(pub).includes("studio-key"), false);
    const png = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0]);
    assert.equal((await fetch(url + "/api/studio/channel000/logo", { method: "PUT", headers: { Authorization: "Bearer studio-key" }, body: png })).status, 200);
    const logo = await fetch(url + "/api/public/channel000/logo");
    assert.equal(logo.headers.get("content-type"), "image/png");
    assert.match(await (await fetch(url + "/api/public/channel000/epg.xml")).text(), /<display-name>ONCE TV<\/display-name>/);
    for (let i = 0; i < 12; i++) await fetch(url + "/api/studio/channel000", { headers: { Authorization: "Bearer nope" } });
    assert.equal((await fetch(url + "/api/studio/channel000", { headers: { Authorization: "Bearer studio-key" } })).status, 429);
  } finally {
    srv.closeAllConnections?.();
    await new Promise((r) => srv.close(r));
    db.close();
    rmSync(dir, { recursive: true, force: true });
  }
});

test("channel 000: studio stays off without a key", async () => {
  const c = createChannel000({ dataDir: mkdtempSync(join(tmpdir(), "c000-")) });
  let code = 0;
  const res = { writeHead: (c2) => { code = c2; }, end: () => {} };
  await c.handle({ headers: {}, socket: {} }, res, "/api/studio/channel000", "GET", {}, "http://x");
  assert.equal(code, 404);
});

test("playlists for browsers: nested lists through the proxy, segments direct", () => {
  const p = (x) => "P(" + x + ")";
  const master = rewritePlaylist("#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nindex-v1.m3u8\n", "https://h.example/s/a/master.m3u8", p);
  assert.match(master, /^P\(https:\/\/h\.example\/s\/a\/index-v1\.m3u8\)$/m);
  const media = rewritePlaylist('#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI="k.key"\n#EXTINF:10,\nseg1.ts\n#EXTINF:10,\nhttps://cdn.example/x.png\n', "https://h.example/s/a/index.m3u8", p);
  assert.match(media, /URI="https:\/\/h\.example\/s\/a\/k\.key"/);
  assert.match(media, /^https:\/\/h\.example\/s\/a\/seg1\.ts$/m);
  assert.match(media, /^https:\/\/cdn\.example\/x\.png$/m);
});

test("channel 000 from the web admin: sign-in required, edits, logo, and no overwriting someone else's change", async () => {
  const dir = mkdtempSync(join(tmpdir(), "c000-"));
  const db = openDb(":memory:");
  const channel000 = createChannel000({ dataDir: dir, now: () => at("2026-12-10T00:10:00Z") }); // no studio key: the admin sign-in is enough
  const srv = createTahoeServer({ db, sessionSecret: "s".repeat(40), secureCookies: false, channel000, fetchCatalog: async () => ({}) });
  ensureBootstrapAdmin(db, "admin", "test-password-123");
  await new Promise((r) => srv.listen(0, "127.0.0.1", r));
  const url = `http://127.0.0.1:${srv.address().port}`, path = url + "/api/admin/channel000";
  try {
    for (const [p, m] of [["", "GET"], ["", "PUT"], ["/logo", "PUT"], ["/logo", "DELETE"]]) assert.equal((await fetch(path + p, { method: m, body: m === "PUT" ? "{}" : undefined })).status, 401);
    const login = await fetch(url + "/api/admin/login", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ username: "admin", password: "test-password-123" }) });
    const headers = { Cookie: login.headers.get("set-cookie").split(";")[0], "Content-Type": "application/json" };
    const first = await (await fetch(path, { headers })).json();
    assert.equal(first.updated_at, null);
    const put = (body) => fetch(path, { method: "PUT", headers, body: JSON.stringify(body) });
    const ok = await put({ ...base, name: "ONCE Nol", filler: ["clip"], base_updated_at: first.updated_at });
    assert.equal(ok.status, 200);
    assert.equal((await (await fetch(url + "/api/public/channel000")).json()).now.id, "clip");
    assert.equal((await put({ ...base, name: "Stale", base_updated_at: "2026-01-01T00:00:00.000Z" })).status, 409);
    assert.equal((await put({ ...base, programs: [{ id: "x", url: "nope", duration: 60 }] })).status, 400);
    const png = Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0]);
    assert.equal((await fetch(path + "/logo", { method: "PUT", headers, body: png })).status, 200);
    assert.equal((await fetch(url + "/api/public/channel000/logo")).status, 200);
    assert.equal((await fetch(path + "/logo", { method: "DELETE", headers })).status, 200);
    assert.equal((await fetch(url + "/api/public/channel000/logo")).status, 404);
    const now = await (await fetch(path, { headers })).json();
    assert.equal(now.name, "ONCE Nol");
    assert.ok(db.prepare("SELECT count(*) n FROM audit_logs WHERE action LIKE 'channel000%'").get().n >= 3);
  } finally {
    srv.closeAllConnections?.();
    await new Promise((r) => srv.close(r));
    db.close();
    rmSync(dir, { recursive: true, force: true });
  }
});

const cat = (id, category, duration, more = {}) => ({ ...P(id, duration), category, ...more });
const library = [...Array.from({ length: 8 }, (_, i) => cat(`film${i}`, "Film", 5400 + i * 300)), ...Array.from({ length: 15 }, (_, i) => cat(`song${i}`, "Musik", 200 + i * 7)),
  ...Array.from({ length: 5 }, (_, i) => cat(`toon${i}`, "Kartun", 420 + i)), cat("relay", "K-Pop", 3600, { live: true })];
const block = (id, name, from, to, categories, more = {}) => ({ id, name, from, to, categories, days: [0, 1, 2, 3, 4, 5, 6], ...more });
const autoCfg = () => sanitizeChannel({ name: "ONCE", tz_offset_min: 480, programs: library, auto: { on: true, blocks: [
  block("kpop", "K-Pop ON", "07:00", "09:00", ["k-pop"]), block("hits", "Daily Hits", "16:00", "18:00", ["Musik"]),
  block("film", "Bioskop Malam", "21:00", "03:00", ["Film"], { whole: true, max: 3 })] } }).cfg;
const evening = at("2026-12-10T13:00:00Z"); // 21:00 WITA

test("automatic line-up: something is on every minute of a week, with no gaps or overlaps", () => {
  const cfg = autoCfg(), from = at("2026-12-10T00:00:00Z"), g = guide(cfg, from, 168, 100000);
  assert.ok(g.length > 500);
  g.forEach((e, i) => { assert.ok(e.program, new Date(e.start).toISOString()); if (i) assert.equal(e.start, g[i - 1].end); });
  for (let t = from; t < from + 2 * 86400e3; t += 61e3) { const a = onAir(cfg, t); assert.ok(a.start <= t && t < a.end); }
});

test("automatic line-up: a series goes on where it stopped the night before", () => {
  const programs = [1, 2, 3, 4, 5].map((i) => ({ id: `e${i}`, title: `Episode ${i}`, category: "Serial", url: `https://x.test/${i}.mp4`, duration: 45 * 60 }));
  const { cfg } = sanitizeChannel({ name: "ONCE", tz_offset_min: 480, programs, auto: { on: true, blocks: [
    { id: "s", name: "Serial", from: "03:00", to: "05:00", days: [0, 1, 2, 3, 4, 5, 6], categories: ["Serial"], whole: true, serial: true, max: 2 }] } });
  assert.equal(cfg.auto.blocks[0].serial, true);
  const first = Date.parse("2026-12-20T19:00:00Z"), got = [];
  for (let d = 0; d < 5; d++) for (const m of [1, 46]) got.push(Number(onAir(cfg, first + d * 86_400_000 + m * 60_000).program.id.slice(1)));
  for (let i = 1; i < got.length; i++) assert.equal(got[i], (got[i - 1] % 5) + 1, got.join());
});

test("automatic line-up: one episode in parts a night, its block ends with it and the next one waits", () => {
  const ep = (i, mins) => ({ id: `ep${i}`, title: `Talk ${i}`, category: "Talk", duration: 60, url: `https://x.test/${i}-1.mp4`, parts: [1, 2, 3].map((k) => ({ url: `https://x.test/${i}-${k}.mp4`, duration: mins * 20 })) });
  const { cfg } = sanitizeChannel({ name: "ONCE", tz_offset_min: 480, programs: [ep(1, 45), ep(2, 150), ep(3, 90), cat("doc", "Doc", 600), cat("f1", "Film", 5400)], auto: { on: true, blocks: [
    block("talk", "Talk", "19:00", "20:00", ["Talk"], { whole: true, open: true, max: 1 }), block("doc", "Doc", "19:30", "21:00", ["Doc"]), block("film", "Film", "21:00", "23:00", ["Film"], { whole: true, max: 1 })] } });
  assert.equal(cfg.programs[0].duration, 2700);
  const seen = new Set();
  for (let d = 0; d < 3; d++) {
    const from = at("2026-12-10T11:00:00Z") + d * 86400e3, g = guide(cfg, from, 5, 1000), talk = g.filter((e) => e.block?.id === "talk");
    g.forEach((e, i) => { assert.ok(e.program); if (i) assert.equal(e.start, g[i - 1].end); });
    assert.deepEqual(talk.map((e) => e.program.url.slice(-5, -4)), ["1", "2", "3"]);
    const len = cfg.programs.find((p) => p.id === talk[0].program.id).duration * 1000, end = from + len;
    assert.equal(talk[2].end, end); seen.add(talk[0].program.id);
    assert.equal(grouped(g).filter((r) => r.title.startsWith("Talk")).length, 1);
    const film = g.find((e) => e.block?.id === "film");
    assert.equal(film.start, Math.max(end, from + 2 * 3600e3)); // 21:00, or when a longer episode is over
    assert.equal(g.find((e) => e.start === end).block.id, len < 2 * 3600e3 ? "doc" : "film");
  }
  assert.equal(seen.size, 3);
});

test("automatic line-up: two or three whole films a night, none of them shown the night before", () => {
  const cfg = autoCfg(); let before = [];
  for (let d = 0; d < 20; d++) {
    const g = guide(cfg, evening + d * 86400e3, 6, 1000).filter((e) => e.block?.id === "film");
    const ids = g.map((e) => e.program.id);
    assert.ok(ids.length === 2 || ids.length === 3, ids.join());
    assert.equal(new Set(ids).size, ids.length);
    assert.ok(!ids.some((x) => before.includes(x)), `night ${d}: ${before} then ${ids}`);
    for (const e of g) assert.equal(e.end - e.start, e.program.duration * 1000);
    assert.ok(g.at(-1).end <= evening + d * 86400e3 + 6 * 3600e3);
    before = ids;
  }
});

test("automatic line-up: songs change daily, a relayed channel keeps its block, people see blocks and films", () => {
  const cfg = autoCfg(), five = at("2026-12-10T08:00:00Z"); // 16:00 WITA
  assert.notEqual(onAir(cfg, five).program.id, onAir(cfg, five + 86400e3).program.id);
  const k = onAir(cfg, at("2026-12-09T23:30:00Z")); // 07:30 WITA
  assert.deepEqual([k.program.id, k.end - k.start], ["relay", 7200e3]);
  const x = toXmltv(cfg, guide(cfg, five, 12, 5000), "");
  assert.equal(x.match(/<title>Daily Hits<\/title>/g).length, 1);
  assert.ok(!/SONG3/.test(x.split("Daily Hits")[1].split("</programme>")[0]));
  assert.match(x, /<title>FILM\d<\/title>/);
});

test("automatic line-up: a one-off programme wins, and ONCE Studio's saves keep the blocks and live marks", () => {
  const cfg = autoCfg();
  const slot = { ...cfg, slots: [{ start: new Date(evening + 600e3).toISOString(), program: "toon1" }] };
  assert.equal(onAir(slot, evening + 601e3).program.id, "toon1");
  assert.equal(onAir(slot, evening + 60e3).end, evening + 600e3);
  const { auto, ...studio } = cfg;
  const saved = sanitizeChannel({ ...studio, programs: studio.programs.map(({ live, ...p }) => p) }, cfg).cfg;
  assert.deepEqual(saved.auto, auto);
  assert.equal(saved.programs.find((p) => p.id === "relay").live, true);
  assert.match(sanitizeChannel({ programs: library, auto: { on: true, blocks: [block("a", "A", "7:00", "09:00", ["Film"])] } }).error, /HH:MM/);
  assert.match(sanitizeChannel({ programs: library, auto: { on: true, blocks: [block("a", "A", "07:00", "09:00", [])] } }).error, /category/);
});

test("automatic line-up: films over early hand over to the block after them, still two or three films", () => {
  const { cfg } = sanitizeChannel({ name: "ONCE", tz_offset_min: 480, programs: [cat("f1", "Film", 3600), cat("f2", "Film", 3700), cat("f3", "Film", 3800), cat("f4", "Film", 3900), ...library.filter((p) => p.category === "Kartun")],
    auto: { on: true, blocks: [block("film", "Bioskop Malam", "21:00", "03:00", ["Film"], { whole: true, max: 3 }), block("late", "Teman Begadang", "03:00", "05:00", ["Kartun"])] } });
  const rows = grouped(guide(cfg, evening, 8, 5000));
  assert.deepEqual(rows.map((r) => !!r.program), [true, true, true, false]);
  assert.equal(rows[3].title, "Teman Begadang");
  assert.equal(rows[3].end, evening + 8 * 3600e3);
});

test("guide rows follow each other, also after a programme that cut into a block", () => {
  const cfg = { ...autoCfg(), daily: [{ time: "17:01", days: [0, 1, 2, 3, 4, 5, 6], program: "toon0" }] };
  const rows = grouped(guide(cfg, at("2026-12-10T08:00:00Z"), 24, 5000));
  rows.slice(1).forEach((r, i) => assert.equal(r.start, rows[i].end));
});

test("courtesy: programmes carry their source, an editor that doesn't know it keeps it", () => {
  const made = sanitizeChannel({ programs: [cat("a", "Film", 600, { source: "Internet Archive" }), cat("b", "Film", 600)] }).cfg;
  assert.deepEqual(made.programs.map((p) => p.source), ["Internet Archive", ""]);
  assert.equal(sanitizeChannel({ programs: [cat("a", "Film", 600)] }, made).cfg.programs[0].source, "Internet Archive");
  assert.equal(sanitizeChannel({ programs: [cat("a", "Film", 600, { source: "" })] }, made).cfg.programs[0].source, "");
});

test("music: a block that follows a chart plays today's songs from YouTube, and keeps them when a day goes wrong", async () => {
  const { fetchMusic, playlistSongs, seconds } = await import("../src/music000.mjs");
  const { match } = await import("../src/music000.mjs");
  assert.ok(match(["Dynamite"], ["BTS"], "BTS (방탄소년단) 'Dynamite' Official MV", "HYBE LABELS") > 0);
  assert.ok(match(["DDU-DU DDU-DU"], ["BLACKPINK"], "BLACKPINK - ‘뚜두뚜두 (DDU-DU DDU-DU)’ M/V", "BLACKPINK") > match(["DDU-DU DDU-DU"], ["BLACKPINK"], "BLACKPINK DDU-DU DDU-DU Lyrics", "Fan"));
  const k = [["Titik Nadir (feat. Monita Tahalea)"], ["Kahitna"]]; // the label's music video before the artist's lyric video
  assert.ok(match(...k, "Kahitna Feat. Monita Tahalea - Titik Nadir (Official Music Video)", "Musica Studios") > match(...k, "KAHITNA - Titik Nadir (Official Lyric Video)", "Kahitna"));
  assert.equal(match(["Hype Boy"], ["NewJeans"], "NewJeans - Ditto (Hype Boy Remix)", "NewJeans"), 0);
  assert.ok(match(["Tom & Jerry"], ["A"], "A - Tom & Jerry (Lyrics)", "A") > 0);
  assert.equal(match(["Teh Hijau"], ["Tulus"], "BTS (방탄소년단) 'Dynamite' Official MV", "HYBE LABELS"), 0); // another song
  assert.equal(match(["Hello"], ["Adele"], "Lionel Richie - Hello (Official Video)", "LionelRichieVEVO"), 0); // same name, another artist
  assert.deepEqual([seconds("PT3M41S"), seconds("PT1H"), seconds("P1D")], [221, 3600, 0]);
  const asked = []; let down = false;
  const vid = (n) => `video${String(n).padStart(6, "0")}`;
  const fetchImpl = async (url) => {
    asked.push(url);
    if (down) return { ok: false, status: 500 };
    const u = new URL(url), j = (b) => ({ ok: true, json: async () => b });
    if (u.hostname.startsWith("rss.")) return j({ feed: { results: Array.from({ length: 9 }, (_, i) => ({ id: `${i}`, artistName: `Artist ${i}`, name: `Song ${i} (feat. X)`, genres: [{ name: "Pop" }] })) } });
    if (u.pathname.endsWith("/search")) { const n = /Song (\d)/.exec(u.searchParams.get("q"))[1]; return j({ items: [{ id: { videoId: vid(99) }, snippet: { title: "Something else" } }, { id: { videoId: vid(98) }, snippet: { title: `Song ${n} MV`, channelTitle: "Somebody" } }, { id: { videoId: vid(97) }, snippet: { title: `Artist ${n} - Song ${n} (Cover)` } }, { id: { videoId: vid(n) }, snippet: { title: `Artist ${n} - Song ${n} [MV]` } }] }); }
    return j({ items: u.searchParams.get("id").split(",").map((id, i) => ({ id, snippet: { title: `Artist ${+id.slice(5)} - Song ${+id.slice(5)} [MV]`, channelTitle: "Label" }, status: { embeddable: i !== 0 }, contentDetails: { duration: "PT3M20S", ...(i === 1 ? { regionRestriction: { blocked: ["ID"] } } : {}) } })) });
  };
  const page = `<script type="application/json" id="serialized-server-data">${JSON.stringify({ data: [{ data: { sections: [{ items: [{ title: "Header" }] }, { items: [{ title: "Song 2", artistName: "Artist 2", contentDescriptor: { identifiers: { storeAdamID: "2" } } }] }] } }] })}</script>`;
  assert.deepEqual(playlistSongs(page), [{ id: "2", name: "Song 2", artistName: "Artist 2" }]);
  assert.throws(() => playlistSongs("<html></html>"), /no songs/); // a changed page keeps yesterday's songs
  const first = await fetchMusic(["id"], {}, { key: "K", fetchImpl, now: 1000 });
  assert.equal(first.songs.id.length, 7); // one may not be embedded, one is blocked here
  assert.deepEqual([first.songs.id[0].title, first.songs.id[0].url, first.songs.id[0].duration, first.songs.id[0].source], ["Artist 2 – Song 2 (feat. X)", `https://www.youtube.com/watch?v=${vid(2)}`, 200, "YouTube · Label"]);
  const searches = () => asked.filter((u) => u.includes("/search")).length, before = searches();
  await fetchMusic(["id"], first, { key: "K", fetchImpl, now: 2000 });
  assert.equal(searches(), before); // remembered
  let paid = 0; // a request that fails half-way: what was searched is kept, the day isn't done
  const half = await fetchMusic(["id"], { at: 5 }, { key: "K", now: 3000, fetchImpl: async (u) => (u.includes("/search") && ++paid > 3 ? { ok: false, status: 403 } : fetchImpl(u)) });
  assert.deepEqual([Object.keys(half.found).length, half.at, half.error], [3, 5, "HTTP 403 from www.googleapis.com"]);

  const dir = mkdtempSync(join(tmpdir(), "c000-")); let t = at("2026-12-10T08:10:00Z"); // 16:10 WITA: what ran before the block has ended
  try {
    const ch = createChannel000({ dataDir: dir, token: "t", now: () => t, youtubeKey: "K", fetchImpl });
    const put = async (body) => { let code; const req = Object.assign((await import("node:stream")).Readable.from([Buffer.from(JSON.stringify(body))]), { headers: {}, socket: {} }); let out = ""; await ch.admin(req, { writeHead: (c) => { code = c; }, end: (b) => { out = b; } }, "", "PUT", {}, "http://x"); return [code, JSON.parse(out)]; };
    const [code] = await put({ name: "ONCE", tz_offset_min: 480, programs: library, auto: { on: true, blocks: [block("hits", "Daily Hits", "16:00", "18:00", [], { chart: "id", whole: true, max: 2 })] } });
    assert.equal(code, 200);
    let got = false;
    for (let i = 0; !got && i < 200; i++) { got = await ch.refreshMusic(true); if (!got) await new Promise((r) => setTimeout(r, 5)); }
    assert.ok(got); assert.equal(ch.config.auto.blocks[0].whole, false);
    const read = async () => { let out; await ch.handle({ headers: {}, url: "/api/public/channel000" }, { writeHead() {}, end: (b) => { out = JSON.parse(b); } }, "/api/public/channel000", "GET", {}, "http://x"); return out; };
    const now = (await read()).now;
    assert.match(now.url, /youtube\.com/); assert.equal(now.block, "Daily Hits"); assert.equal(now.source, "YouTube · Label");
    down = true; t += 1000;
    assert.equal(await ch.refreshMusic(true), false);
    assert.equal((await read()).now.url, now.url);
  } finally { rmSync(dir, { recursive: true, force: true }); }
});

test("the stream for any player: playlist, song titles and only its own files", () => {
  assert.match(playlist("https://x.test", "ONCE, TV", "https://x.test/logo"), /^#EXTM3U url-tvg="https:\/\/x\.test\/api\/public\/channel000\/epg\.xml"\n#EXTINF:-1 tvg-id="once\.000".*,ONCE  TV\nhttps:\/\/x\.test\/api\/public\/channel000\/live\.m3u8\n$/);
  const tracks = [{ title: "A", duration: 60 }, { title: "B", duration: 30 }];
  assert.deepEqual([0, 59_000, 61_000, 91_000].map((ms) => trackAt(tracks, ms).title), ["A", "A", "B", "A"]);
  assert.equal(line("a\nb  c", 3), "a…"); assert.equal(line("", 9), " ");
  assert.deepEqual([480, 420, 0, -330].map(posixZone), ["ONCE-08:00", "ONCE-07:00", "ONCE-00:00", "ONCE+05:30"]);
  const dir = mkdtempSync(join(tmpdir(), "c000-")), s = createStream({ dataDir: dir, what: () => ({ title: "x" }) });
  try {
  assert.equal(s.ready, false); assert.equal(s.running, false); assert.equal(s.start(), false);
  mkdirSync(join(dir, "stream", "live"), { recursive: true });
  writeFileSync(join(dir, "stream", "live", "live.m3u8"), "#EXTM3U\n#EXTINF:6,\ns7.ts\n"); writeFileSync(join(dir, "stream", "music.m4a"), "secret");
  assert.equal(s.file("live.m3u8").body, "#EXTM3U\n#EXTINF:6,\nlive/s7.ts\n");
  for (const bad of ["../music.m4a", "music.m4a", "s1.ts/../../music.m4a", "s99.ts"]) assert.equal(s.file(bad), null);
  } finally { rmSync(dir, { recursive: true, force: true }); }
});

test("the playlist door opens only for the folder of a programme, also when its address has no path", async () => {
  const dir = mkdtempSync(join(tmpdir(), "c000-"));
  try {
    writeFileSync(join(dir, "channel000.json"), JSON.stringify({ ...base, programs: [
      { id: "a", title: "A", url: "https://films.invalid", duration: 60 }, { id: "b", title: "B", url: "https://tv.invalid/one/live.m3u8", duration: 60 }], daily: [], slots: [], filler: [] }));
    const ch = createChannel000({ dataDir: dir, token: "t", fetchImpl: async () => { throw new Error("no network"); } });
    const code = async (fn) => { let c = 0; await fn({ writeHead(n) { c = n; }, end() {} }); return c; };
    const ask = (u) => code((res) => ch.handle({ headers: {}, url: "/api/public/channel000/hls?u=" + encodeURIComponent(u) }, res, "/api/public/channel000/hls", "GET", {}, "http://x"));
    const [other, up, near, own, part] = await Promise.all(["https://elsewhere.invalid/x.m3u8", "https://tv.invalid/one/../two/x.m3u8", "https://films.invalid.evil.invalid/x.m3u8", "https://films.invalid/x.m3u8", "https://tv.invalid/one/720.m3u8"].map(ask));
    assert.deepEqual([other, up, near, own, part], [403, 403, 403, 502, 502]); // 502: let through, but the host does not answer
  } finally { rmSync(dir, { recursive: true, force: true }); }
});

test("running order: every video to its end, the next one waits, and what is left is a promo of what follows", () => {
  const cfg = autoCfg(), from = at("2026-12-10T00:00:00Z"), g = paced(cfg, from, 96, 100000);
  assert.ok(g.length > 300);
  for (const [i, r] of g.entries()) {
    if (i) assert.equal(r.start, g[i - 1].end);
    assert.ok(r.program);
    if (!r.program.live && !r.program.promo && i && i < g.length - 1) assert.equal(r.end - r.start, r.program.duration * 1000, r.program.title);
    if (r.program.promo && i && i < g.length - 1) { assert.ok(r.end - r.start <= 45 * 60_000); assert.match(r.program.title, /^(Segera|Lanjut): /); assert.ok(!g[i + 1].program.promo); }
  }
  for (const day of [0, 1, 2]) { // no block starts more than a few minutes late
    const hits = g.find((r) => r.block?.id === "hits" && r.start >= from + day * 864e5), due = at("2026-12-10T08:00:00Z") + day * 864e5;
    assert.ok(hits.start >= due && hits.start <= due + 6 * 60_000, new Date(hits.start).toISOString());
  }
  const mid = g[50]; // the same whenever it is asked, also from a new server
  assert.equal(playing(autoCfg(), mid.start + 1000).start, mid.start);
  assert.equal(grouped(g).some((r) => /^(Segera|Lanjut)/.test(r.title)), false); // people's guide lists programmes only
});

test("a break between the parts of an episode, and the guide still shows one episode", () => {
  const ep = cat("ep", "Bincang", 0, { parts: [600, 700, 500].map((duration, i) => ({ url: `https://cdn.example/ep${i}.mp4`, duration })) });
  const cfg = sanitizeChannel({ name: "ONCE", tz_offset_min: 480, programs: [...library, ep], auto: { on: true, blocks: [block("talk", "Bincang", "19:00", "19:30", ["Bincang"], { whole: true, open: true, max: 1 })] } }).cfg;
  const g = paced(cfg, at("2026-12-10T10:00:00Z"), 4, 1000), i = g.findIndex((r) => r.program.id === "ep"), five = g.slice(i, i + 5);
  assert.deepEqual(five.map((r) => Math.round((r.end - r.start) / 1000)), [600, 52, 700, 52, 500]);
  assert.deepEqual(five.map((r) => r.program.part), [undefined, [2, 3], undefined, [3, 3], undefined]); assert.equal(five[1].program.title, "Lanjut: EP");
  const row = grouped(g).filter((r) => r.title === "EP"); assert.equal(row.length, 1); assert.ok(row[0].end - row[0].start >= 1904_000);
});
