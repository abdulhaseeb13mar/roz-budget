"""The score. Written for the pictures: a sneaking bass and drips while money leaks, a dead stop, then the groove.

A cue sheet with a `mood` starts in one of `moods.py` instead. `breaks` stops the band like a pulled plug: [from, back]."""
import numpy as np
from synth import *

S16 = 0.125  # a sixteenth at 120 BPM
CHORDS = {
    "F": (("F3", "A3", "C4", "E4", "G4"), "F1", ("A5", "C6", "E6", "D6", "C6")),
    "G": (("G3", "B3", "D4", "A4"), "G1", ("B5", "D6", "G6", "D6", "B5")),
    "Am": (("A3", "C4", "E4", "G4"), "A1", ("C6", "E6", "A6", "G6", "E6")),
    "C": (("E3", "G3", "C4", "D4", "G4"), "C2", ("G5", "C6", "E6", "D6", "C6")),
    "Em": (("E3", "G3", "B3", "D4"), "E1", ("B5", "D6", "G6", "E6", "D6")),
}
PROG = ["F", "G", "Am", "C", "F", "G", "Am", "Em"]


def up(note, n=1):
    return note[:-1] + str(int(note[-1]) + n)


def tuned_drip(note, dec=0.11):
    f = round(hz(note), 2)
    return drip(f * 0.965, 0.036, dec, 0.5, 0.035) + 0.55 * np.pad(pluck(f, 0.45, 0.8, 0.12), (0, SR))[: int(0.5 * SR)]


def snap(seed=15):
    t = tline(0.16)
    x = bp(rng(seed).standard_normal(len(t)), 1400, 3600) * (np.exp(-t / 0.010) + 0.35 * np.exp(-np.abs(t - 0.012) / 0.008))
    x += np.sin(TAU * 2150 * t) * np.exp(-t / 0.007) * 0.4
    return fade(x, 0.0004, 0.04) * 0.8


def pizz(note, length=0.34):
    """A plucked double bass."""
    f = hz(note)
    t = tline(length)
    x = sum((1 / k**1.15) * np.sin(TAU * f * k * np.sqrt(1 + 0.0002 * k * k) * t + 0.2 * k) * np.exp(-t * (4.5 + 2.6 * k)) for k in range(1, 22))
    thump = np.sin(TAU * np.cumsum(f * (1 + 0.6 * np.exp(-t / 0.012))) / SR) * np.exp(-t / 0.05) * 0.5
    slap = bp(rng(int(f)).standard_normal(len(t)), 700, 2600) * np.exp(-t / 0.007) * 0.22
    return fade(sat(x * 0.9 + thump + slap, 1.3), 0.001, 0.05) * 0.8


