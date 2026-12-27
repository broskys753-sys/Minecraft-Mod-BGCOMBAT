"""0.169: Muichiro's looks, after the user's first picture (only the eyes come from the second): python tools/muichiroskin.py

Writes skins/muichiro.bbmodel (opens in Blockbench: the pieces are meshes), skins/muichiro_cloth.json (the white
haori and the long hair at rest: the game moves them, client/MuichiroCloth.java), muichiro_*.png and the icon of the wheel. Do not touch those by hand.
Model space, in pixels: +Y up, +X HIS RIGHT, -Z ahead. The pieces of the model go through his build (FighterSkin.shapeMuichiro); the cloth and the hair do not.
The user's wishes: no nose, a mouth, the white tuft, the scars of face and chest exactly as in the picture. Uses the tools of igrisskin.py.
"""
import base64, io, json, math, os, uuid, zlib
import numpy as np
from PIL import Image, ImageDraw
import igrisskin as G
from igrisskin import body, blade, loft, pair, plate, spike, tones, hx

OUT = G.OUT
BLACK = [hx(c) for c in ("08080D", "101119", "191A25", "262837", "383B4E")]
HAIR = [hx(c) for c in ("07070B", "0E0F16", "171822", "262838", "3D4055")]
WHITE = [hx(c) for c in ("6E7389", "9297AC", "B5B9CB", "D5D8E4", "EFF0F6")]
SKIN = [hx(c) for c in ("A08886", "CBB2AF", "E9D8D4", "F3E6E2")]
SILVER = [hx(c) for c in ("4A4E60", "777C90", "A4A9BC", "CDD1DE", "F2F4FA")]
BRONZE = [hx(c) for c in ("1B1815", "3B342C", "675B4B", "988973", "C8B99E")]
SCAR, SCAR_LINE = hx("A27F7E"), hx("5F4448")


# ================================================================= pictures drawn by hand
class Sheet:
    """A picture in units of the model: X from the left as seen, Y down."""
    def __init__(self, w, h, col, k, over=6):
        self.w, self.h, self.k, self.o = w, h, k, k * over
        self.im = Image.new("RGB", (round(w * self.o), round(h * self.o)), tuple(int(v) for v in col)); self.d = ImageDraw.Draw(self.im)

    def p(self, pts): return [(x * self.o, y * self.o) for x, y in pts]
    def poly(self, pts, col, line=None, width=.09):
        self.d.polygon(self.p(pts), fill=tuple(int(v) for v in col))
        if line is not None: self.line(list(pts) + [pts[0]], line, width)
    def line(self, pts, col, width=.09): self.d.line(self.p(pts), fill=tuple(int(v) for v in col), width=max(1, round(width * self.o)), joint="curve")
    def disc(self, x, y, r, col, line=None, width=.09):
        b = lambda r: [(x - r) * self.o, (y - r) * self.o, (x + r) * self.o, (y + r) * self.o]
        if line is not None: self.d.ellipse(b(r + width / 2), fill=tuple(int(v) for v in line)); r -= width / 2
        self.d.ellipse(b(r), fill=tuple(int(v) for v in col))
    def done(self): return np.array(self.im.resize((round(self.w * self.k), round(self.h * self.k)), Image.BOX)).astype(float)


def read(im, X, Y, w, h):
    H, W = im.shape[:2]
    return im[np.clip((Y / h * H).astype(int), 0, H - 1), np.clip((X / w * W).astype(int), 0, W - 1)]


def face_picture():
    s = Sheet(8, 8, SKIN[2], 18); ink = hx("0B0A10"); shade = SKIN[1] * .6 + SKIN[2] * .4
    s.poly([(0, 0), (8, 0), (8, 3.75), (6.9, 3.95), (5.6, 3.8), (4.5, 4.05), (4, 4.5), (3.5, 4.05), (2.4, 3.8), (1.1, 3.95), (0, 3.75)], shade)  # under the fringe
    # the eyes, from the second picture: narrow, cut slantwise to the nose, the ring of the iris under a heavy lid; almost no colour
    for m in (1, -1):
        q = lambda pts: [(4 - m * 1.78 + m * x, 4.42 + y) for x, y in pts]
        up = [(-1.12, -.30), (-.72, -.50), (-.2, -.52), (.35, -.32), (.98, .22)]; low = [(.98, .22), (.62, .38), (.1, .44), (-.45, .34), (-.86, .08), (-1.12, -.30)]
        s.poly(q(up + low), hx("EDF0F6")); s.poly(q(up + [(.40, -.12), (-.2, -.30), (-.75, -.28)]), hx("C3C9D7"))
        x, y = q([(-.10, -.08)])[0]
        s.disc(x, y, .42, hx("CBD2DE"), hx("4B5165"), .06); s.disc(x, y - .05, .25, hx("ACB5C6")); s.disc(x, y - .06, .11, hx("454B5F"))
        s.poly(q([(-1.3, -.72), (1.0, -.72), (1.0, .10), (.35, -.40), (-.2, -.60), (-.72, -.58), (-1.12, -.40)]), shade)  # (what of the iris is above the lid)
        s.poly(q([(-1.36, -.42), (-1.12, -.42), (-.72, -.64), (-.2, -.66), (.38, -.45), (.80, -.10), (1.06, .30), (.76, .10), (.33, -.21), (-.2, -.37), (-.66, -.36), (-.95, -.22), (-.86, .06), (-1.10, -.16)]), ink)
        s.line(q([(-.86, .06), (-.45, .34), (.1, .44), (.62, .38), (1.0, .24)]), hx("4A3B42"), .055)
        s.line(q([(-.85, -.80), (-.2, -.84), (.45, -.62)]), hx("9C8180"), .05)  # the fold of the lid
        s.poly(q([(-1.15, -1.12), (-.3, -1.20), (.5, -.98), (1.02, -.62), (.90, -.62), (.42, -.84), (-.3, -1.06)]), hx("15141C"))  # the brow
    # the scars, traced from the first picture (px of its face, four times as large)
    q = lambda pts: [(4 + (x - 328) * .0174, 4.42 + (y - 215) * .0125) for x, y in pts]
    s.poly(q([(100, 288), (118, 285), (140, 274), (150, 283), (175, 277), (195, 290), (212, 283), (222, 292), (236, 272), (243, 290), (262, 296), (286, 306), (258, 304), (245, 319), (232, 306), (222, 319), (205, 312), (195, 326), (170, 318), (150, 332), (135, 322), (120, 326), (100, 316)]), SCAR, SCAR_LINE, .05)
    s.poly(q([(146, 384), (165, 372), (185, 362), (200, 365), (213, 344), (222, 356), (238, 341), (246, 354), (272, 349), (250, 362), (240, 376), (228, 368), (212, 385), (200, 403), (188, 388), (172, 396), (156, 404)]), SCAR, SCAR_LINE, .05)
    s.poly(q([(438, 340), (452, 334), (462, 342), (478, 332), (470, 350), (460, 348), (452, 356)]), SCAR * .7 + SKIN[2] * .3)
    # the mouth, a little cross; no nose
    s.poly([(3.40, 6.78), (3.62, 6.66), (4.0, 6.61), (4.38, 6.65), (4.62, 6.80), (4.36, 6.72), (4.0, 6.69), (3.64, 6.73)], hx("4A2F35"))
    s.line([(3.84, 7.04), (4.18, 7.04)], SKIN[1], .06)
    return s.done()


