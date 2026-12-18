"""Rebuilds public/assets/img/icons.svg from the app's own Material Symbols drawables.

Only icons the pages use are included: every `icons.svg#name` and `data-icon="name"` in the HTML and
site.js, plus EXTRA. The `logo` symbol (the app icon's glyph) is kept from the current sprite.
Run from anywhere: python3 -I website/tools/build-sprite.py
"""
import pathlib
import re

SITE = pathlib.Path(__file__).resolve().parents[1]
PUBLIC = SITE / "public"
DRAWABLES = SITE.parent / "core/designsystem/src/main/res/drawable"
SPRITE = PUBLIC / "assets/img/icons.svg"
EXTRA = {"category"}  # set from site.js when no category is chosen

names = set(EXTRA)
for f in [*PUBLIC.glob("*.html"), PUBLIC / "assets/js/site.js"]:
    text = f.read_text()
    names |= set(re.findall(r"icons\.svg#([a-z0-9-]+)", text))
    names |= set(re.findall(r'data-icon="([a-z0-9-]+)"', text))
names.discard("logo")

logo = re.search(r'<symbol id="logo".*?</symbol>', SPRITE.read_text(), re.S)
if not logo:
    raise SystemExit("The current sprite has no logo symbol to keep")

parts = [
    '<svg xmlns="http://www.w3.org/2000/svg">',
    "<!-- Material Symbols Rounded by Google, Apache License 2.0. Taken from the app's own icon set. -->",
]
for name in sorted(names):
    drawable = DRAWABLES / f"ic_sym_{name.replace('-', '_')}.xml"
    if not drawable.exists():
        raise SystemExit(f"No drawable for icon '{name}': {drawable}")
    paths = re.findall(r'android:pathData="([^"]+)"', drawable.read_text())
    body = "".join(f'<path d="{d}"/>' for d in paths)
    parts.append(f'<symbol id="{name}" viewBox="0 -960 960 960">{body}</symbol>')
parts.append(logo.group(0))
parts.append("</svg>")
SPRITE.write_text("\n".join(parts) + "\n")
print(f"{SPRITE.relative_to(SITE)}: {len(names)} icons + logo, {SPRITE.stat().st_size} bytes")
