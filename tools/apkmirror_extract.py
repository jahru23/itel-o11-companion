#!/usr/bin/env python3
"""Print the direct .apk/.apkm file URL from a saved APKMirror download page."""
import re
import sys

html = open(sys.argv[1], encoding="utf-8", errors="ignore").read()
links = re.findall(r'href="([^"]+\.(?:apkm|apk)[^"]*)"', html)
links = [l.replace("&amp;", "&") for l in links]
preferred = [l for l in links if "wp-content/uploads" in l] or links
if not preferred:
    sys.exit("no apk/apkm link found in page")
print(preferred[0])
