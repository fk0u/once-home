// Checks src/lib/engine.ts against values printed by the Kotlin engine: node scripts/engine-check.mjs <dump.json>
// dump = { score: [[latency, height, bps, abr, stability, score]…], play: [[op, now, buffer, bandwidth, bitrate, result, cap, speed, extra, jump]…] }
// Needs Node 22.18 or newer (it reads the .ts file directly).
// op 0 = stalled(), 1 = begin(), 2 = tick(), on one SmoothPlay with a 90 s window.
import { readFileSync } from "node:fs";
import { fuzzyScore, SmoothPlay } from "../src/lib/engine.ts";
const d = JSON.parse(readFileSync(process.argv[2])); let bad = 0; const near = (a, b) => Math.abs(a - b) < 1e-3;
for (const [l, h, b, a, s, want] of d.score) if (!near(fuzzyScore(l, h, b, a, s), want)) bad++;
const p = new SmoothPlay(); p.begin("a", 1, true); p.window(90_000);
for (const [op, t, buf, bw, br, res, cap, speed, extra, jump] of d.play) {
  const r = op === 0 ? { none: "None", lighter: "Lighter", next: "NextSource" }[p.stalled(t, br, bw, br > 600_000, true)] : op === 1 ? (p.begin("a", t, true), "b") : String(p.tick(t, buf, bw, 5_000_000));
  if (r !== res || p.cap !== cap || !near(p.speed, speed) || p.extra(12_000) !== extra || p.jump(t, 40_000, 12_000, buf + 20_000) !== jump) { if (bad++ < 3) console.log("differs", op, t, res, cap, speed, extra, jump, "|", r, p.cap, p.speed, p.extra(12_000), p.jump(t, 40_000, 12_000, buf + 20_000)); }
}
console.log(`${d.score.length} scores, ${d.play.length} steps, ${bad} differ`); process.exit(bad ? 1 : 0);
