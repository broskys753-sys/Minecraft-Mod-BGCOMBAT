"""Pictures of the first ability of Seiran's ultimate (client/fx/SrPunishFx.java, 0.74), drawn here from scratch. They hold no
colour: the shader core/sr_punish.fsh gives them their blues.
  sr_xray_head.png   R = the skull whole, G = the same broken (cracks, the jaw out of its joint), B = the flesh round it
  sr_xray_chest.png  R = the ribs whole, G = the same broken, B = the flesh
  sr_glyphs.png      one sign in each channel, as a distance to its edge (0.5 = the edge): R fang, G ice, B strike
Run from the project's root: python tools/sru1gen.py   (needs numpy and pillow)
"""
import math
import random
import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageChops

OUT = "src/main/resources/assets/bgblades/textures/entity/"
W, H, K = 1280, 720, 2


def curve(pts, closed=True, n=10):
    out = []
    p = [pts[-1]] + list(pts) + [pts[0], pts[1]] if closed else [pts[0]] + list(pts) + [pts[-1]]
    for i in range(1, len(p) - 2):
        a, b, c, d = p[i - 1], p[i], p[i + 1], p[i + 2]
        for k in range(n):
            t = k / n
            out.append(tuple(0.5 * (2 * b[j] + (c[j] - a[j]) * t + (2 * a[j] - 5 * b[j] + 4 * c[j] - d[j]) * t * t + (3 * b[j] - a[j] - 3 * c[j] + d[j]) * t ** 3) for j in (0, 1)))
    if not closed:
        out.append(tuple(pts[-1]))
    return out


class Sheet:
    """A drawing in grey; everything given in pixels of the finished picture, turned by 'rot' round 'c'."""

    def __init__(self, rot=0.0, c=(0, 0)):
        self.im = Image.new("L", (W * K, H * K), 0)
        self.d = ImageDraw.Draw(self.im)
        self.rot, self.c = math.radians(rot), c

    def q(self, pts):
        cs, sn = math.cos(self.rot), math.sin(self.rot)
        return [((self.c[0] + (x - self.c[0]) * cs - (y - self.c[1]) * sn) * K, (self.c[1] + (x - self.c[0]) * sn + (y - self.c[1]) * cs) * K) for x, y in pts]

    def fill(self, pts, v, line=0, smooth=True, edge=3.0):
        p = self.q(curve(pts) if smooth else pts)
        self.d.polygon(p, fill=v)
        if edge:
            self.d.line(p + p[:2], fill=line, width=int(edge * K), joint="curve")

    def line(self, pts, v=0, w=2.0, smooth=True):
        self.d.line(self.q(curve(pts, False) if smooth else pts), fill=v, width=max(1, int(w * K)), joint="curve")

    def taper(self, pts, w, v=0):
        """A stroke of the pen that thins out to its end."""
        p = self.q(curve(pts, False, 14))
        for i in range(len(p) - 1):
            r = w * K * 0.5 * (1 - i / len(p)) + 0.4
            x, y = p[i]
            self.d.line([p[i], p[i + 1]], fill=v, width=max(1, int(2 * r)))

    def shade(self, pts, by, blur):
        """Darkens (by < 1) what lies under a soft shape."""
        m = Image.new("L", self.im.size, 0)
        ImageDraw.Draw(m).polygon(self.q(curve(pts)), fill=255)
        m = m.filter(ImageFilter.GaussianBlur(blur * K))
        a, b = np.asarray(self.im, np.float32), np.asarray(m, np.float32) / 255
        self.im = Image.fromarray(np.clip(a * (1 - b * (1 - by)), 0, 255).astype(np.uint8))
        self.d = ImageDraw.Draw(self.im)

    def done(self):
        return self.im.resize((W, H), Image.LANCZOS)


