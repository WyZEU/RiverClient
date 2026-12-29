"""Vampire Lord: a black cloak of a wing, blood red inside, hanging to the ankles."""
from parts import *

def build(small=False):
    rig, sh = Rig(), Sheet(256, 256); S, E, Wr = np.array([1.4, 1.6]), np.array([10, -4.5]), np.array([19.5, -7.5])
    tips = [np.array(p, float) for p in ((34, 1.5), (29, 15.5), (20, 21), (10.5, 20.5))]; trail = np.array([1.6, 17.0])
    if small: S, E, Wr = np.array([1.2, 2.4]), np.array([5.2, -.6]), np.array([9.6, -2.2]); tips = [np.array(p, float) for p in ((17.4, 1.6), (13.6, 8.4), (7.6, 9.6))]; trail = np.array([1.3, 8.6])
    K = len(tips); big = not small
    root = rig.bone(-1, (*S, 0), fold=(0, -66, 10), spread=(0, -10, 0), flap=(0, 12, 6)); fore = rig.bone(root, (*E, 0), fold=(0, 34, 30), flap=(0, 9, 4), lag=.09)
    fing = [rig.bone(fore, (*Wr, 0), fold=(0, 0, f), flap=(0, 5 + 3 * i, 1.5), lag=.16 + .04 * i) for i, f in enumerate((40, 22, 9, 0) if big else (36, 14, 0))]
    low = [rig.bone(fing[i], (*(Wr * .45 + tips[i] * .55), 0), fold=(0, 0, 4), flap=(0, 9, 1), lag=.3 + .04 * i) for i in range(K)]
    w = Web(0, -9, 36, 32) if big else Web(0, -4, 19, 15); hub = w.to(Wr); mask = w.mask([S, E, Wr, *scallop([*tips, trail], Wr, .26)])
    night = pal('1b1424', '281b33', '372342', '4a2445', '6d1d33', '9c2436', 'c93440'); sunk = np.zeros((w.h, w.w))
    ang = np.arctan2(w.yy - hub[1], w.xx - hub[0]); fa = [math.atan2(*(w.to(t) - hub)[::-1]) for t in [*tips, trail]]
    for a, b in zip(fa, fa[1:]): t = (ang - a) / (b - a); k = (t >= 0) & (t <= 1); sunk[k] = 1 - np.abs(t[k] * 2 - 1)
    r = np.hypot(w.xx - hub[0], w.yy - hub[1]) / (D * (27 if big else 13)); col = shades(np.clip(smoothish(r, .35, 1.05) * .95 + (sunk - .55) * .2, 0, 1), night, 3, .28)
    hem = edge(mask) & (w.yy > hub[1] + (12 if big else 7)); hem &= edge(mask, False) | (w.xx > w.to(trail)[0] + (10 if big else 6)); col[hem] = rgb('e0434a'); glow = np.zeros((w.h, w.w, 4), np.uint8); glow[hem] = (*rgb('e0434a'), 170); glow[~mask] = 0
    ray = lambda k: (lambda u: (Wr * (1 - u) + tips[k] * 1.03 * u, fing[k] if u < .55 else low[k]))
    for k in range(K - 1): w.between(ray(k), ray(k + 1), 4, 2 if big else 1, 2.0 if big else 0, .06 * k)
    arm = [(Wr, fore), (E, root), (S + [.3, .4], root), ((S + trail) / 2, root), (trail * 1.03, root)]; w.between(ray(K - 1), lambda u: arm[round(u * 4)], 4, 2 if big else 1, 1.6 if big else 0, .2); w.done(rig, sh, col, mask, glow)
    black = pal('17111d', '251b2e', '392a44', '54405f'); bone = pal('8a7f78', 'b8aca0', 'e4dace'); gold = pal('7a4e16', 'b57d20', 'e4b040', 'ffe08a'); red = pal('6e0f1c', 'b01c2a', 'ef4a50')
    q = 1 if big else .62; limb(rig, sh, z3(S), z3(E), 2.6 * q, 2.4 * q, root, black, 1, over=.5 * q); limb(rig, sh, z3(E), z3(Wr), 2.0 * q, 2.0 * q, fore, black, 2, over=.5 * q)
    for k, t in enumerate(tips): m = Wr * .45 + t * .55; limb(rig, sh, z3(Wr), z3(m), 1.1 * max(q, .8), 1.1 * max(q, .8), fing[k], black, 5 + k); limb(rig, sh, z3(m), z3(t), .7, .7, low[k], black, 9 + k)
    for p, b, d1, d2, s in ((Wr, fore, (.1, -1.4, -.1), (.8, -.9, -.1), 1.0),) if small else ((Wr, fore, (.2, -2.6, -.2), (1.4, -1.6, -.3), 1.2), (E, root, (-.5, -1.8, .3), (.5, -1.5, .2), 1.0)): q_ = z3(p); limb(rig, sh, q_, q_ + d1, s, s, fore, bone[:2], 14); limb(rig, sh, q_ + d1, q_ + np.array(d1) + d2, s * .55, s * .55, b, bone[1:], 15)
    still = rig.bone(-1, (0, 0, 0))
    if small: return rig, sh
    limb(rig, sh, (0, 1.6, .2), (2.3, 1.6, .2), 2.8, 1.8, still, gold, 30); limb(rig, sh, (0, 1.6, 1.0), (1.1, 1.6, 1.0), 1.5, 1.4, still, red, 31, lambda n, m: np.full((m, n, 4), (*rgb('ff5a5a'), 190), np.uint8), .4)
    return rig.shrink(.88), sh

def smoothish(a, lo, hi): t = np.clip((a - lo) / (hi - lo), 0, 1); return t * t * (3 - 2 * t)
