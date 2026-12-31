const test = require('node:test');
const assert = require('node:assert');
const L = require('../app/js/lib.js');

const m3u = `#EXTM3U
#EXTINF:-1 tvg-logo="https://x/logo.png" group-title="General",Trans 7 TV (720p)
#EXTVLCOPT:http-referrer=https://ref.example/
https://a.example/trans7.m3u8
#EXTINF:-1 group-title="General",Trans7
https://b.example/trans7.m3u8
#EXTINF:-1 group-title="Movies",AMC Europe
https://c.example/amc.m3u8
#EXTINF:-1 group-title="Film",The.Raid.2.2014.1080p.BluRay.x264
https://pixeldrain.com/api/file/abc
#EXTINF:-1 group-title="Series",Drama X S01E02
https://d.example/2.mp4
#EXTINF:-1 group-title="Series",Drama X S01E01
https://d.example/1.mp4
#KODIPROP:inputstream.adaptive.license_key=abc:def
#EXTINF:-1,Locked TV
https://e.example/locked.mpd
`;

test('parses options and headers', () => {
  const c = L.parseM3u(m3u);
  assert.strictEqual(c.length, 7);
  assert.strictEqual(c[0].referer, 'https://ref.example/');
  assert.strictEqual(c[1].referer, null);
  assert.strictEqual(c[6].drm, true);
});

test('live list merges feeds, keeps film files and DRM out', () => {
  const live = L.arrange(L.parseM3u(m3u));
  assert.deepStrictEqual(live.map(e => e.name), ['Trans7', 'AMC Europe']);
  assert.deepStrictEqual(live[0].streams, ['https://b.example/trans7.m3u8', L.officialPage('Trans7'), 'https://a.example/trans7.m3u8']); // a feed needing a Referer goes last
  assert.deepStrictEqual(live[0].logos, ['https://x/logo.png']);
});

test('a national channel has its own web player: after free feeds, before those a web app cannot open', () => {
  const list = L.parseM3u([
    '#EXTM3U',
    '#EXTINF:-1,RCTI (R+)', '#EXTVLCOPT:http-referrer=https://ref.example/', 'https://needs-referer.example/rcti.m3u8',
    '#EXTINF:-1,RCTI HD', 'https://free.example/rcti.m3u8',
    '#EXTINF:-1,Trans TV', '#KODIPROP:inputstream.adaptive.license_key=https://licence.example/', 'https://a.example/transtv.mpd',
    '#EXTINF:-1,Trans TV', 'https://live.cnnindonesia.com/x/transtv/chunklist.m3u8',
    '#EXTINF:-1,HBO', '#KODIPROP:inputstream.adaptive.license_key=https://licence.example/', 'https://a.example/hbo.mpd'
  ].join('\n'));
  const live = L.arrange(list), by = n => live.filter(e => e.name === n)[0];
  assert.deepStrictEqual(by('RCTI').streams, ['https://free.example/rcti.m3u8', L.officialPage('RCTI'), 'https://needs-referer.example/rcti.m3u8']);
  assert.deepStrictEqual(by('Trans TV').streams, [L.officialPage('Trans TV'), 'https://live.cnnindonesia.com/x/transtv/chunklist.m3u8']); // locked feeds stay out
  assert.strictEqual(by('HBO'), undefined);
  assert.strictEqual(L.isOfficial(by('RCTI').streams[1]), true);
  assert.strictEqual(L.isOfficial('https://m.rctiplus.com/'), false);
  assert.strictEqual(L.officialPage('SCTV'), null);
  assert.deepStrictEqual(L.officialFrame(L.officialPage('Trans7')).src, L.officialPage('Trans7'));
  assert.strictEqual(L.officialFrame(L.officialPage('GTV')).src, 'https://www.rctiplus.com/tv/gtv');
  const none = L.arrange(list.concat(L.officialChannels()));
  assert.deepStrictEqual(none.filter(e => e.name === 'MNCTV').map(e => [e.cat, e.streams]), [['national', [L.officialPage('MNCTV')]]]); // in no list: still there
  assert.strictEqual(none.filter(e => e.name === 'RCTI')[0].streams.length, 3); // listed already: once
});

test('films and series are grouped like on Android', () => {
  const lib = L.library(L.parseM3u(m3u));
  assert.deepStrictEqual(lib.map(t => [t.title, t.series, t.items.length]), [['Drama X', true, 2], ['The Raid 2', false, 1]]);
  assert.strictEqual(lib[1].year, 2014);
  assert.strictEqual(lib[0].items[0].episode, 1);
  assert.strictEqual(L.isLibrary({ name: 'x', url: 'https://notpixeldrain.com/a', group: null }), false);
});