def crack(s, r, a, b, w=2.6, wild=0.22, branch=2):
    """A jagged split from a to b, with smaller ones off it."""
    n = 7
    pts = [a]
    dx, dy = b[0] - a[0], b[1] - a[1]
    for i in range(1, n):
        t, o = i / n, r.uniform(-wild, wild) * math.hypot(dx, dy) * 0.5
        pts.append((a[0] + dx * t - dy / math.hypot(dx, dy) * o, a[1] + dy * t + dx / math.hypot(dx, dy) * o))
    pts.append(b)
    for i in range(n):
        s.line([pts[i], pts[i + 1]], 0, w * (1 - 0.7 * i / n), False)
    if branch:
        for i in (2, 4, 5)[:branch + 1]:
            g = math.atan2(dy, dx) + r.choice((-1, 1)) * r.uniform(0.6, 1.2)
            l = math.hypot(dx, dy) * r.uniform(0.25, 0.5)
            crack(s, r, pts[i], (pts[i][0] + math.cos(g) * l, pts[i][1] + math.sin(g) * l), w * 0.65, wild, 0)


def skull(broken):
    r = random.Random(8)
    s = Sheet(7, (600, 320))
    jaw = (26, 34) if broken else (0, 0)
    J = lambda pts: [(x - jaw[0] * 0.2, y + jaw[1] * (0.45 + 0.55 * (640 - x) / 260)) for x, y in pts] if broken else pts
    # ---- the hollow behind teeth and cheekbone
    s.fill([(448, 372), (560, 360), (668, 388), (700, 440), (640, 500), (480, 500), (432, 440)], 16, edge=0)
    # ---- the lower jaw, its branch up behind the cheekbone
    s.fill(J([(420, 478), (412, 520), (420, 556), (470, 574), (540, 572), (602, 552), (650, 512), (688, 452), (700, 396), (672, 372), (648, 392), (634, 440), (596, 474), (540, 486), (470, 484)]), 205)
    s.shade(J([(560, 520), (640, 470), (690, 400), (710, 440), (660, 530), (590, 566), (520, 580)]), 0.55, 8)
    # ---- the vault
    s.fill([(446, 216), (452, 150), (492, 92), (560, 58), (646, 52), (728, 74), (790, 126), (820, 200), (816, 280), (786, 346), (736, 386), (690, 392), (650, 372), (610, 352), (520, 340), (462, 300)], 226)
    s.shade([(700, 110), (790, 150), (830, 240), (800, 340), (730, 400), (670, 390), (740, 300), (750, 200)], 0.62, 26)
    s.shade([(610, 190), (660, 230), (664, 330), (620, 350), (600, 280)], 0.74, 14)
    # ---- the face: brow, nose, the upper jaw
    s.fill([(452, 206), (520, 190), (588, 200), (630, 236), (640, 290), (632, 336), (590, 372), (560, 398), (470, 400), (420, 396), (418, 360), (410, 338), (426, 300), (440, 250)], 238)
    # cheekbone, running back to the ear
    s.fill([(566, 318), (612, 296), (652, 300), (716, 322), (724, 344), (660, 346), (626, 372), (586, 384), (556, 356)], 232)
    s.shade([(580, 360), (640, 350), (720, 344), (700, 372), (620, 392)], 0.5, 6)
    # the socket
    s.fill([(500, 236), (540, 222), (586, 232), (606, 264), (598, 304), (560, 322), (516, 312), (496, 280)], 8, edge=2)
    s.line([(492, 226), (540, 208), (596, 216), (622, 250)], 40, 3)
    s.line([(508, 312), (552, 334), (600, 318)], 90, 2.4)
    # the far socket, only its edge, and the nose
    s.fill([(446, 236), (462, 230), (466, 258), (450, 272)], 12, edge=0)
    s.fill([(440, 296), (462, 286), (476, 318), (478, 346), (452, 352), (430, 344)], 10, edge=0)
    s.line([(484, 288), (492, 326), (486, 356)], 120, 2.2)
    # ---- the teeth
    for row in (0, 1):
        n = 8
        for i in range(n):
            x0, x1 = 420 + i * 22 * (1 - 0.018 * i), 420 + (i + 1) * 22 * (1 - 0.018 * (i + 1))
            top, bot = (396 + 0.5 * i, 430 - 0.9 * i) if row == 0 else (446 - 0.5 * i, 480 - 1.2 * i)
            if broken and (row, i) in ((0, 5), (1, 4), (1, 6)):
                continue
            p = [(x0 + 1.5, top + 2), (x1 - 1.5, top + 2), (x1 - 2.5, bot - 5), ((x0 + x1) / 2, bot), (x0 + 2.5, bot - 5)] if row == 0 else [(x0 + 2.5, top + 5), ((x0 + x1) / 2, top), (x1 - 2.5, top + 5), (x1 - 1.5, bot - 2), (x0 + 1.5, bot - 2)]
            s.fill(J(p) if row else p, 244 - 6 * i, smooth=False, edge=2.2)
    for i in range(9):
        x = 424 + i * 20
        s.taper([(x, 396), (x + r.uniform(-3, 3), 380), (x + r.uniform(-5, 5), 364 + r.uniform(0, 10))], 4.0, 20)
        s.taper(J([(x, 484), (x + r.uniform(-3, 3), 500), (x + r.uniform(-5, 5), 516 - r.uniform(0, 8))]), 4.0, 20)
    # ---- the pen: hatching where it turns away from the light
    for i in range(22):
        x = 694 + i * 5
        s.taper([(x, 384 - 1.6 * i), (x + 12, 350 - 2 * i), (x + 18, 314 - 2.4 * i + r.uniform(-10, 10))], 2.6, 30)
    for i in range(14):
        s.taper([(612 + i * 3.4, 356 - i), (616 + i * 4, 334 - i), (618 + i * 4.4, 316 - i + r.uniform(-8, 8))], 2.4, 30)
    for i in range(12):
        s.taper(J([(520 + i * 11, 566 - 1.8 * i), (526 + i * 11, 550 - 2 * i), (530 + i * 11, 530 - 2.4 * i + r.uniform(-8, 8))]), 2.4, 30)
    for i in range(9):
        s.taper([(462 + i * 6, 212 - 2 * i), (466 + i * 6, 196 - 2 * i), (474 + i * 6, 178 - 2 * i + r.uniform(-6, 6))], 2.2, 60)
    # the seams of the vault
    s.line([(640, 58), (634, 92), (648, 126), (636, 160), (652, 196), (640, 232)], 110, 1.8)
    for i in range(16):
        x, y = r.uniform(500, 780), r.uniform(80, 200)
        s.line([(x, y), (x + r.uniform(3, 9), y + r.uniform(-5, 5))], 90, 1.4)
    if broken:
        # from where the foot landed
        o = (664, 360)
        for to, w in (((706, 214), 4.2), ((800, 290), 4.2), ((612, 196), 3.6), ((760, 378), 3.6), ((560, 120), 3.0), ((742, 110), 3.0), ((590, 372), 3.4), ((812, 180), 2.6)):
            crack(s, r, o if w > 3.2 else (o[0] + (to[0] - o[0]) * 0.45, o[1] + (to[1] - o[1]) * 0.45), to, w)
        s.fill([(628, 330), (668, 322), (704, 338), (722, 372), (698, 400), (664, 404), (640, 420), (622, 388), (612, 356)], 6, smooth=False, edge=0)
        for i in range(46):
            g, l = r.uniform(0, 6.28), 14 + 76 * r.random() ** 1.5
            x, y, q = o[0] - 16 + math.cos(g) * l, o[1] + 30 + math.sin(g) * l * 0.9, r.uniform(2, 8.5)
            s.fill([(x + q * math.cos(u) * r.uniform(0.6, 1.1), y + q * math.sin(u) * r.uniform(0.6, 1.1)) for u in (0.2, 1.5, 2.9, 4.2, 5.3)], r.randint(190, 255), smooth=False, edge=1.4)
        crack(s, r, (470, 500 + 30), (540, 590), 2.6)
        crack(s, r, (600, 512), (560, 590), 2.6)
    return s


