#!/usr/bin/env python3
"""Extract the Fc packet map from JADX sources, naming-agnostic:
JADX CLI renames short packages (kd -> p150kd), so match the byte-pair
constructor shape `new <...yd.a|a>((byte) CMD, (byte) KEY` and td.a
subclasses by suffix `td.a`."""
import collections
import pathlib
import re
import sys

src = pathlib.Path(sys.argv[1])
out = pathlib.Path(sys.argv[2])

P1 = re.compile(r"new\s+[\w.]*yd\.a\(\s*\(byte\)\s*(-?\d+)\s*,\s*\(byte\)\s*(-?\d+)")
P2 = re.compile(r"new\s+a\(\s*\(byte\)\s*(-?\d+)\s*,\s*\(byte\)\s*(-?\d+)")
P_ANY = re.compile(r"new\s+(?:[\w.]*yd\.a|a)\(")
PAT_SUB = re.compile(r"class\s+\w+\s+extends\s+[\w.]*td\.a\b")
PAT_FD = re.compile(r"public final\s+[\w.]+\s+([fd])\(\)\s*\{(.{0,500}?)\n\s*\}", re.S)
PAT_PKTCLASS = re.compile(r"(?:^|/)p?\d*yd/a\.java$")

occ = collections.defaultdict(list)
nonlit = []
subs = []
pktclass = []
total_any = 0
total_p2 = 0

for p in sorted(src.rglob("*.java")):
    text = p.read_text(errors="ignore")
    rel = str(p.relative_to(src))
    if PAT_PKTCLASS.search(rel):
        pktclass.append(rel)
    total_any += len(P_ANY.findall(text))
    seen_spans = []
    for pat, is_p2 in ((P1, False), (P2, True)):
        for m in pat.finditer(text):
            if any(m.start() >= s and m.start() < e for s, e in seen_spans):
                continue
            seen_spans.append((m.start(), m.end()))
            if is_p2:
                total_p2 += 1
            line = text[: m.start()].count("\n") + 1
            snip = " ".join(text[m.start() : m.start() + 180].split())
            key = (int(m.group(1)) & 0xFF, int(m.group(2)) & 0xFF)
            occ[key].append(f"{rel}:{line} {snip}")
    if PAT_SUB.search(text):
        bodies = []
        for m in PAT_FD.finditer(text):
            bodies.append(f"{m.group(1)}()=" + " ".join(m.group(2).split())[:240])
        if bodies:
            subs.append(f"{rel} :: " + " || ".join(bodies))
    if len(nonlit) < 40:
        for m in P_ANY.finditer(text):
            window = text[m.start() : m.start() + 140]
            if P1.match(text, m.start()) or P2.match(text, m.start()):
                continue
            line = text[: m.start()].count("\n") + 1
            nonlit.append(f"{rel}:{line} " + " ".join(window.split()))

lines = []
lines.append(f"total packet-like constructions: {total_any} (simple-name-a matches: {total_p2})")
lines.append(f"distinct literal (cmd,key) pairs: {len(occ)}")
lines.append(f"packet class files: {pktclass}")
lines.append("")
lines.append("== literal packet map (cmd,key) count ==")
for (cmd, key) in sorted(occ):
    lines.append(f"cmd={cmd} key={key} (0x{key:02x}) n={len(occ[(cmd, key)])}")
lines.append("")
lines.append("== literal constructions (examples per pair, max 10) ==")
for (cmd, key) in sorted(occ):
    lines.append(f"-- cmd={cmd} key={key}")
    for ex in occ[(cmd, key)][:10]:
        lines.append("  " + ex[:240])
lines.append("")
lines.append("== td.a subclasses with f()/d() packets ==")
for s in subs:
    lines.append(s[:400])
lines.append("")
lines.append("== non-literal packet examples ==")
for s in nonlit[:40]:
    lines.append(s[:240])

lines.append("")
lines.append("== dump: be operation sources ==")
for relname in [
    "p026be/s.java", "p026be/t.java", "p026be/u.java", "p026be/v.java",
    "p026be/i.java", "p026be/j.java", "Hd/s.java", "Hd/u.java", "Hd/A.java",
    "p334x9/b.java",
]:
    fp = src / relname
    if fp.exists():
        txt = fp.read_text(errors="ignore")
        lines.append(f"--- {relname} ({len(txt)} chars) ---")
        lines.append(txt[:14000])
lines.append("")
lines.append("== importers of be.s/t/u/v/i/j ==")
for cls in ["s", "t", "u", "v", "i", "j"]:
    needle = f"import p026be.{cls};"
    hits = []
    for p in sorted(src.rglob("*.java")):
        if needle in p.read_text(errors="ignore"):
            hits.append(str(p.relative_to(src)))
        if len(hits) >= 25:
            break
    lines.append(f"be.{cls}: {hits}")

lines.append("")
lines.append("== callers: new p026be.v( / new p026be.t( ==")
for cls in ["v", "t"]:
    pat = re.compile(r"p026be\." + cls + r"\s*\(")
    hits = []
    for p in sorted(src.rglob("*.java")):
        text = p.read_text(errors="ignore")
        for m in pat.finditer(text):
            line = text[: m.start()].count("\n") + 1
            snip = " ".join(text[max(0, m.start() - 160) : m.start() + 200].split())
            hits.append(f"{p.relative_to(src)}:{line} ...{snip}")
        if len(hits) >= 25:
            break
    lines.append(f"-- be.{cls} constructions ({len(hits)}) --")
    lines.extend("  " + h[:360] for h in hits[:25])

out.write_text("\n".join(lines) + "\n")
print(f"wrote {out} pairs={len(occ)} subs={len(subs)} any={total_any} p2={total_p2}")
