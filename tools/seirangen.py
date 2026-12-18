"""Textures for Seiran (the bare-handed fighter with the blue strikes), all made here (original).
Additive ones are premultiplied grey (the colour comes from the vertices): sr_burst, sr_ring, sr_orb, sr_spark, sr_band.
Alpha-blended ones are white with alpha: sr_brush (the white ink crescents), sr_smoke (the dark puff ring).
Run: python3 tools/seirangen.py
"""
import math
import random
from PIL import Image, ImageFilter

OUT = "src/main/resources/assets/bgblades/textures/entity/"


def clamp(v):
    return max(0, min(255, int(v)))


def save_add(a, w, h, name, blur=0.0):
    """a: function (x, y in -1..1) -> 0..1 brightness; saved premultiplied grey (additive)."""
    im = Image.new("RGBA", (w, h))
    px = im.load()
    for j in range(h):
        for i in range(w):
            v = max(0.0, min(1.0, a((i + 0.5) / w * 2 - 1, (j + 0.5) / h * 2 - 1)))
            c = clamp(255 * v)
            px[i, j] = (c, c, c, c)
    if blur:
        im = im.filter(ImageFilter.GaussianBlur(blur))
    im.save(OUT + name)


def burst():
    """A star burst: a white-hot core and ragged spikes all round (the hit of a strike)."""
    rnd = random.Random(3)
    spikes = [(rnd.uniform(0, 2 * math.pi), rnd.uniform(0.55, 1.0), rnd.uniform(0.04, 0.12)) for _ in range(34)]

    def f(x, y):
        r = math.hypot(x, y)
        th = math.atan2(y, x)
        core = math.exp(-(r / 0.28) ** 2)
        body = math.exp(-(r / 0.55) ** 2) * 0.7
        sp = 0.0
        for a0, ln, wd in spikes:
            d = math.atan2(math.sin(th - a0), math.cos(th - a0))
            if r < ln:
                sp = max(sp, math.exp(-(d / (wd * (1 - r / ln) + 0.01)) ** 2) * (1 - r / ln) ** 0.6)
        return core + body + 0.9 * sp
    save_add(f, 128, 128, "sr_burst.png", 0.6)


def ring():
    """Rings inside rings (the shockwave of a punch): three thin bright circles, broken arcs between them, a glow."""
    rnd = random.Random(5)
    gaps = [(rnd.uniform(0, 2 * math.pi), rnd.uniform(0.2, 0.6)) for _ in range(6)]

    def f(x, y):
        r = math.hypot(x, y)
        th = math.atan2(y, x)
        v = 0.0
        for rr, w, k in ((0.92, 0.035, 1.0), (0.77, 0.022, 0.8), (0.55, 0.026, 0.85), (0.38, 0.018, 0.6)):
            v += k * math.exp(-((r - rr) / w) ** 2)
        # broken arcs (dashes) between the circles
        dash = 0.0
        for a0, ln in gaps:
            d = (th - a0) % (2 * math.pi)
            if d < ln:
                dash = 0.75
        v += dash * math.exp(-((r - 0.67) / 0.03) ** 2)
        v += 0.25 * math.exp(-((r - 0.85) / 0.12) ** 2)
        return v if r < 1 else 0
    save_add(f, 256, 256, "sr_ring.png", 0.5)


def orb():
    """A ball of blue light with a bright rim and a swirl inside (each blow of the flurry)."""
    def f(x, y):
        r = math.hypot(x, y)
        th = math.atan2(y, x)
        fill = 0.45 * math.exp(-(r / 0.6) ** 2)
        rim = math.exp(-((r - 0.62) / 0.05) ** 2)
        swirl = math.exp(-((r - (0.25 + 0.25 * ((th % (2 * math.pi)) / (2 * math.pi)))) / 0.03) ** 2) * 0.8
        halo = 0.35 * math.exp(-((r - 0.78) / 0.1) ** 2)
        return (fill + rim + swirl + halo) if r < 1 else 0
    save_add(f, 128, 128, "sr_orb.png", 0.5)


def spark():
    """A four-pointed glint."""
    def f(x, y):
        r = math.hypot(x, y)
        return math.exp(-(r / 0.15) ** 2) + 0.8 * math.exp(-(abs(x) / 0.05) ** 2) * (1 - abs(y)) ** 2 + \
            0.8 * math.exp(-(abs(y) / 0.05) ** 2) * (1 - abs(x)) ** 2
    save_add(f, 32, 32, "sr_spark.png")


def band():
    """A soft band across (the ribbon of a limb's trail): bright in the middle across, streaks along."""
    rnd = random.Random(9)
    st = [(rnd.uniform(-0.8, 0.8), rnd.uniform(0.02, 0.06), rnd.uniform(0.3, 0.8)) for _ in range(12)]

    def f(x, y):
        v = math.exp(-(y / 0.45) ** 2) * 0.7
        for c, w, k in st:
            v += k * 0.4 * math.exp(-((y - c) / w) ** 2)
        return v * (1 - abs(y) ** 6)
    save_add(f, 64, 32, "sr_band.png")


