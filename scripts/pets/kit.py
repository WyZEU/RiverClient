"""The kit River's pets are made with: boxes on bones, painted pixel by pixel, and clips of movement.

Units are texture pixels, one per model pixel like vanilla mobs. y is up from the ground, the pet
looks towards -z and its right side is +x. Angles are degrees; positive x lifts the nose."""
import math

import numpy as np

CLIPS = ["idle", "walk", "run", "sit", "swim", "float", "air", "trick", "happy", "dive"]
TAU = 2 * math.pi


# ------------------------------------------------------------------ painting

def rgb(h): return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
def pal(*hexes): return np.array([rgb(h) for h in hexes], np.uint8)


def fur(w, h, colours, seed, top=.75, bottom=.25, rough=.5, left=0.0, right=0.0):
    """Uneven tones from a small palette (dark to light), lighter on top, like a vanilla mob."""
    n = len(colours); rng = np.random.default_rng(seed)
    y = np.linspace(0, 1, h)[:, None] if h > 1 else np.full((1, 1), .5)
    x = np.linspace(0, 1, w)[None, :] if w > 1 else np.full((1, 1), .5)
    level = top + (bottom - top) * y + left * (1 - x) + right * x
    grain = rng.random((h, w)) - .5
    # Pixels often come in pairs, which reads as hair instead of noise.
    grain[1:] = np.where(rng.random((h - 1, w)) < .45, grain[:-1], grain[1:]) if h > 1 else grain[1:]
    c = colours[np.clip(np.round((level + grain * rough) * (n - 1)), 0, n - 1).astype(int)]
    return np.dstack([c, np.full((h, w), 255, np.uint8)])


def flat(w, h, colour): return np.dstack([np.full((h, w), v, np.uint8) for v in (*rgb(colour), 255)])


def art(picture, colours, over=None, at=(0, 0)):
    """Letters to pixels. '.' keeps what is under it, '_' cuts a hole."""
    rows = [r.strip() for r in picture.strip().splitlines()]
    h, w = len(rows), max(map(len, rows))
    out = np.zeros((h, w, 4), np.uint8) if over is None else over.copy()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            px, py = x + at[0], y + at[1]
            if ch == '.' or not (0 <= py < out.shape[0] and 0 <= px < out.shape[1]): continue
            out[py, px] = (0, 0, 0, 0) if ch == '_' else (*rgb(colours[ch]), 255)
    return out


# ------------------------------------------------------------------ the model

