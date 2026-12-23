"""Every sound effect the cue sheets can ask for. Each takes the cue and returns audio at a common level."""
import numpy as np
from scipy.ndimage import uniform_filter1d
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


def place(out, x, at, gain=1.0):
    """Adds `x` to `out` at `at` seconds, whatever does not fit is dropped."""
    i = int(at * SR)
    n = min(len(x), len(out) - i)
    if n > 0:
        out[i : i + n] += x[:n] * gain


def struck(freqs, decays, length, seed=0, click=0.3):
    """Something hard being hit: a set of ringing modes and the knock itself."""
    t = tline(length)
    r = rng(seed)
    x = sum(np.sin(TAU * f * t + r.random() * 6) * np.exp(-t / d) for f, d in zip(freqs, decays)) / len(freqs)
    x += bp(r.standard_normal(len(t)), 600, 7000) * np.exp(-t / 0.0035) * click
    return fade(x * (1 - np.exp(-t / 0.0004)), 0.0002, length * 0.2)


# --- messages ------------------------------------------------------------------------------------------------

def s_send(c):
    """A message leaves: a breath and a small upward blip."""
    t = tline(0.16)
    f = 520 * 2 ** (0.9 * t / 0.16)
    x = np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / 0.05) * np.minimum(t / 0.006, 1)
    w = whoosh(0.16, 0.6, 900, 7000, 101, 0.3) * 0.5
    y = pan(fade(x, 0.001, 0.03)) * 0.8
    y[: len(w)] += w[: len(y)]
    return norm(y)


def s_receive(c):
    """A message arrives: two soft bubbles, the second lower. `n` varies them."""
    out = np.zeros(int(0.32 * SR))
    p = c.get("pitch", 1)
    for at, f in ((0.0, 640 * p), (0.075, 480 * p)):
        t = tline(0.12)
        x = np.sin(TAU * np.cumsum(f * (1 + 0.25 * np.exp(-t / 0.012))) / SR) * np.exp(-t / 0.032)
        place(out, fade(x, 0.0008, 0.03), at, 0.9)
    return norm(mixwet(out, -22, rt=0.5))


def s_typing(c):
    n = c.get("len", 0.5)
    out = np.zeros(int((n + 0.1) * SR))
    r = rng(abs(int(c["f"])))
    at = 0.0
    while at < n:
        place(out, key_tick(70 + int(r.integers(9)), r.uniform(1.1, 1.6)), at, r.uniform(0.4, 1.0))
        at += r.uniform(0.055, 0.11)
    return norm(out)


def s_heartbeat(c):
    out = np.zeros(int(0.7 * SR))
    for at, f, g in ((0, 46, 1.0), (0.19, 40, 0.75)):
        place(out, lp(kick(f, 0.5, 0.32), 300), at, g)
        # Overtones: without them a phone's speaker has nothing to beat with.
        place(out, bp(sat(kick(f, 0.5, 0.32), 5.0), 280, 950), at, 0.9 * g)
    return norm(out)


def s_locked(c):
    """A padlock that does not open."""
    out = np.zeros(int(0.45 * SR))
    for at, g in ((0, 1.0), (0.085, 0.8)):
        place(out, struck((1240, 2130, 3320, 4710), (0.03, 0.022, 0.016, 0.01), 0.12, 110, 0.5), at, g)
    place(out, lp(buzz(0.16), 900), 0.02, 0.5)
    return norm(out)


def s_register(c):
    """A cash register, in love."""
    out = np.zeros(int(1.2 * SR))
    place(out, struck((880, 1430, 2210), (0.03, 0.03, 0.02), 0.12, 111, 0.8), 0, 0.8)
    for at in (0.09, 0.12):
        place(out, bell(2093.0, 1.0, 0.36), at, 0.9)
        place(out, bell(2637.0, 1.0, 0.30), at, 0.7)
    place(out, bp(rng(112).standard_normal(int(0.2 * SR)), 1500, 6000) * np.linspace(1, 0, int(0.2 * SR)) ** 2, 0.10, 0.22)
    return norm(mixwet(out, -20, rt=0.7))


def s_peel(c):
    """A sticker coming off, and landing."""
    t = tline(0.20)
    x = bp(rng(113 + int(c["f"]) % 9).standard_normal(len(t)), 1600, 9000) * (0.4 + 0.6 * np.sign(np.sin(TAU * (60 + 260 * t / 0.2) * t))) * np.sin(np.pi * t / 0.2) ** 0.7
    out = np.zeros(int(0.55 * SR))
    place(out, fade(x, 0.004, 0.02), 0, 0.7)
    place(out, lp(kick(95, 0.5, 0.12), 1200), 0.36, 0.5)
    return norm(out)