def brush():
    """A stroke of white ink (u along, v across): ragged edges, dry streaks, the head thick and the tail thin."""
    W, H = 256, 32
    rnd = random.Random(11)
    st = [(rnd.uniform(0.1, 0.9), rnd.uniform(0.01, 0.04), rnd.uniform(0.2, 0.7)) for _ in range(18)]
    im = Image.new("RGBA", (W, H))
    px = im.load()
    for j in range(H):
        v = (j + 0.5) / H
        for i in range(W):
            u = (i + 0.5) / W
            thick = 0.18 + 0.32 * math.sin(math.pi * min(1.0, u * 1.2)) ** 0.7
            edge = thick * (1 + 0.15 * math.sin(u * 47 + math.sin(u * 13) * 3))
            d = abs(v - 0.5)
            a = 1.0 if d < edge * 0.75 else max(0.0, 1 - (d - edge * 0.75) / (edge * 0.35 + 1e-3))
            for c, w, k in st:  # dry streaks: thin lines with less ink
                if abs(v - c) < w and math.sin(u * 30 + c * 50) > 0.3:
                    a *= 1 - k * 0.6
            a *= min(1.0, u / 0.04) * min(1.0, (1 - u) / 0.25)
            px[i, j] = (255, 255, 255, clamp(255 * a))
    im = im.filter(ImageFilter.GaussianBlur(0.4))
    im.save(OUT + "sr_brush.png")


def smoke():
    """A ragged ring of smoke (alpha): dark wisps round a hole (the air torn open by the last punch)."""
    rnd = random.Random(13)
    W = 128
    blobs = [(rnd.uniform(0, 2 * math.pi), rnd.uniform(0.55, 0.85), rnd.uniform(0.08, 0.2)) for _ in range(60)]
    im = Image.new("RGBA", (W, W))
    px = im.load()
    for j in range(W):
        for i in range(W):
            x, y = (i + 0.5) / W * 2 - 1, (j + 0.5) / W * 2 - 1
            a = 0.0
            for th, r, s in blobs:
                bx, by = r * math.cos(th), r * math.sin(th)
                a += 0.35 * math.exp(-(((x - bx) ** 2 + (y - by) ** 2) / (s * s)))
            a = min(1.0, a) * (1 if math.hypot(x, y) < 1 else 0)
            px[i, j] = (255, 255, 255, clamp(255 * a))
    im = im.filter(ImageFilter.GaussianBlur(1.0))
    im.save(OUT + "sr_smoke.png")


def wave():
    """0.57: the M1 energy wave (the user's image): a bright outer ring with a white rim, a second ring inside, and
    watery swirls of light streaming round between them; the middle open."""
    rnd = random.Random(57)
    swirls = [(rnd.uniform(0, 2 * math.pi), rnd.uniform(0.3, 0.88), rnd.uniform(0.5, 1.6), rnd.uniform(0.02, 0.06), rnd.uniform(0.5, 1.0))
              for _ in range(70)]

    def f(x, y):
        r = math.hypot(x, y)
        th = math.atan2(y, x)
        v = 0.0
        v += math.exp(-((r - 0.9) / 0.035) ** 2) * 1.0          # the outer rim
        v += math.exp(-((r - 0.86) / 0.09) ** 2) * 0.45         # its glow
        v += math.exp(-((r - 0.62) / 0.03) ** 2) * 0.75         # the inner ring
        v += math.exp(-((r - 0.6) / 0.08) ** 2) * 0.3
        v += math.exp(-((r - 0.4) / 0.02) ** 2) * 0.35          # a thin one
        for a0, rr, span, w, k in swirls:                        # swirling strokes: arcs that spiral in a little
            d = (th - a0) % (2 * math.pi)
            if d > span:
                continue
            u = d / span
            rc = rr - 0.08 * u
            v += math.exp(-((r - rc) / w) ** 2) * k * math.sin(math.pi * u) ** 0.7 * 0.55
        if r > 0.97:
            v *= max(0.0, 1 - (r - 0.97) / 0.03)
        v *= min(1.0, max(0.0, (r - 0.25) / 0.1))
        return v
    save_add(f, 256, 256, "sr_wave.png", 0.6)


def distort():
    """0.57: the refraction map of the wave: RG = how far the picture behind is pushed (0.5 = not at all), A = how
    strongly: strongest in the expanding band, a softer wobble inside it."""
    rnd = random.Random(58)
    waves = [(rnd.uniform(0, 2 * math.pi), rnd.randint(5, 11), rnd.uniform(0.2, 0.5)) for _ in range(4)]
    im = Image.new("RGBA", (128, 128))
    px = im.load()
    for j in range(128):
        for i in range(128):
            x, y = (i + 0.5) / 64 - 1, (j + 0.5) / 64 - 1
            r = math.hypot(x, y)
            th = math.atan2(y, x)
            band = math.exp(-((r - 0.8) / 0.16) ** 2) + 0.35 * math.exp(-((r - 0.45) / 0.25) ** 2)
            wob = sum(a * math.sin(k * th + p + 9 * r) for p, k, a in waves)
            dx = math.cos(th) * (0.8 + 0.4 * wob) - math.sin(th) * 0.4 * wob
            dy = math.sin(th) * (0.8 + 0.4 * wob) + math.cos(th) * 0.4 * wob
            a = band * (1 if r < 1 else 0)
            px[i, j] = (clamp(128 + 127 * max(-1, min(1, dx))), clamp(128 + 127 * max(-1, min(1, dy))), 128, clamp(255 * min(1, a)))
    im.save(OUT + "sr_distort.png")