def head_flesh():
    """The block of the head round it, the neck and shoulder, the leg that comes in from the right with its bones."""
    r = random.Random(3)
    s = Sheet()
    soft = lambda pts, v, blur, smooth=True: lay(s, pts, v, blur, smooth)
    soft([(470, 590), (340, 560), (150, 560), (-20, 700), (-20, 760), (640, 760), (620, 640)], 46, 5)
    soft([(820, 300), (1010, 250), (1330, 590), (1330, 800), (990, 800), (560, 590), (640, 500)], 54, 4, False)
    # shin and calf bone, the ankle and the foot at the jaw
    leg = Sheet(40, (760, 450))
    leg.fill([(742, 436), (800, 420), (880, 432), (1010, 440), (1180, 428), (1400, 420), (1400, 470), (1180, 468), (1010, 480), (880, 492), (800, 500), (752, 486)], 128, 60)
    leg.fill([(800, 396), (850, 388), (960, 404), (1120, 398), (1400, 384), (1400, 404), (1120, 416), (960, 424), (850, 418)], 112, 60)
    leg.fill([(668, 420), (716, 404), (758, 420), (764, 470), (736, 510), (688, 508), (662, 468)], 120, 60)
    b = leg.im.filter(ImageFilter.GaussianBlur(1.2 * K))
    s.im = ImageChops.lighter(s.im, b)
    h = Sheet(7, (600, 320))
    p = [(452, 12), (640, 4), (826, 12), (866, 34), (884, 80), (890, 300), (880, 520), (858, 578), (812, 600), (630, 610), (446, 600), (398, 574), (380, 520), (374, 300), (384, 80), (406, 34)]
    h.fill(p, 88, 150, edge=5)
    f = h.im.filter(ImageFilter.GaussianBlur(3 * K))
    s.im = ImageChops.lighter(s.im, f)
    return s


