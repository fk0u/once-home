// website/public/channel/music.html on a slow line: a made-up YouTube player with a buffer, and a clock of our own.
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import vm from "node:vm";

const PAGE = process.env.MUSIC_PAGE || new URL("../../website/public/channel/music.html", import.meta.url);
const T0 = Date.parse("2026-12-20T09:00:00Z");
const vid = (n) => "https://www.youtube.com/watch?v=" + String(n).padStart(11, "v");

/** Runs the page for [secs]; rate(t) = seconds of video loaded per second at full size. */
function run({ programs, secs, rate, startAt = 0, adSecs = 0, sounds, at = () => {} }) {
  const code = /<script>\n([\s\S]*?)<\/script>/.exec(readFileSync(PAGE, "utf8"))[1];
  let now = T0 + startAt * 1000, seq = 0, player;
  const timers = new Map(), els = {}, titles = [], store = {}, listeners = {};
  const set = (fn, ms, every) => (timers.set(++seq, { fn, at: now + Math.max(0, ms || 0), every }), seq);
  const el = (id) => (els[id] ||= { id, style: {}, clientWidth: 1920, clientHeight: 1080, attrs: {}, getAttribute(k) { return this.attrs[k]; }, set src(v) { this.attrs.src = v; }, getElementsByTagName: () => [el("frame")] });
  class FakeDate extends Date { constructor(...a) { a.length ? super(...a) : super(now); } static now() { return now; } }
  const log = { stalls: 0, stalled: 0, starts: [], seeks: 0 };
  class Player {
    constructor(_, o) { player = this; this.ev = o.events; this.st = -1; this.pos = this.buf = 0; this.dur = 0; this.ad = 0; set(() => this.ev.onReady(), 500); }
    to(s) { if (s !== this.st) { this.st = s; this.ev.onStateChange({ data: s }); } }
    loadVideoById({ videoId, startSeconds }) { this.id = videoId; this.dur = programs.find((p) => p.url.endsWith(videoId)).duration; this.pos = this.buf = startSeconds; this.ad = adSecs; this.fresh = true; this.want = true; log.starts.push([(now - T0) / 1000, videoId, startSeconds]); this.st = -1; this.to(3); }
    seekTo(s) { log.seeks++; this.pos = this.buf = s; this.fresh = true; this.to(3); }
    playVideo() { this.want = true; this.to(this.buf - this.pos > 1 ? 1 : 3); }
    pauseVideo() { this.want = false; this.to(2); }
    stopVideo() { this.want = false; this.id = null; this.to(5); }
    mute() {} unMute() {}
    getCurrentTime() { return this.pos; } getDuration() { return this.dur; } getPlayerState() { return this.st; }
    getVideoLoadedFraction() { return this.dur ? this.buf / this.dur : 0; }
    step(dt) {
      if (!this.id || this.st === 0) return;
      if (this.ad > 0) { this.ad -= dt; return; }
      const h = parseInt(el("frame").style.height, 10) || 1080, gain = h >= 1080 ? 1 : h >= 480 ? 3 : 5;
      this.buf = Math.min(this.dur, this.buf + rate((now - T0) / 1000) * gain * dt, this.pos + 60);
      if (this.st === 1) { this.pos = Math.min(this.buf, this.pos + dt); if (this.pos >= this.dur) return this.to(0); if (this.buf - this.pos < 0.05) { log.stalls++; this.to(3); } }
      else if (this.st === 3 && this.want && (this.buf - this.pos >= 2 || this.buf >= this.dur)) { this.fresh = false; this.to(1); }
      if (this.st === 3 || (this.st === 2 && !this.user)) log.stalled += dt;
    }
  }
  const doc = { getElementById: el, createElement: () => ({}), body: { appendChild() { set(() => ctx.onYouTubeIframeAPIReady(), 100); } }, addEventListener() {}, set title(v) { titles.push(v); } };
  const ctx = {
    document: doc, location: { search: "", origin: "https://x" }, console: { warn() {} }, Date: FakeDate, JSON, Math, YT: { Player },
    setTimeout: (f, ms) => set(f, ms), clearTimeout: (i) => timers.delete(i), clearInterval: (i) => timers.delete(i), setInterval: (f, ms) => set(f, ms, ms),
    localStorage: { getItem: (k) => store[k] ?? null, setItem: (k, v) => { store[k] = v; } },
    addEventListener: (k, f) => { listeners[k] = f; },
    XMLHttpRequest: class { open() {} send() { set(() => { const i = programs.findIndex((p) => Date.parse(p.start) <= now && now < Date.parse(p.end)); this.status = 200; this.responseText = JSON.stringify({ server_time: new Date(now).toISOString(), now: programs[i] || null, next: programs.slice(i + 1, i + 3) }); this.onloadend(); }, 200); } },
  };
  const said = [];
  if (sounds) ctx.Audio = class { constructor(src) { this.src = src; this.paused = true; } pause() { this.paused = true; } play() { this.paused = false; if (this.loop) return; said.push(this.src); set(() => (sounds.test(this.src) ? this.onended : this.onerror)?.(), 1500); } };
  ctx.window = ctx; ctx.parent = ctx; vm.createContext(ctx); vm.runInContext(code, ctx);
  for (const end = now + secs * 1000; now < end;) {
    now += 250;
    for (const [i, t] of [...timers]) if (t.at <= now && timers.has(i)) { if (t.every) t.at = now + t.every; else timers.delete(i); t.fn(); }
    player?.step(0.25); at((now - T0) / 1000, { player, els, send: (d) => listeners.message({ data: d }) });
  }
  return { ...log, said, titles, player, title: els.title?.textContent, frame: els.frame?.style };
}