def fistface():
    """0.59: a face of an energy fist (drawn as a cube): solid glowing blue, a bright rim, three knuckle grooves."""
    im = Image.new("RGBA", (32, 32))
    px = im.load()
    for j in range(32):
        for i in range(32):
            e = min(i, j, 31 - i, 31 - j)
            rim = 1.0 if e < 2 else (0.6 if e < 4 else 0.0)
            groove = 1.0 if (j > 6 and j < 26 and i in (10, 11, 20, 21)) else 0.0
            c = 0.45 + 0.25 * (1 - abs(i - 15.5) / 16) * (1 - abs(j - 15.5) / 16)
            r = 0.15 + 0.6 * rim + 0.1 * c
            g = 0.55 + 0.4 * rim + 0.2 * c - 0.25 * groove
            b = 1.0 - 0.2 * groove
            a = 0.8 + 0.2 * rim - 0.2 * groove
            px[i, j] = (clamp(255 * r), clamp(255 * min(1, g)), clamp(255 * b), clamp(255 * a))
    im.save(OUT + "sr_fistface.png")


def solid():
    """0.60: a plain white texture (the comets are coloured by their vertices)."""
    Image.new("RGBA", (16, 16), (255, 255, 255, 255)).save(OUT + "sr_solid.png")


GRAD_C = [(0.0, (25, 8, 70)), (0.18, (45, 20, 150)), (0.4, (35, 70, 235)), (0.65, (40, 150, 255)), (0.86, (110, 220, 255)), (1.0, (225, 250, 255))]


def _grad_c(f):
    f = max(0.0, min(1.0, f))
    for (a, ca), (b, cb) in zip(GRAD_C, GRAD_C[1:]):
        if f <= b:
            t = (f - a) / (b - a)
            return tuple(ca[i] + (cb[i] - ca[i]) * t for i in range(3))
    return GRAD_C[-1][1]


def comet():
    """0.60: the comet of the barrage (the user's images): the trail strip (U along it, tiling; V across: dark navy
    edges, blue, cyan, a white middle; brush streaks along it; ragged torn edges) and the ball at its head."""
    rnd = random.Random(60)
    W_, H_ = 128, 64
    im = Image.new("RGBA", (W_, H_))
    px = im.load()
    edge = [0.06 + 0.12 * rnd.random() ** 2 for _ in range(W_)]
    for i in range(1, W_):
        edge[i] = edge[i] * 0.5 + edge[i - 1] * 0.5
    streaks = [(rnd.uniform(0, 1), rnd.uniform(0.01, 0.035), rnd.uniform(-0.3, 0.35), rnd.uniform(0, 6.28), rnd.randint(1, 3)) for _ in range(26)]
    for j in range(H_):
        v = (j + 0.5) / H_
        f = 1 - abs(2 * v - 1)
        for i in range(W_):
            u = i / W_
            m = 1.0
            for (c, w, amp, ph, fr) in streaks:
                cc = c + 0.03 * math.sin(2 * math.pi * fr * u + ph)
                m += amp * math.exp(-((v - cc) / w) ** 2) * (0.6 + 0.4 * math.sin(2 * math.pi * fr * u + ph * 2))
            if f > 0.7:
                m = max(m, 0.95)
            col = _grad_c(f)
            e = edge[i] if v < 0.5 else edge[(i + 40) % W_]
            d = min(v, 1 - v)
            a = 1.0 if d > e else max(0.0, d / e) ** 1.5
            px[i, j] = (clamp(col[0] * m), clamp(col[1] * m), clamp(col[2] * m), clamp(255 * a))
    im.save(OUT + "sr_comet.png")
    S_ = 64
    im = Image.new("RGBA", (S_, S_))
    px = im.load()
    rag = [0.86 + 0.12 * rnd.random() for _ in range(48)]
    for j in range(S_):
        for i in range(S_):
            x, y = (i + 0.5) / S_ * 2 - 1, (j + 0.5) / S_ * 2 - 1
            r = math.hypot(x, y)
            th = (math.atan2(y, x) / (2 * math.pi) + 0.5) * 48
            k = int(th) % 48
            rr = rag[k] + (rag[(k + 1) % 48] - rag[k]) * (th - int(th))
            col = _grad_c(min(1, 1.15 - r * 1.1))
            a = 1.0 if r < rr - 0.06 else max(0.0, (rr - r) / 0.06)
            px[i, j] = (clamp(col[0]), clamp(col[1]), clamp(col[2]), clamp(255 * a))
    im.save(OUT + "sr_comet_head.png")


if __name__ == "__main__":
    burst()
    ring()
    orb()
    spark()
    band()
    brush()
    smoke()
    wave()
    distort()
    fistface()
    comet()
    solid()
