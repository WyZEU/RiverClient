"""River's animated pixel art capes: 40 x 64 pixels, few colours, no soft edges.

python scripts/capes/pix.py              writes every cape into the mod and the launcher
python scripts/capes/pix.py <out.png>    draws a sheet to look at"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image

W, H = 40, 64
BAYER = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16 + 1 / 32
CAPES = {}


def cape(frames=1):
    def add(f): CAPES[f.__name__] = (f, frames); return f
    return add


def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
def wave(t, phase=0.0, times=1): return math.sin(2 * math.pi * (t * times - phase))


class Pic:
    def __init__(self, back='000000'): self.a = np.zeros((H, W, 3), np.uint8); self.a[:] = rgb(back)

    def dot(self, x, y, c):
        x, y = int(math.floor(x + .5)), int(math.floor(y + .5))
        if 0 <= x < W and 0 <= y < H: self.a[y, x] = rgb(c)

    def rect(self, x, y, w, h, c): self.a[max(0, y):max(0, y + h), max(0, x):max(0, x + w)] = rgb(c)

    def bands(self, y0, y1, colours, soft=.5):
        """Bands of flat colour that meet in a dithered edge. soft: how much of a band is dithered."""
        n = len(colours)
        for y in range(max(0, y0), min(H, y1)):
            v = (y - y0 + .5) / (y1 - y0) * (n - 1); i = min(int(v), n - 2); f = v - i; f = min(1, max(0, (f - .5) / soft + .5))
            for x in range(W): self.a[y, x] = rgb(colours[i + (f > BAYER[y % 4, x % 4])])

    def disc(self, cx, cy, r, c, keep=None): self.oval(cx, cy, r, r, c, keep)

    def oval(self, cx, cy, rx, ry, c, keep=None):
        """keep(x, y): only pixels it says yes to."""
        for y in range(H):
            for x in range(W):
                if ((x - cx) / rx) ** 2 + ((y - cy) / ry) ** 2 <= 1 and (keep is None or keep(x, y)): self.a[y, x] = rgb(c)

    def poly(self, points, c):
        for y in range(H):
            xs = []
            for (x0, y0), (x1, y1) in zip(points, points[1:] + points[:1]):
                if (y0 > y + .01) != (y1 > y + .01): xs.append(x0 + (y + .01 - y0) * (x1 - x0) / (y1 - y0))
            xs.sort()
            for a, b in zip(xs[::2], xs[1::2]): self.a[y, max(0, math.ceil(a - .5)):max(0, math.floor(b + .5))] = rgb(c)

    def line(self, x0, y0, x1, y1, c):
        n = max(1, round(max(abs(x1 - x0), abs(y1 - y0))))
        for i in range(n + 1): self.dot(x0 + (x1 - x0) * i / n, y0 + (y1 - y0) * i / n, c)

    def sprite(self, x, y, art, colours, flip=False):
        for j, row in enumerate(r.strip() for r in art.strip().splitlines()):
            for i, ch in enumerate(reversed(row) if flip else row):
                if ch != '.': self.dot(x + i, y + j, colours[ch])

    def both(self, x, y, art, colours):
        """A picture given as its left half (the middle column last): draws it and its mirror image."""
        rows = [r.strip() for r in art.strip().splitlines()]; w = max(map(len, rows))
        full = [r.ljust(w, '.') for r in rows]; self.sprite(x, y, '\n'.join(r + r[-2::-1] for r in full), colours)

    def stars(self, seed, n, colours, box=(0, 0, W, H)):
        r = np.random.default_rng(seed)
        for _ in range(n): self.dot(r.integers(box[0], box[2]), r.integers(box[1], box[3]), colours[r.integers(len(colours))])

    def twinkle(self, x, y, c, mid='ffffff', size=1):
        for i in range(1, size + 1):
            for dx, dy in ((i, 0), (-i, 0), (0, i), (0, -i)): self.dot(x + dx, y + dy, c)
        self.dot(x, y, mid)


def fish(p, curve, size, t, phase, colours, spots, beats):
    """A koi from above: discs along a bent line, painted by how far along and across a pixel is."""
    dark, base, light, fin, finlight = colours; n = 60; line = []
    for i in range(n + 1):
        s = i / n; x, y, a = curve(s); w = wave(t, s * .9 + phase, beats) * size * .1 * s * s; line.append((x - math.sin(a) * w, y + math.cos(a) * w))
    wide = lambda s: size * (.155 * (s / .3) ** .5 if s < .3 else .155 * max(0, 1 - (s - .3) / .74) ** .9 + .012)
    def at(s, o):
        i = min(n - 1, max(0, int(s * n))); (x0, y0), (x1, y1) = line[i], line[i + 1]; l = math.hypot(x1 - x0, y1 - y0) or 1; k = (s * n - i)
        return x0 + (x1 - x0) * k - (y1 - y0) / l * o, y0 + (y1 - y0) * k + (x1 - x0) / l * o
    flap = wave(t, phase + .2, beats) * .04 * size
    for side in (-1, 1):  # fins, then the forked tail
        p.poly([at(.22, side * wide(.22) * .7), at(.36, side * (size * .4 + flap)), at(.5, side * (size * .34 + flap)), at(.38, side * wide(.38) * .6)], fin); p.line(*at(.26, side * wide(.26)), *at(.42, side * (size * .36 + flap)), finlight)
        p.poly([at(.6, side * wide(.6) * .6), at(.76, side * size * .2), at(.7, side * wide(.7) * .5)], fin)
        p.poly([at(.9, 0), at(1.1, side * size * .1), at(1.44, side * size * .2), at(1.24, side * size * .02)], fin); p.line(*at(.98, side * .5), *at(1.36, side * size * .16), finlight)
    pix = {}
    for y in range(H):
        for x in range(W):
            best = min(((x - a) ** 2 + (y - b) ** 2, i) for i, (a, b) in enumerate(line)); s = best[1] / n; d = math.sqrt(best[0])
            if d <= wide(s) + .15:
                i = min(n - 1, best[1]); (x0, y0), (x1, y1) = line[i], line[i + 1]; side = math.copysign(1, (x1 - x0) * (y - y0) - (y1 - y0) * (x - x0)); pix[x, y] = (s, side * d / max(wide(s), .6))
    for (x, y), (s, o) in pix.items():
        edge = any((x + dx, y + dy) not in pix for dx, dy in ((1, 0), (0, 1))); c = dark if edge else light if o < -.45 and s > .1 else base
        for s0, o0, r, col, shade in spots:
            if (s - s0) ** 2 * 26 + (o - o0) ** 2 * .5 < r * r: c = shade if edge else col
        p.dot(x, y, c)
    for side in (-1, 1): p.dot(*at(.1, side * wide(.1) * .8), '11131f')


LOTUS = '''
    ....w....
    ..w.p.w..
    .wpwpwpw.
    .pPpwpPp.
    wpPpypPpw
    .PpyYypP.
    ..PPPPP..'''


@cape(96)
def koipond(p, t):
    p.bands(0, 64, ['1a7f80', '14696f', '0f525e', '0b3d4c'], .7)
    r = np.random.default_rng(5)
    for i in range(26):  # short bright waves that slide a little
        x, y, l = r.integers(0, 40), r.integers(0, 64), r.integers(2, 6); x += round(1.4 * wave(t, r.random(), 2)); p.line(x, y, x + l, y, '2f9f98' if i % 3 else '7fd9c8')
    # Two koi after each other, once around the pond. The angle runs by how far they swim, so they never speed up.
    rx, ry = 10.5, 17.5; n = 720; along = np.concatenate([[0], np.cumsum([math.hypot(rx * math.sin(2 * math.pi * i / n), ry * math.cos(2 * math.pi * i / n)) * 2 * math.pi / n for i in range(n)])]); whole = along[-1]
    def swim(at):
        def curve(s):
            a = 2 * math.pi * np.interp((at * whole - s * 21) % whole, along, np.arange(n + 1) / n); return 19.5 + math.cos(a) * rx, 32 + math.sin(a) * ry, math.atan2(-ry * math.cos(a), rx * math.sin(a))
        return curve
    for at in (t, t + .5):
        for i in range(22): x, y, _ = swim(at)(i / 22); p.disc(x + 2, y + 3, 2.1 * (1 - .6 * i / 22) + .4, '0a3341')
    fish(p, swim(t), 21, t, 0, ('c9bba8', 'f7f0e2', 'ffffff', 'e9a284', 'ffd9c4'), [(.12, 0, .55, 'f0592a', 'bf3d18'), (.42, .1, .62, 'f0592a', 'bf3d18'), (.76, 0, .5, 'f0592a', 'bf3d18')], 8)
    fish(p, swim(t + .5), 21, t, .5, ('1a2038', '2c3557', '4f5c88', '5f6da0', '9dabd6'), [(.2, 0, .5, 'f7c23c', 'c78a1c'), (.56, 0, .62, 'f7c23c', 'c78a1c')], 8)
    pad = lambda x, y, q, cut: (p.disc(x + 1, y + 1.4, q, '0a3341'), p.disc(x, y, q, '2f7d43', lambda a, b: abs(((math.atan2(b - y, a - x) - cut + math.pi) % (2 * math.pi)) - math.pi) > .34), p.disc(x - .4, y - .5, q - 1.2, '4aa352', lambda a, b: abs(((math.atan2(b - y, a - x) - cut + math.pi) % (2 * math.pi)) - math.pi) > .34 and (a - x - (b - y)) % 5 != 0))
    b = lambda ph: round(.6 * wave(t, ph, 2))
    pad(5, 6 + b(0), 7.2, .6); pad(16, 3 + b(.3), 3.7, 2.4); pad(35, 58 + b(.5), 7.4, 3.7); pad(25, 62 + b(.8), 3.6, 5.2); pad(36, 14 + b(.2), 3.4, 4.2); pad(3, 54 + b(.6), 4.2, .9)
    C = {'w': 'ffeef4', 'p': 'f7a8c6', 'P': 'd9709c', 'y': 'ffd95e', 'Y': 'e8a22e'}; p.sprite(2, 4 + b(0), LOTUS, C); p.sprite(30, 54 + b(.5), LOTUS, C)


@cape(48)
def jellyfish(p, t):
    p.bands(0, 64, ['1b63a8', '12458a', '0c2c68', '081a45', '050d28'], .7)
    for x, w in ((4, 3), (15, 5), (29, 3)):  # light from above
        for y in range(0, 34):
            for i in range(w):
                if BAYER[y % 4, (x + i + y // 3) % 4] > .25 + y / 45: p.dot(x + i + y // 3 - 3, y, '3f8fd0')
    r = np.random.default_rng(6)
    for _ in range(18): x, y, k = r.integers(0, 40), r.integers(0, 64), r.integers(1, 3); p.dot(x, (y - round(t * 64)) % 64, ('5fb8e8', 'a9e8ff')[k - 1])
    def jelly(cx, cy, s, phase, c):
        out, dark, mid, light, shine = c; b = wave(t, phase, 2); rx, ry = s * (1 + .09 * b), s * .95 * (1 - .1 * b); cy = cy + round(1.4 * wave(t, phase + .25, 2)); n = round(s * .9)
        for i in range(n):  # thin arms that wave behind it
            u = (i + .5) / n * 2 - 1; long = s * (2.1 + .8 * ((i * 7) % 5) / 5)
            for k in range(int(long)):
                v = k / long
                if k > long * .7 and k % 2: continue
                p.dot(cx + u * rx * .86 * (1 - .3 * v) + s * .26 * v * wave(t, phase + v * .9 + i * .11, 2), cy + k + 1, mid if i % 2 else dark)
        for i in (-1, 0, 1):  # the thick frilly ones
            for k in range(int(s * 1.7)): v = k / (s * 1.7); x = cx + i * s * .3 + s * .22 * v * wave(t, phase + v * .8 + i * .2, 2); q = 1 if k % 3 else 0; p.rect(round(x) - (1 if q and v < .7 else 0), round(cy + k), 2 if v < .7 else 1, 1, light if (k + i) % 3 else shine)
        top = lambda x, y: y <= cy + (1 if round((x - cx) / rx * 3 + 9) % 2 else 0)
        p.oval(cx, cy, rx, ry, out, top); p.oval(cx, cy, rx - 1.1, ry - 1.1, mid, lambda x, y: y < cy + .5); p.oval(cx - .6, cy - .8, rx - 2.6, ry - 2.4, light, lambda x, y: y < cy - .5 and (x + y) % 2 == 0 or y < cy - ry * .5)
        for u in (-.42, 0, .42): p.oval(cx + u * rx, cy - ry * .36, max(1, s * .13), max(1, s * .2), dark)
        p.line(cx - rx * .55, cy - ry * .62, cx - rx * .2, cy - ry * .84, shine); p.dot(cx - rx * .72, cy - ry * .4, shine)
    pink, cyan = ('ffc6f2', 'a33bbd', 'd764d0', 'f59ae4', 'ffffff'), ('c4f6ff', '1f6fc2', '3a9fdc', '7fd4f2', 'ffffff')
    jelly(33, 11, 4.2, .4, cyan); jelly(6, 41, 4.6, .75, cyan); jelly(18, 21, 12, 0, pink)


FOX = '''
    .D.....
    DDk....
    kDOk...
    kOoOk..
    kOooOOO
    kOooooo
    koooooo
    kWooooo
    .kWoooo
    ..kkooo
    ..kOood
    .kOoood
    .kOoood
    kOooood
    koooodd
    koooodd'''
TAIL = '''
    ........kkkk...
    .....kkkOOWWkk.
    kkkkkooOoOWWWWk
    ooooooooooWWWwk
    dooooooodowwwk.
    kkkkkkkkkkkkk..'''
DUCK = '''
    ..kkk..
    .kYYYk.
    .kyyeBB
    .kyyyb.
    kkkyyk.
    kYyyyyk
    kyddyyk
    .kyyyk.
    ..b.b..'''
SPRUCE = '''
    ...n...
    ..ngg..
    ...g...
    ..nng..
    .nggggg
    ..ggg..
    .nnngg.
    nnggggg
    ..ggg..
    .nnnngg
    ngggggg
    ...t...'''
CREEPER = ['XX..XX', 'XX..XX', '..XX..', '.XXXX.', '.XXXX.', '.X..X.']


@cape(72)
def newyear(p, t):
    f = t * 72; shore = 43; sparks = []; age = lambda start: (f - start) % 72
    r = np.random.default_rng(11)

    def burst(start, cx, cy, size, ramp, rings):
        a = age(start)
        if a >= 64:  # the rocket on its way up
            k = (a - 64) / 8; y = shore - 2 - (shore - 2 - cy) * (1 - (1 - k) ** 2)
            for i in range(4): sparks.append((cx + (1 if (int(f) + i) % 3 == 0 and i > 1 else 0), y + i, ('fff6d8', 'ffd079', 'd98a3a', '7a4a34')[i]))
        if a >= 30: return
        far = lambda b: 1 - math.exp(-max(0, b) / 4.2)
        for n, part, turn in rings:
            for i in range(n):
                q = 2 * math.pi * (i + turn) / n; keep = r.random()
                for back in range(5, -1, -1):  # the tail first, the bright head last
                    b = a - back * .75
                    if b < 0: continue
                    step = int(b / 4.6) + (back + 1) // 2
                    if step >= len(ramp) or a > 17 and (keep < (a - 17) / 13 or (int(f) + i) % 3 == 0): continue
                    d = size * part * far(b); sparks.append((cx + math.cos(q) * d, cy + math.sin(q) * d + .011 * b * b, ramp[step]))
        if a < 2.5: sparks.extend((cx + x, cy + y, 'ffffff') for x in (-1, 0, 1) for y in (-1, 0, 1) if a < 1.5 or not x or not y)

    def creeper(start, cx, cy, size):
        a = age(start)
        if a >= 64:
            k = (a - 64) / 8; y = shore - 2 - (shore - 2 - cy) * (1 - (1 - k) ** 2)
            for i in range(4): sparks.append((cx, y + i, ('f3ffd8', 'b8f27a', '57b83f', '2b6b3a')[i]))
        if a >= 34: return
        cell = max(.2, size / 3 * (1 - math.exp(-a / 2.2))); c = ['ffffff', 'e4ffc4', '9df56a', '6fdd4e', '4fbf42', '2f8f3c', '1f6440'][min(6, int(a / 4))]
        for y in range(H):
            for x in range(W):
                i, j = int(abs(x - cx) / cell), int((y - cy) / cell + 3) if y >= cy - 3 * cell else 9
                if i > 2 or j > 5 or CREEPER[j][3 + i] != 'X': continue
                own = (x * 73 + y * 151 + x * y * 7) % 97 / 97  # when this spark goes out
                if own > (a - 7) / 21: sparks.append((x, y + .005 * a * a * (.6 + own), 'eaffd0' if a > 6 and (int(own * 97) + int(f)) % 9 == 0 else c))

    gold = ['ffffff', 'fff0a8', 'ffc83d', 'f08a24', 'a8492a', '5a2c3c']; red = ['ffffff', 'ffd0c4', 'ff6a5a', 'd8323f', '8a2340', '4a1d40']; blue = ['ffffff', 'd0f4ff', '6cd0ff', '2f8fe8', '2458a8', '1b3570']
    white = ['ffffff', 'ffffff', 'e6dcff', 'b9a5f0', '7463b8', '3b3a78']
    burst(66, 20, 18, 18.5, gold, [(20, 1, 0), (14, .68, .5), (8, .36, 0)]); creeper(14, 19.5, 17, 9.2)
    burst(35, 11, 13, 11.5, red, [(14, 1, 0), (8, .55, .5)]); burst(42, 29, 21, 11.5, blue, [(14, 1, .5), (8, .55, 0)]); burst(51, 15, 25, 8.5, white, [(12, 1, 0), (6, .5, .5)])
    light = max(0, *(1 - age(s) / 13 for s in (66, 14, 35, 42, 51))); near = light > .3

    p.bands(0, shore, ['090f28', '0e1a3f', '162a58', '21407a'], .45)
    for x, y, c in ((3, 5, 1), (9, 11, 0), (15, 3, 0), (24, 6, 1), (31, 3, 0), (36, 9, 2), (33, 16, 0), (5, 20, 0), (12, 24, 1), (27, 13, 0), (37, 25, 0), (2, 30, 0), (22, 29, 0), (18, 13, 0)):
        p.dot(x, y, ('4a5f95', '8ba2d2', 'dbe6fb')[c] if (int(f / 9) + x) % 5 else '33457a')
    for x, h in zip(range(W), [5, 6, 6, 7, 8, 8, 9, 8, 8, 7, 6, 6, 5, 5, 6, 7, 8, 9, 10, 11, 11, 12, 12, 11, 10, 10, 9, 8, 7, 7, 6, 6, 5, 6, 7, 7, 8, 8, 7, 7]):  # hills with snow on top
        p.rect(x, shore - h, 1, h, '1b2f60' if not near else '233b74'); p.rect(x, shore - h, 1, 1 + (h > 8) + (h > 10) + (x % 3 == 0), '6f8bc0' if not near else 'a3b9e2')
    for x, y in ((26, 32), (33, 31)): p.sprite(x, y, SPRUCE, {'g': '0b2730', 'n': 'c4d3ee' if near else '8fa6d0', 't': '2a1c1c'})
    windows = []
    for x, w, h in ((2, 9, 5), (13, 7, 4)):  # two houses with their lights on
        p.rect(x, shore - h, w, h, '4a3432'); p.rect(x, shore - h, 1, h, '2e2126'); p.rect(x + w - 1, shore - h, 1, h, '2e2126')
        for j in range(4): p.rect(x - 1 + j, shore - h - 1 - j, w + 2 - 2 * j, 1, 'e2ebfa' if j == 3 or near else 'a9bbdc')
        for i in (2, w - 4): p.rect(x + i, shore - h + 1, 2, 2, 'ffd15c'); p.dot(x + i, shore - h + 1, 'fff0b0'); windows.append(x + i)
    for x, y, c in sparks:
        if y < shore - 1: p.dot(x, y, c)

    p.bands(shore, H, ['1b3a70', '132a56', '0d1c40', '091230'], .45); p.rect(0, shore, W, 1, '35548a')
    q = np.random.default_rng(3)
    for i in range(20): x, y, l = q.integers(0, 40), q.integers(shore + 2, 64), q.integers(2, 6); x += round(1.3 * wave(t, q.random(), 3)); p.line(x, y, x + l, y, '29509a' if i % 4 == 0 else '1f4080')
    for x in windows:
        for j in range(1, 9):
            if (j + int(f / 6)) % 3: p.rect(x + round(.8 * wave(t, j * .23, 4)), shore + j, 2 if j < 6 else 1, 1, 'e8a83e' if j < 4 else '8a5a3a')
    dim = lambda c: '%02x%02x%02x' % tuple(int(v * .78 + w * .22) for v, w in zip(rgb(c), (16, 38, 80)))
    for x, y, c in sparks:  # the same sparks in the water, squashed and broken up by the waves
        y = shore + 1 + (shore - y) * .52
        if int(y) % 2 == 0: p.dot(x + 1.2 * wave(t, y * .11, 4), y, dim(c))

    for y, c in ((58, '7a5636'), (59, '63442b'), (60, '3d2a22'), (61, '6d4c30'), (62, '573b27'), (63, '35251f')): p.rect(3, y, 34, 1, c)  # the dock
    for x in (4, 34): p.rect(x, 52, 3, 12, '4c3424'); p.rect(x, 52, 1, 12, '6d4c30'); p.rect(x, 51, 3, 1, 'e6eefb'); p.dot(x + 1, 50, 'e6eefb')
    for x in range(3, 37):
        if (x * 5) % 7 < 4: p.dot(x, 58, 'dfe9fa')
    lit = near; C = {'k': '4b2016', 'D': '2c1614', 'o': 'd96c26', 'O': 'ffc27a' if lit else 'ee8d3c', 'd': 'b24f1b', 'W': 'fff4e6', 'w': 'd9c3b4', 'y': 'f2c033', 'Y': 'ffe88a' if lit else 'ffd95e'}
    sway = round(.5 + .5 * wave(t, 0, 2)); p.sprite(22, 53 - (1 if sway else 0), TAIL, C); p.both(14, 43, FOX, C); p.sprite(7, 49 - (int(f) % 36 < 3), DUCK, C | {'k': '7a4a12', 'd': 'd99a22', 'e': '2a1a12', 'B': 'ff9a3c', 'b': 'e0701c'})


def on_wing(u, v):
    """The visible parts of the elytra in the 64 x 32 layout, the same as in draw-capes.mjs."""
    if v == 0 and 31 <= u < 40 or v == 1 and 32 <= u < 34 or 11 <= v < 22 and u == 22: return True
    if v < 2: return False
    left = 34 if v < 4 else 35 if v < 11 else 36 if v < 16 else 37 if v < 19 else 38 if v < 21 else 39
    return left <= u < (42 if v < 3 else 43 if v < 4 else 44 if v < 7 else 45 if v < 11 else 46)


def texture(art):
    """Lays the picture out the way the game wants a cape: back, edges, and a darker mirror image inside."""
    k = 4; out = np.zeros((32 * k, 64 * k, 4), np.uint8); solid = lambda a: np.dstack([a, np.full(a.shape[:2], 255, np.uint8)])
    out[k:17 * k, k:11 * k] = solid(art); inside = (art[:, ::-1] * .45).astype(np.uint8)
    out[k:17 * k, 0:k] = solid(np.repeat(art[:, :1], k, 1)); out[k:17 * k, 11 * k:12 * k] = solid(np.repeat(art[:, -1:], k, 1)); out[k:17 * k, 12 * k:22 * k] = solid(inside)
    out[0:k, k:11 * k] = solid(np.repeat(art[:1], k, 0)); out[0:k, 11 * k:21 * k] = solid(np.repeat(art[-1:], k, 0))
    return Image.fromarray(out)


def elytra(art):
    k = 4; out = np.zeros((32 * k, 64 * k, 4), np.uint8)
    for y in range(22 * k):
        for x in range(22 * k, 46 * k):
            if on_wing(x // k, y // k): out[y, x] = (*art[min(63, max(0, y - 4 * k)), min(39, max(0, x - 35 * k))], 255)
    return Image.fromarray(out)


def build():
    root = Path(__file__).resolve().parents[2]; mod = root / 'src/client/resources/assets/clientcore/textures/cape'; launcher = root / 'launcher/src/assets/capes'
    for name, (draw, frames) in CAPES.items():
        size = 0
        for i in range(frames):
            pic = Pic(); draw(pic, i / frames); im = texture(pic.a); im.quantize(256, dither=0).save(mod / f'{name}_{i}.png', optimize=True); size += (mod / f'{name}_{i}.png').stat().st_size
            if i == 0: im.save(mod / f'{name}.png', optimize=True); im.save(launcher / f'{name}.png', optimize=True); elytra(pic.a).save(mod / f'elytra_{name}.png', optimize=True)
        print(name, frames, 'frames', size // 1024, 'KB')


if __name__ == '__main__':
    if len(sys.argv) < 2: build(); sys.exit()
    out, *names = sys.argv[1:]; names = names or list(CAPES); k = 9; sheet = Image.new('RGB', (len(names) * (W * k + 14), H * k + 14), (34, 36, 42))
    for i, name in enumerate(names): pic = Pic(); CAPES[name][0](pic, .1); sheet.paste(Image.fromarray(pic.a).resize((W * k, H * k), 0), (i * (W * k + 14) + 7, 7))
    sheet.save(out)
