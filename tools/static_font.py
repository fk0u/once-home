#!/usr/bin/env python3
"""One fixed weight out of a variable TrueType font with a single axis: Android 6 and 7 always draw a variable font at its
thinnest. Standard library only.  static_font.py in.ttf weight "New Name" out.ttf   (the OFL asks modified fonts for a new name)

  python3 tools/static_font.py launcher/src/main/assets/Quicksand.ttf 500 "ONCE Round" launcher/src/main/assets/OnceRound.ttf
  python3 tools/static_font.py launcher/src/main/assets/Outfit.ttf 450 "ONCE Sans" launcher/src/main/assets/OnceSans.ttf
"""
import struct
import sys

u16 = lambda b, o: struct.unpack_from('>H', b, o)[0]
s16 = lambda b, o: struct.unpack_from('>h', b, o)[0]
u32 = lambda b, o: struct.unpack_from('>I', b, o)[0]


def tables(d):
    return {d[12 + 16 * i:16 + 16 * i].decode(): d[u32(d, 20 + 16 * i):u32(d, 20 + 16 * i) + u32(d, 24 + 16 * i)] for i in range(u16(d, 4))}


def points(b, o):
    """Packed point numbers -> (list, or None for all of them; next offset)."""
    n = b[o]; o += 1
    if n & 0x80: n = (n & 0x7F) << 8 | b[o]; o += 1
    if n == 0: return None, o
    out = []; at = 0
    while len(out) < n:
        c = b[o]; o += 1
        for _ in range((c & 0x7F) + 1):
            if c & 0x80: at += u16(b, o); o += 2
            else: at += b[o]; o += 1
            out.append(at)
    return out, o


def deltas(b, o, n):
    out = []
    while len(out) < n:
        c = b[o]; o += 1; k = (c & 0x3F) + 1
        if c & 0x80: out += [0] * k
        elif c & 0x40: out += struct.unpack_from('>%dh' % k, b, o); o += 2 * k
        else: out += struct.unpack_from('>%db' % k, b, o); o += k
    return out, o


def fill(xy, ends, got):
    """The points a tuple leaves out follow their neighbours on the same contour (IUP)."""
    out = [got.get(i, 0) for i in range(len(xy))]; first = 0
    for end in ends:
        ref = [i for i in range(first, end + 1) if i in got]
        if ref:
            for j, a in enumerate(ref):
                b = ref[(j + 1) % len(ref)]; i = a
                while True:
                    i = first if i == end else i + 1
                    if i == b: break
                    lo, hi = (a, b) if xy[a] <= xy[b] else (b, a)
                    if xy[i] <= xy[lo]: d = got[lo] if xy[lo] != xy[hi] or got[lo] == got[hi] else 0
                    elif xy[i] >= xy[hi]: d = got[hi] if xy[lo] != xy[hi] or got[lo] == got[hi] else 0
                    else: d = got[lo] + (got[hi] - got[lo]) * (xy[i] - xy[lo]) / (xy[hi] - xy[lo])
                    out[i] = d
        first = end + 1
    return out


def outline(g):
    """A simple glyph -> ends, instructions, on-curve flags, xs, ys."""
    n = s16(g, 0); ends = [u16(g, 10 + 2 * i) for i in range(n)]; o = 10 + 2 * n
    k = u16(g, o); ins = g[o + 2:o + 2 + k]; o += 2 + k; flags = []
    while len(flags) <= ends[-1]:
        f = g[o]; o += 1; flags.append(f)
        if f & 8: flags += [f] * g[o]; o += 1
    axes = []
    for short, same in ((2, 16), (4, 32)):
        v = 0; line = []
        for f in flags:
            if f & short: v += g[o] if f & same else -g[o]; o += 1
            elif not f & same: v += s16(g, o); o += 2
            line.append(v)
        axes.append(line)
    return ends, ins, [f & 1 for f in flags], *axes


def pack(ends, ins, on, xs, ys):
    fl = bytearray(); bx = bytearray(); by = bytearray(); px = py = 0
    for i in range(len(xs)):
        f = on[i]
        for d, out, short, same in ((xs[i] - px, bx, 2, 16), (ys[i] - py, by, 4, 32)):
            if d == 0: f |= same
            elif -256 < d < 256: f |= short | (same if d > 0 else 0); out.append(abs(d))
            else: out += struct.pack('>h', d)
        px, py = xs[i], ys[i]; fl.append(f)
    runs = bytearray(); i = 0
    while i < len(fl):
        k = 1
        while i + k < len(fl) and fl[i + k] == fl[i] and k < 256: k += 1
        runs += bytes([fl[i] | 8, k - 1]) if k > 2 else bytes([fl[i]]) * k
        i += k
    return struct.pack('>5h', len(ends), min(xs), min(ys), max(xs), max(ys)) + b''.join(struct.pack('>H', e) for e in ends) + struct.pack('>H', len(ins)) + ins + bytes(runs + bx + by)