def s_clatter(c):
    """A small crown bouncing down the stairs."""
    out = np.zeros(int(1.1 * SR))
    at, gap, g = 0.0, 0.21, 1.0
    for i in range(7):
        place(out, struck((1810, 2930, 4240, 5870, 7600), (0.16, 0.12, 0.09, 0.06, 0.05), 0.4, 114 + i, 0.4), at, g)
        at += gap
        gap *= 0.72
        g *= 0.74
    return norm(mixwet(out, -18, rt=0.8))


def s_snip(c):
    """Scissors: two blades and a full stop."""
    out = np.zeros((int(0.5 * SR), 2))
    w = whoosh(0.09, 0.7, 2600, 14000, 120, 0.2)
    out[: len(w)] += w * 0.8
    k = pan(struck((3120, 4870, 6420, 8800), (0.05, 0.05, 0.04, 0.02), 0.2, 121, 0.7))
    i = int(0.07 * SR)
    out[i : i + len(k)] += k
    return norm(out)


def s_twang(c):
    """A taut string let go."""
    t = tline(0.6)
    f = 210 * c.get("pitch", 1) * (1 - 0.35 * np.clip(t / 0.4, 0, 1))
    x = sum(np.sin(TAU * np.cumsum(f * k) / SR) * np.exp(-t * (6 + 4 * k)) / k for k in range(1, 12))
    return norm(mixwet(fade(x, 0.0005, 0.1), -18, rt=0.8))


# --- the fairground ------------------------------------------------------------------------------------------

def s_chain(c):
    """The ratchet of a lift hill: a train being pulled up by its own bad decisions. `len` in seconds."""
    n = c.get("len", 5)
    out = np.zeros(int((n + 0.3) * SR))
    r = rng(130)
    k, at = 0, 0.0
    while at < n:
        a = struck((410, 690, 1160, 1870, 2950), (0.05, 0.045, 0.03, 0.02, 0.014), 0.2, 131 + k % 4, 0.55)
        place(out, a, at, 0.85 + 0.15 * r.random())
        place(out, lp(kick(80, 0.6, 0.14), 600), at, 0.45)
        place(out, a, at + 0.055, 0.32)
        at += 0.125
        k += 1
    t = np.arange(len(out)) / SR
    out += lp(rng(132).standard_normal(len(out)), 160) * 0.10 * np.minimum(t / 0.4, 1)
    q = t / n
    return norm(out * (0.5 + 0.5 * np.clip(q, 0, 1))) * np.where(t > n, np.exp(-(t - n) / 0.05), 1)


def s_wind(c):
    """The roar of the ride: air, wheels on steel, joints going by faster than you can count."""
    n = c.get("len", 8)
    t = tline(n)
    r = rng(133)
    q = t / n
    v = np.minimum(t / 1.1, 1) ** 1.6 * np.minimum((n - t) / 0.8, 1) * (0.80 + 0.20 * np.sin(TAU * t / 2.7))
    out = np.zeros((len(t), 2))
    gust = uniform_filter1d(r.standard_normal(len(t)), int(0.12 * SR))
    gust = gust / np.abs(gust).max()
    for i in (0, 1):
        z = r.standard_normal(len(t))
        out[:, i] = lp(z, 420) * 1.5 + bp(z, 500, 2600) * (0.55 + 0.5 * gust) + bp(z, 3000, 9000) * 0.10
    joints = np.zeros(len(t))
    at = 0.3
    while at < n - 0.2:
        place(joints, lp(kick(110, 0.4, 0.07), 900), at, 0.7)
        place(joints, lp(kick(110, 0.4, 0.07), 900), at + 0.03, 0.5)
        at += 0.115 + 0.12 * np.exp(-at / 0.5)
    out += joints[:, None] * 0.8
    return norm(out * v[:, None])


def s_flutter(c):
    """Banknotes leaving. `len` in seconds."""
    n = c.get("len", 0.9)
    out = np.zeros((int((n + 0.3) * SR), 2))
    r = rng(134 + int(c["f"]) % 11)
    for i in range(int(46 * n)):
        at = r.random() ** 1.4 * n
        t = tline(r.uniform(0.018, 0.05))
        x = bp(r.standard_normal(len(t)), r.uniform(900, 1800), r.uniform(4500, 9500)) * np.abs(np.sin(np.pi * t / t[-1])) ** 1.3
        j = int(at * SR)
        y = pan(x, r.uniform(-0.9, 0.9)) * r.uniform(0.3, 1) * (1 - 0.6 * at / n)
        out[j : j + len(y)] += y
    return norm(out)


