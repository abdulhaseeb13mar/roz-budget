"""Every sound effect the cue sheets can ask for. Each takes the cue and returns audio at a common level."""
import numpy as np
from synth import *


def norm(x, peak=0.9):
    return x / max(1e-9, np.abs(x).max()) * peak


def pitched(f, cue, base):
    return f(round(base * cue.get("pitch", 1.0), 2))


def s_drip(c):
    x = drip(round(760 * c.get("pitch", 1), 2), 0.62, 0.075, 0.4, 0.05)
    x = mixwet(x, -6 if c.get("far") else -12, rt=2.6 if c.get("far") else 1.7, seed=21)
    return x


def s_fall(c):
    """The camera lets go: a long breath downwards."""
    n = int(0.9 * SR)
    t = np.linspace(0, 1, n)
    w = whoosh(0.9, 0.35, 180, 2600, 23, 0.4)
    s = np.sin(TAU * np.cumsum(420 * np.exp(-t * 1.7)) / SR) * np.sin(np.pi * t) ** 1.5 * 0.14
    return norm(w[:n] + s[:, None])


def s_fallaway(c):
    n = int(c.get("len", 0.6) * SR)
    t = np.linspace(0, 1, n)
    s = np.sin(TAU * np.cumsum(1500 * (1 - t) ** 1.3 + 180) / SR) * (1 - t) ** 0.7 * np.minimum(t * 20, 1)
    return norm(mixwet(fade(s, 0.005, 0.01) * 0.6, -12, rt=1.5))


def s_wobble(c):
    t = tline(0.5)
    f = 170 + 34 * np.sin(TAU * 7.5 * t) * np.exp(-t / 0.2)
    return norm(fade(np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / 0.16), 0.01, 0.1))


def s_whoosh(c):
    return norm(whoosh(c.get("len", 0.45), 0.62, 260, 5200, 21 + int(c["f"]) % 7))


def s_whip(c):
    return norm(whoosh(0.2, 0.7, 700, 9000, 25, 0.5))


def s_bigdrop(c):
    """A drop the size of a car: deep bloop, wet skin."""
    t = tline(0.9)
    f = 72 * (1 + 1.5 * (1 - np.exp(-t / 0.10)))
    x = np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / 0.17) * (1 - np.exp(-t / 0.005))
    x += 0.35 * np.sin(TAU * np.cumsum(f * 2.7) / SR) * np.exp(-t / 0.07)
    w = splash(63, 0.7, 0.5) * 0.32
    y = pan(sat(x, 1.8))
    y[: len(w)] += w
    return norm(mixwet(fade(y, 0.001, 0.2), -14, rt=1.6))


def s_tick(c):
    return norm(key_tick(72, 1.3))


def s_pop(c):
    return norm(pop(c.get("pitch", 1)))


def s_popup(c):
    """Cheap, bright and slightly different every time, like the ads themselves."""
    p = c.get("pitch", 1)
    kinds = [("E6", "B6"), ("A5", "E6"), ("G6",), ("C6", "G6"), ("D#6", "A6"), ("F6", "C6"), ("B5", "F6")]
    a = pop(p, 80 + c.get("n", 0))
    d = ding(kinds[c.get("n", 0) % len(kinds)], 0.055) * 0.42
    out = np.zeros(max(len(a), len(d)))
    out[: len(a)] += a
    out[: len(d)] += d
    slap = lp(kick(70, 0.6, 0.14), 700)
    out[: len(slap)] += slap * 0.5
    return norm(fade(out[: int(0.5 * SR)], 0.0005, 0.2))


def s_roll(c, down=False):
    """Little wheels clicking round to a number."""
    n = int(c.get("len", 0.4) * SR)
    out = np.zeros(n + 4000)
    m = 15
    for i in range(m):
        q = i / (m - 1)
        at = int((q**1.7) * n)
        k = key_tick(73 + i % 3, (1.7 - 0.7 * q) if down else (1.0 + 0.7 * q))
        out[at : at + len(k)] += k[: len(out) - at] * (0.5 + 0.5 * q)
    return norm(out)


def s_rolldown(c):
    return s_roll(c, True)


def s_dive(c):
    x = whoosh(0.55, 0.78, 120, 3800, 26, 0.3)
    b = boom(0.8, 70, 38, 42, 0.2)
    out = np.zeros((max(len(x), int(0.36 * SR) + len(b)), 2))
    out[: len(x)] += x
    out[int(0.36 * SR) : int(0.36 * SR) + len(b)] += pan(b) * 0.55
    return norm(out)


def s_ding(c):
    return norm(mixwet(ding(("A5", "E6"), 0.09), -18, rt=0.9))


