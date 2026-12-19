// Channel 000 as an ordinary TV stream, for any player that opens an M3U: HLS with ONCE's logo, the clock and what is on in the
// picture itself. It carries ONCE's own material only: the test card at night and, the rest of the day, a card that says what
// is on. Other people's programmes are never sent on from here; they play from their own host in ONCE's apps and on the web.
//
// On when <data>/stream holds music.m4a (and tracks.json, [{ title, duration }]) and ffmpeg is installed. One ffmpeg at 5 fps.
import { spawn } from "node:child_process";
import { copyFileSync, existsSync, mkdirSync, readdirSync, readFileSync, renameSync, rmSync, writeFileSync } from "node:fs";
import { join } from "node:path";
import { fileURLToPath } from "node:url";

const ART = fileURLToPath(new URL("../assets/channel000/", import.meta.url));
export const STREAM_PATH = "/api/public/channel000/live.m3u8";
export const isStream = (url) => String(url || "").endsWith(STREAM_PATH);

/** Text for a line of the picture: one line, cut at [max] characters. */
export function line(text, max) {
  const t = String(text || "").replace(/\s+/g, " ").trim();
  return t.length > max ? `${t.slice(0, max - 1).trimEnd()}…` : t || " ";
}

/** The song playing [ms] after the music began, in a list that starts over. */
export function trackAt(tracks, ms) {
  const total = tracks.reduce((n, t) => n + t.duration, 0);
  let s = total > 0 ? (ms / 1000) % total : 0;
  for (const t of tracks) { if (s < t.duration) return t; s -= t.duration; }
  return tracks[0] || null;
}

export function playlist(base, name, logo) {
  return `#EXTM3U url-tvg="${base}/api/public/channel000/epg.xml"\n`
    + `#EXTINF:-1 tvg-id="once.000" tvg-chno="000"${logo ? ` tvg-logo="${logo}"` : ""} group-title="ONCE",${line(name, 80).replace(/[,"]/g, " ")}\n${base}${STREAM_PATH}\n`;
}

/** The clock's zone for ffmpeg, from minutes east of UTC (POSIX counts the other way). */
export function posixZone(min) {
  const m = Math.abs(min), p = (n) => String(n).padStart(2, "0");
  return `ONCE${min < 0 ? "+" : "-"}${p(Math.floor(m / 60))}:${p(m % 60)}`;
}

/** [what] gives { title, next, test, tz } for the moment; tz in minutes east of UTC. */
export function createStream({ dataDir, what, ffmpeg = "ffmpeg" }) {
  const dir = join(dataDir, "stream"), out = join(dir, "live"), music = join(dir, "music.m4a");
  const ready = existsSync(music);
  let child = null, began = 0, timer = null, stopped = false, shown = "", tracks = [], zone = "";

  const put = (name, text) => { writeFileSync(join(dir, `${name}.tmp`), text); renameSync(join(dir, `${name}.tmp`), join(dir, name)); };
  /** What is next and, a third of the time, whose music it is (its licence asks for the credit). */
  function draw() {
    const w = what(), z = posixZone(w.tz ?? 480);
    if (child && z !== zone) child.kill("SIGTERM"); // the channel moved to another time zone: start again with its clock
    zone = z;
    const bg = w.test ? "test.png" : "card.png", song = trackAt(tracks, Date.now() - began);
    const sub = !w.test && w.next && Math.floor(Date.now() / 20_000) % 3 ? `Berikutnya: ${w.next}` : song ? `Musik: ${song.title}, Kevin MacLeod (incompetech.com), CC BY 4.0` : "";
    const key = [bg, w.title, sub].join("\n");
    if (key === shown) return;
    shown = key;
    copyFileSync(join(ART, bg), join(dir, "bg.tmp")); renameSync(join(dir, "bg.tmp"), join(dir, "bg.png")); // ffmpeg reads it again for every frame
    put("title.txt", line(w.title, 42)); put("sub.txt", line(sub, 78));
  }

  function start() {
    began = Date.now(); shown = ""; draw();
    const font = join(ART, "font.ttf");
    const text = (file, size, color, x, y) => `drawtext=fontfile=${font}:textfile=${join(dir, file)}:reload=1:expansion=none:fontsize=${size}:fontcolor=${color}:x=${x}:y=${y}`;
    child = spawn("nice", ["-n", "10", ffmpeg, "-hide_banner", "-loglevel", "error", "-nostdin",
      "-re", "-f", "image2", "-loop", "1", "-framerate", "5", "-i", join(dir, "bg.png"),
      "-re", "-stream_loop", "-1", "-i", music,
      "-map", "0:v", "-map", "1:a", "-vf", [
        text("title.txt", 40, "0xFFF6EC", 90, "593"), text("sub.txt", 21, "0xD9CFC4", 90, "640"),
        `drawtext=fontfile=${font}:text='%{localtime\\:%H.%M}':fontsize=34:fontcolor=0xFFF6EC:x=1122:y=47`, "format=yuv420p"].join(","),
      "-c:v", "libx264", "-preset", "ultrafast", "-tune", "stillimage", "-crf", "24", "-profile:v", "baseline", "-threads", "1", "-g", "30", "-keyint_min", "30", "-sc_threshold", "0",
      "-c:a", "copy", "-f", "hls", "-hls_time", "6", "-hls_list_size", "6", "-hls_start_number_source", "epoch",
      "-hls_flags", "delete_segments+program_date_time+omit_endlist+temp_file", "-hls_segment_filename", join(out, "s%d.ts"), join(out, "live.m3u8"),
    ], { stdio: ["ignore", "ignore", "pipe"], env: { PATH: process.env.PATH, TZ: zone } });
    let last = "";
    child.stderr.on("data", (d) => { last = String(d).trim().slice(-300); });
    child.on("error", (e) => { last = e.message; });
    child.on("close", (code) => {
      child = null;
      if (stopped) return;
      console.warn(`[channel000] stream ended (${code}): ${last}`);
      setTimeout(() => { if (!stopped) start(); }, 15_000).unref();
    });
  }

  return {
    ready,
    /** On air: ffmpeg runs and has written its first playlist. */
    get running() { return !!child && existsSync(join(out, "live.m3u8")); },
    start() {
      if (!ready) return false;
      try { tracks = JSON.parse(readFileSync(join(dir, "tracks.json"), "utf8")).filter((t) => t.title && t.duration > 0); } catch { tracks = []; }
      mkdirSync(out, { recursive: true });
      for (const f of readdirSync(out)) rmSync(join(out, f)); // segments of the last run
      start();
      timer = setInterval(() => { try { draw(); } catch (e) { console.warn(`[channel000] stream: ${e.message}`); } }, 5_000); timer.unref();
      return true;
    },
    stop() { stopped = true; clearInterval(timer); child?.kill("SIGTERM"); },
    /** The playlist or one segment: { type, body }, or null. */
    file(name) {
      if (name !== "live.m3u8" && !/^s\d{1,12}\.ts$/.test(name)) return null;
      try {
        const body = readFileSync(join(out, name));
        return name.endsWith(".ts") ? { type: "video/mp2t", body, cache: "public, max-age=60" }
          : { type: "application/vnd.apple.mpegurl", body: body.toString().replace(/^(s\d+\.ts)$/gm, "live/$1"), cache: "public, max-age=2" };
      } catch { return null; }
    },
  };
}
