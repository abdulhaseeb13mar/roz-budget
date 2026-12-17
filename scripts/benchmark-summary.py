#!/usr/bin/env python3
"""Prints min/median/max for every metric in macrobenchmark JSON results under a directory."""
import glob
import json
import os
import sys

root = sys.argv[1] if len(sys.argv) > 1 else "benchmark/build"
files = glob.glob(os.path.join(root, "**", "*benchmarkData.json"), recursive=True)
if not files:
    print(f"No benchmark results under {root}")
    sys.exit(1)
for path in files:
    data = json.load(open(path))
    for b in data.get("benchmarks", []):
        print(b["name"])
        for metric, v in sorted(b.get("metrics", {}).items()):
            print(f"  {metric:<32} min {v['minimum']:>9.1f}  median {v['median']:>9.1f}  max {v['maximum']:>9.1f}")
        for metric, v in sorted(b.get("sampledMetrics", {}).items()):
            print(f"  {metric:<32} P50 {v.get('P50', 0):>9.1f}  P90 {v.get('P90', 0):>9.1f}  P99 {v.get('P99', 0):>9.1f}")
