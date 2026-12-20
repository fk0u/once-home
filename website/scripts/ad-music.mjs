// Writes the sound of ONCE TV's advertisements: our own music, computed here (no samples, no licences), under a voice.
// In a folder with <id>-vo.wav (16-bit mono, 44.1 kHz): node ad-music.mjs, then for each one
//   afconvert -f m4af -d aac -b 112000 <id>.wav website/public/channel/ads/<id>.m4a
import { readFileSync, writeFileSync } from "node:fs";
const R = 44100, BPM = 120, BEAT = 60 / BPM, hz = (m) => 440 * 2 ** ((m - 69) / 12);
let seed = 7; const rnd = () => ((seed = (Math.imul(seed, 1103515245) + 12345) & 0x7fffffff) / 0x3fffffff) - 1;
const song = (secs) => ({ l: new Float32Array(secs * R), r: new Float32Array(secs * R) });
function put(s, at, len, gain, pan, f) { const a = Math.round(at * R), n = Math.round(len * R); for (let i = 0; i < n && a + i < s.l.length; i++) { const v = f(i / R) * gain; s.l[a + i] += v * Math.sqrt(1 - pan); s.r[a + i] += v * Math.sqrt(pan); } }
const kick = (s, t, g = .9) => { let p = 0; put(s, t, .3, g, .5, (x) => { p += (48 + 130 * Math.exp(-x * 32)) / R; return Math.sin(2 * Math.PI * p) * Math.exp(-x * 11) + (x < .004 ? rnd() * .3 : 0); }); };
const clap = (s, t, g = .42) => { let b = 0; put(s, t, .22, g, .46, (x) => { const n = rnd(); b += (n - b) * .45; const e = x < .03 ? (Math.floor(x / .01) % 2 ? .35 : 1) : Math.exp(-(x - .03) * 22); return (n - b) * e; }); };
const hat = (s, t, g = .16, d = 60) => { let b = 0; put(s, t, .15, g, .62, (x) => { const n = rnd(); b += (n - b) * .7; return (n - b) * 2 * Math.exp(-x * d); }); };
const bass = (s, t, m, len, g = .5) => { const w = hz(m); let f = 0; put(s, t, len, g, .5, (x) => { const p = (x * w) % 1, saw = 2 * p - 1, c = .03 + .14 * Math.exp(-x * 9); f += (saw - f) * c; return (f * 1.3 + Math.sin(2 * Math.PI * w * x) * .7) * Math.min(1, x * 200) * Math.min(1, (len - x) * 60); }); };
const pluck = (s, t, m, g = .2, pan = .5, d = 7) => { const w = hz(m); put(s, t, .7, g, pan, (x) => (Math.sin(2 * Math.PI * w * x + 2.2 * Math.exp(-x * 14) * Math.sin(2 * Math.PI * w * 2 * x)) + .3 * Math.sin(2 * Math.PI * w * 2 * x) * Math.exp(-x * 9)) * Math.exp(-x * d) * Math.min(1, x * 400)); };
const marimba = (s, t, m, g = .3, pan = .5) => { const w = hz(m); put(s, t, .6, g, pan, (x) => (Math.sin(2 * Math.PI * w * x) + .5 * Math.sin(2 * Math.PI * w * 3.98 * x) * Math.exp(-x * 26)) * Math.exp(-x * 8) * Math.min(1, x * 500)); };
const chip = (s, t, m, len, g = .1, pan = .5) => { const w = hz(m); put(s, t, len, g, pan, (x) => (((x * w) % 1) < .28 ? 1 : -1) * Math.min(1, x * 300) * Math.exp(-x * 3) * Math.min(1, (len - x) * 80)); };
const stab = (s, t, ch, len, g = .075) => ch.forEach((m, k) => { const w = hz(m); let f = 0; put(s, t, len, g, k % 2 ? .28 : .72, (x) => { const v = (2 * ((x * w) % 1) - 1) + (2 * ((x * w * 1.006) % 1) - 1); f += (v - f) * (.06 + .3 * Math.exp(-x * 12)); return f * Math.min(1, x * 250) * Math.exp(-x * 4.5) * Math.min(1, (len - x) * 50); }); });
const C = { once: [[50, [62, 65, 69, 72]], [43, [59, 65, 67, 74]], [48, [60, 64, 67, 71]], [45, [60, 64, 67, 69]]], jasa: [[48, [60, 64, 67, 72]], [43, [59, 62, 67, 71]], [45, [60, 64, 69, 72]], [41, [60, 65, 69, 72]]],
  tipack: [[41, [60, 65, 69, 72]], [43, [59, 62, 67, 74]], [40, [59, 64, 67, 71]], [45, [60, 64, 69, 76]]], aorta: [[48, [60, 64, 67, 71]], [45, [60, 64, 67, 69]], [41, [60, 65, 69, 72]], [43, [62, 65, 67, 71]]] };
