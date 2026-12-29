"""Draws a wearer with wings the way the game lights them. Offscreen, through the graphics card."""
import math
import cv2
import moderngl
import numpy as np
from PIL import Image

ctx = moderngl.create_standalone_context()
prog = ctx.program(vertex_shader='''#version 330
in vec3 p; in vec3 n; in vec2 uv; in float a; uniform mat4 mvp; out vec3 vn; out vec2 vuv; out float va; void main(){ gl_Position=mvp*vec4(p,1); vn=n; vuv=uv; va=a; }''',
fragment_shader='''#version 330
in vec3 vn; in vec2 vuv; in float va; uniform sampler2D tex; uniform float light; uniform int glow; out vec4 o;
void main(){ vec4 c=texture(tex,vuv); if(glow==1){ if(c.a*va<0.01) discard; o=vec4(c.rgb,c.a*va); return; } if(c.a<0.1) discard;
 if(va>1.5){ o=vec4(c.rgb,1); return; }
 vec3 n=normalize(vn); float d=min(1.0,(max(0.0,dot(n,normalize(vec3(0.2,1.0,-0.7))))+max(0.0,dot(n,normalize(vec3(-0.2,1.0,0.7)))))*0.6+0.4); o=vec4(c.rgb*d*light,1); }''')

def box(x, y, z, w, h, d, u, v, grow=0.0, tw=64):
    """A skin box: its top left near corner in body space, and its net's place in the skin."""
    x0, y0, z0, x1, y1, z1 = x - grow, y - grow, z - grow, x + w + grow, y + h + grow, z + d + grow
    f = [([(x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0)], (u + d, v + d, w, h), (0, 0, -1)),
         ([(x1, y0, z1), (x0, y0, z1), (x0, y1, z1), (x1, y1, z1)], (u + d + w + d, v + d, w, h), (0, 0, 1)),
         ([(x0, y0, z1), (x0, y0, z0), (x0, y1, z0), (x0, y1, z1)], (u, v + d, d, h), (-1, 0, 0)),
         ([(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)], (u + d + w, v + d, d, h), (1, 0, 0)),
         ([(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)], (u + d, v, w, d), (0, -1, 0)),
         ([(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], (u + d + w, v, w, d), (0, 1, 0))]
    out = []
    for pts, (a, b, c, e), n in f:
        for i, p in enumerate(pts):
            out.append((*p, *n, (a + (c if i in (1, 2) else 0)) / tw, (b + (e if i in (2, 3) else 0)) / tw, 1.0))
    return out

def body():
    o = []
    for g, off in ((0, 0), (0.25, 1)):
        o += box(-4, -8, -4, 8, 8, 8, 32 if off else 0, 0, 0.5 * off)
        o += box(-4, 0, -2, 8, 12, 4, 16, 32 if off else 16, g)
        o += box(-7, 0, -2, 3, 12, 4, 40, 32 if off else 16, g) + box(4, 0, -2, 3, 12, 4, 48 if off else 32, 48, g)
        o += box(-4, 12, -2, 4, 12, 4, 0, 32 if off else 16, g) + box(0, 12, -2, 4, 12, 4, 0 if off else 16, 48, g)
    return np.array(o, 'f4')

BACK = 2.6  # the wings start this far behind the middle of the body
IDX = (np.arange(4000)[:, None] * 4 + np.array([0, 1, 2, 0, 2, 3])).astype('i4').ravel()

def wing_verts(rig, t, spread, pulse_t, viewer):
    pts = rig.pose(t, spread, getattr(rig, 'amp', None), getattr(rig, 'push', 0.0), getattr(rig, 'lean', 0.0)); pts[..., 2] += BACK; rows, glows = [], []
    for side in (1, -1):
        p = pts.copy(); p[..., 0] *= side
        a = p[:, 2] - p[:, 0]; b = p[:, 3] - p[:, 1]; n = np.cross(a, b); n /= np.linalg.norm(n, axis=1, keepdims=True) + 1e-9
        n[(n @ viewer) < 0] *= -1
        for i, (_, uv, glow, phase) in enumerate(rig.faces):
            k = 0.62 + 0.38 * math.sin(2 * math.pi * (pulse_t - phase))
            fire = isinstance(glow, tuple); down = (int(getattr(rig, 'frame', 0) + phase * glow[0]) % glow[0]) * glow[1] if fire else 0
            for j in range(4):
                r = (*p[i, j], *n[i], uv[j][0], uv[j][1] + down); rows.append((*r, 2.0 if fire else k))
                if glow: glows.append((*r, 1.0 if fire else k))
    return np.array(rows, 'f4'), np.array(glows, 'f4') if glows else None

def render(rig, base, glow, skin, yaw=25, pitch=12, t=0.0, spread=1.0, size=(640, 640), light=1.0, bg=(34, 37, 44), zoom=1.0, pulse=0.1, ss=2, body_too=True):
    w, h = size[0] * ss, size[1] * ss
    colour, deep = ctx.texture((w, h), 4), ctx.depth_renderbuffer((w, h)); fbo = ctx.framebuffer([colour], deep); fbo.use(); ctx.clear(bg[0] / 255, bg[1] / 255, bg[2] / 255, 1); ctx.enable(moderngl.DEPTH_TEST); ctx.disable(moderngl.CULL_FACE); ctx.depth_func = '<='
    cy, sy, cp, sp = math.cos(math.radians(yaw)), math.sin(math.radians(yaw)), math.cos(math.radians(pitch)), math.sin(math.radians(pitch))
    # Body space to a view from behind: turn, tilt, then a long lens.
    to = np.diag([1.0, -1.0, 1.0]); ry = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]); rx = np.array([[1, 0, 0], [0, cp, -sp], [0, sp, cp]])
    r = rx @ ry @ to; m = np.eye(4); m[:3, :3] = r; m[:3, 3] = r @ np.array([0, -6.0, 0]); 
    dist, s = 130.0, 2.0 * zoom / 58.0 * 130.0
    v = np.eye(4); v[2, 3] = -dist
    n_, f_ = 40.0, 260.0; asp = w / h
    pr = np.array([[s / asp, 0, 0, 0], [0, s, 0, 0], [0, 0, -(f_ + n_) / (f_ - n_), -2 * f_ * n_ / (f_ - n_)], [0, 0, -1, 0]])
    prog['mvp'].write((pr @ v @ m).T.astype('f4').tobytes()); viewer = r.T @ np.array([0, 0, 1.0])
    flip = np.array([1, -1, 1])
    def draw(verts, img, glowing):
        verts = verts.copy(); verts[:, 3:6] *= flip
        tex = ctx.texture((img.shape[1], img.shape[0]), 4, np.ascontiguousarray(img).tobytes()); tex.filter = (moderngl.NEAREST, moderngl.NEAREST); tex.use(0)
        prog['glow'].value = int(glowing); prog['light'].value = light
        if glowing: ctx.enable(moderngl.BLEND); ctx.blend_func = moderngl.SRC_ALPHA, moderngl.ONE_MINUS_SRC_ALPHA
        else: ctx.disable(moderngl.BLEND)
        vb = ctx.buffer(verts.tobytes()); ib = ctx.buffer(IDX[:len(verts) // 4 * 6].tobytes())
        va = ctx.vertex_array(prog, [(vb, '3f 3f 2f 1f', 'p', 'n', 'uv', 'a')], ib); va.render()
        for thing in (va, vb, ib, tex): thing.release()
    if body_too: draw(body(), skin, False)
    solid, shine = wing_verts(rig, t, spread, pulse, viewer)
    draw(solid, base, False)
    if shine is not None: draw(shine, glow, True)
    im = np.frombuffer(fbo.read(components=3), np.uint8).reshape(h, w, 3)[::-1]; fbo.release(); colour.release(); deep.release()
    return cv2.resize(im, size, interpolation=cv2.INTER_AREA)
