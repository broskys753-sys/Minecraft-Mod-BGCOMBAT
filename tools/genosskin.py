"""0.203: Genos' looks, after the user's seven pictures: python tools/genosskin.py   (~10 s)

Arms: pictures 1 and 3 (black blades, rings, talons; the hand closed). Hair and eyes: all of them (black eyes, irises of fire; no nose, no mouth).
Trousers: picture 1 (blue jeans, laced down the side). Shirt: pictures 6 and 7 (white, no sleeves, wide open collar).
Writes skins/genos.bbmodel (opens in Blockbench), genos_skin.png (the painted body), genos_parts.png, genos_embers.png and the icon of the wheel: do not touch those by hand.
Pieces with "ember" in their name are the parts of the arms that catch fire: black in genos_parts.png, fire in genos_embers.png (same places on both sheets), which
FighterSkin lays over them as much as FighterSkin.kindle says (his M1s will: the user's wish).
STILL TO COME, when the user asks: the slits of fire on the chest (picture 6; VENTS says where they go): the shirt is left smooth there.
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
METAL = [hx(c) for c in ("060609", "0E0F13", "181A20", "272A32", "42464F", "777C86", "C3C8CF")]
COLD = [hx(c) for c in ("050507", "0C0C10", "15161B", "23252C")]
FIRE = [hx(c) for c in ("D93A00", "FF6A08", "FF9718", "FFC22E", "FFEC86")]
BLOND = [hx(c) for c in ("5A4729", "8A7143", "B69C64", "D6BF86", "EBDAA8", "F8EFCE")]  # (light, towards sand: the user's wish)
SKIN = [hx(c) for c in ("A97D66", "D0A68C", "EBC8AE", "F6DCC6")]
WHITE = [hx(c) for c in ("7F8794", "A9B0BC", "CDD2DA", "E6E9EE", "F8F9FB")]
JEANS = [hx(c) for c in ("0B1020", "151E38", "212E52", "2F406C", "415586", "5A6F9F")]
SHOE = [hx(c) for c in ("08090C", "121419", "1E2128", "31353F", "4A505C")]
VENTS = [((1.0, 21.9), (2.3, 22.8)), ((1.1, 20.7), (2.9, 21.7)), ((1.2, 19.5), (2.9, 20.3)), ((1.2, 18.3), (2.6, 18.9))]  # (ends of the slits, right half of the chest; the left one the same)


# ================================================================= the face
def eye_rows():
    """Half of the face from its middle outwards, four pixels to a unit, as Gojo's eyes: k black, o/y fire, p pupil, b brow, s shade."""
# 0.206, the user's picture: a thick straight brow lying on the eye, low by the nose and high outside; black, wide, round below; the iris near the nose, cut by the brow
    return {15: "..........bbbb..", 16: ".......bbbbbbb..", 17: "....bbbbbkkkkk..", 18: "...bbkyyokkkk...", 19: "...kkywpyokk....", 20: "....kkoyokk....."}  # (narrow and short: the user's wish)


INK = dict(k=hx("08070A"), p=hx("1A0A06"), o=FIRE[1], y=FIRE[3], w=hx("FFF3B0"), b=hx("4A3620"), s=SKIN[1])


def face_picture():
    s = Sheet(8, 8, SKIN[2], 32, 4); shade = SKIN[1] * .55 + SKIN[2] * .45
    s.poly([(0, 0), (8, 0), (8, 3.7), (7.2, 3.4), (6.4, 3.9), (5.4, 3.4), (4.6, 4.0), (4, 3.5), (3.2, 4.0), (2.4, 3.4), (1.6, 3.9), (.8, 3.4), (0, 3.7)], shade)  # under the fringe
    for m in (0, 1): s.poly([(abs(8 * m - x), y) for x, y in ((0, 5), (.35, 6.2), (1.1, 7.3), (2.2, 8), (0, 8))], shade)  # the jaw
    for y, row in eye_rows().items():
        for d, c in enumerate(row):
            if c == ".": continue
            for x in (16 + d, 15 - d): s.d.rectangle([round(x * s.o / 4), round(y * s.o / 4), round((x + 1) * s.o / 4) - 1, round((y + 1) * s.o / 4) - 1], fill=tuple(int(v) for v in INK[c]))
    return s.done()  # (no nose, no mouth: the user's wish)


def head():
    H = "head"; G.K = 32; f = face_picture()
    def side(a):
        if a.n[1] < -.35: return tones(SKIN, 1.1 + 0 * a.t)
        y, z = a.p[..., 1], a.p[..., 2]; dark = y > 25.4 if a.n[2] > .5 else (y > 28.6) | (z > 1.2) & (y > 26.2)
        return np.where(np.broadcast_to(dark, a.t.shape)[..., None], BLOND[0], tones(SKIN, 1.7 + 0 * a.t))
    loft(H, "face", [rect(31.9, 3.4, 3.3), rect(30.9, 4.0, 4.0), rect(24, 4.0, 4.0)], lambda a: np.where((a.p[..., 1] > 30.6)[..., None], BLOND[0], read(f, 4 - a.p[..., 0], 32 - a.p[..., 1], 8, 8)) if a.n[2] < -.45 else side(a), (False, True))
    # the irises: always alight
    rows = eye_rows(); ys = [y for y, r in rows.items() if "y" in r or "w" in r]; ds = [d for r in rows.values() for d, c in enumerate(r) if c in "oyw"]
    x0, x1, y0, y1 = min(ds) / 4, (max(ds) + 1) / 4, 32 - (max(ys) + 1) / 4, 32 - min(ys) / 4
    pic = lambda a: read(f, 4 - a.p[..., 0], 32 - a.p[..., 1], 8, 8)
    pair(H, "glow_iris", [[[x1, y1, z], [x0, y1, z], [x0, y0, z], [x1, y0, z]] for z in (-3.98, -4.03)], pic, (False, True))
    G.K = 8
    pair(H, "ear", [rect(28.4, .34, .8, cx=4.25, cz=-.7), rect(26.0, .26, .5, cx=4.2, cz=-.9)], lambda a: tones(SKIN, 2.1 - 1.1 * (np.hypot((a.p[..., 1] - 27.3) * .7, a.p[..., 2] + .7) < .38) + .4 * a.n[1]))
    pair(H, "earring", [[[x, 26.45 + r * math.cos(i * math.pi / 3), -.95 + r * math.sin(i * math.pi / 3)] for i in range(6)] for x, r in ((4.4, .30), (4.72, .30))], lambda a: tones(METAL, 1.2 + 3.2 * (np.hypot(a.p[..., 1] - 26.52, a.p[..., 2] + 1.0) < .15) + 1.5 * a.n[1]), (False, True))