def main(src, weight, name, dst):
    d = open(src, 'rb').read(); t = tables(d)
    assert u16(t['fvar'], 8) == 1 and 'avar' not in t, 'one axis, no avar'
    lo, base, hi = (v / 65536 for v in struct.unpack_from('>3i', t['fvar'], u16(t['fvar'], 4) + 4))
    w = float(weight); at = (w - base) / (hi - base) if w >= base else (w - base) / (base - lo)
    n = u16(t['maxp'], 4); long = s16(t['head'], 50)
    loca = [u32(t['loca'], 4 * i) if long else 2 * u16(t['loca'], 2 * i) for i in range(n + 1)]
    nh = u16(t['hhea'], 34); hm = t['hmtx']
    adv = [u16(hm, 4 * min(i, nh - 1)) for i in range(n)]; lsb = [s16(hm, 4 * i + 2) if i < nh else s16(hm, 4 * nh + 2 * (i - nh)) for i in range(n)]
    gv = t['gvar']; shared = [s16(gv, u32(gv, 8) + 2 * i) / 16384 for i in range(u16(gv, 6))]; wide = u16(gv, 14) & 1
    goff = [u32(gv, 20 + 4 * i) if wide else 2 * u16(gv, 20 + 2 * i) for i in range(n + 1)]

    def scalar(peak, a, b):
        if peak == 0 or at == peak: return 1
        if at <= a or at >= b: return 0
        return (at - a) / (peak - a) if at < peak else (b - at) / (b - peak)

    def moves(i, count, ends, xs, ys):
        dx = [0.0] * count; dy = [0.0] * count; b = gv[u32(gv, 16) + goff[i]:u32(gv, 16) + goff[i + 1]]
        if not b: return dx, dy
        k = u16(b, 0); o = u16(b, 2); h = 4; every = None
        if k & 0x8000: every, o = points(b, o)
        for _ in range(k & 0x0FFF):
            size, ix = u16(b, h), u16(b, h + 2); h += 4
            if ix & 0x8000: peak = s16(b, h) / 16384; h += 2
            else: peak = shared[ix & 0x0FFF]
            a, z = min(peak, 0), max(peak, 0)
            if ix & 0x4000: a, z = s16(b, h) / 16384, s16(b, h + 2) / 16384; h += 4
            s = scalar(peak, a, z); p = o; pts = every
            if ix & 0x2000: pts, p = points(b, p)
            m = count if pts is None else len(pts); vx, p = deltas(b, p, m); vy, p = deltas(b, p, m); o += size
            if not s: continue
            if pts is not None:
                gx = dict(zip(pts, vx)); gy = dict(zip(pts, vy))
                if ends is None: vx = [gx.get(j, 0) for j in range(count)]; vy = [gy.get(j, 0) for j in range(count)]
                else:
                    c = count - 4; tail = range(c, count)
                    vx = fill(xs, ends, {q: v for q, v in gx.items() if q < c}) + [gx.get(j, 0) for j in tail]
                    vy = fill(ys, ends, {q: v for q, v in gy.items() if q < c}) + [gy.get(j, 0) for j in tail]
            for j in range(count): dx[j] += s * vx[j]; dy[j] += s * vy[j]
        return dx, dy

    r = lambda v: int(v // 1 + (v % 1 >= .5)); out = []; box = {}
    for i in range(n):
        g = t['glyf'][loca[i]:loca[i + 1]]
        if not g: dx, _ = moves(i, 4, [], [], []); adv[i] = r(adv[i] + dx[1] - dx[0]); out.append(b''); continue
        if s16(g, 0) >= 0:
            ends, ins, on, xs, ys = outline(g); c = len(xs); dx, dy = moves(i, c + 4, ends, xs, ys); left = s16(g, 2) - lsb[i]
            xs = [r(xs[j] + dx[j]) for j in range(c)]; ys = [r(ys[j] + dy[j]) for j in range(c)]
            adv[i] = r(adv[i] + dx[c + 1] - dx[c]); shift = r(left + dx[c]); xs = [x - shift for x in xs]; lsb[i] = min(xs)
            box[i] = (min(xs), min(ys), max(xs), max(ys)); out.append(pack(ends, ins, on, xs, ys))
        else:
            parts = []; o = 10
            while True: # where each part's offset stands
                f = u16(g, o); parts.append((o, f)); assert f & 2, 'parts placed by points'
                o += 4 + (4 if f & 1 else 2) + (2 if f & 8 else 4 if f & 0x40 else 8 if f & 0x80 else 0)
                if not f & 0x20: break
            dx, dy = moves(i, len(parts) + 4, None, None, None); new = bytearray(g[:10]); q = 10
            for j, (p, f) in enumerate(parts):
                x, y = (s16(g, p + 4), s16(g, p + 6)) if f & 1 else struct.unpack_from('>2b', g, p + 4)
                stop = parts[j + 1][0] if j + 1 < len(parts) else len(g)
                new += struct.pack('>HHhh', f | 1, u16(g, p + 2), r(x + dx[j]), r(y + dy[j])) + g[p + (8 if f & 1 else 6):stop]
            c = len(parts); adv[i] = r(adv[i] + dx[c + 1] - dx[c]); out.append(bytes(new))

    def bounds(i, deep=0): # a composite's box, from its parts (none of ours is scaled more than its own 2x2)
        if i in box: return box[i]
        g = out[i]
        if not g: return None
        o = 10; bs = []
        while True:
            f = u16(g, o); child = bounds(u16(g, o + 2), deep + 1); x, y = s16(g, o + 4), s16(g, o + 6); o += 8; m = (1, 0, 0, 1)
            if f & 8: m = (s16(g, o) / 16384, 0, 0, s16(g, o) / 16384); o += 2
            elif f & 0x40: m = (s16(g, o) / 16384, 0, 0, s16(g, o + 2) / 16384); o += 4
            elif f & 0x80: m = tuple(s16(g, o + 2 * j) / 16384 for j in range(4)); o += 8
            if child: bs += [(m[0] * u + m[2] * v + x, m[1] * u + m[3] * v + y) for u in child[::2] for v in child[1::2]]
            if not f & 0x20: break
        box[i] = (r(min(b[0] for b in bs)), r(min(b[1] for b in bs)), r(max(b[0] for b in bs)), r(max(b[1] for b in bs))); return box[i]

    glyf = bytearray(); loc = []
    for i in range(n):
        b = bounds(i)
        if b and s16(out[i], 0) < 0: out[i] = out[i][:2] + struct.pack('>4h', *b) + out[i][10:]; lsb[i] = b[0]
        loc.append(len(glyf)); glyf += out[i] + b'\0' * (-len(out[i]) % 4)
    loc.append(len(glyf))
    for k in ('fvar', 'gvar', 'HVAR', 'MVAR', 'STAT', 'avar', 'DSIG'): t.pop(k, None)
    t['glyf'] = bytes(glyf); t['loca'] = struct.pack('>%dI' % (n + 1), *loc); t['hmtx'] = b''.join(struct.pack('>Hh', adv[i], lsb[i]) for i in range(n))
    hh = bytearray(t['hhea']); struct.pack_into('>H', hh, 10, max(adv)); struct.pack_into('>H', hh, 34, n); t['hhea'] = bytes(hh)
    hd = bytearray(t['head']); struct.pack_into('>4h', hd, 36, *(f(b[k] for b in box.values() if b) for k, f in enumerate((min, min, max, max))))
    struct.pack_into('>h', hd, 50, 1); struct.pack_into('>I', hd, 8, 0); t['head'] = bytes(hd)
    os2 = bytearray(t['OS/2']); struct.pack_into('>H', os2, 4, int(w)); t['OS/2'] = bytes(os2)
    nm = t['name']; recs = []; so = u16(nm, 4)
    for i in range(u16(nm, 2)):
        p, e, l, q, ln, of = struct.unpack_from('>6H', nm, 6 + 12 * i); s = nm[so + of:so + of + ln]
        if q in (1, 4, 16): s = name.encode('utf-16-be')
        elif q in (3, 6): s = name.replace(' ', '').encode('utf-16-be')
        elif q in (7, 17, 25) or q > 255: continue # the old name, and names of the axis
        recs.append((p, e, l, q, s))
    body = b''; head = b''
    for p, e, l, q, s in recs: head += struct.pack('>6H', p, e, l, q, len(s), len(body)); body += s
    t['name'] = struct.pack('>3H', 0, len(recs), 6 + len(head)) + head + body
    k = len(t); e = 1
    while e * 2 <= k: e *= 2
    lg = e.bit_length() - 1; o = 12 + 16 * k; rec = b''; body = b''
    pad = lambda b: b + b'\0' * (-len(b) % 4); total = lambda b: sum(struct.unpack('>%dI' % (len(pad(b)) // 4), pad(b))) & 0xFFFFFFFF
    for tag in sorted(t): rec += struct.pack('>4s3I', tag.encode(), total(t[tag]), o + len(body), len(t[tag])); body += pad(t[tag])
    font = bytearray(struct.pack('>I4H', 0x00010000, k, e * 16, lg, (k - e) * 16) + rec + body)
    at_head = next(u32(font, 20 + 16 * i) for i in range(k) if font[12 + 16 * i:16 + 16 * i] == b'head')
    struct.pack_into('>I', font, at_head + 8, (0xB1B0AFBA - total(bytes(font))) & 0xFFFFFFFF)
    open(dst, 'wb').write(font); print(dst, len(font), 'bytes,', n, 'glyphs')


if __name__ == '__main__': main(*sys.argv[1:])