const songs = (n, secs, from = 0) => Array.from({ length: n }, (_, i) => ({ title: "Song " + i, url: vid(i), duration: secs, start: new Date(T0 + (from + i * secs) * 1000).toISOString(), end: new Date(T0 + (from + (i + 1) * secs) * 1000).toISOString() }));

test("a good line: every song starts on time, nothing jumps", () => {
  const r = run({ programs: songs(4, 200), secs: 790, rate: () => 4 });
  assert.equal(r.stalls, 0); assert.equal(r.seeks, 0); assert.equal(r.starts.length, 4);
  for (const [i, s] of r.starts.slice(1).entries()) { assert.ok(s[0] - (i + 1) * 200 < 5, "late by " + (s[0] - (i + 1) * 200)); assert.ok(s[2] < 3); }
});

test("tuning in halfway joins at the programme's second", () => {
  const r = run({ programs: songs(2, 600), secs: 60, startAt: 300, rate: () => 4 });
  assert.ok(Math.abs(r.starts[0][2] - 300) < 3);
});

test("a slow line: it falls behind instead of jumping, and the picture gets lighter", () => {
  const r = run({ programs: songs(6, 240), secs: 1400, rate: (t) => (t % 60 < 35 ? 1.1 : 0.2) });
  assert.equal(r.seeks, 0);
  assert.ok(r.stalls <= 4, "stalls " + r.stalls); assert.match(r.frame.height, /^(480|360)px$/);
});

test("a screen that is late plays its song to the end, then the next from its beginning", () => {
  const r = run({ programs: songs(3, 200), secs: 520, rate: () => 4, adSecs: 30 });
  assert.equal(r.seeks, 0);
  const [, second] = r.starts; assert.ok(second[0] >= 228 && second[0] < 240, "second at " + second[0]); assert.equal(second[2], 0);
});

test("a video longer than its slot by a moment still plays to its end; then the promo, then the next from its beginning", () => {
  const p = songs(1, 200), promo = { title: "Segera: Song 1", promo: true, url: "https://www.youtube.com/watch?once=promo", start: p[0].end, end: new Date(T0 + 230e3).toISOString(), duration: 30 };
  const rest = songs(1, 200, 230)[0]; p[0].duration = 203; rest.url = vid(1); rest.title = "Song 1";
  const seen = [];
  const r = run({ programs: [p[0], promo, rest], secs: 300, rate: () => 4, at: (t, { player, els }) => { if ([201, 206, 240].includes(t)) seen.push([player?.st, els.card?.className || "", els.title.textContent]); } });
  assert.equal(seen[0][0], 1); // still on its own last seconds
  assert.deepEqual(seen[1].slice(1), ["show promo", "Song 1"]); assert.deepEqual(seen[2], [1, "", "Song 1"]);
  const last = r.starts.at(-1); assert.equal(last[1], rest.url.slice(-11)); assert.equal(last[2], 0); assert.ok(last[0] >= 230 && last[0] < 233);
});