def s_gate(c):
    """A sign going past your ears."""
    w = whoosh(0.42, 0.48, 220, 4200, 23 + int(c["f"]) % 5, 1.0)
    t = tline(0.42)
    f = 340 * np.where(t < 0.2, 1.12, 0.84)
    f = uniform_filter1d(f, int(0.05 * SR))
    hum = lp(np.sign(np.sin(TAU * np.cumsum(f) / SR)), 1600) * np.exp(-(((t - 0.2) / 0.08) ** 2)) * 0.30
    return norm(w[: len(t)] + pan(hum))


def s_brake(c):
    """Steel on steel, then the air going out of everything."""
    n = c.get("len", 1.1)
    t = tline(n + 0.9)
    r = rng(135)
    q = np.clip(t / n, 0, 1)
    f = 2350 * (1 - 0.30 * q**2) * (1 + 0.008 * uniform_filter1d(r.standard_normal(len(t)), 400) * 20)
    ph = TAU * np.cumsum(f) / SR
    squeal = (np.sin(ph) + 0.6 * np.sin(ph * 1.493) + 0.35 * np.sin(ph * 2.02)) * np.where(t < n, np.minimum(t / 0.12, 1) * (1 - 0.35 * q), np.exp(-(t - n) / 0.03))
    squeal *= 0.75 + 0.25 * np.sin(TAU * 31 * t)
    hiss = bp(r.standard_normal(len(t)), 2200, 11000) * np.where(t < n, 0.08, 0.55 * np.exp(-np.maximum(t - n - 0.04, 0) / 0.24) * np.minimum(np.maximum(t - n, 0) / 0.02, 1))
    out = squeal * 0.30 + hiss
    place(out, boom(0.6, 90, 46, 136, 0.5), n, 0.8)
    return norm(mixwet(fade(out, 0.01, 0.1), -17, rt=1.2))


def s_crickets(c):
    """The sound of no money. `len` in seconds."""
    n = c.get("len", 2.5)
    out = np.zeros((int((n + 0.2) * SR), 2))
    for who, (f, rate, p, g, off) in enumerate(((4320, 1.55, -0.55, 1.0, 0.10), (4710, 1.32, 0.6, 0.6, 0.45), (3980, 1.10, 0.1, 0.35, 0.8))):
        at = off
        while at < n:
            for k in range(3 if who else 4):
                t = tline(0.034)
                x = np.sin(TAU * f * t) * np.sin(np.pi * t / t[-1]) ** 1.5 * (0.7 + 0.3 * np.sin(TAU * 150 * t))
                y = pan(x, p) * g
                i = int((at + k * 0.052) * SR)
                m = min(len(y), len(out) - i)
                if m > 0:
                    out[i : i + m] += y[:m]
            at += 1 / rate
    return norm(mixwet(out, -16, rt=1.6))


def s_moth(c):
    n = c.get("len", 1.4)
    t = tline(n)
    x = lp(rng(137).standard_normal(len(t)), 1500) * (0.5 + 0.5 * np.sin(TAU * (19 + 5 * np.sin(TAU * 1.3 * t)) * t)) ** 3
    return norm(fade(x * np.sin(np.pi * t / n) ** 0.5, 0.05, 0.1))


def s_neon(c):
    """A sign deciding to work."""
    t = tline(0.9)
    on = np.where(t < 0.05, 1, np.where(t < 0.10, 0.1, np.exp(-np.maximum(t - 0.1, 0) / 0.35)))
    x = lp(sum(np.sign(np.sin(TAU * f * t)) for f in (120, 240.6, 361)), 4200) * on
    out = np.zeros(len(t))
    out += x * 0.22
    for at in (0, 0.10):
        place(out, struck((2950, 4100, 6200), (0.012, 0.01, 0.008), 0.06, 138, 1.0), at, 0.9)
    return norm(fade(out, 0.0005, 0.2))


def s_station(c):
    """Ding ding: all aboard."""
    out = np.zeros(int(1.4 * SR))
    for at in (0, 0.20):
        place(out, struck((1320, 2710, 3580, 5160), (0.42, 0.30, 0.20, 0.12), 1.0, 139, 0.35), at)
    return norm(mixwet(out, -15, rt=1.2))


