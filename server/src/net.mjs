/** Who is calling, and how often. */

/** A connection from this machine: the reverse proxy (Caddy or Nginx) in front of the server. */
function fromProxy(addr) {
  const a = String(addr || "");
  return a === "::1" || a.startsWith("127.") || a.startsWith("::ffff:127.");
}

/**
 * The caller's IP address. Forwarding headers are believed only when the request comes through the local reverse proxy,
 * and then only the entry that proxy added (the last one): a client can put anything at the front of X-Forwarded-For.
 * Without a proxy (or from elsewhere) the socket address is used.
 */
export function clientIp(req) {
  const peer = req.socket?.remoteAddress || "unknown";
  if (!fromProxy(peer)) return peer;
  const forwarded = String(req.headers["x-forwarded-for"] || "").split(",").map((s) => s.trim()).filter(Boolean);
  if (forwarded.length) return forwarded[forwarded.length - 1];
  const real = String(req.headers["x-real-ip"] || "").trim();
  return real || peer;
}

/** Fixed-window counter per key, with a bounded number of keys (old ones are forgotten, the oldest dropped at the cap). */
export class RateWindow {
  constructor(max, ms, maxKeys = 20_000) { this.max = max; this.ms = ms; this.maxKeys = maxKeys; this.m = new Map(); }
  hit(key, now = Date.now()) {
    if (this.m.size >= this.maxKeys) {
      for (const [k, v] of this.m) if (now - v.at >= this.ms) this.m.delete(k);
      while (this.m.size >= this.maxKeys) this.m.delete(this.m.keys().next().value);
    }
    const r = this.m.get(key);
    if (!r || now - r.at >= this.ms) { this.m.delete(key); this.m.set(key, { at: now, n: 1 }); return true; }
    r.n += 1;
    return r.n <= this.max;
  }
  clear(key) { this.m.delete(key); }
}
