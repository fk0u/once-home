import { openSync, readSync, fstatSync } from "node:fs";
import { isIP } from "node:net";

/** Approximate city and country of an address, looked up in a MaxMind-format file (.mmdb, e.g. DB-IP City Lite) on this
 *  server: no address is sent to anyone. The file is read piece by piece, never loaded whole (~130 MB). */
const MARK = Buffer.from("\xab\xcd\xefMaxMind.com", "latin1");

export function openGeo(path) {
  if (!path) return null;
  const fd = openSync(path, "r");
  const size = fstatSync(fd).size;
  const read = (at, n) => { const b = Buffer.alloc(n); if (at < 0 || readSync(fd, b, 0, n, at) !== n) throw new Error("geo: past the end"); return b; };
  const uint = (b) => b.reduce((a, x) => a * 256 + x, 0);

  /** One value at [at]; pointers count from [base]. Returns [value, next position]. */
  function value(at, base, depth = 0) {
    if (depth > 12) throw new Error("geo: too deep");
    const c = read(at++, 1)[0];
    let type = c >> 5;
    if (type === 1) {
      const n = (c >> 3) & 3, b = read(at, n + 1);
      const to = n === 3 ? uint(b) : (c & 7) * 256 ** (n + 1) + uint(b) + [0, 2048, 526336][n];
      return [value(base + to, base, depth + 1)[0], at + n + 1];
    }
    if (type === 0) type = 7 + read(at++, 1)[0];
    let len = c & 31;
    if (len > 28) { const n = len - 28; len = [29, 285, 65821][n - 1] + uint(read(at, n)); at += n; }
    if (type === 7) { const o = {}; for (let i = 0; i < len; i++) { const [k, a] = value(at, base, depth + 1); [o[k], at] = value(a, base, depth + 1); } return [o, at]; }
    if (type === 11) { const l = []; for (let i = 0; i < len; i++) { let v; [v, at] = value(at, base, depth + 1); l.push(v); } return [l, at]; }
    if (type === 14) return [len === 1, at];
    const b = len ? read(at, len) : Buffer.alloc(0);
    return [type === 2 ? b.toString("utf8") : type === 3 ? b.readDoubleBE(0) : type === 15 ? b.readFloatBE(0) : type === 4 ? b : uint(b), at + len];
  }

  const tailAt = Math.max(0, size - 131072), tail = read(tailAt, size - tailAt), m = tail.lastIndexOf(MARK);
  if (m < 0) throw new Error("geo: not an .mmdb file");
  const meta = value(tailAt + m + MARK.length, tailAt + m + MARK.length)[0];
  const nodes = meta.node_count, bits = meta.record_size, step = bits / 4;
  if (![24, 28, 32].includes(bits)) throw new Error("geo: record size " + bits);
  const data = nodes * step + 16;

  return function lookup(address) {
    try {
      const ip = String(address || "").replace(/^::ffff:(?=\d+\.)/i, "");
      const bytes = toBytes(ip);
      if (!bytes) return null;
      const path = bytes.length === 4 && meta.ip_version === 6 ? Buffer.concat([Buffer.alloc(12), bytes]) : bytes;
      if (path.length === 16 && meta.ip_version === 4) return null;
      let node = 0;
      for (let i = 0; i < path.length * 8 && node < nodes; i++) {
        const right = (path[i >> 3] >> (7 - (i & 7))) & 1, b = read(node * step, step);
        node = bits === 28 ? (right ? (b[3] & 15) * 2 ** 24 + uint(b.subarray(4, 7)) : (b[3] >> 4) * 2 ** 24 + uint(b.subarray(0, 3)))
          : uint(right ? b.subarray(step / 2) : b.subarray(0, step / 2));
      }
      if (node <= nodes) return null;
      const r = value(data + node - nodes - 16, data)[0];
      return { city: r.city?.names?.en || "", country: r.country?.iso_code || "" };
    } catch { return null; }
  };
}

function toBytes(ip) {
  const v = isIP(ip);
  if (v === 4) return Buffer.from(ip.split(".").map(Number));
  if (v !== 6) return null;
  const [a, b] = ip.split("%")[0].split("::").map((s) => (s ? s.split(":") : []));
  const all = b ? [...a, ...Array(Math.max(0, 8 - a.length - b.length)).fill("0"), ...b] : a;
  if (all.length !== 8 || all.some((x) => x.includes("."))) return null;
  return Buffer.from(all.flatMap((h) => { const n = parseInt(h, 16); return [n >> 8, n & 255]; }));
}
