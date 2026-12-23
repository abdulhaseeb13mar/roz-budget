"""Openings for films that do not start in the Roz groove: a breakup ballad, a fairground, a film noir and a long fall.

Each mood is a function of the cue sheet's music block that returns stereo audio from 0 up to the block's `stop`
(tails included). `music.score` puts the groove behind it. Everything is synthesised: there is nothing to licence.
"""
import numpy as np
from functools import lru_cache
from scipy.ndimage import uniform_filter1d
from synth import *

BEAT = 0.5  # 120 BPM


# --- instruments ---------------------------------------------------------------------------------------------

@lru_cache(None)
def piano(note, length=2.4, vel=0.6):
    """An upright with the practice felt down: three strings a key, a hammer, two rates of decay."""
    f0 = hz(note)
    midi = 69 + 12 * np.log2(f0 / 440)
    t = tline(length)
    stiff = 0.00022 * 2 ** ((midi - 54) / 10)
    out = np.zeros((len(t), 2))
    r = rng(int(f0 * 3))
    for k in range(1, 26):
        fk = f0 * k * np.sqrt(1 + stiff * k * k)
        if fk > 9500:
            break
        amp = k ** -(1.35 - 0.55 * vel) * abs(np.sin(np.pi * k * 0.127)) * 2.4 * np.exp(-fk / (900 + 3600 * vel))
        slow = 3.4 * 2 ** (-(midi - 57) / 17) / (1 + 0.20 * k)
        env = 0.66 * np.exp(-t / (slow * 0.17)) + 0.34 * np.exp(-t / slow)
        for cents, p in ((-0.8, -0.3), (0.1, 0.0), (0.9, 0.3)):
            s = np.sin(TAU * fk * 2 ** (cents / 1200) * t + r.random() * 0.7) * env * amp / 3
            out += pan(s, np.clip(p + (midi - 62) / 50, -0.8, 0.8))
    hammer = bp(r.standard_normal(len(t)), 180, 1900) * np.exp(-t / 0.009) * 0.10 * vel + np.sin(TAU * 92 * t) * np.exp(-t / 0.03) * 0.09
    out = (out + pan(hammer)) * (1 - np.exp(-t / 0.0016))[:, None]
    return fade(out, 0.0008, min(0.25, length * 0.3)) * 0.55


def _saw_of(phase, step):
    """A band-limited saw from a running phase, so pitch can bend."""
    p = phase % 1.0
    y = 2 * p - 1
    a = p < step
    y[a] -= (p[a] / step[a]) * 2 - (p[a] / step[a]) ** 2 - 1
    b = p > 1 - step
    q = (p[b] - 1) / step[b]
    y[b] -= q * q + 2 * q + 1
    return y


def _wood(x):
    """The body of a string instrument."""
    for f, g, q in ((285, 4, 1.4), (460, 3, 1.6), (720, -3, 1.2), (1150, 2.5, 1.5), (2600, 4, 1.0)):
        x = peak_eq(x, f, g, q)
    return x


@lru_cache(None)
def strings(notes, length, attack=0.4, release=0.7, cutoff=2600, seed=5, voices=5, tremolo=0.0):
    """A string section. `tremolo` 0…1 makes the bows shiver."""
    t = tline(length + release)
    r = rng(seed)
    out = np.zeros((len(t), 2))
    for n in notes:
        for _ in range(voices):
            vib = 1 + 0.0034 * np.sin(TAU * (4.9 + r.random()) * t + r.random() * TAU) * np.minimum(t / 0.6, 1)
            step = hz(n) * 2 ** (r.normal(0, 7) / 1200) * vib / SR
            s = _saw_of(np.cumsum(step) + r.random(), step)
            if tremolo:
                s = s * (1 - tremolo * (0.5 + 0.5 * np.sin(TAU * (12.5 + r.random() * 2) * t + r.random() * TAU)))
            out += pan(s, r.uniform(-0.85, 0.85))
    out = lp(_wood(out / np.sqrt(len(notes) * voices)), cutoff)
    env = np.minimum(t / attack, 1) ** 1.4 * np.where(t < length, 1.0, np.exp(-(t - length) / (release * 0.35)))
    return fade(out * env[:, None], 0.002, 0.08) * 0.24