def s_error(c):
    a = buzz(0.13)
    x = np.zeros(int(0.4 * SR))
    x[: len(a)] += a
    x[int(0.15 * SR) : int(0.15 * SR) + len(a)] += a
    return norm(x)


def s_thud(c):
    return norm(boom(0.7, 95, 44, 43, 0.6))


def s_riser(c):
    return norm(riser(c.get("len", 2.0), 260, 9500, 31, ("A3", "A4"), 2.2))


def s_slam(c):
    b = boom(1.5, 78, 34, 44, 0.9)
    k = clap(8) * 0.55
    y = pan(b)
    y[: len(k)] += k
    return norm(mixwet(y, -13, rt=1.2, seed=22))


def s_crack(c):
    """The first fracture: three dry snaps."""
    r = rng(91)
    out = np.zeros(int(0.32 * SR))
    for at, g in ((0.0, 1.0), (0.028, 0.6), (0.062, 0.75), (0.085, 0.3)):
        t = tline(0.08)
        s = hp(r.standard_normal(len(t)), 2200) * np.exp(-t / 0.0045) + np.sin(TAU * r.uniform(2600, 5200) * t) * np.exp(-t / 0.014) * 0.6
        i = int(at * SR)
        out[i : i + len(s)] += s * g
    return norm(mixwet(fade(out, 0.0003, 0.05), -16, rt=1.0))


def s_shatter(c):
    x = shatter()
    b = boom(1.0, 85, 36, 45, 0.7) * 0.7
    x[: len(b)] += pan(b)
    return norm(mixwet(x, -15, rt=1.5, seed=23))


def s_splash(c):
    return norm(mixwet(splash(61, 1.2, 1.4), -14, rt=1.3, seed=24))


def s_splat(c):
    return norm(mixwet(splash(64, 0.6, 0.6), -16, rt=0.9, seed=25))


def s_impact(c):
    return norm(mixwet(boom(2.2, 66, 29, 46, 0.5), -12, rt=2.4, seed=26, low_cut=120))


def s_tile(c):
    x = pop(0.55, 85)
    k = kick(60, 0.7, 0.2) * 0.7
    out = np.zeros(max(len(x), len(k)))
    out[: len(x)] += x
    out[: len(k)] += k
    return norm(out)


def s_coin(c):
    x = np.zeros(int(1.3 * SR))
    for i, n in enumerate(("B5", "E6")):
        b = bell(hz(n), 1.0, 0.34)
        k = int(i * 0.07 * SR)
        x[k : k + len(b)] += b[: len(x) - k]
    return norm(mixwet(x, -14, rt=1.4))


def s_hit(c):
    """Punctuation for full-frame type, on three different surfaces."""
    n = c.get("n", 0)
    y = pan(boom(0.7, [92, 74, 110][n], [44, 38, 50][n], 47 + n, 0.55))
    k = clap(10 + n) * [0.55, 0.35, 0.45][n]
    y[: len(k)] += k
    return norm(mixwet(y, -18, rt=0.8, seed=27))


def s_tumble(c):
    out = np.zeros(int(0.8 * SR))
    for at, g, f in ((0.0, 0.8, 190), (0.17, 0.6, 150), (0.31, 0.5, 120), (0.42, 0.35, 100)):
        t = tline(0.16)
        s = np.sin(TAU * f * t) * np.exp(-t / 0.03) + bp(rng(int(f)).standard_normal(len(t)), 300, 1800) * np.exp(-t / 0.012) * 0.5
        i = int(at * SR)
        out[i : i + len(s)] += s * g
    return norm(out)


def s_slice(c):
    """A blade: bright sweep with a ringing edge."""
    t = tline(0.6)
    ring = sum(np.sin(TAU * f * t + i) * np.exp(-t / d) for i, (f, d) in enumerate(((3140, 0.16), (4710, 0.12), (6290, 0.09), (8020, 0.06)))) * 0.16
    w = whoosh(0.26, 0.45, 1800, 13000, 28, 0.9)
    y = pan(ring * (1 - np.exp(-t / 0.004)))
    y[: len(w)] += w
    return norm(mixwet(fade(y, 0.001, 0.2), -17, rt=0.9))


def s_key(c):
    return norm(key_tick(71, c.get("pitch", 1)))


def s_saved(c):
    """Done: a press, a bright major lift and a sparkle."""
    x = np.zeros(int(1.8 * SR))
    k = key_tick(74, 0.7)
    x[: len(k)] += k * 1.2
    for i, n in enumerate(("G5", "C6", "E6", "G6")):
        b = bell(hz(n), 1.2, 0.42) * (0.75 if i < 3 else 0.55)
        p = pluck(round(hz(n), 2), 0.6, 1.2, 0.18) * 0.7
        j = int((0.02 + i * 0.045) * SR)
        x[j : j + len(b)] += b[: len(x) - j]
        x[j : j + len(p)] += p[: len(x) - j]
    return norm(mixwet(x, -13, rt=1.6, seed=28))


