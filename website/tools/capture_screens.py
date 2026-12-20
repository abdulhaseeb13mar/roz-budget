#!/usr/bin/env python3
"""Drives the app on the test emulator and saves the website's screenshots as PNGs.

Run it through capture-screens.sh (emulator guard, WebP conversion). Usage:
  capture_screens.py <package> <raw-dir>

Needs an installed build with data. FRESH=1 first clears the app, captures Welcome and, for a bench
build, loads the made-up bench data (BenchSeedActivity). SET_CLOCK=1 (default) sets the emulator's
clock to 9:30 pm today so the status bar, the Add screen's time and today's entries agree; the clock
and night mode are put back afterwards.

Controls are found by their labels (uiautomator dump), and cards are scrolled to a target height by
measuring where they are, so small layout changes don't break it. If a label changes in the app,
update it here. Known limit: backup-dark (Drive connected) can't be shot live without a Google
account on the emulator; capture-screens.sh builds it from the Roborazzi golden instead.
"""
import datetime
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

SERIAL = os.environ.get("ANDROID_SERIAL", "")
if not SERIAL.startswith("emulator-"):
    sys.exit(f"Refusing to run on a non-emulator device: {SERIAL!r}")

PKG = sys.argv[1] if len(sys.argv) > 1 else "app.rozbudget.bench"
RAW = sys.argv[2] if len(sys.argv) > 2 else "."
MAIN = f"{PKG}/app.rozbudget.MainActivity"
SEED = f"{PKG}/app.rozbudget.bench.BenchSeedActivity"
FRESH = os.environ.get("FRESH") == "1"
SET_CLOCK = os.environ.get("SET_CLOCK", "1") == "1"
# SEED_CURRENCY=USD loads the bench data in US dollars (store screenshots); AMOUNT_KEYS are the
# keypad labels typed on Add expense, comma-separated.
SEED_CURRENCY = os.environ.get("SEED_CURRENCY", "")
AMOUNT_KEYS = os.environ.get("AMOUNT_KEYS", "4,5,0,Plus; long press for minus,1,2,0").split(",")
BOUNDS = re.compile(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]")


def adb(*args, text=True):
    out = subprocess.run(["adb", "-s", SERIAL, *args], capture_output=True, text=text, check=False)
    return out.stdout


def nodes():
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        raw = adb("exec-out", "cat", "/sdcard/ui.xml", text=False)
        try:
            return list(ET.fromstring(raw).iter("node"))
        except ET.ParseError:
            time.sleep(0.6)
    return []


def bounds(node):
    m = BOUNDS.match(node.get("bounds", ""))
    return tuple(int(v) for v in m.groups()) if m else None


def find(label, exact=True, left_max=None, below=-1):
    for n in nodes():
        text, desc = n.get("text") or "", n.get("content-desc") or ""
        hit = (label in (text, desc)) if exact else (label in text or label in desc)
        b = bounds(n)
        if hit and b and b[1] > below and (left_max is None or b[0] <= left_max):
            return b
    return None


def wait(label, timeout=25, exact=False):
    end = time.time() + timeout
    while time.time() < end:
        b = find(label, exact=exact)
        if b:
            return b
        time.sleep(0.7)
    raise SystemExit(f"Timed out waiting for {label!r}")


def tap_at(b):
    adb("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(0.5)


def tap(label, exact=True, wait_after=1.5, **kw):
    b = find(label, exact=exact, **kw)
    if not b:
        raise SystemExit(f"Not on screen: {label!r}")
    tap_at(b)
    time.sleep(wait_after)


def swipe(y_from, y_to, ms=1500):
    adb("shell", "input", "swipe", "540", str(y_from), "540", str(y_to), str(ms))
    time.sleep(1.2)


def scroll_to(label, top, left_max=200, tries=14, below=True):
    """Scrolls until the node labelled `label` starts at about y=top. `below`: where to look for it."""
    for _ in range(tries):
        b = find(label, left_max=left_max)
        if b is None:
            swipe(1850, 950) if below else swipe(950, 1850)
            continue
        delta = b[1] - top
        if abs(delta) <= 30:
            return b
        dist = min(abs(delta), 850)
        dist += 32 if dist < 250 else 0  # touch slop eats the start of short swipes
        if delta > 0:
            swipe(1800, 1800 - dist)
        else:
            swipe(800, 800 + dist)
    raise SystemExit(f"Could not scroll {label!r} to y={top}")


def shot(name):
    with open(os.path.join(RAW, f"{name}.png"), "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", text=False))
    print("captured", name)


def night(on):
    adb("shell", "cmd", "uimode", "night", "yes" if on else "no")
    time.sleep(3)


def launch():
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-W", "-n", MAIN)
    time.sleep(2.5)