def chest_picture():
    """The open jacket over his chest: (px) of the crop of the first picture, the line of his breastbone set upright."""
    s = Sheet(8, 12, BLACK[1], 12)
    def q(pts): return [(4.0 + (x - (290 + (y - 400) * .26)) * .0152, (y - 150) * .0102) for x, y in pts]
    for f in ([(-1.0, 1), (.9, 1.6), (.2, 5.8)], [(5.9, 4.2), (7.9, 2.4), (6.6, 8.8)], [(.2, 7.2), (2.4, 9.0), (.6, 10.2)], [(2.0, 9.4), (4.6, 9.9), (1.0, 10.9)], [(5.2, 8.6), (7.8, 7.4), (6.4, 10.4)]): s.poly(f, BLACK[2])
    opening = [(170, 150), (185, 200), (205, 300), (250, 400), (295, 520), (320, 640), (345, 750), (380, 860), (385, 950), (440, 1022), (495, 940), (485, 860), (475, 750), (468, 640), (430, 520), (370, 400), (300, 290), (250, 210), (262, 150)]
    s.poly(q(opening), SKIN[2])
    s.poly(q([(170, 150), (205, 300), (235, 372), (262, 330), (296, 322), (330, 336), (250, 210), (262, 150)]), SKIN[1])  # the shadow under the chin
    s.poly(q([(440, 1022), (495, 940), (485, 860), (475, 750), (455, 800), (462, 900), (430, 960)]), SKIN[1])
    scar = lambda pts: s.poly(q(pts), SCAR, SCAR_LINE, .065)
    scar([(246, 412), (282, 430), (304, 452), (326, 470), (356, 526), (328, 512), (306, 500), (280, 486), (262, 454)])
    scar([(306, 592), (330, 588), (348, 570), (366, 562), (362, 612), (346, 640), (340, 668), (322, 686), (316, 640)])
    scar([(394, 588), (408, 612), (438, 630), (470, 646), (472, 708), (440, 696), (416, 676), (400, 648)])
    scar([(342, 744), (372, 734), (390, 730), (428, 750), (396, 758), (390, 800), (380, 846), (362, 800)])
    scar([(426, 806), (450, 792), (464, 752), (480, 770), (484, 862), (452, 852), (434, 836)])
    scar([(380, 872), (404, 866), (428, 838), (442, 866), (416, 888), (388, 900)])
    for l in ([(290, 402), (322, 468), (350, 522), (374, 642)], [(386, 690), (398, 760), (408, 830), (418, 872)], [(350, 474), (358, 490), (346, 504)], [(410, 896), (424, 930), (420, 978)], [(188, 268), (226, 302)], [(244, 302), (246, 282), (280, 282)]): s.line(q(l), SCAR_LINE, .065)
    s.poly(q([(402, 516), (418, 498), (420, 526)]), SCAR)
    edge = q(opening)
    s.line(edge[1:10], hx("05050A"), .16); s.line(edge[9:18], hx("05050A"), .16)
    s.line([(x - .16, y) for x, y in edge[2:10]], BLACK[3], .07)
    s.line(q([(440, 1022), (408, 1096), (396, 1190)]), hx("05050A"), .1)
    for x, y in q([(143, 277), (233, 490), (291, 725), (358, 962), (455, 1103)]):
        s.disc(x, y, .34, BRONZE[2], BRONZE[0], .1); s.disc(x - .05, y - .06, .16, BRONZE[4])
    s.poly(q([(436, 446), (500, 476), (528, 518), (462, 492)]), WHITE[1], WHITE[0], .06)
    return s.done()


def paint_skin():
    im = np.zeros((256, 256, 4), np.uint8); k = 4

    def region(u, v, w, h, fn):
        Y, X = np.mgrid[0:h * k, 0:w * k]
        im[v * k:(v + h) * k, u * k:(u + w) * k, :3] = np.clip(fn((X + .5) / k, (Y + .5) / k), 0, 255); im[v * k:(v + h) * k, u * k:(u + w) * k, 3] = 255

    def limb(u, v, w, h, d, fn):
        for n, (a, b, W, H) in dict(right=(u, v + d, d, h), front=(u + d, v + d, w, h), left=(u + d + w, v + d, d, h), back=(u + 2 * d + w, v + d, w, h), top=(u + d, v, w, d), bottom=(u + d + w, v, w, d)).items():
            region(a, b, W, H, lambda X, Y, n=n, W=W: fn(n, X, Y, W))
    face = face_picture()
    limb(0, 0, 8, 8, 8, lambda n, X, Y, w: read(face, X, Y, 8, 8) if n == "front" else tones(SKIN, 1 + 0 * X) if n == "bottom" else tones(HAIR, 1 + 0 * X) if n in ("back", "top") else
         np.where(((X > 5.4) if n == "right" else (X < 2.6))[..., None], tones(SKIN, 1.6 + .6 * (Y > 4.5)), tones(HAIR, 1 + 0 * X)))
    limb(16, 16, 8, 12, 4, lambda n, X, Y, w: tones(BLACK, 1 + .7 * (np.sin(X * 2 + Y * .4) > .6)))

    def arm(n, X, Y, w):  # a white sleeve, its dark lining, the black cuff, the hand (in first person this is all there is)
        if n == "top": return tones(WHITE, 3 + 0 * X)
        if n == "bottom": return tones(SKIN, 1.6 + 0 * X)
        c = tones(WHITE, 3 - 1.2 * (np.abs(((X + Y * .28) % 3.2) - 1.2) < .42) - .9 * (X > w - .5))
        c = np.where((Y > 6.4 - .25 * X)[..., None], tones(WHITE, .2 + 0 * X), c)
        c = np.where((Y > 6.8 - .25 * X)[..., None], tones(BLACK, 1 + 1.2 * ((X * 1.3 + Y) % 3 < .7)), c)
        hand = tones(SKIN, 2.1 - .9 * (((X % 1) < .26) & (Y > 10.4)) - .7 * (Y > 11.6))
        return np.where((Y > 9.1)[..., None], hand, c)
    limb(40, 16, 4, 12, 4, arm); limb(32, 48, 4, 12, 4, arm)
    leg = lambda n, X, Y, w: np.where(((Y > 8.6) & (Y < 11))[..., None], tones(WHITE, 2.6 - 2 * ((Y + .1 * X) % .8 < .2)), tones(BLACK, 1 + 0 * X))
    limb(0, 16, 4, 12, 4, leg); limb(16, 48, 4, 12, 4, leg)
    return Image.fromarray(im)


# ================================================================= the pieces
def cloth_black(light=1.3, pleats=0.):
    def paint(a):
        q = np.full(a.t.shape, light + .8 * a.n[1] - .35 * a.n[2] + .15 * a.n[0])
        g = np.arctan2(a.p[..., 0] - math.copysign(2.1, a.p[..., 0].mean()) * (pleats > 0), -a.p[..., 2])
        if pleats:  # long wedges of light down the folds of the trousers, as in the picture
            k = (g * pleats + .25 * np.sin(a.p[..., 1] * .5)) % 1
            q = np.where(k < .30 + .018 * (12 - a.p[..., 1]), q + 1.05, q); q = np.where(k < .05, 0, q)
        else: q += .8 * (np.sin(g * 3 + a.p[..., 1] * .9 + a.seed) > .72)
        return tones(BLACK, q)
    return paint


def rect(y, w, f, b=None, cx=0., cz=0.):
    b = f if b is None else b
    return [[cx + w, y, cz - f], [cx + w, y, cz + b], [cx - w, y, cz + b], [cx - w, y, cz - f]]


TEAL = [hx(c) for c in ("2F6468", "5A9C9B", "83BFBA", "A3D6CF", "CFEDE7")]


STYLE = "long"  # "long" = loose down his back (the first picture: the user's choice); "spiky" = short and pointed; "tail" = a high tail


def curve(P, n):
    """A smooth line through the points."""
    P = [np.array(p, float) for p in P]; P = [2 * P[0] - P[1]] + P + [2 * P[-1] - P[-2]]; out = []
    for i in range(n + 1):
        q = i / n * (len(P) - 3); k = min(int(q), len(P) - 4); t = q - k; a, b, c, d = P[k:k + 4]
        out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return np.array(out)


