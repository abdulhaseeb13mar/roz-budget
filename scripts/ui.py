#!/usr/bin/env python3
"""Tiny adb UI driver for on-device checks (no test APK needed).

  scripts/ui.py tap "Start fresh"             tap the first node whose text/desc contains the string
  scripts/ui.py tapx "Save"                   exact text/desc match
  scripts/ui.py wait "records verified" 60    wait until text appears (seconds)
  scripts/ui.py dump                           print visible texts
  scripts/ui.py shot out.png                  screenshot

Uses `uiautomator dump`; works on any screen including the system file picker.
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

ADB = ["adb"]


def sh(*args, capture=True):
    return subprocess.run(ADB + list(args), capture_output=capture, text=capture, check=False)


def nodes():
    for _ in range(3):
        sh("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        out = subprocess.run(ADB + ["exec-out", "cat", "/sdcard/ui.xml"], capture_output=True, check=False).stdout
        try:
            root = ET.fromstring(out)
            return list(root.iter("node"))
        except ET.ParseError:
            time.sleep(0.5)
    return []


def label(n):
    return (n.get("text") or "") + " | " + (n.get("content-desc") or "")


def center(n):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(text, exact=False):
    for n in nodes():
        t, d = n.get("text") or "", n.get("content-desc") or ""
        if (exact and text in (t, d)) or (not exact and (text in t or text in d)):
            return n
    return None


def main():
    cmd, *rest = sys.argv[1:]
    if cmd in ("tap", "tapx"):
        n = find(rest[0], exact=cmd == "tapx")
        if n is None:
            print(f"NOT FOUND: {rest[0]}")
            sys.exit(1)
        x, y = center(n)
        sh("shell", "input", "tap", str(x), str(y))
        print(f"tapped {rest[0]!r} at {x},{y}")
    elif cmd == "wait":
        deadline = time.time() + float(rest[1] if len(rest) > 1 else 20)
        while time.time() < deadline:
            if find(rest[0]) is not None:
                print(f"found {rest[0]!r}")
                return
            time.sleep(1)
        print(f"TIMEOUT waiting for {rest[0]!r}")
        sys.exit(1)
    elif cmd == "dump":
        for n in nodes():
            if (n.get("text") or n.get("content-desc")):
                print(label(n), n.get("bounds"))
    elif cmd == "shot":
        with open(rest[0], "wb") as f:
            f.write(subprocess.run(ADB + ["exec-out", "screencap", "-p"], capture_output=True, check=False).stdout)
        print(f"saved {rest[0]}")
    else:
        print(__doc__)
        sys.exit(2)


if __name__ == "__main__":
    main()
