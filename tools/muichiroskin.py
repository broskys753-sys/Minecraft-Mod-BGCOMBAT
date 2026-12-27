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
import muichirohair as hair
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
    s = Sheet(8, 8, SKIN[2], 32, 4); ink = hx("0B0A10"); shade = SKIN[1] * .6 + SKIN[2] * .4
    s.poly([(0, 0), (8, 0), (8, 3.55), (6.9, 3.75), (5.6, 3.6), (4.5, 3.85), (4, 4.3), (3.5, 3.85), (2.4, 3.6), (1.1, 3.75), (0, 3.55)], shade)  # under the fringe
    # the green mark on the left of his forehead and his left cheek, traced from the user's fourth picture (0.179)
    def mark(pts, x0, y0, X, Y, k):
        pts = [(X + (x - x0) * k, Y + (y - y0) * k) for x, y in pts]; s.poly(pts, hx("17573A"), hx("0E3B27"), .05)
    mark([(410, 80), (365, 75), (340, 90), (325, 118), (290, 120), (250, 135), (228, 165), (219, 205), (238, 178), (262, 166), (284, 178), (291, 203), (279, 224), (250, 228), (222, 245), (207, 280), (212, 332), (219, 295), (236, 270), (259, 268), (277, 288), (270, 313), (240, 326), (262, 340), (290, 335), (312, 315), (318, 285),
          (318, 255), (332, 234), (352, 222), (376, 224), (393, 246), (384, 274), (345, 288), (375, 298), (405, 290), (428, 272), (450, 252), (475, 252), (495, 275), (496, 305), (468, 333), (505, 330), (522, 310), (522, 270), (505, 235), (475, 200), (450, 150), (430, 105)], 207, 75, 4.40, 1.36, .0070)
    s.poly([(0, 0), (8, 0), (8, 1.9), (7.5, 1.62), (7.1, 1.98), (6.75, 1.6), (6.35, 1.86), (6.0, 1.58), (5.55, 1.72), (5.1, 1.55), (4.75, 1.78), (4.3, 1.56), (3.9, 1.8), (3.4, 1.56), (2.8, 1.8), (2.2, 1.56), (1.5, 1.85), (.8, 1.56), (0, 1.9)], hair.HAIR[1])  # (the hair begins in points)
    mark([(552, 490), (515, 505), (500, 540), (480, 565), (440, 570), (405, 585), (388, 610), (383, 655), (400, 625), (425, 610), (460, 612), (490, 600), (515, 575), (552, 558)], 383, 490, 6.50, 4.92, .0082)
    mark([(566, 590), (540, 610), (525, 645), (490, 670), (460, 680), (445, 715), (455, 755), (468, 785), (462, 815), (443, 835), (445, 865), (460, 890), (450, 915), (422, 945), (455, 930), (478, 905), (480, 870), (478, 840), (500, 815), (530, 805), (566, 800), (566, 775), (530, 780), (500, 770), (487, 745), (492, 715), (515, 700), (566, 675)], 383, 490, 6.46, 4.98, .0064)
    # the eyes, from the user's pictures (0.178): green, sharp, a heavy black lid that rises outwards, brows drawn down to the middle
    for m in (1, -1):
        q = lambda pts: [(4 - m * 1.80 + m * x, 4.44 + y) for x, y in pts]  # (x towards the nose, y down)
        up = [(-1.10, -.30), (-.70, -.56), (-.15, -.60), (.40, -.34), (.98, .24)]; low = [(.98, .24), (.55, .46), (.05, .52), (-.50, .40), (-.88, .10), (-1.10, -.30)]
        s.poly(q(up + low), hx("F2F5F4")); x, y = q([(-.08, -.05)])[0]
        for r, c in ((.50, "0F3A29"), (.44, "2C8A5E"), (.36, "46AE7C")): s.disc(x, y, r, hx(c))
        s.poly([(x + .36 * math.cos(g), y + .36 * math.sin(g)) for g in np.linspace(.35, math.pi - .35, 20)], hx("8FDDB4"))  # lighter below
        s.poly([(x + .36 * math.cos(g), y + .36 * math.sin(g)) for g in np.linspace(math.pi + .25, 2 * math.pi - .25, 20)], hx("1F6B48"))
        s.poly([(x + .11 * math.cos(g), y + .21 * math.sin(g)) for g in np.linspace(0, 2 * math.pi, 24)], hx("0A1F17")); s.disc(x - .16, y - .17, .075, hx("F4FFF9"))
        s.poly(q([(-1.25, -.95), (1.1, -.95), (1.1, .18), (.98, .20), (.40, -.38), (-.15, -.64), (-.70, -.60), (-1.10, -.34)]), shade); s.poly(q([(.98, .27), (.55, .49), (.05, .55), (-.50, .43), (-.5, .62), (.6, .62), (1.1, .4)]), SKIN[2])  # (what of the iris is outside the lids)
        s.poly(q([(-1.42, -.50), (-1.12, -.44), (-.72, -.72), (-.15, -.77), (.44, -.50), (.86, -.08), (1.08, .34), (.80, .14), (.37, -.24), (-.15, -.47), (-.64, -.44), (-.95, -.26), (-.86, .10), (-1.12, -.20)]), ink)
        s.line(q([(-.86, .10), (-.50, .40), (.05, .52), (.55, .46), (1.02, .27)]), hx("33262B"), .06)
        s.line(q([(-.85, -.92), (-.2, -.96), (.45, -.72)]), hx("9C8180"), .05)  # the fold of the lid
        s.poly(q([(-1.25, -1.22), (-.35, -1.36), (.45, -1.12), (1.12, -.62), (.98, -.60), (.38, -.92), (-.35, -1.14)]), hx("121116"))  # the brow
    # a thin torn scar across his nose, a star of a scar on his left cheek, scratches; on his right the old cuts over the brow (0.179, the user's pictures)
    line, soft = hx("5A3F3E"), SCAR * .55 + SKIN[1] * .45
    s.poly([(2.55, 5.34), (2.95, 5.22), (3.30, 5.28), (3.62, 5.13), (3.95, 5.20), (4.25, 5.12), (4.62, 5.24), (4.95, 5.24), (5.55, 5.44), (4.98, 5.36), (4.60, 5.38), (4.22, 5.27), (3.92, 5.36), (3.60, 5.28), (3.28, 5.42), (2.95, 5.35)], SCAR, line, .035)
    s.line([(2.25, 5.52), (2.7, 5.62), (3.25, 5.56)], line, .035)
    s.poly([(5.72, 6.06), (6.18, 6.26), (6.42, 5.98), (6.38, 6.30), (6.85, 6.34), (6.40, 6.42), (6.44, 6.76), (6.22, 6.47), (5.84, 6.70), (6.08, 6.36)], soft, line, .035)
    hatch = lambda x, y, n, l=.26: [s.line([(x + i * .10, y + i * .05), (x + i * .10 - l * .55, y + i * .05 + l)], line, .028) for i in range(n)]
    hatch(5.95, 5.52, 4); hatch(6.25, 7.12, 5); hatch(1.35, 5.75, 4); hatch(3.55, 5.44, 3, .18)
    for l in ([(1.05, 2.35), (1.65, 2.75), (2.75, 3.05)], [(1.0, 3.0), (1.6, 2.72), (2.3, 2.25)], [(1.25, 2.1), (1.75, 2.3)]): s.line(l, line, .045)
    # nose and mouth, drawn (the cube stays a cube)
    s.poly([(3.72, 5.40), (3.90, 5.36), (3.98, 5.72), (4.18, 6.00), (3.92, 5.94), (3.70, 5.80)], SKIN[1])
    s.line([(3.88, 5.78), (4.02, 5.92), (4.22, 6.04)], ink, .07); s.line([(4.50, 5.86), (4.62, 5.84)], line, .06)
    s.line([(3.22, 6.86), (3.45, 6.80), (4.0, 6.77), (4.55, 6.80), (4.78, 6.86)], ink, .065)
    s.poly([(3.68, 7.06), (4.32, 7.06), (4.16, 7.22), (3.86, 7.22)], SCAR * .5 + SKIN[1] * .5)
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
    limb(0, 0, 8, 8, 8, lambda n, X, Y, w: read(face, X, Y, 8, 8) if n == "front" else tones(SKIN, 1 + 0 * X) if n == "bottom" else np.broadcast_to(hair.HAIR[1], X.shape + (3,)) if n in ("back", "top") else
         np.where(((X > 5.4) if n == "right" else (X < 2.6))[..., None], tones(SKIN, 1.6 + .6 * (Y > 4.5)), np.broadcast_to(hair.HAIR[1], X.shape + (3,))))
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


