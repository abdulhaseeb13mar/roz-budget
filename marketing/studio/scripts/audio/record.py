"""Records a film's voice-over: several takes of each passage, each in its own narrator's voice. Usage: record.py <film> [seeds] [take ids…]

Takes go to out/voice/<film>/<take>-<seed>.wav, each with a .said.txt of what was asked for, so that changed words are
recorded again and old readings of them are ignored. `choose.py` then picks, trims and times the best.
"""
import json, pathlib, sys
import soundfile as sf
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from engine import STUDIO, aloud, speak, voice_of, wanted

film = sys.argv[1]
seeds = [int(s) for s in (sys.argv[2] if len(sys.argv) > 2 else "11,23,37,58").split(",")]
only = sys.argv[3:]
script = json.loads((STUDIO / f"src/films/{film}/script.json").read_text())
out = STUDIO / "out/voice" / film
out.mkdir(parents=True, exist_ok=True)
refs = {}
for voice in {voice_of(script, t) for t in script["takes"]}:
    refs[voice] = out / f"reference-{voice}.wav"
    x, sr = sf.read(STUDIO / f"voices/{voice}.flac")
    sf.write(refs[voice], x, sr)
reqs = []
for t in script["takes"]:
    if only and t["id"] not in only:
        continue
    for s in seeds:
        said = out / f"{t['id']}-{s}.said.txt"
        if said.with_name(f"{t['id']}-{s}.wav").exists() and said.exists() and said.read_text() == wanted(script, t):
            continue
        said.write_text(wanted(script, t))
        reqs.append({"id": f"{t['id']}-{s}", "text": f"({t['style']}){aloud(t['say'])}", "voice_ref": str(refs[voice_of(script, t)]), "seed": s, "num_inference_steps": 10, "guidance_scale": 2.0})
print(len(reqs), "takes to record")
if reqs:
    speak(reqs, out)
