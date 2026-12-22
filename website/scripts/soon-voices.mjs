// Voices for channel 000's bumper (`bumper` in website/public/channel/music.html), read by ElevenLabs:
//   website/public/channel/ads/soon.mp3        "Sesaat lagi, Anda akan menyaksikan..."
//   website/public/channel/soon/<name>.mp3     each series', film's and block's name, said right after it
//   website/public/channel/soon/umum.mp3       said instead of a name that has no file
// The files in the repository were recorded in a few long takes with the same voice and cut between the names; this makes new ones.
//
//   ELEVENLABS_API_KEY=… node website/scripts/soon-voices.mjs <channel000.json>          what it would make, and its cost
//   ELEVENLABS_API_KEY=… node website/scripts/soon-voices.mjs <channel000.json> --yes    make the files that are missing
//
// <channel000.json>: the channel's saved config (programs[].title, auto.blocks[].name), as on the server or from ONCE Studio.
import { existsSync, mkdirSync, readFileSync, renameSync, writeFileSync } from "node:fs";
import { dirname, join } from "node:path";
import { fileURLToPath } from "node:url";

const VOICE = "0y2lh9AdQANoJIRtEsRp"; // "Aditya - Energetic and Charismatic", Indonesian, made for TV
const MODEL = "eleven_multilingual_v2";
const OPENER = "Sesaat lagi, Anda akan menyaksikan...";
const GENERAL = "Program pilihan, hanya di Wans Tivi!"; // ONCE TV, spelled as it is said
const OUT = join(dirname(fileURLToPath(import.meta.url)), "../public/channel");

/** The same as `slug` in music.html. */
export function slug(t) {
  return String(t || "").toLowerCase().normalize("NFKD").replace(/[\u0300-\u036f]/g, "").replace(/[^a-z0-9]+/g, "-").replace(/^-+|-+$/g, "").slice(0, 80);
}

/** The same as `spoken` in music.html: no episode, part or year, so one recording serves a whole series. */
export const heard = (t) => String(t || "").replace(/(: | \| ).*$/, "").replace(/\s*\([^)]*\)/g, "").replace(/ (Episode )?\d+$/i, "");

/** Every name a bumper can announce: programmes, and blocks (a block that is not one whole programme goes by its name). */
export function names(cfg) {
  const all = [...(cfg.programs || []).map((p) => p.title), ...(cfg.auto?.blocks || []).map((b) => b.name)];
  const seen = new Map();
  for (const t of all) { const name = heard(String(t || "").replace(/^(Segera|Lanjut): /, "")).trim(), s = slug(name); if (s && !seen.has(s)) seen.set(s, name); }
  return seen;
}

async function speak(text, file, key) {
  const res = await fetch(`https://api.elevenlabs.io/v1/text-to-speech/${VOICE}?output_format=mp3_44100_128`, {
    method: "POST",
    headers: { "xi-api-key": key, "content-type": "application/json", accept: "audio/mpeg" },
    body: JSON.stringify({ text, model_id: MODEL, voice_settings: { stability: 0.5, similarity_boost: 0.75, style: 0.35 } }),
  });
  if (!res.ok) throw new Error(`${text}: ElevenLabs answered ${res.status} ${(await res.text()).slice(0, 200)}`);
  mkdirSync(dirname(file), { recursive: true });
  writeFileSync(`${file}.part`, Buffer.from(await res.arrayBuffer()));
  renameSync(`${file}.part`, file); // a run cut short leaves no half file that the next run would skip
}

async function main() {
  const [config, ...flags] = process.argv.slice(2), go = flags.includes("--yes"), key = process.env.ELEVENLABS_API_KEY || "";
  if (!config) throw new Error("usage: node website/scripts/soon-voices.mjs <channel000.json> [--yes]");
  const cfg = JSON.parse(readFileSync(config, "utf8"));
  const jobs = [[OPENER, join(OUT, "ads/soon.mp3")], [GENERAL, join(OUT, "soon/umum.mp3")], ...[...names(cfg)].map(([s, t]) => [`${t}.`, join(OUT, "soon", `${s}.mp3`)])].filter(([, f]) => !existsSync(f));
  const chars = jobs.reduce((n, [t]) => n + t.length, 0);
  console.log(`${jobs.length} files to make, about ${chars} characters of ElevenLabs credit`);
  for (const [t, f] of jobs.slice(0, 12)) console.log(`  ${f.slice(OUT.length + 1)}  "${t}"`);
  if (jobs.length > 12) console.log(`  … and ${jobs.length - 12} more`);
  if (!go || !jobs.length) { if (jobs.length) console.log("Run again with --yes to make them."); return; }
  if (!key) throw new Error("ELEVENLABS_API_KEY is not set");
  for (const [t, f] of jobs) { await speak(t, f, key); console.log("made", f.slice(OUT.length + 1)); }
}

if (process.argv[1] === fileURLToPath(import.meta.url)) main().catch((e) => { console.error(e.message); process.exit(1); });