def head():
    H = "head"
    # the plain cube of Minecraft (the user's wish), a piece of its own because its picture is finer than the skin's
    G.K = 32; f = face_picture()
    def side(a):  # dark where the hair lies over it, skin before and under the ears and at the nape
        if a.n[1] < -.35: return tones(SKIN, 1.15 + 0 * a.t)
        y, z = a.p[..., 1], a.p[..., 2]; dark = y > 25.6 if a.n[2] > .5 else (y > 28.9) | (z > .3) & (y > 25.7 + .5 * np.abs((z * 1.7) % 2 - 1))
        return np.where(np.broadcast_to(dark, a.t.shape)[..., None], hair.HAIR[1], tones(SKIN, 1.75 + 0 * a.t))
    loft(H, "face", [rect(31.9, 3.4, 3.3), rect(30.9, 4.0, 4.0), rect(24, 4.0, 4.0)], lambda a: np.where((a.p[..., 1] > 30.5)[..., None], hair.HAIR[1], read(f, 4 - a.p[..., 0], 32 - a.p[..., 1], 8, 8)) if a.n[2] < -.45 else side(a), (False, True))
    G.K = 24
    def ear(a):  # its rim, and the hollow in it
        y, z = a.p[..., 1] - 27.3, a.p[..., 2] + .95; r = np.hypot(y / 1.05, z / .72)
        return np.where(((np.abs(r - .72) < .07) & (z < .42) & (abs(a.n[0]) > .5))[..., None], hx("5A3F3E"), tones(SKIN, 2.1 - 1.5 * (np.hypot((y + .05) / .5, (z + .02) / .3) < 1) - .5 * (r < .7)))
    pair(H, "ear", [rect(28.3, .35, .75, cx=4.25, cz=-.9), rect(26.2, .28, .5, cx=4.2, cz=-1.0)], ear)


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


