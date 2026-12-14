#!/usr/bin/env python3
from pathlib import Path
from PIL import Image
ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "app/src/main/assets/mir2-skin/source/mir2-ui.png"
OUT = ROOT / "app/src/main/res/drawable-nodpi"
OUT.mkdir(parents=True, exist_ok=True)
im = Image.open(SRC).convert("RGB")

# The supplied atlas is 1672x941. Crop only reusable artwork; no screenshot is
# placed over the activity and no close control is included in these crops.
panel = im.crop((807, 389, 1102, 601))
panel.save(OUT / "mir2_skin_panel.png", optimize=True)

def erase_gold_caption(crop):
    # The original atlas buttons contain captions. Rebuild only the caption
    # field from the surrounding dark stone pixels, keeping the carved frame.
    import numpy as np
    arr = np.array(crop).copy()
    h, w, _ = arr.shape
    for y in range(12, min(66, h)):
        band = arr[y, 18:w-18]
        bright = (band[:,0] > 135) & (band[:,1] > 85) & (band[:,0] > band[:,2] * 1.35)
        samples = band[~bright]
        if len(samples):
            color = np.median(samples, axis=0).astype(np.uint8)
            for x in range(65, min(170, w)):
                # A subtle deterministic grain keeps the center from looking flat.
                delta = ((x * 17 + y * 13) % 7) - 3
                arr[y, x] = np.clip(color.astype(int) + delta, 0, 255)
    return Image.fromarray(arr)

normal = erase_gold_caption(im.crop((790, 20, 1017, 97)))
pressed = erase_gold_caption(im.crop((1040, 20, 1261, 97)))
normal.save(OUT / "mir2_skin_button.png", optimize=True)
pressed.save(OUT / "mir2_skin_button_pressed.png", optimize=True)
print("Generated Mir2 atlas crops: panel fill + normal/pressed button textures")
