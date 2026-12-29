"""Sky Koi: a white and orange koi that swims through the air on long, see-through fins."""
from kit import Pet, art, bump, flat, fur, key, pal, rgb, wave
import numpy as np

PEARL = pal('d3d6da', 'e6e7e8', 'f3f1ec', 'fffdf6')
FLAME = pal('d4481c', 'e85d24', 'f5743a')
INK = {'k': '14161c', 'w': 'ffffff', 'o': 'e85d24', 'O': 'd4481c', 'f': 'f5743a', 'p': 'f3f1ec', 'g': 'd3d6da', 'r': 'c9777a', 's': '2b2f3a'}


def scales(seed, patches=()):
    """Pearl scales with orange patches: ellipses given as (face, x, y, rx, ry), all measured from 0 to 1."""
    def paint(f, w, h):
        a = fur(w, h, PEARL, seed + len(f), .95 if f != 'bottom' else .7, .55 if f != 'top' else .9, .35); o = fur(w, h, FLAME, seed + 5, .8, .3, .5)
        yy, xx = (np.arange(h)[:, None] + .5) / h, (np.arange(w)[None, :] + .5) / w
        for face, x, y, rx, ry in patches:
            if face == f: m = ((xx - x) / rx) ** 2 + ((yy - y) / ry) ** 2 < 1; a = np.where(m[..., None], o, a)
        return a.astype(np.uint8)
    return paint


def fin(w, h, seed, shape, tint='bfeaff', root='f3f1ec', rays=3, warm=0.0):
    """A long fin: solid rays near the body that thin out into a soft glow. shape(u) gives its length along the edge."""
    base = np.zeros((h, w, 4), np.uint8); glow = np.zeros((h, w, 4), np.uint8); rng = np.random.default_rng(seed)
    for x in range(w):
        tall = shape((x + .5) / w) * h + rng.integers(-1, 2) * .5
        for y in range(h):
            if y + .5 > tall: continue
            v = (y + .5) / tall; ray = x % rays == 0; c = np.array(rgb(tint)) * v + np.array(rgb('f5743a' if warm > v else root)) * (1 - v)
            if v < .3 or (ray and v < .72): base[y, x] = (*(np.array(rgb('f5743a' if warm > v else root)) * (.9 + .1 * ray)).astype(int), 255)
            glow[y, x] = (*c.astype(int), int(255 * (.62 - .42 * v) * (1.25 if ray else .85)))
    return base, glow


