"""A small synthesiser: every note and sound effect in the films is generated here, so there is nothing to licence.

Mono sounds are 1-D float arrays, stereo ones are (n, 2). All at 48 kHz.
"""
import numpy as np
from functools import lru_cache
from scipy import signal
from scipy.ndimage import maximum_filter1d, uniform_filter1d

SR = 48_000
TAU = 2 * np.pi
NOTES = {"C": 0, "C#": 1, "Db": 1, "D": 2, "D#": 3, "Eb": 3, "E": 4, "F": 5, "F#": 6, "Gb": 6, "G": 7, "G#": 8, "Ab": 8, "A": 9, "A#": 10, "Bb": 10, "B": 11}


KEY = 0  # semitones: each film sits in its own key


def set_key(semitones):
    global KEY
    KEY = semitones


def hz(note):
    """'A4' -> 440.0, moved to the film's key."""
    name, octave = note[:-1], int(note[-1])
    return 440.0 * 2 ** ((NOTES[name] + 12 * (octave + 1) - 69 + KEY) / 12)


def rng(seed):
    return np.random.default_rng(seed)


def tline(sec):
    return np.arange(int(sec * SR)) / SR


def fade(x, a=0.002, r=0.01):
    x = x.copy()
    na, nr = max(1, int(a * SR)), max(1, int(r * SR))
    ramp_a = np.sin(np.linspace(0, np.pi / 2, na)) ** 2
    ramp_r = np.cos(np.linspace(0, np.pi / 2, nr)) ** 2
    if x.ndim == 2:
        ramp_a, ramp_r = ramp_a[:, None], ramp_r[:, None]
    x[:na] *= ramp_a
    x[-nr:] *= ramp_r
    return x


def filt(x, kind, fc, order=2):
    fc = np.clip(fc, 10, SR / 2 * 0.98)
    return signal.sosfilt(signal.butter(order, fc, kind, fs=SR, output="sos"), x, axis=0)


lp = lambda x, fc, order=2: filt(x, "lowpass", fc, order)
hp = lambda x, fc, order=2: filt(x, "highpass", fc, order)
bp = lambda x, lo, hi, order=2: filt(x, "bandpass", [lo, hi], order)


def peak_eq(x, f, gain_db, q=1.0):
    a = 10 ** (gain_db / 40)
    w = TAU * f / SR
    al = np.sin(w) / (2 * q)
    b = np.array([1 + al * a, -2 * np.cos(w), 1 - al * a])
    c = np.array([1 + al / a, -2 * np.cos(w), 1 - al / a])
    return signal.lfilter(b / c[0], c / c[0], x, axis=0)


def shelf(x, f, gain_db, high=True):
    a = 10 ** (gain_db / 40)
    w = TAU * f / SR
    al = np.sin(w) / 2 * np.sqrt(2)
    cs, sq = np.cos(w), 2 * np.sqrt(a) * al
    s = 1 if high else -1
    b = np.array([a * ((a + 1) + s * (a - 1) * cs + sq), -s * 2 * a * ((a - 1) + s * (a + 1) * cs), a * ((a + 1) + s * (a - 1) * cs - sq)])
    c = np.array([(a + 1) - s * (a - 1) * cs + sq, s * 2 * ((a - 1) - s * (a + 1) * cs), (a + 1) - s * (a - 1) * cs - sq])
    return signal.lfilter(b / c[0], c / c[0], x, axis=0)


def sat(x, drive=1.5):
    return np.tanh(x * drive) / np.tanh(drive)


def pan(x, p=0.0):
    """Mono to stereo, constant power; p from -1 (left) to 1 (right)."""
    a = (p + 1) * np.pi / 4
    return np.stack([x * np.cos(a), x * np.sin(a)], 1) * np.sqrt(2) * 0.7071 * 1.4142 / 1.4142


def widen(x, ms=11, amount=0.35, seed=0):
    """Mono to stereo with short, different, filtered echoes on each side."""
    d = int(ms / 1000 * SR)
    left, right = np.zeros(len(x) + 2 * d), np.zeros(len(x) + 2 * d)
    left[: len(x)] += x
    right[: len(x)] += x
    e = hp(x, 400)
    left[d : d + len(x)] += e * amount
    right[int(d * 1.37) : int(d * 1.37) + len(x)] += e * amount
    return np.stack([left, right], 1)


