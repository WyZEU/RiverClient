"""Soulbound: bare bones that burn with soul fire. The skin between the fingers is fire too, blown from the wrist to the ragged edge."""
from parts import *
from core import noise
from fire import licks, skin, stack, tongue, FRAMES

SOUL = pal('0d6f8a', '19b0c4', '6ff0ee', 'e9ffff')

def build(small=False):
    rig, sh = Rig(), Sheet(256, 2048); bone = pal('7b715c', 'a89d80', 'd6cdb0', 'f1ead5', 'fffdf3')
    S, E, Wr = (np.array([1.4, 3.0]), np.array([6, -2.6]), np.array([10.5, -6.0])) if small else (np.array([1.8, 2.4]), np.array([11, -7.5]), np.array([19, -13])); q = .62 if small else 1
    root = rig.bone(-1, (*S, 0), fold=(0, -58, 2), spread=(0, -14, 0), flap=(0, 13, 8)); fore = rig.bone(root, (*E, 0), fold=(0, 24, 42), flap=(0, 8, 6), lag=.08)
    joints = (((15.2, -6.6), (19.6, -2.6), 30), ((14.6, .4), (16.2, 5.6), 14), ((9.2, 2.4), (8.6, 8.8), 0)) if small else (((30, -16), (41, -8), 40), ((31, -5), (37.5, 7), 24), ((25, 2), (28, 15), 11), ((17, 1), (17, 16), 0))
    rays = []
    for k, (kn, tip, f) in enumerate(joints):
        kn, tip = np.array(kn, float) * [.92, 1], np.array(tip, float) * [.92, 1]
        a = rig.bone(fore, (*Wr, 0), fold=(0, 0, f), flap=(0, 5 + 2 * k, 2), lag=.14 + .04 * k); c = rig.bone(a, (*kn, 0), fold=(0, 0, 10), flap=(0, 9, 5), lag=.26 + .04 * k); rays.append((kn, tip, a, c))

    # The fire first: its frames stand under each other, so all of it shares one tall row of the texture.
    # The skin: heat blown out of the arm and along the fingers, torn open at the edge.
    tips = [r[1] for r in rays]; trail = np.array([1.6, 8.4]) if small else np.array([3.0, 13.0]); w = Web(0, -8, 21, 19) if small else Web(0, -18, 40, 36)
    inside = w.mask([S, E, Wr, rays[0][0], *scallop([*tips, trail], Wr, .12)]); hub = w.to(Wr)
    (x, y, _, _), step = stack(sh, skin(inside, hub, 5, [math.atan2(*(w.to(tip) - hub)[::-1]) for _, tip, *_ in rays]), SOUL, [120, 175, 225, 255], 9)
    ray = lambda k: (lambda u: ((Wr * (1 - u * 2) + rays[k][0] * u * 2, rays[k][2]) if u <= .5 else (rays[k][0] * (2 - u * 2) + (rays[k][0] + (rays[k][1] - rays[k][0]) * 1.05) * (u * 2 - 1), rays[k][3])))
    J = len(rays) - 1
    for k in range(J): w.between(ray(k), ray(k + 1), 4, 1 if small else 2, 0 if small else 1.4, 0)
    arm = [(Wr, fore), (E, fore), (S, root), ((S + trail) / 2, root), (trail, root)]; w.between(ray(J), lambda u: arm[round(u * 4)], 4, 1 if small else 2, 0 if small else 1.2, 0)
    flat(rig, sh, (x, y, w.w, w.h), w.o, None, w.quads, 0, (FRAMES, step))

    # Flames.
    clear = [170, 235, 255, 255]
    def curtain(a, b, who_a, who_b, h, seed, lean=1.5, foot=.8):
        """Two leaning sheets of flame along a bone. Their feet follow the bone, their tips follow the wind."""
        a, b = z3(a), z3(b); L = np.linalg.norm(b - a); w = round(L * D); hp = round(h * D); ends = [rig.bone(who_a, a, upright=True), rig.bone(who_b, b, upright=True)]
        (x, y, w_, h_), step = stack(sh, licks(w, hp, seed), SOUL, clear, 1); uv = [sh.uv(x, y), sh.uv(x + w_, y), sh.uv(x + w_, y + h_), sh.uv(x, y + h_)]
        for i, z in enumerate((lean, -lean)):
            top = lambda p, u: (p[0], p[1] + foot - h, z, u); low = lambda p, u: (p[0], p[1] + foot, -z * .25, u)
            rig.quad([top(a, ends[0]), top(b, ends[1]), low(b, ends[1]), low(a, ends[0])], uv if i == 0 else [uv[1], uv[0], uv[3], uv[2]], (FRAMES, step), .37 * i + .11 * seed)
    book = {}
    def flame(p, w, h, who, i, foot=1.0):
        """One tongue of fire on a joint, two sheets crossed."""
        key = (w, h)
        if key not in book: book[key] = stack(sh, tongue(round(w * D), round(h * D), 40 + len(book)), SOUL, clear, 1)
        (x, y, w_, h_), step = book[key]; b = rig.bone(who, (*p, 0), flap=(4, 0, 7), lag=.37 * i, upright=True); uv = [sh.uv(x, y), sh.uv(x + w_, y), sh.uv(x + w_, y + h_), sh.uv(x, y + h_)]
        for j, (dx, dz) in enumerate(((w * .4, w * .3), (w * .4, -w * .3))): rig.quad([(p[0] - dx, p[1] + foot - h, -dz, b), (p[0] + dx, p[1] + foot - h, dz, b), (p[0] + dx, p[1] + foot, dz, b), (p[0] - dx, p[1] + foot, -dz, b)], uv, (FRAMES, step), .29 * i + .5 * j)

    # Flames along the arm and on every joint.
    if small:
        curtain(S, E, root, root, 5.5, 1, .8, .6); curtain(E, Wr, fore, fore, 7.5, 2, .9, .6); curtain(Wr, rays[0][0], rays[0][2], rays[0][2], 6.0, 3, .7, .5)
        spots = [(Wr, 3.5, 7.0, fore), (rays[0][0], 2.5, 5.0, rays[0][3]), (rays[1][0], 2.5, 5.0, rays[1][3]), (rays[1][1], 2.5, 4.5, rays[1][3]), (rays[2][1], 2.5, 4.5, rays[2][3])]
    else:
        curtain(S, E, root, root, 10.5, 1); curtain(E, Wr, fore, fore, 14.0, 2); curtain(Wr, rays[0][0], rays[0][2], rays[0][2], 13.0, 3, 1.3); curtain(rays[0][0], rays[0][1], rays[0][3], rays[0][3], 9.5, 4, 1.0, .5)
        spots = [(Wr, 5.5, 12.0, fore), (E, 4.5, 9.0, fore), (rays[0][0], 4.5, 9.0, rays[0][3])]
        for kn, tip, a, c in rays[1:]: spots += [(kn, 4.5, 10.0, c), (tip, 3.5, 7.5, c)]
    for i, (p, fw, fh, who) in enumerate(spots): flame(np.asarray(p, float), fw, fh, who, i)

    # The bones over it.
    def b3(a, b, w, who, seed):
        """A shaft with two knobs at each end, like the item."""
        a, b = z3(a), z3(b); d = (b - a) / np.linalg.norm(b - a); side = np.array([-d[1], d[0], 0]); limb(rig, sh, a, b, w, w, who, bone, seed)
        for e in (a, b):
            for s in (-1, 1): limb(rig, sh, e - d * w * .42 + side * s * w * .38, e + d * w * .42 + side * s * w * .38, w * .86, w * 1.25, who, bone, seed + 1)
    b3(S, E, 2.3 * q, root, 1); b3(E, Wr, 2.0 * q, fore, 4)
    for k, (kn, tip, a, c) in enumerate(rays):
        b3(Wr + (kn - Wr) * .1, kn, 1.4 * max(q, .72), a, 10 + 3 * k); m = kn + (tip - kn) * .6
        limb(rig, sh, z3(kn), z3(m), 1.15 * max(q, .75), 1.15 * max(q, .75), c, bone[:4], 11 + 3 * k); limb(rig, sh, z3(m), z3(tip), .75, .75, c, bone[1:], 12 + 3 * k)
    # The thumb: a hooked claw on the wrist.
    q_ = Wr + np.array([.9, -3.0]) * q; limb(rig, sh, z3(Wr, .5), z3(q_, 1.2), 1.3 * q, 1.3 * q, fore, bone, 60); limb(rig, sh, z3(q_, 1.2), z3(q_ + np.array([2.2, -1.5]) * q, .8), .85 * q, .85 * q, fore, bone[1:], 61)
    # Ribs from the spine, short and curled.
    for k in range(0 if small else 3): y = 2.6 + 3.1 * k; limb(rig, sh, (0, y, .3), (3.4 - .4 * k, y - .6, .8), .8, .8, root, bone, 40 + k); limb(rig, sh, (3.4 - .4 * k, y - .6, .8), (5.0 - .6 * k, y + 1.4, .3), .6, .6, root, bone, 44 + k); limb(rig, sh, (0, y, .4), (.9, y, .4), 1.5, 1.5, rig.bone(-1, (0, 0, 0)), bone, 47 + k)
    return (rig if small else rig.shrink(.84)), sh
