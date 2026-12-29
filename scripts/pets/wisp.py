"""Soul Lantern: goes with the Soulbound Wings. A small soul lives in the lantern and sometimes slips out to play."""
from kit import Pet, art, bump, flat, fur, key, pal, wave
import math
import numpy as np

IRON = pal('23272e', '2f343d', '3c434e', '4a5361')
BONE = pal('a39a86', 'c4bba4', 'ddd5bf')
SOUL = pal('1f8fa6', '35bdd0', '6fe3ea', 'b8fbf6')
INK = {'i': '3c434e', 'I': '4a5361', 'd': '23272e', 'k': '0b2a33', 'c': '35bdd0', 'C': '6fe3ea', 'W': 'd9fffb', 'b': '1f8fa6', 'm': '2f343d'}


def iron(seed): return lambda f, w, h: fur(w, h, IRON, seed + len(f), .95 if f == 'top' else .7, .3 if f != 'top' else .8, .5)
def bone(seed): return lambda f, w, h: fur(w, h, BONE, seed, .9, .3, .4)
def lit(img, a=235): g = img.copy(); g[..., 3] = (img[..., 3] > 0) * a; return g


def build():
    pet = Pet(.6, flies=True)
    pet.bone('root', None, (0, 8, 0)); pet.bone('cage', 'root', (0, 14, 0), drag=.12, lag=.08); pet.bone('ring', 'cage', (0, 13, 0)); pet.bone('soul', 'cage', (0, 3.2, 0)); pet.bone('tip', 'soul', (0, 7.6, 0)); pet.bone('eyes', 'soul', (0, 5.6, -2)); pet.bone('mouth', 'soul', (0, 4.4, -2))
    for n, s in (('l', -1), ('r', 1)): pet.bone('hand_' + n, 'soul', (3.6 * s, 4.4, -1)); pet.bone('horn_' + n, 'cage', (3.4 * s, 11.5, 0), rest=(0, 0, -26 * s))
    pet.bone('chain1', 'cage', (0, 1, 0), drag=.3, lag=.08); pet.bone('chain2', 'chain1', (0, -1.6, 0), drag=.35, lag=.16); pet.bone('chain3', 'chain2', (0, -4.2, 0), drag=.4, lag=.24)

    bars = art('''
        iI___Ii
        i_____i
        i_____i
        i_____i
        i_____i
        i_____i
        iI___Ii''', INK)
    pet.box('cage', (-3.5, 2.4, -3.5), (7, 7, 7), {'front': bars, 'back': bars, 'side': bars})
    pet.box('cage', (-4, 1, -4), (8, 1.4, 8), iron(1)); pet.box('cage', (-2.5, 0, -2.5), (5, 1, 5), iron(2)); pet.box('cage', (-4, 9.4, -4), (8, 1.2, 8), iron(3)); pet.box('cage', (-3, 10.6, -3), (6, 1.2, 6), iron(4)); pet.box('cage', (-1.5, 11.8, -1.5), (3, 1.2, 3), iron(5))
    loop = art('_II_\ni__i\ni__i\n_ii_', INK); pet.quad('ring', [(-2, 16.6, 0), (2, 16.6, 0), (2, 12.6, 0), (-2, 12.6, 0)], loop)
    for n, s in (('l', -1), ('r', 1)): pet.box('horn_' + n, (3.4 * s - .7, 11, -.7), (1.4, 2.6, 1.4), bone(6)); pet.box('horn_' + n, (3.4 * s - .4, 13.6, -.4), (.8, 1.8, .8), bone(7))
    # a small bone face plate under the front, like a clasp
    pet.quad('cage', [(1.5, 2.6, -4.05), (-1.5, 2.6, -4.05), (-1.5, .6, -4.05), (1.5, .6, -4.05)], art('bbb\nb_b', {'b': 'ddd5bf'}))
    link = art('_I_\ni_i\ni_i\n_I_', INK)
    for i, y in enumerate((1.2, -1.4, -4)):
        a, b = ((1.2, 0), (0, 1.2))[i % 2]; pet.quad(f'chain{i + 1}', [(-a, y, -b), (a, y, b), (a, y - 3.2, b), (-a, y - 3.2, -b)], link)
    pet.box('chain3', (-.8, -8.4, -.8), (1.6, 1.8, 1.6), bone(8))

    def flame(f, w, h):
        a = fur(w, h, SOUL, 10 + len(f), .95 if f != 'top' else .8, .25 if f != 'top' else .8, .35); return a
    def flame_glow(f, w, h): return lit(flame(f, w, h), 225)
    pet.box('soul', (-2, 3, -2), (4, 4.4, 4), flame, 0, flame_glow); pet.box('tip', (-1.5, 7.2, -1.5), (3, 1.4, 3), flame, 0, flame_glow); pet.box('tip', (-.8, 8.4, -.6), (1.4, 1.4, 1.4), flame, 0, flame_glow)
    eyes, mouth = art('k_k\nk_k', INK), art('kk', INK); pet.quad('eyes', [(1.5, 6.4, -2.06), (-1.5, 6.4, -2.06), (-1.5, 4.8, -2.06), (1.5, 4.8, -2.06)], eyes); pet.quad('mouth', [(.6, 4.5, -2.06), (-.6, 4.5, -2.06), (-.6, 3.9, -2.06), (.6, 3.9, -2.06)], mouth)
    for n, s in (('l', -1), ('r', 1)): pet.box('hand_' + n, (3.6 * s - .7, 3.7, -1.7), (1.4, 1.4, 1.4), flame, 0, flame_glow)
    # Joints that would open when they bend.
    pet.join('tip', 'soul', 'bottom')
    clips(pet); return pet


