import test from "node:test";
import assert from "node:assert/strict";
import { createDiscover, forQuery, title, pickLyrics, parseQuotes } from "../src/discover.mjs";
import { openDb } from "../src/db.mjs";
import { createTahoeServer } from "../src/app.mjs";

const offer = (id, name, monetizationType, url, retailPrice = null) => ({ monetizationType, retailPrice, standardWebURL: url, package: { packageId: id, clearName: name } });
const node = (over = {}) => ({
  id: "tm1", objectType: "MOVIE",
  offers: [offer(2, "Apple TV Store", "RENT", "https://tv.apple.com/x", "IDR 25,000"), offer(2, "Apple TV Store", "RENT", "https://tv.apple.com/hd", "IDR 45,000"), offer(8, "Netflix", "FLATRATE", "https://www.netflix.com/title/1"), offer(8, "Netflix", "FLATRATE", "https://www.netflix.com/title/1"), offer(9, "Bad", "FREE", "javascript:alert(1)")],
  content: { title: "Satan's Slaves", originalTitle: "Pengabdi Setan", originalReleaseYear: 2017, runtime: 106, shortDescription: "A family.", posterUrl: "/poster/1/{profile}/x.{format}", backdrops: [], genres: [{ translation: "Horror" }], scoring: { imdbScore: 6.5 } },
  ...over,
});
const json = (body) => ({ ok: true, status: 200, json: async () => body, text: async () => body });
const titles = (...nodes) => json({ data: { popularTitles: { edges: nodes.map((n) => ({ node: n })) } } });
const ask = (d, what, params = {}, ip = "1.1.1.1") => d.handle(what, new URLSearchParams(params), ip);
const quiet = () => {};

test("a title keeps one offer per service and way of paying, cheapest first, https only", () => {
  const t = title(node());
  assert.deepEqual(t.offers.map((o) => [o.name, o.kind, o.price]), [["Netflix", "sub", ""], ["Apple TV Store", "rent", "IDR 25,000"]]);
  assert.equal(t.poster, "https://images.justwatch.com/poster/1/s332/x.jpg");
  assert.deepEqual([t.title, t.original, t.kind, t.year, t.backdrop], ["Satan's Slaves", "Pengabdi Setan", "movie", 2017, ""]);
  assert.equal(title({ content: null }), null);
});

test("many TVs asking for the same title cost one call, spelling and spaces aside", async () => {
  let calls = 0;
  const d = createDiscover({ log: quiet, fetchImpl: async () => { calls++; return titles(node()); } });
  const all = await Promise.all([ask(d, "watch", { q: "Pengabdi  Setan" }), ask(d, "watch", { q: "pengabdi setan" }), ask(d, "watch", { q: " pengabdi setan " })]);
  assert.equal(calls, 1);
  for (const [status, body] of all) { assert.equal(status, 200); assert.equal(body.items.length, 1); }
});

test("trending leaves out what can't be watched anywhere, a search doesn't", async () => {
  const d = createDiscover({ log: quiet, fetchImpl: async () => titles(node(), node({ id: "tm2", offers: [] })) });
  assert.equal((await ask(d, "watch"))[1].items.length, 1);
  assert.equal((await ask(d, "watch", { q: "x" }))[1].items.length, 2);
});

test("a search answers under the name typed, and what can be watched comes first", () => {
  const t = title(node()), none = { ...t, id: "tm9", title: "Setan Alas!", original: "", offers: [] };
  const other = { ...t, title: "Seven Years in Tibet", original: "" };
  const r = forQuery([other, none, t], "setan");
  assert.deepEqual(r.map((x) => [x.title, x.original]), [["Pengabdi Setan", "Satan's Slaves"], ["Setan Alas!", ""], ["Seven Years in Tibet", ""]]);
  assert.equal(forQuery([t], "satan's slaves")[0].title, "Satan's Slaves");
  assert.equal(forQuery([{ ...t, original: "ワンピース" }], "one piece")[0].title, "Satan's Slaves");
});

test("a country JustWatch doesn't cover is an empty answer and doesn't stop the others", async () => {
  const d = createDiscover({ log: quiet, fetchImpl: async (u, i) => JSON.parse(i.body).variables.country === "CN" ? json({ errors: [{ message: 'couldn\'t get locale with country code "CN" from locale map' }] }) : titles(node()) });
  const [status, body] = await ask(d, "watch", { country: "CN" });
  assert.deepEqual([status, body.supported, body.items], [200, false, []]);
  assert.equal((await ask(d, "watch", { country: "id" }))[1].items.length, 1);
});

