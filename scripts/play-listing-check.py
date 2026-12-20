#!/usr/bin/env python3
"""Checks the Google Play listing in play/listing/ against Play's limits (T81). Run by verify.sh.

Text: title <= 30, short description <= 80, full description <= 4,000, each release note <= 500.
Images: icon 512x512 PNG; feature graphic 1024x500 without alpha; 4-8 phone screenshots, PNG without
alpha, sides 1080-3840 px (1080 or more keeps them eligible for recommendations), long side at most
2.3 times the short one. Real figures and the working name are checked elsewhere (privacy-scan.py and
the name guard in verify.sh).
"""
import pathlib
import struct
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
LISTINGS = ROOT / "play" / "listing"
LIMITS = {"title.txt": 30, "short_description.txt": 80, "full_description.txt": 4000}
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"


def png_info(path):
    """(width, height, has_alpha) from the IHDR chunk."""
    data = path.read_bytes()[:33]
    if data[:8] != PNG_SIGNATURE or data[12:16] != b"IHDR":
        raise ValueError("not a PNG")
    width, height, _depth, color_type = struct.unpack(">IIBB", data[16:26])
    return width, height, color_type in (4, 6)


def main():
    errors = []
    locales = sorted(p for p in LISTINGS.iterdir() if p.is_dir()) if LISTINGS.is_dir() else []
    if not locales:
        errors.append(f"no listing in {LISTINGS}")
    for loc in locales:
        for name, limit in LIMITS.items():
            f = loc / name
            if not f.is_file():
                errors.append(f"{f}: missing")
                continue
            text = f.read_text(encoding="utf-8").rstrip("\n")
            if not text.strip():
                errors.append(f"{f}: empty")
            if len(text) > limit:
                errors.append(f"{f}: {len(text)} characters, limit {limit}")
            if name != "full_description.txt" and "\n" in text:
                errors.append(f"{f}: must be one line")
        for note in sorted((loc / "changelogs").glob("*.txt")):
            n = len(note.read_text(encoding="utf-8").rstrip("\n"))
            if n > 500:
                errors.append(f"{note}: {n} characters, limit 500")
        images = loc / "images"
        try:
            w, h, _ = png_info(images / "icon.png")
            if (w, h) != (512, 512):
                errors.append(f"icon.png: {w}x{h}, want 512x512")
            w, h, alpha = png_info(images / "featureGraphic.png")
            if (w, h) != (1024, 500) or alpha:
                errors.append(f"featureGraphic.png: {w}x{h}{' with alpha' if alpha else ''}, want 1024x500 without alpha")
        except (OSError, ValueError) as e:
            errors.append(f"{images}: {e}")
        shots = sorted((images / "phoneScreenshots").glob("*.png"))
        if not 4 <= len(shots) <= 8:
            errors.append(f"{images / 'phoneScreenshots'}: {len(shots)} screenshots, want 4 to 8")
        for s in shots:
            w, h, alpha = png_info(s)
            short, long_ = min(w, h), max(w, h)
            if alpha or short < 1080 or long_ > 3840 or long_ > 2.3 * short:
                errors.append(f"{s.name}: {w}x{h}{' with alpha' if alpha else ''}")
    for e in errors:
        print("FAIL:", e, file=sys.stderr)
    if errors:
        sys.exit(1)
    print(f"Play listing OK ({', '.join(p.name for p in locales)})")


if __name__ == "__main__":
    main()
