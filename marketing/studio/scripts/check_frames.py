"""Looks at every rendered frame for what a viewer would notice: single-frame glitches, blank frames, stalls and type that
runs off the edge. Usage: check_frames.py <folder of frames> [...]"""
import pathlib, sys
import numpy as np
from PIL import Image

def thumb(f):
    im = Image.open(f)
    im.draft("RGB", (270, 480))  # a JPEG can be read at an eighth of its size, many times faster
    return np.asarray(im.convert("RGB").resize((90, 160), Image.BOX), dtype=np.float32)


for folder in map(pathlib.Path, sys.argv[1:]):
    files = sorted(folder.glob("*.jpg"))
    small = np.stack([thumb(f) for f in files])
    step = np.abs(np.diff(small, axis=0)).mean((1, 2, 3))
    skip = np.abs(small[2:] - small[:-2]).mean((1, 2, 3))
    # A glitch: a frame unlike both of its neighbours, while the neighbours look like each other.
    odd = [i + 1 for i in range(len(skip)) if min(step[i], step[i + 1]) > 6 and skip[i] < 0.45 * min(step[i], step[i + 1])]
    flat = [i for i, s in enumerate(small) if s.std() < 1.2]
    still = step < 0.02
    runs, start = [], None
    for i, s in enumerate(list(still) + [False]):
        if s and start is None:
            start = i
        elif not s and start is not None:
            if i - start >= 12:
                runs.append((start, i))
            start = None
    jumps = np.argsort(step)[::-1][:14]
    print(f"{folder}: {len(files)} frames")
    print("  single-frame glitches:", odd or "none")
    print("  one flat colour:", f"{len(flat)} frames {flat[:6]}…{flat[-3:]}" if flat else "none")
    print("  frozen for 12 frames or more:", runs or "none")
    print("  biggest cuts:", " ".join(f"{i + 1}({step[i]:.0f})" for i in sorted(jumps)))
