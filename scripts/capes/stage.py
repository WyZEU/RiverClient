"""The river bank behind the player in the Cosmetics screen: python scripts/capes/stage.py [preview.png]"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

import pix

W, H, BANK = 240, 200, 158  # the grass starts at BANK
pix.W, pix.H = W, H


def scene():
    p = pix.Pic(); shore = 128
    p.bands(0, shore, ['0d1126', '121a38', '1a294e', '274064', '3d5f7c', '5d8390'], .8); p.stars(4, 60, ['33427a', '56679f', 'a9b9e6'], (0, 0, W, 62))
    for x, y in ((38, 22), (196, 14), (128, 34)): p.twinkle(x, y, '56679f', 'dfe8ff')
    p.disc(186, 40, 11, '25355f'); p.disc(186, 40, 9, 'e9e6cf'); p.disc(183, 38, 2.2, 'cfcab0'); p.disc(189, 43, 1.6, 'cfcab0')
    def hills(seed, base, tall, wide, colour):
        r = np.random.default_rng(seed); a, b, c = r.random(3) * 6.28
        for x in range(W): top = base - tall * (.5 + .3 * math.sin(x / wide + a) + .15 * math.sin(x / wide * 2.3 + b) + .08 * math.sin(x / wide * 5.1 + c)); p.rect(x, round(top), 1, shore - round(top), colour)
    hills(1, 122, 46, 38, '2b4a66'); hills(2, 126, 34, 26, '1f3a52'); hills(5, 129, 20, 17, '16303f')
    r = np.random.default_rng(3)
    for x in range(0, W, 5):  # a line of far trees
        h = r.integers(5, 13)
        for i in range(h): w = i * .42 + (i % 3 == 0); p.line(x - w, shore - h + i, x + w, shore - h + i, '10242f')
    # the river: the sky upside down and darker, cut up by small waves
    for y in range(shore, BANK + 4):
        s = shore - 1 - round((y - shore) * 2.2); p.a[y] = (np.roll(p.a[max(0, s)], round(1.5 * math.sin(y * 1.9)), 0) * .72).astype(np.uint8)
    p.rect(0, shore, W, 1, '6f97a0')
    for _ in range(90): x, y = r.integers(0, W), r.integers(shore + 2, BANK); p.line(x, y, x + r.integers(2, 8), y, ('3f6a7e', '568494', '86b0b4')[r.integers(3)])
    for y in range(shore + 2, BANK): p.rect(186 - 3 + round(2 * math.sin(y * 2.1)), y, 6 if y % 3 else 2, 1, 'c9cdb8' if y % 2 else '7fa3a6')
    # the bank: grass on earth, laid in blocks like the game's
    earth = ['4a3526', '553d2b', '3f2d20', '5f4632']; grass = ['3f7a3a', '4a8b42', '366b34', '57994a']
    for y in range(BANK, H):
        for x in range(W):
            edge = 9 + (3 if (x // 4 * 7 + x // 9) % 5 < 2 else 0) + ((x * 5) % 3 == 0); k = r.integers(4)
            p.a[y, x] = pix.rgb(grass[k] if y - BANK < edge else earth[k]) if y > BANK + 1 else pix.rgb(('6fb158', '62a350')[k % 2])
    for x in range(0, W, 16): p.rect(x, BANK + 14, 1, H - BANK - 14, '38281c')
    p.rect(0, BANK + 30, W, 1, '38281c')
    for _ in range(14): x, y = r.integers(2, W - 4), r.integers(BANK + 16, H - 3); p.rect(x, y, 3, 2, '6f665c'); p.rect(x, y, 2, 1, '8a8074')
    for x, h in ((6, 26), (10, 34), (15, 22), (21, 30), (222, 32), (228, 24), (233, 38), (216, 20)):  # reeds on both sides
        for i in range(h): p.dot(x + round(.0035 * i * i * (1 if x < 120 else -1)), BANK - i, '2f5a35' if i % 5 else '3f7343')
        tip = round(.0035 * h * h * (1 if x < 120 else -1)); p.rect(x + tip, BANK - h - 5, 2, 6, '6e4a2d'); p.dot(x + tip, BANK - h - 5, '8a6140')
    for x in range(0, W, 3):  # loose blades of grass along the edge
        if r.random() < .55: p.line(x, BANK - r.integers(1, 4), x, BANK, '57994a')
    for x, c in ((52, 'f0e3a0'), (70, 'e8a0b8'), (182, 'f0e3a0'), (166, 'a9c4f0'), (200, 'e8a0b8')): p.rect(x, BANK - 4, 1, 4, '3f7a3a'); p.rect(x - 1, BANK - 6, 3, 2, c); p.dot(x, BANK - 5, 'ffffff')
    return Image.fromarray(p.a)


if __name__ == '__main__':
    im = scene(); im.quantize(256, dither=0).save(Path(__file__).resolve().parents[2] / 'src/main/resources/assets/clientcore/textures/cosmetics/stage.png', optimize=True)
    if len(sys.argv) > 1: im.resize((W * 4, H * 4), 0).save(sys.argv[1])