def sing(line, glide=0.05, cutoff=4200, seed=3, vib=0.28):
    """One player, one bow: `line` is [(note, start, length)…]. Pitch slides from note to note."""
    end = max(s + d for _, s, d in line) + 0.5
    t = tline(end)
    semis, level = np.zeros(len(t)), np.zeros(len(t))
    cur = None
    for n, s, d in line:
        v = 12 * np.log2(hz(n) / 440)
        i, j = int(s * SR), min(len(t), int((s + d) * SR))
        semis[i:] = v if cur is None else v + (cur - v) * np.exp(-(t[i:] - s) / glide)
        e = np.minimum((t[i:j] - s) / 0.11, 1) * (0.72 + 0.28 * np.sin(np.pi * np.clip((t[i:j] - s) / d, 0, 1)))
        level[i:j] = np.maximum(level[i:j], e)
        semis[i:j] += vib * np.sin(TAU * 5.3 * t[i:j]) * np.clip((t[i:j] - s - 0.16) / 0.3, 0, 1)
        cur = v
    level = uniform_filter1d(level, int(0.05 * SR))
    step = 440 * 2 ** (semis / 12) / SR
    x = _saw_of(np.cumsum(step), step)
    x = lp(_wood(x), cutoff) + bp(rng(seed).standard_normal(len(t)), 2000, 6000) * 0.02
    return fade(x * level, 0.005, 0.1) * 0.30


@lru_cache(None)
def vibe(note, length=2.8, vel=0.6, motor=5.4):
    """A vibraphone bar over a turning fan."""
    f = hz(note)
    t = tline(length)
    x = np.sin(TAU * f * t) * np.exp(-t / 1.15)
    x += (0.10 + 0.22 * vel) * np.sin(TAU * f * 3.98 * t) * np.exp(-t / 0.30)
    x += 0.07 * vel * np.sin(TAU * min(f * 9.9, 15000) * t) * np.exp(-t / 0.07)
    x += lp(rng(int(f)).standard_normal(len(t)), 1400) * np.exp(-t / 0.006) * 0.12
    a = 1 - 0.34 * (0.5 + 0.5 * np.sin(TAU * motor * t + 1.0))
    b = 1 - 0.34 * (0.5 + 0.5 * np.sin(TAU * motor * t + 2.4))
    y = np.stack([x * a, x * b], 1) * (1 - np.exp(-t / 0.0014))[:, None]
    return fade(y, 0.0006, 0.4) * 0.42


@lru_cache(None)
def ride(seed=0, edge=0.0):
    """A ride cymbal: the stick's ping, then a wash. `edge` 0…1 leans into the wash."""
    t = tline(1.5)
    r = rng(400 + seed)
    x = np.zeros(len(t))
    for _ in range(26):
        f = np.exp(r.uniform(np.log(1900), np.log(11500)))
        x += np.sin(TAU * f * t + r.random() * TAU) * np.exp(-t / r.uniform(0.10, 0.55)) * r.uniform(0.3, 1)
    x = x / 9 + np.sin(TAU * 4350 * t) * np.exp(-t / 0.035) * (0.5 - 0.3 * edge)
    x += bp(r.standard_normal(len(t)), 5200, 15000) * np.exp(-t / 0.35) * (0.14 + 0.5 * edge)
    return fade(hp(x, 1500), 0.0005, 0.4) * 0.34


def crash(seed=0, length=2.6):
    t = tline(length)
    r = rng(440 + seed)
    out = np.stack([bp(r.standard_normal(len(t)), 2200, 15000) for _ in (0, 1)], 1)
    out *= (np.exp(-t / 0.10) * 0.5 + np.exp(-t / (length * 0.27)))[:, None]
    ring = sum(np.sin(TAU * np.exp(r.uniform(np.log(900), np.log(7000))) * t + i) * np.exp(-t / r.uniform(0.3, 1.0)) for i in range(18)) / 14
    return fade(out * 0.36 + pan(ring) * 0.4, 0.0006, 0.6) * 0.8


@lru_cache(None)
def brush(kind="tap", seed=0):
    """Wire brushes on a snare: `tap`, or a `sweep` that goes round."""
    r = rng(460 + seed)
    if kind == "tap":
        t = tline(0.24)
        x = bp(r.standard_normal(len(t)), 900, 7500) * (1 - np.exp(-t / 0.004)) * np.exp(-t / 0.042)
        x += np.sin(TAU * 196 * t) * np.exp(-t / 0.05) * 0.22
        return fade(x, 0.001, 0.06) * 0.6
    t = tline(0.56)
    x = bp(r.standard_normal(len(t)), 1700, 8200) * np.sin(np.pi * np.clip(t / 0.5, 0, 1)) ** 1.6
    return fade(x, 0.01, 0.05) * 0.20