def clips(pet):
    def burn(p, t, n=5, k=1.0): p.size('soul', .05 * k * wave(t, 0, n), .09 * k * wave(t, .3, n), .05 * k * wave(t, 0, n)).size('tip', .1 * k * wave(t, .2, n + 2), .35 * k * wave(t, .1, n + 2), .1 * k * wave(t, .5, n + 2)).turn('tip', z=9 * k * wave(t, 0, n), x=7 * k * wave(t, .3, n))
    def swing(p, t, z, x, times=1):
        p.turn('cage', z=z * wave(t, 0, times), x=x * wave(t, .25, times)); p.turn('ring', z=-z * .8 * wave(t, 0, times))
        for i in range(3): p.turn(f'chain{i + 1}', z=-z * (.8 + .5 * i) * wave(t, .1 + .09 * i, times), x=-x * (.8 + .5 * i) * wave(t, .35 + .09 * i, times))
    def hands(p, k): p.size('hand_l', k - 1).size('hand_r', k - 1)
    def blink(p, k): p.size('eyes', .1 * k, -.85 * k, 0)

    @pet.clip('idle', 4)
    def idle(p, t):
        burn(p, t, 8); swing(p, t, 6, 4, 2); hands(p, 0); p.move('root', y=.8 * wave(t, .1)); blink(p, max(bump(t, .2, .25), bump(t, .66, .71), bump(t, .73, .78)))
        look = key(t, (.32, 0), (.36, 1), (.48, 1), (.52, -1), (.6, -1), (.64, 0)); p.move('eyes', x=-.5 * look).move('mouth', x=-.4 * look)

    @pet.clip('run', 1)
    def fly(p, t):
        burn(p, t, 4, 1.4); hands(p, 0); blink(p, 0); p.turn('cage', x=-24 + 3 * wave(t, 0, 2), z=4 * wave(t)).turn('soul', x=8, z=3 * wave(t, .05)).turn('tip', x=24).turn('ring', x=30)
        for i in range(3): p.turn(f'chain{i + 1}', x=-12 - 6 * i + 5 * wave(t, .1 * i, 2), z=6 * wave(t, .15 * i))
        p.move('root', y=.5 * wave(t, 0, 2))

    @pet.clip('trick', 5, loop=False)
    def trick(p, t):
        # Knocks on the lid, squeezes out, flies two rounds, waves, and drops back in.
        knock = bump(t, .04, .075) + bump(t, .085, .12) + bump(t, .13, .165); out = key(t, (.17, 0), (.21, -.15), (.27, 1, 'out'), (.8, 1), (.88, 0, 'in')); free = min(1, max(0, out)); go = key(t, (.27, 0), (.62, 1)); a = 2 * math.pi * 2 * go; ring = bump(t, .27, .64, .18)
        hello = bump(t, .64, .78, .2); land = bump(t, .87, .95, .25); squeeze = bump(t, .175, .27) + bump(t, .81, .885)
        burn(p, t, 11, 1 + .6 * free); p.size('soul', -.35 * squeeze, .5 * squeeze, -.35 * squeeze).move('soul', x=9.5 * ring * math.sin(a), y=11.5 * out - 4 * ring + 1.6 * knock + .5 * free * wave(t, 0, 7), z=-9.5 * ring * math.cos(a) + 1.6 * bump(t, .2, .27)).turn('soul', y=-math.degrees(a) + 90 * ring, z=18 * ring + 7 * hello * wave(t, 0, 16)); p.turn('tip', x=26 * ring)
        hands(p, min(1, 1.4 * bump(t, .25, .84, .08))); p.turn('hand_l', z=0).move('hand_r', y=(3.2 + 1.1 * wave(t, 0, 22)) * hello, x=(.6 + .9 * wave(t, .25, 22)) * hello).move('hand_l', y=.5 * wave(t, 0, 7) * free); blink(p, max(knock * .9, bump(t, .64, .78, .1) * .9, land)); p.size('mouth', .5 * hello, 1.2 * hello + .8 * ring, 0)
        jolt = knock + 1.6 * land; p.move('cage', y=.7 * knock - 1.3 * land).turn('cage', z=5 * wave(t, 0, 4) + 8 * wave(t, 0, 24) * min(1, jolt) * .8, x=3 * wave(t, .25, 4) - 7 * squeeze).turn('ring', z=-10 * wave(t, .1, 4), x=36 * bump(t, .19, .3) + 36 * bump(t, .8, .9))
        for i in range(3): p.turn(f'chain{i + 1}', z=-(5 + 3 * i) * wave(t, .1 + .09 * i, 4), x=(8 + 5 * i) * wave(t, .1 * i, 8) * min(1, jolt + squeeze))
        p.move('root', y=.8 * wave(t, .1))

    @pet.clip('happy', 1.6, loop=False)
    def happy(p, t):
        e = bump(t, 0, 1, .12); burn(p, t, 5, 1.5); hands(p, 0); blink(p, bump(t, .1, .9, .08) * .9); p.size('mouth', .5 * e, 1 * e, 0); p.move('root', y=.8 * wave(t, .1) + 3 * e).turn('root', y=360 * key(t, (.05, 0), (.85, 1)))
        p.turn('cage', z=14 * wave(t, 0, 3) * e).turn('soul', z=10 * wave(t, .05, 3) * e).turn('ring', z=-20 * wave(t, 0, 3) * e)
        for i in range(3): p.turn(f'chain{i + 1}', z=-(14 + 8 * i) * wave(t, .1 + .09 * i, 3) * e)
