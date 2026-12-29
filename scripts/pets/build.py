"""Builds River's pets: python scripts/pets/build.py (needs numpy, opencv, pillow and moderngl).

Each pet is modelled and animated in its own file. This writes what the game loads: <id>.bin (bones,
quads and clips), <id>.png, <id>_glow.png (the parts that shine) and <id>-preview.png (its card)."""
import importlib
import struct
from pathlib import Path

import numpy as np
from PIL import Image

from kit import CLIPS
from view import render

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/clientcore/textures/cosmetics/pets"
PETS = {"petduckling": "duckling", "petotter": "otter", "petpanda": "panda", "petwhelp": "whelp", "petkoi": "koi", "petlantern": "wisp"}
FPS = 30
STEPS = (32, 32, 32, 256, 256, 256, 4096, 4096, 4096)  # how finely turn, move and scale are stored


def pack(pet, height):
    data = bytearray(struct.pack(">If?H", 0x52504554, pet.scale, pet.flies, len(pet.bones)))
    for parent, pivot, rest, look, drag, lag in pet.bones: data += struct.pack(">h9f", parent, *pivot, *rest, look, drag, lag)
    data += struct.pack(">H", len(pet.faces))
    for bones, glow, points, uvs in pet.faces:
        data += struct.pack(">4B?", *bones, glow)
        for p, (u, v) in zip(points, uvs): data += struct.pack(">5f", *p, u / pet.size, v / height)
    data += struct.pack(">B", len(pet.clips))
    for name, (_, seconds, loop, stride) in pet.clips.items():
        n = max(2, round(seconds * FPS))
        # A loop comes back to its first frame, a trick also stores where it ends.
        frames = np.array([pet.sample(name, i / (n if loop else n - 1)) for i in range(n)]).reshape(n, -1)
        whole = np.round(frames * np.tile(STEPS, len(pet.bones))).astype(int); assert abs(whole).max() < 32768, name
        used = np.flatnonzero(whole.any(0))
        data += struct.pack(">Bf?fHH", CLIPS.index(name), seconds, loop, stride * pet.scale / 16, n, len(used))
        for c in used:
            still = (whole[:, c] == whole[0, c]).all()
            data += struct.pack(">H?", c, still) + whole[: 1 if still else n, c].astype(">i2").tobytes()
    return bytes(data)


def fit(big):
    """Cut to what is drawn and put it in the middle of the 256x192 card, as large as it goes."""
    big = big.crop(big.getchannel("A").point(lambda a: 255 * (a > 12)).getbbox()); k = min(240 / big.width, 176 / big.height)
    big = big.convert("RGBa").resize((round(big.width * k), round(big.height * k)), Image.LANCZOS).convert("RGBA")
    out = Image.new("RGBA", (256, 192)); out.paste(big, ((256 - big.width) // 2, (192 - big.height) // 2)); return out


def card(pet):
    """The picture on its card. Drawn on black and on white, which gives away how see-through each pixel is."""
    v = pet.sample("idle", .08); p = pet.points(v) * pet.scale; lo, hi = p.min((0, 1)), p.max((0, 1)); tall = max(hi[1] - lo[1], (hi[0] - lo[0] + hi[2] - lo[2]) * .62)
    view = dict(yaw=36, pitch=12, size=(768, 576), zoom=33 / tall, centre=tuple((lo + hi) / 2), ground=False)
    black, white = (render(pet, v, bg=bg, **view).astype(float) for bg in ((0, 0, 0), (255, 255, 255)))
    alpha = np.clip(1 - (white - black).mean(-1) / 255, 0, 1); colour = black / np.maximum(alpha, 1e-3)[..., None]
    return fit(Image.fromarray(np.dstack([colour.clip(0, 255), alpha * 255]).round().astype(np.uint8)))


if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name, module in PETS.items():
        pet = importlib.import_module(module).build(); height = -(-(pet.y + pet.row) // 16) * 16
        (OUT / f"{name}.bin").write_bytes(pack(pet, height))
        Image.fromarray(pet.base[:height]).save(OUT / f"{name}.png", optimize=True)
        Image.fromarray(pet.glow[:height]).save(OUT / f"{name}_glow.png", optimize=True)
        card(pet).save(OUT / f"{name}-preview.png", optimize=True)
        print(name, len(pet.bones), "bones,", len(pet.faces), "quads,", len(pet.clips), "clips,", (OUT / f"{name}.bin").stat().st_size // 1024, "KB")
