#!/usr/bin/env python3
"""Makes OnceDot.ttf, ONCE's own dot-matrix typeface: every letter is a 5 x 7 grid of round dots.

    python3 tools/dotfont/make.py launcher/src/main/assets/OnceDot.ttf

No packages needed. One dot is drawn once and every letter points at it, so the file stays around 40 KB.
Letters are columns of bits, lowest bit at the top; bits 7 and 8 hang under the line. Accents are put together below.
"""
import math, struct, sys, unicodedata

ROW, DOT = 100, 45          # distance between two dots and a dot's radius; 1000 units to the em
ASC, DESC = 1000, -250

G = {
    ' ': '00 00 00', '!': '5F', '"': '07 00 07', '#': '14 7F 14 7F 14', '$': '24 2A 7F 2A 12', '%': '23 13 08 64 62', '&': '36 49 56 20 50',
    "'": '07', '(': '1C 22 41', ')': '41 22 1C', '*': '14 08 3E 08 14', '+': '08 08 3E 08 08', ',': '80 60', '-': '08 08 08 08', '.': '40', '/': '60 10 08 04 03',
    '0': '3E 41 41 41 3E', '1': '00 42 7F 40 00', '2': '42 61 51 49 46', '3': '22 41 49 49 36', '4': '18 14 12 7F 10', '5': '27 45 45 45 39',
    '6': '3C 4A 49 49 30', '7': '01 71 09 05 03', '8': '36 49 49 49 36', '9': '06 49 49 29 1E', ':': '14', ';': '80 54', '<': '08 14 22 41', '=': '14 14 14 14',
    '>': '41 22 14 08', '?': '02 01 51 09 06', '@': '32 49 79 41 3E',
    'A': '7E 11 11 11 7E', 'B': '7F 49 49 49 36', 'C': '3E 41 41 41 22', 'D': '7F 41 41 41 3E', 'E': '7F 49 49 49 41', 'F': '7F 09 09 09 01', 'G': '3E 41 49 49 3A',
    'H': '7F 08 08 08 7F', 'I': '41 7F 41', 'J': '20 40 40 40 3F', 'K': '7F 08 14 22 41', 'L': '7F 40 40 40 40', 'M': '7F 02 0C 02 7F', 'N': '7F 04 08 10 7F',
    'O': '3E 41 41 41 3E', 'P': '7F 09 09 09 06', 'Q': '3E 41 51 21 5E', 'R': '7F 09 19 29 46', 'S': '26 49 49 49 32', 'T': '01 01 7F 01 01', 'U': '3F 40 40 40 3F',
    'V': '1F 20 40 20 1F', 'W': '3F 40 38 40 3F', 'X': '63 14 08 14 63', 'Y': '07 08 70 08 07', 'Z': '61 51 49 45 43',
    '[': '7F 41 41', '\\': '03 04 08 10 60', ']': '41 41 7F', '^': '04 02 01 02 04', '_': '40 40 40 40 40', '`': '01 02',
    'a': '20 54 54 54 78', 'b': '7F 48 44 44 38', 'c': '38 44 44 44 28', 'd': '38 44 44 48 7F', 'e': '38 54 54 54 18', 'f': '08 7E 09 01', 'g': '18 A4 A4 A4 7C',
    'h': '7F 08 04 04 78', 'i': '44 7D 40', 'j': '80 84 7D', 'k': '7F 10 28 44', 'l': '41 7F 40', 'm': '7C 04 18 04 78', 'n': '7C 08 04 04 78', 'o': '38 44 44 44 38',
    'p': 'FC 24 24 24 18', 'q': '18 24 24 24 FC', 'r': '7C 08 04 04 08', 's': '48 54 54 54 24', 't': '04 3F 44 40 20', 'u': '3C 40 40 20 7C', 'v': '1C 20 40 20 1C',
    'w': '3C 40 30 40 3C', 'x': '44 28 10 28 44', 'y': '1C A0 A0 A0 7C', 'z': '44 64 54 4C 44', '{': '08 36 41', '|': '7F', '}': '41 36 08', '~': '08 04 08 10 08',
    '\u00a0': '00 00 00', '\u00a1': '7D', '\u00a2': '1C 22 7F 22 14', '\u00a3': '48 7E 49 43 66', '\u00a5': '15 16 7C 16 15', '\u00a7': '4A 55 55 29', '\u00a9': '3E 41 5D 55 41 3E',
    '\u00aa': '29 2A 2F', '\u00ab': '08 14 2A 14 22', '\u00ad': '08 08 08 08', '\u00ae': '3E 41 7D 2D 51 3E', '\u00b0': '07 05 07', '\u00b1': '44 44 5F 44 44', '\u00b2': '19 15 12',
    '\u00b3': '11 15 0A', '\u00b5': 'FC 40 40 20 7C', '\u00b7': '08', '\u00b9': '12 1F 10', '\u00ba': '26 29 26', '\u00bb': '22 14 2A 14 08', '\u00bf': '30 48 45 40 20', '\u00d7': '22 14 08 14 22', '\u00f7': '08 08 2A 08 08',
    '\u00c6': '7E 11 7F 49 41', '\u00d0': '7F 49 49 41 3E', '\u00d8': '5E 31 49 46 3D', '\u00de': '7F 22 22 22 1C', '\u00df': '7E 01 49 4E 30', '\u00e6': '24 54 78 54 58',
    '\u00f0': '30 4A 4D 4B 3E', '\u00f8': '58 24 54 48 34', '\u00fe': 'FF 24 24 24 18', '\u0110': '7F 49 49 41 3E', '\u0111': '30 48 4A 7F 02', '\u0131': '44 7C 40', '\u0141': '10 7F 48 44 40', '\u0142': '51 7F 44',
    '\u0152': '3E 41 7F 49 49', '\u0153': '38 44 38 54 58', '\u2013': '08 08 08 08', '\u2014': '08 08 08 08 08 08', '\u2018': '06 01', '\u2019': '04 03', '\u201a': '80 60', '\u201c': '06 01 06 01', '\u201d': '04 03 04 03', '\u201e': '80 60 80 60',
    '\u2022': '1C 1C 1C', '\u2026': '40 00 40 00 40', '\u2030': '23 13 08 64 02 60', '\u2032': '04 03', '\u2033': '04 03 04 03', '\u2039': '08 14 22', '\u203a': '22 14 08', '\u20ac': '14 3E 55 55 41', '\u20ba': '50 3F 2A 25 10', '\u2122': '01 0F 01 00 0F 02 0F', '\u2190': '08 1C 2A 08 08', '\u2191': '04 02 7F 02 04',
    '\u2192': '08 08 2A 1C 08', '\u2193': '10 20 7F 20 10', '\u2212': '08 08 08 08', '\u25b2': '20 38 3E 38 20', '\u25b6': '7F 3E 1C 08', '\u25bc': '02 0E 3E 0E 02', '\u25c0': '08 1C 3E 7F', '\u2605': '24 1C 3F 1C 24', '\u2713': '10 20 10 08 04',
}
# Accents: dots as (column, row above the letter's own top, 1 = with one empty row between); below = rows under the line.
ABOVE = {0x300: [(1, 2), (2, 1)], 0x301: [(2, 1), (3, 2)], 0x302: [(1, 1), (2, 2), (3, 1)], 0x303: [(0, 1), (1, 2), (2, 1), (3, 2)], 0x304: [(1, 1), (2, 1), (3, 1)],
         0x306: [(1, 2), (2, 1), (3, 2)], 0x307: [(2, 1)], 0x308: [(1, 1), (3, 1)], 0x30a: [(2, 1), (1, 2), (3, 2), (2, 3)], 0x30b: [(1, 1), (2, 2), (3, 1), (4, 2)], 0x30c: [(1, 2), (2, 1), (3, 2)]}