test("more than 90 seconds late: back to the schedule at the next song", () => {
  const r = run({ programs: songs(3, 200), secs: 420, rate: (t) => (t > 50 && t < 198 ? 0 : 4) });
  assert.ok(r.starts.some((s) => Math.abs(s[0] - 200) < 3 && s[2] < 3), JSON.stringify(r.starts));
});

test("paused by the viewer: nothing starts by itself, play returns to what is on", () => {
  const did = {};
  const r = run({ programs: songs(3, 200), secs: 330, rate: () => 4, at: (t, p) => {
    if (t >= 100 && !did.p) { did.p = 1; p.send("once:pause"); } if (t === 290) did.st = p.player.st; if (t >= 300 && !did.r) { did.r = 1; p.send("once:play"); }
  } });
  assert.equal(did.st, 2); assert.equal(r.starts.length, 2); assert.ok(Math.abs(r.starts[1][2] - 100) < 3); assert.equal(r.title, "Song 1");
});

test("a video YouTube will not show here: ONCE's own card fills its time, also with nothing scheduled after it", () => {
  const p = songs(1, 200), seen = {};
  run({ programs: p, secs: 120, rate: () => 4, at: (t, { player, els }) => {
    if (t === 5) player.ev.onError({ data: 150 });
    if (t === 60) { seen.card = els.card.className; seen.st = player.st; seen.html = els.promo.innerHTML; }
  } });
  assert.equal(seen.card, "show promo"); assert.equal(seen.st, 5); assert.match(seen.html, /ONCE/);
});

test("a gap with nothing on air after a programme: the ONCE card, no error", () => {
  const r = run({ programs: songs(1, 200), secs: 260, rate: () => 4, at: (t, p) => { if (t === 230) p.send("once:play"); } });
  assert.equal(r.starts.length, 1); assert.equal(r.title, "ONCE");
});

test("the bumper: the name, then a few seconds of the programme with nothing over the player, then the card, then the programme from its beginning", () => {
  const first = songs(1, 200)[0], promo = { title: "Segera: Hitam Putih", promo: true, url: "https://www.youtube.com/watch?once=promo", start: first.end, end: new Date(T0 + 230e3).toISOString(), duration: 30 };
  const show = { ...songs(1, 1800, 230)[0], title: "Hitam Putih", url: vid(7), poster: "https://i.ytimg.com/vi/x/hq.jpg" };
  const seen = {};
  const r = run({ programs: [first, promo, show], secs: 260, rate: () => 4, at: (t, { player, els }) => {
    if (t === 212) seen.name = [els.card.className, els.kicker.textContent, els.title.textContent, els.promo.innerHTML];
    if (t === 220) seen.clip = [els.card.className, player.st, player.id];
    if (t === 228.5) seen.end = [els.card.className, player.st, els.promo.innerHTML];
  } });
  assert.equal(seen.name[0], "show promo"); assert.equal(seen.name[1], "Sesaat lagi"); assert.equal(seen.name[2], "Hitam Putih");
  assert.match(seen.name[3], /Sesaat lagi Anda akan menyaksikan/); assert.match(seen.name[3], /Hitam Putih/);
  assert.deepEqual(seen.clip, ["", 1, vid(7).slice(-11)]); // YouTube's own player, not covered
  assert.equal(seen.end[0], "show promo"); assert.equal(seen.end[1], 5); assert.match(seen.end[2], /Selamat menyaksikan/);
  const clips = r.starts.filter((s) => s[0] > 210 && s[0] < 229);
  assert.equal(clips.length, 1); assert.ok(clips[0][2] > 60, "clip from " + clips[0][2]); // one load, then seeks within it
  const last = r.starts.at(-1); assert.equal(last[1], vid(7).slice(-11)); assert.equal(last[2], 0); assert.ok(last[0] >= 230 && last[0] < 233);
});

