#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Makes pictures of the README and the welcome screen from the device-tests artifact of CI. Needs Pillow.
Usage, from the repository root: python tools/make-screenshots.py <folder with screenshots>"""
import sys
from pathlib import Path
from PIL import Image, ImageDraw


def cut(name, box, size, radius):
    image = Image.open(Path(sys.argv[1]) / f"{name}.png").convert("RGB").crop(box).resize(size, Image.LANCZOS)
    mask = Image.new("L", (size[0] * 4, size[1] * 4), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, mask.width - 1, mask.height - 1), radius * 4, fill=255)
    image = image.convert("RGBA")
    image.putalpha(mask.resize(size, Image.LANCZOS))
    return image


sheet = Image.new("RGBA", (1360, 424), (0, 0, 0, 0))
for i, name in enumerate(("russian-popup", "voice", "russian-dark")):
    sheet.paste(cut(name, (0, 1360, 1080, 2400), (440, 424), 18), (i * 460, 0))
sheet.save("assets/screenshot.png", optimize=True)
sheet = Image.new("RGBA", (1050, 756), (0, 0, 0, 0))
for i, name in enumerate(("look-size", "look-buttons", "look-themes-3")):
    sheet.paste(cut(name, (0, 130, 1080, 2330), (340, 693), 18), (i * 355, 32))
sheet.save("assets/look.png", optimize=True)
sheet = Image.new("RGBA", (1360, 319), (0, 0, 0, 0))
for i, name in enumerate(("theme-sea", "theme-city", "theme-sunset")):
    sheet.paste(cut(name, (0, 1490, 1080, 2273), (440, 319), 18), (i * 460, 0))
sheet.save("assets/themes.png", optimize=True)
cut("english", (0, 1490, 1080, 2259), (840, 598), 28).quantize(255, method=Image.Quantize.FASTOCTREE).save(
    "app/src/main/res/drawable-nodpi/setup_welcome_image.png", optimize=True)