# ================================================================= the hair: pointed locks as Gojo's, falling all round from the crown
def skull(n, grow):
    r = np.array([4.2, 4.55, 4.3]) + grow; e = 3.1; n = np.array(n, float)
    return np.array([0, 28.1, .1]) + n * (np.abs(n / r) ** e).sum() ** (-1 / e)


def strand(seed_tone, root=.55):  # (root: how dark it starts)
    def paint(a):
        q = seed_tone + .9 * a.n[1] - .25 * a.n[2] - root * (a.t < .16) - (root - .55) * .5 * ((a.t >= .16) & (a.t < .32)) + .5 * (a.t > .45) - 1.0 * (a.t > .9)
        e = np.minimum(a.d[1], a.d[3]); q = np.where(e < .15, q - 1.9, q)
        full = a.d[1] + a.d[3]; q = np.where((np.abs(a.d[1] / np.maximum(full, 1e-6) - .42) < .09) & (a.t < .8) & (full > .7), q + .9, q)
        return tones(BLOND, q)
    return paint


def lock(name, P, wide, thick, tone, root=.55):
    """A flat lock along its points: broad at the root, ending in a point. The flat side looks away from the head."""
    P = [np.array(p, float) for p in P]; n = len(P) - 1; rings = []; mid = np.array([0, 28.1, .1])
    for i, p in enumerate(P):
        v = P[min(n, i + 1)] - P[max(0, i - 1)]; v /= np.linalg.norm(v); o = p - mid; o = o - v * (o @ v); o /= max(1e-6, np.linalg.norm(o)); a = np.cross(v, o); g = i / n
        w = wide * (.82 + .36 * g / .35 if g < .35 else 1.18 * (1 - ((g - .35) / .65) ** 1.5)) / 2 + .015; h = thick * (1 - .97 * g ** 1.3) / 2 + .01
        rings.append([p + a * w - o * h, p + a * w * .72 + o * h, p - a * w * .72 + o * h, p - a * w - o * h])
    loft("head", name, rings, strand(tone, root), (False, False))


# Every lock by hand (0.206, the user's wish: no even mass, no points strewn at random), after the two drawings of the user: short, in layers, each with its own shape and direction.
# (way round at the root, at the tip: 0 = ahead, 90 = his right, 180 = the nape; elevation at the root, at the tip; how far it bows off the head, how far the point stands off; width; tone)
LOCKS = dict(
    # short on the neck, close to it
    nape=[(128, 124, 4, -30, .20, .25, 1.25, 2.3), (142, 139, 6, -38, .22, .18, 1.35, 2.7), (155, 158, 3, -33, .25, .30, 1.2, 2.2), (168, 165, 5, -42, .20, .15, 1.4, 2.6), (181, 184, 4, -36, .25, .28, 1.25, 2.1),
          (194, 192, 6, -43, .20, .15, 1.35, 2.7), (207, 211, 3, -34, .24, .30, 1.25, 2.3), (220, 222, 6, -38, .20, .20, 1.35, 2.6), (233, 238, 4, -29, .20, .26, 1.2, 2.2)],
    # the sides: the shortest, lying on the head; a thin point before each ear
    side=[(70, 72, 20, -33, .12, .02, .95, 2.9), (84, 80, 26, -8, .16, .12, 1.35, 2.5), (98, 102, 24, -14, .18, .20, 1.4, 2.9), (113, 116, 22, -24, .20, .22, 1.35, 2.4),
          (-70, -73, 20, -35, .12, .02, .95, 2.7), (-83, -80, 26, -6, .16, .14, 1.3, 2.9), (-97, -101, 25, -15, .18, .18, 1.4, 2.4), (-112, -117, 21, -23, .20, .24, 1.35, 2.8)],
    # the back, three layers one over the other
    back_low=[(122, 116, 32, -9, .42, 0.74, 1.45, 3.0), (138, 141, 30, -19, .45, 0.60, 1.6, 2.5), (153, 148, 34, -12, .50, 0.84, 1.45, 3.3), (169, 173, 31, -22, .45, 0.58, 1.65, 2.8), (184, 179, 33, -13, .52, 0.86, 1.5, 3.2),
              (200, 204, 30, -21, .45, 0.60, 1.6, 2.6), (215, 211, 34, -11, .50, 0.82, 1.5, 3.1), (229, 234, 31, -17, .45, 0.66, 1.5, 2.6), (243, 247, 32, -8, .42, 0.74, 1.4, 3.1)],
    back_mid=[(112, 106, 54, 14, .62, 1.19, 1.5, 2.8), (130, 134, 52, 5, .65, 1.06, 1.65, 3.4), (149, 143, 55, 13, .70, 1.31, 1.5, 2.7), (166, 170, 53, 3, .65, 1.06, 1.7, 3.3), (185, 190, 56, 12, .72, 1.31, 1.55, 2.8),
              (203, 197, 52, 4, .65, 1.10, 1.65, 3.5), (221, 227, 55, 14, .70, 1.27, 1.5, 2.8), (240, 236, 53, 6, .65, 1.10, 1.6, 3.2), (252, 258, 54, 15, .60, 1.19, 1.4, 2.7)],
    back_high=[(118, 110, 74, 36, .85, 1.49, 1.55, 3.5), (141, 147, 72, 27, .88, 1.30, 1.7, 2.9), (163, 156, 75, 35, .92, 1.62, 1.55, 3.6), (187, 194, 73, 26, .90, 1.37, 1.75, 3.0), (210, 204, 75, 36, .92, 1.59, 1.55, 3.6), (236, 243, 72, 29, .86, 1.37, 1.65, 3.0)],
    # above the ears: the points that make the outline from the front, outwards and a little down, then outwards, then a little up
    wing_low=[(62, 66, 44, -2, .34, 0.55, 1.35, 3.1), (78, 74, 48, 9, .42, 0.88, 1.45, 2.6), (95, 99, 46, 3, .45, 0.81, 1.5, 3.3), (-62, -65, 44, 0, .34, 0.52, 1.35, 2.8), (-77, -82, 47, 7, .42, 0.86, 1.45, 3.3), (-95, -91, 46, 2, .45, 0.83, 1.5, 2.6)],
    wing_mid=[(55, 60, 64, 22, .62, 0.97, 1.4, 3.6), (73, 69, 66, 29, .70, 1.42, 1.5, 3.0), (92, 97, 64, 22, .72, 1.35, 1.55, 3.6), (-54, -58, 64, 24, .62, 1.00, 1.4, 3.2), (-72, -77, 66, 27, .70, 1.42, 1.5, 3.7), (-91, -87, 64, 23, .72, 1.35, 1.55, 3.0)],
    wing_high=[(60, 66, 79, 45, .92, 1.61, 1.5, 3.8), (88, 82, 78, 41, .95, 1.75, 1.6, 3.2), (-59, -66, 79, 44, .92, 1.61, 1.5, 3.4), (-87, -82, 78, 42, .95, 1.75, 1.6, 3.8)],
    # the fringe: single locks with the forehead between them; the middle ones come down between the eyes, those over the eyes end on the brows, the outermost pass beside them
    fringe=[(-55, -54, 56, -24, .40, .06, 1.35, 2.5), (-42, -40, 60, -7, .46, .14, 1.25, 3.1), (-30, -26, 61, 2, .50, .22, 1.25, 2.6), (-18, -16, 60, -9, .46, .12, 1.25, 3.3), (-7, -2, 62, -22, .50, .08, 1.3, 2.8),
            (5, 9, 60, -15, .46, .16, 1.15, 3.4), (17, 15, 61, -4, .50, .20, 1.3, 2.7), (28, 32, 60, 1, .48, .18, 1.25, 3.2), (41, 38, 59, -9, .44, .12, 1.25, 2.6), (55, 53, 56, -26, .40, .06, 1.35, 3.0)],
    # over it the curved ones of the forehead, the lightest
    brow=[(-44, -36, 76, 18, .74, .30, 1.60, 3.9), (-27, -31, 78, 10, .80, .26, 1.50, 4.4), (-13, -6, 77, 20, .84, .36, 1.55, 3.8), (3, -3, 79, 8, .80, .24, 1.55, 4.5), (17, 25, 77, 19, .84, .34, 1.55, 4.0), (31, 27, 78, 9, .80, .26, 1.50, 4.5), (46, 40, 76, 17, .74, .30, 1.60, 3.8)],
    crest=[(-36, -48, 85, 53, 1.05, 0.72, 1.4, 4.2), (-10, -18, 86, 49, 1.10, 0.59, 1.45, 3.6), (14, 9, 86, 55, 1.12, 0.78, 1.35, 4.3), (38, 50, 85, 51, 1.05, 0.72, 1.4, 3.7)])
