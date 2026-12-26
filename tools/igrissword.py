"""0.145: Igris' greatsword, after the user's picture (its size after their second one: 1.7 times his height): python tools/igrissword.py

Writes skins/igris_sword.bbmodel (opens in Blockbench) and igris_sword_parts.png. The sword is drawn flat, seen from the side,
in one picture (art), and every piece takes its colours from there: both faces of a piece are bent plates that meet on a sharp edge.
Coordinates of the drawing, in pixels of the model: s = along the sword from the pommel (0) to the point (55), w = across it (+ = the side of the big hook).
In the model it lies in his right fist (GRIP) and points ahead (-Z), the big hook down, away from the forearm.
tip_... = the point: black for now; it is a piece of its own so that it can light up red when it strikes (the user's wish, for later).
"""
import json, math, os, uuid, base64, io
import numpy as np
from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../src/main/resources/assets/bgblades/")
GRIP = (4.95, 12.55, .0); HOLD = 12.3            # where the fist is, in the model and along the sword
K, S = 8, 512                                    # texels per pixel of the model
W0 = 8.0                                         # the axis of the drawing: 8 pixels from its upper edge
TIP = 33.0                                       # the point begins here
hx = lambda h: tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))
BLACK = [hx(c) for c in ("050406", "0C0A0F", "15121A", "211C27", "322B3A", "4A4154")]
GOLD = [hx(c) for c in ("2A1B0C", "553916", "8A6428", "B99243", "E3C675", "FFF0B4")]
RED = [hx(c) for c in ("1C0409", "3A0812", "5E0F1C", "861A28", "B02C36", "D9524E")]
STONE = [hx(c) for c in ("3A0408", "8A0D16", "D42A2A", "FF7A62", "FFE2CC")]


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


# the black heart of the blade, framed in gold (half its width along s)
HEART = [(19, 1.5), (22, 1.35), (25, 1.0), (28, 1.05), (31, 1.35), (36, 1.45), (40, 1.2), (43, .7), (45.5, .02)]
# the outer edge: teeth that look back at the guard
UP = [(24.4, 2.3), (26.0, 2.7), (26.4, 1.9), (27.9, 2.35), (28.3, 1.65), (30.0, 2.0), (30.4, 1.65), (32.4, 2.1), (33.0, 2.2), (33.8, 3.25), (36.6, 3.0), (37.0, 2.75), (41, 2.35), (41.4, 2.15), (46, 1.6), (50.5, .95), (55, 0)]
DOWN = [(24.4, 2.2), (25.4, 2.9), (26.0, 1.9), (27.2, 2.2), (27.7, 1.55), (29.4, 1.8), (29.8, 1.5), (32.0, 1.9), (33.0, 2.05), (34.1, 3.15), (36.2, 2.95), (36.7, 2.65), (40.4, 2.4), (40.8, 2.2), (46, 1.55), (50.5, .9), (55, 0)]


def blade():
    ss = sorted({a for a, _ in UP} | {a for a, _ in DOWN} | {19, 21, 23, 43, 45.5})
    row = lambda s: [(s, edge(s, UP), 0), (s, edge(s, UP) * .45 + min(edge(s, HEART), edge(s, UP)) * .55, .34 if s < 54 else 0), (s, min(edge(s, HEART), edge(s, UP) * .8), .52 if s < 54 else 0), (s, 0, .62 if s < 54 else 0),
                     (s, -min(edge(s, HEART), edge(s, DOWN) * .8), .52 if s < 54 else 0), (s, -edge(s, DOWN) * .45 - min(edge(s, HEART), edge(s, DOWN)) * .55, .34 if s < 54 else 0), (s, -edge(s, DOWN), 0)]
    piece("blade", [row(s) for s in ss if 24.4 <= s <= TIP])
    piece("tip_blade", [row(s) for s in ss if s >= TIP])


