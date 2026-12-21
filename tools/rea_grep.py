#!/usr/bin/env python3
"""Lightweight REA batch analysis over JADX-decompiled sources.

Runs in GitHub Actions (or locally) on a decompiled tree and emits a JSON
summary: package file counts, files containing UUID literals, and files
touching Bluetooth GATT APIs. It never uploads source files by itself.
"""
import json
import re
import sys
from collections import Counter
from pathlib import Path

UUID_RE = re.compile(
    r"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
)
KEYWORDS = ["BluetoothGatt", "writeCharacteristic", "setCharacteristicNotification", "fromString"]


def main() -> int:
    if len(sys.argv) < 3:
        print("usage: rea_grep.py <sources-dir> <out-json>")
        return 2
    root = Path(sys.argv[1])
    out_path = Path(sys.argv[2])

    package_counts: Counter = Counter()
    uuid_files: dict[str, list[str]] = {}
    keyword_files: dict[str, list[str]] = {k: [] for k in KEYWORDS}
    total_files = 0

    for path in root.rglob("*.java"):
        total_files += 1
        rel = path.relative_to(root)
        package_counts[rel.parts[0] if rel.parts else ""] += 1
        try:
            text = path.read_text(errors="ignore")
        except OSError:
            continue
        for uuid in set(m.lower() for m in UUID_RE.findall(text)):
            uuid_files.setdefault(uuid, []).append(str(rel))
        for kw in KEYWORDS:
            if kw in text and len(keyword_files[kw]) < 50:
                keyword_files[kw].append(str(rel))

    summary = {
        "total_java_files": total_files,
        "top_level_package_file_counts": dict(package_counts.most_common(40)),
        "uuid_literal_files": {
            uuid: files[:20] for uuid, files in sorted(uuid_files.items())
        },
        "keyword_files": keyword_files,
    }
    out_path.parent.mkdir(parents=True, exist_ok=True)
    out_path.write_text(json.dumps(summary, indent=2, sort_keys=True))
    print(f"files={total_files} distinct_uuid_literals={len(uuid_files)}")
    print(f"wrote {out_path}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