# the top: from the middle outwards to both sides and a little upwards, bent over; none like the next: (x, z of the root, lean in x, in z, length, rise, width, tone)
TOP = [(-.9, -.9, -.86, -.30, 3.3, .62, 1.45, 3.5), (.1, -1.0, -.34, -.42, 2.7, .84, 1.3, 4.1), (.9, -.9, .78, -.34, 3.2, .66, 1.45, 3.3), (-1.2, .5, -.95, .12, 3.5, .56, 1.55, 3.9), (-.4, .4, -.52, .10, 3.0, .88, 1.4, 3.1), (.4, .3, .44, .04, 2.9, .94, 1.35, 4.0),
       (1.2, .5, .94, .14, 3.4, .58, 1.55, 3.6), (-.9, 1.7, -.74, .62, 3.3, .58, 1.5, 3.2), (.1, 1.5, .10, .66, 2.9, .82, 1.45, 3.7), (.9, 1.8, .70, .68, 3.4, .56, 1.5, 3.0)]


def hair():
    G.K = 7; cap = lambda a: tones(BLOND, .5 + .7 * a.n[1] + .4 * np.sin(a.p[..., 0] * 5 + a.p[..., 2] * 4 + a.seed))
    loft("head", "cap_top", [rect(32.9, 2.3, 2.3, 2.5), rect(32.0, 3.7, 3.6, 3.8), rect(30.2, 4.2, 4.15, 4.3)], cap, (True, False))
    loft("head", "cap_back", [rect(30.4, 4.2, -.6, 4.3), rect(27.4, 4.12, -.9, 4.22), rect(25.7, 4.06, -2.4, 4.12)], cap, (False, True))
    whorl = np.array([.2, 0, 1.0])  # (where the hair turns: a little back on the head)
    for group, rows in LOCKS.items():
        for i, (ph0, ph1, el0, el1, bow, tip, wide, tone) in enumerate(rows):
            P = []
            for k in np.linspace(0, 1, 8):
                e = math.radians(el0 + (el1 - el0) * k); az = math.radians(ph0 + (ph1 - ph0) * k ** 1.6); u = np.array([math.cos(e) * math.sin(az), math.sin(e), -math.cos(e) * math.cos(az)])
                q = skull(u, 0); r0 = q - np.array([0, 28.1, .1]); r0 /= np.linalg.norm(r0); up = max(0, math.sin(e)); corner = .95 * abs(math.sin(2 * az)) ** 3 * math.cos(e) ** .5  # (the head is a cube: over its corners too)
                P.append(q + corner * np.array([u[0], 0, u[2]]) + np.array([0, 1.7 * up ** 4, 0]) + whorl * up ** 6 + r0 * (.18 + bow * math.sin(math.pi * min(1, .12 + k * .72)) + tip * k ** 1.8))
            lock("%s_%d" % (group, i), P, wide, .5, tone - .35, 1.5)
    for i, (x, z, dx, dz, L, up, wide, tone) in enumerate(TOP):
        lock("top_%d" % i, [np.array([x + dx * L * k ** 1.2, 33.4 + L * up * (1.35 * k - .40 * k * k), z + dz * L * k ** 1.2]) for k in np.linspace(0, 1, 7)], wide * 1.2, 1.35, tone - .2, 2.0)


# ================================================================= the shirt
def chest_picture():
    """The front of the shirt, 8.6 x 12, his right on the left; only soft folds: the slits of fire (VENTS) will be cut here."""
    s = Sheet(8.6, 12, WHITE[3], 12); c = 4.3
    for m in (1, -1):
        q = lambda pts: [(c - m * x, 24 - y) for x, y in pts]
        s.poly(q([(4.3, 24), (3.75, 23.0), (3.6, 21.2), (3.95, 19.6), (4.3, 19)]), WHITE[1])           # the arm hole
        s.poly(q([(.25, 19.9), (1.7, 19.2), (3.3, 19.6), (3.9, 20.6), (3.4, 19.1), (1.8, 18.6), (.3, 19.0)]), WHITE[2])  # under the breast
        s.poly(q([(.0, 21.4), (.22, 21.0), (.18, 13), (0, 13)]), WHITE[2])
        s.poly(q([(4.3, 18.2), (2.6, 17.2), (4.3, 17.4)]), WHITE[1]); s.poly(q([(4.3, 16.0), (2.0, 15.3), (3.2, 15.2), (4.3, 15.1)]), WHITE[2])
        s.poly(q([(.5, 17.4), (1.7, 16.9), (2.2, 16.0), (1.5, 16.5), (.5, 16.7)]), WHITE[2]); s.poly(q([(.6, 14.6), (2.0, 14.0), (3.6, 14.2), (2.2, 13.5), (.8, 13.8)]), WHITE[2])
        s.poly(q([(4.3, 13.6), (3.0, 12.9), (4.3, 12.6)]), WHITE[1])
        s.poly(q([(2.4, 23.1), (3.3, 21.9), (2.7, 21.2), (2.9, 22.0)]), WHITE[2])
    s.poly([(c - 1.75, 0), (c + 1.75, 0), (c + .12, 3.3), (c - .12, 3.3)], METAL[1])                      # the open neck: black
    for x in (-.8, -.28, .28, .8): s.line([(c + x, 0), (c + x * .35, 2.3)], METAL[3], .09)
    s.line([(c - 1.75, 0), (c, 3.4), (c + 1.75, 0)], WHITE[0], .13)
    return s.done()


