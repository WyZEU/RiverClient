"""Builds River's wings: python scripts/wings/build.py (needs numpy, opencv, pillow and moderngl).

Each pair is drawn and rigged in its own file. This writes what the game loads: <id>.bin (bones and
quads), <id>.png, <id>_glow.png (the parts that shine in the dark) and <id>-preview.png (its card)."""
import importlib
import math
import struct
from pathlib import Path

import numpy as np
from PIL import Image

import preview

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/clientcore/textures/cosmetics/wings"
PAIRS = {"wingemberdragon": "ember", "wingvampirelord": "vampire", "wingaurora": "aurora", "wingsoulbound": "soul"}
BACK = preview.BACK


def pack(rig, sheet, height):
    k = sheet.h / height  # the picture is cut to what is used
    data = bytearray(struct.pack(">IH", 0x52574E32, len(rig.bones)))
    for parent, pivot, fold, spread, flap, lag, bob, upright in rig.bones:
        angles = [math.radians(a) for a in (*fold, *spread, *flap)]
        data += struct.pack(">h3f9ff3fB", parent, pivot[0], pivot[1], pivot[2] + BACK, *angles, lag, *bob, upright)
    data += struct.pack(">H", len(rig.faces))
    for verts, uvs, glow, phase in rig.faces:
        frames, step = glow if isinstance(glow, tuple) else (int(glow), 0)  # 0 solid, 1 shines, more: fire with that many frames
        data += struct.pack(">Bf", frames, phase) + (struct.pack(">f", step * k) if frames > 1 else b"")
        mu, mv = np.mean(uvs, 0)
        for (x, y, z, a, b, weight), (u, v) in zip(verts, uvs):
            u += np.sign(mu - u) * .15 / sheet.w; v += np.sign(mv - v) * .15 / sheet.h  # a hair in, or the edge shows the picture next to it
            data += struct.pack(">3f2Bf2f", x, y, z + BACK, a, b, weight, u, v * k)
    return bytes(data)


def fit(big):
    """Cut to what is drawn and put it in the middle of the 256x192 card, as large as it goes."""
    big = big.crop(big.getchannel("A").point(lambda a: 255 * (a > 12)).getbbox()); k = min(240 / big.width, 176 / big.height)
    big = big.convert("RGBa").resize((round(big.width * k), round(big.height * k)), Image.LANCZOS).convert("RGBA")
    out = Image.new("RGBA", (256, 192)); out.paste(big, ((256 - big.width) // 2, (192 - big.height) // 2)); return out


def card(rig, sheet, small):
    """The picture on its card. Drawn on black and on white, which gives away how see-through each pixel is."""
    rig.frame = 4
    view = dict(yaw=14, pitch=6, t=0.12, spread=1, size=(768, 576), zoom=1.7 if small else 1, body_too=False)
    black, white = (preview.render(rig, sheet.base, sheet.glow, None, bg=bg, **view).astype(float) for bg in ((0, 0, 0), (255, 255, 255)))
    alpha = np.clip(1 - (white - black).mean(-1) / 255, 0, 1)
    colour = black / np.maximum(alpha, 1e-3)[..., None]
    return fit(Image.fromarray(np.dstack([colour.clip(0, 255), alpha * 255]).round().astype(np.uint8)))


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name, module in PAIRS.items():
        for small in (False, True):
            rig, sheet = importlib.import_module(module).build(small)
            cosmetic = name + ("small" if small else "")
            height = -(-(sheet.y + sheet.row) // 16) * 16
            (OUT / f"{cosmetic}.bin").write_bytes(pack(rig, sheet, height))
            Image.fromarray(sheet.base[:height]).save(OUT / f"{cosmetic}.png", optimize=True)
            Image.fromarray(sheet.glow[:height]).save(OUT / f"{cosmetic}_glow.png", optimize=True)
            card(rig, sheet, small).save(OUT / f"{cosmetic}-preview.png", optimize=True)
            print(cosmetic, len(rig.bones), "bones,", len(rig.faces), "quads, texture 256 x", height)