def horn(note, length, vel=0.7, scoop=-0.7, vib=0.24, fall=0.0, mute=1.0, wah=None, seed=0):
    """A trumpet (or, low down, a trombone). `mute` 1 is a tin can on the bell; `wah` opens a plunger: (from, to)."""
    t = tline(length + 0.12)
    f0 = hz(note)
    q = np.clip((t - length * 0.62) / (length * 0.38), 0, 1)
    semis = scoop * np.exp(-t / 0.045) + fall * q**1.6 + vib * np.sin(TAU * 5.5 * t) * np.clip((t - 0.24) / 0.3, 0, 1)
    ph = TAU * np.cumsum(f0 * 2 ** (semis / 12)) / SR
    env = np.minimum(t / 0.034, 1) * np.where(t < length, 0.8 + 0.2 * np.exp(-t / 0.12), 0)
    env = np.maximum(uniform_filter1d(env, int(0.022 * SR)), 0) * vel
    x = np.zeros(len(t))
    open_ = None if wah is None else wah[0] + (wah[1] - wah[0]) * np.clip(t / (length * 0.55), 0, 1)
    for k in range(1, 30):
        fk = f0 * k
        if fk > 10500:
            break
        tin = 0.16 * np.exp(-(((fk - 480) / 330) ** 2)) + 1.0 * np.exp(-(((fk - 1650) / 430) ** 2)) + 0.6 * np.exp(-(((fk - 2900) / 620) ** 2)) + 0.22 * np.exp(-(((fk - 5000) / 1500) ** 2))
        brass = (1 + 1.3 * np.exp(-(((fk - 1150) / 600) ** 2))) / k**0.75 * np.exp(-fk / 3800)
        h = tin * mute + brass * (1 - mute)
        if open_ is not None:
            h = brass * np.exp(-(((fk - open_) / (260 + open_ * 0.35)) ** 2)) * 1.9
        x += h * env ** (1 + 0.05 * k) * np.sin(ph * k + k * 0.6)
    x += bp(rng(seed + int(f0)).standard_normal(len(t)), 1400, 6000) * env * 0.035
    return fade(sat(x, 1.1), 0.003, 0.05) * 0.5


@lru_cache(None)
def pipe(note, length=0.2, vel=0.8):
    """A steam calliope: a whistle with a wet attack and a wobble."""
    f = hz(note)
    t = tline(length + 0.10)
    wob = 1 + 0.0045 * np.sin(TAU * 6.4 * t + f) - 0.02 * np.exp(-t / 0.018)
    ph = TAU * np.cumsum(f * wob) / SR
    x = np.sin(ph) + 0.34 * np.sin(2 * ph + 0.4) + 0.20 * np.sin(3 * ph) + 0.06 * np.sin(5 * ph)
    r = rng(int(f))
    n = bp(r.standard_normal(len(t)), min(f * 1.4, 9000), min(f * 4.5, 16000))
    env = (1 - np.exp(-t / 0.010)) * np.where(t < length, 1.0, np.exp(-(t - length) / 0.022))
    return fade((x * 0.55 + n * (0.05 + 0.5 * np.exp(-t / 0.016))) * env, 0.001, 0.03) * vel * 0.42


@lru_cache(None)
def reed(notes, length=0.16):
    """The accompaniment side of a band organ."""
    t = tline(length + 0.05)
    out = np.zeros((len(t), 2))
    for n in notes:
        for cents, p in ((-9, -0.5), (0, 0.0), (10, 0.5)):
            f = hz(n) * 2 ** (cents / 1200)
            s = sum(np.sin(TAU * f * k * t + k) / k**0.85 for k in (1, 2, 3, 4, 5, 7, 9) if f * k < 9000)
            out += pan(s, p)
    env = (1 - np.exp(-t / 0.006)) * np.where(t < length, np.exp(-t / 0.35), np.exp(-length / 0.35) * np.exp(-(t - length) / 0.014))
    return fade(lp(out / (len(notes) * 3) * env[:, None], 3600), 0.001, 0.02) * 0.55


@lru_cache(None)
def tuba(note, length=0.22):
    f = hz(note)
    t = tline(length + 0.08)
    ph = TAU * f * t
    env = (1 - np.exp(-t / 0.014)) * np.where(t < length, np.exp(-t / 0.5), np.exp(-length / 0.5) * np.exp(-(t - length) / 0.025))
    x = sum(a * np.sin(ph * k + 0.3 * k) for k, a in ((1, 1), (2, 0.62), (3, 0.36), (4, 0.2), (5, 0.11), (6, 0.06)))
    return fade(sat(x * env, 1.2), 0.002, 0.03) * 0.62


