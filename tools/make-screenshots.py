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


def sheet(target, names, box, size, step, canvas, top=0):
    image = Image.new("RGBA", canvas, (0, 0, 0, 0))
    for i, name in enumerate(names):
        image.paste(cut(name, box, size, 18), (i * step, top))
    image.save(target, optimize=True)


for suffix, prefix, keyboards in (
        ("", "english-", ("english-popup", "english-voice", "english-dark")),
        (".ru", "", ("russian-popup", "voice", "russian-dark"))):
    sheet(f"assets/screenshot{suffix}.png", keyboards, (0, 1360, 1080, 2400), (440, 424), 460, (1360, 424))
    sheet(f"assets/look{suffix}.png", [f"{prefix}look-{name}" for name in ("size", "buttons", "themes-3")],
          (0, 130, 1080, 2330), (340, 693), 355, (1050, 756), 32)
    sheet(f"assets/themes{suffix}.png", [f"{prefix}theme-{name}" for name in ("sea", "city", "sunset")],
          (0, 1490, 1080, 2273), (440, 319), 460, (1360, 319))
cut("english", (0, 1490, 1080, 2259), (840, 598), 28).quantize(255, method=Image.Quantize.FASTOCTREE).save(
    "app/src/main/res/drawable-nodpi/setup_welcome_image.png", optimize=True)
