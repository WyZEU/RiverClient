"""Lily Duckling: a round yellow duckling that wears a lily pad as a hat and waddles after you."""
from kit import Pet, art, bump, flat, fur, key, pal, wave

DOWN = pal('d99a22', 'eab02c', 'f6c63c', 'fbd65a', 'ffe680')
ORANGE = pal('c9611a', 'e0751f', 'f08b2c', 'f8a044')
LEAF = pal('2f6b2c', '3c8135', '4d9841', '62b052')
INK = {'k': '17120c', 'w': 'ffffff', 'o': 'f08b2c', 'O': 'c9611a', 'p': 'f7a95a', 'y': 'fbd65a', 'g': '4d9841', 'G': '3c8135', 'l': '62b052', 'd': '2f6b2c', 'P': 'f3a6c8', 'W': 'fde4ef', 'Y': 'ffd84d', 'r': 'e0751f'}


def down(seed, top=.85, bottom=.45): return lambda f, w, h: fur(w, h, DOWN, seed + len(f), top if f != 'bottom' else .3, bottom if f != 'top' else .8, .4)
def orange(seed): return lambda f, w, h: fur(w, h, ORANGE, seed, .9 if f == 'top' else .6, .5, .4)


def build():
    pet = Pet(.52)
    pet.bone('root', None, (0, 0, 0)); pet.bone('body', 'root', (0, 4.5, 1))
    pet.bone('neck', 'body', (0, 7.5, -2), look=.25); pet.bone('head', 'neck', (0, 8.5, -2.5), look=.7)
    pet.bone('beak', 'head', (0, 10.6, -6)); pet.bone('jaw', 'head', (0, 10.4, -6)); pet.bone('lids', 'head', (0, 13.4, -5.5))
    pet.bone('hat', 'head', (0, 15, -2), drag=-.12, lag=.05); pet.bone('flower', 'hat', (1.5, 15.6, -.5))
    pet.bone('tail', 'body', (0, 6.5, 5), rest=(-28, 0, 0), drag=.3, lag=.06)
    for side, s in (('l', -1), ('r', 1)):
        pet.bone('wing_' + side, 'body', (3.5 * s, 7.4, -1)); pet.bone('tip_' + side, 'wing_' + side, (4 * s, 6, 2.5))
        pet.bone('leg_' + side, 'root', (1.7 * s, 3, 1)); pet.bone('foot_' + side, 'leg_' + side, (1.7 * s, .8, .8))

    pet.box('body', (-3.5, 2.5, -4), (7, 6, 9), down(1)); pet.box('body', (-3, 3, -5), (6, 5, 1), down(2)); pet.box('tail', (-2, 5.8, 4.4), (4, 2, 3), down(3)); pet.box('tail', (-1, 6.2, 7), (2, 1, 1), down(4))
    pet.box('neck', (-2.5, 7, -4.5), (5, 3, 5), down(5))
    face = art('''
        .......
        .......
        wk...kw
        kk...kk
        p.....p
        .......
        .......''', INK, fur(7, 7, DOWN, 6, .9, .6, .35))
    side = art('''
        ......
        ......
        k.....
        k.....
        p.....
        ......
        ......''', INK, fur(6, 7, DOWN, 7, .9, .5, .35))
    pet.box('head', (-3.5, 8.4, -5.5), (7, 7, 6), {'front': face, 'side': side, 'top': fur(7, 6, DOWN, 8, .9, .8, .3), 'bottom': fur(7, 6, DOWN, 9, .3, .3), 'back': fur(7, 7, DOWN, 10, .8, .5)})
    pet.box('beak', (-2, 10.2, -8.5), (4, 1.2, 3), {'front': art('oooo', INK), 'top': art('''
        pppp
        poop
        OooO''', INK), 'side': art('oor', INK), 'bottom': flat(4, 3, 'c9611a'), 'back': flat(4, 1, 'c9611a')})
    pet.box('beak', (-1.5, 10.4, -9.2), (3, 1, 1), orange(12)); pet.box('jaw', (-1.5, 9.4, -8), (3, .9, 2.6), lambda f, w, h: fur(w, h, ORANGE[:3], 13, .5, .3))
    pet.box('lids', (-3.5, 11.4, -5.52), (7, 2, 1), {'front': art('''
        yy___yy
        kk___kk''', INK), 'side': art('y\nk', INK)}, .03)
    # the lily pad, with its cut, and a pink flower
    pad = art('''
        __gggg___
        _gllggGg_
        gglgGgggg
        gggGgGggG
        gGgggggGg
        ggGg_gGgg
        ggg___ggG
        _gG___gg_
        __g___g__''', INK)
    pet.box('hat', (-4.5, 15.2, -6.4), (9, .7, 9), {'top': pad, 'bottom': pad[::-1]})
    rim = art('_dGdGGdG_', INK)
    pet.quad('hat', [(4.5, 15.9, -5.4), (-4.5, 15.9, -5.4), (-4.5, 15.2, -5.4), (4.5, 15.2, -5.4)], rim); pet.quad('hat', [(-3.5, 15.9, -5), (-3.5, 15.9, 1.6), (-3.5, 15.2, 1.6), (-3.5, 15.2, -5)], rim[:, 1:8]); pet.quad('hat', [(3.5, 15.9, -5), (3.5, 15.9, 1.6), (3.5, 15.2, 1.6), (3.5, 15.2, -5)], rim[:, 1:8])
    petals = lambda f, w, h: {'top': art('PWP\nWYW\nPWP', INK), 'bottom': flat(w, h, 'f3a6c8')}.get(f, fur(w, h, pal('e886b2', 'f3a6c8', 'fbc9dd'), 15, .9, .3))
    pet.box('flower', (0, 15.9, -2), (3, 1.4, 3), petals); pet.box('flower', (.9, 17, -1.1), (1.2, .8, 1.2), lambda f, w, h: flat(w, h, 'ffd84d'))
    for name, s in (('l', -1), ('r', 1)):
        x = 3.5 if s > 0 else -4.5
        pet.box('wing_' + name, (x, 4, -2.6), (1, 4, 5), down(20 + s)); pet.box('tip_' + name, (x, 4.4, 2.2), (1, 2.6, 2.6), down(23 + s))
        pet.box('leg_' + name, (1.7 * s - .5, .5, .4), (1, 3, 1), orange(26)); pet.box('foot_' + name, (1.7 * s - 1.5, 0, -2.2), (3, .8, 3.4), {'top': art('o_o\nooo\noOo', INK), 'bottom': flat(3, 3, 'c9611a'), 'front': flat(3, 1, 'e0751f'), 'side': flat(3, 1, 'e0751f'), 'back': flat(3, 1, 'e0751f')})
    # Joints that would open when they bend.
    pet.join('tail', 'body', 'front'); pet.join('neck', 'head', 'top')
    for n in 'lr': pet.join('tip_' + n, 'wing_' + n, 'front')
    clips(pet); return pet