def rod(name, stations, sides=8):
    """A round piece: (s, radius)."""
    piece(name, [[(s, r * math.cos(math.pi * i / (sides // 2)), r * abs(math.sin(math.pi * i / (sides // 2)))) for i in range(sides // 2 + 1)] for s, r in stations])


def build():
    # the pommel: a red stone in a crown of thorns
    thorn("pommel_end", [(1.1, 0, .95), (.6, 0, .5), (0, 0, .02)], .5)
    rod("pommel", [(.8, .5), (1.4, 1.15), (2.7, 1.45), (4.0, 1.1), (5.0, .62)])
    for i, (s, w, a, L) in enumerate(((1.7, 1.0, 118, 1.5), (1.7, -1.0, -118, 1.5), (3.7, 1.0, 62, 1.7), (3.7, -1.0, -62, 1.7), (2.6, 1.2, 95, .8), (2.6, -1.2, -95, .8))):
        c, n = math.cos(math.radians(a)), math.sin(math.radians(a))
        thorn("pommel_thorn_%d" % i, [(s - c * .3, w - n * .3, .55), (s + c * L * .5, w + n * L * .5, .42), (s + c * L + .15, w + n * L, .02)], .34)
    # the grip: the second stone, rings
    rod("grip_low", [(4.9, .62), (5.5, .8), (6.1, .5), (7.0, .55)])
    rod("grip_stone", [(6.9, .55), (7.6, .85), (8.5, 1.05), (9.4, .85), (10.0, .6)])
    for k in (1, -1): thorn("grip_thorn_" + "ud"[k < 0], [(7.6, .6 * k, .4), (7.0, 1.2 * k, .3), (6.2, 1.55 * k, .02)], .25)
    rod("grip", [(9.9, .62), (10.3, .74), (10.7, .52), (14.2, .52), (14.7, .7), (15.0, .6)])
    rod("collar", [(14.8, .95), (15.2, 1.1), (15.6, .85), (16.0, 1.1), (16.4, .9), (16.8, 1.25), (17.6, 1.3)])
    # the guard: a knot of black horn
    piece("guard", [[(s, a, 0), (s, a * .55, d), (s, 0, d * 1.15), (s, -b * .55, d), (s, -b, 0)] for s, a, b, d in ((16.6, .9, .9, .9), (17.4, 2.2, 1.9, 1.15), (18.6, 3.1, 2.9, 1.25), (20.0, 2.7, 3.2, 1.2), (21.4, 2.6, 2.8, 1.1), (22.8, 2.9, 2.5, .95), (24.4, 2.3, 2.2, .7))])
    # the great hook on one side: up from the knot, one horn back over the hand, one ahead
    piece("hook", [[(20.6, 2.4, 0), (18.9, 2.3, .75), (17.0, 1.7, 0)], [(19.9, 3.6, 0), (18.3, 3.3, .8), (16.4, 2.6, 0)], [(19.5, 4.1, 0), (17.4, 4.3, .75), (15.4, 3.0, 0)],
                   [(17.0, 5.6, 0), (15.8, 4.8, .7), (14.2, 3.1, 0)], [(14.4, 6.05, 0), (13.8, 4.6, .6), (12.8, 2.95, 0)], [(12.2, 5.2, 0), (12.0, 3.9, .5), (11.4, 2.45, 0)], [(11.9, 4.1, 0), (10.4, 3.3, .4), (9.6, 2.35, 0)], [(8.9, 3.35, 0), (8.6, 2.95, .25), (8.4, 2.5, 0)], [(6.9, 2.85, 0), (6.9, 2.8, 0), (6.9, 2.75, 0)]])
    thorn("hook_horn", [(15.6, 5.0, .9), (17.2, 5.4, .62), (19.4, 5.45, .02)], .4)
    thorn("hook_barb", [(12.6, 4.7, .6), (11.9, 5.5, .35), (11.4, 6.0, .02)], .3)
    # the horn behind it, looking back, and the thorns down the blade
    piece("horn", [[(26.0, 2.0, 0), (24.6, 1.8, .6), (22.4, 2.2, 0)], [(25.6, 3.3, 0), (24.4, 3.1, .5), (22.8, 3.0, 0)], [(24.9, 4.6, 0), (24.0, 4.2, .4), (22.9, 3.8, 0)], [(23.2, 4.7, 0), (22.7, 4.55, .25), (22.1, 4.3, 0)], [(20.9, 5.3, 0), (20.9, 5.25, 0), (20.9, 5.2, 0)]])
    thorn("horn_barb", [(24.6, 4.0, .5), (24.9, 4.8, .25), (24.7, 5.3, .02)], .25)
    thorn("flame_0", [(26.6, 1.8, .7), (26.2, 2.7, .4), (25.7, 3.5, .02)], .25)
    # the other side: two hooks, the first looking back, the second ahead
    piece("claw_back", [[(20.0, -2.4, 0), (18.8, -2.3, .6), (17.4, -1.6, 0)], [(19.6, -3.8, 0), (18.6, -3.4, .55), (17.6, -2.6, 0)], [(19.0, -4.9, 0), (18.0, -4.1, .4), (17.2, -3.0, 0)], [(17.0, -4.3, 0), (16.7, -3.6, .3), (16.4, -2.9, 0)], [(15.8, -2.6, 0), (15.8, -2.55, 0), (15.8, -2.5, 0)]])
    piece("claw_ahead", [[(23.6, -2.0, 0), (22.0, -2.2, .6), (20.2, -2.4, 0)], [(22.4, -3.4, 0), (21.5, -3.4, .5), (20.4, -3.3, 0)], [(22.4, -4.5, 0), (21.6, -4.4, .35), (20.9, -4.4, 0)], [(23.6, -5.4, 0), (23.5, -5.45, 0), (23.4, -5.5, 0)]])
    thorn("flame_1", [(25.4, -1.8, .7), (25.2, -2.8, .4), (24.8, -3.7, .02)], .25)
    blade()


# ================================================================= the drawing
def art():
    q = 4; H = int(2 * W0 * K * q); L = 56 * K * q
    P = lambda s, w: ((s + .5) * K * q, (W0 - w) * K * q)
    v, u = np.mgrid[0:H, 0:L] / (K * q); s, w = u - .5, W0 - v
    r = np.random.default_rng(145)

    def noise(cx, cy):
        g = r.random((cy + 2, cx + 2)); X, Y = u / 56 * cx, v / (2 * W0) * cy; i, j = X.astype(int), Y.astype(int); fx, fy = X - i, Y - j
        return (g[j, i] * (1 - fx) + g[j, i + 1] * fx) * (1 - fy) + (g[j + 1, i] * (1 - fx) + g[j + 1, i + 1] * fx) * fy
    cloud = noise(30, 10) * .6 + noise(80, 26) * .4
    facet = np.abs(((s * .55 + np.abs(w) * 1.25 + cloud * 1.2) % 1.5) / 1.5 - .5) * 2  # the grain of the horn, slanting back from the axis
    img = tones(BLACK, 1.5 + 1.7 * (facet > .72) - 1.0 * (facet < .16) + (cloud - .5) * 1.6)
    # dark red towards every edge that is not the point: the further from the axis the redder
    far = np.interp(s, [0, 5, 6.8, 8.5, 10, 13, 16, 19, 21, 23, 25, 27, 30, 33], [9, 9, 2.4, 2.75, 3.3, 4.6, 4.6, 4.3, 3.9, 3.0, 2.0, 1.65, 1.5, 1.9])
    far = np.where((w < 0) & (s < 20.5), 3.3, far)
    red = (np.abs(w) - far + (cloud - .5) * 1.1) / 1.0
    red = np.maximum(red, (9.4 - s) / 1.2 * (w > 2.2))
    red = np.where(s > TIP - .6 * cloud, -9, red)
    R = tones(RED, 2.0 + 1.3 * np.clip(red, 0, 1.6) + 1.2 * (facet > .72) - 1.0 * (facet < .16))
    img = np.where((red > 0)[..., None], R, img)
    # the point: black glass, cut in long slanting planes; its edge catches a little light
    e = np.where(w > 0, np.interp(s, *zip(*UP)), np.interp(s, *zip(*DOWN)))
    cut = ((s * .32 + np.abs(w) * .95 + (cloud - .5) * .5) % 1.0); rim = e - np.abs(w)
    T = tones(BLACK, 1.2 + 1.6 * (cut > .80) - .9 * (cut < .14) + 1.6 * (rim < .22) + .9 * ((w > 0) & (np.abs(w) < e * .5)))
    img = np.where((s > TIP - .6 * cloud)[..., None], T, img)
    # the handle: bound in black, gold rings
    grip = (s > 10.6) & (s < 14.3) & (np.abs(w) < 1); wind = ((s * 1.6 + w * .8) % 1)
    img = np.where(grip[..., None], tones(BLACK, 2.2 + 1.2 * (wind > .62) - 1.6 * (wind < .2)), img)

    # gold: strokes in layers (ink under, body, light on the upper edge)
    ink, gold, lit = (Image.new("L", (L, H)) for _ in range(3)); di, dg, dl = (ImageDraw.Draw(i) for i in (ink, gold, lit))

    def line(pts, width, both=True, close=False):
        for k in (1, -1) if both else (1,):
            p = [P(a, b * k) for a, b in pts]; p = p + p[:1] if close else p
            for d, wd, o in ((di, width + .22, 0), (dg, width, 0), (dl, width * .34, -width * .22)):
                p2 = [(x, y + o * K * q) for x, y in p]; n = max(1, int(wd * K * q))
                d.line(p2, fill=255, width=n, joint="curve")
                for x, y in p2: d.ellipse((x - n / 2, y - n / 2, x + n / 2, y + n / 2), fill=255)

    def curve(pts, n=14):
        """A smooth line through the points."""
        p = [pts[0]] + list(pts) + [pts[-1]]; out = []
        for i in range(1, len(p) - 2):
            a, b, c, d = (np.array(x, float) for x in p[i - 1:i + 3])
            for t in np.linspace(0, 1, n, endpoint=False): out.append(tuple(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3)))
        return out + [tuple(pts[-1])]
    # the frame of the heart: a double line down to a long point
    line([(a, b * .98) for a, b in HEART[2:]], .26)
    line([(31.5, .85), (36, .95), (40, .72), (42.6, .3), (43.4, 0)], .12)
    line([(25, 0), (31.2, 0)], .2, False)
    line(curve([(29.0, 0), (30.2, .5), (31.4, .85)]), .16); line(curve([(31.4, 0), (32.3, .42), (33.6, 0)]), .14); line([(33.6, 0), (39.5, 0)], .10, False)
    # the knot of the guard: loops crossing, thorns running out into the hooks
    for c in ([(17.4, 0), (18.3, 1.2), (19.7, 1.35), (20.8, .3), (21.9, -.9), (23.1, -.8), (24.2, .1), (25.2, .95)], [(17.2, .9), (18.4, 2.0), (19.9, 2.1), (21.2, 1.2), (22.5, 1.5), (23.9, 1.6), (25.2, .95)],
              [(18.5, 0), (19.3, .55), (20.2, 0)], [(21.4, 0), (22.4, .4), (23.6, 0), (25, 0)], [(23.0, 1.5), (23.6, 2.3), (24.3, 3.2)], [(20.4, 1.7), (21.3, 2.3), (21.9, 2.4)]): line(curve(c), .27)
    line(curve([(18.8, 2.0), (18.6, 3.0), (17.2, 4.0), (15.5, 4.3), (13.6, 4.2), (12.0, 3.6)]), .3, False); line(curve([(17.9, 3.6), (18.6, 3.9), (18.9, 3.6)]), .22, False)
    line(curve([(15.5, 4.3), (15.9, 5.1), (16.8, 5.4)]), .22, False); line(curve([(14.2, 4.3), (13.6, 5.1), (12.9, 5.0)]), .22, False); line(curve([(16.4, 4.2), (15.6, 3.6), (14.6, 3.6)]), .18, False)
    line(curve([(19.0, -2.0), (18.8, -3.0), (18.2, -3.8)]), .24, False); line(curve([(21.2, -2.0), (21.7, -3.0), (21.5, -3.8)]), .24, False)
    for a in (15.2, 16.0, 16.8, 14.7, 10.3, 5.5, 6.0): line([(a, -1.5), (a, 1.5)], .24, False)
    # the pommel and the second stone: gold all over, thorns too
    dg.rectangle((*P(-1, 3.4), *P(5.0, -3.4)), fill=255); dg.polygon([P(6.0, 2), P(9.9, 1.3), P(9.9, -1.3), P(6.0, -2)], fill=255)
    for c, rx, ry in ((2.7, 1.0, .72), (8.5, .72, .48)):
        di.ellipse((*P(c - rx - .3, ry + .3), *P(c + rx + .3, -ry - .3)), fill=255); dg.ellipse((*P(c - rx - .16, ry + .16), *P(c + rx + .16, -ry - .16)), fill=0)
        dg.ellipse((*P(c - rx - .5, ry + .5), *P(c + rx + .5, -ry - .5)), outline=255, width=int(.24 * K * q))
    ink, gold, lit = (np.array(i) > 127 for i in (ink, gold, lit))
    img[ink] = BLACK[0]
    img[gold] = tones(GOLD, 2.3 + 1.3 * (facet > .66) - 1.2 * (facet < .22) + (cloud - .5) * 1.5)[gold]
    img[lit & gold] = GOLD[4]
    for c, rx, ry in ((2.7, 1.0, .72), (8.5, .72, .48)):
        d = np.hypot((s - c) / rx, w / ry); m = d < 1
        img[m] = tones(STONE, 2.6 - 1.9 * d + 1.4 * (np.hypot((s - c) / rx + .3, w / ry - .35) < .28) + .8 * (d > .5) * ((s - c) / rx - w / ry > .55))[m]
    im = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).resize((L // q, H // q), Image.BOX).convert("RGBA")
    full = Image.new("RGBA", (S, S)); full.paste(im, (0, 0)); return full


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


def hot(parts):
    """The same blade as it glows (0.147, his fourth M1): the black turned to dark red, what was light in it to fire, brightest along the edges. IgrisSword.heat lays it over the other."""
    a = np.array(parts).astype(float); k = a[..., :3] @ [.4, .35, .25] / 255; v, u = np.mgrid[0:S, 0:S] / K; s, w = u - .5, W0 - v
    e = np.where(w > 0, np.interp(s, *zip(*UP)), np.interp(s, *zip(*DOWN))); rim = np.clip(1 - (e - np.abs(w)) / .55, 0, 1) * (s > 25)
    t = np.clip(.28 + k * 1.5 + rim * .55, 0, 1); ramp = np.array([hx(c) for c in ("2A0004", "6E0610", "B80F18", "F0282A", "FF7A58", "FFD9BC")], float)
    img = np.stack([np.interp(t * 5, range(6), ramp[:, i]) for i in range(3)], -1)
    return Image.fromarray(np.dstack([img, a[..., 3]]).astype(np.uint8), "RGBA")


if __name__ == "__main__":
    build(); parts = art(); hot(parts).save(OUT + "textures/entity/igris_sword_hot.png"); parts.save(OUT + "textures/entity/igris_sword_parts.png"); model(parts)