def clump(name, path, w, d=.42, white=False, n=11, broad=.45, root=.75, tip=.72):
    """A big tuft, broad and then to a point (tip: from where it is teal, in tongues; None = all black), bent over the head: its outside always looks away from the head."""
    F = 48; C = curve(path, F); T = np.gradient(C, axis=0); T /= np.linalg.norm(T, axis=1)[:, None]
    O = C - np.array([0, 29.2, .2]); O[:, 1] *= .6; O -= T * (O * T).sum(1)[:, None]; O /= np.linalg.norm(O, axis=1)[:, None]; A = np.cross(T, O); t = np.linspace(0, 1, F + 1)
    W = w * np.where(t < broad, root + (1 - root) * np.sin(t / broad * math.pi / 2), np.clip(1 - (np.clip(t - broad, 0, 1) / (1 - broad)) ** 1.45, 0, 1))
    rings = [[(C[i] + A[i] * W[i] * x + O[i] * d * min(1, .06 + 1.25 * W[i] / w) * y).tolist() if k < n else C[-1].tolist() for x, y in ((1, 0), (.62, .8), (0, 1.1), (-.62, .8), (-1, 0), (0, -.45))] for k in range(n + 1) for i in [round(k * F / n)]]
    r = np.random.default_rng(zlib.crc32(name.encode())); lines = [(r.uniform(-.6, .6), r.uniform(.12, .4), r.uniform(.6, .88), r.uniform(.06, .10)) for _ in range(2)]; s0 = r.uniform(-.1, .3)
    def paint(a):
        D = ((a.p[..., None, :] - C) ** 2).sum(-1); i = D.argmin(-1); q = a.p - C[i]; u = (q * A[i]).sum(-1) / np.maximum(W[i], .05); s = np.clip((i + (q * T[i]).sum(-1) / np.linalg.norm(C[1] - C[0])) / F, 0, 1)
        if white:
            v = np.where(u > s0 + .5 * (1 - s), 2.2, 3.4) - .6 * (a.n[1] < -.35)
            for x, a0, a1, k in lines[:1]: v = np.where((np.abs(u - x) < k * np.sin(np.clip((s - a0) / (a1 - a0), 0, 1) * math.pi)), 1.2, v)
            return tones(WHITE, np.where((np.abs(u) > .86) & (s > .1) & (s < .95), .3, v))
        v = np.full(u.shape, 1.1)
        for j, (x, a0, a1, k) in enumerate(lines): v = np.where(np.abs(u - x * (1 - .4 * s)) < k * np.sin(np.clip((s - a0) / (a1 - a0), 0, 1) * math.pi), 4.0 - j, v)
        c = tones(HAIR, np.where((np.abs(u) > .90) & (s > .12), 3.0, v))
        if tip is None: return c
        e = tip + .5 * (1 - tip) * np.abs(((u * 1.6 + s0 * 5) % 1) * 2 - 1) - .10 * np.abs(u)
        c = np.where((s > e - .035)[..., None], hx("24464E"), c)
        return np.where((s > e)[..., None], tones(TEAL, np.where(np.abs(u - s0) < .16, 3.2, np.where(u < -.35, 1.2, 2.2))), c)
    loft("head", name, rings, paint, (True, False))


def head():
    H = "head"
    # the plain cube of Minecraft (the user's wish), a piece of its own because its picture is finer than the skin's
    G.K = 16; f = face_picture()
    def side(a):  # hair over the back and the temples, so that no skin shows between the tufts
        if a.n[1] < -.35: return tones(SKIN, 1.15 + 0 * a.t)
        return tones(HAIR, 1.1 + 0 * a.t) if a.n[2] > .5 else np.where(((a.p[..., 2] > .4) | (a.p[..., 1] > 28.6))[..., None], tones(HAIR, 1.1 + 0 * a.t), tones(SKIN, 1.75 + 0 * a.t))
    loft(H, "face", [rect(32, 4.0, 4.0), rect(24, 4.0, 4.0)], lambda a: read(f, 4 - a.p[..., 0], 32 - a.p[..., 1], 8, 8) if a.n[2] < -.45 else side(a), (False, True))
    G.K = 6
    ear = lambda a: tones(SKIN, 2.2 - 1.1 * (np.hypot(a.p[..., 1] - 27.2, a.p[..., 2] + .9) < .42))
    pair(H, "ear", [rect(28.3, .35, .75, cx=4.25, cz=-.9), rect(26.2, .28, .5, cx=4.2, cz=-1.0)], ear)
    # under it all a round black mass, so that no skin ever shows between the tufts
    G.K = 5; flat = lambda a: tones(HAIR, 1.1 + 0 * a.t)
    def round_(y, w, f, b, lo=0., hi=2 * math.pi, n=20, e=.62):
        g = np.linspace(lo, hi, n, endpoint=hi < 6); pw = lambda q: np.sign(q) * np.abs(q) ** e
        return [[w * pw(math.cos(k)), y, (b if math.sin(k) > 0 else f) * pw(math.sin(k))] for k in g]
    loft(H, "hair_cap", [[[x, y + 1.5 * (z < -3.5 and abs(x) < 4), z] for x, y, z in round_(30.3, 4.3, 4.2, 4.5, e=.25)], round_(31.9, 4.3, 4.2, 4.5, e=.25), round_(33.0, 3.9, 3.6, 4.0, e=.5), round_(33.7, 2.9, 2.6, 3.0), round_(34.1, 1.4, 1.2, 1.5)], flat, (False, True))
    loft(H, "hair_nape", [round_(y, w, .1, b, -.25, math.pi + .25, 14, .4) for y, w, b in ((30.8, 4.45, 4.5), (27.5, 4.45, 4.5), (24.4, 4.2, 4.3))], flat, (False, True))
    G.K = 7
    dict(long=loose, spiky=spiky, tail=tailed)[STYLE]()


