"""0.203: Genos' looks, after the user's seven pictures: python tools/genosskin.py   (~10 s)

0.221: ALL OF IT MADE AGAIN after the user's picture 12, in boxes painted on one grid of squares (PIX); before: git tag genos-prima. The next lines are where the first one came from.
Arms: pictures 1 and 3 (black blades, rings, talons; the hand closed). Hair and eyes: all of them (black eyes, irises of fire; no nose, no mouth).
Trousers: picture 1 (blue jeans, laced down the side). Shirt: pictures 6 and 7 (white, no sleeves, wide open collar).
Writes skins/genos.bbmodel (opens in Blockbench), genos_skin.png (the painted body), genos_parts.png, genos_embers.png and the icon of the wheel: do not touch those by hand.
Pieces with "ember" in their name are the parts of the arms that catch fire: black in genos_parts.png, fire in genos_embers.png (same places on both sheets), which
FighterSkin lays over them as much as FighterSkin.kindle says (his M1s will: the user's wish).
STILL TO COME, when the user asks: the slits of fire on the chest (picture 6; VENTS says where they go): the shirt is left smooth there.
Also STILL TO COME, only when the user asks (0.221, picture 12): the fire on the arms (the lines between the plates and a whole fist aglow; the ember_ pieces are ready, black) and the smoke rising from the arms and shoulders.
Model space, in pixels: +Y up, +X HIS RIGHT, -Z ahead; everything goes through his build (FighterSkin.shapeGenos). Uses the tools of igrisskin.py.
"""
import json, math, os, sys
import numpy as np
from PIL import Image
import igrisskin as G
import muichiroskin as M
from igrisskin import blade, body, hx, loft, pair, tones
from muichiroskin import Sheet, read, rect

OUT = G.OUT
G.S = 2048; G.atlas = np.zeros((G.S, G.S, 4), np.uint8)
HOT = False
METAL = [hx(c) for c in ("0E0E11", "1B1B1F", "29292E", "3A3A40", "4F4F56", "68686F", "8B8B93")]
COLD = [hx(c) for c in ("050507", "0C0C10", "15161B", "23252C")]
FIRE = [hx(c) for c in ("D93A00", "FF6A08", "FF9718", "FFC22E", "FFEC86")]
BLOND = [hx(c) for c in ("5E4D2A", "85703E", "A38D4E", "BFA95F", "D6C274", "E8D98C")]
SKIN = [hx(c) for c in ("B07F6C", "D2A590", "E9CBB6", "F3DDCB")]
WHITE = [hx(c) for c in ("7C8A9A", "A3B2C2", "C2D0DC", "D9E4EC", "ECF3F7")]
TROUSERS = [hx(c) for c in ("0A0A0B", "121213", "1A1A1C", "242426", "323235")]
GOLD = [hx(c) for c in ("8A6A14", "B8921F", "DDB82F", "F8E04A")]
SHOE = [hx(c) for c in ("0E0E10", "1D1D20", "303034", "4A4A50", "66666D")]
VENTS = [((1.0, 21.9), (2.3, 22.8)), ((1.1, 20.7), (2.9, 21.7)), ((1.2, 19.5), (2.9, 20.3)), ((1.2, 18.3), (2.6, 18.9))]  # (ends of the slits, right half of the chest; the left one the same)


# ================================================================= the little squares: everything is made of boxes painted on one grid, 16 squares to the width of the head, as in the user's picture
PIX = .5


def chance(c, n, k=0.):
    """A number from 0 to 1 for each square (c = its place, n = the side it is on)."""
    h = np.sin(c @ np.array([12.99, 78.23, 37.72]) + 9.7 * (np.abs(np.round(n)) @ np.array([1., 2., 3.])) + k) * 43758.5
    return h - np.floor(h)


class Cells:
    """What a shade sees of one side of a box: p, n (outwards also on the left limbs), c = the square counted from the low corner, last = the last one, h and g = chance of the square and of the group of 2 x 2."""


def cube(group, name, x, y, z, shade, both=False, caps=(True, True), turned=None):
    lo, hi = np.array([x[0], y[0], z[0]], float), np.array([x[1], y[1], z[1]], float); last = np.maximum(np.ceil((hi - lo) / PIX - 1e-6) - 1, 0)
    def paint(a):
        C = Cells(); p = a.p.copy(); n = np.array(a.n, float); m = np.sign(p[..., 0].mean()) if both else 1
        p[..., 0] *= m; n[0] *= m; C.p, C.n, C.last = p, n, last; C.c = np.clip(np.floor((p - lo) / PIX + 1e-3), 0, last)
        w = np.floor(lo / PIX) + C.c; C.h = chance(w, n); C.g = chance(np.floor(w / 2), n, 3.); C.t = a.t
        return shade(C)
    r = lambda h: [[x[1], h, z[0]], [x[1], h, z[1]], [x[0], h, z[1]], [x[0], h, z[0]]]; rings = [r(y[0]), r(y[1])]
    if turned: rings = [[G.turn(q, turned[0], np.array(turned[1], float)) for q in k] for k in rings]
    (pair if both else loft)(group, name, rings, paint, caps)