def clips(pet):
    lid = lambda p, k: p.lids(k)
    def tuck(p, k=1.0):
        for n, s in (('l', -1), ('r', 1)): p.turn('wing_' + n, z=4 * s * k)

    @pet.clip('idle', 3.6)
    def idle(p, t):
        lid(p, max(bump(t, .2, .25), bump(t, .7, .75), bump(t, .765, .81))); tuck(p); b = wave(t, times=2)
        # Quick little head tilts, held for a moment, the way birds look at things.
        tilt = key(t, (.3, 0), (.33, 1, 'back'), (.5, 1), (.53, -.8, 'back'), (.64, -.8), (.67, 0, 'back'))
        p.size('body', .02 * b, .03 * b, 0).turn('head', z=15 * tilt, y=9 * tilt, x=2 * b).move('neck', y=.15 * b)
        p.turn('tail', y=22 * wave(t, 0, 12) * bump(t, .82, .94)).turn('body', z=2.5 * wave(t, 0, 12) * bump(t, .82, .94)); p.turn('hat', z=-5 * tilt + 2 * wave(t, .1, 2)).turn('flower', z=6 * wave(t, .2, 2))

    @pet.clip('walk', .56, stride=9)
    def walk(p, t):
        lid(p, 0); a = wave(t)
        p.turn('body', z=11 * a, y=-7 * wave(t, .06), x=-2).move('body', x=.9 * a, y=.5 * abs(a)).turn('neck', z=-7 * wave(t, .04), x=6 * wave(t, .1, 2)).move('neck', z=-.8 * wave(t, .1, 2)).turn('head', z=-4 * wave(t, .1), x=-6 * wave(t, .1, 2))
        for n, s, ph in (('l', -1, 0), ('r', 1, .5)):
            up = max(0, wave(t, ph)); p.turn('leg_' + n, x=30 * wave(t, ph + .25)).move('leg_' + n, y=1.7 * up).turn('foot_' + n, x=-30 * wave(t, ph + .25) - 30 * up); p.turn('wing_' + n, z=s * (10 + 7 * wave(t, .1, 2)))
        p.turn('tail', y=20 * wave(t, .15)).turn('hat', z=-9 * wave(t, .16), x=4 * wave(t, .3, 2)).turn('flower', z=-10 * wave(t, .24))

    @pet.clip('run', .34, stride=15)
    def run(p, t):
        # Leaning into it with both wings out, feet slapping.
        lid(p, 0); a = wave(t); p.turn('body', x=-16, z=9 * a, y=-6 * wave(t, .05)).move('body', y=.6 + .8 * abs(a), z=-.6).turn('neck', x=-6 + 5 * wave(t, .1, 2), z=-6 * a).turn('head', x=16 - 4 * wave(t, .1, 2)).turn('jaw', x=-12)
        for n, s, ph in (('l', -1, 0), ('r', 1, .5)):
            up = max(0, wave(t, ph)); p.turn('leg_' + n, x=52 * wave(t, ph + .25)).move('leg_' + n, y=2.4 * up, z=-.4).turn('foot_' + n, x=-34 * wave(t, ph + .25) - 40 * up); f = wave(t, .05, 2)
            p.turn('wing_' + n, z=s * (72 + 30 * f), y=-14 * s).turn('tip_' + n, z=s * (10 + 26 * wave(t, .25, 2)))
        p.turn('tail', x=-10, y=16 * wave(t, .2)).turn('hat', x=14 + 6 * wave(t, .1, 2), z=-8 * wave(t, .15)).turn('flower', x=16 + 10 * wave(t, .2, 2))

    def settle(p, t, sink):
        for n, s in (('l', -1), ('r', 1)): p.move('leg_' + n, y=1.6 - sink * .2, z=-.5).turn('leg_' + n, x=60).turn('foot_' + n, x=-60); p.turn('wing_' + n, z=6 * s)

    @pet.clip('sit', 4.4)
    def sit(p, t):
        b = wave(t, times=2); shut = bump(t, .35, .85, .12); lid(p, max(shut, bump(t, .1, .14))); settle(p, t, 1)
        p.move('body', y=-2.3).size('body', .05 + .02 * b, -.05 + .025 * b, .02).move('neck', y=-.8 - .7 * shut + .1 * b, z=.7).turn('neck', x=-4 * shut).turn('head', x=-7 * shut + 1.5 * b, z=6 * shut, y=14 * shut)
        p.turn('hat', z=-4 * shut + 2 * wave(t, .1)).turn('tail', y=18 * wave(t, 0, 14) * bump(t, .9, .99), x=10)

    @pet.clip('swim', .8, stride=14)
    def swim(p, t):
        lid(p, 0); a = wave(t); p.move('root', y=-2.6 + .25 * wave(t, 0, 2)).turn('body', x=-3 + 2 * wave(t, 0, 2), y=4 * a, z=2 * a).turn('neck', x=4 * wave(t, .1, 2)).move('neck', z=-.4 * wave(t, .1, 2)).turn('head', x=-3 * wave(t, .1, 2)); tuck(p)
        for n, s, ph in (('l', -1, 0), ('r', 1, .5)): p.turn('leg_' + n, x=20 + 44 * wave(t, ph)).turn('foot_' + n, x=-20 + 40 * wave(t, ph + .2))
        p.turn('tail', y=24 * wave(t, .1)).turn('hat', z=3 * wave(t, .1))

    @pet.clip('float', 4)
    def floating(p, t):
        lid(p, max(bump(t, .3, .34), bump(t, .8, .84))); b = wave(t, times=2); p.move('root', y=-2.6 + .4 * b).turn('body', x=2 * wave(t, .1, 2), z=2.5 * wave(t)).turn('head', z=-3 * wave(t), y=16 * key(t, (.1, 0), (.15, 1), (.4, 1), (.45, -1), (.7, -1), (.75, 0))); tuck(p)
        for n, ph in (('l', 0), ('r', .5)): p.turn('leg_' + n, x=14 * wave(t, ph, 2)).turn('foot_' + n, x=12 * wave(t, ph + .2, 2))
        p.turn('tail', y=26 * wave(t, 0, 14) * bump(t, .55, .68)).turn('hat', z=3 * wave(t, .1)).turn('flower', z=5 * wave(t, .15, 2))

    @pet.clip('air', .3)
    def air(p, t):
        # A duckling can not fly, but it does its best.
        lid(p, 0); p.turn('body', x=6).turn('head', x=8).turn('jaw', x=-14); f = wave(t)
        for n, s in (('l', -1), ('r', 1)): p.turn('wing_' + n, z=s * (70 + 48 * f)).turn('tip_' + n, z=s * 30 * wave(t, .22)); p.turn('leg_' + n, x=24 * wave(t, 0 if s > 0 else .5)).turn('foot_' + n, x=-34)
        p.move('hat', y=.5).turn('hat', x=-6 + 4 * f).turn('tail', x=8)

    @pet.clip('trick', 3.4, loop=False)
    def trick(p, t):
        # Shakes itself, winds up, spins in the air; the hat flies off and lands back on its head.
        e = bump(t, 0, .2, .25); shake = wave(t, 0, 26) * e
        crouch = key(t, (.2, 0), (.27, 1, 'out'), (.31, -.3, 'in'), (.35, 0)); land = key(t, (.62, 0), (.655, 1, 'out'), (.72, -.25), (.77, 0)); q = max(crouch, 0) + max(land, 0); s_ = crouch + land
        up = max(0.0, 1 - ((t - .465) / .165) ** 2) if .3 <= t <= .63 else 0.0; spin = 720 * key(t, (.3, 0), (.62, 1, 'smooth'))
        p.turn('body', z=9 * shake).turn('head', z=-14 * shake, x=10 * (up > 0) * up).move('root', y=11 * up).turn('root', y=spin)
        p.move('body', y=-1.7 * q).size('body', .16 * s_, -.2 * s_, .12 * s_).move('neck', y=-1.2 * q); lid(p, max(e > .3, bump(t, .24, .3), bump(t, .63, .7), bump(t, .9, .94)) * 1.0)
        for n, s in (('l', -1), ('r', 1)):
            fly = bump(t, .3, .64, .15); p.turn('wing_' + n, z=s * (8 + 30 * e * abs(shake) + fly * (82 + 40 * wave(t, 0, 16)) - 14 * max(crouch, 0))).turn('tip_' + n, z=s * fly * 24 * wave(t, .2, 16)); p.turn('leg_' + n, x=22 * q + 26 * up * wave(t, .5 * (s > 0), 8)).turn('foot_' + n, x=-22 * q - 30 * up)
        hat = 9 * max(0.0, 1 - ((t - .56) / .2) ** 2) if .36 <= t <= .76 else 0.0; squash = bump(t, .755, .84, .3)
        p.move('hat', y=hat).turn('hat', y=-spin, z=12 * wave(t, 0, 5) * (hat > 0) * min(1, hat / 4) + 6 * wave(t, 0, 20) * squash, x=9 * wave(t, .3, 5) * min(1, hat / 4)).move('head', y=-.7 * squash)
        p.turn('jaw', x=-22 * bump(t, .4, .6) - 24 * bump(t, .84, .9) - 24 * bump(t, .91, .97)).turn('head', x=9 * bump(t, .82, .98)).turn('tail', y=26 * shake + 24 * wave(t, 0, 20) * bump(t, .8, 1)); p.turn('flower', z=14 * shake)

    @pet.clip('happy', 1.5, loop=False)
    def happy(p, t):
        e = bump(t, 0, 1, .12); hop = 3 * abs(wave(t, 0, 1.5)) * e; q = max(0, 1 - hop) * e; lid(p, bump(t, .08, .92, .1))
        p.move('root', y=hop).size('body', .07 * q, -.1 * q, .05 * q).turn('body', z=8 * wave(t, 0, 3) * e).turn('head', x=12 * e, z=-10 * wave(t, .1, 3) * e).turn('jaw', x=-22 * max(0, wave(t, 0, 4)) * e)
        for n, s in (('l', -1), ('r', 1)): p.turn('wing_' + n, z=s * e * (58 + 40 * wave(t, 0, 7))).turn('tip_' + n, z=s * e * 24 * wave(t, .2, 7)); p.turn('foot_' + n, x=-24 * min(1, hop))
        p.turn('tail', y=30 * wave(t, 0, 8) * e).turn('hat', z=8 * wave(t, .2, 3) * e).turn('flower', z=-12 * wave(t, .3, 3) * e)

    @pet.clip('dive', 2.6, loop=False)
    def dive(p, t):
        # Tips over to look for food: tail up, head under, feet going.
        import math
        tip = key(t, (.08, 0), (.28, 1, 'back'), (.7, 1), (.86, 0)); a = math.radians(-92 * tip); c = (4.4, 1); shake = wave(t, 0, 24) * bump(t, .84, 1, .3); under = bump(t, .24, .76, .15)
        p.turn('root', x=math.degrees(a)).move('root', y=c[0] - (c[0] * math.cos(a) - c[1] * math.sin(a)) - 2.6 - 1.4 * tip + .3 * wave(t, 0, 5) * under, z=c[1] - (c[0] * math.sin(a) + c[1] * math.cos(a)))
        lid(p, max(bump(t, .16, .8, .1), bump(t, .9, .97))); tuck(p); p.turn('neck', x=-16 * tip).move('neck', y=.9 * tip).turn('head', x=14 * wave(t, 0, 5) * under, z=16 * shake).turn('jaw', x=-18 * max(0, wave(t, 0, 6)) * under)
        for n, ph in (('l', 0), ('r', .5)): p.turn('leg_' + n, x=30 * tip + 40 * wave(t, ph, 7) * under).turn('foot_' + n, x=30 * wave(t, ph + .2, 7) * under)
        p.turn('tail', x=-24 * tip, y=30 * wave(t, 0, 12) * under + 20 * shake).turn('hat', z=-12 * shake).turn('flower', z=14 * shake)
