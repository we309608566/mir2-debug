#!/usr/bin/env python3
from pathlib import Path
from PIL import Image, ImageOps

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/main/assets/mir2-skin/source/mir2-ico.png"
RES = ROOT / "app/src/main/res"
DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

if not SOURCE.is_file():
    raise SystemExit(f"Missing original launcher image: {SOURCE}")

image = Image.open(SOURCE).convert("RGBA")
for density, size in DENSITIES.items():
    folder = RES / f"mipmap-{density}"
    folder.mkdir(parents=True, exist_ok=True)
    fitted = ImageOps.contain(image, (size, size), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    canvas.alpha_composite(fitted, ((size - fitted.width) // 2, (size - fitted.height) // 2))
    canvas.save(folder / "ic_launcher.png", optimize=True)
    canvas.save(folder / "ic_launcher_round.png", optimize=True)

print("Generated density-specific launcher icons from mir2-ico.png")