test('OTT JSON with base64 fields', () => {
  const b = s => Buffer.from(s).toString('base64');
  const c = L.parseM3u(JSON.stringify({ categories: { 1: { name: b('Berita') } }, channels: [{ name: b('Kompas TV'), url: b('https://k.example/a.m3u8'), category: '1' }] }));
  assert.deepStrictEqual([c[0].name, c[0].group, c[0].url], ['Kompas TV', 'Berita', 'https://k.example/a.m3u8']);
});

test('free filter and title matching', () => {
  assert.strictEqual(L.isFree({ name: 'HBO', url: 'https://x/a.m3u8' }), false);
  assert.strictEqual(L.isFree({ name: 'TVRI', url: 'https://x/a.m3u8' }), true);
  assert.strictEqual(L.titleMatches('Agak Laen', 'Agak Laen'), true);
  assert.strictEqual(L.titleMatches('13 Bomb Di Jakarta', '13 Bombs'), false);
});

test('liveSeek lines a live stream up at the chosen latency and corrects only real drift', () => {
  // 60 s window ending at 1000: Standard (20 s) lines up at 980
  assert.strictEqual(L.liveSeek(940, 1000, 999, L.LATENCY.standard, true), 980);
  assert.strictEqual(L.liveSeek(940, 1000, 981, L.LATENCY.standard, true), null); // already there
  // a 9 s window (Trans TV) plays as far back as it can: 4 s from the window start
  assert.strictEqual(L.liveSeek(991, 1000, 999, L.LATENCY.stable, true), 995);
  // later: small drift stays, drift past the slack (max(10, target/2)) comes back
  assert.strictEqual(L.liveSeek(900, 1000, 975, L.LATENCY.standard, false), null);
  assert.strictEqual(L.liveSeek(900, 1000, 960, L.LATENCY.standard, false), 980);
  assert.strictEqual(L.liveSeek(900, 1000, 940, L.LATENCY.stable, false), 965);
  // no window: leave it
  assert.strictEqual(L.liveSeek(0, 0, 5, 20, true), null);
});

test('feedFrozen: a buffered end that stops growing is caught before playback reaches it', () => {
  const st = { end: 0, since: 0 };
  assert.strictEqual(L.feedFrozen(st, 100, 80, 0), false);
  assert.strictEqual(L.feedFrozen(st, 110, 90, 5000), false, 'still growing');
  assert.strictEqual(L.feedFrozen(st, 110, 100, 10000), false, 'still for 5 s only');
  assert.strictEqual(L.feedFrozen(st, 110, 101, 17000), false, 'still 12 s, but 9 s of picture left');
  assert.strictEqual(L.feedFrozen(st, 110, 106, 18000), true);
  assert.strictEqual(L.feedFrozen(st, 0, 0, 19000), false, 'nothing buffered (just tuned)');
});

test('noteFreeze / startFeed: a feed that freezes twice in 10 minutes is set aside for 30', () => {
  const froze = {};
  assert.strictEqual(L.noteFreeze(froze, 'a', 0), false);
  assert.strictEqual(L.noteFreeze(froze, 'a', 11 * 60000), false, 'the first freeze is too old');
  assert.strictEqual(L.noteFreeze(froze, 'a', 12 * 60000), true);
  const s = ['a', 'b', 'c'];
  assert.strictEqual(L.startFeed(s, 'a', {}, 0), 0);
  assert.strictEqual(L.startFeed(s, 'a', { a: 0 }, 10 * 60000), 1);
  assert.strictEqual(L.startFeed(s, 'a', { a: 0 }, 31 * 60000), 0, 'back after half an hour');
  assert.strictEqual(L.startFeed(s, 'x', { a: 0 }, 0), 1);
  assert.strictEqual(L.startFeed(['a'], 'a', { a: 0 }, 0), 0, 'the only feed stays');
});

test('batch feeds: liveSeek lines up a batch lag inside the window; trimMap bounds stored maps', () => {
  assert.strictEqual(L.liveSeek(328, 1220, 1203, L.BATCH_LAG, true), 1220 - L.BATCH_LAG);
  assert.strictEqual(L.liveSeek(0, 200, 190, L.BATCH_LAG, true), 4, 'a short window: as far back as it goes');
  const m = { a: 1, b: 2, c: 3 };
  assert.deepEqual(Object.keys(L.trimMap(m, 2)), ['b', 'c']);
});

