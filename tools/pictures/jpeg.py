# The files that the README and the store show. Pillow with these settings gives the same bytes again
import sys
from PIL import Image

source = sys.argv[1] + "/final/"
files = {name: f"docs/{name}.jpg" for name in ("hero", "screens")}
files |= {str(i): f"metadata/en-US/images/phoneScreenshots/{i}.jpg" for i in range(1, 6)}
for name, file in files.items():
    Image.open(f"{source}{name}.png").convert("RGB").save(file, quality=86, optimize=True, progressive=True)
