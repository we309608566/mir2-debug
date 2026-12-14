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
    px = crop.load()
    w, h = crop.size
    mask = []
    for y in range(h):
        row=[]
        for x in range(w):
            r,g,b=px[x,y]
            row.append(r > 155 and g > 105 and r > g * 1.12 and g > b * 1.28)
        mask.append(row)
    # Replace glyph pixels from nearby unmasked stone texture; iterative
    # neighbor propagation preserves the original carved button body.
    for _ in range(7):
        changes=[]
        for y in range(1,h-1):
            for x in range(1,w-1):
                if mask[y][x]:
                    vals=[]
                    for yy,xx in ((y-1,x),(y+1,x),(y,x-1),(y,x+1),(y-1,x-1),(y+1,x+1)):
                        if not mask[yy][xx]:
                            vals.append(px[xx,yy])
                    if vals:
                        changes.append((x,y,tuple(sum(v[i] for v in vals)//len(vals) for i in range(3))))
        for x,y,c in changes:
            px[x,y]=c
            mask[y][x]=False
    return crop

normal = erase_gold_caption(im.crop((790, 20, 1017, 97)))
pressed = erase_gold_caption(im.crop((1040, 20, 1261, 97)))
normal.save(OUT / "mir2_skin_button.png", optimize=True)
pressed.save(OUT / "mir2_skin_button_pressed.png", optimize=True)
print("Generated Mir2 atlas crops: panel fill + normal/pressed button textures")
