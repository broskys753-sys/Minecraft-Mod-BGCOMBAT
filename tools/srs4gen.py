"""Textures of Seiran's ability 4 (client/fx/SrDragonFx.java, 0.71), drawn here from scratch in the inked blue of his other
moves: the dragon of energy that circles the two of them (the whole length of it, head to the right), in two drawings -
jaws wide open, jaws half closed.
Run from the project's root: python tools/srs4gen.py   (needs numpy and pillow)
"""
import math
import random
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

from srlight import lighter

OUT = "src/main/resources/assets/bgblades/textures/entity/"
W, H, K = 1024, 256, 3
INK = (9, 8, 66)


def curve(pts, n=24):
    """Smooth closed or open line through points (Catmull-Rom)."""
    out = []
    p = [pts[0]] + list(pts) + [pts[-1]]
    for i in range(1, len(p) - 2):
        for k in range(n):
            t = k / n
            a, b, c, d = p[i - 1], p[i], p[i + 1], p[i + 2]
            out.append(tuple(0.5 * (2 * b[j] + (c[j] - a[j]) * t + (2 * a[j] - 5 * b[j] + 4 * c[j] - d[j]) * t * t + (3 * b[j] - a[j] - 3 * c[j] + d[j]) * t ** 3) for j in (0, 1)))
    out.append(tuple(pts[-1]))
    return out


def spine(x):
    return 138 + 17 * math.sin(x * 0.0165 + 0.6) * min(1, (860 - x) / 160 + 0.15) if x < 860 else 138


def girth(x):
    u = min(1, max(0, x / 800))
    return 2 + 30 * u ** 0.62 * (1 - 0.16 * max(0, (x - 640) / 160))


class Pen:
    def __init__(self):
        self.fill = Image.new("L", (W * K, H * K), 0)   # how bright the light is inside
        self.mask = Image.new("L", (W * K, H * K), 0)
        self.line = Image.new("L", (W * K, H * K), 0)
        self.f, self.m, self.l = (ImageDraw.Draw(i) for i in (self.fill, self.mask, self.line))

    def s(self, pts):
        return [(x * K, y * K) for x, y in pts]

    def shape(self, pts, light, edge=3.2):
        q = self.s(pts)
        self.f.polygon(q, fill=light)
        self.m.polygon(q, fill=255)
        self.l.polygon(q, fill=0)      # what lies under it is covered
        self.l.line(q + [q[0], q[1]], fill=255, width=int(edge * K), joint="curve")

    def stroke(self, pts, w=2.0):
        self.l.line(self.s(pts), fill=255, width=max(1, int(w * K)), joint="curve")

    def blade(self, root, tip, w, bend, light, edge=2.6, root_w=1.0):
        """A flame-shaped tuft from root to tip."""
        dx, dy = tip[0] - root[0], tip[1] - root[1]
        ln = math.hypot(dx, dy)
        nx, ny = -dy / ln, dx / ln
        mid = lambda k, o: (root[0] + dx * k + nx * (o + bend * math.sin(k * math.pi)), root[1] + dy * k + ny * (o + bend * math.sin(k * math.pi)))
        up = curve([mid(0, w * root_w), mid(0.35, w * 0.9), mid(0.7, w * 0.42), tip], 10)
        dn = curve([mid(0, -w * root_w), mid(0.35, -w * 0.75), mid(0.7, -w * 0.28), tip], 10)
        self.shape(up + dn[::-1], light, edge)
        self.stroke(curve([mid(0.12, 0), mid(0.4, 0), mid(0.72, w * 0.06)], 8), 1.2)

    def curl(self, x, y, r, turn, light):
        """A scroll of smoke."""
        pts = [(x + r * (1 - k / 34) * math.cos(turn + k * 0.27), y + r * (1 - k / 34) * math.sin(turn + k * 0.27)) for k in range(30)]
        self.f.line(self.s(pts), fill=light, width=int(6 * K), joint="curve")
        self.m.line(self.s(pts), fill=255, width=int(6 * K), joint="curve")
        self.stroke(pts, 1.6)


