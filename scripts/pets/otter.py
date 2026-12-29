"""River Otter: a long, low swimmer with a river-blue bandana and a pebble it likes to juggle."""
from kit import Pet, art, bump, flat, fur, key, pal, wave

BROWN = pal('5e3d28', '6f4a30', '80573a', '926545', 'a37451')
CREAM = pal('cdae88', 'dcbf99', 'e8cfab', 'f1ddbe')
DARK = pal('4a2f1f', '573827', '654330')
BLUE = pal('2b5f93', '3673ad', '478ac9', '62a1da')
STONE = pal('7d8489', '949b9f', 'aeb4b6', 'c6caca')
INK = {'k': '16100d', 'w': 'f4f6f5', 'n': '1d1311', 'p': 'b57a72', 'c': 'e2c7a2', 'C': 'f1ddbe', 'd': '6f4a30', 'b': '478ac9', 'B': '62a1da', 'v': '2b5f93'}


def coat(seed, belly=True):
    """Brown on top, cream underneath, with a ragged line between them on the sides."""
    def paint(face, w, h):
        if face == 'bottom' and belly: return fur(w, h, CREAM, seed, .7, .6)
        a = fur(w, h, BROWN, seed + len(face), .8 if face == 'top' else .7, .7 if face == 'top' else .3)
        if belly and face in ('side', 'front', 'back') and h > 3:
            c = fur(w, h, CREAM, seed + 9, .7, .5)
            for x in range(w):
                rows = 1 + ((x * 7 + seed) % 3 == 0); a[h - rows:, x] = c[h - rows:, x]
        return a
    return paint