def s_page(c):
    """A calendar moving on without you."""
    w = whoosh(0.16, 0.55, 1500, 9500, 140, 0.5)
    out = np.zeros((int(0.3 * SR), 2))
    out[: len(w)] += w
    k = pan(struck((520, 910), (0.02, 0.015), 0.08, 141, 0.7))
    i = int(0.12 * SR)
    out[i : i + len(k)] += k * 0.8
    return norm(out)


def s_whistle(c):
    """A slide whistle. `pitch` below 1 slides down, above 1 up; `len` in seconds."""
    n = c.get("len", 0.8)
    t = tline(n)
    down = c.get("pitch", 0.5) < 1
    q = t / n
    f = 1750 * 2 ** (-2.0 * q**1.2) if down else 560 * 2 ** (1.7 * q**1.3)
    f = f * (1 + 0.012 * np.sin(TAU * 6.5 * t))
    x = np.sin(TAU * np.cumsum(f) / SR) + 0.12 * np.sin(TAU * np.cumsum(2 * f) / SR)
    x += bp(rng(142).standard_normal(len(t)), 1000, 6000) * 0.10
    return norm(mixwet(fade(x * (1 - 0.4 * q), 0.03, 0.08), -16, rt=1.0))


def s_gulp(c):
    t = tline(0.22)
    f = 260 * 2 ** (-1.4 * t / 0.22) * (1 + 0.8 * np.exp(-(((t - 0.12) / 0.018) ** 2)))
    x = np.sin(TAU * np.cumsum(f) / SR) * np.sin(np.pi * t / 0.22) ** 0.8
    return norm(fade(lp(x, 1200), 0.004, 0.03))


# --- the detective -------------------------------------------------------------------------------------------

def s_rain(c):
    """Rain on a window, all night. `len` in seconds."""
    n = c.get("len", 20)
    t = tline(n)
    r = rng(150)
    out = np.stack([bp(r.standard_normal(len(t)), 900, 11000) * 0.10 + lp(r.standard_normal(len(t)), 500) * 0.10 for _ in (0, 1)], 1)
    for i in range(int(n * 34)):
        d = r.uniform(0.002, 0.007)
        k = tline(d * 6)
        x = np.sin(TAU * r.uniform(1500, 5200) * k) * np.exp(-k / d)
        y = pan(x, r.uniform(-1, 1)) * r.uniform(0.06, 0.40) ** 1.3
        j = int(r.uniform(0, n - 0.1) * SR)
        out[j : j + len(y)] += y[: len(out) - j]
    return norm(fade(out, 0.8, 0.6))


def s_thunder(c):
    t = tline(3.4)
    r = rng(151)
    x = lp(r.standard_normal(len(t)), 190, 3) * (np.exp(-t / 1.1) + 0.8 * np.exp(-(((t - 0.7) / 0.35) ** 2)) + 0.5 * np.exp(-(((t - 1.5) / 0.4) ** 2)))
    x += bp(r.standard_normal(len(t)), 200, 1400) * np.exp(-t / 0.16) * 0.10
    return norm(mixwet(fade(x, 0.02, 0.8), -10, rt=2.8, low_cut=60))


def s_switch(c):
    """The slide of a torch."""
    out = np.zeros(int(0.2 * SR))
    place(out, struck((1500, 2600, 4300), (0.008, 0.007, 0.005), 0.05, 152, 0.9), 0, 0.6)
    place(out, struck((980, 2150, 3700), (0.012, 0.01, 0.007), 0.06, 153, 1.0), 0.035)
    return norm(out)


def s_breaker(c):
    """A lamp the size of a car being switched on in a hall."""
    out = np.zeros(int(1.6 * SR))
    place(out, struck((170, 420, 930, 1710, 2880), (0.10, 0.07, 0.05, 0.03, 0.02), 0.4, 154 + c.get("n", 0), 0.9), 0)
    place(out, lp(kick(62, 0.9, 0.3), 700), 0, 0.8)
    t = tline(1.2)
    hum = lp(np.sign(np.sin(TAU * 100 * t)) + 0.5 * np.sign(np.sin(TAU * 200 * t)), 900) * np.exp(-t / 0.45) * 0.07
    place(out, fade(hum, 0.01, 0.2), 0.02)
    return norm(mixwet(out, -8, rt=2.4, seed=31, predelay=0.03))


