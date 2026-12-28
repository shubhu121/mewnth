#!/usr/bin/env python3
"""Measures every month's art and writes composeResources/files/art/<theme>.json. Run it after changing a pack.

Needs Pillow.
"""
import json
import pathlib

from PIL import Image

FILES = pathlib.Path(__file__).resolve().parent.parent / "shared/src/commonMain/composeResources/files"


def facts(path):
    image = Image.open(path).convert("RGBA")
    width, height = image.size
    left, top, right, bottom = image.getchannel("A").point(lambda alpha: 255 if alpha > 16 else 0).getbbox()
    edge = image.convert("L").crop((0, 0, width, height // 10)).resize((1, 1), Image.BOX).getpixel((0, 0))
    return {
        "left": round(left / width, 3),
        "top": round(top / height, 3),
        "right": round(right / width, 3),
        "bottom": round(bottom / height, 3),
        "topLight": round(edge / 255, 2),
    }


(FILES / "art").mkdir(exist_ok=True)
for theme in sorted((FILES / "themes").iterdir()):
    months = json.loads((theme / "theme.json").read_text())["months"]
    lines = ",\n".join("  " + json.dumps(facts(theme / month["art"])) for month in months)
    (FILES / "art" / f"{theme.name}.json").write_text(f"[\n{lines}\n]\n")