class Pet:
    def __init__(self, scale, flies=False, size=128):
        self.scale, self.flies, self.size = scale, flies, size
        self.bones, self.names, self.faces = [], {}, []
        self.base = np.zeros((size, size, 4), np.uint8); self.glow = np.zeros((size, size, 4), np.uint8)
        self.x = self.y = self.row = 0; self.places = {}; self.clips = {}; self.boxes, self.joins = [], set()

    def bone(self, name, parent, pivot, rest=(0, 0, 0), look=0.0, drag=0.0, lag=0.0):
        """look: how much of the head's turn this bone does. drag: how far it trails behind a turn, lag seconds late."""
        self.names[name] = len(self.bones)
        self.bones.append((self.names[parent] if parent else -1, tuple(map(float, pivot)), tuple(map(float, rest)), look, drag, lag)); return name

    def paint(self, image, glow=None):
        """Puts a picture on the sheet; the same picture is only stored once."""
        key = (image.shape, image.tobytes(), None if glow is None else glow.tobytes())
        if key in self.places: return self.places[key]
        h, w = image.shape[:2]
        if self.x + w > self.size: self.x, self.y, self.row = 0, self.y + self.row, 0
        assert self.y + h <= self.size, "the sheet is full"
        x, y = self.x, self.y; self.x += w; self.row = max(self.row, h)
        self.base[y:y + h, x:x + w] = image
        if glow is not None: self.glow[y:y + h, x:x + w] = glow
        self.places[key] = (x, y, w, h); return x, y, w, h

    def quad(self, bone, corners, image, glow=None):
        """corners: top left, top right, bottom right, bottom left, as seen from the front of the picture.
        bone can be four bones, one for each corner, so a fin bends without tearing."""
        x, y, w, h = self.paint(image, glow)
        uv = [(x, y), (x + w, y), (x + w, y + h), (x, y + h)]
        bones = [self.names[b] for b in ([bone] * 4 if isinstance(bone, str) else bone)]
        self.faces.append((bones[::-1], glow is not None, [tuple(map(float, c)) for c in corners][::-1], uv[::-1]))

    def box(self, bone, at, size, paint, grow=0.0, glow=None):
        """A cube. paint is {face: picture} or a function (face, w, h) -> picture. Faces are front, back, side, top,
        bottom, and left or right where the two sides differ. Side pictures have the pet's front on their left."""
        first = len(self.faces); (x0, y0, z0), (w, h, d) = at, size; x1, y1, z1 = x0 + w, y0 + h, z0 + d
        x0, y0, z0, x1, y1, z1 = x0 - grow, y0 - grow, z0 - grow, x1 + grow, y1 + grow, z1 + grow
        px = lambda v: max(1, round(v))
        dims = dict(front=(px(w), px(h)), back=(px(w), px(h)), left=(px(d), px(h)), right=(px(d), px(h)), top=(px(w), px(d)), bottom=(px(w), px(d)))
        get = lambda src, f: None if src is None else (src(f if f not in ('left', 'right') else 'side', *dims[f]) if callable(src) else src.get(f, src.get('side') if f in ('left', 'right') else None))
        put = {
            'front': [(x1, y1, z0), (x0, y1, z0), (x0, y0, z0), (x1, y0, z0)],
            'back': [(x0, y1, z1), (x1, y1, z1), (x1, y0, z1), (x0, y0, z1)],
            'left': [(x0, y1, z0), (x0, y1, z1), (x0, y0, z1), (x0, y0, z0)],
            'right': [(x1, y1, z0), (x1, y1, z1), (x1, y0, z1), (x1, y0, z0)],
            'top': [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)],
            'bottom': [(x1, y0, z0), (x0, y0, z0), (x0, y0, z1), (x1, y0, z1)]}
        for face, corners in put.items():
            image = get(paint, face)
            if image is None: continue
            shine = get(glow, face)
            if face == 'right':  # its picture is painted front-left, so it is mirrored and wound the other way
                X, Y, W, H = self.paint(image, shine)
                self.faces.append(([self.names[bone]] * 4, shine is not None, [tuple(map(float, c)) for c in corners], [(X, Y), (X + W, Y), (X + W, Y + H), (X, Y + H)]))
            else: self.quad(bone, corners, image, shine)
        self.boxes.append((bone, at, size, self.faces[first:]))

    def join(self, a, b, side, into=2.0):
        """Closes the joint at this end of box a, which reaches into box b: a sleeve that is fixed to a at one end
        and to b at the other. It is hidden at rest and stretches when the joint bends, so nothing opens."""
        biggest = lambda bone: max((x for x in self.boxes if x[0] == bone), key=lambda x: np.prod(x[2]))
        (_, at, size, faces), (_, bt, bs, around) = biggest(a), biggest(b); axis, end = {'left': (0, 0), 'right': (0, 1), 'bottom': (1, 0), 'top': (1, 1), 'front': (2, 0), 'back': (2, 1)}[side]
        lo, hi = np.array(bt) + .1, np.array(bt) + bs - .1; way = 1 if end else -1; plane = at[axis] + size[axis] * end
        for _, shine, points, uv in faces:
            near = [i for i in range(4) if abs(points[i][axis] - plane) < .2]
            if len(near) != 2: continue
            corners, bones, uvs = list(points), [self.names[a]] * 4, list(uv)
            for i in set(range(4)) - set(near):
                j = next(n for n in near if abs(n - i) in (1, 3)); p = np.array(points[j]); p[axis] += way * into; part = min(1, into / size[axis])
                corners[i] = tuple(np.clip(p, lo, hi)); bones[i] = self.names[b]; uvs[i] = tuple(uv[j][k] + (uv[i][k] - uv[j][k]) * part for k in (0, 1))
            self.faces.append((bones[::-1], shine, corners[::-1], uvs[::-1]))
        self.joins.add((a, b, side)); self.wrap(around, axis, bt[axis] + bs[axis] * (1 - end))

    def wrap(self, faces, axis, plane):
        """Carries the colours of a box over the edge of this end, so its rim does not cut a line through the pattern."""
        flat = lambda f: all(abs(p[axis] - plane) < .2 for p in f[2]); cap = next((f for f in faces if flat(f)), None)
        if cap is None or cap[1]: return
        def spread(f):  # where the picture starts, and its two directions in space and on the sheet
            p, uv = np.array(f[2]), np.array(f[3], float); return p[0], p[1] - p[0], p[3] - p[0], uv[0], uv[1] - uv[0], uv[3] - uv[0]
        def colour(f, point):
            o, u, v, t, tu, tv = spread(f); d = point - o; k = [np.clip(d @ e / (e @ e), .001, .999) for e in (u, v)]; x, y = np.floor(t + tu * k[0] + tv * k[1]).astype(int); return self.base[y, x]
        uv = np.array(cap[3]); x0, y0 = uv.min(0); w, h = uv.max(0) - (x0, y0); image = self.base[y0:y0 + h, x0:x0 + w].copy(); o, u, v, t, tu, tv = spread(cap)
        sides = [f for f in faces if not flat(f) and sum(abs(p[axis] - plane) < .2 for p in f[2]) == 2]
        for y in range(h):
            for x in range(w):
                if 0 < x < w - 1 and 0 < y < h - 1: continue
                d = np.array((x0 + x + .5, y0 + y + .5)) - t; point = o + u * (d @ tu / (tu @ tu)) + v * (d @ tv / (tv @ tv))
                def away(f): n = np.cross(*spread(f)[1:3]); return abs((point - np.array(f[2][0])) @ n / np.linalg.norm(n))
                image[y, x] = colour(min(sides, key=away), point)
        X, Y, _, _ = self.paint(image); cap[3][:] = [(X + a - x0, Y + b - y0) for a, b in cap[3]]

    # -------------------------------------------------------------- moving

    def clip(self, name, seconds, loop=True, stride=0.0):
        """Decorator for a function (pose, t) with t from 0 to 1. stride: pixels walked in one loop."""
        def add(f): self.clips[name] = (f, seconds, loop, stride); return f
        return add

    def sample(self, name, t):
        p = Pose(self); self.clips[name][0](p, t); return p.v

    def matrices(self, v, look=(0, 0), trail=None):
        """v: bones x 9 of turn, move and scale."""
        out = []
        for i, (parent, pivot, rest, share, drag, lag) in enumerate(self.bones):
            turn = [rest[k] + v[i, k] for k in range(3)]
            turn[1] += look[0] * share; turn[0] += look[1] * share
            if trail and drag: turn[1] += trail[0](lag) * drag; turn[0] += trail[1](lag) * drag
            m = np.eye(4); m[:3, :3] = euler(*turn) * (1 + v[i, 6:9])[None, :]
            p = np.array(pivot); m[:3, 3] = p + v[i, 3:6] - m[:3, :3] @ p
            out.append(m if parent < 0 else out[parent] @ m)
        return out

    def points(self, v, **k):
        m = self.matrices(v, **k); c = np.array([[(*p, 1) for p in f[2]] for f in self.faces])
        return np.einsum('nkij,nkj->nki', np.array([[m[b] for b in f[0]] for f in self.faces]), c)[..., :3]


