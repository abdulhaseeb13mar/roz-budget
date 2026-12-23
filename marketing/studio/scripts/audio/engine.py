"""Runs the local speech engine (audio.cpp) without network access, on files inside studio/.cache and studio/out only."""
import json
import os
import pathlib
import shutil
import subprocess

STUDIO = pathlib.Path(__file__).resolve().parents[2]
CACHE = STUDIO / ".cache"
ENGINE = CACHE / "bin" / "audiocpp"
MODELS = CACHE / "models"
THREADS = os.environ.get("VOICE_THREADS", "6")


# How names are said. "Roz" is the Urdu word for "daily" and sounds like "rose"; spelled that way, the engine always gets it
# right. For another pronunciation, change it here and record again.
SOUNDS = {"Roz": "Rose"}


def aloud(text):
    for name, sound in SOUNDS.items():
        text = text.replace(name, sound)
    return text


def voice_of(script, take):
    """Who reads a passage: the film's narrator, unless the passage names someone else."""
    return take.get("voice", script["voice"])


def wanted(script, take):
    """What a recording of this passage should be: another voice, style, wording or sound makes it a different one."""
    return f"{voice_of(script, take)}\n{take['style']}\n{aloud(take['say'])}\n"


def run(args, workdir: pathlib.Path, log=None):
    workdir.mkdir(parents=True, exist_ok=True)
    cmd = [str(ENGINE / "audiocpp_cli"), *map(str, args), "--backend", "cpu", "--threads", THREADS]
    env = {"LD_LIBRARY_PATH": str(ENGINE), "PATH": "/usr/bin:/bin", "HOME": "/tmp", "LANG": "C.UTF-8"}
    if shutil.which("bwrap"):
        cmd = [
            "bwrap", "--unshare-all", "--die-with-parent", "--new-session", "--clearenv",
            *sum((["--setenv", k, v] for k, v in env.items()), []),
            "--ro-bind", "/usr", "/usr", "--ro-bind", "/etc/ld.so.cache", "/etc/ld.so.cache",
            "--symlink", "usr/lib", "/lib", "--symlink", "usr/lib64", "/lib64", "--symlink", "usr/bin", "/bin",
            "--proc", "/proc", "--dev", "/dev", "--tmpfs", "/tmp",
            "--ro-bind", "/sys/devices/system/cpu", "/sys/devices/system/cpu",
            "--ro-bind", str(ENGINE), str(ENGINE), "--ro-bind", str(MODELS), str(MODELS),
            "--bind", str(workdir), str(workdir), "--chdir", str(workdir), *cmd,
        ]
    p = subprocess.run(["nice", "-n", "5", *cmd], env={**os.environ, **env}, capture_output=True, text=True)
    if log:
        pathlib.Path(log).write_text(p.stdout + "\n--- stderr\n" + p.stderr)
    if p.returncode:
        raise SystemExit(f"audio.cpp failed ({p.returncode}):\n{(p.stdout + p.stderr)[-2500:]}")
    return p.stdout


def speak(requests, workdir: pathlib.Path, extra=()):
    """VoxCPM2: each request has id, text and optionally voice_ref, reference_text, seed. Writes <workdir>/<id>.wav."""
    workdir.mkdir(parents=True, exist_ok=True)
    f = workdir / "requests.json"
    f.write_text(json.dumps({"requests": requests}, indent=1))
    return run(
        ["--task", "tts", "--family", "voxcpm2", "--model", MODELS / "voxcpm2-q8_0.gguf",
         "--request-sequence", f, "--out-dir", workdir, "--metrics", *extra],
        workdir, workdir / "engine.log")


def transcribe(wavs, workdir):
    """Qwen3-ASR: what a listener would write down for each file."""
    if not (MODELS / "qwen3-asr-0.6b-q8_0.gguf.ok").exists():
        return {w.stem: None for w in wavs}
    out = {}
    for w in wavs:
        t = workdir / (w.stem + ".asr.txt")
        if not t.exists() or t.stat().st_mtime < w.stat().st_mtime:
            run(["--task", "asr", "--family", "qwen3_asr", "--model", MODELS / "qwen3-asr-0.6b-q8_0.gguf",
                 "--audio", w, "--text", "", "--text-out", t], workdir)
        out[w.stem] = t.read_text().strip()
    return out


def align(wav, text, workdir):
    """When each word starts and ends, in seconds. The Qwen3 aligner answers in steps of 80 ms, five frames of film, so it
    hears the file four times, each 20 ms later than the last, and the answers are averaged: good to about one frame."""
    import numpy as np
    import soundfile as sf
    x, sr = sf.read(wav, dtype="float64")
    x = x if x.ndim == 1 else x.mean(1)
    out = []
    for k in range(4):
        shifted, j = workdir / f"{wav.stem}.shift.wav", workdir / f"{wav.stem}.shift.json"
        sf.write(shifted, np.concatenate([np.zeros(int(0.02 * k * sr)), x]), sr)
        run(["--task", "align", "--family", "qwen3_forced_aligner", "--model", MODELS / "qwen3-forced-aligner-0.6b-q8_0.gguf",
             "--audio", shifted, "--text", text, "--language", "English", "--words-out", j], workdir)
        out.append([(i["start_sample"] / sr - 0.02 * k, i["end_sample"] / sr - 0.02 * k) for i in json.loads(j.read_text())])
        shifted.unlink()
        j.unlink()
    return [(float(a), float(b)) for a, b in np.mean(out, 0)]