def cat(parts):
    """Adds up buses."""
    n = max(len(p) for p in parts)
    out = np.zeros((n, 2))
    for p in parts:
        out[: len(p)] += p
    return out


def swung(beat, third=0):
    """A jazz musician's idea of an eighth note."""
    return beat * BEAT + (0.335 * third if third else 0)


# --- the ballad ----------------------------------------------------------------------------------------------

def ballad(m):
    """"We need to talk": a daytime-television piano, which the app keeps interrupting with its own jingle."""
    fr = lambda x: x / 60
    stop = fr(m["stop"])
    jingles = [(fr(m["jingles"][i]), fr(m["jingles"][i + 1])) for i in range(0, len(m["jingles"]), 2)]
    sting = fr(m["sting"])
    b = {k: Bus(stop + 4) for k in ("piano", "bow", "toy", "low")}
    playing = lambda t: t < sting - 0.55 and not any(a - 0.02 <= t < z for a, z in jingles)
    # One bar each: a slow arpeggio in the left hand, a line that sinks in the right.
    left = [("A2", "E3", "C4", "E4"), ("F2", "C3", "A3", "C4"), ("D3", "A3", "D4", "F4"), ("E2", "B2", "G#3", "D4"), ("A2", "E3", "C4", "E4"), ("F2", "C3", "A3", "C4"), ("E2", "B2", "G#3", "E4")]
    right = [[("E5", 1.0, 1.0)], [("D5", 0.0, 0.75), ("C5", 0.75, 0.75), ("B4", 1.5, 0.5)], [("A4", 0.0, 1.5), ("F5", 1.5, 0.5)], [("E5", 0.0, 1.0), ("D5", 1.0, 1.0)], [("C5", 0.0, 0.75), ("B4", 0.75, 0.75), ("A4", 1.5, 0.5)], [("A4", 0.0, 1.0), ("C5", 1.0, 1.0)], [("B4", 0.0, 1.5), ("G#4", 1.5, 0.5)]]
    for bar in range(int(np.ceil(stop / 2))):
        t0 = bar * 2.0
        for i, n in enumerate(left[bar % 7]):
            # Nobody plays a sad song exactly in time.
            t = t0 + i * BEAT + 0.012 * np.sin(bar * 3.1 + i)
            if playing(t):
                b["piano"].add(piano(n, 2.6, 0.34 if i else 0.46), t, 0.80)
        for n, s, d in right[bar % 7]:
            t = t0 + s + 0.02
            if playing(t):
                b["piano"].add(piano(n, 2.4, 0.58), t, 0.86)
        if playing(t0) and bar:
            chord = tuple(left[bar % 7][1:])
            b["bow"].add(strings(chord, 1.9, 0.7, 0.6, 1900, 20 + bar), t0, 0.34)
    # A lonely violin finds the room.
    for n, s, d in (("E5", 1.05, 0.9), ("D5", 2.0, 0.7), ("C5", 2.75, 0.7), ("B4", 3.5, 0.45), ("A4", 4.0, 1.1)):
        if playing(s):
            b["bow"].add(sing([(n, 0.0, d)], vib=0.34), s, 0.20, 0.25)
    # The app's idea of romance: a toy piano, a triangle, a cash register's cheerfulness.
    tune = [("C6", 0), ("E6", 1), ("G6", 2), ("E6", 3), ("F6", 4), ("A6", 5), ("G6", 6), ("E6", 7), ("D6", 8), ("F6", 9), ("E6", 10), ("C6", 12)]
    bassn = [("C4", 0), ("G4", 2), ("F4", 4), ("C5", 6), ("G4", 8), ("D5", 10), ("C5", 12)]
    for j, (a, z) in enumerate(jingles):
        step = 0.1875 if j == 0 else 0.25
        for n, k in tune:
            t = a + k * step
            if t < z:
                b["toy"].add(bell(hz(n), 0.6, 0.16), t, 0.36 - 0.10 * j, 0.3)
                b["toy"].add(pluck(round(hz(n) / 2, 2), 0.35, 1.6, 0.09), t, 0.34 - 0.08 * j, -0.2)
        for n, k in bassn:
            t = a + k * step
            if t < z:
                b["toy"].add(reed((n,), 0.09), t, 0.30, -0.3)
        if j == 0:
            for k in range(0, 13, 2):
                if a + k * step < z:
                    b["toy"].add(hat("closed", 7), a + (k + 1) * step, 0.18, 0.5)
    # "There's someone else." The orchestra had been waiting for this.
    swell = strings(("A3", "C4", "D#4", "G#4"), 1.0, 0.95, 0.10, 3000, 33, 5, 0.7)
    b["bow"].add(swell, sting - 1.0, 0.62)
    for n in ("A1", "A2", "E3", "A3", "C4", "G#4"):
        b["piano"].add(piano(n, 3.2, 0.95), sting, 0.95)
    b["low"].add(boom(2.0, 82, 52, 48, 0.25), sting, 0.62)
    b["bow"].add(strings(("A2", "E3", "A3", "C4", "G#4"), max(0.3, stop - sting - 0.15), 0.02, 0.5, 3200, 34, 5, 0.5), sting, 0.72)
    x = cat([mixwet(b["piano"].a, -12, rt=2.6, seed=8, predelay=0.02), mixwet(b["bow"].a, -8, rt=2.8, seed=9), mixwet(b["toy"].a, -22, rt=0.5, seed=10), b["low"].a])
    return x * 0.84