def chart(rows, col, row, ink):
    """Little squares from letters; ink: letter -> colour. Letters that are not in it stay black."""
    out = np.zeros(col.shape + (3,)); W = len(rows[0]); grid = np.array([list(r.ljust(W, ".")) for r in rows]); at = grid[np.clip(row, 0, len(rows) - 1).astype(int), np.clip(col, 0, W - 1).astype(int)]
    for k, c in ink.items(): out[at == k] = c
    return out, at


# ================================================================= the face
# from the middle outwards, half units; b/B brow, k black, y/o/Y iris, s shade
FACE = {5: "...b....", 6: "..bBBBb.", 7: ".bBb....", 8: "..kyykk.", 9: "..kYykk.", 10: "..ssss..", 12: ".......G", 13: "......GK", 14: "......KG", 15: ".......K"}
CHEEK = ["hhhhhhhhhhhhhhhh"] * 5 + ["ddhhhhhhhhhhhhhh", "dddddeeehhhhhhhh", "sssdseEEehhhhhhh", "sssGKsEEehhhhhhh", "ssdKGseEeshhhhhh", "ssGKdsseedKhhhhh", "ssKGdsssdKGKhhhh", "KGKdsssssKKGKhhh", "GKGdssssssGKKhhh", "KGdsssssssdKKKhh", "Kdssssssssssdddd"]  # one side of the head, from the front to the back


def face_picture():
    s = Sheet(8, 8, SKIN[2], 32, 4); sq = lambda c, r, col, k=1, dx=0, dy=0: s.d.rectangle([round((c + dx) * s.o / 2), round((r + dy) * s.o / 2), round((c + dx + k) * s.o / 2) - 1, round((r + dy + k) * s.o / 2) - 1], fill=tuple(int(v) for v in col))
    rng = np.random.default_rng(5); mid = SKIN[2] * .72 + SKIN[1] * .28; pale = SKIN[2] * .6 + SKIN[3] * .4
    for r in range(16):
        for c in range(16):
            q = rng.random(); col = (SKIN[1] * .6 + SKIN[2] * .4) if r < 6 else mid if q < .05 or r == 15 else pale if q > .93 else SKIN[2]; sq(c, r, col)
    ink = dict(b=hx("8A7040"), B=hx("6A5430"), k=hx("0B0A0D"), y=GOLD[3], Y=GOLD[3], s=mid, G=METAL[3], K=METAL[1])
    for c, r, w, h in ((6.5, 13, 3, 1), (7.7, 10, .6, 1)): s.d.rectangle([round(c * s.o / 2), round(r * s.o / 2), round((c + w) * s.o / 2) - 1, round((r + h) * s.o / 2) - 1], fill=tuple(int(v) for v in SKIN[1] * (.9 if w > 1 else .6) + SKIN[2] * (.1 if w > 1 else .4)))  # the mouth and a hint of a nose, as in the picture ("copy it just as you see it"; until 0.212 he had neither)
    for r, row in FACE.items():
        for d, l in enumerate(row):
            if l == ".": continue
            for c, m in ((8 + d, 1), (7 - d, -1)): sq(c, r, ink[l])
    for m in (1, -1):  # inside the iris, finer: deep gold round it, a pupil of fire high up, a spark
        x = 11 if m > 0 else 3
        for dx, dy, col in [(i * .5, j * .5, GOLD[2]) for i in range(4) for j in range(4) if i in (0, 3) and j in (0, 3) or j == 3] + [(.5, .5, GOLD[1]), (1., .5, GOLD[1]), (.5, 0, GOLD[0]), (1., 0, GOLD[0]), (.5, 1., hx("FFF6B8")), (1., 1., hx("FFF6B8"))]: sq(x, 8, col, .5, dx, dy)
    return s.done()