def build():
    pet = Pet(.6)
    pet.bone('root', None, (0, 0, 0))
    pet.bone('hip', 'root', (0, 4, 5))
    pet.bone('chest', 'hip', (0, 5, 1))
    pet.bone('neck', 'chest', (0, 6.5, -6), look=.3)
    pet.bone('head', 'neck', (0, 7.5, -8.5), look=.6)
    pet.bone('jaw', 'head', (0, 5.5, -14))
    pet.bone('lids', 'head', (0, 10.2, -14.5))
    for side, s in (('l', -1), ('r', 1)):
        pet.bone('ear_' + side, 'head', (3.6 * s, 10.6, -10))
        pet.bone('arm_' + side, 'chest', (2.4 * s, 4, -4))
        pet.bone('paw_' + side, 'arm_' + side, (2.4 * s, 1.2, -4))
        pet.bone('leg_' + side, 'hip', (2.8 * s, 3.6, 5.5))
        pet.bone('foot_' + side, 'leg_' + side, (2.8 * s, 1, 6))
    pet.bone('tail1', 'hip', (0, 5.5, 8), rest=(20, 0, 0), drag=.35, lag=.07)
    pet.bone('tail2', 'tail1', (0, 5.3, 13), rest=(-2, 0, 0), drag=.4, lag=.14)
    pet.bone('tail3', 'tail2', (0, 5.2, 18), rest=(-12, 0, 0), drag=.45, lag=.21)
    pet.bone('knot', 'neck', (0, 5.2, -8.4))
    pet.bone('pebble', 'root', (0, 1, 0))  # not on the chest, so it flies straight up while the otter leans

    # body
    pet.box('hip', (-3.5, 2, 0), (7, 6, 8), coat(1))
    pet.box('chest', (-3, 2.6, -7), (6, 5, 8), coat(2))
    pet.box('neck', (-2.5, 4.5, -9), (5, 4, 4), coat(3))
    # the bandana: a band round the neck and a corner hanging in front
    band = lambda f, w, h: fur(w, h, BLUE, 4, .7, .45, .35)
    pet.box('neck', (-3, 4, -8), (6, 5, 2), band, .15)
    bib = art('''
        bbBbb
        bBwbb
        _bbb_
        __v__''', INK)
    pet.quad('knot', [(2.5, 5.4, -8.6), (-2.5, 5.4, -8.6), (-2.5, 1.6, -9.2), (2.5, 1.6, -9.2)], bib)

    # head: eyes wide apart, a broad cream muzzle and a big nose
    face = art('''
        ........
        wk....kw
        kk....kk
        c......c
        cc....cc
        cccccccc''', INK, fur(8, 6, BROWN, 11, .8, .55, .3))
    cheek = art('''
        .......
        .......
        .......
        c......
        cc.....
        cccc...''', INK, fur(7, 6, BROWN, 12, .8, .4, .4))
    pet.box('head', (-4, 5.2, -14.5), (8, 6, 7), {'front': face, 'side': cheek, 'top': fur(8, 7, BROWN, 13, .85, .75, .4), 'bottom': fur(8, 7, CREAM, 14, .6, .6), 'back': fur(8, 6, BROWN, 15, .7, .4)})
    muzzle = art('''
        CnnC
        cnnc
        CccC''', INK)
    pet.box('head', (-2, 5.6, -16.5), (4, 2.6, 2), {'front': muzzle, 'side': art('''
        Cc
        cd
        Cc''', INK), 'top': art('''
        CCCC
        CnnC''', INK), 'bottom': fur(4, 2, CREAM, 16)})
    pet.box('jaw', (-1.5, 4.9, -16), (3, 1, 3), lambda f, w, h: fur(w, h, CREAM, 17, .4, .3))
    pet.box('lids', (-4, 8.2, -14.52), (8, 2, 1), {'front': art('''
        dd____dd
        kk____kk''', INK)}, .03)
    whisk = art('''
        w_w
        _w_''', {'w': 'f7ecd8'})
    for s in (-1, 1): pet.quad('head', [(2 * s, 7.6, -15.6), (5 * s, 7.9, -15), (5 * s, 5.9, -15), (2 * s, 5.6, -15.6)], whisk)
    for side, s in (('l', -1), ('r', 1)):
        pet.box('ear_' + side, (3.6 * s - 1, 9.8, -10.5), (2, 2, 1), {'front': art('dd\ndp', {'d': '80573a', 'p': 'd59a8d'}), 'side': fur(1, 2, BROWN, 18), 'top': fur(2, 1, BROWN, 19), 'back': fur(2, 2, BROWN, 20), 'bottom': fur(2, 1, BROWN, 19)})
        leg = lambda f, w, h: fur(w, h, DARK if f != 'top' else BROWN, 21 + (s > 0), .9, .3)
        pet.box('arm_' + side, (2.4 * s - 1.5, .8, -5.5), (3, 4, 3), leg)
        pet.box('paw_' + side, (2.4 * s - 1.5, 0, -6.7), (3, 1, 4), leg, .02)
        pet.box('leg_' + side, (2.8 * s - 1.5, .8, 4), (3, 4, 4), leg)
        pet.box('foot_' + side, (2.8 * s - 2, 0, 3), (4, 1, 5), leg, .02)
    # a thick tail that thins out
    tail = lambda seed: (lambda f, w, h: fur(w, h, BROWN, seed, .7, .35))
    pet.box('tail1', (-2, 3.6, 7.5), (4, 3.4, 6), tail(31)); pet.box('tail2', (-1.5, 4, 13), (3, 2.6, 5.5), tail(32)); pet.box('tail3', (-1, 4.4, 18), (2, 1.8, 5), tail(33))
    pet.box('pebble', (-1.5, 0, -1.5), (3, 2, 3), lambda f, w, h: fur(w, h, STONE, 41, .8, .3))
    # Joints that would open when they bend.
    pet.join('tail1', 'hip', 'front'); pet.join('tail2', 'tail1', 'front'); pet.join('tail3', 'tail2', 'front'); pet.join('chest', 'hip', 'back')
    for n in 'lr': pet.join('leg_' + n, 'foot_' + n, 'bottom')
    clips(pet)
    return pet


