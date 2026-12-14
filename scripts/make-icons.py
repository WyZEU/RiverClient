"""Renders River's UI icons from Phosphor's SVGs (MIT) as white 96px masters.

    npm pack @phosphor-icons/core@2.1.1   # in an empty folder, then extract
    python scripts/make-icons.py <folder>/package/assets

The game shrinks each master to the exact screen pixels it draws at (RiverIcons).
Only the icons listed below are Phosphor. The other PNGs in that folder are Lucide, except
spotify.png, which is Spotify's own mark.
"""
import math, pathlib, re, sys

import numpy as np
from PIL import Image

# River's icon name -> (Phosphor weight, Phosphor name). Solid shapes; bold for the plain strokes.
F, B = "fill", "bold"
ICONS = {
    "ban": (B, "prohibit"), "border": (B, "frame-corners"), "burst": (F, "lightning"), "chat": (F, "chat"),
    "check": (B, "check"), "chevron_down": (B, "caret-down"), "gauge": (F, "gauge"), "gear": (F, "gear-six"),
    "grid": (F, "squares-four"), "keyboard": (F, "keyboard"), "location": (F, "map-pin"), "monitor": (F, "monitor"),
    "orbit": (F, "planet"), "palette": (F, "palette"), "plug": (F, "plugs"), "pointer": (F, "cursor-click"),
    "power": (B, "power"), "run": (F, "footprints"), "search": (B, "magnifying-glass"), "speed": (B, "wind"),
    "star": (B, "star"), "star_fill": (F, "star"), "sun": (F, "sun"), "target": (B, "target"), "tool": (F, "hammer"),
    "user_minus": (F, "user-minus"), "user_plus": (F, "user-plus"), "users": (F, "users"),
    "video": (F, "video-camera"), "wifi": (B, "wifi-high"), "wrench": (F, "wrench"), "x": (B, "x"),
    "zoom": (B, "magnifying-glass-plus"),
}

SIZE, SUPER = 96, 8
NUMBER = re.compile(r"[\s,]*([-+]?(?:\d*\.\d+|\d+\.?)(?:[eE][-+]?\d+)?)")


def arc(p0, rx, ry, rotation, large, sweep, p1):
    """Points along an SVG elliptical arc (the spec's endpoint-to-centre conversion)."""
    if p0 == p1 or rx == 0 or ry == 0:
        return [p1]
    phi = math.radians(rotation)
    cos, sin = math.cos(phi), math.sin(phi)
    dx, dy = (p0[0] - p1[0]) / 2, (p0[1] - p1[1]) / 2
    x, y = cos * dx + sin * dy, -sin * dx + cos * dy
    rx, ry = abs(rx), abs(ry)
    grow = x * x / (rx * rx) + y * y / (ry * ry)
    if grow > 1:
        rx, ry = rx * math.sqrt(grow), ry * math.sqrt(grow)
    top = max(0.0, rx * rx * ry * ry - rx * rx * y * y - ry * ry * x * x)
    k = math.sqrt(top / (rx * rx * y * y + ry * ry * x * x))
    if large == sweep:
        k = -k
    cx, cy = k * rx * y / ry, -k * ry * x / rx
    centre = (cos * cx - sin * cy + (p0[0] + p1[0]) / 2, sin * cx + cos * cy + (p0[1] + p1[1]) / 2)
    start = math.atan2((y - cy) / ry, (x - cx) / rx)
    turn = math.atan2((-y - cy) / ry, (-x - cx) / rx) - start
    if sweep and turn < 0:
        turn += 2 * math.pi
    if not sweep and turn > 0:
        turn -= 2 * math.pi
    points = []
    for i in range(1, 49):
        a = start + turn * i / 48
        ex, ey = rx * math.cos(a), ry * math.sin(a)
        points.append((centre[0] + cos * ex - sin * ey, centre[1] + sin * ex + cos * ey))
    points[-1] = p1
    return points


