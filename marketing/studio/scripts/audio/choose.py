"""Picks the best reading, cuts it into lines and times every word. Usage: choose.py <film> [--report]

Whole acts come first, because one breath through several lines keeps the voice and the flow the same. A reading wins on
what a listener needs: the right words, the same narrator throughout, clean sound and a lively pitch. The table shows
every line of every reading; to overrule the choice, put "use": {"<line>": "<take>-<seed>"} in script.json. Lines that
were not recorded again stay as they are. A bar in a line's text (" | ") is a place where the film may stretch or shorten
the pause.
Writes public/audio/<film>/<line>.flac and src/films/<film>/vo.json.
"""
import json, pathlib, re, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
import numpy as np
import soundfile as sf
from engine import STUDIO, align, aloud, transcribe, voice_of, wanted
from measure import mos, pitch, speaker, voice_stats

NUM = {"9.99": "nine ninety nine", "99": "ninety nine", "9": "nine", "0": "zero", "1": "one", "2": "two", "3": "three", "4": "four", "5": "five",
       "9th": "ninth", "11": "eleven", "47": "forty seven", "70": "seventy", "400": "four hundred"}
HOP = 0.002  # seconds between envelope points


def words_of(s):
    s = s.lower().replace("’", "'").replace("$400", "400 dollars").replace("$", "").replace("%", " percent").replace("p.m", "pm")
    s = re.sub(r"\d+\.\d+|\d+th|\d+", lambda m: " " + NUM.get(m.group(), m.group()) + " ", s)
    s = re.sub(r"\b(rohz|roz|rose|rows|roads|roast|ros|ross|raw's|roge|rhodes|rohs)\b", "roz", s)
    return re.findall(r"[a-z']+", s.replace("-", " "))


def distance(a, b):
    d = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        p, d[0] = d[0], i
        for j, y in enumerate(b, 1):
            p, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, p + (x != y))
    return d[-1]


