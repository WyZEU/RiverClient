"""Aurora: curtains of see-through light that always rise, green to pink like River's sky, with rays that drift along them."""
from parts import *

STOPS = [(0, '9dffd6'), (.09, '6dfcc2'), (.22, '3df0ae'), (.42, '22d3a6'), (.6, '2f9fe6'), (.78, '7a5cf2'), (.92, 'c04be8'), (1, 'ff6fc8')]

def curtain(rig, sh, root, path, heights, z, strength, phase, seed, n, step, droop):
    """path is the bright lower edge. Columns are two pixels wide and step in twos, so it stays blocky."""
    xs = [s[0] for s in STOPS]; cs = np.array([rgb(s[1]) for s in STOPS], float); pts = bezier(path, n); L = np.linalg.norm(np.diff(pts, axis=0), axis=1); cum = np.concatenate([[0], np.cumsum(L)]); W = round(cum[-1] * D) // 2 * 2; rng = np.random.default_rng(seed)
    cols = W // 2; u = (np.arange(cols) + .5) / cols; body = np.sin(np.pi * np.clip(u * .93 + .05, 0, 1)) ** .6; ray = .62 + .38 * (.5 + .5 * np.sin(u * 23 + seed)) * (.5 + .5 * np.sin(u * 9.1 + 2 * seed)) + .22 * (rng.random(cols) - .4); tall = np.clip((heights[0] + (heights[1] - heights[0]) * u) * body * ray * D, 3, heights[2] * D); tall = (np.round(tall / 2) * 2).repeat(2)
    H = int(tall.max()) + 1; bright = (.7 + .3 * (rng.random(cols) > .4)).repeat(2); up = (H - 1 - np.arange(H)[:, None]).astype(float); t = np.floor(up / 2) * 2 / tall[None]; on = up < tall[None]
    col = np.stack([np.interp(np.clip(t, 0, 1), xs, cs[:, k]) for k in range(3)], -1).astype(np.uint8); a = np.clip(1 - t, 0, 1) ** .62 * bright[None] * strength; a = np.round(a * 8) / 8 * 255; core = up < 2; col[(up < 1).repeat(W, 1)] = rgb('d9ffee'); col[((up >= 1) & (up < 2)).repeat(W, 1)] = rgb('8dffd2'); a[core.repeat(W, 1)] = 255; a = (a * on).clip(0, 255).astype(np.uint8)
    x, y, w, h = sh.add(col, on & core, np.dstack([col, a])); chain, stand = root, []
    for i in range(n + 1):
        chain = rig.bone(chain, (*pts[i], z), fold=(0, 0, droop / n), flap=(0, 2.6 + .4 * i, 1.0), lag=phase + step * i)
        # The curtain itself hangs on bones that stay upright, so the light points at the sky in every pose.
        stand.append(rig.bone(chain, (*pts[i], z), fold=(0, 0, 0), flap=(7, 0, 3), lag=phase + .12 * i + .2, upright=True))
    hh = H / D
    for i in range(n):
        ua, ub = x + w * cum[i] / cum[-1], x + w * cum[i + 1] / cum[-1]; pa, pb = z3(pts[i], z), z3(pts[i + 1], z); lift = np.array([.12, -1, 0.0]) * hh
        rig.quad([(*(pa + lift), stand[i]), (*(pb + lift), stand[i + 1]), (*pb, stand[i + 1]), (*pa, stand[i])], [sh.uv(ua, y), sh.uv(ub, y), sh.uv(ub, y + h), sh.uv(ua, y + h)], True, .17 * i + phase)

def build(small=False):
    rig, sh = Rig(), Sheet(256, 256)
    if small:
        root = rig.bone(-1, (1.4, 5, 0), fold=(0, -46, 26), spread=(0, -12, 0), flap=(0, 9, 5))
        curtain(rig, sh, root, [(1.2, 5), (6, 1), (10, 5), (17, 0)], (6, 11, 11), .8, .95, 0, 3, 7, .08, 26); curtain(rig, sh, root, [(1.2, 7.6), (5, 6), (9, 10.5), (14.5, 7)], (5, 8.5, 9), .2, .8, .3, 8, 6, .08, 18)
    else:
        root = rig.bone(-1, (1.5, 6, 0), fold=(0, -52, 26), spread=(0, -14, 0), flap=(0, 9, 5))
        curtain(rig, sh, root, [(1.2, 5), (11, -4), (21, 4), (35, -6)], (13, 25, 24), 1.5, .95, 0, 3, 12, .07, 34); curtain(rig, sh, root, [(1.2, 8), (10, 4), (19, 12.5), (31, 5)], (11, 20, 19), .8, .82, .22, 8, 11, .07, 26); curtain(rig, sh, root, [(1.2, 11), (8, 11.5), (14, 20), (24, 15)], (8, 14, 14), .2, .72, .45, 15, 9, .08, 14)
    return (rig if small else rig.shrink(.84)), sh