def build():
    pet = Pet(.6, flies=True)
    pet.bone('root', None, (0, 5, 0)); pet.bone('mid', 'root', (0, 5, 0)); pet.bone('head', 'mid', (0, 5, -3), look=.5); pet.bone('jaw', 'head', (0, 3.6, -9)); pet.bone('lids', 'head', (0, 6, -6))
    pet.bone('rear', 'mid', (0, 5, 3), drag=.2, lag=.06); pet.bone('stem', 'rear', (0, 5, 8), drag=.3, lag=.12); pet.bone('fan', 'stem', (0, 5, 12), drag=.4, lag=.18); pet.bone('fan2', 'fan', (0, 5, 17), drag=.4, lag=.24)
    pet.bone('crest', 'mid', (0, 8.4, 0)); pet.bone('crest2', 'crest', (0, 11, 2), drag=.2, lag=.1)
    for n, s in (('l', -1), ('r', 1)):
        pet.bone('fin_' + n, 'mid', (2.8 * s, 3, -2)); pet.bone('fin2_' + n, 'fin_' + n, (6.5 * s, 3, -.5)); pet.bone('low_' + n, 'rear', (1.6 * s, 2, 4)); pet.bone('beard_' + n, 'head', (1.6 * s, 3.6, -9.5))
    for i in range(3): pet.bone(f'bub{i}', 'root', ((-3, 3, 0)[i], 5, (-6, -2, 4)[i]))

    pet.box('mid', (-3, 1.6, -3), (6, 7, 6), scales(1, [('side', .25, .1, .7, .55), ('top', .4, .4, .55, .8)]))
    face = art('''
        .....
        .....
        .....
        .ppp.
        ..g..
        .....''', INK, scales(3, [('front', .5, 0, .42, .42)])('front', 5, 6))
    side = art('''
        ......
        ......
        .kk...
        .kk...
        ......
        ......''', INK, scales(4, [('side', .55, 0, .5, .3)])('side', 6, 6)); side[2, 1] = (255, 255, 255, 255)
    pet.box('head', (-2.5, 2, -9), (5, 6, 6), {'front': face, 'side': side, 'top': scales(5, [('top', .5, .55, .42, .5)])('top', 5, 6), 'bottom': scales(6)('bottom', 5, 6)}); pet.box('head', (-1.5, 3.6, -10.2), (3, 2, 1.4), scales(7)); pet.box('jaw', (-1.5, 2.6, -9.8), (3, 1, 1.2), {'front': flat(3, 1, 'd3d6da'), 'side': flat(1, 1, 'd3d6da'), 'top': flat(3, 1, 'c9777a'), 'bottom': flat(3, 1, 'd3d6da')})
    for s in (-1, 1): X = 2.53 * s; pet.quad('lids', [(X, 6, -8), (X, 6, -6), (X, 4, -6), (X, 4, -8)], art('gg\nkk', INK))
    pet.box('rear', (-2.5, 2.2, 3), (5, 6, 5), scales(8, [('side', .75, .15, .5, .6), ('top', .5, .8, .6, .45)])); pet.box('stem', (-1.5, 3.2, 8), (3, 4, 4), scales(9, [('side', 0, .1, .4, .6), ('top', .5, 0, .6, .3)]))
    # tail: an upper and a lower lobe, both long and forked
    b, g = fin(10, 6, 11, lambda u: .55 + .45 * u, warm=.35); up = lambda im: im.transpose(1, 0, 2)
    def lobe(bone, z, w, y0, y1, base, glow):
        pet.quad(bone, [(0, y0, z), (0, y0, z + w), (0, y1, z + w), (0, y1, z)], base, glow)
    rng = np.random.default_rng(4); H, W = 17, 14; tb, tg = np.zeros((H, W, 4), np.uint8), np.zeros((H, W, 4), np.uint8)
    for y in range(H):
        v = abs(y - 8) / 8; reach = 6 + 8 * v ** .8 + rng.integers(-1, 1); spread = lambda x: 2.2 + x * .72
        for x in range(W):
            if abs(y - 8) > spread(x) or x > reach: continue
            k = x / max(reach, 1); ray = (round((y - 8) / max(spread(x), .1) * 5)) % 2 == 0; c = np.array(rgb('f5743a' if k < .28 else 'f3f1ec')) * (1 - k) + np.array(rgb('a8e4ff')) * k
            if k < .34 or (ray and k < .66): tb[y, x] = (*rgb('f5743a' if k < .28 else 'f3f1ec'), 255)
            tg[y, x] = (*c.astype(int), int(255 * (.62 - .4 * k) * (1.25 if ray else .8)))
    pet.quad('fan', [(0, 13.5, 12), (0, 13.5, 17), (0, -3.5, 17), (0, -3.5, 12)], tb[:, :5], tg[:, :5]); pet.quad(('fan', 'fan2', 'fan2', 'fan'), [(0, 13.5, 17), (0, 13.5, 26), (0, -3.5, 26), (0, -3.5, 17)], tb[:, 5:], tg[:, 5:])
    db, dg = fin(9, 7, 12, lambda u: .45 + .55 * np.sin(np.pi * min(1, u * 1.1 + .1)), warm=.45); pet.quad('crest', [(0, 11, -2.5), (0, 11, 6.5), (0, 8.4, 6.5), (0, 8.4, -2.5)], db[2::-1], dg[2::-1]); pet.quad(('crest2', 'crest2', 'crest', 'crest'), [(0, 15, -2.5), (0, 15, 6.5), (0, 11, 6.5), (0, 11, -2.5)], db[:2:-1], dg[:2:-1])
    pb, pg = fin(8, 11, 13, lambda u: .5 + .5 * np.sin(np.pi * (u * .8 + .15)), warm=.2)
    for n, s in (('l', -1), ('r', 1)):
        for bone, a, c, im, gl in (('fin_' + n, 2.8, 6.8, pb[:4], pg[:4]), (('fin_' + n, 'fin2_' + n, 'fin2_' + n, 'fin_' + n), 6.8, 13.8, pb[4:], pg[4:])): pet.quad(bone, [(a * s, 3, -4), (c * s, 3, -4), (c * s, 3, 4), (a * s, 3, 4)], up(im), up(gl))
        lb, lg = fin(5, 6, 14, lambda u: 1 - .4 * u); pet.quad('low_' + n, [(1.6 * s, 2.4, 3), (1.6 * s, 2.4, 8), (2.6 * s, -3.6, 8), (2.6 * s, -3.6, 3)], lb, lg); pet.quad('beard_' + n, [(1.6 * s, 3.8, -10), (1.6 * s, 3.8, -9), (2.8 * s, .4, -8.5), (2.8 * s, .4, -9.5)], art('f\nf\nf', INK))
    bubble = art('_ww_\nw__w\nw__w\n_ww_', {'w': 'dff6ff'}); bg = np.zeros((4, 4, 4), np.uint8); bg[...] = (190, 236, 255, 70); bg[bubble[..., 3] > 0] = (235, 250, 255, 220); bg[1, 1] = (255, 255, 255, 230); none = np.zeros((4, 4, 4), np.uint8)
    for i in range(3):
        x, z, r = (-3, 3, 0)[i], (-6, -2, 4)[i], (1, 1.3, .9)[i]
        for a, c in ((1, 0), (0, 1)): pet.quad(f'bub{i}', [(x - r * a, 5 + r, z - r * c), (x + r * a, 5 + r, z + r * c), (x + r * a, 5 - r, z + r * c), (x - r * a, 5 - r, z - r * c)], none, bg)
    # Joints that would open when they bend.
    pet.join('rear', 'mid', 'front'); pet.join('stem', 'rear', 'front'); pet.join('head', 'mid', 'back')
    clips(pet); return pet