def loudness(x, sr):
    """The envelope every 2 ms, in dB below the voice's own level."""
    h, n = int(HOP * sr), int(0.012 * sr)
    frames = np.lib.stride_tricks.sliding_window_view(np.pad(x, (n // 2, n)), n)[::h]
    level = 10 * np.log10((frames**2).mean(1) + 1e-10)
    return level - np.percentile(level, 95)


def refine(x, sr, rough):
    """From the aligner's estimate to the moment itself. Next to a pause the sound shows exactly where a word begins or
    ends; inside running speech the estimate stands. Also returns the quietest point before each word, the place to cut."""
    level = loudness(x, sr)
    n = len(level)
    at = lambda t: int(np.clip(round(t / HOP), 0, n - 1))
    # The aligner rounds down to its steps, on average by 30 ms. Checked against 22 words that follow a pause.
    starts, ends = [max(0.0, r[0] + 0.03) for r in rough], [min(len(x) / sr, r[1] + 0.03) for r in rough]
    for i in range(len(rough)):
        if i == 0 or starts[i] - ends[i - 1] > 0.05:
            w = range(at(starts[i] - 0.045), at(starts[i] + 0.045))
            rise = [j for j in w if level[j] < -34 <= level[j + 1]]
            if rise:
                starts[i] = rise[-1] * HOP + HOP
        following = starts[i + 1] if i + 1 < len(rough) else len(x) / sr
        if following - ends[i] > 0.05:
            loud = [j for j in range(at(ends[i] - 0.12), at(min(following - 0.03, ends[i] + 0.25))) if level[j] > -36]
            if loud:
                ends[i] = loud[-1] * HOP
    cuts, depth = [0.0], [-99.0]
    for i in range(1, len(rough)):
        lo, hi = at(min(ends[i - 1], starts[i]) - 0.05), at(starts[i] - 0.004)
        smooth = np.convolve(level, np.ones(9) / 9, "same")[lo : hi + 1]
        # The latest of the quiet moments, so that a breath stays with the pause and not with the word.
        quiet = np.where(smooth <= smooth.min() + 4)[0]
        cuts.append((lo + int(quiet[-1])) * HOP)
        depth.append(float(smooth.min()))
    return starts, ends, cuts + [len(x) / sr], depth


def study(w, take, text, raw, ref):
    """Everything there is to know about one recording. Slow, so it is kept next to the file."""
    memo = raw / f"{w.stem}.facts.json"
    if memo.exists() and memo.stat().st_mtime > w.stat().st_mtime:
        facts = json.loads(memo.read_text())
        if facts["heard"] is not None and facts["say"] == take["say"] and "cuts" in facts:
            return facts
    x, sr = sf.read(w, dtype="float64")
    x = x if x.ndim == 1 else x.mean(1)
    heard = transcribe([w], raw)[w.stem]
    want = words_of(take["say"])
    s, q, (f0, spread) = voice_stats(w), mos(w), pitch(w)
    rough = align(w, aloud(take["say"]).replace("...", "."), raw)
    tokens = [(lid, tk) for lid in take["lines"] for tk in text[lid].split()]
    assert len(rough) == len(tokens), (w.stem, len(rough), tokens)
    starts, ends, cuts, depth = refine(x, sr, rough)
    lines, k = {}, 0
    for lid in take["lines"]:
        n = len(text[lid].split())
        a, b = max(0, starts[k] - 0.03), min(len(x) / sr, ends[k + n - 1] + 0.05)
        part = raw / f"{w.stem}.part.wav"
        sf.write(part, x[int(a * sr) : int(b * sr)], sr)
        lines[lid] = {"like": round(float(speaker(part) @ ref), 2), "pitch": pitch(part)[0], "lufs": voice_stats(part)["lufs"], "from": round(starts[k], 2), "to": round(ends[k + n - 1], 2)}
        part.unlink()
        k += n
    facts = {
        "say": take["say"], "heard": heard, "err": None if heard is None else round(distance(want, words_of(heard)) / len(want), 3),
        "like": round(float(speaker(w) @ ref), 2), "ovr": q["ovr"], "sig": q["sig"], "peak": s["peak"], "f0": f0, "spread": spread,
        "pace": round(len(want) / max(0.3, s["end"] - s["start"]), 2), "starts": starts, "ends": ends, "cuts": cuts, "depth": depth, "lines": lines,
    }
    facts["score"] = round(q["ovr"] + 1.5 * facts["like"] + min(spread, 14) * 0.03 - (facts["err"] or 0) * 6 - (0.5 if s["peak"] > 0.985 else 0), 2)
    memo.write_text(json.dumps(facts))
    return facts


def main(film, report_only):
    script = json.loads((STUDIO / f"src/films/{film}/script.json").read_text())
    raw = STUDIO / "out/voice" / film
    text = {l["id"]: l["text"].replace(" | ", " ") for l in script["lines"]}
    bars = {l["id"]: np.cumsum([len(part.split()) for part in l["text"].split(" | ")])[:-1].tolist() for l in script["lines"]}
    refs = {v: speaker(STUDIO / f"voices/{v}.flac") for v in {voice_of(script, t) for t in script["takes"]}}
    source, best, use = {}, {}, script.get("use", {})
    timings = STUDIO / f"src/films/{film}/vo.json"
    current = {l["id"]: l for l in json.loads(timings.read_text())} if timings.exists() else {}
    said = lambda stem: (raw / f"{stem}.said.txt").read_text() if (raw / f"{stem}.said.txt").exists() else None
    readings = [(take, w) for take in script["takes"] for w in sorted(raw.glob(f"{take['id']}-*.wav")) if said(w.stem) == wanted(script, take)]
    # Once every line is settled in "use", there is nothing left to compare.
    if not report_only and set(use) == set(text) and set(use.values()) <= {w.stem for _, w in readings}:
        readings = [(take, w) for take, w in readings if w.stem in use.values()]
    for take in script["takes"]:
        for w in [w for t, w in readings if t is take]:
            f = study(w, take, text, raw, refs[voice_of(script, take)])
            print(f"{w.stem:6} score {f['score']:.2f}  err {f['err']}  like {f['like']}  clean {f['ovr']}  pitch {f['f0']:.0f} +-{f['spread']}  pace {f['pace']}  | {f['heard']}")
            print("       " + "  ".join(f"{k} {v['to'] - v['from']:.2f}s {v['pitch']:.0f}Hz {v['like']}" for k, v in f["lines"].items()), flush=True)
            for lid in take["lines"]:
                source.setdefault(lid, {})[w.stem] = (w, take, f)
                rank = (bool(take.get("act")), f["score"])
                if lid not in best or rank > best[lid][0]:
                    best[lid] = (rank, w.stem)
    chosen = {}
    for lid in text:
        if use.get(lid) in source.get(lid, {}):
            chosen[lid] = use[lid]
        elif lid in best:
            chosen[lid] = best[lid][1]
        elif current.get(lid, {}).get("text") == text[lid]:
            chosen[lid] = "as it is"
        else:
            raise SystemExit(f"Nobody has read \"{lid}\" yet: record its passage first.")
    print("->", chosen)
    if report_only:
        return
    lines = []
    for lid, stem in chosen.items():
        if stem == "as it is":
            lines.append(current[lid])
            continue
        w, take, f = source[lid][stem]
        x, sr = sf.read(w, dtype="float64")
        x = x if x.ndim == 1 else x.mean(1)
        starts, ends, cuts, depth = f["starts"], f["ends"], f["cuts"], f["depth"]
        toks = text[lid].split()
        k, n = sum(len(text[i].split()) for i in take["lines"][: take["lines"].index(lid)]), len(toks)
        first = [k] + [k + i for i in bars[lid]] + [k + n]
        loud_cuts = [toks[i - k] for i in first[1:-1] if depth[i] > -20]
        if loud_cuts:
            print(f"   note: {stem} runs through the bar before {loud_cuts}; listen to that cut or pick another take")
        a = max(cuts[k], starts[k] - 0.07)
        b = min(cuts[k + n], ends[k + n - 1] + 0.35)
        phrases = []
        for p, q in zip(first, first[1:]):
            pa, pb = max(cuts[p], starts[p] - 0.07), min(cuts[q], ends[q - 1] + 0.35)
            phrases.append({"from": p - k, "to": q - k, "a": round(max(0.0, pa - a), 3), "b": round(pb - a, 3)})
        seg = x[int(a * sr) : int(b * sr)]
        out = STUDIO / f"public/audio/{film}"
        out.mkdir(parents=True, exist_ok=True)
        sf.write(out / f"{lid}.flac", seg, sr, subtype="PCM_24")
        lines.append({"id": lid, "text": text[lid], "dur": round(len(seg) / sr, 3), "phrases": phrases,
                      "words": [{"w": tk, "s": round(starts[k + i] - a, 3), "e": round(ends[k + i] - a, 3)} for i, tk in enumerate(toks)]})
    timings.write_text(json.dumps(lines, indent=1) + "\n")
    for l in lines:
        print(f"{l['id']:9} {l['dur']:5.2f}s ", " | ".join(" ".join(f"{w['w']}@{w['s']:.2f}" for w in l["words"][p["from"] : p["to"]]) + f" ({l['words'][p['to'] - 1]['e']:.2f})" for p in l["phrases"]))
    print("speech", round(sum(l["dur"] for l in lines), 1), "s")


if __name__ == "__main__":
    main(sys.argv[1], "--report" in sys.argv)