class Bus:
    """A stereo track that sounds are placed on, by time in seconds."""

    def __init__(self, seconds):
        self.a = np.zeros((int(seconds * SR) + SR, 2))

    def add(self, x, at, gain=1.0, p=0.0):
        if x.ndim == 1:
            x = pan(x, p)
        i = int(round(at * SR))
        if i < 0:
            x, i = x[-i:], 0
        n = min(len(x), len(self.a) - i)
        if n > 0:
            self.a[i : i + n] += x[:n] * gain
        return self


@lru_cache(None)
def _ir(rt, bright, predelay, seed):
    n = int(rt * 1.25 * SR)
    t = np.arange(n) / SR
    r = rng(seed)
    out = np.zeros((n, 2))
    for lo, hi, k in ((60, 300, 0.9), (300, 1500, 1.0), (1500, 5000, 0.78), (5000, 15000, 0.45 * bright)):
        noise = r.standard_normal((n, 2))
        band = bp(noise, lo, min(hi, SR * 0.48))
        out += band * np.exp(-6.9 * t / (rt * k))[:, None] * (1.0 if hi < 5000 else 0.9)
    for k in range(9):
        i = int((0.004 + 0.031 * r.random()) * SR)
        out[i, k % 2] += (r.random() * 0.6 + 0.4) * 9 * (1 - k / 12)
    out[: int(0.004 * SR)] *= np.linspace(0, 1, int(0.004 * SR))[:, None]
    out = np.concatenate([np.zeros((int(predelay * SR), 2)), out])
    return out / np.sqrt((out**2).sum(0).mean())


def reverb(x, rt=1.6, bright=1.0, predelay=0.014, seed=1, low_cut=220):
    if x.ndim == 1:
        x = pan(x)
    ir = _ir(rt, bright, predelay, seed)
    wet = np.stack([signal.fftconvolve(hp(x[:, c], low_cut), ir[:, c]) for c in (0, 1)], 1)
    return wet


def mixwet(x, wet_db=-14, **kw):
    if x.ndim == 1:
        x = pan(x)
    w = reverb(x, **kw) * 10 ** (wet_db / 20)
    w[: len(x)] += x
    return w


def echo(x, beat, fb=0.38, n=5, damp=3500, ping=True):
    """Ping-pong delay."""
    if x.ndim == 1:
        x = pan(x)
    d = int(beat * SR)
    out = np.zeros((len(x) + d * n, 2))
    cur = x.copy()
    for k in range(1, n + 1):
        cur = lp(cur, damp) * fb
        c = cur[:, ::-1] if ping and k % 2 else cur
        w = np.array([1.25, 0.55]) if ping and k % 2 else np.array([0.55, 1.25])
        out[d * k : d * k + len(x)] += c * (w if ping else 1)
    return out


# --- instruments ---------------------------------------------------------------------------------------------

@lru_cache(None)
def kick(tone=47.0, punch=1.0, length=0.42):
    t = tline(length)
    f = tone + 105 * punch * np.exp(-t / 0.021) + 42 * np.exp(-t / 0.075)
    body = np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / 0.15) * (1 - np.exp(-t / 0.0012))
    click = hp(rng(3).standard_normal(len(t)), 2500) * np.exp(-t / 0.0028) * 0.16
    knock = np.sin(TAU * 210 * t) * np.exp(-t / 0.012) * 0.22
    return fade(sat(body * 1.15 + click + knock, 1.7), 0.0005, 0.06) * 0.95


@lru_cache(None)
def clap(seed=5, length=0.34):
    t = tline(length)
    r = rng(seed)
    out = np.zeros((len(t), 2))
    for c in (0, 1):
        n = r.standard_normal(len(t))
        e = np.zeros(len(t))
        for k, d in enumerate((0.0, 0.009, 0.0185, 0.029)):
            s = t - d - c * 0.0006
            e += np.where(s >= 0, np.exp(-np.maximum(s, 0) / (0.0042 if k < 3 else 0.062)), 0) * (0.7 if k < 3 else 1.0)
        out[:, c] = bp(n, 850, 4200) * e + hp(n, 6000) * e * 0.12
    body = np.sin(TAU * 190 * t) * np.exp(-t / 0.03) * 0.25
    return fade(sat(out * 0.62 + body[:, None], 1.4), 0.0005, 0.05)