def loose():
    """The hair of the first picture: a smooth black crown, great tufts over the brow, flicks at the sides, the white tuft on his left; long hair behind (locks)."""
    for i, g in enumerate((-78, -52, -26, 0, 26, 52, 78)):
        s, c = math.sin(math.radians(g)), math.cos(math.radians(g)); y = 24.6 + 1.3 * (i % 2)
        clump("back_%d" % i, [(-.4 + .5 * s, 34.35, .3 + .4 * c), (3.0 * s, 33.75, .4 + 2.9 * c), (4.7 * s, 31.0, .3 + 4.7 * c), (4.9 * s, 27.8, .3 + 4.9 * c), (4.9 * s, y, .3 + 5.0 * c)], 1.75, .4, broad=.6, tip=None)
    for S, tag in ((1, "r"), (-1, "l")):
        for i, (z, y) in enumerate(((-2.4, 26.4), (-.8, 25.6), (.9, 25.0))): clump("side_%s%d" % (tag, i), [(S * .5 - .4, 34.35, z * .3), (S * 3.1, 33.6, z * .8), (S * 4.75, 31.2, z), (S * 4.85, 28.6, z - .1), (S * 4.6, y, z - .2)], 1.25, .35, broad=.55, tip=None)
    for i, (p, w) in enumerate((([(.2, 34.4, -.7), (2.7, 34.0, -1.2), (4.7, 32.5, -1.5), (6.0, 31.9, -1.6), (7.5, 32.5, -1.6)], 1.2), ([(.2, 34.4, .1), (3.1, 33.7, .1), (5.0, 31.2, .0), (6.2, 29.7, .0), (8.0, 29.2, .1)], 1.4),
                                ([(.4, 34.3, -1.2), (3.4, 33.3, -2.4), (4.9, 30.9, -2.8), (5.6, 29.1, -2.9), (6.9, 27.9, -3.0)], 1.15), ([(.2, 34.3, .9), (3.3, 33.3, 1.9), (5.0, 30.0, 2.2), (6.0, 27.5, 2.4), (7.7, 26.2, 2.7)], 1.4))): clump("flick_%d" % i, p, w, .75, broad=.62, root=.35, tip=None)
    for i, (p, w) in enumerate((([(-.8, 34.5, -.9), (-2.9, 34.3, -1.2), (-4.7, 33.2, -1.4), (-6.0, 32.7, -1.5), (-7.5, 33.3, -1.5)], 1.2), ([(-.8, 34.45, -.3), (-3.2, 34.0, -.6), (-5.1, 32.0, -.9), (-6.5, 30.9, -1.0), (-8.4, 30.9, -1.0)], 1.4),
                                ([(-.9, 34.4, -1.3), (-3.5, 33.6, -2.0), (-5.05, 31.0, -2.2), (-6.3, 29.3, -2.2), (-8.1, 28.8, -2.1)], 1.4), ([(-1.0, 34.3, -1.7), (-3.7, 33.1, -2.9), (-4.95, 30.2, -3.3), (-5.4, 27.9, -3.4), (-4.9, 24.7, -3.6)], 1.15),
                                ([(-.8, 34.4, .5), (-3.3, 33.7, .8), (-5.1, 31.0, .9), (-6.1, 28.7, .9), (-7.7, 27.6, 1.0)], 1.35))): clump("tuft_%d" % i, p, w, .45 if i == 3 else .75, True, broad=.45 if i == 3 else .62, root=.35)
    for i, (x0, x1, x2, x3, y, w, o) in enumerate(((.5, 1.0, 1.15, .95, 28.75, .7, 0), (.7, 2.2, 2.75, 2.3, 28.7, .7, 0), (-.7, -1.5, -1.75, -1.55, 28.6, .7, 0), (-.9, -2.7, -3.15, -3.0, 28.4, .7, 0),
                                                   (.7, 3.2, 4.0, 4.15, 26.6, 1.0, .1), (-.9, -3.1, -3.85, -4.0, 27.1, .95, .1), (.5, 2.5, 3.25, 2.95, 27.95, 1.15, .25), (-.8, -2.0, -2.45, -2.2, 28.1, 1.15, .25),
                                                   (.3, 1.5, 1.95, 1.35, 28.3, 1.2, .4), (-.6, -.85, -1.05, -.65, 28.35, 1.05, .4), (-.2, .25, .55, .02, 27.0, 1.25, .55))):
        clump("fringe_%d" % i, [(x0 * .6 - .2, 34.35, -1.0), (x1 * .85, 33.6, -3.0 - o * .5), (x1, 32.2, -4.25 - o), (x2, 30.4, -4.5 - o), (x3, y, -4.25 - o * .6)], w, .34, broad=.55, tip=None)
    for S in (1, -1): clump("temple_%d" % (S > 0), [(S * 3.4, 33.0, -2.9), (S * 4.35, 31.0, -3.75), (S * 4.45, 28.0, -3.8), (S * 4.25, 25.4, -3.75), (S * 4.4, 22.9, -3.6)], .62, .3, tip=None)


def spiky():
    """Short, all in points that stand out from the crown, great tufts falling over his brow (the manga picture the user gave); his own colours."""
    r = np.random.default_rng(41); m = math.radians
    def at(az, el, far):  # (az: 0 = behind him, 90 = his right, 180 = ahead)
        k = 1 + .10 * math.sin(2 * m(az)) ** 2 + far / 4.8
        return (4.65 * k * math.cos(m(el)) * math.sin(m(az)), 29.5 + 4.75 * k * math.sin(m(el)), .2 + 4.7 * k * math.cos(m(el)) * math.cos(m(az)))
    # (row by row from the nape up: how high it grows, how many, how far it stands out, how broad, how much its point lifts)
    for row, (el, many, out, w, lift) in enumerate(((-30, 8, 1.5, 1.4, -14), (-10, 10, 3.0, 1.8, -9), (12, 11, 3.7, 2.1, 0), (32, 13, 3.8, 2.2, 6), (52, 12, 3.6, 2.2, 9), (72, 8, 3.2, 2.0, 7))):
        for i in range(many):
            wide = (112, 116, 130, 180, 180, 180)[row]; az = -wide + (i + .5 * (row % 2) + .25) * 2 * wide / many + r.uniform(-7, 7); far = out * r.uniform(.72, 1.15); turn = r.uniform(-10, 10); up = lift + r.uniform(-5, 5)
            if row > 2 and abs(az) > 135: far *= .6
            G.K = 5.5
            clump("spike_%d_%d" % (row, i), [at(az, min(89, el + 26), -.45), at(az, el + 12, .2), at(az + turn * .4, el + 4 + up * .35, far * .5), at(az + turn, el + up, far)], w * r.uniform(.9, 1.1), .62, -165 < az < -62 and 0 < row < 5, n=6, broad=.22, root=.8, tip=r.uniform(.84, .92))
    G.K = 7
    for i, (x0, x1, x2, x3, x4, y3, y4, w, o, white) in enumerate(((.1, 1.2, 1.4, 1.2, 1.0, 29.8, 28.5, .75, .1, 0), (-.5, -2.0, -2.3, -2.2, -1.9, 29.8, 28.5, .75, .1, 0), (.6, 3.0, 4.35, 4.8, 5.0, 28.3, 25.4, 1.1, .05, 0), (-1.1, -3.4, -4.25, -4.4, -4.1, 28.6, 25.9, 1.15, .05, 1),
                                                                   (.2, 1.9, 3.3, 3.8, 3.55, 28.9, 26.7, 1.25, .25, 0), (-1.0, -2.6, -3.15, -3.1, -2.4, 29.5, 27.9, 1.25, .25, 1), (-.9, -1.6, -1.7, -1.4, -.75, 29.8, 28.2, 1.2, .4, 0), (-.3, .8, 2.0, 2.5, 2.05, 29.6, 28.0, 1.45, .45, 0), (-.8, -.5, .25, .6, .1, 29.5, 26.8, 1.35, .7, 0))):
        clump("fringe_%d" % i, [(x0, 34.4, -1.2), (x1, 33.8, -3.5 - o * .6), (x2, 31.7, -4.7 - o), (x3, y3, -4.6 - o), (x4, y4, -4.2 - o * .6)], w, .42, bool(white), broad=.42, tip=.87)