def lay(s, pts, v, blur, smooth=True):
    m = Image.new("L", s.im.size, 0)
    ImageDraw.Draw(m).polygon(s.q(curve(pts) if smooth else pts), fill=v)
    s.im = ImageChops.lighter(s.im, m.filter(ImageFilter.GaussianBlur(blur * K)))
    s.d = ImageDraw.Draw(s.im)


def ribs(broken):
    r = random.Random(21)
    s = Sheet(-3, (200, 360))
    # ---- the spine, from the side
    for i in range(13):
        y = -20 + i * 62
        x = 90 + 34 * math.sin(i * 0.42 - 0.6)
        s.fill([(x - 4, y), (x - 74, y + 4), (x - 92, y + 26), (x - 58, y + 34), (x - 10, y + 30)], 176, edge=2.6)
        s.fill([(x - 10, y - 2), (x + 34, y - 6), (x + 58, y + 2), (x + 54, y + 24), (x + 60, y + 44), (x + 30, y + 48), (x - 8, y + 44), (x - 2, y + 22)], 214, edge=3.2)
        for k in range(5):
            s.taper([(x + 4 + k * 9, y + 44), (x + 6 + k * 9, y + 30), (x + 8 + k * 9, y + 16 + r.uniform(0, 8))], 2.4, 26)
    # ---- the far ribs, dark, then the near ones
    for far in (True, False):
        for i in range(9):
            y = 14 + i * 56 + (22 if far else 0)
            x0 = 120 + 34 * math.sin((y + 20) / 62 * 0.42 - 0.6)
            reach = (318 + 34 * math.sin(i * 0.36 + 0.5)) * (0.93 if far else 1.0) - (14 * max(0, i - 6))
            drop = 34 + 5 * i
            sh = 0.0
            if broken and not far and 2 <= i <= 7:
                sh = r.uniform(0.62, 0.8)
            n = 26
            up, lo = [], []
            for k in range(n + 1):
                t = k / n
                x = x0 + (reach - x0 + 60) * math.sin(t * math.pi * 0.5) ** 0.92
                yy = y - 20 * math.sin(t * math.pi) + drop * t ** 1.6
                if sh and t > sh:
                    # snapped and pushed in
                    x -= 52 * (t - sh) / (1 - sh) + 6
                    yy += (16 if i % 2 else -14) * (t - sh) / (1 - sh)
                w = (13 if far else 17) * (0.62 + 0.38 * math.sin(math.pi * min(1, t * 1.1)))
                up.append((x, yy - w))
                lo.append((x - 3, yy + w))
            v = 96 if far else 236
            if sh:
                c = int(sh * n)
                s.fill(up[:c] + [((up[c][0] + lo[c][0]) / 2 + 14, (up[c][1] + lo[c][1]) / 2 + r.uniform(-8, 8))] + lo[:c][::-1], v, smooth=False, edge=3)
                s.fill([((up[c + 1][0] + lo[c + 1][0]) / 2 - 12, (up[c + 1][1] + lo[c + 1][1]) / 2 + r.uniform(-8, 8))] + up[c + 2:] + lo[c + 2:][::-1], v - 20, smooth=False, edge=3)
            else:
                s.fill(up + lo[::-1], v, smooth=False, edge=3)
            if not far:
                for k in range(3, n - 1):
                    if sh and abs(k - int(sh * n)) < 3:
                        continue
                    if r.random() < 0.75:
                        s.taper([lo[k], ((up[k][0] + lo[k][0]) / 2 + 3, (up[k][1] + lo[k][1]) / 2 + r.uniform(-6, 8))], 3.0, 24)
    # the breastbone side
    s.fill([(372, 20), (392, 40), (404, 200), (400, 380), (380, 470), (366, 380), (372, 200)], 190, edge=3)
    if broken:
        for a, b, w in (((392, 330), (150, 210), 3.4), ((392, 330), (170, 420), 3.4), ((392, 330), (250, 90), 3.0), ((392, 340), (260, 540), 3.0), ((300, 280), (280, 60), 2.4), ((280, 360), (110, 330), 2.6)):
            crack(s, r, a, b, w, 0.3, 2)
        s.fill([(352, 280), (410, 250), (424, 330), (410, 404), (356, 388), (338, 336)], 8, smooth=False, edge=0)
        for i in range(40):
            g, l = r.uniform(1.6, 4.7), 10 + 110 * r.random() ** 1.6
            x, y, q = 384 + math.cos(g) * l, 332 + math.sin(g) * l, r.uniform(2, 8)
            s.fill([(x + q * math.cos(u) * r.uniform(0.6, 1.1), y + q * math.sin(u) * r.uniform(0.6, 1.1)) for u in (0.2, 1.5, 2.9, 4.2, 5.3)], r.randint(190, 255), smooth=False, edge=1.4)
    return s


