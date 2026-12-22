"""Numbers that stand in for ears: loudness, pace, pitch movement, silence, clicks."""
import numpy as np
import soundfile as sf
import pyloudnorm


def load(path):
    x, sr = sf.read(path, dtype="float64", always_2d=True)
    return x.mean(1), sr


def f0_track(x, sr, lo=70, hi=420, hop=0.01, win=0.04):
    """YIN pitch track; NaN where unvoiced."""
    n, h = int(win * sr), int(hop * sr)
    tmin, tmax = int(sr / hi), int(sr / lo)
    out = []
    for i in range(0, len(x) - n - tmax, h):
        a = x[i : i + n]
        if np.sqrt((a**2).mean()) < 0.006:
            out.append(np.nan)
            continue
        seg = x[i : i + n + tmax]
        f = np.fft.rfft(a, 2 * (n + tmax))
        g = np.fft.rfft(seg, 2 * (n + tmax))
        ac = np.fft.irfft(np.conj(f) * g)[: tmax + 1]
        e = np.concatenate([[0], np.cumsum(seg**2)])
        en = e[np.arange(tmax + 1) + n] - e[np.arange(tmax + 1)]
        d = en[0] + en - 2 * ac
        cm = d[1:] * np.arange(1, tmax + 1) / np.maximum(np.cumsum(d[1:]), 1e-12)
        cand = np.where(cm[tmin:] < 0.16)[0]
        if len(cand) == 0:
            out.append(np.nan)
            continue
        k = cand[0] + tmin
        while k + 1 < len(cm) and cm[k + 1] < cm[k]:
            k += 1
        out.append(sr / (k + 1))
    return np.array(out)


def voice_stats(path):
    x, sr = load(path)
    hop = int(0.01 * sr)
    rms = np.sqrt(np.convolve(x**2, np.ones(2 * hop) / (2 * hop), "same"))[::hop]
    db = 20 * np.log10(rms + 1e-9)
    on = db > db.max() - 38
    idx = np.where(on)[0]
    start, end = (idx[0] * 0.01, idx[-1] * 0.01) if len(idx) else (0, 0)
    f0 = f0_track(x, sr)
    v = f0[~np.isnan(f0)]
    semis = 12 * np.log2(v / np.median(v)) if len(v) > 10 else np.array([0.0])
    semis = semis[np.abs(semis) < 12]
    try:
        lufs = pyloudnorm.Meter(sr).integrated_loudness(np.pad(x, (0, max(0, int(0.5 * sr) - len(x)))))
    except Exception:
        lufs = float("nan")
    return {
        "dur": round(len(x) / sr, 2),
        "start": round(float(start), 2),
        "end": round(float(end), 2),
        "f0": round(float(np.median(v)), 1) if len(v) else 0,
        "range_st": round(float(np.percentile(semis, 95) - np.percentile(semis, 5)), 1),
        "floor_db": round(float(np.percentile(db, 5) - db.max()), 1),
        "peak": round(float(np.abs(x).max()), 3),
        "lufs": round(float(lufs), 1),
    }


_mos = None


def mos(path):
    """DNSMOS P.835 estimates (1 to 5): speech quality, background quality, overall. Catches robotic or noisy takes."""
    global _mos
    import pathlib
    import onnxruntime as ort
    from scipy import signal
    if _mos is None:
        o = ort.SessionOptions()
        o.intra_op_num_threads = 4
        _mos = ort.InferenceSession(str(pathlib.Path(__file__).resolve().parents[2] / ".cache/metrics/sig_bak_ovr.onnx"), o, providers=["CPUExecutionProvider"])
    x, sr = load(path)
    x = signal.resample_poly(x, 16000, sr)
    x = x / max(1e-6, np.abs(x).max()) * 0.7
    n = 144160
    while len(x) < n:
        x = np.concatenate([x, x])
    r = np.mean([_mos.run(None, {"input_1": x[i : i + n].astype(np.float32)[None]})[0][0] for i in range(0, len(x) - n + 1, 16000)], 0)
    fit = [np.poly1d(c) for c in ([-0.08397278, 1.22083953, 0.0052439], [-0.13166888, 1.60915514, -0.39604546], [-0.06766283, 1.11546468, 0.04602535])]
    return {k: round(float(p(v)), 2) for k, p, v in zip(("sig", "bak", "ovr"), fit, r)}