def demo(on):
    d = ["shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command"]
    if not on:
        adb(*d, "exit")
        return
    adb("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
    adb(*d, "enter")
    adb(*d, "clock", "-e", "hhmm", "2130")
    adb(*d, "battery", "-e", "level", "100", "-e", "plugged", "false", "-e", "powersave", "false")
    adb(*d, "network", "-e", "wifi", "show", "-e", "level", "4", "-e", "fully", "true")
    adb(*d, "network", "-e", "mobile", "hide")
    adb(*d, "notifications", "-e", "visible", "false")


def set_clock():
    """Sets the emulator's clock to 21:30 today (its own time zone). Returns the auto_time value to restore."""
    auto = adb("shell", "settings", "get", "global", "auto_time").strip()
    day = adb("shell", "date", "+%Y-%m-%d").strip()
    zone = adb("shell", "date", "+%z").strip()  # e.g. +0500
    tz = datetime.timezone(datetime.timedelta(hours=int(zone[:3]), minutes=int(zone[0] + zone[3:])))
    at = datetime.datetime.fromisoformat(day).replace(hour=21, minute=30, tzinfo=tz)
    adb("shell", "settings", "put", "global", "auto_time", "0")
    adb("shell", "cmd", "alarm", "set-time", str(int(at.timestamp() * 1000)))
    return auto


def restore_clock(auto):
    adb("shell", "cmd", "alarm", "set-time", str(int(time.time() * 1000)))
    adb("shell", "settings", "put", "global", "auto_time", auto or "1")


def seed():
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", SEED, *(["--es", "currency", SEED_CURRENCY] if SEED_CURRENCY else []))
    for _ in range(90):
        if "seeded" in adb("logcat", "-d", "-s", "BenchSeed:I"):
            print("seeded")
            return
        time.sleep(2)
    raise SystemExit("Bench seeding did not finish")


def main():
    os.makedirs(RAW, exist_ok=True)
    night_before = "night mode: yes" in adb("shell", "cmd", "uimode", "night").lower()
    auto = set_clock() if SET_CLOCK else None
    demo(True)
    night(True)
    try:
        if FRESH:
            adb("shell", "pm", "clear", PKG)
            launch()
            wait("Start fresh")
            shot("welcome-dark")
            if PKG.endswith(".bench"):
                seed()
        launch()
        wait("Explore", exact=True)

        # Home, both themes, same content (they feed the light/dark slider).
        shot("home-dark")
        night(False)
        shot("home-light")
        night(True)

        # Add expense: 450 + 120 on the keypad (AMOUNT_KEYS), then the first suggestion.
        tap("Add expense")
        wait("Suggested", exact=True)
        for key in AMOUNT_KEYS:
            tap(key, wait_after=0.2)
        time.sleep(1)
        suggested = find("Suggested")
        chips = [bounds(n) for n in nodes() if (n.get("text") or "").strip()]
        first = min((b for b in chips if b and b[1] > suggested[3] and b[0] < 200), key=lambda b: (b[1], b[0]))
        tap_at(first)
        time.sleep(1.5)
        shot("add-dark")
        night(False)
        shot("add-light")
        night(True)
        launch()  # drops the unsaved draft

        # Explore: this month's list, this year by month, filters.
        tap("Explore")
        tap("This month", left_max=150)  # the chip, not the period's subtitle
        shot("explore-list-dark")
        tap("This year")
        tap("Month")
        wait("Average")
        shot("explore-totals-dark")
        tap("Filters")
        wait("Show results", exact=True)
        shot("explore-filters-dark")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)

        # Insights for this month.
        tap("Insights")
        tap("This month", left_max=150)
        wait("Overview", exact=True)
        shot("insights-overview-dark")
        night(False)
        shot("insights-overview-light")
        night(True)
        scroll_to("Spending pace", 330)
        shot("insights-pace-dark")
        scroll_to("Categories", 360, left_max=120)
        shot("insights-categories-dark")
        tap("Food & Drinks", left_max=220)  # a group's page also splits it by category
        wait("Average expense", exact=True)
        shot("category-detail-dark")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)
        scroll_to("Trend", 340)
        shot("insights-trend-dark")
        scroll_to("Patterns", 348)
        shot("insights-patterns-dark")
        tap("Compare two periods")
        wait("Same number of days", exact=True)
        shot("compare-dark")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)
        tap("Months by year")
        wait("Total", exact=True)
        time.sleep(1)
        shot("months-by-year-dark")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)

        # Settings, Categories, Backup & restore (not connected).
        tap("Home")
        tap("Settings")
        wait("Appearance", exact=True)
        shot("settings-dark")
        scroll_to("Categories", 1200, left_max=200)
        tap("Categories", left_max=200)
        wait("All time", exact=True)
        tap("All time")
        shot("categories-dark")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
        time.sleep(1.5)
        scroll_to("Backup & restore", 1651, left_max=200)
        tap("Backup & restore", left_max=200)
        wait("Backup files", exact=True)
        shot("backup-off-dark")
        adb("shell", "input", "keyevent", "KEYCODE_BACK")
    finally:
        night(night_before)
        demo(False)
        if auto is not None:
            restore_clock(auto)


if __name__ == "__main__":
    main()
