"""Pixel fire, drawn as tongues: each one rises, sways and lets its tip go, in a few flat colours, like Minecraft's own fire.
Everything repeats after FRAMES pictures, so it loops without a jump."""
import math
import numpy as np

FRAMES = 16

def turn(i, speed=1, phase=0.0): return 2 * math.pi * (i / FRAMES * speed + phase)

def licks(w, h, seed, gap=5.2, low=.45):
    """Flames standing side by side on the lower edge of a w x h picture. Gives the level of each pixel, -1 is empty."""
    rng = np.random.default_rng(seed); n = max(1, round(w / gap)); yy, xx = np.mgrid[0:h, 0:w] + .5; up = h - yy; out = []
    row = [dict(x=(k + .5) * w / n + rng.uniform(-1, 1), half=rng.uniform(3.0, 4.6), tall=h * (rng.uniform(.72, 1) if k % 2 else rng.uniform(low, .72)), phase=rng.random(), speed=int(rng.integers(1, 3))) for k in range(n)]
    for t in row: t['tall'] *= min(1, .6 + min(t['x'], w - t['x']) / 18)
    for i in range(FRAMES):
        lv = np.full((h, w), -1)
        for t in row:
            tall = t['tall'] * (.80 + .20 * math.sin(turn(i, t['speed'], t['phase']))); u = up / tall
            sway = np.sin(turn(i, 1, t['phase']) - u * 3.4) * 2.4 * np.clip(u, 0, 1); d = np.abs(xx - t['x'] - sway) / (t['half'] * np.clip(1.04 - np.clip(u, 0, 1) ** .95, .02, 1))
            v = np.maximum(d, u); one = np.where((d < 1) & (u < 1), 3 - np.digitize(v * .45 + u * .55, (.26, .50, .76)), -1); lv = np.maximum(lv, one)
            life = (i / FRAMES * t['speed'] + t['phase']) % 1  # the tip that comes loose, climbs and goes out
            if .3 < life < .8:
                c = tall * (.92 + .5 * (life - .3)); lv = np.maximum(lv, np.where((np.abs(xx - t['x'] - 2.2 * math.sin(turn(i, 1, t['phase']) - 3.4)) < 1.05) & (np.abs(up - c - 1) < (2.05 if life < .5 else 1.05)), 1 if life < .6 else 0, -1))
        out.append(lv)
    return out

def tongue(w, h, seed):
    """One flame on its own: a round foot, a belly and a tip that whips."""
    rng = np.random.default_rng(seed); p = rng.random(); yy, xx = np.mgrid[0:h, 0:w] + .5; up = h - yy; out = []
    for i in range(FRAMES):
        tall = h * (.86 + .12 * math.sin(turn(i, 1, p))); u = up / tall; sway = np.sin(turn(i, 1, p) - u * 2.4) * w * .2 * np.clip(u, 0, 1)
        half = w * .5 * np.where(u < .3, .72 + u * .9, np.clip(1 - (u - .3) / .7, 0, 1) ** .8); d = np.abs(xx - w / 2 - sway) / np.maximum(half, .01); d = np.where(up < w * .3, np.hypot(xx - w / 2, up - w * .3) / (w * .4), d)
        out.append(np.where((d < 1) & (u < 1), 3 - np.digitize(np.maximum(d, u) * .5 + u * .4, (.30, .50, .70)), -1))
    return out

def skin(inside, hub, seed, fingers, bands=(.20, .48, .88), reach=(.22, .28, .16)):
    """Fire stretched over a wing: bands of flat colour around the hub, each ending in tongues that point outwards.
    fingers: directions (radians) along which it burns further. inside (h, w): the wing."""
    h, w = inside.shape; rng = np.random.default_rng(seed); yy, xx = np.mgrid[0:h, 0:w] + .5; dx, dy = xx - hub[0], yy - hub[1]; r = np.hypot(dx, dy); a = np.arctan2(dy, dx)
    # how far the wing goes in each direction
    n = 720; far = np.ones(n); key = np.floor((a + math.pi) / (2 * math.pi) * n).astype(int) % n
    np.maximum.at(far, key[inside], r[inside]); far = np.array([far[np.arange(k - 4, k + 5) % n].max() for k in range(n)]); q = r / far[key]
    along = np.max([np.clip(1 - np.abs(np.angle(np.exp(1j * (a - f)))) / .16, 0, 1) for f in fingers], axis=0); layers = []
    for b, (base, push) in enumerate(zip(bands, reach)):
        k = 17 + 7 * b; at = -math.pi + (np.arange(k) + rng.uniform(-.25, .25, k)) * 2 * math.pi / k; layers.append((base, push, [(x, math.pi / k * rng.uniform(.9, 1.3), rng.uniform(.35, 1), rng.random(), int(rng.integers(1, 3))) for x in at]))
    out = []
    for i in range(FRAMES):
        lv = np.full((h, w), -1)
        for b, (base, push, row) in reversed(list(enumerate(layers))):
            top = np.zeros((h, w))
            for x, half, tall, p, s in row:
                bend = .055 * np.sin(turn(i, 1, p) - q * 9); d = np.abs(np.angle(np.exp(1j * (a - x - bend)))) / half
                top = np.maximum(top, np.clip(1 - d, 0, 1) ** 1.15 * tall * (.72 + .28 * math.sin(turn(i, s, p))))
            lv = np.where(inside & (q < base + push * top + along * .10), 2 - b, lv)
        out.append(lv)
    return out

def stack(sheet, frames, colours, clear, solid_from):
    """All pictures under each other. From solid_from on a colour is solid, below it only light. clear: how strong the
    light of each colour is, 0..255. Gives the place of the first and the step to the next."""
    lv = np.vstack(frames); at = np.clip(lv, 0, len(colours) - 1); col = colours[at]; light = np.where(lv >= 0, np.asarray(clear)[at], 0).astype(np.uint8)
    h, w = lv.shape[0] // FRAMES, lv.shape[1]; x, y, _, _ = sheet.add(col, lv >= solid_from, np.dstack([col, light])); return (x, y, w, h), h / sheet.h