const HOOK = { once: [[0, 81], [.75, 79], [1.5, 76], [2, 74], [2.75, 76], [3.5, 79]], jasa: [[0, 76], [.5, 79], [1, 84], [2, 83], [2.5, 79], [3, 81]], tipack: [[0, 77], [.5, 81], [1, 84], [1.5, 81], [2, 83], [3, 79]], aorta: [[0, 79], [1, 76], [1.5, 79], [2.5, 84], [3.25, 83]] };
const fit = (m, ch) => { let b = m, d = 99; for (const c of ch) for (const o of [0, 12, 24]) if (Math.abs(c + o - m) < d) { d = Math.abs(c + o - m); b = c + o; } return b; };
function compose(kind, bars) {
  const s = song(bars * 4 * BEAT);
  for (let b = 0; b < bars; b++) {
    const t0 = b * 4 * BEAT, [root, ch] = C[kind][b % 4], end = b === bars - 1, at = (x) => t0 + x * BEAT, soft = kind === "aorta";
    for (let q = 0; q < 4; q++) {
      if (kind === "jasa" ? q % 2 === 0 : !soft || q % 2 === 0) kick(s, at(q), soft ? .6 : .85);
      if (kind === "jasa" && q === 2) kick(s, at(2.5), .6);
      if (q % 2) clap(s, at(q), soft ? .22 : .42);
      hat(s, at(q + .5), soft ? .08 : .17, 34); if (!soft) { hat(s, at(q + .25), .07); hat(s, at(q + .75), .09); } else hat(s, at(q), .06, 38);
    }
    if (end) { clap(s, at(3.5), .3); clap(s, at(3.75), .4); }
    const line = kind === "once" ? [[0, 0], [.75, 12], [1.5, 0], [2, 0], [2.5, 12], [3, 7], [3.5, 12]] : kind === "jasa" ? [[0, 0], [1, 7], [1.5, 12], [2, 0], [3, 7]] : kind === "tipack" ? [0, .5, 1, 1.5, 2, 2.5, 3, 3.5].map((x, i) => [x, i % 2 * 12]) : [[0, 0], [2, 7], [3, 0]];
    for (const [x, up] of line) bass(s, at(x), root - 12 + up, (soft ? .9 : .42) * BEAT, soft ? .4 : .5);
    if (kind === "once") for (const x of [.5, 1.5, 2.25, 3.5]) stab(s, at(x), ch, .3 * BEAT + .1);
    if (kind === "jasa") for (const x of [0, .5, 1, 1.75, 2.5, 3, 3.5]) ch.forEach((m, k) => pluck(s, at(x) + k * .012, m, .085, .3 + k * .13, 9));
    if (kind === "tipack") for (let i = 0; i < 16; i++) chip(s, at(i / 4), ch[[0, 2, 1, 3][i % 4]] + (i % 8 > 5 ? 12 : 0), .2 * BEAT + .03, .055, i % 2 ? .3 : .7);
    if (soft) for (const [i, x] of [0, .5, 1, 1.5, 2, 2.5, 3, 3.5].entries()) marimba(s, at(x), ch[[0, 2, 3, 1, 2, 0, 3, 2][i]], .15, i % 2 ? .35 : .65);
    for (const [x, m] of HOOK[kind]) { const n = fit(m, ch); for (const [dt, g] of [[0, 1], [.75 * BEAT, .32], [1.5 * BEAT, .12]]) kind === "tipack" ? chip(s, at(x) + dt, n, .4 * BEAT, .085 * g, dt ? .25 : .55) : soft ? marimba(s, at(x) + dt, n, .22 * g, dt ? .25 : .55) : pluck(s, at(x) + dt, n, .19 * g, dt ? .25 : .55, 6); }
  }
  return s;
}
const voice = (f) => { const b = readFileSync(f); if (b.readUInt16LE(20) !== 1 || b.readUInt16LE(22) !== 1 || b.readUInt32LE(24) !== R || b.readUInt16LE(34) !== 16) throw new Error(f + ": needs 16-bit mono, 44.1 kHz"); const i = b.indexOf("data") + 8, n = (b.length - i) >> 1, v = new Float32Array(n); let p = 0; for (let k = 0; k < n; k++) { v[k] = b.readInt16LE(i + k * 2) / 32768; p = Math.max(p, Math.abs(v[k])); } if (!p) throw new Error(f + ": silent"); return v.map((x) => x / p * .86); };
function mix(name, s, vo, at, music = 1) {
  let env = 0, g = music; const n = s.l.length, off = Math.round(at * R), out = Buffer.alloc(44 + n * 4);
  if (vo && off + vo.length > n) throw new Error(name + ": the voice is longer than the music");
  for (let i = 0; i < n; i++) {
    const v = vo && i >= off && i - off < vo.length ? vo[i - off] : 0, ahead = vo ? Math.abs(vo[i - off + 4000] || 0) : 0;
    env = Math.max(env * .99995, ahead); const want = env > .05 ? music * .42 : music; g += (want - g) * (want < g ? .0006 : .00012);
    const end = Math.min(1, (n - i) / (R * (vo ? .35 : .02)));
    for (const [k, c] of [[0, s.l], [2, s.r]]) out.writeInt16LE(Math.round(Math.tanh(c[i] * g * end * .9 + v * 1.05) * 30500), 44 + i * 4 + k);
  }
  out.write("RIFF", 0); out.writeUInt32LE(36 + n * 4, 4); out.write("WAVEfmt ", 8); out.writeUInt32LE(16, 16); out.writeUInt16LE(1, 20); out.writeUInt16LE(2, 22); out.writeUInt32LE(R, 24); out.writeUInt32LE(R * 4, 28); out.writeUInt16LE(4, 32); out.writeUInt16LE(16, 34); out.write("data", 36); out.writeUInt32LE(n * 4, 40);
  writeFileSync(name + ".wav", out);
  let sum = 0, pk = 0; for (let i = 44; i < out.length; i += 2) { const x = out.readInt16LE(i) / 32768; sum += x * x; pk = Math.max(pk, Math.abs(x)); } console.log(name, (n / R).toFixed(1) + "s", "rms", (20 * Math.log10(Math.sqrt(sum / (n * 2)))).toFixed(1), "peak", pk.toFixed(2), "voice", vo ? (vo.length / R).toFixed(1) : "-");
}
for (const k of ["once", "jasa", "tipack", "aorta"]) mix(k, compose(k, 8), voice(k + "-vo.wav"), .7);
mix("jeda", compose("once", 3), voice("jeda-vo.wav"), .5); mix("bed", compose("once", 16), null, 0, .8);