@lru_cache(None)
def hat(kind="closed", seed=7):
    dec = {"closed": 0.026, "pedal": 0.05, "open": 0.15}[kind]
    t = tline(dec * 5 + 0.02)
    metal = sum(np.sign(np.sin(TAU * f * t + i)) for i, f in enumerate((3170, 4230, 5410, 6370, 7890, 9130))) / 6
    n = rng(seed).standard_normal(len(t))
    x = hp(metal * 0.55 + n * 0.55, 7200, 4) * np.exp(-t / dec)
    return fade(peak_eq(x, 10500, 3, 0.8), 0.0004, 0.015) * 0.5


@lru_cache(None)
def shaker(seed=9, up=False):
    t = tline(0.09)
    n = rng(seed).standard_normal(len(t))
    e = np.minimum(t / (0.018 if up else 0.008), 1) * np.exp(-np.maximum(t - 0.01, 0) / 0.022)
    return fade(bp(n, 5200, 12500) * e, 0.002, 0.02) * 0.4


@lru_cache(None)
def rimshot():
    t = tline(0.12)
    x = np.sin(TAU * 1680 * t) * np.exp(-t / 0.011) + 0.7 * np.sin(TAU * 820 * t) * np.exp(-t / 0.018)
    x += hp(rng(2).standard_normal(len(t)), 3000) * np.exp(-t / 0.004) * 0.3
    return fade(x, 0.0004, 0.02) * 0.55


@lru_cache(None)
def drip(freq=880.0, glide=0.55, dec=0.085, length=0.45, tick=0.05):
    """A water drop: a bubble that rings while its pitch climbs."""
    t = tline(length)
    f = freq * (1 + glide * (1 - np.exp(-t / 0.055)))
    x = np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / dec) * (1 - np.exp(-t / 0.0025))
    x += 0.22 * np.sin(TAU * np.cumsum(f * 2.02) / SR) * np.exp(-t / (dec * 0.45)) * (1 - np.exp(-t / 0.002))
    x += hp(rng(int(freq)).standard_normal(len(t)), 4000) * np.exp(-t / 0.0022) * tick
    return fade(x, 0.0006, 0.05)


@lru_cache(None)
def pluck(freq, length=0.9, bright=1.0, dec=0.30, inharm=0.0004):
    """A soft mallet: upper partials die away first."""
    t = tline(length)
    x = np.zeros(len(t))
    r = rng(int(freq * 10))
    for k in range(1, 26):
        fk = freq * k * np.sqrt(1 + inharm * k * k)
        if fk > 15000:
            break
        amp = (1 / k**1.05) * np.exp(-((k - 1) / (9 * bright)) ** 1.2)
        x += amp * np.sin(TAU * fk * t + r.random() * 0.6) * np.exp(-t * (1 / dec + (k - 1) * 2.4 / bright))
    x += bp(r.standard_normal(len(t)), 1500, 6000) * np.exp(-t / 0.004) * 0.10
    return fade(x * (1 - np.exp(-t / 0.0014)), 0.0006, 0.08) * 0.5


@lru_cache(None)
def bell(freq, length=1.8, dec=0.7):
    t = tline(length)
    x = np.zeros(len(t))
    for r, a, d in ((1, 1, 1), (2.0, 0.45, 0.7), (2.76, 0.28, 0.42), (4.07, 0.16, 0.3), (5.4, 0.10, 0.2), (8.1, 0.05, 0.12)):
        if freq * r < 16000:
            x += a * np.sin(TAU * freq * r * t) * np.exp(-t / (dec * d))
    return fade(x * (1 - np.exp(-t / 0.0012)), 0.0006, 0.2) * 0.42


