"""Minecraft-style kit: two texture pixels per model pixel, small palettes, boxes and flat panels."""
import math
import cv2
import numpy as np
from core import Rig, bezier

D = 2  # texture pixels per model pixel

def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
def pal(*hexes): return np.array([rgb(h) for h in hexes], np.uint8)

class Sheet:
    """The texture. Everything is painted at its final size, pixel by pixel."""
    def __init__(self, w=256, h=256):
        self.w, self.h = w, h; self.base = np.zeros((h, w, 4), np.uint8); self.glow = np.zeros((h, w, 4), np.uint8); self.x = self.y = self.row = 0

    def add(self, colour, alpha=None, glow=None):
        """colour (h, w, 3), alpha (h, w) bool, glow (h, w, 4). Returns the place as (x, y, w, h) in pixels."""
        h, w = colour.shape[:2]
        if self.x + w > self.w: self.x, self.y, self.row = 0, self.y + self.row, 0
        assert self.y + h <= self.h, f'sheet full: {w}x{h} at {self.x},{self.y}'
        x, y = self.x, self.y; self.x += w; self.row = max(self.row, h)
        a = np.ones((h, w), bool) if alpha is None else alpha
        self.base[y:y + h, x:x + w, :3] = colour * a[..., None]; self.base[y:y + h, x:x + w, 3] = a * 255
        if glow is not None: self.glow[y:y + h, x:x + w] = glow
        return x, y, w, h

    def uv(self, x, y): return x / self.w, y / self.h

def shades(levels, colours, seed, rough=.35):
    """levels 0..1 to palette colours, with the uneven steps hand-made Minecraft textures have."""
    n = len(colours); j = np.random.default_rng(seed).random(levels.shape) - .5
    return colours[np.clip(np.round(levels * (n - 1) + j * rough * 2), 0, n - 1).astype(int)]

def poly_mask(w, h, pts):
    """Which pixels of a w x h picture are inside pts (in pixels), judged at each pixel's middle."""
    big = np.zeros((h * 8, w * 8), np.uint8); cv2.fillPoly(big, [np.round(np.asarray(pts, float) * 8).astype(np.int32)], 1)
    return cv2.resize(big.astype(np.float32), (w, h), interpolation=cv2.INTER_AREA) > .5

def line_mask(w, h, a, b, thick=1):
    m = np.zeros((h, w), np.uint8); cv2.line(m, tuple(int(math.floor(v)) for v in a), tuple(int(math.floor(v)) for v in b), 1, thick, cv2.LINE_8); return m > 0

def facing(verts, uvs, way):
    """The quad turned so that its front looks way. The game lights the two sides differently."""
    p = np.array([v[:3] for v in verts], float); front = np.cross(p[2] - p[0], p[3] - p[1]) @ np.asarray(way, float) >= 0
    return (verts, uvs) if front else (verts[::-1], uvs[::-1])

def limb(rig, sheet, a, b, width, depth, bone, colours, seed, glow=None, phase=0.0, twist=0.0, over=0.0):
    """A box from a to b, like one Blockbench cube turned to follow the bone."""
    a, b = np.asarray(a, float), np.asarray(b, float); d = b - a; L = np.linalg.norm(d); d /= L; a, b = a - d * over, b + d * over; L += 2 * over
    up = np.cross(d, [0, 0, 1.0]); up /= np.linalg.norm(up) + 1e-9; out = np.cross(d, up); c_, s_ = math.cos(math.radians(twist)), math.sin(math.radians(twist)); up, out = up * c_ + out * s_, out * c_ - up * s_; hw, hd = width / 2, depth / 2
    n, m, k = max(1, round(L * D)), max(1, round(width * D)), max(1, round(depth * D))
    def paint(w, h, bright, s):
        yy = np.linspace(1, 0, h)[:, None] if h > 1 else np.full((1, 1), .6)
        return shades(np.clip(np.broadcast_to(yy * .45 + bright, (h, w)), 0, 1), colours, seed + s)
    faces = [(up, out, hw, hd, m, paint(n, m, .32, 0)), (up, -out, hw, hd, m, paint(n, m, .28, 1)), (out, up, hd, hw, k, paint(n, k, .55, 2)), (out, -up, hd, hw, k, paint(n, k, .05, 3))]
    for across, normal, ha, hn, h, tex in faces:
        g = glow(n, h) if glow else None; x, y, w, hh = sheet.add(tex, None, g)
        c = [a - across * ha, b - across * ha, b + across * ha, a + across * ha]; q = [(*(p + normal * hn), bone) for p in c]
        rig.quad(*facing(q, [sheet.uv(x, y), sheet.uv(x + w, y), sheet.uv(x + w, y + hh), sheet.uv(x, y + hh)], normal), g is not None, phase)
    for end, s in ((a, 0), (b, 1)):
        x, y, w, h = sheet.add(paint(k, m, .3, 4 + s)); q = [(*(end + out * hd * i + up * hw * j), bone) for i, j in ((-1, -1), (1, -1), (1, 1), (-1, 1))]
        rig.quad(*facing(q, [sheet.uv(x, y), sheet.uv(x + w, y), sheet.uv(x + w, y + h), sheet.uv(x, y + h)], d * (1 if s else -1)))

def flat(rig, sheet, place, origin, bones, grid, z=0.0, glow=False, phase=0.0):
    """A flat painted sheet laid over the wing plane, cut into the quads of grid.

    grid: list of 4-corner lists of (x, y, z, boneA, boneB, weight); the picture's pixel (0, 0) sits at origin."""
    x0, y0, w, h = place
    for quad, ph in grid:
        rig.quad(*facing([(x, y, zz + z, a, b, t) for x, y, zz, a, b, t in quad], [sheet.uv(x0 + np.clip((x - origin[0]) * D, 0, w), y0 + np.clip((y - origin[1]) * D, 0, h)) for x, y, *_ in quad], (0, 0, 1)), glow, phase + ph)
