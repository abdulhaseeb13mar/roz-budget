"""Plays the finished mix to a transcriber: if a machine understands every word over the music, a phone speaker will do."""
import json, pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
import soundfile as sf
from scipy import signal
from choose import distance, words_of
from engine import STUDIO, transcribe

for film in sys.argv[1:]:
    x, sr = sf.read(STUDIO / f"public/audio/{film}/mix.flac", dtype="float64")
    x = x.mean(1)
    # A phone speaker: mono, nothing below 300 Hz.
    x = signal.sosfilt(signal.butter(2, 300, "hp", fs=sr, output="sos"), x)
    work = STUDIO / "out/voice/mix"
    work.mkdir(parents=True, exist_ok=True)
    sf.write(work / f"{film}.wav", x, sr)
    heard = transcribe([work / f"{film}.wav"], work)[film]
    want = words_of(" ".join(l["text"] for l in json.loads((STUDIO / f"src/films/{film}/vo.json").read_text())))
    print(f"{film}: {distance(want, words_of(heard))} of {len(want)} words wrong | {heard}")
