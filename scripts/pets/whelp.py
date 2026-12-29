"""Ember Whelp: a baby dragon that goes with the Ember Dragon Wings. It hovers by your shoulder and sneezes fire."""
from kit import Pet, art, bump, flat, fur, key, pal, wave
import numpy as np

SCALE = pal('4a1f1c', '612821', '7c3326', '97412c', 'ad5232')
BELLY = pal('c9702a', 'e58f34', 'f5ad47', 'ffc968')
BONE = pal('8f7f6a', 'b5a68c', 'd9cdb4')
WEB = pal('6e1414', '8a1d18', 'a62a1c', 'bf3d20')
INK = {'k': '180a08', 'a': 'ffb52e', 'A': 'ffe07a', 'd': '4a1f1c', 'o': 'f08a2c', 'y': 'ffd25a', 'Y': 'fff2b0', 'r': 'd9481c', 'b': '3a1512', 'w': '8a1d18', 'W': 'a62a1c', 'v': 'f08a2c', 'x': '6e1414', 'n': '2c100e'}


def hide(seed): return lambda f, w, h: fur(w, h, BELLY if f == 'bottom' else SCALE, seed + len(f), .8, .7 if f in ('top', 'bottom') else .3, .5)
def shine(picture, letters, alpha=230):
    """The light of a painted picture: only the named letters glow."""
    g = art(picture, INK); keep = np.array([[c in letters for c in r.strip().ljust(g.shape[1], '.')] for r in picture.strip().splitlines()]); g[~keep] = 0; g[keep, 3] = alpha; return g


