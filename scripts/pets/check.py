"""Looks for joints that open while a pet moves: python scripts/pets/check.py

Two boxes on neighbouring bones that touch at rest have to stay closed in every frame of every clip, also
while the pet turns. Prints how far each one opens, in pixels, unless a join covers it."""
import importlib
import itertools

import numpy as np

from build import PETS

BEND = 45  # degrees a tail trails behind at most, before its own share


def corners(at, size): return np.array([[at[k] + size[k] * c[k] for k in range(3)] for c in itertools.product((0, 1), repeat=3)])


def gaps(pet):
    """(small bone, big bone, side) -> the widest opening and the clip and time it happens."""
    pairs = []
    for i, (a, at, size, _) in enumerate(pet.boxes):
        for j, (b, bt, bs, _) in enumerate(pet.boxes):
            pa, pb = pet.bones[pet.names[a]][0], pet.bones[pet.names[b]][0]
            if a == b or not (pa == pet.names[b] or pb == pet.names[a]): continue
            lo, hi = np.array(bt) - .06, np.array(bt) + bs + .06; c = corners(at, size)
            for axis, end in itertools.product(range(3), (0, 1)):
                ring = c[[k for k, bits in enumerate(itertools.product((0, 1), repeat=3)) if bits[axis] == end]]; mid = ring.mean(0)
                if not ((mid >= lo) & (mid <= hi)).all(): continue
                inside = ((ring >= lo) & (ring <= hi)).all(1)
                if inside.sum() == 4: pairs.append((a, b, 'left right bottom top front back'.split()[axis * 2 + end], ring, lo, hi))
    worst = {}
    for name, (_, seconds, _, _) in pet.clips.items():
        n = max(8, round(seconds * 15))
        for f, bend in itertools.product(range(n), ((0, 0), (1, 0), (-1, 0), (0, 1), (0, -1))):
            m = pet.matrices(pet.sample(name, f / n), look=(35 * bend[0], 20 * bend[1]), trail=(lambda lag: BEND * bend[0], lambda lag: BEND * bend[1]))
            for a, b, side, ring, lo, hi in pairs:
                p = np.linalg.inv(m[pet.names[b]]) @ m[pet.names[a]] @ np.c_[ring, np.ones(4)].T if abs(np.linalg.det(m[pet.names[b]])) > 1e-6 else None
                if p is None: continue
                out = np.maximum(0, np.maximum(lo - p[:3].T, p[:3].T - hi)).max(); key = (a, b, side)
                if out > worst.get(key, (0,))[0]: worst[key] = (round(float(out), 2), name, round(f / n, 2), bend)
    return worst


if __name__ == '__main__':
    for id_, file in PETS.items():
        pet = importlib.import_module(file).build(); print(id_)
        for (a, b, side), w in sorted(gaps(pet).items(), key=lambda e: -e[1][0]):
            if w[0] > .15: print(f"   {'ok  ' if (a, b, side) in pet.joins else 'OPEN'} {a:8s} {side:6s} in {b:8s} opens {w[0]:5.2f} in {w[1]} at {w[2]} {'' if w[3] == (0, 0) else 'while turning'}")