class Pose:
    def __init__(self, pet): self.pet, self.v = pet, np.zeros((len(pet.bones), 9))
    def turn(self, bone, x=0, y=0, z=0): self.v[self.pet.names[bone], 0:3] += (x, y, z); return self
    def move(self, bone, x=0, y=0, z=0): self.v[self.pet.names[bone], 3:6] += (x, y, z); return self
    def size(self, bone, x=0, y=None, z=None):
        """Added to 1: size(b, -1) hides it, size(b, .1, -.1, .1) squashes it."""
        self.v[self.pet.names[bone], 6:9] += (x, x if y is None else y, x if z is None else z); return self

    def lids(self, shut):
        """The eyelids come down from the top of the eye: 0 is open, 1 is shut. Their bone sits on their upper edge."""
        self.v[self.pet.names['lids'], 6:9] = (0, shut - 1, 0); return self


def euler(x, y, z):
    cx, sx, cy, sy, cz, sz = (f(math.radians(a)) for a in (x, y, z) for f in (math.cos, math.sin))
    return np.array([[cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx], [sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx], [-sy, cy * sx, cy * cx]])


# ------------------------------------------------------------------ timing

def wave(t, phase=0.0, times=1): return math.sin(TAU * (t * times - phase))

def ease(kind, u):
    if kind == 'in': return u * u
    if kind == 'out': return 1 - (1 - u) ** 2
    if kind == 'back': s = 1.9; u -= 1; return 1 + (s + 1) * u ** 3 + s * u ** 2
    if kind == 'line': return u
    if kind == 'bounce':
        for a, b, c in ((1 / 2.75, 0, 0), (2 / 2.75, 1.5 / 2.75, .75), (2.5 / 2.75, 2.25 / 2.75, .9375), (9, 2.625 / 2.75, .984375)):
            if u < a or a == 9: return 7.5625 * (u - b) ** 2 + c
    return u * u * (3 - 2 * u)

def key(t, *frames):
    """Keyframes: (time, value, easing into it). Holds the ends."""
    if t <= frames[0][0]: return frames[0][1]
    for a, b in zip(frames, frames[1:]):
        if t <= b[0]: return a[1] + (b[1] - a[1]) * ease(b[2] if len(b) > 2 else 'smooth', (t - a[0]) / max(b[0] - a[0], 1e-9))
    return frames[-1][1]

def bump(t, start, end, rise=.3):
    """0 to 1 and back to 0 between start and end, with soft shoulders."""
    if t <= start or t >= end: return 0.0
    u = (t - start) / (end - start); return ease('smooth', min(1, u / rise, (1 - u) / rise))