def build():
    pet = Pet(.6, flies=True)
    pet.bone('root', None, (0, 6, 0)); pet.bone('body', 'root', (0, 6, 1)); pet.bone('neck', 'body', (0, 8, -3), look=.3); pet.bone('head', 'neck', (0, 9.5, -4.5), look=.6)
    pet.bone('jaw', 'head', (0, 8.6, -9.5)); pet.bone('lids', 'head', (0, 13, -10)); pet.bone('fire', 'head', (0, 9, -14))
    pet.bone('tail1', 'body', (0, 6, 4), drag=.35, lag=.07); pet.bone('tail2', 'tail1', (0, 6, 8), drag=.4, lag=.14); pet.bone('tail3', 'tail2', (0, 6, 12), drag=.45, lag=.21); pet.bone('flame', 'tail3', (0, 6, 15.5))
    for n, s in (('l', -1), ('r', 1)):
        pet.bone('wing_' + n, 'body', (2.6 * s, 8.6, .4)); pet.bone('tip_' + n, 'wing_' + n, (9 * s, 8.6, .4)); pet.bone('horn_' + n, 'head', (2.3 * s, 14, -5.5), rest=(-28, -10 * s, 0)); pet.bone('frill_' + n, 'head', (3.5 * s, 11, -5.5), rest=(0, -28 * s, 0))
        pet.bone('arm_' + n, 'body', (2.4 * s, 5, -1.6)); pet.bone('leg_' + n, 'body', (2.4 * s, 4.6, 3)); pet.bone('foot_' + n, 'leg_' + n, (2.4 * s, 2, 3))

    plates = '''
        oooo
        yyyy
        oooo
        yyyy
        oooo
        yyyy
        oooo'''
    pet.box('body', (-3, 3.2, -3), (6, 6, 7), hide(1)); pet.box('body', (-2, 2.7, -3.4), (4, 1, 7), {'bottom': art(plates, INK), 'front': flat(4, 1, 'f5ad47'), 'side': flat(7, 1, 'e58f34')}, 0, {'bottom': shine(plates, 'y', 120)}); pet.box('body', (-2, 3.4, -3.6), (4, 5, 1), {'front': art('oooo\nyyyy\noooo\nyyyy\noooo', INK), 'side': flat(1, 5, 'c9702a'), 'top': flat(4, 1, 'c9702a')}, 0, {'front': shine('oooo\nyyyy\noooo\nyyyy\noooo', 'y', 120)})
    pet.box('neck', (-2, 6.6, -5.6), (4, 4.4, 4), hide(3))
    front = '''
        .......
        aa...aa
        ak...ka
        .......
        .......
        .......'''
    pet.box('head', (-3.5, 8, -10), (7, 6, 6), {'front': art(front, INK, fur(7, 6, SCALE, 4, .8, .5, .4)), 'side': art('......\na.....\nk.....\n......\n......\n......', INK, fur(6, 6, SCALE, 5, .8, .4, .4)), 'top': fur(7, 6, SCALE, 6, .9, .7), 'bottom': fur(7, 6, BELLY, 7, .5, .4), 'back': fur(7, 6, SCALE, 8, .7, .3)}, 0, {'front': shine(front, 'a', 170)})
    snout = '.....\n.n.n.\n.....'
    pet.box('head', (-2.5, 8.4, -13), (5, 2.8, 3), {'front': art(snout, INK, fur(5, 3, SCALE, 9, .9, .6, .3)), 'side': fur(3, 3, SCALE, 10, .8, .5), 'top': fur(5, 3, SCALE, 11, .95, .9), 'bottom': flat(5, 3, '612821')}); pet.box('head', (-2.3, 7.8, -12.8), (4.6, .7, .8), {'front': art('d_d_d', {'d': 'f3ead2'}), 'side': art('d', {'d': 'f3ead2'})})
    pet.box('jaw', (-2, 7.3, -12.6), (4, 1.1, 4.2), {'top': flat(4, 4, 'b13a2a'), **{f: fur(*wh, BELLY, 12, .6, .4) for f, wh in (('front', (4, 1)), ('side', (4, 1)), ('bottom', (4, 4)))}})
    pet.box('lids', (-3.5, 11, -10.02), (7, 2, 1), {'front': art('dd___dd\nkk___kk', INK), 'side': art('d\nk', INK)}, .03)
    fire = art('__r__\n_ror_\nroyor\noyYyo\nryYyr\n_oyo_\n__o__', INK)
    glow = fire.copy(); glow[..., 3] = (fire[..., 3] > 0) * 240
    for ax in ((2.5, 0), (0, 2.5)):  # crossed flames for the sneeze
        x, y = ax; pet.quad('fire', [(-x, 9 - y, -21), (x, 9 + y, -21), (x, 9 + y, -14), (-x, 9 - y, -14)], fire, glow)
    tail = [('tail1', (-1.8, 4.4, 3.6), (3.6, 3.4, 4.6)), ('tail2', (-1.4, 4.9, 8), (2.8, 2.6, 4.2)), ('tail3', (-1, 5.3, 12), (2, 1.8, 3.8))]
    for i, (b, at, size) in enumerate(tail): pet.box(b, at, size, hide(13 + i)); pet.box(b, (-.5, at[1] + size[1], at[2] + 1), (1, 1.4 - .3 * i, 1.6), lambda f, w, h: fur(w, h, BONE, 16, .8, .3))
    tip = art('__r__\n_ror_\n_oyo_\nroyor\noyYyo\nryYyr\n_oyo_', INK); gt = tip.copy(); gt[..., 3] = (tip[..., 3] > 0) * 235
    for a, b in ((2.5, 0), (0, 2.5)): pet.quad('flame', [(-a, 11.5, 15.5 - b), (a, 11.5, 15.5 + b), (a, 4.6, 15.5 + b), (-a, 4.6, 15.5 - b)], tip, gt)
    for i, z in enumerate((-2.2, .4, 2.6)): pet.box('body', (-.5, 9.1, z), (1, 1.6, 1.6), lambda f, w, h: fur(w, h, BONE, 17 + i, .8, .3))
    pet.box('head', (-.5, 13.9, -9), (1, 1.2, 2), lambda f, w, h: fur(w, h, BONE, 20, .8, .3))
    inner = art('''
        bbbbbbb
        WvWWWWv
        WWvWWvW
        wWWvWvW
        wwWWvWW
        xwwWWvW
        _xwwwWv
        __xoooo
        ___o___''', INK); outer = art('''
        bbbbbbbbb
        vWWWWvWWo
        WvWWWWvo_
        WWvWWWWo_
        WWWvWWo__
        wWWWvWo__
        wwWWWo___
        ooowo____
        __oo_____''', INK)
    def veins(img): g = img.copy(); m = (img[..., :3] == (0xf0, 0x8a, 0x2c)).all(-1); g[..., 3] = m * 150; return g
    for n, s in (('l', -1), ('r', 1)):
        def web(bone, x, w, img):
            a, b = x * s, (x + w) * s
            pet.quad(bone, [(a, 8.7, 0), (b, 8.7, 0), (b, 8.7, 9), (a, 8.7, 9)], img, veins(img))
        web('wing_' + n, 2, 7, inner); web(('wing_' + n, 'tip_' + n, 'tip_' + n, 'wing_' + n), 9, 9, outer)
        dark = lambda f, w, h: fur(w, h, pal('2e1210', '3a1815', '4a1f1c'), 21, .9, .3); pet.box('wing_' + n, (2 if s > 0 else -9, 8.2, -.4), (7, 1.1, 1.1), dark); pet.box('tip_' + n, (9 if s > 0 else -17.5, 8.3, -.3), (8.5, .9, .9), dark); pet.box('tip_' + n, (9 * s - .5, 8.2, -1.8), (1, 1, 1.6), lambda f, w, h: fur(w, h, BONE, 22, .9, .5))
        pet.box('horn_' + n, (2.3 * s - .8, 13.2, -6), (1.6, 1.6, 3), lambda f, w, h: fur(w, h, BONE, 23, .7, .3)); pet.box('horn_' + n, (2.3 * s - .5, 13.6, -3), (1, 1, 2.4), lambda f, w, h: fur(w, h, BONE, 24, 1, .6))
        pet.quad('frill_' + n, [(3.5 * s, 13.4, -5.5), (3.5 * s, 13.4, -1.5), (3.5 * s, 9, -1.5), (3.5 * s, 9, -5.5)], art('bWo_\nbvWo\nbWvo\nbWo_', INK))
        pet.box('arm_' + n, (2.4 * s - .9, 2.6, -2.6), (1.8, 2.8, 1.8), hide(25)); pet.box('arm_' + n, (2.4 * s - .9, 2, -3.2), (1.8, .9, 2.2), hide(26))
        pet.box('leg_' + n, (2.4 * s - 1.2, 2, 1.8), (2.4, 3.2, 2.8), hide(27)); pet.box('foot_' + n, (2.4 * s - 1.2, 1, .8), (2.4, 1.2, 3.6), hide(28)); pet.box('foot_' + n, (2.4 * s - 1.2, 1, .2), (2.4, .6, .7), {'front': art('d_d', {'d': 'd9cdb4'}), 'top': art('d_d', {'d': 'd9cdb4'})})
    # Joints that would open when they bend.
    pet.join('tail1', 'body', 'front'); pet.join('tail2', 'tail1', 'front'); pet.join('tail3', 'tail2', 'front'); pet.join('body', 'neck', 'front')
    for n in 'lr': pet.join('tip_' + n, 'wing_' + n, 'right' if n == 'l' else 'left')
    clips(pet); return pet