def tailed():
    """The other hair (tried in 0.169): drawn up into a high waving tail, parted over his brow."""
    # everything behind is drawn up to where the tail is tied, high at the back of his head (the second pair of pictures the user gave)
    tie = (0, 31.2, 5.1); up = dict(broad=.8, root=.8, tip=None)
    for S, tag in ((1, "r"), (-1, "l")):
        for i, (p, w) in enumerate((([(S * .7, 34.3, -2.2), (S * 1.5, 34.45, .4), (S * 1.5, 33.7, 3.0), tie], 1.5), ([(S * 1.2, 34.1, -2.4), (S * 3.6, 33.3, -.4), (S * 3.2, 32.8, 2.8), tie], 1.5), ([(S * 3.6, 33.0, -2.8), (S * 4.7, 31.6, -.4), (S * 4.0, 31.5, 3.0), tie], 1.45),
                                    ([(S * 4.4, 30.8, -2.4), (S * 4.75, 29.8, .2), (S * 4.0, 30.1, 3.4), tie], 1.3), ([(S * 4.4, 27.4, .6), (S * 4.6, 28.2, 2.2), (S * 3.2, 29.2, 4.3), tie], 1.4), ([(S * 3.2, 25.0, 3.4), (S * 3.1, 27.2, 4.4), (S * 1.8, 29.4, 4.9), tie], 1.4))): clump("drawn_%s%d" % (tag, i), p, w, .36, **up)
    clump("drawn_nape", [(0, 24.6, 4.0), (0, 27.0, 4.7), (0, 29.4, 5.0), tie], 1.3, .36, **up)
    # what is too short for the tail: tongues behind the ears and at the nape
    for i, (x, y, z, w) in enumerate(((3.9, 24.4, 3.0, .9), (-3.9, 24.6, 2.9, .9), (2.0, 23.9, 4.6, .9), (-1.8, 23.7, 4.6, .95), (.1, 24.2, 4.9, .8))): clump("nape_%d" % i, [(x * .95, y + 3.6, z), (x, y + 2.0, z + .35), (x * 1.08, y, z + .75)], w, .34, tip=.6)
    # the sides: tufts flicked outwards; on his left the outer ones are white, from the parting to the cheek
    for i, (p, w) in enumerate((([(.2, 34.4, -.7), (2.7, 34.0, -1.2), (4.7, 32.5, -1.5), (6.0, 31.9, -1.6), (7.5, 32.5, -1.6)], 1.2), ([(.2, 34.4, .1), (3.1, 33.7, .1), (5.0, 31.2, .0), (6.2, 29.7, .0), (8.0, 29.2, .1)], 1.45),
                                ([(.4, 34.3, -1.2), (3.4, 33.3, -2.4), (4.9, 30.9, -2.8), (5.6, 29.1, -2.9), (6.9, 27.9, -3.0)], 1.15), ([(1.6, 34.2, 1.2), (3.6, 33.2, 2.4), (4.9, 31.6, 3.2), (6.4, 31.0, 3.9)], 1.1))): clump("flick_%d" % i, p, w * .9, .7, broad=.68, root=.35, tip=.86)
    for i, (p, w) in enumerate((([(-.8, 34.5, -.9), (-2.9, 34.3, -1.2), (-4.7, 33.2, -1.4), (-6.0, 32.7, -1.5), (-7.5, 33.3, -1.5)], 1.2), ([(-.8, 34.45, -.3), (-3.2, 34.0, -.6), (-5.1, 32.0, -.9), (-6.5, 30.9, -1.0), (-8.4, 30.9, -1.0)], 1.45),
                                ([(-.9, 34.4, -1.3), (-3.5, 33.6, -2.0), (-5.05, 31.0, -2.2), (-6.3, 29.3, -2.2), (-8.1, 28.8, -2.1)], 1.45), ([(-1.0, 34.3, -1.7), (-3.7, 33.1, -2.9), (-4.95, 30.2, -3.3), (-5.4, 27.9, -3.4), (-4.9, 24.7, -3.6)], 1.15),
                                ([(-.8, 34.4, .5), (-3.3, 33.7, .8), (-5.1, 31.0, .9), (-6.1, 28.7, .9), (-7.7, 27.6, 1.0)], 1.4))): clump("tuft_%d" % i, p, w, .45 if i == 3 else .85, True, broad=.45 if i == 3 else .66, root=.35)
    # the fringe: parted in the middle, it swings out over his brows and down both sides of the face
    for i, (x0, x1, x2, x3, x4, y3, y4, w, o) in enumerate(((.2, .9, 1.75, 2.0, 1.45, 29.7, 28.35, .85, .15), (-.3, -1.0, -1.8, -2.0, -1.5, 29.9, 28.6, .85, .15), (.5, 2.4, 3.6, 3.75, 3.2, 28.9, 27.2, 1.0, .1), (-.6, -2.4, -3.55, -3.7, -3.3, 29.0, 27.5, 1.0, .1),
                                                            (.8, 3.3, 4.3, 4.55, 4.15, 28.0, 25.4, 1.05, .0), (-.9, -3.2, -4.2, -4.45, -4.2, 28.2, 25.9, 1.0, .0), (.3, 1.7, 2.7, 2.85, 2.2, 29.2, 27.7, 1.05, .4), (-.5, -1.8, -2.75, -2.9, -2.45, 29.4, 28.0, 1.0, .4), (-.1, .15, .55, .6, .15, 30.0, 28.2, .55, .5))):
        clump("fringe_%d" % i, [(x0, 34.35, -1.4), (x1, 33.7, -3.6 - o * .5), (x2, 31.6, -4.6 - o), (x3, y3, -4.55 - o), (x4, y4, -4.2 - o * .6)], w, .34, broad=.5, tip=.80)
    # a lock before each ear, down to the jaw
    for S in (1, -1):
        clump("temple_%d" % (S > 0), [(S * 3.4, 33.0, -2.9), (S * 4.45, 30.6, -3.3), (S * 4.55, 27.6, -3.2), (S * 4.2, 25.0, -3.3), (S * 4.7, 22.8, -3.5)], .85, .34, tip=.70)
        clump("temple_b%d" % (S > 0), [(S * 3.6, 32.8, -1.6), (S * 4.6, 30.4, -2.0), (S * 4.75, 28.0, -1.8), (S * 5.2, 26.0, -1.6)], .8, .34, tip=.68)


# his arms, block by block, are Gojo's own (the user's wish: arms in the style of Gojo and Akaza; only the arms, chest and trousers stay smooth)
FORM = {e["name"]: e for e in json.load(open(OUT + "skins/gojo.bbmodel"))["elements"]}


def block(group, name, paint, form=None, low=None, k=4):
    """One of the blocks of that body, painted anew. low = squeezed downwards (y -> y)."""
    e = FORM[form or name]; (x0, y0, z0), (x1, y1, z1) = e["from"], e["to"]; o = np.array(e.get("origin", (0, 0, 0)), float); G.K = k
    turn = lambda q: (G.turn([q], e.get("rotation") or (0, 0, 0), o)[0])
    ring = lambda y: [list(turn([x, (low or (lambda v: v))(y), z])) for x, z in ((x1, z0), (x1, z1), (x0, z1), (x0, z0))]
    lo, hi = (low(y0), low(y1)) if low else (y0, y1); loft(group, name, [ring(y1), ring(y0)], lambda a: paint(a, lo, hi))


def both(group, names, paint, prefix="", **kw):
    for n in names:
        for side, tag in (("_R", "_r"), ("_L", "_l")): block(group + side if group in ("arm", "leg") else group, prefix + n + tag, paint, n + tag, **kw)


def black(light=1.5, folds=0.):
    """Black cloth in pixels: lit on its upper edge, dark on the lower one, slanting folds."""
    def paint(a, lo, hi):
        y = a.p[..., 1]; w = a.p[..., 0] if abs(a.n[0]) < .5 else a.p[..., 2]; q = np.full(a.t.shape, light + .7 * a.n[1] - .3 * a.n[2])
        if folds: k = (w * folds + .35 * np.sin(y * .55 + w)) % 1; q = np.where(k < .32, q + 1.1, q); q = np.where(k > .88, 0, q)
        else: q = np.where(((w + y * .7) % 3.1 < .5) & (y < hi - .4), q + .8, q)
        if abs(a.n[1]) < .5: q = np.where(y < lo + .3, q - (.6 if folds else 1.2), np.where(y > hi - .27, q + (.35 if folds else .8), q))
        return tones(BLACK, q)
    return paint


def arms():
    """Under the wide sleeves: black sleeves over the same arms, bare hands."""
    A = "arm"
    both(A, ("sleeve_x", "sleeve_z"), black(), low=lambda y: min(y, 23.2))  # (lower: its corners came out of the white sleeve)
    both(A, ("upper_skin_x", "upper_skin_z", "forearm_x", "forearm_z", "forearm_muscle", "wrist"), black(1.6), "low_")
    def hand(a, lo, hi):
        w = a.p[..., 2] if abs(a.n[0]) > .5 else a.p[..., 0]; y = a.p[..., 1]
        q = np.full(a.t.shape, 2.2 + .5 * a.n[1] - .3 * a.n[2]); q = np.where(((w % 1.05) < .25) & (y < 12.9), q - 1, q)
        return tones(SKIN, np.where(y < lo + .25, q - .8, q))
    both(A, ("palm", "fingers", "thumb"), hand, "low_")


