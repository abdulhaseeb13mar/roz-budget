#!/usr/bin/env python3
"""Line coverage per module from Kover XML reports (run scripts/verify.sh --coverage first)."""
import glob
import xml.etree.ElementTree as ET

rows = []
for path in sorted(glob.glob("**/build/reports/kover/report*.xml", recursive=True)):
    module = path.split("/build/")[0]
    root = ET.parse(path).getroot()
    line = next((c for c in root.findall("counter") if c.get("type") == "LINE"), None)
    if line is None:
        continue
    covered, missed = int(line.get("covered")), int(line.get("missed"))
    total = covered + missed
    rows.append((module, covered, total))
    print(f"{module:<28} {100.0 * covered / total:6.1f}%  ({covered}/{total} lines)")
if rows:
    c = sum(r[1] for r in rows)
    t = sum(r[2] for r in rows)
    print(f"{'TOTAL':<28} {100.0 * c / t:6.1f}%  ({c}/{t} lines)")
else:
    print("No Kover reports found")
