#!/usr/bin/env python3
from pathlib import Path
from PIL import Image
ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "app/src/main/assets/mir2-skin/source/mir2-ui.png"
OUT = ROOT / "app/src/main/res/drawable-nodpi"
OUT.mkdir(parents=True, exist_ok=True)
im = Image.open(SRC).convert("RGBA")
if im.size != (1536, 1024):
    raise SystemExit(f"Unexpected mir2-ui.png dimensions: {im.size}; refusing guessed crop coordinates")

# These coordinates are measured from the actual 1536x1024 atlas in the repo.
# Header banner (brand + title), without using the full screenshot as a background.
im.crop((0, 0, 542, 82)).save(OUT / "mir2_skin_header.png", optimize=True)

# Clean stone interior from the large framed panel; the frame itself remains
# drawn by Android so the texture can resize without stretching ornamental edges.
im.crop((580, 260, 918, 505)).save(OUT / "mir2_skin_panel.png", optimize=True)

# Top navigation tabs: original normal row and red selected row.
tabs = [
    ("client", 802, 1032),
    ("m2", 1044, 1265),
    ("service", 1279, 1512),
]
for name, left, right in tabs:
    im.crop((left, 10, right, 84)).save(OUT / f"mir2_tab_{name}.png", optimize=True)
    im.crop((left, 102, right, 178)).save(OUT / f"mir2_tab_{name}_active.png", optimize=True)

# Action buttons from the original atlas. Labels are baked into these crops,
# so Android uses them without drawing duplicate text over the artwork.
actions = [
    ("save", 17, 188),
    ("reset", 197, 367),
    ("exit", 377, 547),
]
for name, left, right in actions:
    im.crop((left, 559, right, 619)).save(OUT / f"mir2_action_{name}.png", optimize=True)
    im.crop((left, 631, right, 691)).save(OUT / f"mir2_action_{name}_active.png", optimize=True)

# Native CheckBox widgets use the atlas checkbox states as their button drawables.
for name, rect in [
    ("checked", (617, 582, 666, 630)),
    ("unchecked", (695, 582, 744, 630)),
]:
    im.crop(rect).resize((72, 72), Image.Resampling.LANCZOS).save(
        OUT / f"mir2_checkbox_{name}.png", optimize=True
    )

# The slider thumb is isolated from its track so SeekBar remains interactive.
thumb = im.crop((920, 800, 1000, 880)).convert("RGBA")
from PIL import ImageDraw
mask = Image.new("L", thumb.size, 0)
ImageDraw.Draw(mask).ellipse((5, 5, 75, 75), fill=255)
thumb.putalpha(mask)
thumb.resize((84, 84), Image.Resampling.LANCZOS).save(OUT / "mir2_slider_thumb.png", optimize=True)

print("Generated header, stone panel texture, and six exact tab states from 1536x1024 atlas.")