def clips(pet):
    lid = lambda p, k: p.lids(k); TAIL = ('tail1', 'tail2', 'tail3')
    def beat(p, t, times, size, up=6, back=0):
        for n, s in (('l', -1), ('r', 1)):
            a = wave(t, 0, times) ; p.turn('wing_' + n, z=s * (up + size * a), y=-s * back, x=8 * wave(t, .25, times)).turn('tip_' + n, z=s * (size * .75 * wave(t, .16, times) - 6), y=-s * back * .7)
    def flicker(p, t, n=5): p.size('flame', .12 * wave(t, 0, n), .2 * wave(t, .2, n + 2), .12 * wave(t, 0, n)).turn('flame', y=14 * wave(t, 0, n))
    def tail(p, t, y=(6, 5), x=0, times=1):
        for i, n in enumerate(TAIL): p.turn(n, y=(y[0] + y[1] * i) * wave(t, .12 * i, times), x=x)

    @pet.clip('idle', 2.4)
    def idle(p, t):
        # Hovering upright. The body sinks as the wings rise and lifts as they push down.
        p.size('fire', -1); lid(p, max(bump(t, .3, .36), bump(t, .8, .86))); beat(p, t, 3, 34, 10); flicker(p, t)
        p.move('root', y=.9 * wave(t, .27, 3) + .5 * wave(t)).turn('body', x=34 + 3 * wave(t, .2, 3), z=2 * wave(t)).turn('neck', x=-12).turn('head', x=-20 + 2 * wave(t, .3, 3), z=5 * wave(t, .1))
        for n, s in (('l', -1), ('r', 1)): p.turn('arm_' + n, x=-4 + 6 * wave(t, .1, 3), z=6 * s).turn('leg_' + n, x=-26 + 6 * wave(t, .2, 3), z=5 * s).turn('foot_' + n, x=30)
        tail(p, t, (6, 6), 11)

    @pet.clip('run', .7)
    def fly(p, t):
        p.size('fire', -1); lid(p, 0); beat(p, t, 1, 46, 4, 12); flicker(p, t, 3)
        p.move('root', y=1.1 * wave(t, .27)).turn('body', x=3 + 5 * wave(t, .2)).turn('neck', x=6 - 4 * wave(t, .2)).turn('head', x=-6 - 2 * wave(t, .25))
        for n, s in (('l', -1), ('r', 1)): p.turn('arm_' + n, x=-66 + 6 * wave(t, .1), z=4 * s).turn('leg_' + n, x=-74 + 7 * wave(t, .2), z=4 * s).turn('foot_' + n, x=54); p.turn('frill_' + n, y=12 * s)
        for i, n in enumerate(TAIL): p.turn(n, x=(8 + 3 * i) * wave(t, .3 + .13 * i))

    @pet.clip('trick', 3.6, loop=False)
    def trick(p, t):
        # Something tickles its nose. Ah... ah... and the sneeze throws it backwards head over heels.
        idle_ = max(1 - bump(t, .0, 1, .06), 0); tick = bump(t, .05, .17, .3); ah = key(t, (.12, 0), (.2, .5), (.23, .4), (.31, .9), (.34, .8), (.4, 1.15), (.425, -.6, 'in'), (.5, 0)); boom = key(t, (.405, -1), (.425, .25, 'out'), (.47, .6), (.54, -1, 'in')); flip = 360 * key(t, (.43, 0), (.72, 1, 'out')); fling = key(t, (.42, 0), (.5, 1, 'out'), (.6, .9), (.9, 0)); dizzy = bump(t, .72, .92, .25)
        p.size('fire', boom, boom, boom * 1.2 if boom > 0 else boom).turn('fire', z=200 * t); lid(p, max(min(1, max(0, ah) * 1.1) * (t < .42), bump(t, .4, .5), bump(t, .74, .78), bump(t, .82, .86))); beat(p, t, 5, 34 - 16 * bump(t, .42, .7), 10 + 24 * bump(t, .42, .62)); flicker(p, t, 8)
        p.move('root', y=.9 * wave(t, .27, 5) + 3 * fling, z=9 * fling).turn('root', x=flip).turn('body', x=34 + 10 * ah, z=9 * wave(t, 0, 4) * dizzy).size('body', .05 * max(ah, 0), .06 * max(ah, 0), .05 * max(ah, 0)).turn('neck', x=-12 + 12 * ah).turn('head', x=-20 + 22 * ah, z=9 * tick * wave(t, 0, 22) + 14 * wave(t, .2, 4) * dizzy, y=16 * wave(t, 0, 4) * dizzy).turn('jaw', x=-18 * max(ah, 0) - 40 * bump(t, .4, .54))
        for n, s in (('l', -1), ('r', 1)): p.turn('arm_' + n, x=-4 + 60 * tick * (s > 0) + 26 * max(ah, 0) + 50 * bump(t, .42, .66), z=6 * s + 20 * s * bump(t, .42, .66)).turn('leg_' + n, x=-26 + 60 * bump(t, .42, .66), z=5 * s).turn('foot_' + n, x=30); p.turn('frill_' + n, y=-20 * s * max(ah, 0) + 24 * s * bump(t, .41, .5))
        tail(p, t, (8, 7), 11, 3)

    @pet.clip('happy', 1.5, loop=False)
    def happy(p, t):
        e = bump(t, 0, 1, .12); roll = 360 * key(t, (.12, 0), (.8, 1)); p.size('fire', -1); lid(p, bump(t, .1, .9, .08)); beat(p, t, 3, 44, 14); flicker(p, t, 5)
        p.turn('root', z=roll).move('root', y=3 * e + .9 * wave(t, .27, 3)).turn('body', x=34 - 26 * e).turn('neck', x=-12 + 8 * e).turn('head', x=-20 + 16 * e).turn('jaw', x=-18 * e)
        for n, s in (('l', -1), ('r', 1)): p.turn('arm_' + n, x=-4 - 40 * e, z=6 * s).turn('leg_' + n, x=-26 - 36 * e, z=5 * s).turn('foot_' + n, x=30)
        tail(p, t, (12, 8), 11 * (1 - e), 3)