_who = None


def _fbank(x):
    """80 Kaldi-style log mel bands of 16 kHz sound, mean removed: what the speaker model listens to."""
    x = x * 32768
    n, h = 400, 160
    fr = np.lib.stride_tricks.sliding_window_view(x, n)[::h].astype(np.float64)
    fr = fr - fr.mean(1, keepdims=True)
    fr = np.concatenate([fr[:, :1] * 0.03, fr[:, 1:] - 0.97 * fr[:, :-1]], 1) * np.hamming(n)
    p = np.abs(np.fft.rfft(fr, 512)) ** 2
    mel = lambda f: 1127 * np.log(1 + f / 700)
    edges = np.linspace(mel(20), mel(8000), 82)
    m = mel(np.arange(257) * 16000 / 512)
    bank = np.maximum(0, np.minimum((m - edges[:-2, None]) / (edges[1:-1] - edges[:-2])[:, None], (edges[2:, None] - m) / (edges[2:] - edges[1:-1])[:, None]))
    f = np.log(np.maximum(p @ bank.T, 1.2e-7))
    return (f - f.mean(0)).astype(np.float32)


def speaker(path):
    """A fingerprint of who is talking. The dot product of two of them is near 1 for one person, near 0 for two."""
    global _who
    import pathlib
    import onnxruntime as ort
    from scipy import signal
    if _who is None:
        o = ort.SessionOptions()
        o.intra_op_num_threads = 4
        _who = ort.InferenceSession(str(pathlib.Path(__file__).resolve().parents[2] / ".cache/metrics/speaker.onnx"), o, providers=["CPUExecutionProvider"])
    x, sr = load(path)
    x = signal.resample_poly(x, 16000, sr)
    # Only the talking counts, and very short lines repeat so that the model has enough to go on.
    fr = np.lib.stride_tricks.sliding_window_view(x, 400)[::160]
    db = 10 * np.log10((fr**2).mean(1) + 1e-10)
    keep = np.repeat(db > db.max() - 35, 160)
    x = x[: len(keep)][keep]
    while len(x) < 48000:
        x = np.concatenate([x, x])
    e = _who.run(None, {_who.get_inputs()[0].name: _fbank(x)[None]})[0][0]
    return e / np.linalg.norm(e)


def pitch(path, lo=65, hi=400):
    """Median pitch and its movement in semitones, by autocorrelation with a penalty for jumping octaves."""
    from scipy import signal
    x, sr = load(path)
    x = signal.resample_poly(x, 16000, sr)
    n, h = 640, 160
    w = np.hanning(n)
    fr = np.lib.stride_tricks.sliding_window_view(x, n)[::h]
    db = 10 * np.log10((fr**2).mean(1) + 1e-10)
    lags = np.arange(int(16000 / hi), int(16000 / lo) + 1)
    rw = np.fft.irfft(np.abs(np.fft.rfft(w, 2048)) ** 2)[lags]
    ac = np.fft.irfft(np.abs(np.fft.rfft((fr - fr.mean(1, keepdims=True)) * w, 2048)) ** 2)
    r = ac[:, lags] / np.maximum(ac[:, :1], 1e-12) / (rw / (w**2).sum())
    r = r - 0.01 * np.log2(lags / lags[0])
    on = (db > db.max() - 32) & (r.max(1) > 0.45)
    if on.sum() < 8:
        return 0.0, 0.0
    # Viterbi over the voiced frames: strength of the period against the size of the jump.
    s = r[on]
    lg = np.log2(lags)
    cost = 0.9 * np.abs(lg[:, None] - lg[None, :])
    best, back = s[0].copy(), []
    for k in range(1, len(s)):
        c = best[None, :] - cost
        b = c.argmax(1)
        back.append(b)
        best = c[np.arange(len(lags)), b] + s[k]
    p = [int(best.argmax())]
    for b in back[::-1]:
        p.append(int(b[p[-1]]))
    f = 16000 / lags[np.array(p[::-1])]
    st = 12 * np.log2(f / np.median(f))
    return round(float(np.median(f)), 1), round(float(np.percentile(st, 95) - np.percentile(st, 5)), 1)
