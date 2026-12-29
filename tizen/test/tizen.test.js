const test = require('node:test');
const assert = require('node:assert');
const fs = require('fs');
const path = require('path');
const vm = require('vm');

const SRC = fs.readFileSync(path.join(__dirname, '../app/tizen.js'), 'utf8');

/** A Samsung TV as far as tizen.js can tell: AVPlay that records its calls, a remote, and time that only moves when told. */
function tv(opt = {}) {
  const calls = [], timers = [], state = { now: 1000, listener: null, prepared: null, keys: null, exited: false };
  const av = {};
  for (const n of ['open', 'close', 'play', 'pause', 'stop', 'setStreamingProperty', 'setDisplayRect', 'setDisplayMethod']) {
    av[n] = (...a) => { calls.push([n, ...a]); if (opt.throws === n) throw new Error('InvalidStateError'); };
  }
  av.setListener = l => { state.listener = l; };
  av.prepareAsync = (ok, bad) => { state.prepared = { ok, bad }; };
  const classes = new Set();
  const element = () => ({ style: {}, parentNode: null });
  const box = { children: [], appendChild(c) { c.parentNode = box; box.children.push(c); }, removeChild(c) { c.parentNode = null; box.children = box.children.filter(x => x !== c); } };
  const video = { paused: true };
  const win = {
    webapis: opt.noAvplay ? {} : { avplay: av },
    tizen: { tvinputdevice: { registerKeyBatch: k => { state.keys = k; } }, application: { getCurrentApplication: () => ({ exit: () => { state.exited = true; } }) } }
  };
  const sandbox = {
    window: win,
    document: { createElement: element, getElementById: () => video, documentElement: { appendChild() { }, classList: { add: c => classes.add(c), remove: c => classes.delete(c) } } },
    Date: { now: () => state.now }, setInterval: f => { timers.push(f); return timers.length; }, clearInterval: i => { if (i) timers[i - 1] = null; }, setTimeout: f => f()
  };
  vm.runInNewContext(SRC, sandbox);
  const got = [];
  return { TV: win.TahoeTV, calls, state, box, video, classes, got, tick: ms => { state.now += ms; timers.forEach(f => f && f()); }, events: { up: () => got.push('up'), fail: () => got.push('fail'), end: () => got.push('end') } };
}

test('the remote: keys are registered and come out as the codes the app knows', () => {
  const t = tv();
  for (const k of ['0', '9', 'ChannelUp', 'MediaPlayPause', 'ColorF3Blue']) assert.ok(t.state.keys.includes(k), k);
  assert.deepStrictEqual([10009, 427, 428, 13, 38].map(t.TV.key), [461, 33, 34, 13, 38]);
  assert.strictEqual(t.TV.key(10252), 415); // paused: play
  t.video.paused = false;
  assert.strictEqual(t.TV.key(10252), 19);
  t.TV.exit();
  assert.strictEqual(t.state.exited, true);
});

test('live streams go to AVPlay, files and TVs without it to the page', () => {
  assert.strictEqual(tv().TV.plays('https://x.example/live.m3u8?a=1'), true);
  assert.strictEqual(tv().TV.plays('https://x.example/film.mp4?a=1'), false);
  assert.strictEqual(tv({ noAvplay: true }).TV.plays('https://x.example/live.m3u8'), false);
});

test('a channel opens with the User-Agent its playlist asks for, set before it is prepared', () => {
  const t = tv();
  t.TV.open('https://x.example/live.m3u8', 'agent-1', t.box, t.events);
  const names = t.calls.map(c => c[0]);
  assert.deepStrictEqual(t.calls.find(c => c[0] === 'setStreamingProperty'), ['setStreamingProperty', 'USER_AGENT', 'agent-1']);
  assert.ok(names.indexOf('open') < names.indexOf('setStreamingProperty'));
  assert.ok(!names.includes('play'));
  t.state.prepared.ok();
  assert.strictEqual(t.calls.at(-1)[0], 'play');
  assert.ok(t.classes.has('avplay') && t.box.children.length === 1);
  t.state.listener.oncurrentplaytime(100); t.state.listener.oncurrentplaytime(600);
  assert.deepStrictEqual(t.got, ['up']);
  t.TV.close();
  assert.ok(!t.classes.has('avplay') && t.box.children.length === 0 && !t.TV.playing());
});

test('a picture that stands still for 20 s has failed, a paused one has not', () => {
  const t = tv();
  t.TV.open('https://x.example/live.m3u8', null, t.box, t.events);
  t.state.prepared.ok(); t.state.listener.oncurrentplaytime(100);
  t.TV.pause(true); t.tick(60000);
  assert.deepStrictEqual(t.got, ['up']);
  t.TV.pause(false); t.tick(21000);
  assert.deepStrictEqual(t.got, ['up', 'fail']);
});

test('an error is told once, and a channel left behind says nothing any more', () => {
  const t = tv();
  t.TV.open('https://x.example/a.m3u8', null, t.box, t.events);
  const old = t.state.listener, late = t.state.prepared;
  t.TV.open('https://x.example/b.m3u8', null, t.box, t.events);
  old.onerror('x'); late.bad(); old.oncurrentplaytime(5);
  assert.deepStrictEqual(t.got, []);
  t.state.listener.onerror('x'); t.state.listener.onerror('x');
  assert.deepStrictEqual(t.got, ['fail']);
  const u = tv({ throws: 'open' });
  u.TV.open('https://x.example/a.m3u8', null, u.box, u.events);
  assert.deepStrictEqual(u.got, ['fail']);
});

test('a feed that wants a User-Agent comes before the official player on Samsung, after it on LG', () => {
  const src = fs.readFileSync(path.join(__dirname, '../../webos/app/js/lib.js'), 'utf8');
  const first = TahoeTV => {
    const m = { exports: {} };
    vm.runInNewContext(src, { module: m, TahoeTV });
    const L = m.exports, e = L.arrange(L.parseM3u('#EXTM3U\n#EXTINF:-1,GTV\n#EXTVLCOPT:http-referrer=https://r.example/\n#EXTVLCOPT:http-user-agent=agent-1\nhttps://a.example/gtv.m3u8'))[0];
    return { official: L.isOfficial(e.streams[0]), agent: e.agents && e.agents['https://a.example/gtv.m3u8'] };
  };
  assert.deepStrictEqual(first(undefined), { official: true, agent: undefined });
  assert.deepStrictEqual(first({ title: 'Samsung' }), { official: false, agent: 'agent-1' });
});

test('config.xml: a well-formed package id and the privileges tizen.js needs', () => {
  const x = fs.readFileSync(path.join(__dirname, '../app/config.xml'), 'utf8');
  assert.match(x, /package="[A-Za-z0-9]{10}"/);
  assert.match(x, /id="([A-Za-z0-9]{10})\.ONCE" package="\1"/);
  for (const p of ['privilege/internet', 'privilege/tv.inputdevice', 'privilege/productinfo']) assert.ok(x.includes(p), p);
  assert.ok(!/=>|`|\b(let|const|class|async|await)\b/.test(SRC.replace(/\/\*[\s\S]*?\*\/|\/\/[^\n]*|'(?:\\.|[^'\\\n])*'/g, "''")), 'tizen.js stays ES5');
});
