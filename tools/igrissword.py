"""0.148: Igris' greatsword, after the user's picture (the one before it, 0.145-0.147, is in the commit 051c8a72): python tools/igrissword.py

Writes skins/igris_sword.bbmodel (opens in Blockbench), igris_sword_parts.png (the blade black, as he carries it) and igris_sword_hot.png
(the blade red, laid over it in his fourth M1: IgrisSword.heat). The sword is drawn flat, seen from the side, in one picture (art), and every
piece takes its colours from there: both faces of a piece are bent plates that meet on a sharp edge.
Coordinates of the drawing, in pixels of the model: s = along the sword from the pommel (2) to the point (55), w = across it.
In the model it lies in his right fist (GRIP) and points ahead (-Z). From the picture: s = 55 - (y - 48) / 23.43, w = (x - 319) / 23.43.
"""
import json, math, os, uuid, base64, io
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../src/main/resources/assets/bgblades/")
GRIP = (4.95, 12.55, .0); HOLD = 12.3            # where the fist is, in the model and along the sword
K, S = 16, 1024                                    # texels per pixel of the model
W0 = 8.0                                         # the axis of the drawing: 8 pixels from its upper edge
BASE, TIP = 19.3, 48.3                           # the blade begins here; its point here
hx = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
BLACK = [hx(c) for c in ("050506", "0B0B0D", "131315", "1E1E21", "303034", "4C4D52")]
STEEL = [hx(c) for c in ("08090A", "1A1D1E", "34393A", "596061", "8B9292", "C9CECD")]
HIDE = [hx(c) for c in ("0B0A09", "171512", "26231E", "38342D", "4E493F")]
FIRE = [hx(c) for c in ("0A0002", "260004", "4A0207", "76040B", "A6070E", "D01014", "F0201A", "FF4A22", "FF8A3A")]


def tones(ramp, t):
    return np.array(ramp, float)[np.clip(np.round(t), 0, len(ramp) - 1).astype(int)]


# ================================================================= the pieces: rows of points from one edge to the other: (s, w, thickness)
PIECES = []


def piece(name, rows):
    PIECES.append((name, [[tuple(map(float, p)) for p in r] for r in rows]))


def thorn(name, path, d=.42):
    """A flat thorn: path = (s, w, half width) from the root to its point; thick in the middle, sharp at both edges."""
    rows = []; n = len(path) - 1
    for i, (s, w, h) in enumerate(path):
        a, b = path[max(0, i - 1)], path[min(n, i + 1)]; ds, dw = b[0] - a[0], b[1] - a[1]; L = math.hypot(ds, dw)
        ns, nw = -dw / L * h, ds / L * h
        rows.append([(s + ns, w + nw, 0), (s, w, d * (1 - .8 * i / n)), (s - ns, w - nw, 0)])
    piece(name, rows)


def edge(x, table):
    return float(np.interp(x, [a for a, _ in table], [b for _, b in table]))


# half the width of the blade along s; of its inlay (a frame of steel, chased); of the dark hollow in the inlay
EDGE = [(19.3, 4.45), (20.6, 4.05), (22.4, 3.8), (27.2, 3.4), (35.7, 2.8), (44.2, 2.27), (48.3, 2.08), (55, 0)]
FRAME = [(19.3, 2.65), (22, 2.5), (35.7, 1.45), (44.2, 1.0), (47.6, .9), (51.1, 0), (55, 0)]
HOLLOW = [(19.3, .3), (20.4, 1.5), (22, 1.42), (35.7, .55), (43.4, 0), (55, 0)]


def blade():
    ss = [19.3, 20.6, 22.4, 24.8, 27.2, 31.5, 35.7, 40, 43.4, 45.8, 47.6, 48.3, 49.8, 51.1, 53, 55]; half = []
    for x in ss:
        e, f, h = edge(x, EDGE), edge(x, FRAME), edge(x, HOLLOW); k = min(1, f / .5); q = min(1, h / .3); thin = min(1, (55 - x) / 3)
        half.append([(x, e, 0), (x, f + (e - f) * .5, .36 * thin), (x, f, .56 * thin), (x, f * .92, (.56 + .2 * k) * thin), (x, h + (f - h) * .12, (.56 + .2 * k) * thin), (x, h * .9, (.56 + .2 * k - .5 * q) * thin), (x, 0, (.56 + .2 * k - .5 * q) * thin)])
    piece("blade", [r + [(a, -b, d) for a, b, d in r[-2::-1]] for r in half])