@lru_cache(None)
def bass(freq, length=0.24, cutoff=900.0, res=0.4, env=1.0, glide_from=0.0):
    """A rounded synth bass: sine sub plus a saw and square whose filter snaps shut."""
    t = tline(length + 0.03)
    f = np.full(len(t), freq)
    if glide_from:
        f = freq + (glide_from - freq) * np.exp(-t / 0.02)
    ph = TAU * np.cumsum(f) / SR
    fc = 170 + cutoff * env * np.exp(-t / 0.075) + cutoff * 0.18
    x = np.zeros(len(t))
    for k in range(1, 40):
        fk = freq * k
        if fk > 7000:
            break
        ratio = fk / fc
        g = 1 / np.sqrt((1 - ratio**2) ** 2 + (ratio / (0.9 + res)) ** 2)
        x += (1 / k + (0.6 / k if k % 2 else 0)) * np.minimum(g, 2.2) * np.sin(ph * k + 0.3 * k)
    sub = np.sin(ph) * 1.1
    e = (1 - np.exp(-t / 0.0022)) * np.where(t < length, np.exp(-t / 0.55), np.exp(-length / 0.55) * np.exp(-(t - length) / 0.008))
    return fade(sat((x * 0.42 + sub * 0.75) * e, 1.5), 0.001, 0.012) * 0.62


def _saw(freq, t, phase):
    p = (freq * t + phase) % 1.0
    dt = freq / SR
    y = 2 * p - 1
    a = p < dt
    y[a] -= (p[a] / dt) * 2 - (p[a] / dt) ** 2 - 1
    b = p > 1 - dt
    q = (p[b] - 1) / dt
    y[b] -= q * q + 2 * q + 1
    return y


@lru_cache(None)
def stack(notes, length, cutoff=3200.0, attack=0.004, release=0.09, dec=0.0, seed=11, detune=0.0065, voices=5):
    """Detuned saws, wide in stereo. `notes` is a tuple of note names. Short `dec` makes a stab."""
    t = tline(length + release)
    r = rng(seed)
    out = np.zeros((len(t), 2))
    for n in notes:
        for v in range(voices):
            d = (v / (voices - 1) - 0.5) * 2
            s = _saw(hz(n) * (1 + d * detune), t, r.random())
            p = d * 0.85
            out += pan(s, p)
    out /= np.sqrt(len(notes) * voices)
    e = np.minimum(t / attack, 1.0)
    if dec:
        e = e * np.exp(-t / dec)
    e = e * np.where(t < length, 1.0, np.exp(-(t - length) / (release * 0.3)))
    if dec:
        # A brighter copy that fades faster stands in for a closing filter.
        lo = lp(out, cutoff * 0.38)
        hi = lp(out, cutoff) - lo
        out = lo + hi * np.exp(-t / (dec * 0.45))[:, None]
    else:
        out = lp(out, cutoff)
    return fade(out * e[:, None], 0.001, 0.02) * 0.30


# --- gestures ------------------------------------------------------------------------------------------------

def whoosh(length=0.5, peak=0.6, lo=300, hi=5200, seed=21, width=0.8, tone=0.0):
    """Air rushing past: noise through a band that rises and falls."""
    n = int(length * SR)
    r = rng(seed)
    t = np.linspace(0, 1, n)
    e = np.where(t < peak, (t / peak) ** 2.2, (1 - (t - peak) / (1 - peak)) ** 1.7)
    sweep = np.where(t < peak, t / peak, 1 - 0.75 * (t - peak) / (1 - peak))
    out = np.zeros((n, 2))
    edges = np.geomspace(lo, hi, 8)
    for c in (0, 1):
        noise = r.standard_normal(n)
        for i in range(7):
            centre = i / 6
            w = np.exp(-(((sweep - centre) / 0.24) ** 2))
            out[:, c] += bp(noise, edges[i], edges[i + 1] * 1.25) * w * (1.5 - centre * 0.6)
    p = np.linspace(-width, width, n)
    out[:, 0] *= np.sqrt((1 - p) / 2) * 1.35
    out[:, 1] *= np.sqrt((1 + p) / 2) * 1.35
    if tone:
        out += (np.sin(TAU * np.cumsum(tone * (0.6 + 0.8 * sweep)) / SR) * 0.25)[:, None]
    return fade(out * e[:, None], 0.004, 0.02) * 0.8