# ================================================================= writing it all
def write(name, pics, body=True, more=None, size=None):
    size = size or G.S
    def src(im): b = io.BytesIO(); im.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
    uid = lambda s: str(uuid.uuid5(uuid.NAMESPACE_OID, name + s))
    base = [e for e in json.load(open(OUT + "skins/gojo.bbmodel"))["elements"] if body and e["name"].startswith("base_")]
    for e in base:
        for f in e["faces"].values(): f["uv"] = [t * size / G.S for t in f["uv"]]
    out = [{"name": g, "origin": [0, 0, 0], "uuid": uid("-g-" + g), "export": True, "isOpen": False, "children": c} for g, c in {g: G.groups.get(g, []) + (more.groups.get(g, []) if more else []) for g in {**G.groups, **(more.groups if more else {})}}.items()]
    if base: out.append({"name": "base", "origin": [0, 0, 0], "uuid": uid("-g-base"), "export": True, "isOpen": False, "children": [e["uuid"] for e in base]})
    tex = [{"name": n, "id": str(i), "width": im.width, "height": im.height, "uv_width": size, "uv_height": size, "visible": True, "render_mode": "default", "uuid": uid(n), "source": src(im)} for i, (n, im) in enumerate(pics)]
    json.dump({"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": name, "resolution": {"width": size, "height": size}, "elements": base + G.elements + (more.elements if more else []), "outliner": out, "textures": tex}, open(OUT + "skins/%s.bbmodel" % name, "w", newline="\n"), separators=(",", ":"))
    print(name, len(G.elements), "pieces,", sum(len(e["faces"]) for e in G.elements), "sides, picture used to", G.shelf[1] + G.shelf[2], "of", G.S)


def clean():
    G.atlas[:] = 0; G.shelf[:] = [0, 0, 0]; G.elements.clear(); G.groups.clear()


if __name__ == "__main__":
    T = OUT + "textures/entity/"
    import muichirokatana as katana
    clean(); head(); trunk(); arms(); waist(); legs(); sheet = np.zeros((2048, 2048, 4), np.uint8); sheet[:1024, :1024] = G.atlas; sheet[:, 1024:] = np.array(hair.build())  # (his body on the left, his hair on the right)
    skin = paint_skin(); parts = Image.fromarray(sheet); skin.save(T + "muichiro_skin.png"); parts.save(T + "muichiro_parts.png"); fabric().save(T + "muichiro_haori.png"); hair.hair_picture().save(T + "muichiro_hair.png")
    write("muichiro", [("muichiro_skin.png", skin), ("muichiro_parts.png", parts)], more=hair, size=2048)
    json.dump(dict(k=hair.K, sheets=[haori(), sleeve(1), sleeve(-1)], locks=hair.locks(), hip=katana.hip()), open(OUT + "skins/muichiro_cloth.json", "w", newline="\n"), separators=(",", ":"))
    # the icon of the wheel, on the mist
    os.environ["BGWHO"] = "muichiro"
    import akazapreview as sp
    face = np.array(sp.render(20, -4, "stand", 27, 27.2, 512, 512)).astype(float)
    y, x = np.mgrid[0:512, 0:512] / 255.5 - 1; bg = (np.abs(face - (45, 25, 45)).max(-1) < 1)[..., None]
    halo = np.clip(1.15 - np.hypot(x, y), 0, 1)[..., None] * np.array([84, 150, 158]) + np.array([8, 16, 24])
    face = np.clip(np.where(bg, halo, face * 1.12), 0, 255)
    Image.fromarray(face.astype(np.uint8)).convert("RGBA").resize((256, 256), Image.LANCZOS).save(OUT + "textures/gui/character_muichiro.png")
