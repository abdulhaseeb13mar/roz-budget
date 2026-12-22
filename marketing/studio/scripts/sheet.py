"""Contact sheet: python sheet.py out.png cols width frame1.png frame2.png …"""
import sys
from PIL import Image, ImageDraw
out, cols, w = sys.argv[1], int(sys.argv[2]), int(sys.argv[3])
fs = sys.argv[4:]
ims = [Image.open(f).convert("RGB") for f in fs]
h = round(ims[0].height * w / ims[0].width)
rows = -(-len(ims) // cols)
s = Image.new("RGB", (cols * (w + 6) - 6, rows * (h + 6) - 6), (70, 70, 70))
for i, im in enumerate(ims):
    x, y = i % cols * (w + 6), i // cols * (h + 6)
    s.paste(im.resize((w, h), Image.LANCZOS), (x, y))
    ImageDraw.Draw(s).text((x + 6, y + 4), fs[i].split("/")[-1].split(".")[0], fill=(255, 255, 0))
s.save(out)
