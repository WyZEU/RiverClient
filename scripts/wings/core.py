"""Shared tools for River's wings: a small skeleton, texture painting, and a preview.

Units are model pixels in body space: x out from the spine, y down from the neck, z behind the
back. Only one wing is built; the game mirrors it.
"""
import math
import cv2
import numpy as np

# ------------------------------------------------------------------ skeleton

class Rig:
    def __init__(self):
        self.bones, self.faces = [], []

    def bone(self, parent, pivot, fold=(0, 0, 0), spread=(0, 0, 0), flap=(0, 0, 0), lag=0.0, bob=(0, 0, 0), upright=False):
        """Angles are degrees about x, y and z, added to the flat design."""
        self.bones.append((parent, tuple(pivot), tuple(fold), tuple(spread), tuple(flap), lag, tuple(bob), upright))
        return len(self.bones) - 1

    def quad(self, verts, uvs, glow=False, phase=0.0):
        """verts: 4 of (x, y, z, bone) or (x, y, z, boneA, boneB, weightOfB). glow: False, True, or (frames, step) for fire."""
        self.faces.append(([v if len(v) == 6 else (*v, v[3], 0.0) for v in verts], uvs, glow, phase))

    def shrink(self, k, about=(0, 3, 0)):
        f = lambda p: tuple(o + (v - o) * k for v, o in zip(p, about))
        self.bones = [(b[0], f(b[1]), *b[2:6], tuple(v * k for v in b[6]), *b[7:]) for b in self.bones]
        self.faces = [([(*f(v[:3]), *v[3:]) for v in vs], *rest) for vs, *rest in self.faces]; return self

    def matrices(self, t, spread, amp=None, push=0.0, lean=0.0):
        """t is 0..1 through one beat; spread is 0 folded to 1 open."""
        out = []
        amount = 0.3 + 0.7 * spread if amp is None else amp
        for parent, pivot, fold, open_, flap, lag, bob, upright in self.bones:
            a_ = 2 * math.pi * (t - lag); s = math.sin(a_ + .4 * math.sin(a_)) + push / max(amount, .05)  # down faster than up
            ax, ay, az = (math.radians(f + (o - f) * spread + a * s * amount) for f, o, a in zip(fold, open_, flap))
            if upright: ax += lean
            cx, sx, cy, sy, cz, sz = math.cos(ax), math.sin(ax), math.cos(ay), math.sin(ay), math.cos(az), math.sin(az)
            rx = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]]); ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]); rz = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
            m = np.eye(4); m[:3, :3] = rz @ ry @ rx
            p = np.array(pivot, float); m[:3, 3] = p + np.array(bob) * math.sin(a_) - m[:3, :3] @ p
            if upright and parent >= 0:  # follows its parent's place but keeps standing straight, like a flame
                lift = np.eye(4); lift[:3, 3] = (out[parent] @ np.append(p, 1))[:3] - p; out.append(lift @ m)
            else: out.append(m if parent < 0 else out[parent] @ m)
        return out

    def pose(self, t, spread, amp=None, push=0.0, lean=0.0):
        m = self.matrices(t, spread, amp, push, lean)
        pts = np.zeros((len(self.faces), 4, 3))
        for i, (verts, *_rest) in enumerate(self.faces):
            for j, (x, y, z, a, b, w) in enumerate(verts):
                v = np.array([x, y, z, 1.0]); p = (m[a] @ v)[:3]
                pts[i, j] = p if w == 0 else p * (1 - w) + (m[b] @ v)[:3] * w
        return pts

def bezier(points, n):
    """n + 1 points along a quadratic or cubic curve."""
    t = np.linspace(0, 1, n + 1)[:, None]; p = np.asarray(points, float)
    if len(p) == 3: return (1 - t) ** 2 * p[0] + 2 * (1 - t) * t * p[1] + t ** 2 * p[2]
    return (1 - t) ** 3 * p[0] + 3 * (1 - t) ** 2 * t * p[1] + 3 * (1 - t) * t ** 2 * p[2] + t ** 3 * p[3]

def noise(h, w, cell, seed, octaves=5, gain=0.5, stretch=(1.0, 1.0)):
    """Smooth fractal noise, 0..1. cell is the size of the largest blobs in pixels."""
    rng = np.random.default_rng(seed); out = np.zeros((h, w), np.float32); amp, total = 1.0, 0.0
    for _ in range(octaves):
        gh, gw = max(2, int(h / (cell * stretch[1])) + 3), max(2, int(w / (cell * stretch[0])) + 3)
        g = cv2.resize(rng.random((gh, gw), np.float32), (int(gw * cell * stretch[0]) + 1, int(gh * cell * stretch[1]) + 1), interpolation=cv2.INTER_CUBIC)
        out += amp * g[:h, :w] if g.shape[0] >= h and g.shape[1] >= w else amp * cv2.resize(g, (w, h))
        total += amp; amp *= gain; cell = max(1.5, cell / 2)
    return np.clip(out / total, 0, 1)