def chest_flesh():
    s = Sheet()
    lay(s, [(380, -40), (446, 40), (452, 760), (330, 760), (420, 400)], 92, 8, False)
    lay(s, [(-40, -40), (440, -40), (440, 760), (-40, 760)], 34, 4, False)
    # the two arms that push: a block each, the bones of them faint
    for y0, y1 in ((46, 330), (336, 640)):
        lay(s, [(452, y0), (1400, y0 - 6), (1400, y1 - 6), (452, y1)], 40, 3, False)
        m = (y0 + y1) / 2
        lay(s, [(520, m - 34), (600, m - 54), (1400, m - 60), (1400, m - 12), (600, m - 10)], 74, 4)
        lay(s, [(520, m + 34), (600, m + 10), (1400, m + 14), (1400, m + 56), (600, m + 52)], 68, 4)
        for i in range(4):
            lay(s, [(440, m - 66 + 36 * i), (530, m - 62 + 33 * i), (530, m - 42 + 33 * i), (440, m - 42 + 36 * i)], 84, 3)
    return s


def brush(d, pts, w0, w1, size, r):
    """A stroke of the brush: pressed at both ends, ragged along its length."""
    p = curve(pts, False, 40)
    n = len(p)
    for i, (x, y) in enumerate(p):
        t = i / (n - 1)
        w = (w0 + (w1 - w0) * t) * (1 + 0.28 * math.exp(-(t / 0.12) ** 2) + 0.22 * math.exp(-((1 - t) / 0.1) ** 2)) * (1 + 0.05 * math.sin(i * 0.9) * r)
        d.ellipse([x * size - w * size, y * size - w * 0.82 * size, x * size + w * size, y * size + w * 0.82 * size], fill=255)