def rod(name, stations, sides=8):
    """A round piece: (s, radius)."""
    piece(name, [[(s, r * math.cos(math.pi * i / (sides // 2)), r * abs(math.sin(math.pi * i / (sides // 2)))) for i in range(sides // 2 + 1)] for s, r in stations])


BARS = [(15.86, 6.35), (17.06, 6.85), (18.16, 5.5)]


def build():
    piece("pommel", [[(a, b, 0), (a, b * .5, d), (a, 0, d * 1.1), (a, -b * .5, d), (a, -b, 0)] for a, b, d in ((2.0, .03, .02), (2.9, .55, .42), (3.8, .95, .62), (4.5, .72, .62), (4.8, .6, .55))])
    rod("collar_low", [(4.7, .7), (4.9, 1.2), (5.3, 1.3), (5.7, .85)])
    rod("grip", [(5.6, .82), (6.1, .66), (8.5, .58), (11.0, .62), (13.2, .76), (14.3, .9)])
    # the knot of the guard and the three bars across it, cut off square
    piece("guard", [[(a, b, 0), (a, b * .6, d), (a, 0, d * 1.2), (a, -b * .6, d), (a, -b, 0)] for a, b, d in ((14.0, .9, .85), (14.7, 1.25, 1.0), (15.3, 1.15, .95), (15.86, 1.9, 1.05), (16.45, 1.25, 1.0), (17.06, 2.0, 1.1), (17.6, 1.3, 1.0), (18.16, 2.0, 1.05), (18.9, 2.3, .95), (19.5, 2.3, .85), (20.5, .25, .8))])
    for i, (a, far) in enumerate(BARS):
        for k in (1, -1):
            piece("bar_%d%s" % (i, "ud"[k < 0]), [[(a + lift + h, b * k, 0), (a + lift, b * k, d), (a + lift - h, b * k, 0)] for b, h, d, lift in ((1.0, .55, .8, 0), (2.3, .44, .6, .10), (3.4, .36, .46, -.04), (far - .9, .30, .36, .05), (far, .27, .32, .03))])
    blade()


# ================================================================= the drawing
def art():
    """(the sword as he carries it, the red of its blade)"""
    q = 2; H = int(2 * W0 * K * q); L = 56 * K * q
    P = lambda s, w: ((s + .5) * K * q, (W0 - w) * K * q)
    v, u = np.mgrid[0:H, 0:L] / (K * q); s, w = u - .5, W0 - v; x = np.abs(w)
    r = np.random.default_rng(148)

    def noise(cx, cy):
        g = r.random((cy + 2, cx + 2)); X, Y = u / 56 * cx, v / (2 * W0) * cy; i, j = X.astype(int), Y.astype(int); fx, fy = X - i, Y - j
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        return (g[j, i] * (1 - fx) + g[j, i + 1] * fx) * (1 - fy) + (g[j + 1, i] * (1 - fx) + g[j + 1, i + 1] * fx) * fy
    big = noise(12, 6) * .6 + noise(28, 12) * .4; cloud = noise(40, 14) * .5 + noise(90, 30) * .3 + noise(190, 60) * .2; grain = noise(26, 200)
    of = lambda t: np.interp(s, *zip(*t)); E, F, D = of(EDGE), of(FRAME), of(HOLLOW)
    # steel, chased: pommel, collar, guard
    img = tones(STEEL, 1.2 + (cloud - .42) * 5)
    # the handle: hide wound round it, thin rings
    wind = (s * 1.05 + w * .18) % 1; grip = (s > 5.7) & (s < 14.0) & (x < 1.0)
    img = np.where(grip[..., None], tones(HIDE, 1.9 + (cloud - .5) * 3 + 1.4 * (wind > .88) - 1.6 * (wind < .10) - 1.2 * (x > .5)), img)
    # the blade: black, its bevel a shade lighter, a hair of light on the edge
    on = (s > BASE) & (x > F); bevel = (x - F) / np.maximum(E - F, .05)
    T = 1.0 + (cloud - .5) * 2.6 + (grain - .5) * .9 + .9 * (bevel > .5) + 1.7 * (E - x < .13) + 1.0 * (np.abs(bevel - .5) < .03)
    img = np.where(on[..., None], tones(BLACK, T), img)
    # the red: brightest along the inlay and down at the guard, burnt black in clouds, dark towards the point
    glow = np.exp(-((s - 40.5) / 3.6) ** 2) * .30 + np.exp(-((s - 33) / 4.0) ** 2) * .34 + np.exp(-((s - 20.5) / 3.0) ** 2) * (.36 + .18 * (w > 0)) + np.exp(-((s - 27) / 3) ** 2) * .16
    t = .47 + glow * (1.15 - .75 * bevel) - np.clip((s - 47) / 7, 0, 1) * .26 + (big - .5) * .38 + (cloud - .5) * .42 + (grain - .5) * .08
    burnt = np.clip((noise(34, 12) * .55 + cloud * .45 - .60) * 7, 0, 1) * (.35 + .65 * np.clip((s - 40) / 8, 0, 1)); t = t - burnt * .45 + .10 * (E - x < .10)
    r2 = np.random.default_rng(9); hot = tones(FIRE, np.clip(t, 0, 1) * 8 + (r2.random(t.shape) - .5) * .5)
    # the inlay: a dark rim with a line of light, chased steel, the hollow
    inlay = (s > BASE) & (x <= F)
    img = np.where(inlay[..., None], tones([hx(c) for c in ("060B0A", "0C1614", "15241F", "22362F")], 1.2 + (cloud - .5) * 4), img)
    band = Image.new("L", (L, H)); ink = Image.new("L", (L, H)); db, di = ImageDraw.Draw(band), ImageDraw.Draw(ink)

    def stroke(d, pts, width):
        n = max(1, int(round(width * K * q))); p = [P(a, b) for a, b in pts]; d.line(p, fill=255, width=n, joint="curve")

    def curl(d, a, b, size, turn, way, width):
        """A tendril that rolls up into itself."""
        stroke(d, [(a + math.cos(turn + way * g) * size * (1 - g / 8.5), b + math.sin(turn + way * g) * size * (1 - g / 8.5)) for g in np.linspace(0, 7.2, 26)], width)
    a = 20.6; i = 0
    while a < 47.2:
        f, h = edge(a, FRAME) - .20, edge(a, HOLLOW) + .10; wide = f - h; mid = (f + h) / 2; z = min(.52, max(.20, wide * .52)); up = 1 if i % 2 else -1
        for k in (1, -1):
            curl(db, a, k * (mid + up * wide * .10), z, up * k * 1.2, up * k, .085); stroke(db, [(a - z, k * (mid - up * wide * .34)), (a, k * (mid + up * wide * .42)), (a + z * 1.1, k * (mid - up * wide * .30))], .08)
        a += z * 1.55; i += 1
    for k in (1, -1):
        stroke(db, [(b, k * (edge(b, FRAME) - .17)) for b in np.linspace(19.4, 50.6, 60)], .09)
        stroke(db, [(b, k * (edge(b, HOLLOW) + .06)) for b in np.linspace(20.2, 43.2, 50)], .11)
    stroke(db, [(43.2, 0), (49.6, 0)], .16); stroke(db, [(19.5, 2.4), (20.6, 1.5)], .16); stroke(db, [(19.5, -2.4), (20.6, -1.5)], .16)
    # the guard: curls on the knot and out along the bars; the pommel: a black stone in a steel rim
    for c in (15.0, 16.45, 17.6, 18.9):
        for k in (1, -1): curl(db, c, k * .62, .55, k * 2.2, -k, .11); curl(db, c + .45, k * 1.35, .36, 0, k, .09)
    stroke(db, [(14.2, 0), (20.4, 0)], .10)
    for c, far in BARS:
        for k in (1, -1):
            stroke(db, [(c + .20 * math.sin(b * 2.3), k * b) for b in np.linspace(1.2, far, 40)], .09); stroke(di, [(c - .20 * math.sin(b * 2.3), k * b) for b in np.linspace(1.4, far, 40)], .12)
    for a in (6.0, 7.9, 9.9, 11.9, 13.6): stroke(db, [(a, -1), (a + .1, 1)], .07)
    for a in (4.75, 5.5): stroke(db, [(a, -1.4), (a, 1.4)], .13)
    band, ink = np.array(band) > 127, np.array(ink) > 127
    img[ink] = STEEL[0]; img[band] = tones(STEEL, 3.6 + (cloud - .5) * 5)[band]
    hollow = (s > 19.9) & (x < D - .02)
    img = np.where(hollow[..., None], tones([hx(c) for c in ("030303", "060706", "0C0E0B", "171A13", "22261B")], np.exp(-((s - 27) / 5) ** 2) * 2.6 * (1 - x / np.maximum(D, .05)) + (cloud - .5) * .8), img)
    stone = np.abs(s - 3.7) / 1.05 + x / .52; img = np.where(((s < 4.7) & (stone < 1))[..., None], tones(BLACK, .4 + 2.4 * ((stone > .45) & (stone < .62) & (w > 0))), img)
    img = np.where(((s < 4.7) & (stone >= 1) & (stone < 1.3))[..., None], tones(STEEL, 4 + (cloud - .5) * 3), img)

    def out(c, alpha):
        c = Image.fromarray(np.clip(c, 0, 255).astype(np.uint8)).resize((L // q, H // q), Image.BOX); m = Image.fromarray((alpha * 255).astype(np.uint8)).resize((L // q, H // q), Image.BOX).point(lambda y: 255 if y > 127 else 0)
        c.putalpha(m); full = Image.new("RGBA", (S, S)); full.paste(c, (0, 0)); return full
    return out(img, np.ones_like(s)), out(hot, on)


# ================================================================= into the model
def model(parts):
    elements, ids = [], []
    at = lambda s, w, d, k: [round(GRIP[0] + d * k, 4), round(GRIP[1] - w, 4), round(GRIP[2] - (s - HOLD), 4)]
    uv = lambda s, w: [round((s + .5) * K, 3), round((W0 - w) * K, 3)]
    for name, rows in PIECES:
        verts, faces, index = {}, {}, {}

        def vert(p, k):
            c = tuple(at(*p, k if p[2] else 1))
            if c not in index: index[c] = "v%d" % len(index); verts[index[c]] = list(c)
            return index[c], uv(p[0], p[1])
        ends = [rows[0], rows[-1]]
        for k in (1, -1):
            quads = [(rows[i][j], rows[i][j + 1], rows[i + 1][j + 1], rows[i + 1][j]) for i in range(len(rows) - 1) for j in range(len(rows[0]) - 1)]
            for a in quads:
                for tri in ((a[0], a[1], a[2]), (a[0], a[2], a[3])):  # (whole triangles: a bent side would show its fold)
                    v = [vert(p, k) for p in tri]
                    if len({i for i, _ in v}) < 3: continue
                    p = [np.array(verts[i]) for i, _ in v]; n = np.cross(p[1] - p[0], p[2] - p[0])
                    if np.linalg.norm(n) < 1e-4: continue
                    if n[0] * k < 0: v = v[::-1]
                    faces["f%d" % len(faces)] = {"uv": {i: c for i, c in v}, "vertices": [i for i, _ in v], "texture": 1}
        for r, o in ((ends[0], 1), (ends[1], -1)):  # the ends, where they are open
            if max(p[2] for p in r) < .05: continue
            for j in range(len(r) - 1):
                v = [vert(r[j], 1), vert(r[j + 1], 1), vert(r[j + 1], -1), vert(r[j], -1)]; ks = list(dict(v))
                if len(ks) >= 3: faces["f%d" % len(faces)] = {"uv": dict(v), "vertices": ks[::o], "texture": 1}
        u = str(uuid.uuid5(uuid.NAMESPACE_OID, "igris_sword" + name)); ids.append(u)
        elements.append({"name": name, "type": "mesh", "uuid": u, "origin": [0, 0, 0], "rotation": [0, 0, 0], "color": 0, "visibility": True, "locked": False, "vertices": verts, "faces": faces})
    b = io.BytesIO(); parts.save(b, "PNG"); src = "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
    b = io.BytesIO(); Image.new("RGBA", (16, 16)).save(b, "PNG"); none = "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
    tex = [{"name": n, "id": str(i), "width": w, "height": w, "uv_width": S, "uv_height": S, "visible": True, "render_mode": "default", "uuid": str(uuid.uuid5(uuid.NAMESPACE_OID, n)), "source": c}
           for i, (n, w, c) in enumerate((("none", 16, none), ("igris_sword_parts.png", S, src)))]
    json.dump({"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": "igris_sword", "resolution": {"width": S, "height": S}, "elements": elements,
               "outliner": [{"name": "sword", "origin": list(GRIP), "uuid": str(uuid.uuid5(uuid.NAMESPACE_OID, "igris-sword-g")), "export": True, "isOpen": True, "children": ids}], "textures": tex},
              open(OUT + "skins/igris_sword.bbmodel", "w", newline="\n"), separators=(",", ":"))
    print(len(elements), "pieces,", sum(len(e["faces"]) for e in elements), "sides")


if __name__ == "__main__":
    build(); parts, hot = art(); hot.save(OUT + "textures/entity/igris_sword_hot.png"); parts.save(OUT + "textures/entity/igris_sword_parts.png"); model(parts)