def trunk():
    T = "torso"; G.K = 12; pic = chest_picture()
    def jacket(a):
        if a.n[2] < -.7: return read(pic, (4.15 - a.p[..., 0]) / 8.3 * 8, 24 - a.p[..., 1], 8, 12)
        return cloth_black(1.4)(a)
    loft(T, "jacket", [rect(y, 4.15, 2.2) for y in (24.02, 22.4, 20.8, 19.2, 17.6, 16, 14.4, 12.8)], jacket, (True, False))
    G.K = 8
    loft(T, "neck", [rect(25.6, 1.75, 1.6, 1.8), rect(23.6, 2.0, 1.8, 1.9)], lambda a: tones(SKIN, 1.2 + .6 * a.n[0] + 0 * a.t), (False, False))
    # the standing collar: a black band with a double white border along its top and down its two ends
    def band(end):
        def paint(a):
            q = tones(BLACK, 1 + .6 * a.n[1] + 0 * a.t)
            e = a.t * 1.75
            if end is not None: e = np.minimum(e, np.abs(a.p[..., 0] - end) * 1.0 + 9 * (a.p[..., 2] > -2.15))
            w = np.where((e < .20) | (e > .30) & (e < .46), 1, 0)
            return np.where((w > 0)[..., None], tones(WHITE, 3 + .5 * a.n[1] + 0 * a.t), np.where(((e >= .2) & (e <= .3))[..., None], tones(WHITE, 0 * a.t), q))
        return paint
    def wall(name, pts, end=None):  # (from above: (x, z) along the outside, ends included)
        for i in range(len(pts) - 1):
            (x0, z0), (x1, z1) = pts[i], pts[i + 1]; n = np.array([z1 - z0, x0 - x1], float); n /= np.linalg.norm(n); mx, mz = (x0 + x1) / 2, (z0 + z1) / 2
            if n @ np.array([mx, mz]) < 0: n = -n
            r = lambda y, o: [[x0 + n[0] * o, y, z0 + n[1] * o], [x1 + n[0] * o, y, z1 + n[1] * o], [x1 - n[0] * .3, y, z1 - n[1] * .3], [x0 - n[0] * .3, y, z0 - n[1] * .3]]
            loft(T, "collar_%s_%d" % (name, i), [r(25.35, .12), r(23.6, .22)], band(end), (True, False))
    wall("r", [(1.15, -2.45), (2.3, -2.4), (2.95, -1.3), (2.95, 1.3), (2.1, 2.4), (0, 2.6)], 1.15)
    wall("l", [(-1.75, -2.4), (-2.4, -2.3), (-2.95, -1.3), (-2.95, 1.3), (-2.1, 2.4), (0, 2.6)], -1.75)


def waist():
    R = "root"; G.K = 10
    def belt(a):
        q = 3 - .9 * a.t - .5 * abs(a.n[0]) + .4 * a.n[1]
        x = a.p[..., 0]; e = np.minimum(a.d[0], a.d[2])
        q = np.where(e < .12, .2, q); q = np.where((np.hypot((x - .9) % 1.8 - .9, a.p[..., 1] - 13.2) < .12) & (a.n[2] < -.5), 0, q)
        return tones(WHITE, q)
    loft(R, "belt", [rect(13.95, 4.35, 2.45), rect(12.5, 4.45, 2.55)], belt, (True, True))
    metal = lambda a: tones(SILVER, np.where(np.minimum(np.minimum(a.d[0], a.d[2]), np.minimum(a.d[1], a.d[3])) < .12, .6, 3.2 + .8 * a.n[1] - .4 * a.n[0]))
    bar = lambda n, x0, x1, y0, y1, z=-3.0: loft(R, n, [rect(y1, (x1 - x0) / 2, .2, cx=(x0 + x1) / 2, cz=z), rect(y0, (x1 - x0) / 2, .2, cx=(x0 + x1) / 2, cz=z)], metal)
    bar("buckle_top", -1.75, .45, 13.95, 14.2); bar("buckle_low", -1.75, .45, 12.3, 12.55); bar("buckle_l", -1.75, -1.45, 12.55, 13.95); bar("buckle_r", .15, .45, 12.55, 13.95); bar("buckle_pin", -.7, .3, 13.12, 13.38, -3.05)
    for i, x in enumerate((2.2, -3.0)): bar("loop_%d" % i, x - .22, x + .22, 12.4, 14.05, -2.6)
    G.K = 6
    loft(R, "hips", [body(12.9, 4.15, 2.4, 2.35), body(11.4, 4.75, 2.85, 2.8), body(9.8, 4.6, 2.9, 2.9)], cloth_black(1.35), (False, False))


def legs():
    L = "leg"; c = 2.15; G.K = 6
    r = lambda y, w, f, b, dx=0.: body(y, w, f, b, .1, cx=c + dx)
    p = cloth_black(1.25, 1.35)
    # wide trousers, gathered above the shin
    pair(L, "thigh", [r(12.6, 2.1, 2.3, 2.25), r(10.6, 2.55, 2.85, 2.7, .1), r(8.4, 2.85, 3.05, 2.95, .2), r(6.6, 3.0, 3.1, 3.05, .25)], p, (False, False))
    pair(L, "knee_cloth", [r(7.9, 2.95, 3.12, 3.05, .22), r(6.0, 3.12, 3.25, 3.2, .28), r(4.6, 3.12, 3.25, 3.25, .28)], p, (False, False))
    pair(L, "puff", [r(5.4, 3.02, 3.12, 3.1, .25), r(4.3, 3.25, 3.4, 3.4, .28), r(3.5, 3.0, 3.1, 3.15, .2), r(3.05, 1.8, 1.9, 1.9)], p, (False, True))
    G.K = 9
    def wraps(a):  # strips of cloth round the shin, crossing
        g = np.arctan2(a.p[..., 0] - math.copysign(c, a.p[..., 0].mean()), -a.p[..., 2]); y = a.p[..., 1]
        k = (y + .22 * np.sin(g * 1.0 + .8)) / .62 % 1; j = (y - .30 * g) / 1.35 % 1
        q = 2.9 - .5 * a.n[2] * .5 - .6 * (k > .72); q = np.where((k < .13) | (j < .06), .1, q)
        return tones(WHITE, q)
    pair(L, "wrap", [r(3.4, 1.72, 1.8, 1.85), r(2.0, 1.66, 1.72, 1.8), r(1.0, 1.5, 1.55, 1.62)], wraps, (False, False))
    foot = lambda z, w, h, y0=.42: [[c - w, y0, z], [c - w, y0 + h * .6, z], [c - w * .55, y0 + h, z], [c + w * .55, y0 + h, z], [c + w, y0 + h * .6, z], [c + w, y0, z]]
    G.K = 7
    pair(L, "tabi", [foot(1.95, 1.3, 1.3), foot(.9, 1.7, 1.75), foot(-1.3, 1.65, 1.5), foot(-3.0, 1.55, .95), foot(-3.9, 1.15, .5)], cloth_black(1.6))
    sole = lambda z, w: [[c - w, 0, z], [c - w, .46, z], [c + w, .46, z], [c + w, 0, z]]
    pair(L, "zori", [sole(2.35, 1.35), sole(1.4, 1.8), sole(-3.3, 1.9), sole(-4.45, 1.25)], lambda a: tones([hx(q) for q in ("5B5148", "8E8375", "C9BFAF", "E4DCCD")], 2.4 + .8 * a.n[1] - .5 * a.n[2] - .8 * (a.p[..., 1] < .12)))
    for s in (-1, 1): pair(L, "strap_%d" % (s > 0), [blade((c + s * 1.62, 1.0, -.9), (0, 0, 1), (0, 1, 0), .34, .22), blade((c + s * 1.0, 1.72, -1.9), (0, 0, 1), (0, 1, 0), .32, .2), blade((c + .1, 1.42, -3.1), (0, 0, 1), (0, 1, 0), .3, .2)], lambda a: tones(WHITE, .9 + .9 * a.n[1] + 0 * a.t))