def s_chart(c):
    """A ring drawing itself: a quick scale in soft mallets."""
    n = c.get("len", 0.7)
    notes = ["C5", "D5", "E5", "G5", "A5", "C6", "D6", "E6", "G6", "A6"]
    x = np.zeros((int((n + 0.9) * SR), 2))
    for i, k in enumerate(notes):
        p = pan(pluck(round(hz(k), 2), 0.7, 1.0, 0.16), np.sin(i * 0.9) * 0.6)
        j = int(n * (i / (len(notes) - 1)) ** 0.9 * SR)
        x[j : j + len(p)] += p[: len(x) - j] * (0.5 + 0.05 * i)
    return norm(mixwet(x, -14, rt=1.4, seed=29))


def s_swell(c):
    n = int(c.get("len", 0.3) * SR)
    t = np.linspace(0, 1, n)
    return norm(fade(np.sin(TAU * np.cumsum(180 + 240 * t**2) / SR) * t**1.5, 0.01, 0.004))


def s_found(c):
    x = np.zeros(int(1.4 * SR))
    for i, n in enumerate(("E5", "B5")):
        b = bell(hz(n), 1.1, 0.35)
        j = int(i * 0.1 * SR)
        x[j : j + len(b)] += b[: len(x) - j]
    return norm(mixwet(x, -13, rt=1.4))


def s_bubble(c):
    """A bubble being blown: a rising, wobbling hum and a wet pop."""
    t = tline(0.75)
    f = 130 * 2 ** (1.5 * t / 0.75) * (1 + 0.03 * np.sin(TAU * 11 * t))
    x = np.sin(TAU * np.cumsum(f) / SR) * np.minimum(t / 0.12, 1) * np.exp(-np.maximum(t - 0.45, 0) / 0.08)
    x += 0.3 * np.sin(TAU * np.cumsum(f * 2.01) / SR) * np.exp(-np.maximum(t - 0.3, 0) / 0.07) * np.minimum(t / 0.2, 1)
    d = drip(620.0, 0.5, 0.06, 0.3, 0.05)
    y = np.zeros(int(1.1 * SR))
    y[: len(x)] += x * 0.6
    y[int(0.5 * SR) : int(0.5 * SR) + len(d)] += d * 0.5
    return norm(mixwet(fade(y, 0.01, 0.1), -13, rt=1.5))


def s_boing(c):
    """Something soft and springy refusing entry."""
    p = c.get("pitch", 1)
    t = tline(0.5)
    f = 205 * p * (1 + 0.55 * np.exp(-t / 0.045)) * (1 + 0.10 * np.sin(TAU * 13 * t) * np.exp(-t / 0.18))
    x = np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / 0.13) + 0.4 * np.sin(TAU * np.cumsum(f * 2.0) / SR) * np.exp(-t / 0.06)
    k = kick(80, 0.8, 0.12) * 0.7
    x[: len(k)] += k
    return norm(mixwet(fade(x, 0.0008, 0.1), -16, rt=1.0))


def s_shimmer(c):
    x = np.zeros((int(2.0 * SR), 2))
    r = rng(97)
    for i in range(16):
        n = ["C6", "E6", "G6", "A6", "C7", "E7"][r.integers(6)]
        b = pan(bell(hz(n), 0.9, 0.22), r.uniform(-0.9, 0.9)) * r.uniform(0.25, 0.7)
        j = int(r.uniform(0, 0.75) * SR)
        x[j : j + len(b)] += b[: len(x) - j]
    return norm(mixwet(x, -9, rt=2.2, seed=30))


def s_suck(c):
    x = whoosh(c.get("len", 0.4), 0.93, 200, 6000, 29, 0.1)
    return norm(x)


ALL = {k[2:]: v for k, v in list(globals().items()) if k.startswith("s_")}


def lay(cues, seconds):
    """Places every cue on a stereo bus. Gains are dBFS peaks."""
    bus = Bus(seconds)
    for c in cues:
        x = ALL[c["sound"]](c)
        g = 10 ** (c.get("gain", 0) / 20)
        if x.ndim == 1:
            x = pan(x, c.get("pan", 0))
        elif "pan" in c:
            p = c["pan"]
            x = x * np.array([min(1, 1 - p), min(1, 1 + p)])
        bus.add(x, c["f"] / 60, g)
    return bus.a
