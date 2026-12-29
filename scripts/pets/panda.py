"""Red Panda: a fluffy ringed tail and a very serious attempt at looking dangerous."""
from kit import Pet, art, bump, flat, fur, key, pal, rgb, wave
import numpy as np

RUST = pal('8f3a1c', 'a84a22', 'bf5a29', 'd06c33', 'de8142')
SOOT = pal('2a1613', '35201a', '432a21')
SNOW = pal('d9c8b4', 'eadfce', 'f7f0e4')
PALE = pal('cf8f56', 'dda56b', 'e9ba85')
RING = pal('8a3c20', '9c4724', 'ab5229')
INK = {'k': '120c0b', 'w': 'ffffff', 'W': 'f7f0e4', 'c': 'eadfce', 'd': '7d3018', 'r': 'bf5a29', 'n': '1b1210', 'p': 'c4766a', 's': '35201a'}


def back(seed): return lambda f, w, h: fur(w, h, SOOT if f == 'bottom' else RUST, seed + len(f), .8, .7 if f == 'top' else .35, .45)
def sock(seed): return lambda f, w, h: fur(w, h, SOOT, seed, .9, .3, .5)


def ringed(seed, start, tip=False):
    """Light and dark bands that go all the way round the tail."""
    def paint(f, w, h):
        light, dark = fur(w, h, PALE, seed, .9, .5, .5), fur(w, h, RING, seed + 1, .7, .3, .5)
        if f in ('front', 'back'): return fur(w, h, SOOT, seed, .8, .4) if tip and f == 'back' else light
        z = (np.arange(w)[None, :].repeat(h, 0) if f == 'side' else np.arange(h)[:, None].repeat(w, 1)) + start
        out = np.where((z // 2 % 2 == 0)[..., None], light, dark)
        return np.where((z - start >= (w if f == 'side' else h) - 2)[..., None], fur(w, h, SOOT, seed, .8, .4), out).astype(np.uint8) if tip else out
    return paint


def build():
    pet = Pet(.56)
    pet.bone('root', None, (0, 0, 0)); pet.bone('hip', 'root', (0, 6, 4)); pet.bone('chest', 'hip', (0, 6.5, 0))
    pet.bone('neck', 'chest', (0, 8, -5), look=.3); pet.bone('head', 'neck', (0, 9, -6.5), look=.6); pet.bone('jaw', 'head', (0, 7.4, -11.5)); pet.bone('lids', 'head', (0, 10.6, -12))
    for n, s in (('l', -1), ('r', 1)):
        pet.bone('ear_' + n, 'head', (3 * s, 12.2, -8), rest=(0, 0, -12 * s)); pet.bone('arm_' + n, 'chest', (2.2 * s, 5, -3.8)); pet.bone('paw_' + n, 'arm_' + n, (2.2 * s, 1.6, -3.8)); pet.bone('leg_' + n, 'hip', (2.4 * s, 5, 5)); pet.bone('foot_' + n, 'leg_' + n, (2.4 * s, 1.2, 5.4))
    pet.bone('tail1', 'hip', (0, 7.4, 6.5), rest=(16, 0, 0), drag=.35, lag=.08); pet.bone('tail2', 'tail1', (0, 7.2, 12), rest=(4, 0, 0), drag=.45, lag=.16); pet.bone('tail3', 'tail2', (0, 7.2, 17), rest=(-16, 0, 0), drag=.5, lag=.24)

    pet.box('hip', (-3.5, 3.4, 0), (7, 6, 7), back(1)); pet.box('chest', (-3, 3.6, -6), (6, 5.6, 7), back(2)); pet.box('neck', (-2.5, 6, -7.5), (5, 4, 3), back(3))
    face = art('''
        ..r..r..
        .WW..WW.
        Wkk..kkW
        Wkk..kkW
        WWd..dWW
        cWdccdWc''', INK, fur(8, 6, RUST, 5, .85, .6, .3))
    side = art('''
        ......
        W.....
        W.....
        W.....
        WWd...
        cWWd..''', INK, fur(6, 6, RUST, 6, .85, .45, .4))
    pet.box('head', (-4, 6.6, -12), (8, 6, 6), {'front': face, 'side': side, 'top': fur(8, 6, RUST, 7, .9, .75), 'bottom': fur(8, 6, SOOT, 8, .7, .7), 'back': fur(8, 6, RUST, 9, .8, .4)})
    pet.box('head', (-2, 6.9, -13.8), (4, 2.6, 2), {'front': art('WnnW\nWnnW\nccpc', INK), 'side': art('WW\nWc\nWc', INK), 'top': art('WWWW\nWnnW', INK), 'bottom': flat(4, 2, 'eadfce')})
    pet.box('jaw', (-1.5, 6.2, -13.4), (3, .9, 3), lambda f, w, h: fur(w, h, SNOW, 10, .5, .2)); pet.box('jaw', (-.6, 7, -13.2), (1.2, .2, 2.4), {'top': flat(1, 2, 'd97a78')})
    pet.box('lids', (-4, 8.6, -12.02), (8, 2, 1), {'front': art('_WW__WW_\n_kk__kk_', INK)}, .03)
    for n, s in (('l', -1), ('r', 1)):
        ear = art('WWW\nWsW\nWsW', INK); pet.box('ear_' + n, (3 * s - 1.5, 11.8, -8.6), (3, 3, 1.2), {'front': ear, 'back': fur(3, 3, RUST, 11, .9, .4), 'side': flat(1, 3, 'eadfce'), 'top': flat(3, 1, 'f7f0e4'), 'bottom': flat(3, 1, '35201a')})
        pet.box('arm_' + n, (2.2 * s - 1.5, 1, -5.3), (3, 4.6, 3), sock(12 + s)); pet.box('paw_' + n, (2.2 * s - 1.5, 0, -6), (3, 1.4, 3.8), sock(14 + s), .03)
        pet.box('leg_' + n, (2.4 * s - 1.5, 1, 3.2), (3, 5, 4), sock(16 + s)); pet.box('foot_' + n, (2.4 * s - 1.5, 0, 2.4), (3, 1.4, 5), sock(18 + s), .03)
    pet.box('tail1', (-2, 5.3, 6), (4, 4, 6), ringed(20, 0)); pet.box('tail2', (-2.5, 4.8, 11.5), (5, 5, 6), ringed(22, 2)); pet.box('tail3', (-2, 5.2, 17), (4, 4, 6), ringed(24, 0, True))
    # Joints that would open when they bend.
    pet.join('tail1', 'hip', 'front'); pet.join('tail1', 'tail2', 'back'); pet.join('tail3', 'tail2', 'front'); pet.join('chest', 'hip', 'back')
    for n in 'lr': pet.join('leg_' + n, 'foot_' + n, 'bottom'); pet.join('arm_' + n, 'paw_' + n, 'bottom')
    clips(pet); return pet


def clips(pet):
    lid = lambda p, k: p.lids(k); TAIL = ('tail1', 'tail2', 'tail3'); LEGS = (('arm_l', 0), ('leg_r', .05), ('arm_r', .5), ('leg_l', .55)); foot = lambda b: b.replace('arm', 'paw').replace('leg', 'foot')

    @pet.clip('idle', 4)
    def idle(p, t):
        lid(p, max(bump(t, .15, .19), bump(t, .62, .66), bump(t, .675, .715))); b = wave(t, times=2)
        p.size('chest', .02 * b, .025 * b, 0).turn('head', x=2 * wave(t, .1, 2), z=8 * bump(t, .3, .55)).turn('ear_l', z=14 * bump(t, .4, .44) + 9 * bump(t, .45, .5)).turn('ear_r', z=-14 * bump(t, .78, .84))
        for i, n in enumerate(TAIL): p.turn(n, y=(8 + 6 * i) * wave(t, .13 * i), x=-3 * wave(t, .1 * i, 2))

    @pet.clip('walk', .68, stride=16)
    def walk(p, t):
        lid(p, 0)
        for b, ph in LEGS: s = wave(t, ph); up = max(0, wave(t, ph - .25)); p.turn(b, x=30 * s).move(b, y=1.0 * up).turn(foot(b), x=-22 * s - 26 * up)
        p.move('hip', y=.35 * wave(t, .1, 2)).turn('hip', y=5 * wave(t, .05), z=4 * wave(t)).turn('chest', y=-8 * wave(t, .05), z=-5 * wave(t)).turn('neck', x=-2 * wave(t, .1, 2)).turn('head', y=3 * wave(t, .1), z=2 * wave(t, .1), x=2 * wave(t, .2, 2))
        for i, n in enumerate(TAIL): p.turn(n, y=(8 + 5 * i) * wave(t, .2 + .13 * i), x=4 * wave(t, .15 + .1 * i, 2))
        p.turn('ear_l', x=-7 * wave(t, .2, 2)).turn('ear_r', x=-7 * wave(t, .2, 2))

    @pet.clip('run', .44, stride=30)
    def run(p, t):
        lid(p, 0); a = wave(t); p.move('root', y=1.3 + 1.6 * wave(t, .3)).turn('root', x=6 * wave(t, .1)).turn('hip', x=16 * a).turn('chest', x=-24 * a).turn('neck', x=7 * wave(t, .03)).turn('head', x=5 * wave(t, -.04))
        for n, d in (('l', 0), ('r', .07)): p.turn('arm_' + n, x=52 * wave(t, .54 + d) + 4).turn('paw_' + n, x=-34 * wave(t, .62 + d)).turn('leg_' + n, x=52 * wave(t, .02 + d) - 10).turn('foot_' + n, x=30 * wave(t, .16 + d))
        for i, n in enumerate(TAIL): p.turn(n, x=-14 * (i == 0) + (15 + 4 * i) * wave(t, .3 + .13 * i))
        p.turn('ear_l', x=-26 + 8 * a).turn('ear_r', x=-26 + 8 * a)

    @pet.clip('sit', 5)
    def sit(p, t):
        # On its rump with the tail round its feet, washing a paw now and then.
        b = wave(t, times=2); lick = bump(t, .42, .8, .16); lid(p, max(bump(t, .1, .14), bump(t, .5, .76, .15)))
        p.move('hip', y=-2.7, z=.6).turn('hip', x=25).turn('chest', x=9, z=0).size('chest', .02 * b, .02 * b, 0).turn('neck', x=-14 - 4 * lick).turn('head', x=-17 + 1.5 * b - 6 * lick + 5 * lick * wave(t, 0, 14), z=6 * wave(t) * (1 - lick) - 8 * lick)
        for n, s in (('l', -1), ('r', 1)):
            p.move('arm_' + n, y=-1.1, z=.3).turn('arm_' + n, x=-34).turn('paw_' + n, x=0); p.turn('leg_' + n, x=42, y=-12 * s).move('leg_' + n, y=-.6, z=-1.6, x=.5 * s).turn('foot_' + n, x=-67)
        p.turn('arm_r', x=92 * lick + 8 * lick * wave(t, 0, 14), y=22 * lick).turn('paw_r', x=24 * lick).move('arm_r', y=1.2 * lick)
        p.turn('tail1', x=-20, y=48 + 2 * wave(t)).turn('tail2', y=52 + 3 * wave(t, .1), x=2).turn('tail3', y=44 + 6 * wave(t, .2) + 14 * bump(t, .2, .3), x=2).turn('ear_l', z=16 * bump(t, .28, .33))

    @pet.clip('swim', .8, stride=20)
    def swim(p, t):
        lid(p, 0); p.move('root', y=-4.4 + .4 * wave(t, 0, 2)).turn('hip', x=8, y=4 * wave(t)).turn('chest', y=-7 * wave(t, .06)).turn('neck', x=8).turn('head', x=-10)
        for b, ph in LEGS: p.turn(b, x=20 + 46 * wave(t, ph)).turn(foot(b), x=-20 + 24 * wave(t, ph + .2))
        for i, n in enumerate(TAIL): p.turn(n, y=(10 + 6 * i) * wave(t, .2 + .13 * i), x=-10 * (i == 0))

    @pet.clip('air', .8)
    def air(p, t):
        lid(p, 0); p.turn('hip', x=6).turn('chest', x=6)
        for n, s in (('l', -1), ('r', 1)): p.turn('arm_' + n, x=46 + 5 * wave(t, 0, 2), z=12 * s).turn('leg_' + n, x=-44 + 5 * wave(t, .3, 2), z=8 * s)
        for i, n in enumerate(TAIL): p.turn(n, x=-10 + 6 * wave(t, .1 * i))
        p.turn('ear_l', x=-14).turn('ear_r', x=-14)

    @pet.clip('trick', 5, loop=False)
    def trick(p, t):
        # Stands up, throws both arms in the air and holds it. Then it falls over backwards.
        up = key(t, (0, 0), (.06, -.1), (.13, 1.08, 'out'), (.17, 1), (.62, 1), (.94, 1), (.99, 0)); down = key(t, (.62, 0), (.72, 1, 'in'), (.9, 1), (.96, 0)); boo = key(t, (.13, 0), (.2, 1, 'back'), (.6, 1), (.66, .5), (.74, 0)); sway = wave(t, 0, 5) * bump(t, .2, .64, .2); tip = key(t, (.55, 0), (.6, -5), (.72, 16, 'in'), (.75, 11), (.78, 13), (.9, 13), (.96, 0)); hit = bump(t, .715, .775, .35)
        lid(p, max(bump(t, .02, .06), hit, bump(t, .8, .83), bump(t, .84, .87)))
        p.turn('hip', x=58 * up + tip - 20 * down, z=5 * sway).move('hip', y=1.4 * up - 5.2 * down, z=2.2 * up + 1.6 * down).turn('chest', x=22 * up - 8 * down, z=4 * sway).turn('neck', x=-36 * up + 6 * down).turn('head', x=-38 * up - tip + 16 * down + 6 * boo, z=-7 * sway + 16 * wave(t, 0, 16) * bump(t, .79, .89), y=10 * wave(t, .1, 5) * bump(t, .2, .64, .2))
        for n, s in (('l', -1), ('r', 1)):
            p.turn('leg_' + n, x=-58 * up - tip + 20 * down + 78 * down, y=-14 * s * down, z=-5 * sway).move('leg_' + n, y=-1.2 * up + 1.2 * down).turn('foot_' + n, x=-6 * down + 10 * wave(t, .5 * (s > 0), 16) * bump(t, .79, .89))
            p.turn('arm_' + n, x=up * (24 + 10 * wave(t, 0, 10) * boo) + 50 * boo - 30 * down, y=-s * (44 * boo + 14 * bump(t, .62, .74))).turn('paw_' + n, x=-10 * boo + 16 * wave(t, .1, 10) * boo)
        p.turn('jaw', x=-26 * bump(t, .2, .56, .1) - 14 * bump(t, .66, .74)).turn('tail1', x=-58 * up - tip + 30 * down, y=10 * wave(t, 0, 5) * up).turn('tail2', y=16 * wave(t, .1, 5) * up).turn('tail3', y=22 * wave(t, .2, 5) * up).turn('ear_l', x=-20 * boo).turn('ear_r', x=-20 * boo).size('hip', .06 * hit, -.08 * hit, .04 * hit)

    @pet.clip('happy', 1.6, loop=False)
    def happy(p, t):
        e = bump(t, 0, 1, .12); hop = 3.6 * abs(wave(t, 0, 1)) ** .8 * e; q = max(0, 1 - hop / 1.4) * e; lid(p, bump(t, .1, .9, .1))
        p.move('root', y=hop).turn('hip', z=7 * wave(t, 0, 3) * e).size('hip', .05 * q, -.08 * q, .03 * q).turn('chest', x=8 * e, y=-10 * wave(t, .1, 3) * e).turn('head', x=12 * e, z=12 * wave(t, .2, 3) * e).turn('jaw', x=-16 * e)
        for n in 'lr': p.turn('arm_' + n, x=28 * min(1, hop / 3)).turn('leg_' + n, x=-30 * min(1, hop / 3))
        for i, n in enumerate(TAIL): p.turn(n, y=(18 + 8 * i) * wave(t, .1 * i, 4) * e, x=-10 * e)
