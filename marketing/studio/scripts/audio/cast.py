"""Auditions: designed voices reading a few lines, with their measurements. Usage: cast.py [voice …] [--seeds 7,21,42]

Writes out/voice/cast/<voice>-<seed>.wav. The narrators in use are kept in voices/: every film clones its voice from
there, so to cast someone new, save the winner as voices/<name>.flac and name it in the film's script.json.
"""
import pathlib, sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
from engine import STUDIO, speak, transcribe
from measure import mos, pitch, voice_stats

VOICES = {
    "ava": "A confident woman in her late twenties, warm low voice with a slight rasp, dry wit, relaxed modern commercial read, close microphone, crisp studio recording",
    "max": "A charismatic man in his early thirties, warm baritone, relaxed and confident with an audible smirk, modern tech commercial voiceover, close microphone, crisp studio recording",
    "jo": "A young woman with a bright, cheeky, playful voice, conversational and quick like a funny friend, natural American accent, clean studio recording",
    "sam": "A man in his late twenties, energetic, cheeky and quick, conversational social media voiceover, natural American accent, clean studio recording",
    "vic": "A weary private detective in his fifties, very deep gravelly voice, slow and world-weary, hard-boiled film noir narration, close microphone, crisp studio recording",
    "chip": "An over-eager infomercial salesman in his forties, bright nasal tenor, needy and pleading, quick, with a forced smile in his voice, close microphone, crisp studio recording",
    "dot": "A woman in her late thirties, smooth low alto, calm and pleasant public address announcer at a theme park, polite, a little bored, close microphone, crisp studio recording",
}
READ = "Your money is leaking. And no, it's not the coffee. It's your budgeting app. Nine ninety-nine a month, to tell you, you're over budget."
# A character is easiest to hear in character.
READS = {
    "vic": "It was a cold night in December. The money was gone, and nobody was talking. I had four suspects, one lamp, and all the time in the world.",
    "chip": "Wait, wait, don't go! I can change. I have a special offer, just for you, today only. Please. Was it something I said?",
    "dot": "Welcome aboard, everybody! Please keep your arms and legs inside the ride at all times. And remember, there are no refunds. Have a wonderful day!",
}

if __name__ == "__main__":
    args = sys.argv[1:]
    seeds = [7]
    if "--seeds" in args:
        k = args.index("--seeds")
        seeds = [int(s) for s in args[k + 1].split(",")]
        del args[k : k + 2]
    names = args or list(VOICES)
    out = STUDIO / "out/voice/cast"
    takes = [(n, s) for n in names for s in seeds]
    speak([{"id": f"{n}-{s}", "text": f"({VOICES[n]}){READS.get(n, READ)}", "seed": s, "num_inference_steps": 10, "guidance_scale": 2.0} for n, s in takes], out)
    heard = transcribe([out / f"{n}-{s}.wav" for n, s in takes], out)
    for n, s in takes:
        w = out / f"{n}-{s}.wav"
        v = voice_stats(w)
        print(f"{n}-{s}", mos(w), "pitch", pitch(w), f"{v['dur']} s, floor {v['floor_db']} dB, peak {v['peak']}", "|", heard[w.stem], flush=True)
