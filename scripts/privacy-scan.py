#!/usr/bin/env python3
"""Fails if a tracked file contains a spending total derived from the owner's real export.

Usage: python3 -I scripts/privacy-scan.py expenses-data.csv

The export is git-ignored and only exists on the owner's machine. Monthly, yearly, per-category and
lifetime totals are computed from it at run time (nothing derived is stored), then searched for in
every tracked text file in the usual spellings (1,234,567 / 1_234_567 / 1234567 / 1,23,45,678 and the
paisa forms). Only file:line is printed, never the value. Round amounts (two significant digits or
fewer, such as 10,000) are too common to point at anyone and are skipped.
"""
import collections
import csv
import re
import subprocess
import sys
from decimal import Decimal, InvalidOperation

BINARY = (".png", ".jpg", ".jpeg", ".webp", ".jar", ".ttf", ".otf", ".rozbudget", ".keystore", ".jks")


def totals(path):
    by_month, by_year, by_category = collections.Counter(), collections.Counter(), collections.Counter()
    lifetime = Decimal(0)
    with open(path, encoding="utf-8-sig", newline="") as f:
        for row in csv.DictReader(f, delimiter=";"):
            if (row.get("type") or "").strip().lower().startswith("income"):
                continue
            try:
                amount = abs(Decimal((row.get("amount") or "").replace(",", "")))
            except InvalidOperation:
                continue
            date = row.get("date") or ""
            by_month[date[:7]] += amount
            by_year[date[:4]] += amount
            by_category[row.get("category") or ""] += amount
            lifetime += amount
    values = {int(v) for c in (by_month, by_year, by_category) for v in c.values()} | {int(lifetime)}
    return {v for v in values if v >= 1_000 and len(str(v).rstrip("0")) > 2}


def spellings(n):
    s = str(n)
    south_asian, rest = s[-3:], s[:-3]
    while rest:
        south_asian, rest = rest[-2:] + "," + south_asian, rest[:-2]
    return {s, f"{n:,}", f"{n:_}", south_asian, str(n * 100), f"{n * 100:_}"}


def main():
    patterns = set()
    for n in totals(sys.argv[1]):
        patterns |= spellings(n)
    regex = re.compile(r"(?<![\d_,.])(" + "|".join(sorted(map(re.escape, patterns), key=len, reverse=True)) + r")(?![\d_,])")
    files = subprocess.run(["git", "ls-files"], capture_output=True, text=True, check=True).stdout.splitlines()
    hits = []
    for name in files:
        if name.lower().endswith(BINARY):
            continue
        try:
            with open(name, encoding="utf-8") as f:
                for number, line in enumerate(f, 1):
                    if regex.search(line):
                        hits.append(f"{name}:{number}")
        except (UnicodeDecodeError, FileNotFoundError, IsADirectoryError):
            continue
    if hits:
        print("FAIL: tracked files contain totals from the real export (values not shown):", file=sys.stderr)
        print("\n".join(hits), file=sys.stderr)
        sys.exit(1)
    print(f"no real totals in {len(files)} tracked files")


if __name__ == "__main__":
    main()