def leg(p, x, fwd):
    y = spine(x) + girth(x) * 0.5
    knee, paw = (x + 20 * fwd, y + 34), (x + 52 * fwd, y + 44)
    p.shape(curve([(x - 17, y - 4), (x - 6, y + 26), knee, (x + 34 * fwd, y + 47), paw, (x + 46 * fwd, y + 33), (x + 22 * fwd, y + 18), (x + 17, y - 4)], 8), 150)
    for i, a in enumerate((-0.5, 0.0, 0.55)):
        tip = (paw[0] + fwd * 24 * math.cos(a), paw[1] + 20 * math.sin(a) + 2)
        p.blade((paw[0] - 3 * fwd, paw[1] - 5 + 4 * i), tip, 4.2, 2.5, 235, 2.0)


def dragon(name, jaw, seed):
    rnd = random.Random(seed)
    p = Pen()
    # ---- smoke it trails
    for x, dy, r, tr in ((150, -42, 20, 0.3), (330, 62, 24, 2.6), (540, -66, 20, 0.2), (95, 36, 15, 2.2), (690, 74, 18, 3.0)):
        p.curl(x, spine(x) + dy, r, tr, 120)
    for i in range(11):
        x = rnd.uniform(20, 620)
        y = spine(x) + rnd.choice((-1, 1)) * rnd.uniform(46, 78)
        p.blade((x + 46, y + 3), (x - rnd.uniform(20, 60), y + rnd.uniform(-8, 8)), rnd.uniform(3, 6), rnd.uniform(-7, 7), rnd.randint(90, 160), 1.8, 0.1)
    # ---- the tail's tuft
    for a, ln, b in ((2.7, 60, 8), (3.25, 78, -8), (3.7, 56, -10), (2.3, 42, 8)):
        x0, y0 = 46, spine(46)
        p.blade((x0 + 12, y0), (x0 + ln * math.cos(a), y0 + ln * math.sin(a)), 8, b, 170)
    # ---- fins along the back, swept backwards
    for i in range(27):
        x = 70 + i * 27
        g = girth(x)
        h = 13 + 17 * (x / 800) + rnd.uniform(-4, 5)
        p.blade((x, spine(x) - g * 0.72), (x - 26 - rnd.uniform(0, 8), spine(x) - g - h), 7.5, 5, 205, 2.4)
    leg(p, 285, 1)
    # ---- the body
    xs = list(range(30, 806, 6))
    top, bot = [(x, spine(x) - girth(x)) for x in xs], [(x, spine(x) + girth(x)) for x in xs]
    p.shape(top + bot[::-1], 128, 4.2)
    # the belly: a lighter band with its plates
    belly = [(x, spine(x) + girth(x) * 0.36) for x in xs]
    p.f.polygon(p.s(belly + bot[::-1]), fill=215)
    p.stroke(belly, 1.8)
    for x in range(60, 806, 13):
        g = girth(x)
        p.stroke([(x, spine(x) + g * 0.36), (x - 5, spine(x) + g * 0.72), (x - 3, spine(x) + g)], 1.5)
    # the scales: rows of little arcs, light caught on some of them
    for row in range(4):
        for x in range(90 + (row % 2) * 8, 800, 16):
            g = girth(x)
            if g < 13:
                continue
            y = spine(x) + g * (-0.80 + 0.30 * row)
            r = min(8.5, g * 0.29)
            if rnd.random() < 0.30:
                p.f.ellipse([(x - r) * K, (y - r) * K, (x + r) * K, (y + r) * K], fill=rnd.randint(165, 225))
            p.stroke([(x + r * math.cos(t), y + r * math.sin(t)) for t in np.linspace(-1.35, 1.35, 9)], 1.5)
    # the light runs along its back
    p.f.line(p.s([(x, spine(x) - girth(x) * 0.78) for x in xs]), fill=236, width=int(4.5 * K), joint="curve")
    leg(p, 640, 1)
    # ---- the mane behind the skull
    cx, cy = 806, spine(800) - 4
    for i, (a, ln, b) in enumerate(((3.9, 92, 12), (3.62, 118, 10), (3.36, 128, 6), (3.1, 120, -4), (2.84, 108, -9), (2.58, 92, -12), (4.2, 66, 10), (2.32, 66, -10))):
        p.blade((cx + 18, cy + (i - 3.5) * 3), (cx + ln * math.cos(a), cy - ln * math.sin(a) * -1), 13, b, 150 + 14 * (i % 4), 3.0)
    # ---- the head, turned to the right; the lower jaw drops by 'jaw' degrees
    hx, hy = 822, 134
    rot = lambda pts, deg: [(hx + (x - hx) * math.cos(math.radians(deg)) - (y - hy) * math.sin(math.radians(deg)), hy + (x - hx) * math.sin(math.radians(deg)) + (y - hy) * math.cos(math.radians(deg))) for x, y in pts]
    low = jaw
    up = -jaw * 0.35
    mouth = rot([(hx + 4, hy + 6)], 0) + rot([(970, 134)], up) + rot([(952, 146)], low)
    p.shape(mouth, 70, 2.0)
    # tongue of light
    p.blade((hx + 30, hy + 12), rot([(948, 138)], low * 0.45)[0], 7, 5, 250, 2.0)
    lower = rot(curve([(806, 140), (850, 144), (900, 143), (944, 138), (966, 128), (968, 140), (950, 156), (900, 166), (850, 168), (812, 162)], 10), low)
    p.shape(lower, 165, 4.0)
    for x in (868, 886, 904, 922, 940):
        p.shape(rot([(x - 6, 146), (x + 1, 128 if x < 930 else 118), (x + 7, 145)], low), 255, 1.8)
    for k, x in enumerate((838, 866, 894)):     # beard
        root = rot([(x, 164)], low)[0]
        p.blade(root, (root[0] - 34 - 6 * k, root[1] + 30 - 4 * k), 7, -5, 185, 2.2)
    upper = rot(curve([(798, 150), (790, 118), (806, 96), (836, 88), (858, 92), (874, 104), (904, 106), (938, 100), (968, 92), (988, 98), (996, 116), (984, 132), (950, 138), (900, 141), (850, 144)], 10), up)
    p.shape(upper, 185, 4.2)
    for x, l in ((858, 12), (876, 14), (894, 13), (912, 15), (930, 14), (950, 24), (970, 20)):
        p.shape(rot([(x - 7, 139 - (x > 940) * 3), (x + 2, 139 + l), (x + 7, 138 - (x > 940) * 3)], up), 255, 1.8)
    # nostril, brow, eye, cheek
    p.stroke(rot(curve([(966, 106), (976, 102), (984, 108), (977, 113), (970, 110)], 6), up), 2.2)
    p.stroke(rot(curve([(884, 114), (914, 116), (946, 111)], 8), up), 1.8)
    p.stroke(rot(curve([(884, 124), (916, 126), (948, 121)], 8), up), 1.5)
    p.shape(rot(curve([(838, 112), (850, 102), (872, 106), (878, 114), (860, 120), (844, 119)], 8), up), 255, 3.2)
    p.l.ellipse([(rot([(862, 111)], up)[0][0] - 3.2) * K, (rot([(862, 111)], up)[0][1] - 5) * K, (rot([(862, 111)], up)[0][0] + 3.2) * K, (rot([(862, 111)], up)[0][1] + 5) * K], fill=255)
    p.blade(rot([(880, 106)], up)[0], rot([(806, 84)], up)[0], 8, -5, 225, 2.6)
    p.stroke(rot(curve([(812, 124), (826, 134), (846, 134)], 8), up), 2.0)
    # horns: long, swept back, a fork on the near one
    for (x0, y0), (x1, y1), w, b in (((842, 92), (716, 34), 10, 14), ((822, 96), (736, 66), 7, 10)):
        p.blade(rot([(x0, y0)], up)[0], rot([(x1, y1)], up)[0], w, b, 232, 3.2)
    p.blade((782, 66), (756, 30), 5, 5, 232, 2.4)
    # whiskers flying back
    for pts, w in (([(978, 116), (1000, 140), (974, 170), (900, 190), (820, 206), (744, 198)], 4.5), ([(972, 100), (986, 74), (940, 46), (880, 42), (820, 22)], 4.0)):
        q = curve(pts, 14)
        p.f.line(p.s(q), fill=240, width=int(w * K), joint="curve")
        p.m.line(p.s(q), fill=255, width=int(w * K), joint="curve")
        p.l.line(p.s([(x, y + w * 0.6) for x, y in q]), fill=255, width=int(1.4 * K), joint="curve")

    # ---- the colours: a blue light, cyan where it is strong, white-hot at its teeth and horns; indigo lines
    f, m, l = (np.asarray(i, dtype=float) / 255 for i in (p.fill, p.mask, p.line))
    yy, xx = np.mgrid[0:H * K, 0:W * K] / K
    grain = 0.5 + 0.25 * np.sin(xx * 0.21 + 3 * np.sin(yy * 0.07)) + 0.25 * np.sin(yy * 0.33 - xx * 0.05)
    q = np.clip(f + 0.10 * (grain - 0.5) + 0.10 * (xx / W - 0.5), 0, 1)
    stops = [(0.0, (16, 22, 150)), (0.35, (26, 62, 236)), (0.55, (34, 122, 255)), (0.75, (58, 196, 255)), (0.9, (150, 240, 255)), (1.0, (240, 255, 255))]
    rgb = np.stack([np.interp(q, [s[0] for s in stops], [s[1][c] for s in stops]) for c in range(3)], -1)
    rgb = rgb * (1 - l[..., None]) + np.array(INK) * l[..., None]
    solid = np.maximum(m * 0.94, l)
    glow = np.asarray(Image.fromarray((np.maximum(m, l) * 255).astype(np.uint8)).resize((W, H)).filter(ImageFilter.GaussianBlur(6)).resize((W * K, H * K)), dtype=float) / 255
    a = np.maximum(solid, glow * 0.55)
    blue = np.array((30, 92, 255))
    col = rgb * solid[..., None] + blue * (1 - solid[..., None])
    # nothing cut off at the border of the picture
    edge = np.clip(np.minimum(np.minimum(xx, W - xx), np.minimum(yy, H - yy)) / 7, 0, 1)
    a = a * edge
    im = np.concatenate([col * a[..., None], a[..., None] * 255], -1).reshape(H, K, W, K, 4).mean((1, 3))
    im[..., :3] /= np.maximum(im[..., 3:] / 255, 1e-3)
    im[im[..., 3] < 1, :3] = (30, 60, 220)
    im[..., :3] = lighter(im[..., :3])
    Image.fromarray(np.clip(im, 0, 255).astype(np.uint8), "RGBA").save(OUT + name)