test("when the source fails: the last answer for a day, then 503, and it is left alone for a minute", async () => {
  let t = 1_000_000_000, up = true, calls = 0;
  const d = createDiscover({ log: quiet, now: () => t, fetchImpl: async () => { calls++; if (!up) throw new Error("down"); return titles(node()); } });
  await ask(d, "watch"); up = false; t += 4 * 3600_000;
  assert.equal((await ask(d, "watch"))[0], 200); // stale
  assert.equal((await ask(d, "watch", { q: "new" }))[0], 503);
  assert.equal(calls, 2); // the second one didn't even try
  t += 25 * 3600_000;
  assert.equal((await ask(d, "watch"))[0], 503);
  assert.equal(calls, 3);
});

test("one address can't make us ask without end, answers already here stay free", async () => {
  let t = 1_000_000_000;
  const d = createDiscover({ log: quiet, now: () => t, fetchImpl: async () => titles(node()) });
  let last;
  for (let i = 0; i < 151; i++) { last = await ask(d, "watch", { q: "title " + i }); t += 1000; }
  assert.equal(last[0], 429);
  assert.equal((await ask(d, "watch", { q: "title 1" }))[0], 200);
  assert.equal((await ask(d, "watch", { q: "title 200" }, "2.2.2.2"))[0], 200);
});

test("Apple is asked at most 18 times a minute", async () => {
  let calls = 0;
  const d = createDiscover({ log: quiet, now: () => 1_000_000_000, fetchImpl: async () => { calls++; return json({ results: [{ trackId: 1, trackName: "Hati-Hati di Jalan", artistName: "Tulus", trackTimeMillis: 242000, artworkUrl100: "https://a/100x100bb.jpg", trackViewUrl: "https://music.apple.com/1" }] }); } });
  const first = await ask(d, "songs", { q: "tulus" });
  assert.deepEqual([first[1].items[0].seconds, first[1].items[0].cover], [242, "https://a/300x300bb.jpg"]);
  for (let i = 0; i < 30; i++) await ask(d, "songs", { q: "song " + i });
  assert.equal(calls, 18);
  assert.equal((await ask(d, "songs", { q: "a" }))[0], 400);
});

test("lyrics: this song by this artist, timed ones first, never another cut", () => {
  const row = (o) => ({ trackName: "Hati-Hati di Jalan", artistName: "Tulus", duration: 242, plainLyrics: "x", syncedLyrics: "", ...o });
  const song = { title: "Hati-Hati Di Jalan (Official Video)", artist: "TULUS", seconds: 242 };
  assert.equal(pickLyrics([row({}), row({ syncedLyrics: "[00:01.00] a", duration: 244 })], song).duration, 244);
  assert.equal(pickLyrics([row({ artistName: "SAFEHSE" })], song), null);
  assert.equal(pickLyrics([row({ duration: 300 })], song), null);
  assert.equal(pickLyrics([row({ artistName: "" })], song), null);
  assert.equal(pickLyrics({ message: "nope" }, song), null);
});

test("rates: read by request number, in our order, junk skipped", () => {
  const row = (n, price) => ["wrb.fr", "xh8wxf", JSON.stringify([[[[null, null, null, null, null, [price, 1.5, 0.1]]]]]), null, null, null, String(n)];
  const text = `)]}'\n\n120\n${JSON.stringify([row(5, 5189.2)])}\n90\n${JSON.stringify([row(1, 18421.4), row(9, 1), ["di", 3]])}\n[broken`;
  assert.deepEqual(parseQuotes(text).map((q) => [q.id, q.price]), [["USD/IDR", 18421.4], ["IHSG", 5189.2]]);
  assert.deepEqual(parseQuotes("<html>"), []);
});

test("the route: public, cacheable, and unknown names are 404", async () => {
  const db = openDb(":memory:");
  const srv = createTahoeServer({ db, sessionSecret: "x".repeat(32), secureCookies: false, discover: createDiscover({ log: quiet, fetchImpl: async () => titles(node()) }) });
  await new Promise((r) => srv.listen(0, "127.0.0.1", r));
  try {
    const base = `http://127.0.0.1:${srv.address().port}/api/public/discover/`;
    const r = await fetch(base + "watch?q=setan&country=ID&lang=id");
    assert.equal(r.status, 200);
    assert.match(r.headers.get("cache-control"), /max-age=3600/);
    assert.equal((await r.json()).items[0].offers[0].name, "Netflix");
    assert.equal((await fetch(base + "nothing")).status, 404);
  } finally { srv.closeAllConnections?.(); await new Promise((r) => srv.close(r)); db.close(); }
});
