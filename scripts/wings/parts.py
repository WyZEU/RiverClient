"""Pieces the wings share: webs between bones, painted plates (feathers, leaves, scales) and bones."""
from px import *

def z3(p, z=0.0): return np.array([p[0], p[1], z], float)

class Web:
    """One painted sheet for skin stretched between bones."""
    def __init__(self, x, y, w, h): self.o = np.array([x, y], float); self.w, self.h = w * D, h * D; self.quads = []; self.yy, self.xx = np.mgrid[0:self.h, 0:self.w] + .5
    def to(self, p): return (np.asarray(p, float)[:2] - self.o) * D
    def mask(self, line): return poly_mask(self.w, self.h, [self.to(p) for p in line])
    def between(self, a, b, n=4, m=2, sag=1.5, phase=0.0, z=.1):
        """a and b: functions of u 0..1 giving (point, bone). The skin between them sags by sag."""
        for i in range(n):
            for j in range(m):
                q = []
                for ii, jj in ((i, j), (i + 1, j), (i + 1, j + 1), (i, j + 1)):
                    (pa, ba), (pb, bb) = a(ii / n), b(ii / n); v = jj / m; p = np.asarray(pa)[:2] * (1 - v) + np.asarray(pb)[:2] * v
                    q.append((*p, z + sag * math.sin(math.pi * v) * (ii / n), ba, bb, v))
                self.quads.append((q, phase))
    def done(self, rig, sheet, col, mask, glow=None): flat(rig, sheet, sheet.add(col, mask, glow), self.o, None, self.quads, 0, glow is not None)

def scallop(tips, hub, deep=.2):
    """The hanging edge: from tip to tip, curved up towards the hub."""
    out = []
    for a, b in zip(tips, tips[1:]):
        m = (a + b) / 2; out += [a, a * .72 + m * .28 + (hub - m) * deep * .65, m + (hub - m) * deep, b * .72 + m * .28 + (hub - m) * deep * .65, b]
    return out

def edge(mask, sides=True):
    p = np.pad(mask, 1); e = p[2:, 1:-1].copy()
    if sides: e &= p[1:-1, 2:] & p[1:-1, :-2]
    return mask & ~e