def outlines(d):
    """The closed polygons of one path's data."""
    at, pos, start = 0, (0.0, 0.0), (0.0, 0.0)
    shapes, shape, command, control, kind = [], [], None, None, None

    def number():
        nonlocal at
        m = NUMBER.match(d, at)
        at = m.end()
        return float(m.group(1))

    def flag():
        nonlocal at
        while d[at] in " ,\t\r\n":
            at += 1
        at += 1
        return d[at - 1] == "1"

    def point(relative):
        x, y = number(), number()
        return (pos[0] + x, pos[1] + y) if relative else (x, y)

    def curve(points):
        for i in range(1, 25):
            t = i / 24
            level = points
            while len(level) > 1:
                level = [(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t) for a, b in zip(level, level[1:])]
            shape.append(level[0])

    while at < len(d):
        if d[at] in " ,\t\r\n":
            at += 1
            continue
        if d[at].isalpha():
            command = d[at]
            at += 1
        relative, op = command.islower(), command.upper()
        if op == "Z":
            if shape:
                shapes.append(shape)
            shape, pos, control = [], start, None
            continue
        if op != "M" and not shape:
            shape = [pos]
        if op == "M":
            if shape:
                shapes.append(shape)
            pos = point(relative)
            start, shape, control = pos, [pos], None
            command = "l" if relative else "L"
        elif op in "LHV":
            if op == "L":
                pos = point(relative)
            elif op == "H":
                x = number()
                pos = (pos[0] + x if relative else x, pos[1])
            else:
                y = number()
                pos = (pos[0], pos[1] + y if relative else y)
            shape.append(pos)
            control = None
        elif op in "CSQT":
            smooth = op in "ST"
            want = "cubic" if op in "CS" else "quad"
            mirrored = (2 * pos[0] - control[0], 2 * pos[1] - control[1]) if control and kind == want else pos
            first = mirrored if smooth else point(relative)
            second = point(relative) if op in "CS" else None
            end = point(relative)
            curve([pos, first, second, end] if second else [pos, first, end])
            control, kind, pos = second or first, want, end
        elif op == "A":
            rx, ry, rotation = number(), number(), number()
            large, sweep = flag(), flag()
            end = point(relative)
            shape.extend(arc(pos, rx, ry, rotation, large, sweep, end))
            pos, control = end, None
    if shape:
        shapes.append(shape)
    return shapes


def render(paths, view):
    """Non-zero fill, supersampled, down to SIZE x SIZE alpha."""
    big = SIZE * SUPER
    scale = big / view
    winding = np.zeros((big, big + 1), dtype=np.int16)
    covered = np.zeros((big, big), dtype=bool)
    for d in paths:
        winding[:] = 0
        for shape in outlines(d):
            for (x0, y0), (x1, y1) in zip(shape, shape[1:] + shape[:1]):
                x0, y0, x1, y1 = x0 * scale, y0 * scale, x1 * scale, y1 * scale
                if y0 == y1:
                    continue
                step = 1 if y1 > y0 else -1
                lo, hi = min(y0, y1), max(y0, y1)
                rows = np.arange(max(0, math.ceil(lo - 0.5)), min(big, math.ceil(hi - 0.5)))
                xs = x0 + (rows + 0.5 - y0) * (x1 - x0) / (y1 - y0)
                cols = np.clip(np.ceil(xs - 0.5), 0, big).astype(int)
                np.add.at(winding, (rows, cols), step)
        covered |= np.cumsum(winding[:, :big], axis=1) != 0
    alpha = covered.reshape(SIZE, SUPER, SIZE, SUPER).mean(axis=(1, 3))
    return np.round(alpha * 255).astype(np.uint8)


def main():
    assets = pathlib.Path(sys.argv[1])
    out = pathlib.Path(__file__).resolve().parent.parent / "src/client/resources/assets/clientcore/textures/ui/icons"
    for name, (weight, source) in ICONS.items():
        svg = (assets / weight / f"{source}-{weight}.svg").read_text(encoding="utf-8")
        leftover = set(re.findall(r"<([a-z]+)", svg)) - {"svg", "path"}
        if leftover:
            raise SystemExit(f"{source}: cannot draw <{', '.join(leftover)}>")
        view = float(re.search(r'viewBox="0 0 ([\d.]+)', svg).group(1))
        image = Image.new("RGBA", (SIZE, SIZE), (255, 255, 255, 0))
        image.putalpha(Image.fromarray(render(re.findall(r'<path[^>]*?\sd="([^"]+)"', svg), view)))
        image.save(out / f"{name}.png", optimize=True)
    print(f"{len(ICONS)} icons")


if __name__ == "__main__":
    main()