def cloth(light=3.0, folds=()):
    def paint(a):
        q = np.full(a.t.shape, light + .7 * a.n[1] - .15 * a.n[2] + .1 * a.n[0]); w = a.p[..., 0] if abs(a.n[2]) > .5 else a.p[..., 2]; y = a.p[..., 1]
        for (y0, s, d) in folds: k = y - y0 - s * w - .25 * np.sin(w * 1.7); q = np.where((k > 0) & (k < d * (1 - np.clip(np.abs(w) / 4.6, 0, 1) ** 2)), q - 1, q)
        return tones(WHITE, q)
    return paint


def trunk():
    T = "torso"; G.K = 12; pic = chest_picture()
    back = cloth(2.9, ((20.2, .22, .32), (15.4, -.25, .32)))
    def shirt(a):
        if a.n[2] < -.7: return read(pic, 4.3 - a.p[..., 0], 24 - a.p[..., 1], 8.6, 12)
        q = back(a)
        if a.n[1] > .7: q = np.where((np.abs(a.p[..., 0]) < 2.3)[..., None], METAL[1], q)
        if abs(a.n[0]) > .7: q = np.where(((a.p[..., 1] > 19.2) & (np.abs(a.p[..., 2]) < 1.75))[..., None], METAL[1], q)
        return q
    loft(T, "shirt", [rect(y, w, f) for y, w, f in ((24.02, 4.15, 2.15), (23.0, 4.2, 2.3), (21.2, 4.22, 2.5), (19.4, 4.2, 2.42), (17.6, 4.15, 2.25), (15.6, 4.2, 2.25), (14.6, 4.5, 2.42), (13.95, 4.72, 2.56), (13.9, 4.3, 2.2), (12.6, 4.2, 2.1))], shirt, (True, True))
    G.K = 10
    def neck(a):
        x = a.p[..., 0] if abs(a.n[2]) > .5 else a.p[..., 2]; k = (x * 1.35 + .5) % 1
        return tones(METAL, np.where(k < .16, 4.0, np.where(k < .3, 2.6, 1.0 + .5 * a.n[0])) - .8 * (a.p[..., 1] > 25.1))
    loft(T, "neck", [rect(25.7, 1.85, 1.7, 1.85), rect(23.6, 2.2, 1.95, 2.0)], neck, (False, False))
    # the collar: wide, standing round the nape, its two points flung open over the shoulders
    edge = lambda a: tones(WHITE, 3.1 + .8 * a.n[1] - .2 * a.n[2] - 1.6 * (np.minimum(np.minimum(a.d[0], a.d[2]), np.minimum(a.d[1], a.d[3])) < .11) - .8 * (a.n[1] < -.3))
    def flap(name, quad, both=True):  # inside line (low), outside line (high): quads (inner bottom -> outer top) thickened towards the body
        n = np.cross(np.subtract(quad[1], quad[0]), np.subtract(quad[3], quad[0])); n = n / np.linalg.norm(n) * .13; r = [(np.array(quad) + n).tolist(), (np.array(quad) - n).tolist()]
        (pair if both else loft)(T, name, r, edge)
    flap("collar_front", [(.10, 20.7, -2.72), (1.55, 23.6, -2.42), (4.35, 24.75, -3.05), (3.0, 22.4, -3.25)])
    flap("collar_side", [(1.55, 23.6, -2.42), (2.55, 24.3, -.2), (4.1, 25.35, -.5), (4.35, 24.75, -3.05)])
    flap("collar_rear", [(2.55, 24.3, -.2), (1.9, 24.3, 2.15), (2.75, 25.6, 3.0), (4.1, 25.35, -.5)])
    flap("collar_nape", [(1.9, 24.3, 2.15), (-1.9, 24.3, 2.15), (-2.75, 25.6, 3.0), (2.75, 25.6, 3.0)], False)


# ================================================================= the arms
def steel(light=1.7, rim=0., ribs=0., shine=True):
    """Black metal as in picture 3: flat black, hard grey streaks, thin pale edges."""
    def paint(a):
        n = a.n; q = np.full(a.t.shape, light + 1.0 * n[1] - .45 * n[2] + .25 * abs(n[0]))
        full = a.d[1] + a.d[3]; e = np.minimum(a.d[1], a.d[3]); u = a.d[1] / np.maximum(full, 1e-6)
        if shine: k = np.abs(u - (.62 + .10 * np.sin(a.p[..., 1] * 1.3 + a.seed))); q = np.where((k < .10) & (np.sin(a.p[..., 1] * .9 + a.seed) > .25) & (a.n[2] < .3), q + 1.8, q)
        if ribs: k = (a.p[..., 1] / ribs + .12 * np.sin(a.p[..., 0] * 2)) % 1; q = np.where(k < .22, 0, np.where(k > .78, q + 1.6, q))
        q = np.where((e < .06) & (full > .3), q + .7, q)
        if rim: q = np.where((a.d[2] < rim) & a.last, q + 2.4, np.where((a.d[2] < rim * 2) & a.last, .2, q))
        return tones(METAL, q)
    return paint


def edge(light=1.5, bright=5.2):
    """A blade: black sides, its cutting edge and its ridge drawn in pale lines, paler towards the point."""
    def paint(a):
        n = a.n; full = a.d[1] + a.d[3]; e = np.minimum(a.d[1], a.d[3]); q = np.full(a.t.shape, light - .4 + .9 * n[1] - .5 * n[2] + .5 * abs(n[0])); q = np.where(a.d[1] < a.d[3], q + .9, q)
        q = np.where(e < .045 + .05 * a.t, bright, q); q = np.where((a.t > .82) & (full < .5), np.maximum(q, 4.2), q)
        return tones(METAL, q)
    return paint