def head():
    """0.221: the face of the user's picture 12: golden irises in black, dark plates along the jaw and behind the ear."""
    H = "head"; G.K = 32; f = face_picture(); front = lambda a: read(f, 4 - a.p[..., 0], 32 - a.p[..., 1], 8, 8)
    ink = dict(s=SKIN[2], d=SKIN[1] * .5 + SKIN[2] * .5, e=SKIN[1], E=SKIN[0] * .45 + SKIN[1] * .55, G=METAL[3], K=METAL[1], h=BLOND[0])
    def side(a):
        if a.n[1] < -.35: return tones(SKIN, 1.1 + 0 * a.t)
        if a.n[2] > .5: return np.where((a.p[..., 1] > 25)[..., None], BLOND[0], METAL[1])
        return chart(CHEEK, np.floor((a.p[..., 2] + 4) * 2), np.floor((32 - a.p[..., 1]) * 2), ink)[0]
    loft(H, "face", [rect(32, 4, 4), rect(24, 4.0, 4.0)], lambda a: front(a) if a.n[2] < -.45 else side(a), (False, True))
    pair(H, "glow_iris", [[[x, y, z] for x, y in ((2.5, 28), (1.5, 28), (1.5, 27), (2.5, 27))] for z in (-3.98, -4.03)], front, (False, True))  # always alight
    G.K = 8; dark = plate(1.7)
    cube(H, "jaw", (3.5, 4.07), (24.5, 26.0), (-4.07, -2.5), dark, True); cube(H, "jaw_rear", (3.9, 4.07), (25.0, 26.5), (.5, 2.0), dark, True)
    cube(H, "ear", (3.95, 4.4), (27.0, 29.0), (-1.4, .4), lambda C: tones(SKIN, 1.6 - .9 * ((C.c[..., 1] > 0) & (C.c[..., 1] < 3) & (C.c[..., 2] > 0) & (C.c[..., 2] < 3)) + .5 * C.n[1]), True)