# --- the fairground ------------------------------------------------------------------------------------------

def fairground(m):
    """"Payday": a band organ that climbs with the train, a semitone at a time, until there is no more track."""
    fr = lambda x: x / 60
    stop = fr(m["stop"])
    b = {k: Bus(stop + 4) for k in ("pipes", "reeds", "low", "drums")}
    tune = [
        [("E6", 0), ("D#6", 1), ("E6", 2), ("C6", 3), ("G5", 4), ("C6", 6)],
        [("A5", 0), ("G#5", 1), ("A5", 2), ("C6", 3), ("E6", 4), ("D6", 6), ("C6", 7)],
        [("F6", 0), ("E6", 1), ("F6", 2), ("D6", 3), ("B5", 4), ("D6", 6)],
        [("G6", 0), ("F#6", 1), ("G6", 2), ("F#6", 3), ("G6", 4), ("G#6", 5), ("A6", 6), ("B6", 7)],
    ]
    harm = [(("C4", "E4", "G4"), "C2", "G2"), (("A3", "C4", "E4"), "A1", "E2"), (("B3", "D4", "F4"), "D2", "G2"), (("B3", "D4", "G4"), "G1", "D2")]
    for bar in range(int(np.ceil(stop / 2))):
        t0 = bar * 2.0
        # The organ is dragged uphill too: every bar a semitone, through resampling the notes.
        up_ = bar
        shift = lambda x: x if not up_ else np.interp(np.arange(0, len(x), 2 ** (up_ / 12)), np.arange(len(x)), x) if x.ndim == 1 else np.stack([np.interp(np.arange(0, len(x), 2 ** (up_ / 12)), np.arange(len(x)), x[:, c]) for c in (0, 1)], 1)
        chord, lo, hi_ = harm[bar % 4]
        for n, s in tune[bar % 4]:
            t = t0 + s * 0.25
            if t < stop - 0.02:
                b["pipes"].add(shift(pipe(n, 0.19)), t, 0.52, 0.25)
                b["pipes"].add(shift(pipe(n[:-1] + str(int(n[-1]) - 1), 0.17)), t, 0.30, -0.25)
        for q in range(4):
            t = t0 + q * BEAT
            if t >= stop - 0.02:
                break
            b["low"].add(shift(tuba(lo if q % 2 == 0 else hi_)), t, 0.60)
            b["drums"].add(kick(58, 0.7, 0.3), t, 0.46)
            if t + 0.25 < stop:
                b["reeds"].add(shift(reed(chord, 0.13)), t + 0.25, 0.62)
                b["drums"].add(brush("tap", q), t + 0.25, 0.44, 0.2)
                b["drums"].add(hat("closed", 9), t + 0.25, 0.16, 0.4)
    # It runs out of breath at the top.
    b["drums"].add(crash(1), 0.0, 0.26)
    x = cat([mixwet(b["pipes"].a, -11, rt=1.6, seed=12), mixwet(b["reeds"].a, -16, rt=1.1, seed=13), b["low"].a, mixwet(b["drums"].a, -18, rt=0.9, seed=14)])
    i = int(stop * SR)
    k = int(0.05 * SR)
    x[i : i + k] *= np.linspace(1, 0, k)[:, None]
    x[i + k :] = 0
    # From across the park to right next to you.
    x[:i] *= np.linspace(0.62, 1.0, i)[:, None]
    return x * 0.95