BELOW = {0x327: [(2, 1), (1, 2)], 0x328: [(3, 1), (4, 2)], 0x326: [(2, 1), (1, 2)], 0x323: [(2, 1)]}


def dots(bits):
    """The letter as (column, row) with row 0 on the line and rows going up."""
    return [(x, 6 - r) for x, b in enumerate(int(c, 16) for c in bits.split()) for r in range(9) if b >> r & 1]


def build():
    glyphs = {}
    for ch, bits in G.items():
        n = len(bits.split()); d = dots(bits)
        glyphs[ord(ch)] = (d, (n + 1) * ROW)
    for cp in list(range(0xC0, 0x180)) + [0x218, 0x219, 0x21a, 0x21b, 0x1e9e]:
        if cp in glyphs: continue
        nfd = unicodedata.normalize('NFD', chr(cp))
        if len(nfd) != 2 or nfd[0] not in G: continue
        base, mark = nfd[0], ord(nfd[1])
        if mark not in ABOVE and mark not in BELOW: continue
        if base in 'ij' and mark in ABOVE: base = {'i': '\u0131', 'j': 'j'}[base]
        d, w = glyphs[ord(base)]; cols = w // ROW - 1
        shift = (cols - 5) // 2 if cols != 5 else 0
        if mark in ABOVE:
            top = max(y for _, y in d)
            extra = [(x + shift, top + 1 + y) for x, y in ABOVE[mark]]
        else: extra = [(x + shift, -y) for x, y in BELOW[mark]]
        lo = min(0, min(x for x, _ in extra)); hi = max(cols - 1, max(x for x, _ in extra))
        glyphs[cp] = ([(x - lo, y) for x, y in d + extra], (hi - lo + 2) * ROW)
    return glyphs