def edt(m):
    """Distance of every true pixel from the nearest false one (the lower envelope of parabolas, done by brute force)."""
    n = m.shape[0]
    i = np.arange(n)
    far = 1e4
    g = np.where(m, far, 0.0)
    # along the columns, then across the rows
    for k in range(1, n):
        g[k] = np.minimum(g[k], g[k - 1] + 1)
    for k in range(n - 2, -1, -1):
        g[k] = np.minimum(g[k], g[k + 1] + 1)
    q = (i[:, None] - i[None, :]) ** 2
    return np.sqrt(np.stack([np.min(q + row[None, :] ** 2, axis=1) for row in g]))


def glyphs():
    n = 512
    signs = [
        # fang
        [([(0.24, 0.20), (0.50, 0.18), (0.74, 0.16)], 0.040, 0.050), ([(0.34, 0.20), (0.30, 0.34), (0.25, 0.44)], 0.044, 0.034), ([(0.18, 0.46), (0.50, 0.44), (0.86, 0.41)], 0.042, 0.052),
         ([(0.60, 0.18), (0.62, 0.45), (0.61, 0.72), (0.58, 0.88), (0.46, 0.80)], 0.050, 0.020), ([(0.58, 0.46), (0.42, 0.66), (0.16, 0.84)], 0.046, 0.016)],
        # ice
        [([(0.50, 0.10), (0.51, 0.40), (0.50, 0.78), (0.47, 0.90), (0.36, 0.82)], 0.052, 0.020), ([(0.28, 0.16), (0.38, 0.26)], 0.044, 0.030), ([(0.16, 0.40), (0.38, 0.37), (0.32, 0.56), (0.12, 0.76)], 0.040, 0.016),
         ([(0.82, 0.24), (0.70, 0.36), (0.56, 0.44)], 0.048, 0.022), ([(0.55, 0.44), (0.68, 0.62), (0.90, 0.80)], 0.030, 0.058)],
        # strike
        [([(0.28, 0.24), (0.52, 0.20), (0.74, 0.19)], 0.040, 0.050), ([(0.14, 0.46), (0.50, 0.42), (0.88, 0.40)], 0.044, 0.056), ([(0.50, 0.07), (0.51, 0.40), (0.50, 0.84)], 0.054, 0.048),
         ([(0.22, 0.60), (0.22, 0.76), (0.20, 0.88)], 0.046, 0.044), ([(0.20, 0.87), (0.50, 0.87), (0.80, 0.83)], 0.044, 0.046), ([(0.80, 0.56), (0.80, 0.72), (0.78, 0.86)], 0.052, 0.042)],
    ]
    ch = []
    for strokes in signs:
        im = Image.new("L", (n, n), 0)
        d = ImageDraw.Draw(im)
        for pts, a, b in strokes:
            brush(d, [(0.5 + (x - 0.5) * 0.78, 0.5 + (y - 0.5) * 0.78) for x, y in pts], a * 0.94, b * 0.94, n, 1)
        m = np.asarray(im) > 127
        f = (edt(m) - edt(~m)) / (n * 0.10)          # 1 = a tenth of the picture
        ch.append(Image.fromarray((np.clip(0.5 + 0.5 * f, 0, 1) * 255).astype(np.uint8)).resize((512, 512), Image.LANCZOS))
    Image.merge("RGB", ch).save(OUT + "sr_glyphs.png")


if __name__ == "__main__":
    Image.merge("RGB", (skull(False).done(), skull(True).done(), head_flesh().done())).save(OUT + "sr_xray_head.png")
    Image.merge("RGB", (ribs(False).done(), ribs(True).done(), chest_flesh().done())).save(OUT + "sr_xray_chest.png")
    glyphs()
