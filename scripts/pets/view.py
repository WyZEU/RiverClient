"""Draws a pet the way the game lights it, next to a player for size. Offscreen."""
import math
import sys
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "wings"))
from preview import ctx, prog, body, IDX  # noqa: E402
import moderngl  # noqa: E402

GRASS = np.array([[[112, 160, 74], [104, 150, 68]], [[104, 150, 68], [116, 166, 78]]], np.uint8)


def mesh(pet, v, viewer, **k):
    pts = pet.points(v, **k) * pet.scale; n = np.cross(pts[:, 2] - pts[:, 0], pts[:, 3] - pts[:, 1]); n /= np.linalg.norm(n, axis=1, keepdims=True) + 1e-9
    n[(n @ viewer) < 0] *= -1
    rows, shine = [], []
    for i, (_, glow, _, uv) in enumerate(pet.faces):
        r = [(*pts[i, j], *n[i], uv[j][0] / pet.size, uv[j][1] / pet.size, 1.0) for j in range(4)]; rows += r
        if glow: shine += r
    return np.array(rows, 'f4'), np.array(shine, 'f4') if shine else None


def render(pet, v, yaw=30, pitch=14, size=(480, 480), zoom=1.0, centre=(0, 5, 0), bg=(140, 186, 236), light=1.0, ground=True, skin=None, at=(0, 0, 0), beside=(18, 0, 6), ss=2, **k):
    w, h = size[0] * ss, size[1] * ss
    colour, deep = ctx.texture((w, h), 4), ctx.depth_renderbuffer((w, h)); fbo = ctx.framebuffer([colour], deep); fbo.use(); ctx.clear(*(c / 255 for c in bg), 1); ctx.enable(moderngl.DEPTH_TEST); ctx.disable(moderngl.CULL_FACE); ctx.depth_func = '<='
    a, b = math.radians(180 - yaw), math.radians(pitch); cy, sy, cp, sp = math.cos(a), math.sin(a), math.cos(b), math.sin(b)
    r = np.array([[1, 0, 0], [0, cp, -sp], [0, sp, cp]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
    m = np.eye(4); m[:3, :3] = r; m[:3, 3] = r @ -np.array(centre, float)
    dist, s = 130.0, 2.0 * zoom / 24.0 * 130.0 / 2; e = np.eye(4); e[2, 3] = -dist; n_, f_ = 20.0, 400.0
    pr = np.array([[s * h / w, 0, 0, 0], [0, s, 0, 0], [0, 0, -(f_ + n_) / (f_ - n_), -2 * f_ * n_ / (f_ - n_)], [0, 0, -1, 0]])
    prog['mvp'].write((pr @ e @ m).T.astype('f4').tobytes()); viewer = r.T @ np.array([0, 0, 1.0])
    def draw(verts, img, glowing=False):
        tex = ctx.texture((img.shape[1], img.shape[0]), 4, np.ascontiguousarray(img).tobytes()); tex.filter = (moderngl.NEAREST, moderngl.NEAREST); tex.use(0)
        prog['glow'].value = int(glowing); prog['light'].value = light
        if glowing: ctx.enable(moderngl.BLEND); ctx.blend_func = moderngl.SRC_ALPHA, moderngl.ONE_MINUS_SRC_ALPHA
        else: ctx.disable(moderngl.BLEND)
        vb = ctx.buffer(verts.tobytes()); ib = ctx.buffer(IDX[:len(verts) // 4 * 6].tobytes()); va = ctx.vertex_array(prog, [(vb, '3f 3f 2f 1f', 'p', 'n', 'uv', 'a')], ib); va.render()
        for thing in (va, vb, ib, tex): thing.release()
    if ground:
        g = np.random.default_rng(3).choice(4, (96, 96), p=[.4, .3, .2, .1]); c = np.array([[104, 150, 68], [112, 160, 74], [97, 141, 63], [120, 170, 82]], np.uint8)[g]
        tile = np.dstack([c, np.full((96, 96), 255, np.uint8)])
        draw(np.array([(x, 0, z, 0, 1, 0, (x + 48) / 96, (z + 48) / 96, 1) for x, z in ((-48, -48), (48, -48), (48, 48), (-48, 48))], 'f4'), tile)
    if skin is not None:
        b_ = body().copy(); b_[:, 1] = 24 - b_[:, 1]; b_[:, 0] *= -1; b_[:, 4] *= -1; b_[:, 3] *= -1; b_[:, :3] += np.array(beside, 'f4'); draw(b_, skin)
    verts, shine = mesh(pet, v, viewer, **k); verts[:, :3] += np.array(at, 'f4'); draw(verts, pet.base)
    if shine is not None: shine[:, :3] += np.array(at, 'f4'); draw(shine, pet.glow, True)
    im = np.frombuffer(fbo.read(components=3), np.uint8).reshape(h, w, 3)[::-1]; fbo.release(); colour.release(); deep.release()
    return cv2.resize(im, size, interpolation=cv2.INTER_AREA)