def ember(a):
    m = np.minimum(np.minimum(a.d[1], a.d[3]), 9); full = np.maximum(a.d[1] + a.d[3], 1e-6); k = np.minimum(1, 2 * m / full)
    if HOT: return tones(FIRE, 1.1 + 2.6 * k + .4 * np.sin(a.t * 40 + a.seed))
    return tones(COLD, 1.0 + 1.2 * a.n[1] + .7 * abs(a.n[0]) + 1.0 * (k < .25))


def horn(group, name, pts, thick, paint=None, both=True):
    """A flat curved blade: pts = (point, half width, half thickness); thick = the way its flat side looks."""
    P = [np.array(p, float) for p, _, _ in pts]; n = len(P) - 1; rings = []
    for i, (p, w, d) in enumerate(pts):
        v = P[min(n, i + 1)] - P[max(0, i - 1)]; t = np.array(thick, float); a = np.cross(v, t); rings.append(blade(p, a, np.cross(a, v), w, d))
    (pair if both else loft)(group, name, rings, paint or edge())


def ringed(group, name, at, look, up, r0, r1, deep, N=14, squash=1.):
    """A ring of fire lying on a plate (look = the way it faces), and the black eye within it."""
    at, n, u = (np.array(q, float) for q in (at, look, up)); n /= np.linalg.norm(n); u = u - n * (u @ n); u /= np.linalg.norm(u); s = np.cross(n, u); pre = name.split("ring")[0]
    way = lambda i: (s * squash * math.cos(i * 2 * math.pi / N) + u * math.sin(i * 2 * math.pi / N))
    rings = [[at + way(i) * r1 - n * deep, at + way(i) * r1 * .97 + n * deep * .45, at + way(i) * (r0 + r1) / 2 + n * deep, at + way(i) * r0 + n * deep * .35, at + way(i) * r0 - n * deep] for i in range(N + 1)]
    pair(group, pre + "ember_" + name[len(pre):], rings, ember, (False, False))
    disc = lambda r, h: [at + way(i) * r + n * h for i in range(N)]
    pair(group, pre + "eye_" + name[len(pre):], [disc(r0 * 1.02, -deep), disc(r0 * 1.0, deep * .12), disc(r0 * .55, -deep * .1)], steel(1.0, shine=False), (False, True))
    pair(group, pre + "bed_" + name[len(pre):], [disc(r1 * 1.22, -deep * 2.0), disc(r1 * 1.16, -deep * .25), disc(r1 * .98, deep * .05)], steel(1.9, shine=False), (False, True))


def dot(group, name, at, look, r):
    at, n = np.array(at, float), np.array(look, float); n /= np.linalg.norm(n); u = np.cross(n, (0, 0, 1.)); u /= np.linalg.norm(u); s = np.cross(n, u)
    c = lambda k, h: [at + (s * math.cos(i * math.pi / 4) + u * math.sin(i * math.pi / 4)) * r * k + n * h for i in range(8)]
    low = "low_" if name.startswith("low_") else ""; nm = name[len(low):]
    pair(group, low + "bolt_" + nm, [c(1.7, -.25), c(1.5, .10)], steel(2.3, shine=False), (False, True)); pair(group, low + "ember_" + nm, [c(1, 0), c(.85, .2)], ember, (False, True))


def cable(group, name, pts, r, thorn, both=True, out=None):
    """A black cord of rings, with thorns along its back."""
    import muichirohair as h
    P = h.curve(pts, 9); rings = []; mid = P.mean(0)
    for i, p in enumerate(P):
        v = P[min(9, i + 1)] - P[max(0, i - 1)]; v /= np.linalg.norm(v); o = p - mid if out is None else np.array(out, float); o = o - v * (o @ v); o /= np.linalg.norm(o); a = np.cross(v, o); k = r * (1.12 if i % 2 else .88)
        rings.append([p + (o * math.cos(j * math.pi / 3) + a * math.sin(j * math.pi / 3)) * k for j in range(6)])
        if 0 < i < 9: horn(group, name + "_thorn_%d" % i, [(p + o * r * .5 - v * .10, .26, .12), (p + o * (r + thorn) + v * .30, .02, .02)], a, both=both)
    (pair if both else loft)(group, name, rings, steel(1.6, shine=False), (True, True))


