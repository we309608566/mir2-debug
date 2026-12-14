from pathlib import Path
from PIL import Image
from io import BytesIO
import base64
p=Path("app/src/main/assets/mir2-skin/source/mir2-ui.png")
im=Image.open(p).convert("RGB")
print(f"ATLAS_SIZE={im.width}x{im.height}")
im.thumbnail((640,480))
buf=BytesIO()
im.save(buf,format="JPEG",quality=55,optimize=True)
print("ATLAS_PREVIEW_B64="+base64.b64encode(buf.getvalue()).decode("ascii"))