def s_rattle(c):
    """A cup that wishes it were elsewhere. `len` in seconds."""
    n = c.get("len", 1.0)
    out = np.zeros(int((n + 0.2) * SR))
    r = rng(155)
    at = 0.0
    while at < n:
        place(out, struck((1720, 2660, 4120), (0.018, 0.014, 0.01), 0.08, 156 + int(r.integers(3)), 0.5), at, r.uniform(0.35, 1.0))
        at += r.uniform(0.038, 0.062)
    return norm(out)


def s_clock(c):
    n = c.get("n", 0)
    out = np.zeros(int(0.35 * SR))
    place(out, struck(((2380, 3760, 5210), (1840, 3010, 4480))[n % 2], (0.02, 0.015, 0.010), 0.12, 157 + n % 2, 0.7), 0)
    place(out, struck((620, 1100), (0.03, 0.02), 0.12, 159, 0.1), 0, 0.5)
    return norm(mixwet(out, -14, rt=1.1))


def s_flash(c):
    """A press camera: the shutter, the bulb, the whine of the next one."""
    out = np.zeros((int(1.1 * SR), 2))
    k = pan(struck((760, 1890, 3240, 5200), (0.02, 0.016, 0.01, 0.008), 0.1, 160, 1.0))
    out[: len(k)] += k
    t = tline(0.35)
    puff = np.stack([bp(rng(161 + i).standard_normal(len(t)), 700, 9000) * np.exp(-t / 0.055) for i in (0, 1)], 1)
    out[int(0.012 * SR) : int(0.012 * SR) + len(t)] += puff * 0.9
    t = tline(0.9)
    w = np.sin(TAU * np.cumsum(5200 + 4200 * t / 0.9) / SR) * np.sin(np.pi * t / 0.9) * 0.035
    out[: len(t)] += pan(w)
    return norm(mixwet(fade(out, 0.0002, 0.1), -15, rt=1.4))


def s_marker(c):
    """A felt tip going round something important."""
    t = tline(c.get("len", 0.2))
    q = t / t[-1]
    x = bp(rng(163 + int(c["f"]) % 7).standard_normal(len(t)), 1800, 7000) * 0.5
    f = 1350 + 500 * np.sin(TAU * q) + 260 * q
    x += np.sin(TAU * np.cumsum(f) / SR) * 0.35 * (0.5 + 0.5 * np.sin(TAU * 47 * t))
    return norm(fade(x * np.sin(np.pi * q) ** 0.6, 0.004, 0.02))


def s_clang(c):
    """One prison bar. `pitch` sets how long it is."""
    p = c.get("pitch", 1)
    x = struck([f * p for f in (196, 412, 733, 1187, 1790, 2610, 3720)], (0.9, 0.7, 0.5, 0.36, 0.24, 0.16, 0.1), 1.8, 165, 0.7)
    place(x, lp(kick(64, 1.0, 0.3), 900), 0, 0.9)
    return norm(mixwet(x, -10, rt=2.2, seed=32))


def s_stamp(c):
    """Rubber on paper on a very old desk."""
    out = np.zeros(int(0.8 * SR))
    place(out, boom(0.6, 120, 48, 166, 0.9), 0)
    place(out, struck((240, 520, 890), (0.05, 0.03, 0.02), 0.2, 167, 1.0), 0, 0.8)
    # The slap is what a phone's speaker can play of it: paper first, then the desk.
    t = tline(0.20)
    place(out, bp(rng(168).standard_normal(len(t)), 1200, 6500) * np.exp(-t / 0.030), 0.002, 0.85)
    place(out, bp(rng(169).standard_normal(len(t)), 380, 1500) * np.exp(-t / 0.048), 0.0, 1.5)
    return norm(mixwet(out, -13, rt=1.4, seed=33))


def s_step(c):
    """A leather sole on a wet street. `n` alternates the feet."""
    n = c.get("n", 0) % 2
    out = np.zeros(int(0.5 * SR))
    place(out, struck(((310, 640, 1220), (275, 580, 1090))[n], (0.022, 0.016, 0.010), 0.1, 170 + n, 1.0), 0)
    place(out, struck((420, 960, 1900), (0.012, 0.010, 0.007), 0.08, 172 + n, 0.8), 0.075, 0.45)
    return norm(mixwet(out, -11, rt=1.8))