def riser(length, lo=250, hi=9000, seed=31, tone=("A3", "A4"), curve=2.0):
    n = int(length * SR)
    t = np.linspace(0, 1, n)
    r = rng(seed)
    out = np.zeros((n, 2))
    edges = np.geomspace(lo, hi, 9)
    for c in (0, 1):
        noise = r.standard_normal(n)
        for i in range(8):
            w = np.exp(-(((t**1.2 - i / 7) / 0.22) ** 2))
            out[:, c] += bp(noise, edges[i], edges[i + 1] * 1.2) * w
    f = hz(tone[0]) * (hz(tone[1]) / hz(tone[0])) ** (t**1.4)
    ph = TAU * np.cumsum(f) / SR
    s = sum(np.sin(ph * k * d) / k for k in range(1, 7) for d in (0.996, 1.004)) * 0.10
    trem = 0.62 + 0.38 * np.sign(np.sin(TAU * np.cumsum(4 + 12 * t**2) / SR))
    trem = uniform_filter1d(trem, 260)
    out += (s * trem)[:, None]
    return fade(out * (t**curve)[:, None], 0.02, 0.004) * 0.6


def boom(length=1.8, f0=62, f1=31, seed=41, noise=0.5):
    t = tline(length)
    f = f1 + (f0 - f1) * np.exp(-t / 0.16)
    x = np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / (length * 0.27)) * (1 - np.exp(-t / 0.002))
    k = lp(rng(seed).standard_normal(len(t)), 900) * np.exp(-t / 0.07) * noise
    return fade(sat(x * 1.1 + k, 1.6), 0.0008, 0.2)


def shatter(seed=51, length=1.7):
    """Breaking glass: a crack, then ringing shards that keep falling."""
    n = int(length * SR)
    t = np.arange(n) / SR
    r = rng(seed)
    out = np.zeros((n, 2))
    crack = np.stack([hp(r.standard_normal(n), 1800) * np.exp(-t / 0.022) for _ in (0, 1)], 1)
    crash = np.stack([bp(r.standard_normal(n), 2600, 13500) * np.exp(-t / 0.13) for _ in (0, 1)], 1)
    out += crack * 0.75 + crash * 0.40
    for i in range(150):
        at = 0.004 + r.exponential(0.15) if i < 100 else 0.10 + r.random() * 0.95
        if at > length - 0.15:
            continue
        f = np.exp(r.uniform(np.log(2100), np.log(11800)))
        d = r.uniform(0.012, 0.085) * (1.0 if i < 100 else 0.7)
        a = r.uniform(0.04, 0.20) * np.exp(-at * 1.6)
        m = min(int(d * 7 * SR), n - int(at * SR))
        tt = np.arange(m) / SR
        s = (np.sin(TAU * f * tt) + 0.5 * np.sin(TAU * f * 1.51 * tt + 1) + 0.3 * np.sin(TAU * f * 2.27 * tt)) * np.exp(-tt / d)
        i0 = int(at * SR)
        out[i0 : i0 + m] += pan(s * a, r.uniform(-0.9, 0.9))
    return fade(sat(out * 0.9, 1.3), 0.0004, 0.25) * 0.75


def splash(seed=61, length=1.1, size=1.0):
    """Liquid hitting liquid: a slap, a spray and a cloud of small bubbles."""
    n = int(length * SR)
    t = np.arange(n) / SR
    r = rng(seed)
    out = np.stack([bp(r.standard_normal(n), 380, 5200) * (np.exp(-t / 0.055) + 0.32 * np.exp(-((t - 0.13) / 0.09) ** 2)) for _ in (0, 1)], 1) * 0.55
    slap = np.sin(TAU * np.cumsum(150 * np.exp(-t / 0.05) + 62) / SR) * np.exp(-t / 0.09)
    out += slap[:, None] * 0.7
    for i in range(int(46 * size)):
        at = 0.02 + r.exponential(0.16)
        if at > length - 0.12:
            continue
        f = np.exp(r.uniform(np.log(420), np.log(2600)))
        b = drip(round(f, 1), r.uniform(0.3, 1.0), r.uniform(0.012, 0.045), 0.16, 0.0)
        i0 = int(at * SR)
        m = min(len(b), n - i0)
        out[i0 : i0 + m] += pan(b[:m] * r.uniform(0.05, 0.26) * np.exp(-at * 1.5), r.uniform(-0.9, 0.9))
    return fade(out, 0.0006, 0.2) * 0.8


