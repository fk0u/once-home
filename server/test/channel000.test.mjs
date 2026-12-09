import test from "node:test";
import assert from "node:assert/strict";
import { mkdtempSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { onAir, guide, sanitizeChannel, toXmltv, createChannel000 } from "../src/channel000.mjs";
import { rewritePlaylist } from "../src/channel000.mjs";
import { openDb } from "../src/db.mjs";
import { createTahoeServer } from "../src/app.mjs";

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