def veil(name, n=256):
    """A petal of white light, its root at the bottom: streaks that run up it and fray out, a touch of blue at its rim."""
    rnd = np.random.RandomState(7)
    x, y = np.meshgrid((np.arange(n) + 0.5) / n * 2 - 1, 1 - (np.arange(n) + 0.5) / n)   # y: 0 root .. 1 tip
    half = 0.16 + 0.78 * np.sin(np.clip(y * 0.80, 0, 1) * math.pi) ** 0.8
    q = np.abs(x) / half
    body = np.clip((1 - q) / 0.55, 0, 1)
    cols = np.interp(np.linspace(0, 1, 512), np.linspace(0, 1, 46), rnd.uniform(0.35, 1, 46))
    ray = cols[np.clip(((x / half * 0.5 + 0.5) * 511).astype(int), 0, 511)]
    reach = np.interp(ray, (0.35, 1), (0.50, 0.98))
    a = body * np.clip((reach - y) / 0.35, 0, 1) * (0.45 + 0.55 * ray) * np.clip(y / 0.04, 0, 1)
    c = np.clip(a * 1.5, 0, 1)[..., None]
    rgb = np.array((120, 190, 255)) * (1 - c) + np.array((250, 253, 255)) * c
    rgb = lighter(rgb)
    Image.fromarray(np.concatenate([rgb, a[..., None] * 255], -1).astype(np.uint8), "RGBA").save(OUT + name)


if __name__ == "__main__":
    veil("sr_veil.png")
    dragon("sr_dragon.png", 26, 4)
    dragon("sr_dragon_b.png", 12, 9)
