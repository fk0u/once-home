#!/usr/bin/env python3
"""Turn an ART profile dump (`adb shell cmd package dump-profiles <pkg>`, then
/data/misc/profman/<pkg>-primary.prof.txt) into baseline-prof.txt rules.

Usage: art_profile_to_baseline.py <dump.prof.txt> <out baseline-prof.txt>
Hot/startup/post-startup flags are merged across the current and reference
profiles; framework classes (not in the APK) are dropped."""
import re, sys

PRIM = {'void': 'V', 'boolean': 'Z', 'byte': 'B', 'char': 'C', 'short': 'S',
        'int': 'I', 'long': 'J', 'float': 'F', 'double': 'D'}
FRAMEWORK = ('android.', 'java.', 'javax.', 'dalvik.', 'sun.', 'libcore.', 'org.json.',
             'org.xml.', 'org.w3c.', 'org.apache.http.', 'com.android.')
FLAG = {'hot methods:': 'H', 'startup methods:': 'S', 'post startup methods:': 'P'}

def desc(t):
    t = t.strip(); dims = 0
    while t.endswith('[]'): t = t[:-2]; dims += 1
    return '[' * dims + (PRIM.get(t) or 'L' + t.replace('.', '/') + ';')

def main(src, out):
    methods, classes, section = {}, set(), None
    for raw in open(src, encoding='utf-8', errors='replace'):
        line = raw.strip()
        if line in FLAG or line == 'classes:': section = line; continue
        if not raw.startswith('\t\t') or not line or section is None: continue
        if section == 'classes:':
            if not line.startswith(FRAMEWORK): classes.add(line)
            continue
        m = re.match(r'(\S+) (\S+)\.([^.(]+)\((.*?)\)\[', line)
        if not m: continue
        ret, cls, name, params = m.groups()
        if cls.startswith(FRAMEWORK): continue
        ps = ''.join(desc(p) for p in params.split(',') if p.strip())
        key = f"{desc(cls)}->{name}({ps}){desc(ret)}"
        methods.setdefault(key, set()).add(FLAG[section]); classes.add(cls)
    if not methods and not classes:
        sys.exit('nothing parsed: expected the `cmd package dump-profiles` text format '
                 '(tab-indented "hot methods:" / "classes:" sections), not profman rule output')
    order = 'HSP'
    lines = [''.join(f for f in order if f in fl) + k for k, fl in sorted(methods.items())]
    lines += [desc(c) for c in sorted(classes)]
    with open(out, 'w') as f:
        f.write('\n'.join(lines) + '\n')
    print(f'{len(methods)} methods, {len(classes)} classes -> {out}')

if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