def clips(pet):
    lid = lambda p, k: p.lids(k); nobub = lambda p: [p.size(f'bub{i}', -1) for i in range(3)]
    def ripple(p, t, amp, times=1):
        """One wave that runs from the nose to the tip of the tail, growing on the way."""
        for i, (b, a) in enumerate((('head', -.55), ('mid', .4), ('rear', 1), ('stem', 1.5), ('fan', 1.7), ('fan2', 1.6))): p.turn(b, y=amp * a * wave(t, .13 * i, times))
        p.move('root', x=-amp * .05 * wave(t, .1, times))
    def paddle(p, t, amp, times=1, low=-14, back=0):
        for n, s in (('l', -1), ('r', 1)): p.turn('fin_' + n, z=s * (low + amp * wave(t, 0, times)), y=-s * back, x=amp * .4 * wave(t, .25, times)).turn('fin2_' + n, z=s * (-8 + amp * .9 * wave(t, .2, times)), y=-s * back * .6); p.turn('low_' + n, x=10 * wave(t, .2, times), z=6 * s); p.turn('beard_' + n, x=12 * wave(t, .3, times), z=8 * s)

    @pet.clip('idle', 4)
    def idle(p, t):
        nobub(p); lid(p, max(bump(t, .3, .34), bump(t, .74, .78))); ripple(p, t, 11, 2); paddle(p, t, 20, 2); p.move('root', y=.9 * wave(t, .1)).turn('root', z=3 * wave(t, .2), x=2 * wave(t, .35)).turn('jaw', x=-16 * max(0, wave(t, 0, 4)))
        p.turn('crest', z=5 * wave(t, .1, 2)).turn('crest2', z=9 * wave(t, .25, 2))

    @pet.clip('run', .8)
    def swim(p, t):
        nobub(p); lid(p, 0); ripple(p, t, 17); paddle(p, t, 8, 1, -10, 42); p.turn('root', z=5 * wave(t, .1)).turn('crest', z=8 * wave(t, .15), x=14).turn('crest2', z=12 * wave(t, .3), x=16)

    @pet.clip('trick', 4, loop=False)
    def trick(p, t):
        # A big loop with a twist, leaving a trail of bubbles.
        a = 360 * key(t, (.12, 0), (.62, 1)); tw = 360 * key(t, (.6, 0), (.9, 1)); on = bump(t, .08, .66, .1); r = 9 * on; import math
        dip = bump(t, .0, .16, .5); lid(p, bump(t, .92, .97)); ripple(p, t, 11 + 9 * on, 6); paddle(p, t, 20 - 12 * on, 6, -14, 34 * on + 40 * bump(t, .6, .9))
        p.turn('root', x=a - 12 * dip, z=tw).move('root', y=r * (1 - math.cos(math.radians(a))) - 1.2 * dip, z=-r * math.sin(math.radians(a)) + 2 * dip); p.turn('jaw', x=-26 * bump(t, .18, .5, .1)).turn('crest', x=14 * on).turn('crest2', x=18 * on)
        # The bubbles stay where they were blown and rise, so they undo the loop's own movement.
        for i in range(3):
            s = .22 + .13 * i; u = (t - s) / .36; b = f'bub{i}'
            if not 0 < u < 1: p.size(b, -1); continue
            p.size(b, min(1, u * 6) - 1 + .15 * wave(u, 0, 3) + (.5 if u > .95 else 0))
            ang = math.radians(-(a - 12 * dip)); z_, y_ = -(-r * math.sin(math.radians(a)) + 2 * dip), -(r * (1 - math.cos(math.radians(a))) - 1.2 * dip) + 6 + 12 * u
            p.move(b, x=1.2 * wave(u, .3 * i, 1.5), y=y_ * math.cos(ang) - z_ * math.sin(ang), z=y_ * math.sin(ang) + z_ * math.cos(ang))

    @pet.clip('happy', 1.6, loop=False)
    def happy(p, t):
        e = bump(t, 0, 1, .12); nobub(p); lid(p, bump(t, .1, .9, .08)); ripple(p, t, 11 + 10 * e, 4); paddle(p, t, 30, 4); p.turn('root', y=360 * key(t, (.08, 0), (.85, 1)), z=-22 * e).move('root', y=3 * e).turn('jaw', x=-26 * max(0, wave(t, 0, 5)) * e)

    @pet.clip('dive', 2.4, loop=False)
    def leap(p, t):
        # Out of the water in one big arc, with a twist at the top.
        nobub(p); lid(p, 0); u = min(1, max(0, (t - .16) / .68)); air = 4 * u * (1 - u); dip = bump(t, 0, .2, .5) + bump(t, .8, 1, .4)
        p.move('root', y=30 * air - 4 * dip, z=5 * wave(u, 0, 1) * (0 < u < 1)).turn('root', x=64 * key(t, (.06, 0), (.2, 1), (.5, 0, 'smooth'), (.76, -1.05), (.95, 0)), z=360 * key(t, (.3, 0), (.7, 1)))
        ripple(p, t, 13 + 9 * bump(t, .02, .3, .3), 5); paddle(p, t, 12, 5, -14 + 40 * min(1, air * 1.6), 10); p.turn('jaw', x=-24 * bump(t, .3, .7)).turn('crest', x=12 * air).turn('crest2', x=16 * air)