def clips(pet):
    def blink(p, t, *at):
        shut = max(bump(t, a, a + .035, .35) for a in at); p.lids(shut)
        return shut

    def hide(p): p.size('pebble', -1)

    @pet.clip('idle', 4)
    def idle(p, t):
        hide(p); blink(p, t, .22, .61, .665)
        b = wave(t, times=2); p.size('chest', .02 * b, .025 * b, 0).move('chest', y=.12 * b)
        p.turn('head', x=2 * wave(t, .1, 2), z=5 * bump(t, .3, .58)).turn('neck', x=1.5 * b)
        p.turn('ear_l', z=-16 * bump(t, .4, .46) - 10 * bump(t, .47, .53)).turn('ear_r', z=14 * bump(t, .8, .86))
        for i, n in enumerate(('tail1', 'tail2', 'tail3')): p.turn(n, y=(6 + 5 * i) * wave(t, .12 * i), x=2 * wave(t, .2 + .1 * i, 2))
        p.turn('knot', x=3 * wave(t, .3, 2)); p.turn('jaw', x=-6 * bump(t, .32, .4))

    @pet.clip('walk', .72, stride=17)
    def walk(p, t):
        hide(p); p.lids(0)
        # Its back sways from side to side while it trots.
        for bone, phase, reach in (('arm_l', 0, 32), ('leg_r', .06, 30), ('arm_r', .5, 32), ('leg_l', .56, 30)):
            s = wave(t, phase); lift = max(0, wave(t, phase - .25)); p.turn(bone, x=reach * s).move(bone, y=1.1 * lift)
            p.turn(bone.replace('arm', 'paw').replace('leg', 'foot'), x=-reach * .7 * s - 24 * lift)
        p.move('hip', y=.35 * wave(t, .1, 2), x=.35 * wave(t)).turn('hip', y=7 * wave(t, .05), z=3 * wave(t)).turn('chest', y=-12 * wave(t, .05), z=-3 * wave(t), x=2 * wave(t, 0, 2))
        p.turn('neck', y=4 * wave(t, .1), x=-2 * wave(t, .1, 2)).turn('head', y=4 * wave(t, .14), z=2 * wave(t, .2))
        for i, n in enumerate(('tail1', 'tail2', 'tail3')): p.turn(n, y=(9 + 6 * i) * wave(t, .22 + .14 * i))
        p.turn('ear_l', x=-6 * wave(t, .2, 2)).turn('ear_r', x=-6 * wave(t, .2, 2)).turn('knot', x=8 * wave(t, .3, 2), z=5 * wave(t, .2))

    @pet.clip('run', .46, stride=30)
    def run(p, t):
        # Otters bound: the back folds, both hind feet land, then it stretches out.
        hide(p); p.lids(0); a = wave(t)
        p.move('root', y=1.4 + 1.6 * wave(t, .3)).turn('root', x=7 * wave(t, .1))
        p.turn('hip', x=20 * a).turn('chest', x=-30 * a).turn('neck', x=10 * wave(t, .03)).turn('head', x=6 * wave(t, -.04))
        p.size('chest', 0, -.03 * a, .07 * a)
        for side, d in (('l', 0), ('r', .06)):
            p.turn('arm_' + side, x=52 * wave(t, .54 + d) + 6).turn('paw_' + side, x=-34 * wave(t, .62 + d))
            p.turn('leg_' + side, x=54 * wave(t, .02 + d) - 14).turn('foot_' + side, x=34 * wave(t, .16 + d))
        for i, n in enumerate(('tail1', 'tail2', 'tail3')): p.turn(n, x=(16 + 3 * i) * wave(t, .3 + .12 * i))
        p.turn('ear_l', x=-22 + 8 * a, z=-8).turn('ear_r', x=-22 + 8 * a, z=8).turn('knot', x=-26 + 14 * wave(t, .3))

    @pet.clip('sit', 5)
    def sit(p, t):
        # Flat on its belly with the chin on its paws, breathing slowly.
        hide(p); b = wave(t, times=2); shut = max(blink(p, t, .1), bump(t, .45, .8, .12)); p.lids(shut)
        p.move('hip', y=-1.9).turn('hip', x=2).turn('chest', x=-3, y=5).size('hip', .025 * b, .03 * b, 0)
        p.turn('neck', x=-20, y=6).turn('head', x=17 + 1.5 * b, z=7 + 2 * wave(t))
        for side, s in (('l', -1), ('r', 1)):
            p.move('arm_' + side, y=1.6, z=-1).turn('arm_' + side, x=66, y=-10 * s).turn('paw_' + side, x=-66)
            p.move('leg_' + side, y=1.7, x=.8 * s).turn('leg_' + side, x=-50, y=24 * s).turn('foot_' + side, x=48)
        p.turn('tail1', x=9, y=16 + 3 * wave(t)).turn('tail2', y=20 + 4 * wave(t, .1), x=-4).turn('tail3', y=22 + 9 * wave(t, .2) + 18 * bump(t, .3, .4), x=-6)
        p.turn('ear_r', z=16 * bump(t, .86, .92)).turn('knot', x=24)

    @pet.clip('swim', .9, stride=26)
    def swim(p, t):
        hide(p); p.lids(0); p.move('root', y=-3.4 + .4 * wave(t, 0, 2))
        p.turn('hip', y=8 * wave(t), x=2).turn('chest', y=-12 * wave(t, .06), x=3).turn('neck', x=14, y=4 * wave(t, .1)).turn('head', x=-6, y=5 * wave(t, .14))
        for side, s in (('l', -1), ('r', 1)):
            p.turn('arm_' + side, x=-50 + 34 * wave(t, .25 if s > 0 else .75), z=10 * s).turn('leg_' + side, x=-56 + 30 * wave(t, .75 if s > 0 else .25)).turn('foot_' + side, x=-26)
        for i, n in enumerate(('tail1', 'tail2', 'tail3')): p.turn(n, y=(18 + 8 * i) * wave(t, .22 + .14 * i))
        p.turn('knot', x=-30 + 10 * wave(t, .2, 2))

    @pet.clip('float', 4)
    def floating(p, t):
        # On its back, pebble on its belly.
        b = wave(t, times=2); p.lids(bump(t, .5, .85, .12))
        p.turn('root', z=180, y=4 * wave(t)).move('root', y=6.2 + .35 * b); p.turn('hip', x=-3 + 1.5 * b).turn('chest', x=-6)
        p.turn('neck', x=-24).turn('head', x=-20 + 2 * b, z=5 * wave(t))
        for side, s in (('l', -1), ('r', 1)):
            p.turn('arm_' + side, x=-34 + 5 * wave(t, .1, 2), z=-20 * s).turn('leg_' + side, x=-46 + 10 * wave(t, .5 * (s > 0), 2), y=14 * s).turn('foot_' + side, x=-20)
        p.move('pebble', y=1.6, z=-2.6).turn('pebble', y=20 * wave(t))
        for i, n in enumerate(('tail1', 'tail2', 'tail3')): p.turn(n, y=(8 + 5 * i) * wave(t, .1 + .12 * i), x=8)

    @pet.clip('air', .8)
    def air(p, t):
        hide(p); p.lids(0); p.turn('hip', x=6).turn('chest', x=8).turn('head', x=-4)
        for side, s in (('l', -1), ('r', 1)): p.turn('arm_' + side, x=48 + 5 * wave(t, 0, 2), z=8 * s).turn('leg_' + side, x=-50 + 5 * wave(t, .3, 2), z=6 * s).turn('foot_' + side, x=-20)
        for i, n in enumerate(('tail1', 'tail2', 'tail3')): p.turn(n, x=8 + 6 * wave(t, .1 * i))
        p.turn('ear_l', z=-14).turn('ear_r', z=14).turn('knot', x=-30 + 10 * wave(t, 0, 2))

    def upright(p, up, lean=0.0):
        """Sat on its tail with the front half up. up runs from 0 to 1."""
        p.turn('hip', x=44 * up + lean).move('hip', y=-.7 * up, z=1.6 * up).turn('chest', x=24 * up).turn('neck', x=-30 * up).turn('head', x=-30 * up)
        for side in 'lr': p.turn('leg_' + side, x=-44 * up - lean + 12 * up).move('leg_' + side, y=.4 * up, z=-1.4 * up).turn('foot_' + side, x=-12 * up)
        p.turn('tail1', x=-40 * up - lean).turn('tail2', x=6 * up).turn('tail3', x=8 * up); p.turn('knot', x=-46 * up)

    @pet.clip('trick', 5.2, loop=False)
    def trick(p, t):
        # Sits up, digs out its pebble and tosses it from paw to paw, then one high throw onto the nose.
        up = key(t, (0, 0), (.035, -.08), (.12, 1.06), (.16, 1), (.88, 1), (.915, 1.05), (.97, 0, 'in'), (1, 0))
        upright(p, up, 2 * wave(t, 0, 5) * up); blink(p, t, .19, .8)
        x = y = z = 0.0; throws = [(.24, .32, -1, 1), (.33, .41, 1, -1), (.42, .50, -1, 1), (.51, .59, 1, -1)]
        side = -1.0
        for a, b, start, end in throws:
            if t >= a: u = min(1, (t - a) / (b - a)); side = start + (end - start) * u; y = 6.5 * 4 * u * (1 - u) if t < b else 0.0
        if t >= .62:  # the high one, straight up, caught on the nose and balanced there
            side = key(t, (.62, side), (.68, 0)); y = key(t, (.62, 0), (.68, 15, 'out'), (.74, 7.4, 'in')) if t < .74 else 7.4 + 1.2 * abs(wave(t - .74, 0, 9)) * max(0, 1 - (t - .74) / .05)
            if t > .82: y = key(t, (.82, 7.4), (.86, 0, 'in'))
        nose = bump(t, .72, .84, .15)
        p.move('pebble', x=2.3 * side + .5 * nose * wave(t, 0, 14), y=13.2 + .4 * nose + y, z=-6.2 + 1.8 * nose).turn('pebble', x=(y * 38) * (1 - nose), z=side * 40)
        p.size('pebble', key(t, (0, -1), (.17, -1), (.215, .12, 'out'), (.235, 0), (.875, 0), (.905, -1)))
        for name, s in (('l', -1), ('r', 1)):
            near = max(0, 1 - abs(side - s)) * (1 if y < 5 else .3)
            p.turn('arm_' + name, x=up * (14 + 24 * near) + 40 * bump(t, .17, .225) , z=s * up * (-6 - 8 * near), y=-16 * s * up).turn('paw_' + name, x=up * (14 + 22 * near))
        p.turn('head', x=min(22, y * 2) * (up > .5) + 8 * nose, y=-side * 9 * (up > .5) * (1 - nose), z=6 * side * (up > .5) * (1 - nose)); p.turn('jaw', x=-14 * bump(t, .63, .74) - 8 * bump(t, .86, .93))
        for i, n in enumerate(('tail2', 'tail3')): p.turn(n, y=(10 + 8 * i) * wave(t, .1 * i, 5) * up)

    @pet.clip('happy', 1.7, loop=False)
    def happy(p, t):
        # Two hops with the whole body wagging.
        hide(p); shut = bump(t, .12, .88, .1); p.lids(shut); e = bump(t, 0, 1, .12)
        hop = 4.2 * abs(wave(t, 0, 1)) ** .8 * e; squash = max(0, 1 - hop / 1.4) * e
        p.move('root', y=hop).size('hip', .06 * squash, -.09 * squash, .03 * squash).turn('hip', z=8 * wave(t, 0, 3) * e, y=10 * wave(t, .1, 3) * e).turn('chest', y=-16 * wave(t, .1, 3) * e, x=8 * e)
        p.turn('head', x=14 * e, z=12 * wave(t, .2, 3) * e).turn('jaw', x=-16 * e)
        for side in 'lr': p.turn('arm_' + side, x=30 * min(1, hop / 3)).turn('leg_' + side, x=-34 * min(1, hop / 3))
        for i, n in enumerate(('tail1', 'tail2', 'tail3')): p.turn(n, y=(20 + 8 * i) * wave(t, .1 * i, 4) * e, x=10 * e)

    @pet.clip('dive', 3.2, loop=False)
    def dive(p, t):
        # Arches its back, slides under, and comes up again nose first.
        hide(p); p.lids(bump(t, .88, .95)); down = key(t, (.06, 0), (.34, 1), (.62, 1), (.84, 0)); arch = bump(t, .04, .36, .4); rise = bump(t, .6, .92, .4)
        p.move('root', y=-3.4 + 2.6 * arch - 13 * down + 2.4 * rise).turn('root', x=-52 * bump(t, .1, .48, .35) + 46 * rise, z=360 * key(t, (.36, 0), (.66, 1)))
        p.turn('hip', x=-16 * arch, y=8 * wave(t, 0, 4)).turn('chest', x=-26 * arch + 12 * rise, y=-12 * wave(t, .06, 4)).turn('neck', x=14 - 20 * arch).turn('head', x=-6 + 8 * rise, z=14 * wave(t, 0, 20) * bump(t, .86, 1, .3))
        for side, s in (('l', -1), ('r', 1)): p.turn('arm_' + side, x=-60 + 16 * wave(t, .25 * (s > 0), 4), z=10 * s).turn('leg_' + side, x=-56 + 30 * wave(t, .5 * (s > 0), 5)).turn('foot_' + side, x=-26)
        for i, n in enumerate(('tail1', 'tail2', 'tail3')): p.turn(n, x=(18 - 8 * i) * arch - 8 * rise, y=(12 + 8 * i) * wave(t, .22 + .14 * i, 4))
        p.turn('knot', x=-30)