# ================================================================= the haori and the long hair at rest (his own space, after his build)
FIT = lambda y: .90 + (.78 - .90) * min(1, max(0, (20 - y) / 5))


def haori():
    """One sheet from the edge of his right breast round his back to the left one: 27 columns; rows from the shoulders to the hem."""
    N, M, PIN = 27, 18, 6; at = []
    for r in range(M):
        for c in range(N):
            s = c / (N - 1) * 2 - 1; S = -1 if s > 0 else 1; q = abs(s)  # q: 1 = the edge in front, 0 = the middle of his back
            # round him: back, side, front
            if q < .42: k = q / .42; x, z, side = 3.85 * k ** .95, 2.75 - .3 * k ** 3, 0
            elif q < .62: k = (q - .42) / .2; g = k * math.pi; x, z, side = 3.85 + .42 * math.sin(g), 2.45 * math.cos(g), math.sin(g)
            else: k = (q - .62) / .38; x, z, side = 3.85 - 1.5 * k, -2.45 - .40 * math.sin(min(1, k * 1.6) * math.pi / 2), 0
            front = q > .52
            hem = 4.6 if q < .3 else 4.6 + 2.0 * math.sin(min(1, (q - .3) / .3) * math.pi / 2) if q < .6 else 6.6 - 3.1 * ((q - .6) / .4) ** 1.3
            top = 24.45 - .12 * x + (.35 if q < .42 else 0)
            if r < PIN:
                k = r / (PIN - 1); y = top + (19.6 - top) * k
                if r == 0: z *= .30 if q > .42 else 1.05; x = min(x, 3.9)
                elif r == 1: z *= .97; y = top + (19.6 - top) * .16
            else:
                k = (r - PIN + 1) / (M - PIN); y = 19.6 + (hem - 19.6) * k; out = 1 + .50 * k ** 1.15
                x *= out * (1.0 if not front else 1 + .10 * k); z = z * (1 + .72 * k ** 1.2)
            at += [round(S * x, 4), round(y, 4), round(z, 4)]
    return dict(name="body", joint="trunk", closed=False, n=N, m=M, pin=PIN, at=at, uv=[0, .25, .25, .5], goal=[0] * PIN + [round(.0009 * (1 - i / (M - PIN)), 5) for i in range(M - PIN)])


def sleeve(S):
    """A tube round the arm: tight on the shoulder, then wide, its mouth hanging below the forearm."""
    N, M, PIN = 14, 12, 5; at = []
    rows = [(25.05, .1, .1, 4.8), (24.68, 1.75, 1.85, 5.05), (23.4, 1.98, 2.15, 5.3), (21.6, 2.12, 2.35, 5.33), (20.0, 2.2, 2.45, 5.38)]
    for r in range(M):
        if r < PIN: y, a, b, cx = rows[r]; k = 0
        else: k = (r - PIN + 1) / (M - PIN); y, a, b, cx = 20.0 - 4.0 * k, 2.2 + .45 * k, 2.45 + .75 * k, 5.38 + .15 * k
        for c in range(N):
            g = 2 * math.pi * c / N; e = .55 if r else 1; x, z = (math.copysign(abs(q) ** e, q) for q in (math.cos(g), math.sin(g)))  # (square, as the arm in it)
            at += [round(S * (cx + a * x), 4), round(y - k * (.7 * (z + 1) / 2 + .4 * (x + 1) / 2), 4), round(b * z + .15 * k, 4)]
    return dict(name="sleeve", joint="arm_R" if S > 0 else "arm_L", closed=True, n=N, m=M, pin=PIN, at=at, uv=[.5, .75, .75, 1], goal=[0] * PIN + [round(.022 * (1 - i / (M - PIN)) ** 2 + .0014, 5) for i in range(M - PIN)])


K = 15


def locks():
    r = np.random.default_rng(169); out = []

    def lock(group, root, way, length, thick, tint, curl):
        """way = where it goes at first; then it falls. curl = how far its wave goes sideways towards the tip."""
        d = np.array(way, float); d /= np.linalg.norm(d); seg = length / (K - 1); steps = []
        for k in range(1, K):
            t = k / (K - 1); fall = min(1, t * length / 4.2) ** .8
            v = d * (1 - fall) + np.array([0, -1, 0]) * fall + np.array([.10 * np.sign(root[0]) * (group == 0), 0, 0]) * t
            steps += [round(float(q), 4) for q in v / np.linalg.norm(v) * seg]
        out.append(dict(group=group, root=[round(float(q), 4) for q in root], way=steps, thick=round(thick, 3), turn=round(float(r.random() * .5 - .25), 3), tint=tint, curl=round(float(curl), 3), phase=round(float(r.random() * .25), 3)))
    if STYLE == "spiky": return out  # (nothing long enough to swing)
    if STYLE == "long":
        # down his back, in three layers, the outer ones from higher up and longer; then behind and before each shoulder
        for layer, (n, y, z, L, w) in enumerate(((5, 25.6, 2.6, 11.5, 2.7), (6, 27.4, 3.4, 15.0, 3.3), (7, 29.6, 3.3, 18.5, 3.5))):
            for i in range(n):
                s = (i + .5) / n * 2 - 1; s += (r.random() - .5) * .10
                lock(0, (s * w, y - .5 * abs(s), z - 1.6 * abs(s) ** 2.5), (s * .9, -.3, 1), L * (.80 + .30 * r.random()) * (1 - .12 * abs(s)), 1.7 + .5 * r.random(), int(i % 2), (1 if s > 0 else -1) * (1.5 + 1.1 * r.random()) * (-1 if r.random() < .3 else 1))
        for S, g in ((1, 1), (-1, 2)):
            for i, (x, y, z, wx, wz, L, w, c) in enumerate(((2.9, 28.0, 3.2, .1, 1.3, 14.5, 1.5, 1.6), (3.35, 28.0, -2.8, .05, -1.2, 13.6, 1.15, 1.7), (3.45, 28.2, -3.3, .05, -1.1, 12.2, .95, -1.3))):
                lock(g, (S * x, y, z), (S * wx, -.8, wz), L * (.95 + .1 * r.random()), w, int(i % 2), S * c)
        for l in out: l["waves"] = 1.5
        return out
    # the tail: tied high behind the head it rises, turns over and falls in great waves; the locks end one tier below the other, all the way down
    n = 30
    for i in range(n):
        t = i / (n - 1); L = 7.5 + 18.5 * t ** 1.1; g = i * 2.39996 + .4; q = .45 + .55 * math.sqrt((i * .618 + .3) % 1); x, z = q * math.cos(g), q * math.sin(g) * .8 + 1.3 * (1 - t)  # (the short ones lie outside)
        lock(0, (x * .9, 31.2 + .5 * z, 5.0 + .35 * z), (x * 1.6, .75 + .45 * z, 1.0 + 1.0 * z), L, 1.5 + .5 * r.random(), int(i % 2), (1 if x > 0 else -1) * (1.0 + .7 * r.random()))
        w = L / 7.5; out[-1].update(waves=round(w, 3), phase=round((.45 - w) % 2, 3))  # (each ends in a hook outwards)
    return out