def arms():
    A = "arm"; G.K = 9; c = 6.0; b = lambda y, w, f, k=.0, dx=0., back=None, tilt=0.: body(y, w, f, f if back is None else back, k, cx=c + dx, tilt=tilt)
    # ------------------------------------------------------------- the shoulder: a black shell, the great ring on it (the straight blades that stood round it were taken off: the user's wish; only the crescent stays)
    pair(A, "pauldron_shell", [b(25.0, .9, .9, dx=-.2), b(24.6, 2.0, 1.95), b(23.4, 2.6, 2.6, .2, .1), b(21.9, 2.55, 2.6, .25, .15), b(20.9, 2.15, 2.2, .1, .1)], steel(1.5, .16), (True, True))
    ringed(A, "pauldron_ring", (8.62, 22.75, -.95), (1, .28, -.42), (.1, 1, .1), 1.0, 1.72, .30, squash=.86)
    # the crescent on the outside: one point up, the other hanging beside the elbow
    horn(A, "pauldron_crescent", [((9.0, 27.6, .9), .02, .02), ((9.75, 25.8, .9), .62, .22), ((10.35, 23.6, 1.0), .95, .30), ((10.35, 21.4, 1.0), .85, .28), ((9.85, 19.4, .9), .45, .2), ((9.1, 17.7, .7), .02, .02)], (0, 0, 1))
    horn(A, "pauldron_crescent_arm", [((7.9, 23.2, 1.2), .75, .4), ((9.0, 23.9, 1.1), .6, .34), ((10.2, 23.6, 1.0), .5, .3)], (0, 0, 1), steel(1.8))
    horn(A, "pauldron_crescent_barb", [((10.6, 24.4, 1.0), .42, .2), ((11.3, 25.5, 1.1), .02, .02)], (0, 0, 1))
    # ------------------------------------------------------------- the upper arm: sinews of metal, plates with points hanging over each other
    pair(A, "up_core", [b(22.2, 1.9, 1.9), b(20.0, 1.85, 1.95, .1), b(18.6, 1.6, 1.65), b(17.6, 1.45, 1.5)], steel(1.2, ribs=.62, shine=False), (False, True))
    pair(A, "up_biceps", [body(y, w, f, f, .1, cx=5.75, cz=z) for y, w, f, z in ((21.6, .9, .6, -1.35), (20.5, 1.35, .95, -1.5), (19.2, 1.15, .85, -1.4), (18.3, .5, .4, -1.2))], steel(1.9))
    for i, (x, z, y, L, w, tx, tz) in enumerate(((7.9, -1.0, 21.7, 3.9, .95, .9, -.45), (8.05, .8, 21.6, 3.3, .95, 1, .3), (6.6, 2.0, 21.8, 3.7, 1.0, .1, 1), (4.7, 1.7, 21.4, 2.8, .8, -.5, .8), (4.35, -1.3, 21.2, 2.6, .7, -.9, -.5))):
        o = np.array([tx, 0, tz]) / math.hypot(tx, tz); p = np.array([x, y, z])
        horn(A, "up_plate_%d" % i, [(p, w * .8, .3), (p + o * .28 + [0, -L * .3, 0], w, .34), (p + o * .22 + [0, -L * .66, 0], w * .72, .26), (p + o * .40 + [0, -L, 0], .02, .02)], o)
    # ------------------------------------------------------------- the elbow and the forearm
    pair(A, "low_elbow", [b(18.9, 1.2, 1.2), b(18.4, 1.75, 1.8), b(17.5, 1.9, 1.95, .1), b(16.8, 1.6, 1.7)], steel(1.7), (True, False))
    pair(A, "low_core", [b(17.4, 1.75, 1.8), b(16.2, 2.0, 2.05, .1), b(14.8, 1.8, 1.85, .1), b(13.6, 1.45, 1.6)], steel(1.3, ribs=.55, shine=False), (False, True))
    # the great plate on the outside, its point rising past the elbow; the ring lies on it
    horn(A, "low_guard", [((8.0, 13.5, -.2), .75, .35), ((8.35, 15.2, -.2), 1.75, .55), ((8.6, 17.0, -.1), 1.55, .50), ((9.15, 18.9, .3), .85, .34), ((9.9, 21.2, .8), .02, .02)], (1, -.12, 0))
    ringed(A, "low_ring", (8.98, 15.75, -.35), (1, -.05, -.38), (0, 1, 0), .62, 1.18, .26, squash=.82)
    horn(A, "low_guard_front", [((7.0, 13.6, -1.9), .6, .3), ((7.1, 15.3, -2.35), 1.0, .4), ((7.3, 17.0, -2.4), .75, .3), ((7.7, 18.9, -2.75), .02, .02)], (.35, 0, -1))
    horn(A, "low_guard_back", [((6.6, 13.8, 1.75), .7, .3), ((6.7, 15.6, 2.3), 1.15, .42), ((6.8, 17.4, 2.55), .85, .32), ((7.0, 19.4, 3.3), .02, .02)], (.1, 0, 1))
    horn(A, "low_guard_in", [((4.6, 13.9, -.3), .7, .26), ((4.05, 15.5, -.3), 1.1, .34), ((4.0, 17.0, -.2), .6, .24), ((3.8, 18.0, -.1), .02, .02)], (1, 0, 0))
    for i, (p, q) in enumerate((((8.55, 14.2, 1.1), (9.7, 14.9, 1.9)), ((7.3, 16.4, 2.3), (8.3, 17.5, 3.3)), ((8.5, 13.9, -1.3), (9.35, 14.5, -2.0)))): horn(A, "low_barb_%d" % i, [(p, .5, .22), (q, .02, .02)], (0, 1, 1))
    # points of the cuff, over the back of the hand
    for i, (x, z, tx, tz, L) in enumerate(((7.75, -.9, 1, -.25, 1.5), (7.85, .5, 1, .1, 1.9), (7.2, 1.7, .5, 1, 1.4), (6.4, -1.9, .3, -1, 1.2))):
        o = np.array([tx, 0, tz]) / math.hypot(tx, tz); p = np.array([x, 14.4, z]); horn(A, "low_cuff_%d" % i, [(p, .7, .28), (p + o * .22 + [0, -L * .5, 0], .62, .26), (p + o * .30 + [0, -L, 0], .02, .02)], o)
    dot(A, "dot_a", (7.35, 19.55, -1.95), (.55, 0, -1), .26); dot(A, "dot_b", (5.0, 22.3, -2.75), (-.2, .1, -1), .24); dot(A, "low_dot_c", (6.25, 17.55, -2.05), (.1, 0, -1), .28); dot(A, "low_dot_d", (5.5, 16.2, -2.15), (-.15, 0, -1), .22)
    # the thorny cords: one behind the arm, one over the shoulder from the nape
    cable(A, "up_cable", [(5.6, 22.9, 2.3), (5.3, 22.2, 3.9), (5.2, 20.4, 4.4), (5.5, 18.7, 3.4), (5.9, 18.2, 1.6)], .40, .42)
    cable("torso", "cable_nape", [(1.5, 24.2, 2.2), (2.7, 24.9, 2.75), (4.1, 25.0, 2.5), (5.4, 24.0, 1.7)], .42, .40, out=(0, 1, .5))
    hand()