def intro(b, m, stop, build=True):
    """Bars of A minor on tiptoe. Everything here ends dead at `stop`."""
    bassline = [("A1", 0), ("A1", 3), ("C2", 6), ("B1", 8), ("A1", 11), ("E1", 14)], [("A1", 0), ("A1", 3), ("G1", 6), ("G#1", 8), ("A1", 11), ("C2", 14)]
    drops = [("A5", 0), ("E5", 3), ("C6", 6), ("G5", 10), ("D6", 13)], [("A5", 2), ("C6", 5), ("E6", 8), ("D6", 11), ("B5", 14)]
    bars = int(np.ceil(stop / 2.0))
    for bar in range(bars):
        t0 = bar * 2.0
        grow = bar / max(1, bars - 1)
        for n, s in bassline[bar % 2]:
            if t0 + s * S16 >= stop:
                continue
            if bar == 0 and s in (3, 11):
                continue
            b["bass"].add(pizz(up(n)), t0 + s * S16, 0.52 + 0.12 * grow)
            b["bass"].add(pizz(n, 0.3), t0 + s * S16, 0.42)
        for n, s in drops[bar % 2]:
            if t0 + s * S16 >= stop or (bar < 1 and s % 5 == 0 and s):
                continue
            b["drops"].add(tuned_drip(n), t0 + s * S16, 0.17 + 0.05 * grow, ((s * 7) % 9) / 4.5 - 1)
        if bar >= 1:
            for beat in (1, 3):
                b["perc"].add(snap(15 + beat), t0 + beat * 0.5, 0.34, 0.12)
                b["perc"].add(snap(25 + beat), t0 + beat * 0.5 + 0.006, 0.24, -0.3)
        for s in range(16):
            at = t0 + s * S16
            if at >= stop:
                break
            v = 0.0 if bar < 1 else (0.13 if s % 4 == 2 else 0.055 if s % 2 == 0 else 0.03 * (bar > 2))
            if v:
                b["perc"].add(hat("closed", 7 + s % 3), at, v * (0.8 + 0.6 * grow), 0.35 if s % 4 else -0.2)
        if bar >= 2:
            for beat in range(4):
                if t0 + beat * 0.5 < stop:
                    b["perc"].add(lp(kick(), 900), t0 + beat * 0.5, 0.40)
    if not build:
        return
    # The ads: sixteenths push harder and harder, and a cluster climbs.
    a0 = max(0, stop - 2.0)
    for s in range(16):
        b["perc"].add(hat("closed", 11), a0 + s * S16, 0.07 + 0.012 * s, 0.4 * (-1) ** s)
        b["perc"].add(rimshot(), a0 + s * S16, 0.03 + 0.010 * s, -0.4 * (-1) ** s)
        if s >= 8:
            b["perc"].add(rimshot(), a0 + s * S16 + S16 / 2, 0.05 + 0.008 * s, 0.2)
    for i, n in enumerate(("A3", "C4", "D#4", "F#4", "A4")):
        x = stack((n,), 2.0 - i * 0.22, 1400, 0.3, 0.02, seed=60 + i)
        b["pads"].add(x * np.linspace(0.2, 1, len(x))[:, None], a0 + i * 0.22, 0.34)