test('channel 000: the schedule follows the TV\'s own clock, songs play one by one and the guide shows the block', () => {
  const iso = (m) => new Date(Date.UTC(2026, 11, 19, 14, m)).toISOString();
  const snap = { server_time: iso(2), now: { title: 'Lagu 1', url: 'u1', source: 'YouTube · Label', start: iso(0), end: iso(4) }, next: [{ title: 'Lagu 2', url: 'u2', start: iso(4), end: iso(8) }],
    schedule: [{ title: 'Daily Hits', start: iso(0), end: iso(60), poster: '' }] };
  const here = 5000000; // a TV whose clock is years behind
  const rows = L.onceRows(snap, here);
  assert.strictEqual(L.onceAt(rows, here)[2], 'Lagu 1');
  assert.deepStrictEqual(rows.map((r) => r[6]), ['YouTube · Label', '']);
  assert.strictEqual((here - L.onceAt(rows, here)[0]) / 1000, 120);
  assert.strictEqual(L.onceAt(rows, here + 3 * 60000)[2], 'Lagu 2');
  assert.strictEqual(L.onceAt(rows, here + 7 * 60000), null);
  assert.deepStrictEqual(L.onceGuide(snap, here).map((r) => r[2]), ['Daily Hits']);
  assert.deepStrictEqual(L.onceRows(null, here), []);
});

test('a feed that keeps running dry is played further back, and no jump follows a stall', () => {
  const st = {}, late = {}, t = 1e12;
  assert.strictEqual(L.noteStall(st, late, 'a', t), false); assert.strictEqual(L.lateBy(late, 'a', t), 0);
  assert.strictEqual(L.noteStall(st, late, 'a', t + 60000), true); assert.strictEqual(L.lateBy(late, 'a', t + 60000), 10);
  for (let i = 2; i < 20; i++) L.noteStall(st, late, 'a', t + i * 60000);
  assert.strictEqual(L.lateBy(late, 'a', t + 20 * 60000), 30); assert.strictEqual(L.lateBy(late, 'a', t + 8 * 3600000), 0);
  assert.strictEqual(L.mayJump(st, 70, 20, t + 20 * 60000, 65), false); assert.strictEqual(L.mayJump(st, 111, 20, t + 20 * 60000, 5), true); assert.strictEqual(L.mayJump({}, 70, 20, t, 65), true); assert.strictEqual(L.mayJump({}, 33, 20, t, 14), false);
});

test('an old TV gets no official page its browser cannot run', () => {
  const vm = require('vm'), fs = require('fs'), path = require('path');
  const src = fs.readFileSync(path.join(__dirname, '../app/js/lib.js'), 'utf8');
  const names = v => {
    const m = { exports: {} };
    vm.runInNewContext(src, { module: m, navigator: { userAgent: 'Mozilla/5.0 (Web0S; Linux/SmartTV) Chrome/' + v + '.0.0.0 Safari/537.36' } });
    return Array.from(m.exports.officialChannels(), c => c.name).join();
  };
  assert.strictEqual(names(53), ''); // webOS 4
  assert.strictEqual(names(68), 'Trans TV,Trans7'); // webOS 5
  assert.strictEqual(names(79), 'Trans TV,Trans7'); // webOS 6
  assert.strictEqual(names(87), 'Trans TV,Trans7,RCTI,MNCTV,GTV,iNews'); // webOS 22
});

test("national stations on Dens.TV's servers are let in, nothing else from there", () => {
  const url = 'https://op-flashcon-digdayahd-1.dens.tv/h/h40/index.m3u8', ok = (name, o) => L.isNationalDens(Object.assign({ name, url }, o));
  assert.strictEqual(ok('TV One (dens)'), true);
  assert.strictEqual(ok('TVRI NASIONAL (dens)'), true);
  assert.strictEqual(ok('Love Nature V+'), false);
  assert.strictEqual(ok('tvOne', { drm: true }), false);
  assert.strictEqual(ok('tvOne', { url: 'https://dens.tv.example/h/h40/index.m3u8' }), false);
  const trans = L.arrange([{ name: 'Trans7 (trial)', url: 'https://dsgtq5sngxkde.cloudfront.net/trans7/index.m3u8' }]);
  assert.match(trans[0].streams[0], /20\.detik\.com/); // the 160x90 picture waits behind the official player
  assert.strictEqual(trans[0].streams.length, 2);
  const live = L.arrange([{ name: 'Garuda TV (Flashcon)', url: 'https://op-flashcon-digdayahd-1.dens.tv/h/h10/01.m3u8' }, { name: 'rtv (dens)', url: 'https://op-flashcon-digdayahd-1.dens.tv/h/h10/index.m3u8' }]);
  assert.deepStrictEqual(live.map(e => e.name.toLowerCase()), ['rtv']); // the "Garuda TV" one shows RTV
});