def hand():
    """The closed fist, the talons of each finger bent back over the palm. The fingers face his side, as the others' (x small = the palm, y small = the knuckles)."""
    A = "arm"; G.K = 14; q = lambda y, x0, x1, z0, z1: [[x1, y, z0], [x1, y, z1], [x0, y, z1], [x0, y, z0]]
    pair(A, "low_wrist", [body(14.6, 1.5, 1.65, 1.65, .1, cx=6), body(13.7, 1.35, 1.5, 1.5, cx=6)], steel(1.2, ribs=.36, shine=False), (False, False))
    pair(A, "low_palm", [q(14.1, 4.9, 7.4, -1.6, 1.6), q(13.4, 4.6, 7.75, -2.05, 2.05), q(12.35, 4.7, 7.7, -2.15, 2.15)], steel(1.2, shine=False))
    # a pointed plate over the back of the hand
    horn(A, "low_back", [((7.6, 14.2, 0), .9, .28), ((7.95, 13.4, 0), 1.45, .36), ((8.05, 12.6, 0), .9, .26), ((8.2, 11.7, 0), .02, .02)], (1, 0, 0))
    G.K = 22
    def joint(n, p, q, out, w, h, lip=1.14):
        """One plated joint of a finger from p to q: a ridged shell (out = away from the palm), its far end standing over the next one."""
        p, q, o = (np.array(k, float) for k in (p, q, out)); v = (q - p) / np.linalg.norm(q - p); o = o - v * (o @ v); o /= np.linalg.norm(o); a = np.cross(v, o); r = []
        for t, kw, kh in ((0, .80, .70), (.22, .98, 1.0), (.80, .94, .92), (1.0, 1.0, lip)):
            c = p + (q - p) * t; r.append([c + a * w * kw * x + o * h * kh * y for x, y in ((-.92, -.8), (-1, .1), (-.45, .92), (.45, .92), (1, .1), (.92, -.8))])
        def paint(k):
            t = 1.25 + 1.5 * (k.n @ o) + .35 * abs(k.n @ a); e = np.minimum(k.d[1], k.d[3]); t = np.where(e < .05, t + 1.0, t); t = np.where((k.t > .30) & (k.t < .40), 0, t); return tones(METAL, np.where(k.last & (k.d[2] < .10), 5.0, t))
        pair(A, n, r, paint)
    def talon(n, pts, side, wide):
        """The claw: thick at its root, bent, ending in a needle; dark at the root, polished towards the point, its two edges almost white."""
        P = [np.array(k, float) for k in pts]; m = len(P) - 1; r = []
        for k, c in enumerate(P):
            v = P[min(m, k + 1)] - P[max(0, k - 1)]; v /= np.linalg.norm(v); b = np.array(side, float); b = b - v * (b @ v); b /= np.linalg.norm(b); u = np.cross(v, b); g = (1 - (k / m) ** 1.35) * (1 if k else .86) + .02
            r.append([c + b * wide * g, c + u * wide * 1.05 * g, c - b * wide * g, c - u * wide * 1.05 * g])
        def paint(k):
            e = np.minimum(k.d[1], k.d[3]); t = 2.0 + 2.6 * k.t + .8 * k.n[1] + .5 * (k.d[1] < k.d[3]); t = np.where(e < .05, t + 1.3, t); return tones(METAL, np.minimum(t, 6))
        pair(A, n, r, paint, (True, True))
    for i, (z, k) in enumerate(((-1.62, .97), (-.54, 1.06), (.54, 1.03), (1.62, .88))):
        w = .475; d = .55 * (k - 1)
        # the knuckle: a cap with one thorn; then the three joints, folded; then the talon, driven back into the palm
        horn(A, "low_knuckle_%d" % i, [((7.55, 13.35, z), .44, .30), ((8.10, 12.75, z), .52, .43), ((8.30, 12.10, z), .36, .32), ((8.85, 11.45, z), .02, .02)], (0, 0, 1), edge(2.0))
        joint("low_finger_%d_a" % i, (8.0, 12.55, z), (6.35, 11.78 - d, z), (.45, -1, 0), w, .50 * k)
        joint("low_finger_%d_b" % i, (6.45, 11.86 - d, z), (4.35, 11.72 - d, z), (-.05, -1, 0), w, .50 * k)
        joint("low_finger_%d_c" % i, (4.50, 11.62 - d, z), (3.98, 13.02 + d, z), (-1, -.30, 0), w * .97, .46 * k)
        talon("low_claw_%d" % i, [(4.02, 12.80 + d, z), (3.62, 13.45 + d, z), (3.42, 14.10 + d, z), (3.50, 14.75 + d * 1.5, z), (3.90, 15.30 + d * 2, z), (4.45, 15.62 + d * 2, z)], (0, 0, 1), .43 * (.92 + .08 * k))
    # the thumb: folded across the first two fingers, its talon lying over them
    joint("low_thumb_a", (7.15, 14.15, -1.75), (6.25, 13.15, -2.45), (.35, .25, -1), .56, .44); joint("low_thumb_b", (6.35, 13.25, -2.42), (5.25, 12.55, -2.62), (0, .2, -1), .52, .44)
    talon("low_thumb_claw", [(5.40, 12.65, -2.58), (4.70, 12.30, -2.78), (4.00, 12.12, -2.78), (3.35, 12.18, -2.55), (2.80, 12.45, -2.10)], (.3, 1, 0), .47)


# ================================================================= the jeans and the shoes
def jeans_pictures():
    """front, outer side, back of one leg: u from the inside (front/back) or from the front (side), 5 x 12."""
    out = []
    for which in range(3):
        s = Sheet(5, 12, JEANS[3], 12, 4); P = lambda pts, c: s.poly(pts, JEANS[c])
        if which == 0:
            P([(0, 0), (.22, 0), (.5, 3), (.45, 12), (0, 12)], 1); P([(1.6, 1.5), (3.3, 1.8), (3.0, 6.5), (2.0, 7.0)], 4)
            for a, b, w, l in ((1.9, 2.6, .26, -.5), (2.6, 2.0, .2, -.1)): P([(0, a), (b, a + l), (0, a + w + .15)], 1)   # from the crotch
            P([(5, 2.6), (3.2, 3.4), (3.7, 3.5), (3.3, 4.0), (4.2, 3.6), (5, 3.5)], 0)                               # the torn edge of the pocket
            s.line([(3.2, .3), (3.1, 3.4), (2.9, 4.9), (4.0, 5.1), (4.3, 3.7)], JEANS[1], .09)
            for y, k in ((6.6, .8), (7.9, 1), (9.0, .7), (10.6, .8)): P([(.4, y), (2.3, y + .75 * k), (4.6, y - .15), (2.4, y + 1.05 * k), (1.6, y + .75)], 1); s.line([(.7, y + .55), (2.3, y + 1.2 * k), (4.0, y + .4)], JEANS[4], .10)
        elif which == 1:
            P([(0, 0), (.6, 0), (.5, 12), (0, 12)], 4); P([(3.9, 0), (5, 0), (5, 12), (4.1, 12)], 1)
            s.line([(2.3, 0), (2.4, 12)], JEANS[1], .10); s.line([(1.4, .4), (1.45, 5.6)], JEANS[1], .08); s.line([(3.3, .4), (3.3, 5.6)], JEANS[1], .08)
            for i in range(8):                                                                                      # the laces
                y = .75 + i * .62; s.line([(1.4, y), (3.3, y + .22)], JEANS[0], .17); s.line([(1.45, y - .06), (3.25, y + .16)], JEANS[5], .07); s.disc(1.4, y, .13, JEANS[0]); s.disc(3.3, y + .22, .13, JEANS[0])
            for y in (7.2, 10.2): P([(0, y), (2.4, y + .55), (4.7, y + .1), (2.4, y + .9)], 1)
        else:
            P([(0, 0), (5, 0), (5, 12), (0, 12)], 2); P([(0, 0), (.5, 0), (.45, 12), (0, 12)], 1)
            s.poly([(1.0, .9), (4.2, .9), (4.1, 3.3), (2.6, 3.8), (1.1, 3.3)], JEANS[3], JEANS[1], .09)
            for y in (6.0, 7.2, 10.2): P([(.4, y), (2.5, y + .5), (4.8, y - .1), (2.5, y + .85)], 1)
        out.append(s.done())
    return out