test("a bumper whose clip YouTube refuses: the card comes back, the filler does not take over, the programme starts on time", () => {
  const first = songs(1, 200)[0], promo = { title: "Segera: Film", promo: true, url: "https://www.youtube.com/watch?once=promo", start: first.end, end: new Date(T0 + 230e3).toISOString(), duration: 30 };
  const film = { ...songs(1, 1800, 230)[0], title: "Film", url: vid(6) };
  const seen = {};
  const r = run({ programs: [first, promo, film], secs: 250, rate: () => 4, at: (t, { player, els }) => {
    if (t === 216) player.ev.onError({ data: 150 });
    if (t === 218) seen.s = [els.card.className, player.st, els.title.textContent, /Sesaat lagi Anda akan menyaksikan/.test(els.promo.innerHTML)];
  } });
  assert.deepEqual(seen.s, ["show promo", 5, "Film", true]); // still the bumper, not the filler for a programme that cannot play
  const last = r.starts.at(-1); assert.equal(last[1], vid(6).slice(-11)); assert.equal(last[2], 0); assert.ok(last[0] >= 230 && last[0] < 233);
});

test("a bumper whose clip will not start: the card comes back, the programme still starts on time", () => {
  const first = songs(1, 200)[0], promo = { title: "Segera: Film", promo: true, url: "https://www.youtube.com/watch?once=promo", start: first.end, end: new Date(T0 + 230e3).toISOString(), duration: 30 };
  const film = { ...songs(1, 1800, 230)[0], title: "Film", url: vid(8) };
  const seen = {};
  const r = run({ programs: [first, promo, film], secs: 250, rate: (t) => (t > 205 && t < 229 ? 0 : 4), at: (t, { els }) => { if (t === 222) seen.card = els.card.className; } });
  assert.equal(seen.card, "show promo");
  const last = r.starts.at(-1); assert.equal(last[1], vid(8).slice(-11)); assert.equal(last[2], 0); assert.ok(last[0] >= 230 && last[0] < 233);
});

test("paused during the bumper's clip: the clip stops under the card instead of playing on with its sound", () => {
  const first = songs(1, 200)[0], promo = { title: "Segera: Film", promo: true, url: "https://www.youtube.com/watch?once=promo", start: first.end, end: new Date(T0 + 230e3).toISOString(), duration: 30 };
  const film = { ...songs(1, 1800, 230)[0], title: "Film", url: vid(9) };
  const seen = {};
  run({ programs: [first, promo, film], secs: 226, rate: () => 4, at: (t, p) => { if (t === 218) p.send("once:pause"); if (t === 225) seen.s = [p.player.st, p.els.card.className]; } });
  assert.deepEqual(seen.s, [5, "show promo"]);
});

test("the bumper's voice: one recording serves a whole series, and a name without one gets the general line", () => {
  const first = songs(1, 200)[0], promo = (t) => ({ title: "Segera: " + t, promo: true, url: "https://www.youtube.com/watch?once=promo", start: first.end, end: new Date(T0 + 230e3).toISOString(), duration: 30 });
  const voices = (title) => run({ programs: [first, promo(title), { ...songs(1, 1800, 230)[0], title, url: vid(7) }], secs: 226, rate: () => 4, sounds: /hitam-putih|upin-ipin|the-stranger|ads|umum/ }).said.filter((f) => /soon/.test(f)).map((f) => f.split("/").pop());
  assert.deepEqual(voices("Hitam Putih: Sheila Majid"), ["soon.mp3", "hitam-putih.mp3"]);
  assert.deepEqual(voices("Upin & Ipin"), ["soon.mp3", "upin-ipin.mp3"]);
  assert.deepEqual(voices("The Stranger (1946)"), ["soon.mp3", "the-stranger.mp3"]);
  assert.deepEqual(voices("Apollo 13 (1995)").slice(0, 2), ["soon.mp3", "apollo-13.mp3"]); // a number that is part of the name stays
  assert.deepEqual(voices("Judul Baru"), ["soon.mp3", "judul-baru.mp3", "umum.mp3"]);
});

test("before the test card at night (a relay): no \"you are about to watch\"", () => {
  const first = songs(1, 200)[0], promo = { title: "Segera: Istirahat Siaran", promo: true, url: "https://www.youtube.com/watch?once=promo", start: first.end, end: new Date(T0 + 230e3).toISOString(), duration: 30 };
  const seen = {};
  const r = run({ programs: [first, promo, { ...songs(1, 1800, 230)[0], title: "Istirahat Siaran", live: true }], secs: 226, rate: () => 4, sounds: /./, at: (t, { els }) => { if (t === 222) seen.html = els.promo.innerHTML; } });
  assert.doesNotMatch(seen.html, /Anda akan menyaksikan/); assert.match(seen.html, /Istirahat Siaran/); assert.ok(!r.said.some((f) => /soon/.test(f)), r.said.join());
});