def pad(b): return b + b'\0' * (-len(b) % 4)


def font(glyphs):
    circle = []
    for i in range(16):
        a = math.pi * i / 8; r = DOT if i % 2 == 0 else DOT / math.cos(math.pi / 8)
        circle.append((round(DOT + r * math.cos(a)), round(DOT + r * math.sin(a)), i % 2 == 0))
    circle.reverse() # clockwise: filled
    def simple(contours):
        pts = [p for c in contours for p in c]; ends = []; n = 0
        for c in contours: n += len(c); ends.append(n - 1)
        xs = [p[0] for p in pts]; ys = [p[1] for p in pts]
        out = struct.pack('>hhhhh', len(contours), min(xs), min(ys), max(xs), max(ys)) + b''.join(struct.pack('>H', e) for e in ends) + struct.pack('>H', 0)
        out += bytes(1 if p[2] else 0 for p in pts); px = py = 0; a = b = b''
        for x, y, _ in pts: a += struct.pack('>h', x - px); b += struct.pack('>h', y - py); px, py = x, y
        return pad(out + a + b)
    missing = simple([[(50, 0, True), (50, 700, True), (450, 700, True), (450, 0, True)], [(100, 50, True), (400, 50, True), (400, 650, True), (100, 650, True)]])
    data = [missing, simple([circle])]; adv = [(500, 50), (ROW, 0)]; order = sorted(glyphs); most = 1
    for cp in order:
        d, w = glyphs[cp]
        if not d: data.append(b''); adv.append((w, 0)); continue
        d = sorted(d); most = max(most, len(d)); off = (ROW - 2 * DOT) // 2
        at = [(x * ROW + ROW // 2 + off, y * ROW + off) for x, y in d]
        g = struct.pack('>hhhhh', -1, min(p[0] for p in at), min(p[1] for p in at), max(p[0] for p in at) + 2 * DOT, max(p[1] for p in at) + 2 * DOT)
        for i, (x, y) in enumerate(at): g += struct.pack('>HHhh', 0x3 | (0x20 if i < len(at) - 1 else 0), 1, x, y)
        data.append(pad(g)); adv.append((w, min(p[0] for p in at)))
    loca = [0]
    for g in data: loca.append(loca[-1] + len(g))
    glyf = b''.join(data); n = len(data)
    # cmap format 4, one segment per run
    runs = []
    for i, cp in enumerate(order):
        if runs and cp == runs[-1][1] + 1: runs[-1][1] = cp
        else: runs.append([cp, cp, i + 2])
    runs.append([0xFFFF, 0xFFFF, None]); k = len(runs); p2 = 1 << (k.bit_length() - 1)
    sub = struct.pack('>HHHH', k * 2, p2 * 2, p2.bit_length() - 1, k * 2 - p2 * 2) + b''.join(struct.pack('>H', r[1]) for r in runs) + b'\0\0' + b''.join(struct.pack('>H', r[0]) for r in runs)
    sub += b''.join(struct.pack('>H', 1 if r[2] is None else (r[2] - r[0]) & 0xFFFF) for r in runs) + b'\0\0' * k
    sub = struct.pack('>HHH', 4, len(sub) + 6, 0) + sub
    cmap = struct.pack('>HHHHIHHI', 0, 2, 0, 3, 20, 3, 1, 20) + sub
    widest = max(a[0] for a in adv); stamp = 3880000000
    top = max((y + 1) * ROW for d, _ in glyphs.values() for _, y in d); low = min(y * ROW for d, _ in glyphs.values() for _, y in d)
    head = struct.pack('>IIIIHHqqhhhhHHhhh', 0x10000, 0x10000, 0, 0x5F0F3CF5, 3, 1000, stamp, stamp, 0, low, widest, top, 0, 8, 2, 1, 0)
    hhea = struct.pack('>IhhhHhhhhhhhhhhhH', 0x10000, ASC, DESC, 0, widest, 0, 0, widest, 1, 0, 0, 0, 0, 0, 0, 0, n)
    maxp = struct.pack('>IHHHHHHHHHHHHHH', 0x10000, n, 16, 2, most * 16, most, 1, 0, 0, 0, 0, 0, 0, most, 1)
    names = {0: 'Made for ONCE. Same licence as ONCE.', 1: 'ONCE Dot', 2: 'Regular', 3: 'ONCE Dot 1.0', 4: 'ONCE Dot', 5: 'Version 1.0', 6: 'OnceDot-Regular'}
    recs = b''; text = b''
    for i, s in names.items(): e = s.encode('utf-16-be'); recs += struct.pack('>HHHHHH', 3, 1, 0x409, i, len(e), len(text)); text += e
    name = struct.pack('>HHH', 0, len(names), 6 + 12 * len(names)) + recs + text
    os2 = struct.pack('>HhHHHhhhhhhhhhhh10sIIII4sHHHhhhHHIIhhHHH', 4, sum(a[0] for a in adv) // n, 400, 5, 0, 650, 600, 0, 75, 650, 600, 0, 350, 50, 300, 0, bytes(10),
                      0x7, 0, 0, 0, b'ONCE', 0x40, order[0], order[-1], ASC, DESC, 0, ASC, -DESC, 1, 0, 500, 700, 0, 32, 1)
    post = struct.pack('>IIhhIIIII', 0x30000, 0, -100, 50, 0, 0, 0, 0, 0)
    tables = {'OS/2': os2, 'cmap': cmap, 'glyf': glyf, 'head': head, 'hhea': hhea, 'hmtx': b''.join(struct.pack('>Hh', *a) for a in adv), 'loca': b''.join(struct.pack('>I', o) for o in loca), 'maxp': maxp, 'name': name, 'post': post}
    def total(b): return sum(struct.unpack('>%dI' % (len(pad(b)) // 4), pad(b))) & 0xFFFFFFFF
    t = len(tables); p2 = 1 << (t.bit_length() - 1); pos = 12 + 16 * t
    out = struct.pack('>IHHHH', 0x10000, t, p2 * 16, p2.bit_length() - 1, t * 16 - p2 * 16); body = b''
    for tag, b in sorted(tables.items()): out += struct.pack('>4sIII', tag.encode(), total(b), pos + len(body), len(b)); body += pad(b)
    out += body; at = out.index(struct.pack('>I', 0x5F0F3CF5)) - 4
    return out[:at] + struct.pack('>I', (0xB1B0AFBA - total(out)) & 0xFFFFFFFF) + out[at + 4:]


if __name__ == '__main__':
    g = build(); f = font(g); open(sys.argv[1], 'wb').write(f); print(len(g), 'letters,', len(f), 'bytes')