def denim():
    front, side, rear = jeans_pictures()
    def jeans(a):
        y = np.clip(12.4 - a.p[..., 1], .04, 11.9); x = np.abs(a.p[..., 0]); z = a.p[..., 2]
        if abs(a.n[2]) > .5: return read(front if a.n[2] < 0 else rear, np.clip(x / 4.5 * 5, 0, 4.99), y, 5, 12)
        if a.n[0] * a.p[..., 0].mean() > .5: return read(side, np.clip((z + 2.5), 0, 4.99), y, 5, 12)
        return tones(JEANS, 1 + 0 * a.t)
    return jeans


def legs():
    L = "leg"; c = 2.1; G.K = 12; jeans = denim()
    r = lambda y, w, f, b=None, dx=0.: rect(y, w, f, b, cx=c + dx)
    pair(L, "thigh", [r(12.45, 2.22, 2.36, dx=.10), r(9.5, 2.18, 2.36, dx=.16), r(6.2, 1.92, 2.1, dx=.10)], jeans, (False, False))
    pair(L, "knee_cloth", [r(7.7, 2.08, 2.24, dx=.12), r(6.1, 2.04, 2.28, 2.12, dx=.10), r(4.5, 1.94, 2.08, dx=.08)], jeans, (False, False))
    pair(L, "shin_cloth", [r(5.6, 1.92, 2.04, dx=.08), r(3.4, 1.84, 2.0, dx=.05), r(2.3, 1.96, 2.12, dx=.04), r(1.55, 1.88, 2.02, dx=.04)], jeans, (False, True))
    foot = lambda z, w, h, y0=.0: [[c - w, y0, z], [c - w, y0 + h * .62, z], [c - w * .6, y0 + h, z], [c + w * .6, y0 + h, z], [c + w, y0 + h * .62, z], [c + w, y0, z]]
    G.K = 8
    def shoe(a): y = a.p[..., 1]; return tones(SHOE, np.where(y < .5, .4, np.where(y < .62, 3.4, 1.7 + 1.1 * a.n[1] - .5 * a.n[2])) + .6 * ((a.p[..., 2] < -2.9) & (y > .62)))
    pair(L, "shoe", [foot(2.35, 1.5, 1.7), foot(1.2, 1.8, 2.1), foot(-1.8, 1.85, 1.9), foot(-3.2, 1.65, 1.3), foot(-3.9, 1.0, .85)], shoe)


def waist():
    """The jeans are one pair (0.204: the block of the hips stood out from the legs: the user did not want it): the thighs go up to a thin belt; between them only a filling, lower than their cloth."""
    R = "root"; G.K = 12
    loft(R, "filling", [rect(12.3, 4.2, 2.22), rect(11.0, 3.9, 2.18), rect(10.5, 2.4, 1.6)], lambda a: tones(JEANS, 2. - (a.n[2] > .5) - (np.abs(a.p[..., 0]) < .1)), (False, True))
    # 0.206: the waist sits higher, for a shorter trunk (the user's wish): the same cloth as the thighs, flush with them (it must not stand out: see above)
    loft(R, "waist", [rect(13.6, 4.27, 2.28), rect(12.5, 4.62, 2.34), rect(11.85, 4.80, 2.34)], denim(), (False, False))
    def belt(a):
        x = a.p[..., 0] if abs(a.n[2]) > .5 else a.p[..., 2]; q = 1.9 + .8 * a.n[1] - .5 * (a.n[2] > .5) + 1.3 * (np.minimum(a.d[0], a.d[2]) < .10); q = np.where(np.abs(np.abs(x) - 2.4) < .2, 3.6, q); return tones(SHOE, q)
    loft(R, "belt", [rect(14.0, 4.27, 2.42), rect(13.3, 4.42, 2.44)], belt, (True, True))
    loft(R, "buckle", [[[x, y, z] for x, y in ((.5, 13.92), (-.5, 13.92), (-.5, 13.38), (.5, 13.38))] for z in (-2.4, -2.62)], lambda a: tones(METAL, 4.6 - 1.5 * abs(a.n[0]) + a.n[1]), (False, True))


# ================================================================= the painted body (what is seen in first person: the right arm)
def paint_skin():
    im = np.zeros((256, 256, 4), np.uint8); k = 4
    def region(u, v, w, h, fn):
        Y, X = np.mgrid[0:h * k, 0:w * k]; im[v * k:(v + h) * k, u * k:(u + w) * k, :3] = np.clip(fn((X + .5) / k, (Y + .5) / k), 0, 255); im[v * k:(v + h) * k, u * k:(u + w) * k, 3] = 255
    def limb(u, v, w, h, d, fn):
        for n, (a, b, W, H) in dict(right=(u, v + d, d, h), front=(u + d, v + d, w, h), left=(u + d + w, v + d, d, h), back=(u + 2 * d + w, v + d, w, h), top=(u + d, v, w, d), bottom=(u + d + w, v, w, d)).items(): region(a, b, W, H, lambda X, Y, n=n, W=W: fn(n, X, Y, W))
    face = face_picture(); flat = lambda c, X: np.broadcast_to(c, X.shape + (3,))
    limb(0, 0, 8, 8, 8, lambda n, X, Y, w: read(face, X, Y, 8, 8) if n == "front" else flat(SKIN[1], X) if n == "bottom" else flat(BLOND[1], X))
    limb(16, 16, 8, 12, 4, lambda n, X, Y, w: np.where((Y > 9.6)[..., None], JEANS[2], WHITE[3]))
    def arm(n, X, Y, w):
        if n == "top": return flat(METAL[1], X)
        if n == "bottom": return tones(METAL, 2 - 2 * (X % 1 < .26) + 2 * (Y % 2 < .3))
        u = np.abs(X - w / 2); q = 1.6 - 1.4 * ((Y + .9 * u) % 2.4 < .3) + 2.4 * (((Y + .9 * u) % 2.4 > .3) & ((Y + .9 * u) % 2.4 < .56)) + .8 * (u < .3)          # pointed plates
        q = np.where(Y > 9.2, 2.2 - 2.2 * (X % 1 < .26) - 1.6 * ((Y - 9.2) % .95 < .25) + 3.0 * ((Y > 11.2) & (np.abs(X % 1 - .62) < .16)), q)                      # the talons
        return tones(METAL, q)
    limb(40, 16, 4, 12, 4, arm); limb(32, 48, 4, 12, 4, arm)
    leg = lambda n, X, Y, w: np.where((Y > 10.6)[..., None], tones(SHOE, 1 + 0 * X), tones(JEANS, 2 + 0 * X)); limb(0, 16, 4, 12, 4, leg); limb(16, 48, 4, 12, 4, leg)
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