def groove(b, m, start, dark, end, total):
    """From the splash on. Returns every kick, for the pump. `lift: 0` comes out of the dark without a build-up."""
    kicks = []
    n_bars = int(np.ceil((total - start) / 2.0)) + 1
    d0, d1 = dark
    lift = 1.0 if m.get("lift", 1) else 0.0
    for bar in range(n_bars):
        name = PROG[bar % 8]
        notes, root, hook = CHORDS[name]
        for s in range(16):
            at = start + bar * 2.0 + s * S16
            if at >= end - 0.02:
                break
            quiet = d0 <= at < d1 - lift         # under the insights: air, no kick
            build = d1 - lift <= at < d1         # half a bar's lift back in
            full = not quiet and not build
            swing = 0.008 if s % 2 else 0.0
            # drums
            if full and s % 4 == 0:
                b["drums"].add(kick(), at, 0.88)
                kicks.append(at)
            if quiet and s in (0, 10):
                b["drums"].add(lp(kick(), 420), at, 0.60)
                kicks.append(at)
            if full and s in (4, 12):
                b["drums"].add(clap(), at, 0.46)
            if quiet and s == 8:
                b["drums"].add(clap(6), at, 0.26)
            if full and s % 4 == 2:
                b["drums"].add(hat("open", 8), at + swing, 0.24, 0.15)
            if not build:
                v = [0.16, 0.07, 0.12, 0.09][s % 4] * (1.0 if full else 0.75)
                b["drums"].add(shaker(9 + s % 3, up=s % 2 == 1), at + swing, v * 1.4, -0.35)
                if s % 4 != 2:
                    b["drums"].add(hat("closed", 7 + s % 4), at + swing, v * 0.62, 0.4)
            if build:
                b["drums"].add(clap(5 + s % 3), at, 0.10 + 0.30 * ((at - (d1 - 1.0)) / 1.0) ** 1.4)
            if full and bar % 4 == 3 and s in (13, 15):
                b["drums"].add(rimshot(), at, 0.28, 0.5)
            # bass
            pat = {0: (0, 0.20), 3: (0, 0.12), 6: (1, 0.11), 8: (0, 0.16), 11: (0, 0.12), 14: (1, 0.10)}
            if full and s in pat:
                octave, ln = pat[s]
                f = hz(root) * 2 ** octave
                b["bass"].add(bass(round(f, 3), ln, 1050 if octave else 820, 0.5), at, 0.78)
                b["bass"].add(bass(round(f * 2, 3), ln, 1500, 0.4), at, 0.24)
            if quiet and s in (0, 6, 10):
                b["bass"].add(bass(round(hz(root), 3), 0.42, 420, 0.3), at, 0.62)
            # chords
            if full and s in (0, 3, 6, 10, 13):
                ln = 0.16 if s else 0.24
                b["chords"].add(stack(notes, ln, 4200, 0.003, 0.09, dec=0.20, seed=11 + s), at + swing, 0.62 if s in (0, 3, 6) else 0.5)
            # the hook, in drips
            for i, hs in enumerate((0, 3, 6, 10, 12)):
                if s == hs:
                    g = 0.24 if full else 0.20
                    b["drops"].add(tuned_drip(hook[i], 0.13), at, g, (i % 3 - 1) * 0.55)
                    if full:
                        b["drops"].add(pluck(round(hz(hook[i]) / 2, 2), 0.7, 1.3, 0.22), at, 0.26, -(i % 3 - 1) * 0.4)
            if quiet and s % 2 == 0:
                arp = notes[(s // 2 * 2 + bar) % len(notes)]
                b["drops"].add(pluck(round(hz(up(arp)), 2), 0.6, 1.0, 0.20), at, 0.20, ((s * 5) % 7) / 3.5 - 1)
        t0 = start + bar * 2.0
        if t0 < end - 0.1:
            ln = min(2.0, end - t0)
            soft = d0 - 0.5 <= t0 < d1
            b["pads"].add(stack(notes, ln, 1500 if soft else 1900, 0.25 if soft else 0.05, 0.25, seed=77, voices=7), t0, 0.42 if soft else 0.26)
    return kicks


def finale(b, at, total, half=2.0):
    """The end card: two long chords, the hook once more, and the last drop."""
    kicks = []
    for i, (name, t) in enumerate((("F", at), ("G", at + half), ("C", at + 2 * half))):
        if t >= total - 0.6:
            break
        notes, root, hook = CHORDS[name]
        last = name == "C"
        ln = (total - t - 0.1) if last else half
        b["pads"].add(stack(notes, min(ln, 3.0), 2600, 0.02, 0.6 if last else 0.2, seed=78, voices=7), t, 0.46)
        b["chords"].add(stack(notes + (up(notes[0], 2),), 0.5, 5200, 0.003, 0.2, dec=0.5, seed=12), t, 0.72)
        b["bass"].add(bass(round(hz(root), 3), 0.9 if last else 0.5, 700, 0.4), t, 0.8)
        b["drums"].add(kick(), t, 0.9)
        kicks.append(t)
        if not last:
            for s in range(int(round(half / S16))):
                q = t + s * S16
                if s % 4 == 0 and s:
                    b["drums"].add(kick(), q, 0.8)
                    kicks.append(q)
                if s in (4, 12):
                    b["drums"].add(clap(), q, 0.44)
                if s % 4 == 2:
                    b["drums"].add(hat("open", 8), q, 0.22, 0.15)
                b["drums"].add(shaker(9 + s % 3, up=s % 2 == 1), q, [0.16, 0.07, 0.12, 0.09][s % 4] * 1.4, -0.35)
                if s in (3, 6, 10, 13):
                    b["chords"].add(stack(notes, 0.16, 4200, 0.003, 0.09, dec=0.20, seed=11 + s), q, 0.5)
                    b["bass"].add(bass(round(hz(root) * (2 if s % 2 == 0 else 1), 3), 0.12, 900, 0.5), q, 0.7)
        for j, hs in enumerate((0, 3, 6, 10, 12)):
            if (last and j > 2) or hs * S16 >= half - 0.05:
                break
            b["drops"].add(tuned_drip(hook[j], 0.16), t + hs * S16, 0.28, (j % 3 - 1) * 0.55)
        if last:
            b["drops"].add(bell(hz("G6"), 2.2, 0.8), t, 0.12, 0.3)
            b["drops"].add(bell(hz("C6"), 2.4, 0.9), t, 0.16, -0.3)
    return kicks


def unplug(x, at, length=0.55):
    """The tape slows to a halt: what was playing at `at` sinks and is gone."""
    i, n = int(at * SR), int(length * SR)
    q = np.linspace(0, 1, n)
    speed = (1 - q) ** 1.3
    pos = i + np.cumsum(speed)
    pos = np.minimum(pos, len(x) - 2)
    k = pos.astype(int)
    w = (pos - k)[:, None]
    x[i : i + n] = (x[k] * (1 - w) + x[k + 1] * w) * (1 - q**3)[:, None]


def score(m):
    """`m` is the cue sheet's music block, in frames. Returns stereo audio at a sensible level, not mastered."""
    set_key(m.get("key", 0))
    fr = lambda x: x / 60
    total = fr(m["total"])
    b = {k: Bus(total + 3) for k in ("drums", "perc", "bass", "chords", "drops", "pads")}
    stop = fr(m["stop"])
    mood = m.get("mood")
    if not mood:
        intro(b, m, stop, m.get("build", 1))
    # Cut the intro dead (a 25 ms fade), leaving only what the splash brings back.
    pre = {}
    i = max(1, int(stop * SR))
    for k, bus in b.items():
        bus.a[i : i + int(0.025 * SR)] *= np.linspace(1, 0, int(0.025 * SR))[:, None]
        bus.a[i + int(0.025 * SR) :] = 0
        pre[k] = bus.a.copy()
        bus.a[:] = 0
    drop = fr(m["drop"])
    kicks = groove(b, m, drop, [fr(x) for x in m.get("dark", [1e9, 1e9])], fr(m["end"]), total)
    kicks += finale(b, fr(m["end"]), total, fr(m.get("chord", 120)))
    pump = sidechain(total + 3, kicks, 0.62, 0.02, 0.13)[: len(b["bass"].a)]
    soft = 1 - (1 - pump) * 0.55
    wet = lambda x, db, **kw: mixwet(x, db, **kw)[: len(x)]

    post = np.zeros_like(b["drums"].a)
    post += wet(b["drums"].a, -26, rt=0.7, seed=2)
    post += lp(b["bass"].a, 5200) * pump[:, None]
    post += wet(hp(b["chords"].a, 170), -19, rt=1.3, seed=3) * soft[:, None] * 0.95
    d = b["drops"].a
    e = echo(d, 0.375, 0.42, 4, 4200)[: len(d)]
    post += (wet(d, -15, rt=1.9, seed=4) + e * 0.5) * soft[:, None]
    post += wet(hp(b["pads"].a, 190), -15, rt=2.2, seed=5) * pump[:, None]

    front = np.zeros_like(post)
    front += wet(pre["perc"], -20, rt=1.0, seed=6)
    front += wet(pre["bass"], -24, rt=0.8, seed=7)
    d = pre["drops"]
    front += wet(d, -11, rt=2.4, seed=8) + echo(d, 0.375, 0.45, 5, 3600)[: len(d)] * 0.55
    front += wet(hp(pre["pads"], 200), -14, rt=1.6, seed=9)
    # Reverb tails are choked at the stop as well: "Enough" has to land in silence.
    k = int(0.09 * SR)
    front[i : i + k] *= (np.linspace(1, 0, k) ** 2)[:, None]
    front[i + k :] = 0

    # The intro creeps in quietly and swells towards the stop, so the groove has somewhere to go.
    k = np.linspace(0, 1, i)
    front[:i] *= (0.42 + 0.34 * k**1.5)[:, None]
    if mood:
        from moods import MOODS
        y = MOODS[mood](m)[: len(front)]
        front[: len(y)] = y * 0.80
    for a, back in zip(m.get("breaks", [])[::2], m.get("breaks", [])[1::2]):
        unplug(post, fr(a) - 0.5)
        post[int((fr(a) + 0.05) * SR) : int(fr(back) * SR)] = 0

    # The splash is approached by its own echo, backwards.
    sw = reverse_swell(clap() * 0.6, 0.55, 2.2)
    j = int(drop * SR) - len(sw)
    x = front + post * 0.80
    if m.get("swell", 1):
        x[j : j + len(sw)] += sw * 0.30
    x = hp(x, 30)
    x = shelf(x, 9000, 1.5)
    x = compress(x, -14, 2.0, 0.010, 0.16, 1.5)
    n = int(total * SR)
    x = x[:n]
    tail = int(0.35 * SR)
    x[-tail:] *= (np.cos(np.linspace(0, np.pi / 2, tail)) ** 2)[:, None]
    return x