def key_tick(seed=71, pitch=1.0):
    """A soft, dry keypad tap."""
    t = tline(0.05)
    x = np.sin(TAU * 1150 * pitch * t) * np.exp(-t / 0.0055) * 0.6 + np.sin(TAU * 330 * pitch * t) * np.exp(-t / 0.011) * 0.8
    x += bp(rng(seed).standard_normal(len(t)), 2200, 8000) * np.exp(-t / 0.0028) * 0.4
    return fade(x, 0.0003, 0.01) * 0.6


def pop(pitch=1.0, seed=81):
    """A bubble-wrap pop for things that appear."""
    t = tline(0.13)
    f = 420 * pitch * (1 + 1.4 * (1 - np.exp(-t / 0.018)))
    x = np.sin(TAU * np.cumsum(f) / SR) * np.exp(-t / 0.026)
    x += hp(rng(seed).standard_normal(len(t)), 3000) * np.exp(-t / 0.0016) * 0.25
    return fade(x, 0.0004, 0.03) * 0.8


def ding(notes=("E6", "B6"), gap=0.085):
    """A generic phone notification."""
    t = 1.1
    out = np.zeros(int(t * SR))
    for i, n in enumerate(notes):
        b = bell(hz(n), 0.9, 0.30)
        i0 = int(i * gap * SR)
        out[i0 : i0 + len(b)] += b[: len(out) - i0]
    return fade(out, 0.001, 0.2)


def buzz(length=0.22):
    """A disappointed error tone."""
    t = tline(length)
    x = sum(np.sin(TAU * 155 * k * t) / k for k in (1, 3, 5, 7)) + sum(np.sin(TAU * 164 * k * t) / k for k in (1, 3, 5))
    return fade(lp(x, 1500) * 0.4, 0.004, 0.03)


def reverse_swell(x, length=0.7, rt=1.8):
    """The reverb of a sound played backwards, to pull the ear into it."""
    w = reverb(x, rt=rt, predelay=0.0)[: int(length * SR)][::-1]
    e = np.linspace(0, 1, len(w)) ** 1.6
    return fade(w * e[:, None], 0.02, 0.002)


# --- mastering -----------------------------------------------------------------------------------------------

def sidechain(seconds, hits, depth=0.6, hold=0.03, rel=0.15):
    """A gain curve that dips on every hit."""
    n = int(seconds * SR) + SR
    g = np.ones(n)
    m = int((hold + rel * 5) * SR)
    t = np.arange(m) / SR
    dip = depth * np.where(t < hold, 1.0, np.exp(-(t - hold) / rel))
    for h in hits:
        i = int(h * SR)
        k = min(m, n - i)
        if k > 0:
            g[i : i + k] = np.minimum(g[i : i + k], 1 - dip[:k])
    return uniform_filter1d(g, int(0.004 * SR))


def compress(x, thresh_db=-16, ratio=2.5, attack=0.012, release=0.14, makeup=0.0):
    """Feed-forward compressor with a smoothed envelope."""
    level = np.abs(x).max(1)
    env = maximum_filter1d(level, int(attack * SR) | 1)
    a = np.exp(-1 / (release * SR))
    env = signal.lfilter([1 - a], [1, -a], env) * 1.0
    db = 20 * np.log10(np.maximum(env, 1e-6))
    over = np.maximum(db - thresh_db, 0)
    g = 10 ** ((-over * (1 - 1 / ratio) + makeup) / 20)
    return x * uniform_filter1d(g, int(0.004 * SR))[:, None]


def limit(x, ceiling_db=-1.2, look=0.004, release=0.06):
    """Look-ahead limiter, checked against 4x-oversampled peaks."""
    c = 10 ** (ceiling_db / 20)
    up = np.abs(signal.resample_poly(x, 4, 1, axis=0)).max(1)
    peak = up[: len(x) * 4].reshape(-1, 4).max(1)
    need = np.minimum(1.0, c / np.maximum(peak, 1e-9))
    w = int(look * SR) | 1
    g = -maximum_filter1d(-need, w)
    a = np.exp(-1 / (release * SR))
    # Recover slowly, drop at once: run the release filter on the reduction and keep whichever is lower.
    slow = 1 - signal.lfilter([1 - a], [1, -a], 1 - g)
    g = np.minimum(g, slow)
    g = uniform_filter1d(g, w)
    return x * g[:, None]
