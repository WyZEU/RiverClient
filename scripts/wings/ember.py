"""Ember Dragon, Minecraft style."""
import numpy as np
from px import *
from parts import edge

def build(small=False):
    rig, sh = Rig(), Sheet(256, 256); S = .84
    P = lambda x, y: np.array([x * S, y * S])
    shoulder, elbow, wrist = (P(1.4, 3), P(6, -2.2), P(10.5, -6)) if small else (P(1.6, 2.2), P(12, -7.5), P(20, -14.5))
    root = rig.bone(-1, (*shoulder, 0), fold=(0, -56, 2), spread=(0, -16, 0), flap=(0, 14, 7))
    fore = rig.bone(root, (*elbow, 0), fold=(0, 24, 40), spread=(0, 2, 0), flap=(0, 8, 5), lag=.08)
    tips = [P(41, -10), P(38, 5), P(29, 14.5), P(17.5, 17.5)]; folds = [34, 20, 9, 0]
    if small: tips = [P(20.5, -3), P(17.5, 6.5), P(9.5, 10)]; folds = [30, 12, 0]
    K = len(tips)
    fing = [rig.bone(fore, (*wrist, 0), fold=(0, 0, f), flap=(0, 5 + 2 * i, 0), lag=.14 + .03 * i) for i, f in enumerate(folds)]

    ox, oy = (0.0, -7.0) if small else (0.0, -16.0); w, h = (38, 34) if small else (72, 66); to = lambda p: (np.asarray(p) - [ox, oy]) * D
    trail = P(1.6, 9.5) if small else P(2.2, 13.5); line = [shoulder, elbow, wrist, tips[0]]
    for a, b in zip(tips, [*tips[1:], trail]):
        m = (a + b) / 2; line += [a, a * .72 + m * .28 + (wrist - m) * .13, m + (wrist - m) * .2, b * .72 + m * .28 + (wrist - m) * .13, b]
    mask = poly_mask(w, h, [to(p) for p in line]); yy, xx = np.mgrid[0:h, 0:w] + .5; hub = to(wrist)
    # Colour in bands that step out from the wrist, darker beside each finger.
    r = np.hypot(xx - hub[0], yy - hub[1]) / (D * (15 if small else 32)); ang = np.arctan2(yy - hub[1], xx - hub[0])
    fa = [math.atan2(*(to(t) - hub)[::-1]) for t in [*tips, trail]]
    mid = np.zeros((h, w))
    for a, b in zip(fa, fa[1:]):
        t = (ang - a) / (b - a); inside_ = (t >= 0) & (t <= 1); mid[inside_] = 1 - np.abs(t[inside_] * 2 - 1)
    lava = pal('3a0d12', '5a1214', '821a16', 'ac2a16', 'd0461a', 'e86f22')
    lvl = np.clip(.98 - r * .95 + (mid - .5) * .26, 0, 1); col = shades(lvl, lava, 4, .3)
    glow = np.zeros((h, w, 4), np.uint8)
    # One lava crack down each panel, stepping like Minecraft redstone, with two short side branches.
    for k, (a, b) in enumerate(zip(tips, [*tips[1:], trail])):
        if small and k == 1: continue
        aim = (a + b) / 2; d = to(aim) - to(wrist); n_ = np.array([-d[1], d[0]]) / np.linalg.norm(d); pts = [to(wrist) + d * s + n_ * o for s, o in (((.24, 0), (.42, 1.2), (.56, -1), (.72, 1), (.84, 0)) if small else ((.22, 0), (.36, 1.7), (.47, -1.4), (.6, 1.9), (.7, -.6)))]
        for i, (p, q) in enumerate(zip(pts, pts[1:])):
            m = line_mask(w, h, p, q) & mask; c = ('ffd15a', 'ffb43c', 'f58c28', 'e8701e')[i]; col[m] = rgb(c); glow[m] = (*rgb(c), 235 - 20 * i)
        for i, sg in ((1, 1), (3, 1)):
            m = line_mask(w, h, pts[i], pts[i] + n_ * sg * (2.4 if small else 4.6 if i == 1 else 5.2) + d * .07) & mask; col[m] = rgb('f07a20'); glow[m] = (*rgb('f07a20'), 200)
    rim = mask & ~(np.pad(mask, 1)[2:, 1:-1] & np.pad(mask, 1)[1:-1, 2:] & np.pad(mask, 1)[1:-1, :-2]) & (yy > hub[1] + (7 if small else 14)); rim &= edge(mask, False) | (xx > to(trail)[0] + (6 if small else 10)); col[rim] = rgb('f28a26'); glow[rim] = (*rgb('f28a26'), 190)
    glow[~mask] = 0; place = sh.add(col, mask, glow); O = (ox, oy); grid = []; N = 4; M = 1 if small else 2
    def web(a, b, ba, bb, sag, ph, start=wrist, startb=None):
        for i in range(N):
            for j in range(M):
                q = []
                for ii, jj in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                    u, v = ii / N, jj / M; pa = wrist * (1 - u) + a * 1.04 * u; pb = start * (1 - u) + b * 1.04 * u if startb is None else startb(u); p = pa * (1 - v) + pb * v
                    q.append((*p, .1 + (0 if small else sag) * math.sin(math.pi * v) * u, ba, bb, v))
                grid.append((q, ph))
    for k in range(K - 1): web(tips[k], tips[k + 1], fing[k], fing[k + 1], 1.5, .05 * k)
    # The inner panel runs from the last finger to the arm; its near edge is pinned to the arm bones.
    arm = [wrist, elbow, shoulder + [.3, .4], (shoulder + trail) / 2, trail * 1.03]; ab = [fore, fore, root, root, root]
    for i in range(N):
        a0, a1 = (wrist * (1 - u) + tips[-1] * 1.04 * u for u in (i / N, (i + 1) / N)); c0, c1 = (a0 + arm[i]) / 2, (a1 + arm[i + 1]) / 2
        grid.append(([(*a0, .1, fing[-1], fing[-1], 0), (*a1, .1, fing[-1], fing[-1], 0), (*c1, .8 * (not small), fing[-1], ab[i + 1], .5), (*c0, .8 * (not small), fing[-1], ab[i], .5)], .15))
        grid.append(([(*c0, .8 * (not small), fing[-1], ab[i], .5), (*c1, .8 * (not small), fing[-1], ab[i + 1], .5), (*arm[i + 1], .1, ab[i + 1], ab[i + 1], 0), (*arm[i], .1, ab[i], ab[i], 0)], .15))
    flat(rig, sh, place, O, None, grid, 0, True)

    char = pal('1c1114', '2b191a', '3f2422', '58332c', '754638'); horn = pal('6b5140', '94765a', 'bfa07a', 'e6d0a4'); z3 = lambda p, z=0: np.array([p[0], p[1], z])
    def ember(n, m):
        g = np.zeros((m, n, 4), np.uint8); r_ = np.random.default_rng(n * 7 + m); 
        for _ in range(max(1, n // 7)): g[r_.integers(0, m), r_.integers(0, n)] = (*rgb('ff9a30'), 230)
        return g
    q = .6 if small else 1
    limb(rig, sh, z3(shoulder), z3(elbow), 3.0 * q, 2.6 * q, root, char, 1, ember, .1, over=.6 * q)
    limb(rig, sh, z3(elbow), z3(wrist), 2.2 * q, 2.0 * q, fore, char, 2, ember, .15, over=.5)
    limb(rig, sh, z3(wrist) - np.array([1.1, 1.0, 0]) * q, z3(wrist) + np.array([1.1, 1.0, 0]) * q, 2.8 * q, 2.6 * q, fore, char, 3)
    for k, t in enumerate(tips):
        m = wrist * .5 + t * .5; limb(rig, sh, z3(wrist), z3(m), 1.25 * max(q, .75), 1.25 * max(q, .75), fing[k], char, 10 + k); limb(rig, sh, z3(m), z3(t), .8, .8, fing[k], char, 20 + k)
    # Claws and spikes: two boxes each, the second thinner and turned.
    def claw(p, d1, d2, s, bone, seed):
        p = np.asarray(p, float); a = p + d1; limb(rig, sh, p, a, s, s, bone, horn[:3], seed, over=.15); limb(rig, sh, a, a + d2, s * .55, s * .55, bone, horn[1:], seed + 1, over=.1)
    W, E = z3(wrist), z3(elbow)
    if small: claw(W + [.1, -.5, 0], [.2, -1.4, -.1], [.9, -1.1, -.1], 1.0, fore, 30); claw(E + [0, -.4, 0], [-.3, -.9, .1], [.2, -.8, .1], .8, fore, 34); return rig, sh
    claw(W + [.2, -1, 0], [.3, -2.6, -.3], [1.6, -1.9, -.4], 1.4, fore, 30); claw(W + [-1.4, -.4, 0], [-1.1, -1.8, -.3], [.1, -1.7, -.3], 1.0, fore, 34)
    claw(E + [0, -.8, 0], [-.7, -2.0, .3], [.4, -1.9, .3], 1.2, fore, 38); claw((z3(shoulder) + E) / 2 + [-.4, -1.0, 0], [-.6, -1.5, .3], [.3, -1.4, .3], 1.0, root, 42)
    return rig.shrink(.9), sh
