"""Auditions: the same lines read by several designed voices, with their measurements. Usage: cast.py [voice …]

Writes out/voice/cast/<voice>.wav. The narrators in use are kept in voices/: every film clones its voice from there, so
to cast someone new, save the winner as voices/<name>.flac and name it in the film's script.json.
"""
import pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from engine import STUDIO, speak
from measure import mos, pitch

VOICES = {
    "ava": "A confident woman in her late twenties, warm low voice with a slight rasp, dry wit, relaxed modern commercial read, close microphone, crisp studio recording",
    "max": "A charismatic man in his early thirties, warm baritone, relaxed and confident with an audible smirk, modern tech commercial voiceover, close microphone, crisp studio recording",
    "jo": "A young woman with a bright, cheeky, playful voice, conversational and quick like a funny friend, natural American accent, clean studio recording",
    "sam": "A man in his late twenties, energetic, cheeky and quick, conversational social media voiceover, natural American accent, clean studio recording",
}
READ = "Your money is leaking. And no, it's not the coffee. It's your budgeting app. Nine ninety-nine a month, to tell you, you're over budget."

if __name__ == "__main__":
    names = sys.argv[1:] or list(VOICES)
    out = STUDIO / "out/voice/cast"
    speak([{"id": n, "text": f"({VOICES[n]}){READ}", "seed": 7, "num_inference_steps": 10, "guidance_scale": 2.0} for n in names], out)
    for n in names:
        print(n, mos(out / f"{n}.wav"), "pitch", pitch(out / f"{n}.wav"))
