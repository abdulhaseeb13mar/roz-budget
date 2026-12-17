#!/usr/bin/env python3 -I
"""Summarise JUnit XML results under a directory: python3 -I scripts/test-summary.py [root]"""
import glob, os, sys, xml.etree.ElementTree as ET
root = sys.argv[1] if len(sys.argv) > 1 else "."
t = f = e = s = 0
for p in sorted(glob.glob(os.path.join(root, "**/build/test-results/**/*.xml"), recursive=True)):
    r = ET.parse(p).getroot()
    t += int(r.get("tests")); f += int(r.get("failures")); e += int(r.get("errors")); s += int(r.get("skipped"))
    bad = int(r.get("failures")) + int(r.get("errors"))
    print(f"{'FAIL' if bad else 'ok  '} {r.get('name').split('.')[-1]:40} {r.get('tests'):>4} tests {float(r.get('time')):7.2f}s")
print(f"TOTAL {t} tests, {f} failures, {e} errors, {s} skipped")