def fabric():
    """1024 x 512: the haori outside | its lining | the sleeve outside | its lining. u from edge to edge (round the sleeve), v down."""
    W, H = 256, 512; r = np.random.default_rng(12); im = Image.new("RGB", (W * 4, H))

    def panel(n, ramp, base, folds, long):
        o = 3; p = Image.new("RGB", (W * o, H * o), tuple(int(v) for v in ramp[base])); d = ImageDraw.Draw(p)
        for i in range(folds):
            u = (i + .5 + (r.random() - .5) * .7) / folds * W * o; w = (7 + 15 * r.random()) * o; up = r.random() < .55 or n > 1; a, b = (H * o * (.10 + .30 * r.random()), H * o) if up else (H * o * (.05 + .1 * r.random()), H * o * (.45 + .4 * r.random()))
            lean = (r.random() - .5) * 26 * o; tri = [(u, a), (u + lean + w, b), (u + lean - w * .4, b)] if up else [(u - w * .5, a), (u + w * .6, a), (u + lean, b)]
            d.polygon(tri, fill=tuple(int(v) for v in ramp[max(0, base - 1 - (r.random() < .25))]))
            d.line([tri[0], tri[2]], fill=tuple(int(v) for v in ramp[max(0, base - 2)]), width=o)
        return d, p, o
    for n, (ramp, base, folds) in enumerate(((WHITE, 3, 13), (WHITE, 0, 9), (WHITE, 3, 8), (BLACK, 1, 7))):
        d, p, o = panel(n, ramp, base, folds, True); q = lambda pts: [(x * W * o, y * H * o) for x, y in pts]; ink = lambda c: tuple(int(v) for v in c)
        if n < 2:
            for m in (0, 1):  # the dark corners of the hem, the seam along the edge
                f = lambda pts: q([(abs(m - x), y) for x, y in pts])
                d.polygon(f([(0, .80), (0, 1), (.13, 1), (.085, .91), (.04, .90)]), fill=ink(BLACK[2] if n == 0 else BLACK[1])); d.line(f([(0, .80), (.04, .90), (.085, .91), (.13, 1)]), fill=ink(BLACK[0]), width=2 * o)
                if n == 0: d.line(f([(.030, 0), (.030, .82)]), fill=ink(WHITE[1]), width=2 * o)
            d.polygon(q([(.40, 1), (.47, .93), (.52, .95), (.58, 1)]), fill=ink(WHITE[0]))
            for m in (.21, .79):
                if n == 0: d.line(q([(m, .0), (m, .30)]), fill=ink(WHITE[0]), width=o)
        d.rectangle([0, H * o * .985, W * o, H * o], fill=ink(ramp[0] if n < 3 else BLACK[0]))
        if n == 2: d.rectangle([0, H * o * .955, W * o, H * o * .965], fill=ink(WHITE[1]))
        im.paste(p.resize((W, H), Image.LANCZOS), (n * W, 0))
    return im.convert("RGBA")


def hair_picture():
    """512 x 512: two kinds of lock (u halves, once round it), v from the root to the tip: black, then long wedges of teal; flat tones, a few strokes."""
    W, H, o = 256, 512, 3; im = Image.new("RGB", (W * 2, H)); r = np.random.default_rng(8); ink = lambda c: tuple(int(v) for v in c)
    for h, start in ((0, .48), (1, .38)) if STYLE == "long" else ((0, .70), (1, .60)):
        p = Image.new("RGB", (W * o, H * o), ink(HAIR[1])); d = ImageDraw.Draw(p); q = lambda pts: [(x * W * o, y * H * o) for x, y in pts]
        def wedge(x, y0, y1, w, col, up=False):  # (a long stroke, pointed at both ends or broad at the foot; also across the seam)
            for m in (-1, 0, 1): d.polygon(q([(x + m, y0), (x + m + w, y1 if up else (y0 + y1) / 2), (x + m - w * (1 if up else .2), y1)]), fill=ink(col))
        for i in range(9): wedge(r.random(), .02 + .25 * r.random(), .30 + .3 * r.random(), .012 + .014 * r.random(), HAIR[3])
        d.rectangle([0, (start + .22) * H * o, W * o, H * o], fill=ink(TEAL[2]))
        for i in range(7): x = (i + .3 + .4 * r.random()) / 7; y = start - .06 + .16 * r.random(); wedge(x, y - .03, start + .23, .100, hx("24464E"), True); wedge(x, y, start + .23, .092, TEAL[2], True)
        for i in range(6): wedge(r.random(), start + .10 + .15 * r.random(), 1.0, .05 + .04 * r.random(), TEAL[1], r.random() < .5)
        for i in range(5): wedge(r.random(), start + .16 + .15 * r.random(), .97, .018 + .016 * r.random(), TEAL[3 + (i > 3)])
        for i in range(3): wedge(r.random(), start + .12 + .1 * r.random(), .95, .007, TEAL[0])
        im.paste(p.resize((W, H), Image.LANCZOS), (h * W, 0))
    return im.convert("RGBA")


# ================================================================= writing it all
def write(name, pics, body=True):
    def src(im): b = io.BytesIO(); im.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
    uid = lambda s: str(uuid.uuid5(uuid.NAMESPACE_OID, name + s))
    base = [e for e in json.load(open(OUT + "skins/gojo.bbmodel"))["elements"] if body and e["name"].startswith("base_")]
    out = [{"name": g, "origin": [0, 0, 0], "uuid": uid("-g-" + g), "export": True, "isOpen": False, "children": c} for g, c in G.groups.items()]
    if base: out.append({"name": "base", "origin": [0, 0, 0], "uuid": uid("-g-base"), "export": True, "isOpen": False, "children": [e["uuid"] for e in base]})
    tex = [{"name": n, "id": str(i), "width": im.width, "height": im.height, "uv_width": G.S, "uv_height": G.S, "visible": True, "render_mode": "default", "uuid": uid(n), "source": src(im)} for i, (n, im) in enumerate(pics)]
    json.dump({"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": name, "resolution": {"width": G.S, "height": G.S}, "elements": base + G.elements, "outliner": out, "textures": tex}, open(OUT + "skins/%s.bbmodel" % name, "w", newline="\n"), separators=(",", ":"))
    print(name, len(G.elements), "pieces,", sum(len(e["faces"]) for e in G.elements), "sides, picture used to", G.shelf[1] + G.shelf[2], "of", G.S)


def clean():
    G.atlas[:] = 0; G.shelf[:] = [0, 0, 0]; G.elements.clear(); G.groups.clear()


if __name__ == "__main__":
    T = OUT + "textures/entity/"
    import muichirokatana as katana
    clean(); head(); trunk(); arms(); waist(); legs()
    skin = paint_skin(); parts = Image.fromarray(G.atlas.copy()); skin.save(T + "muichiro_skin.png"); parts.save(T + "muichiro_parts.png"); fabric().save(T + "muichiro_haori.png"); hair_picture().save(T + "muichiro_hair.png")
    write("muichiro", [("muichiro_skin.png", skin), ("muichiro_parts.png", parts)])
    json.dump(dict(k=K, sheets=[haori(), sleeve(1), sleeve(-1)], locks=locks(), hip=katana.hip()), open(OUT + "skins/muichiro_cloth.json", "w", newline="\n"), separators=(",", ":"))
    # the icon of the wheel, on the mist
    os.environ["BGWHO"] = "muichiro"
    import akazapreview as sp
    face = np.array(sp.render(20, -4, "stand", 27, 27.2, 512, 512)).astype(float)
    y, x = np.mgrid[0:512, 0:512] / 255.5 - 1; bg = (np.abs(face - (45, 25, 45)).max(-1) < 1)[..., None]
    halo = np.clip(1.15 - np.hypot(x, y), 0, 1)[..., None] * np.array([84, 150, 158]) + np.array([8, 16, 24])
    face = np.clip(np.where(bg, halo, face * 1.12), 0, 255)
    Image.fromarray(face.astype(np.uint8)).convert("RGBA").resize((256, 256), Image.LANCZOS).save(OUT + "textures/gui/character_muichiro.png")