def s_knock(c):
    """Something flat put down on wood."""
    out = np.zeros(int(0.4 * SR))
    place(out, struck((205, 390, 810, 1460), (0.045, 0.035, 0.02, 0.012), 0.2, 174, 0.8), 0)
    place(out, struck((260, 520, 990), (0.03, 0.02, 0.012), 0.15, 175, 0.5), 0.045, 0.35)
    return norm(mixwet(out, -18, rt=0.8))


# --- the fall ------------------------------------------------------------------------------------------------

def s_vibrate(c):
    """A phone buzzing its way across a wooden counter."""
    n = c.get("len", 0.33)
    t = tline(n)
    motor = np.sign(np.sin(TAU * 158 * t + 0.6 * np.sin(TAU * 79 * t))) * 0.5 + np.sin(TAU * 158 * t)
    r = rng(180)
    chatter = bp(r.standard_normal(len(t)), 300, 3200) * (0.5 + 0.5 * np.sign(np.sin(TAU * 158 * t))) * 0.55
    wood = peak_eq(peak_eq(motor * 0.5 + chatter, 230, 9, 2.0), 610, 6, 2.0)
    env = np.minimum(t / 0.02, 1) * np.minimum((n - t) / 0.03, 1)
    return norm(mixwet(fade(lp(wood, 5200) * env, 0.004, 0.02), -20, rt=0.6))


def s_slide(c):
    """Glass and aluminium letting go of a table edge."""
    t = tline(c.get("len", 0.4))
    q = t / t[-1]
    x = bp(rng(181).standard_normal(len(t)), 700, 4600) * q**1.4
    x += np.sin(TAU * np.cumsum(420 + 260 * q) / SR) * 0.12 * q
    return norm(fade(x, 0.02, 0.006))


def s_smash(c):
    """Four hundred grams of consequences."""
    x = shatter(52, 1.9)
    k = pan(boom(0.9, 130, 40, 182, 1.0))
    x[: len(k)] += k * 1.1
    s = pan(struck((610, 1240, 2350, 3900), (0.03, 0.02, 0.015, 0.01), 0.15, 183, 1.0))
    x[: len(s)] += s * 0.8
    for at, g in ((0.26, 0.34), (0.40, 0.18)):
        i = int(at * SR)
        x[i : i + len(s)] += s * g
    return norm(mixwet(x, -17, rt=1.1, seed=34))


def s_tube(c):
    """A fluorescent tube, thinking about it."""
    out = np.zeros(int(1.5 * SR))
    for at, g in ((0.0, 0.8), (0.15, 0.6), (0.30, 1.0)):
        place(out, struck((3300, 5150, 7400), (0.03, 0.022, 0.012), 0.12, 184, 0.5), at, g)
    t = tline(1.1)
    hum = lp(np.sign(np.sin(TAU * 100 * t)) * 0.6 + np.sin(TAU * 300 * t) * 0.3, 1300) * np.exp(-t / 0.5) * 0.10
    place(out, fade(hum, 0.01, 0.2), 0.32)
    return norm(mixwet(out, -15, rt=1.3))


def s_glitch(c):
    """A screen saying goodbye. `len` in seconds."""
    n = c.get("len", 0.5)
    r = rng(185)
    out = np.zeros(int(n * SR))
    at = 0.0
    while at < n - 0.02:
        d = r.uniform(0.012, 0.05)
        t = tline(d)
        x = np.sign(np.sin(TAU * r.choice([90, 180, 640, 1280, 2600]) * t)) * 0.5 + r.standard_normal(len(t)) * 0.3
        if r.random() < 0.62:
            place(out, x, at, r.uniform(0.3, 1.0))
        at += d
    return norm(fade(lp(out, 6500), 0.002, 0.02))


def s_poweroff(c):
    t = tline(0.5)
    f = 900 * np.exp(-t / 0.09) + 60
    return norm(fade(np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / 0.13), 0.002, 0.1))


ALL = {k[2:]: v for k, v in list(globals().items()) if k.startswith("s_")}


def lay(cues, seconds):
    """Places every cue on a stereo bus. Gains are dBFS peaks."""
    bus = Bus(seconds)
    for c in cues:
        x = ALL[c["sound"]](c)
        assert np.isfinite(x).all(), f"{c['sound']} at {c['f']} is not a sound"
        g = 10 ** (c.get("gain", 0) / 20)
        if x.ndim == 1:
            x = pan(x, c.get("pan", 0))
        elif "pan" in c:
            p = c["pan"]
            x = x * np.array([min(1, 1 - p), min(1, 1 + p)])
        bus.add(x, c["f"] / 60, g)
    return bus.a