# --- the detective -------------------------------------------------------------------------------------------

def noir(m):
    """"The Lineup": upright bass, brushes, a vibraphone and a trumpet that has seen too much."""
    fr = lambda x: x / 60
    from music import pizz, snap
    walk0, rent, nervous, calm, hush, hit, desk, flashes, cell, stamp = (fr(m[k]) if not isinstance(m[k], list) else [fr(x) for x in m[k]] for k in ("walk", "rent", "nervous", "calm", "hush", "hit", "desk", "flashes", "cell", "stamp"))
    end = stamp + 2.4
    b = {k: Bus(end + 3) for k in ("bass", "drums", "vibes", "horn", "bow")}

    def bass_note(n, t, g=0.82, ln=0.42):
        b["bass"].add(pizz(n[:-1] + str(int(n[-1]) + 1), ln), t, g * 0.80)
        b["bass"].add(pizz(n, ln * 0.9), t, g * 0.60)

    def shell(notes, t, vel=0.5, g=0.42, roll=0.018):
        for i, n in enumerate(notes):
            b["vibes"].add(vibe(n, 2.8, vel), t + i * roll, g)

    # An empty room: one chord, two bass notes, a trumpet two streets away.
    shell(("G3", "C4", "E4", "B4"), 0.02, 0.5, 0.40, 0.05)
    bass_note("A1", 0.02, 0.9)
    bass_note("E1", 1.5, 0.6)
    bass_note("F1", 2.0, 0.85)
    shell(("A3", "C4", "E4", "G4"), 2.02, 0.45, 0.34, 0.04)
    bass_note("E1", 3.0, 0.85)
    shell(("G#3", "D4", "G4", "C5"), 3.02, 0.5, 0.34, 0.04)
    for n, t, d, g in (("E5", 0.62, 0.95, 0.40), ("D5", 1.62, 0.28, 0.32), ("C5", 1.92, 0.30, 0.34), ("A4", 2.25, 0.95, 0.40), ("B4", 3.25, 0.22, 0.30), ("C5", 3.48, 0.22, 0.30)):
        b["horn"].add(horn(n, d, 0.7, -0.9, 0.30, -0.6 if d > 0.9 else 0), t, g, 0.32)

    # The lights come on and so does the bass player.
    line = ["A1", "C2", "D2", "E2", "G2", "E2", "D#2", "D2", "C2", "B1", "A1", "G1", "F1", "A1", "E1", "G#1", "A1", "B1", "C2", "C#2", "D2", "F2", "E2", "G#1"]
    comp = [("G3", "C4", "E4", "B4"), ("F#3", "C4", "E4", "A4"), ("F3", "A3", "C4", "E4"), ("G#3", "D4", "G4", "C5")]

    def band(t0, t1, busy=1.0, first=0):
        k = 0
        while t0 + k * BEAT < t1 - 0.03:
            t = t0 + k * BEAT
            bass_note(line[(first + k) % len(line)], t, 0.86)
            if k % 4 == 3 and t + 0.335 < t1:
                bass_note(line[(first + k + 1) % len(line)], t + 0.335, 0.42, 0.16)
            # Ding, ding-a, ding, ding-a.
            b["drums"].add(ride(k % 3), t, 0.34 * busy, 0.42)
            if k % 2 == 1 and t + 0.335 < t1:
                b["drums"].add(ride(3 + k % 2), t + 0.335, 0.20 * busy, 0.42)
                b["drums"].add(brush("tap", k % 4), t, 0.50 * busy, -0.15)
                b["drums"].add(hat("pedal", 6), t, 0.22, 0.1)
            b["drums"].add(brush("sweep", k % 2), t, 0.66 * busy, -0.3 if k % 2 else 0.3)
            if k % 4 == 0:
                shell(comp[(k // 4 + first // 4) % 4], t + 0.335, 0.5, 0.26)
            if k % 8 == 6:
                shell(comp[(k // 4 + first // 4) % 4][1:], t, 0.55, 0.20)
            k += 1
        return first + k

    n = band(walk0, nervous, 0.9)
    # Rent yawns.
    b["horn"].add(horn("E3", 0.55, 0.8, 0.4, 0.1, -2.6, 0.0, (300, 1250), 2), rent + 0.62, 0.44, -0.3)
    b["horn"].add(horn("C3", 1.05, 0.8, 0.5, 0.18, -5.0, 0.0, (1150, 260), 3), rent + 1.25, 0.46, -0.3)
    # Coffee cannot keep still.
    q, k = nervous, 0
    while q < calm - 0.02:
        note = ("A4", "C5", "B4", "D5", "C5", "D#5")[k % 6]
        b["bass"].add(pizz(note, 0.10), q, 0.34, 0.3 if k % 2 else -0.3)
        b["drums"].add(hat("closed", 7 + k % 3), q, 0.16 + 0.05 * (k % 4 == 0), 0.3)
        if k % 8 == 0:
            bass_note(("A1", "D#2")[(k // 8) % 2], q, 0.7, 0.3)
        q += 0.125
        k += 1
    b["bow"].add(strings(("A5", "C6"), calm - nervous, 0.1, 0.12, 5200, 41, 3, 0.9), nervous, 0.16)
    band(calm, hush, 0.8, 12)
    # Then there is a silence with somebody in it.
    b["bow"].add(strings(("A2", "D#3", "A3"), hit - hush, hit - hush, 0.05, 1500, 42, 5, 0.85), hush, 0.62)
    b["drums"].add(crash(3, 2.0)[::-1][-int((hit - hush) * SR) :], hush, 0.22)
    # Got you.
    for nn, g in (("E4", 0.42), ("G#4", 0.40), ("D5", 0.40), ("G5", 0.44)):
        b["horn"].add(horn(nn, 0.62, 1.0, -1.4, 0.35, -1.5, 0.12, None, 5), hit, g, {"E4": -0.5, "G#4": -0.2, "D5": 0.2, "G5": 0.5}[nn])
    bass_note("E1", hit, 1.0, 0.6)
    b["drums"].add(kick(), hit, 0.70)
    b["drums"].add(crash(2), hit, 0.36)
    shell(("G#3", "D4", "G4", "C5"), hit, 0.9, 0.34, 0.0)
    b["bow"].add(strings(("E3", "G#3", "D4"), max(0.2, desk - hit - 0.5), 0.05, 0.5, 2200, 43, 4, 0.6), hit + 0.1, 0.30)
    # The desk: a clock, a pedal note, a pattern that goes nowhere.
    t, k = desk, 0
    while t < flashes[0] - 0.05:
        bass_note("A1" if k % 4 < 3 else "G1", t, 0.72, 0.36)
        b["vibes"].add(vibe(("E5", "C5", "B4", "G4")[k % 4], 1.4, 0.45), t + 0.335, 0.20)
        b["drums"].add(brush("sweep", k % 2), t, 0.5, 0.2)
        if k % 2:
            b["drums"].add(snap(16), t, 0.30, -0.2)
        t += BEAT
        k += 1
    # Four photographs, four chords, each a step further up.
    for i, t in enumerate(flashes):
        ch = [("A3", "C4", "E4"), ("B3", "D4", "F4"), ("C4", "E4", "G4"), ("D4", "F4", "G#4", "C5")][i]
        for j, nn in enumerate(ch):
            b["horn"].add(horn(nn, 0.13 if i < 3 else 0.5, 0.95, -0.4, 0.1, 0, 0.25, None, 7 + j), t, 0.30, (j - 1) * 0.4)
            b["vibes"].add(vibe(nn[:-1] + str(int(nn[-1]) + 1), 1.2, 0.7), t, 0.18)
        bass_note(("A1", "B1", "C2", "D2")[i], t, 0.95, 0.3)
        b["drums"].add(brush("tap", i), t, 0.7)
    # Down go the bars, and that is that.
    for i in range(6):
        b["drums"].add(brush("tap", i), stamp - 0.5 + i * 0.083, 0.30 + 0.09 * i, 0.3 * (-1) ** i)
    for nn, p in (("A3", -0.5), ("E4", -0.25), ("B4", 0.2), ("C5", 0.45), ("G5", 0.1)):
        b["horn"].add(horn(nn, 0.85, 1.0, -0.8, 0.35, -0.8, 0.10, None, 11), stamp, 0.42, p)
    bass_note("A1", stamp, 1.1, 0.9)
    b["drums"].add(kick(), stamp, 0.85)
    b["drums"].add(crash(4), stamp, 0.50)
    shell(("G3", "C4", "E4", "B4"), stamp, 0.9, 0.40, 0.0)
    x = cat([
        lp(mixwet(b["bass"].a, -24, rt=0.7, seed=15), 4200), mixwet(b["drums"].a, -15, rt=1.1, seed=16), mixwet(b["vibes"].a, -11, rt=2.2, seed=17),
        mixwet(b["horn"].a, -9, rt=2.3, seed=18, predelay=0.03), mixwet(b["bow"].a, -10, rt=2.4, seed=19),
    ])
    # The last chord rings until the colour comes in.
    i, k = int(fr(m["stop"]) * SR), int(0.45 * SR)
    x[i - k : i] *= (np.cos(np.linspace(0, np.pi / 2, k)) ** 2)[:, None]
    x[i:] = 0
    return x * 1.05


# --- the fall ------------------------------------------------------------------------------------------------

def suspense(m):
    """"The Drop": a gallery, a held breath, a very long half-second, and nothing at all."""
    fr = lambda x: x / 60
    marks = [fr(x) for x in m["marks"]]
    held, tip, smash, after = fr(m["held"]), fr(m["tip"]), fr(m["smash"]), fr(m["after"])
    stop = fr(m["stop"])
    b = {k: Bus(stop + 4) for k in ("piano", "bow", "low", "air")}
    # One dry, well-bred chord after every statement, as if a label had been read out.
    chords = [("A2", "E3", "B3", "C4"), ("F2", "C3", "A3", "E4")]
    for t, ch in zip(marks, chords):
        for i, n in enumerate(ch):
            b["piano"].add(piano(n, 3.0, 0.42), t + i * 0.014, 0.88)
    # The room's own hum.
    t = tline(tip)
    hum = (np.sin(TAU * hz("A1") * t) + 0.35 * np.sin(TAU * hz("E2") * t + 1)) * np.minimum(t / 1.5, 1) * 0.11
    b["low"].add(fade(hum, 0.3, 0.05), 0, 1.0)
    # Violins that would rather not look, closing in until it goes.
    n = tip - held
    b["bow"].add(strings(("E6", "F6"), n, n * 0.92, 0.04, 7000, 51, 3, 0.55), held, 0.30)
    b["bow"].add(strings(("A3", "D#4"), n * 0.6, n * 0.55, 0.05, 1700, 52, 4, 0.6), held + n * 0.4, 0.34)
    k = held + 0.4
    while k < tip - 0.05:
        b["low"].add(lp(kick(44, 0.4, 0.3), 260), k, 0.50)
        b["low"].add(lp(kick(44, 0.4, 0.3), 220), k + 0.17, 0.34)
        k += 0.86
    # In the air everything stretches: a choir of strings sliding down while the wind slides up.
    ln = smash - tip
    tt = tline(ln)
    q = tt / ln
    for i, (n0, drop) in enumerate((("A4", -7), ("C5", -8), ("E5", -9), ("A5", -12))):
        for d in (-5, 6):
            step = hz(n0) * 2 ** ((drop * q**1.5 + d / 100) / 12) / SR
            s = lp(_saw_of(np.cumsum(step) + i * 0.17, step), 2600)
            b["bow"].add(fade(s * np.minimum(tt / 0.25, 1) * (0.5 + 0.5 * q), 0.01, 0.004), tip, 0.060, (i - 1.5) * 0.5)
    b["air"].add(riser(ln, 160, 6500, 53, ("A2", "A3"), 1.7), tip, 0.62)
    for i, n in enumerate(("A5", "E5", "C5", "A4", "E4", "C4", "A3")):
        b["piano"].add(piano(n, 1.6, 0.5), tip + 0.10 + i * i * 0.030 + i * 0.05, 0.55)
    for a in b.values():
        i = int(smash * SR)
        a.a[i:] = 0
    x = cat([mixwet(b["piano"].a, -13, rt=2.4, seed=54), mixwet(b["bow"].a, -10, rt=2.2, seed=55), b["low"].a, b["air"].a])
    i = int(smash * SR)
    x[i:] = 0
    # Afterwards, the same chord. It is not what it was.
    c = Bus(stop + 4)
    for j, n in enumerate(("A2", "E3", "A#3", "C4")):
        c.add(piano(n, 3.0, 0.34), after + j * 0.02, 0.80)
    y = mixwet(c.a, -9, rt=2.8, seed=56)
    x = cat([x, y])
    i = int(stop * SR)
    k = int(0.5 * SR)
    x[i - k : i] *= np.linspace(1, 0, k)[:, None]
    x[i:] = 0
    return x * 1.0


MOODS = {"ballad": ballad, "fairground": fairground, "noir": noir, "suspense": suspense}