# ================================================================= the hair: square locks side by side, in layers, a flat top with little slabs lifted from it (the user's picture 12)
def hair_shade(tone):
    def f(C):
        up = C.last[1] - C.c[..., 1]; across = 0 if abs(C.n[2]) > .5 else 2
        run = np.sin(np.floor((C.c[..., 1] + tone * 3) / 3) * 12.9 + tone * 71.3) * 43758.5; run = run - np.floor(run)  # (a lock changes tone in long pieces, not square by square)
        t = tone + 1.2 * (run - .5) + .8 * (C.h > .93) + .6 * C.n[1] - .35 * (C.n[2] > .5) - .8 * (C.c[..., 1] < 1) - .4 * (C.c[..., 1] < 3) * (C.last[1] > 4)
        if C.n[1] > .5 and C.last[0] > 4: k = chance(np.stack([np.floor(C.c[..., 0] / 2), np.floor((C.c[..., 2] + 3 * (C.c[..., 0] // 2 % 2)) / 5), 0 * C.h], -1), C.n); t = tone + 2.4 * (k - .5) + .4 + .7 * (C.h > .92)  # (the top: locks lying side by side)
        return tones(BLOND, t)
    return f


def bar(name, side, u, wide, y0, y1, d0, d1, tone):
    a, b = u - wide / 2, u + wide / 2; s = hair_shade(tone)
    if side in "fb": cube("head", name, (a, b), (y0, y1), (-d1, -d0) if side == "f" else (d0, d1), s)
    else: cube("head", name, (d0, d1) if side == "r" else (-d1, -d0), (y0, y1), (a, b), s)


# how low each lock comes; the fringe from his right to his left, the sides from the front to the back
FRINGE = [27.5, 29.0, 29.5, 29.0, 30.0, 28.0, 30.0, 29.5, 29.0, 27.5]; FRINGE_TONE = [2.2, 3.5, 2.2, 3.7, 2.0, 3.6, 2.3, 3.4, 2.1, 3.0]
FRINGE_UP = [29.5, 30.5, 29.5, 31.0, 29.5, 30.0, 30.5, 29.5, 30.0]; UP_TONE = [4.4, 2.7, 4.7, 2.9, 4.6, 2.7, 4.8, 2.9, 4.4]
SIDE = [27.5, 28.5, 29.0, 28.5, 29.0, 28.0, 26.5, 25.5, 25.0, 25.0]; SIDE_TONE = [2.5, 3.4, 2.4, 3.6, 2.6, 3.3, 2.3, 3.2, 2.2, 2.8]
SIDE_UP = [30.0, 29.5, 30.5, 29.5, 30.0, 29.0, 27.5, 28.0, 27.0]; REAR = [25.0, 24.5, 25.5, 24.5, 25.0, 24.0, 25.0, 24.5, 25.5, 25.0]; REAR_UP = [28.0, 27.0, 28.5, 27.5, 28.0, 26.5, 28.0, 27.0, 28.0]
# the slabs lifted from the top: (x, z of the root, where they point: 0 = ahead, 90 = his right, lift, length, width, tone)
SLABS = [(-3.9, -3.65, -75, 12, 1.6, 1.0, 3.4), (-1.6, -3.15, 98, 21, 1.6, 1.0, 5.0), (0.7, -3.65, -112, 18, 1.6, 1.0, 4.3), (3.6, -3.65, 87, 18, 2.0, 1.0, 4.1), (-3.3, -1.25, -109, 15, 2.0, 1.0, 4.6), (-1.3, -1.25, -126, 15, 1.8, 1.0, 4.9), (1.0, -1.75, 140, 12, 1.8, 1.0, 3.7), (3.0, -1.75, 97, 12, 1.6, 1.0, 3.4),
         (-3.9, 0.75, -119, 21, 1.6, 1.0, 5.0), (-1.6, 0.25, 112, 18, 1.6, 1.0, 4.3), (1.3, 0.25, -112, 18, 2.0, 1.0, 4.1), (3.6, 0.75, 131, 15, 2.0, 1.0, 4.6), (-3.6, 2.65, -147, 15, 1.8, 1.0, 4.9), (-1.3, 2.15, -140, 12, 1.8, 1.0, 3.7), (0.7, 2.15, 140, 12, 1.6, 1.0, 3.4), (3.0, 2.65, 141, 21, 1.6, 1.0, 5.0)]


def hair():
    G.K = 8; H = "head"
    cube(H, "cap", (-4.3, 4.3), (29.5, 32.5), (-4.2, 4.3), hair_shade(1.6)); cube(H, "cap_rear", (-4.25, 4.25), (25.5, 30), (1.6, 4.3), hair_shade(1.2))
    cube(H, "crown_low", (-5.0, 5.0), (31.5, 33.0), (-5.0, 5.0), hair_shade(3.3)); cube(H, "crown_mid", (-4.5, 4.5), (33.0, 33.5), (-4.5, 4.5), hair_shade(3.7)); cube(H, "crown_top", (-3.5, 3.5), (33.4, 33.75), (-3.5, 3.5), hair_shade(4.1))
    for i in range(10):
        u = 4.5 - i; bar("low_front_%d" % i, "f", u, 1, FRINGE[i], 32.0, 3.9, 4.6 + .12 * (i % 2), FRINGE_TONE[i])
        for k, m in (("r", 0), ("l", 3)): bar("low_side_%s%d" % (k, i), k, i - 4.5, 1, SIDE[i] + (.5 if m and i in (2, 5) else 0), 32.0, 3.9, 4.6 + .12 * (i % 2), SIDE_TONE[(i + m) % 10])
        bar("low_back_%d" % i, "b", u, 1, REAR[i], 32.0, 3.9, 4.65 + .12 * (i % 2), SIDE_TONE[(i + 5) % 10])
    for i in range(9):  # the layer over it, half a lock aside
        u = 4 - i; top = 32.5 + .5 * (i % 2); bar("high_front_%d" % i, "f", u, 1, FRINGE_UP[i], top, 4.5, 5.1 + .14 * (i % 2), UP_TONE[i])
        for k, m in (("r", 0), ("l", 4)): bar("high_side_%s%d" % (k, i), k, i - 4, 1, SIDE_UP[(i + (1 if m and i < 5 else 0))], top, 4.5, 5.1 + .14 * (i % 2), UP_TONE[(i + m) % 9])
        bar("high_back_%d" % i, "b", u, 1, REAR_UP[i], top, 4.5, 5.15 + .14 * (i % 2), UP_TONE[(i + 2) % 9] - .3)
    for i, (x, z, way, lift, L, w, tone) in enumerate(SLABS):
        y = 33.8 if max(abs(x), abs(z)) < 3.3 else 33.55
        cube(H, "slab_%d" % i, (x - w / 2, x + w / 2), (y - .12, y + .12), (z - L, z), lambda C, tone=tone: tones(BLOND, tone + 1. * (C.g - .5) + .3 * C.n[1] - 1.2 * (C.n[1] < -.3)), turned=((lift, -way, 0), (x, y, z)))


# ================================================================= the shirt (white, no sleeves, torn at both flanks), the neck
# k black, n/m the metal under it, l/g shades, w/W white; his right on the left. The slits of fire of the breast (VENTS; picture 12: four rows a side, rows 3 to 9) are NOT here yet: the user will ask for them
FRONT = ["WWlnnmkkkkmnnlWW", "WWWWlgkkkkglWWWW", "WWWWWlgkkglWWWWW", "wWWWWWWllWWWWWWw", "wwWWWWWWWWWWWWww", "wwwWWWWllWWWWwww", "wwwWWWWwwWWWWwww", "lwwwWWWwwWWWwwwl", "lwwwwwwllwwwwwwl", "wllwwwwllwwwwllw",
         "wwllllggggllllww", "wkkwwwwllwwwwkkk", "wknnklwwwwwknnkk", "wwnmnkwwwwknmnkk", "wwknnlwwwwlnnkkk", "wwwkkwwwwwwwkkkk", "wwwwwwWwwwwwwwkw", "WWWwwwwwWWwwwwww", "lwwwWwwwwwwwWWWW", "lwwwwwlwwwwlwwwl", "wwwwwwwggwwwwwww"]
FLANK = ["wlkkkklw", "wlkkkklw", "wlkkkklw", "llkkkkll", "lwkkkklw", "wwlkklww", "wwwllwww", "wwwwwwww", "lwwwwwwl", "wllwwllw", "wwlllwww", "kkwwwwww", "kkknwwww", "nmkkwwww", "kknkwlww", "kkkwwwww", "kwwwwwww", "wwwwwwww", "wwwlwwww", "lwwwwwwl", "wwwwggww"]  # from the front to the back


def linen(at, h):
    """Letters to colours, a few squares lighter or darker."""
    t = np.select([at == "W", at == "w", at == "l", at == "g", at == "."], [4., 3., 2., 1., 4.], -1.); t = np.where(t >= 0, np.clip(t + (h > .95) - (h < .05), 1, 4), t); c = tones(WHITE, t)
    for l, k in (("k", 0), ("n", 2), ("m", 4)): c[at == l] = METAL[k]
    return c


def trunk():
    T = "torso"; G.K = 8; Y = [13.9, 14.6, 16.5, 19.5, 24]; W = [4.3, 4.25, 4.25, 4.25, 4.25]; F = [2.4, 2.4, 2.4, 2.4, 2.4]
    def shirt(a):
        p = a.p; r = np.floor((24 - p[..., 1]) * 2 + 1e-3); w, f = np.interp(p[..., 1], Y, W), np.interp(p[..., 1], Y, F)
        if a.n[1] > .7:
            c = np.floor(np.stack([p[..., 0], p[..., 1], p[..., 2]], -1) / PIX); return np.where(((np.abs(p[..., 0]) < 2.2) & (np.abs(p[..., 2]) < 1.9))[..., None], METAL[1], tones(WHITE, 3.6 + (chance(c, a.n) > .7)))
        if a.n[1] < -.7: return tones(WHITE, 0 * a.t)
        if abs(a.n[2]) > .5: u = np.floor((1 - p[..., 0] / w) * 8); rows = FRONT
        else: u = np.floor((p[..., 2] / f + 1) * 4); rows = FLANK
        h = chance(np.stack([u, r, 0 * u], -1), a.n, 4. * (a.n[0] > .5))
        if a.n[2] > .5: at = np.where(r < 1, "l", np.where((r == 9) | (r == 10) & (np.abs(u - 7.5) < 4), "l", np.where(h < .10, "g", "w"))); return linen(at, h)
        return linen(chart(rows, u, r, {})[1], h)
    loft(T, "shirt", [rect(y, w, f) for y, w, f in zip(Y[::-1], W[::-1], F[::-1])], shirt, (True, True))
    white = lambda C: tones(WHITE, 3.2 + .8 * C.n[1] + .9 * (C.h > .9) - .9 * (C.h < .1) - 1. * (C.c[..., 1] < 1) * (C.g < .3))
    for i, d in enumerate((.5, .1, .6, .3, .7, .2, .5, .3)):  # the hem, frayed
        x = 4.4 - 1.1 * i
        cube(T, "hem_front_%d" % i, (x - 1.1, x), (13.9 - d, 14.6), (-2.52, -2.3), white); cube(T, "hem_back_%d" % i, (x - 1.1, x), (13.9 - (d + .35) % .7, 14.6), (2.3, 2.52), white)
        if i < 4:
            z = -2.5 + 1.25 * i; cube(T, "hem_side_%d" % i, (4.1, 4.42), (13.9 - (d * 1.7) % .8, 14.6), (z, z + 1.25), white, True)
    cube(T, "strap", (2.35, 4.3), (23.9, 24.35), (-2.0, 2.1), white, True); cube(T, "strap_step", (1.85, 2.35), (23.9, 24.15), (-2.2, 2.2), lambda C: tones(WHITE, 1.4 + (C.h > .6)), True)
    cube(T, "neck", (-1.75, 1.75), (23.6, 25.9), (-1.75, 1.75), plate(1.0)); cube(T, "neck_ring", (-2.0, 2.0), (23.9, 24.5), (-2.05, 2.0), plate(2.2)); cube(T, "neck_front", (-1.0, 1.0), (23.5, 24.7), (-2.47, -1.9), plate(.6))


# ================================================================= the arms
def plate(light=2.0, edges=True, rough=1.0):
    """Dark grey metal in little squares; the upper row of a box lit, the lowest one dark."""
    def f(C):
        t = light + .45 + 1.1 * C.n[1] - .4 * C.n[2] + rough * (1.0 * (C.h > .86) - 1.0 * (C.h < .14) + .9 * (C.g - .5))
        if edges and abs(C.n[1]) < .5 and C.last[1] > 1: t = t + 1.0 * (C.c[..., 1] == C.last[1]) - 1.1 * (C.c[..., 1] == 0)
        return tones(METAL, t)
    return f


def fire(C):
    """What burns when the arms are alight, black until then (the user's wish); only for pieces with ember_ in their name."""
    return tones(FIRE, 1.2 + 2.2 * C.h) if HOT else tones(COLD, .8 + 1.2 * (C.h > .6) + .6 * C.n[1])


def arms():
    """0.221, after the user's picture 12: broad square shoulders, thick dark grey plates with lines of fire between them, a black joint in a frame of fire, big square fists.
    (Before: git tag genos-prima = 0.212; braccia-genos-lisce = round shells; braccia-genos-prima = blades, thorns and claws. No thorns: the user's wish.)"""
    G.K = 8; part = lambda name, x, y, z, s: cube("arm", name, x, y, z, s, True)
    part("pauldron_block", (3.75, 8.9), (22.3, 24.5), (-2.6, 2.6), plate(2.3)); part("pauldron_top", (4.1, 8.4), (24.5, 24.8), (-2.1, 2.1), plate(2.6))
    part("pauldron_ember_ring", (4.0, 8.75), (21.65, 22.35), (-2.4, 2.4), fire); part("pauldron_ember_dash", (6.5, 8.5), (23.3, 23.8), (-2.68, 2.68), fire); part("pauldron_ember_line", (6.0, 6.5), (24.5, 24.95), (-2.2, 2.2), fire)
    part("up_ember_core", (4.3, 8.1), (17.9, 21.8), (-1.95, 1.95), fire); part("up_out", (6.45, 8.6), (18.15, 21.7), (-2.3, 2.3), plate(2.1)); part("up_in", (3.85, 6.1), (18.15, 21.7), (-2.3, 2.3), plate(1.7))
    part("up_ember_frame", (4.95, 7.45), (19.7, 22.0), (-2.5, -2.2), fire); part("up_joint", (5.45, 6.95), (20.15, 21.6), (-2.95, -2.3), plate(1.2)); part("up_joint_eye", (5.95, 6.45), (20.6, 21.1), (-3.05, -2.9), plate(3.6, False))
    part("low_ember_elbow", (4.1, 8.3), (17.3, 18.3), (-2.1, 2.1), fire); part("low_elbow_cap", (4.75, 7.25), (17.0, 18.75), (2.0, 2.75), plate(2.6)); part("low_elbow_side", (8.2, 8.7), (17.4, 18.6), (-.9, .9), plate(1.4))
    part("low_ember_core", (4.2, 8.3), (14.4, 17.8), (-2.05, 2.05), fire); part("low_front", (6.4, 8.8), (14.75, 17.75), (-2.5, -.17), plate(2.3)); part("low_rear", (6.4, 8.8), (14.75, 17.75), (.17, 2.5), plate(2.0)); part("low_in", (3.65, 6.05), (14.75, 17.75), (-2.5, 2.5), plate(1.8))
    part("low_ember_dash", (7.0, 8.0), (15.9, 16.4), (-2.58, 2.58), fire); part("low_ember_wrist", (4.2, 8.2), (14.25, 14.8), (-2.15, 2.15), fire)
    hand()


def hand():
    """The closed fist, big and square: the four fingers in plates, dark between them, the thumb across. The fingers face his side, as the others' (x small = the palm, y small = the knuckles)."""
    part = lambda name, x, y, z, s: cube("arm", name, x, y, z, s, True)
    part("low_fist", (3.95, 8.5), (11.7, 14.25), (-2.6, 2.6), plate(.9)); part("low_back", (8.4, 8.95), (12.6, 14.1), (-2.45, 2.45), plate(2.7)); part("low_cuff", (3.8, 8.7), (13.75, 14.3), (-2.7, 2.7), plate(1.5))
    for i in range(4):
        z = -2.04 + i * 1.36; w = (z - .58, z + .58); flat = lambda t: plate(t, False, .35)
        part("low_knuckle_%d" % i, (7.3, 9.05), (11.15, 12.5), w, flat(3.6)); part("low_finger_%d_a" % i, (5.45, 7.15), (11.1, 12.2), w, flat(1.9)); part("low_finger_%d_b" % i, (3.65, 5.3), (11.15, 12.2), w, flat(2.9)); part("low_finger_%d_c" % i, (3.55, 4.3), (12.3, 13.5), w, flat(2.2))
    part("low_thumb_a", (5.6, 7.7), (12.65, 13.65), (-3.15, -2.5), plate(2.9, False)); part("low_thumb_b", (3.95, 5.5), (12.5, 13.5), (-3.05, -2.5), plate(2.1, False))


# ================================================================= the trousers (black, torn on his right thigh and knee) and the boots
TEAR = ["......", ".s....", "sss...", ".ss...", "..gg..", "..sg..", ".sg...", "s.g...", "ss....", "ssss..", "gsss..", ".ssg..", "g.g..."]  # from his right side inwards, from y = 10.5 down


def cotton(light=2.0):
    def paint(a):
        p = a.p; c = np.floor(p / PIX + 1e-3); h, g = chance(c, a.n), chance(np.floor(c / np.array([2, 3, 2])), a.n, 5.); q = tones(TROUSERS, light + 1.3 * (g - .5) + .7 * (h > .95) + .4 * (a.n[2] < -.5) - .3 * (a.n[2] > .5))
        if p[..., 0].mean() > .3 and (a.n[2] < -.5 or a.n[0] > .5) and abs(p[..., 1].mean() - 7) < 5:
            r = np.floor((10.5 - p[..., 1]) * 2); u = np.floor((4.3 - p[..., 0]) * 2) if a.n[2] < -.5 else np.where(p[..., 2] < -1.7, 0, 9); at = np.where(r < 0, ".", chart(TEAR, np.minimum(u, 5), r, {})[1])
            q = np.where((at == "s")[..., None], tones(SKIN, 2 - (h < .3) + (h > .8)), np.where((at == "g")[..., None], METAL[3], q))
        return q
    return paint


def legs():
    L = "leg"; c = 2.1; G.K = 8; r = lambda y, w, f, b=None, dx=0.: rect(y, w, f, b, cx=c + dx)
    pair(L, "thigh", [r(12.45, 2.22, 2.36, dx=.10), r(6.2, 2.0, 2.2, dx=.10)], cotton(), (False, False)); pair(L, "knee_cloth", [r(7.7, 2.08, 2.26, dx=.12), r(4.5, 2.0, 2.16, dx=.08)], cotton(), (False, False)); pair(L, "shin_cloth", [r(5.6, 1.98, 2.12, dx=.08), r(2.0, 1.98, 2.12, dx=.05)], cotton(), (False, False))
    band = lambda C: tones(SHOE, 1.3 + .9 * C.n[1] + .8 * (C.h > .8) - .7 * (C.h < .2) + 1.9 * (C.c[..., 1] == C.last[1]) * (abs(C.n[1]) < .5))
    cube(L, "boot", (.05, 4.3), (1.2, 2.75), (-2.3, 2.35), band, True)
    def toe(C): t = 1.4 + .8 * C.n[1] + .8 * (C.h > .8) - .7 * (C.h < .2); mid = (C.c[..., 0] > 1) & (C.c[..., 0] < C.last[0] - 1); return tones(SHOE, np.where(mid & (C.p[..., 2] < -2.3) & (C.n[1] > .5) | mid & (C.n[2] < -.5) & (C.c[..., 1] == C.last[1]), 4.0, t))
    cube(L, "shoe", (.1, 4.2), (.45, 1.5), (-3.4, 2.4), toe, True); cube(L, "sole", (0.0, 4.35), (0, .5), (-3.6, 2.55), lambda C: tones(SHOE, 3.2 + .8 * (C.h > .7) - .9 * (C.h < .2) - 2.5 * (C.n[1] < -.5)), True)


def waist():
    """One pair with the legs (0.204: the block of the hips stood out: the user did not want it). A black belt, a yellow sash knotted at the front with one end hanging on his left."""
    R = "root"; G.K = 8
    loft(R, "filling", [rect(12.3, 4.2, 2.22), rect(11.0, 3.9, 2.18), rect(10.5, 2.4, 1.6)], cotton(1.3), (False, True)); loft(R, "waist", [rect(13.6, 4.27, 2.28), rect(12.5, 4.62, 2.34), rect(11.85, 4.80, 2.34)], cotton(1.7), (False, False))
    cube(R, "belt", (-4.4, 4.4), (12.9, 14.0), (-2.44, 2.44), lambda C: tones(SHOE, .8 + (C.h > .75)), caps=(True, True))
    gold = lambda C: tones(GOLD, 2.1 + .8 * C.n[1] + .9 * (C.h > .7) - 1.0 * (C.h < .25) - .8 * (np.abs(C.n[0]) > .5))
    cube(R, "sash", (-1.25, 2.0), (12.85, 13.6), (-2.72, -2.4), gold); cube(R, "sash_knot", (-1.75, -.75), (12.6, 13.35), (-2.95, -2.4), gold); cube(R, "sash_end", (-1.7, -1.0), (10.6, 12.7), (-2.88, -2.62), gold)


# ================================================================= the painted body (what is seen in first person: the right arm)
def paint_skin():
    im = np.zeros((256, 256, 4), np.uint8); k = 4
    def region(u, v, w, h, fn):
        Y, X = np.mgrid[0:h * k, 0:w * k]; im[v * k:(v + h) * k, u * k:(u + w) * k, :3] = np.clip(fn((X + .5) / k, (Y + .5) / k), 0, 255); im[v * k:(v + h) * k, u * k:(u + w) * k, 3] = 255
    def limb(u, v, w, h, d, fn):
        for n, (a, b, W, H) in dict(right=(u, v + d, d, h), front=(u + d, v + d, w, h), left=(u + d + w, v + d, d, h), back=(u + 2 * d + w, v + d, w, h), top=(u + d, v, w, d), bottom=(u + d + w, v, w, d)).items(): region(a, b, W, H, lambda X, Y, n=n, W=W: fn(n, X, Y, W))
    face = face_picture(); flat = lambda c, X: np.broadcast_to(c, X.shape + (3,))
    limb(0, 0, 8, 8, 8, lambda n, X, Y, w: read(face, X, Y, 8, 8) if n == "front" else flat(SKIN[1], X) if n == "bottom" else flat(BLOND[1], X))
    limb(16, 16, 8, 12, 4, lambda n, X, Y, w: np.where((Y > 9.6)[..., None], TROUSERS[2], WHITE[3]))
    def arm(n, X, Y, w):
        if n == "top": return flat(METAL[1], X)
        if n == "bottom": return tones(METAL, 2.2 - 1.8 * (X % 1 < .26) + 1.2 * (Y % 2 < .5))
        X, Y = (np.floor(X * 2) + .5) / 2, (np.floor(Y * 2) + .5) / 2; k = Y % 3; q = np.where(k < .5, 3.2, np.where(k > 2.5, 0, 2.0)) + 1.0 * (np.sin(X * 91.7 + Y * 47.3) > .6) - 1.0 * (np.sin(X * 91.7 + Y * 47.3) < -.7)  # blocks one below the other, as arms()
        q = np.where(Y > 9.5, np.where(X % 1 < .5, 2.0, 1.3) - 1.2 * (np.abs(Y - 10.75) < .3) + 1.6 * (Y < 10), q)                                                                                          # the fingers
        return tones(METAL, q)
    limb(40, 16, 4, 12, 4, arm); limb(32, 48, 4, 12, 4, arm)
    leg = lambda n, X, Y, w: np.where((Y > 10.6)[..., None], tones(SHOE, 1 + 0 * X), tones(TROUSERS, 2 + 0 * X)); limb(0, 16, 4, 12, 4, leg); limb(16, 48, 4, 12, 4, leg)
    return Image.fromarray(im)


def build():
    M.clean(); head(); hair(); trunk(); waist(); legs(); arms(); return G.atlas.copy()


if __name__ == "__main__":
    T = OUT + "textures/entity/"
    cold = build(); HOT = True; hot = build(); same = (cold == hot).all(-1); hot[same] = 0
    skin, parts = paint_skin(), Image.fromarray(cold); skin.save(T + "genos_skin.png"); parts.save(T + "genos_parts.png"); Image.fromarray(hot).save(T + "genos_embers.png")
    G.S = 1024; M.write("genos", [("genos_skin.png", skin), ("genos_parts.png", parts)], size=2048)  # (1024: what the body borrowed from Gojo counts in)
    if len(sys.argv) < 2:  # the icon of the wheel (any argument: without it)
        os.environ["BGWHO"] = "genos"
        import akazapreview as sp
        face = np.array(sp.render(22, -4, "stand", 25, 27.6, 512, 512)).astype(float); y, x = np.mgrid[0:512, 0:512] / 255.5 - 1; bg = (np.abs(face - (45, 25, 45)).max(-1) < 1)[..., None]
        halo = np.clip(1.15 - np.hypot(x, y), 0, 1)[..., None] * np.array([225, 96, 16]) + np.array([24, 9, 3])
        Image.fromarray(np.clip(np.where(bg, halo, face * 1.12), 0, 255).astype(np.uint8)).convert("RGBA").resize((256, 256), Image.LANCZOS).save(OUT + "textures/gui/character_genos.png")
