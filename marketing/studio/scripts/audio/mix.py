"""Mixes a film: voice in front, music that steps aside for it, effects on the picture. Usage: mix.py <film>

Writes public/audio/<film>/mix.flac (what the video plays) and prints the numbers a platform would measure.
"""
import json, pathlib, subprocess, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
import numpy as np
import soundfile as sf
import pyloudnorm
from scipy import signal
from scipy.ndimage import maximum_filter1d, uniform_filter1d
from synth import *
import music, sfx

STUDIO = pathlib.Path(__file__).resolve().parents[2]
TARGET_LUFS = -14.0


def voice_chain(x):
    """What a radio engineer would do: clean the lows, tame the mids, add air, even out the level."""
    x = hp(x, 78, 2)
    x = peak_eq(x, 240, -2.0, 0.9)
    x = peak_eq(x, 3300, 2.2, 0.8)
    x = shelf(x, 9500, 2.5)
    s = np.stack([x, x], 1)
    s = compress(s, -24, 3.0, 0.006, 0.09)
    s = compress(s, -14, 4.0, 0.003, 0.05)
    # De-ess: duck the sibilant band only when it sticks out.
    sib = bp(s, 5200, 9500)
    env = uniform_filter1d(np.abs(sib).max(1), int(0.006 * SR))
    ref = np.percentile(env[env > 1e-4], 88) if (env > 1e-4).any() else 1
    s = s - sib * (1 - np.minimum(1, ref / np.maximum(env, 1e-6)))[:, None] * 0.8
    return s


def loud(x):
    return pyloudnorm.Meter(SR).integrated_loudness(x)


def main(film):
    cues = json.loads(subprocess.run(["node", "scripts/cues.mjs", film], cwd=STUDIO, capture_output=True, text=True, check=True).stdout)
    total = cues["frames"] / 60
    n = int(total * SR)

    vo = Bus(total)
    for l in cues["vo"]:
        f = STUDIO / f"public/audio/{film}/{l['id']}.flac"
        x, sr = sf.read(f, dtype="float64")
        assert sr == SR, f
        x = x[int(l["a"] * SR) : int(l["b"] * SR)].copy()
        k = min(len(x) // 4, int(0.01 * SR))
        x[:k] *= np.linspace(0, 1, k)
        x[-k:] *= np.linspace(1, 0, k)
        vo.add(np.stack([x, x], 1), l["f"] / 60)
    voice = voice_chain(vo.a[:, 0])
    voice *= 10 ** ((-16.0 - loud(voice[:n])) / 20)
    room = reverb(voice, rt=0.45, bright=0.8, predelay=0.012, seed=33)[: len(voice)]
    voice = voice + room * 10 ** (-27 / 20)

    score = music.score(cues["music"])
    assert np.isfinite(score).all(), "the music has holes in it"
    fx = sfx.lay(cues["sfx"], total)[: n + SR]

    # Sidechain: under the voice the music drops, most of all where speech is understood.
    env = np.abs(voice).max(1)
    env = maximum_filter1d(env, int(0.10 * SR))
    env = np.clip(env / 0.10, 0, 1)
    a = np.exp(-1 / (0.16 * SR))
    env = signal.lfilter([1 - a], [1, -a], env[::-1])[::-1]
    env = signal.lfilter([1 - np.exp(-1 / (0.05 * SR))], [1, -np.exp(-1 / (0.05 * SR))], env)
    env = np.pad(env, (0, max(0, n - len(env))))[:n]
    m = np.pad(score, ((0, max(0, n - len(score))), (0, 0)))[:n]
    scooped = peak_eq(peak_eq(m, 1500, -5.0, 0.7), 3000, -4.0, 0.8)
    m = m * (1 - env)[:, None] + scooped * env[:, None]
    m *= (1 - env * (1 - 10 ** (-9.0 / 20)))[:, None]
    m *= 10 ** (cues["music"].get("gain", -6.0) / 20)
    f = fx[:n] * 10 ** (-2.5 / 20)
    f = f * (1 - env)[:, None] + peak_eq(f, 2200, -4.0, 0.6) * env[:, None] * 0.66

    x = m + f + voice[:n]
    x = hp(x, 28)
    x = compress(x, -12, 1.8, 0.012, 0.18)
    # Platforms turn everything to this level: arrive there with only the tallest peaks touched.
    gain = TARGET_LUFS - loud(x)
    for _ in range(5):
        y = limit(sat(x * 10 ** (gain / 20) * 0.5, 0.9) / 0.5 * 0.98, -1.3)
        gain += TARGET_LUFS - loud(y)
    x = y
    out = STUDIO / f"public/audio/{film}"
    out.mkdir(parents=True, exist_ok=True)
    sf.write(out / "mix.flac", x, SR, subtype="PCM_24")

    peak = 20 * np.log10(np.abs(signal.resample_poly(x, 4, 1, axis=0)).max())
    # How far the voice stands above everything else in the band where words are understood, phrase by phrase.
    v, bed = bp(voice[:n], 400, 5000), bp(m + f, 400, 5000)
    # Only while a word is sounding: what happens in the pauses is meant to be heard.
    power = lambda y: uniform_filter1d((y**2).mean(1), int(0.02 * SR))

    def clear(a, b):
        p, q = power(v[a:b]), power(bed[a:b])
        on = p > p.max() * 10**-2.5
        return 10 * np.log10(p[on].mean() / (q[on].mean() + 1e-12))

    rows = []
    for l in cues["vo"]:
        a = int(l["f"] / 60 * SR)
        rows.append((l["id"], clear(max(0, a), min(n, a + int((l["b"] - l["a"]) * SR)))))
    print(f"{film}: {total:.1f} s, {loud(x):.1f} LUFS, true peak {peak:.1f} dBTP")
    print("   voice above the rest, dB: " + "  ".join(f"{k} {r:.0f}" for k, r in rows))


if __name__ == "__main__":
    main(sys.argv[1])
