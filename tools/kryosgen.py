"""Textures for Kryos (the ice character), all made here (original):
- kryos.png (64x64 atlas): columns 0-16 leather wrap (dark, wound strips), 16-32 worn steel, 32-48 chain iron
  (dark grey, rubbed brighter), 48-64 frost (white-blue).
- kryos_ice.png (64x128): clear blue ice, see-through, with white cracks and frosted streaks.
- kryos_glow.png (32x32): a soft round glow (for the frost aura and the ground frost).
Run: python3 tools/kryosgen.py
"""
import math
import random
from PIL import Image, ImageDraw, ImageFilter

OUT = "src/main/resources/assets/bgblades/textures/entity/"
random.seed(7)


def clamp(v):
    return max(0, min(255, int(v)))


def atlas():
    im = Image.new("RGBA", (64, 64))
    px = im.load()
    for y in range(64):
        for x in range(64):
            n = random.random()
            if x < 16:     # leather wrap: diagonal strips with dark seams
                band = ((x + y * 0.6) % 6) / 6.0
                seam = band < 0.18
                v = 38 + 22 * n - (18 if seam else 0) + 10 * math.sin(band * math.pi)
                px[x, y] = (clamp(v * 0.9), clamp(v * 0.82), clamp(v * 0.8), 255)
            elif x < 32:   # worn steel, cold tint, scratches
                v = 120 + 40 * n + (40 if random.random() < 0.04 else 0)
                px[x, y] = (clamp(v * 0.86), clamp(v * 0.92), clamp(v * 1.02), 255)
            elif x < 48:   # chain iron: dark, rubbed brighter in the middle of each link
                u = (x - 32) / 15.0
                rub = 1 - abs(u - 0.5) * 2
                v = 62 + 60 * rub + 24 * n
                px[x, y] = (clamp(v * 0.88), clamp(v * 0.92), clamp(v * 1.0), 255)
            else:          # frost
                v = 210 + 45 * n
                px[x, y] = (clamp(v * 0.9), clamp(v * 0.97), clamp(v), 255)
    im.save(OUT + "kryos.png")


def ice():
    W, H = 64, 128
    base = Image.new("RGBA", (W, H))
    px = base.load()
    for y in range(H):
        for x in range(W):
            n = random.random()
            # deeper blue toward the middle, paler toward the edges (x = across the blade)
            e = abs(x / (W - 1) - 0.5) * 2
            r = 120 + 70 * e + 20 * n
            g = 200 + 40 * e + 15 * n
            b = 255
            a = 150 + 60 * e + 20 * n
            px[x, y] = (clamp(r), clamp(g), clamp(b), clamp(a))
    # cracks: white jagged lines, some branching
    d = ImageDraw.Draw(base)
    for k in range(16):
        x, y = random.uniform(0, W), random.uniform(0, H)
        ang = random.uniform(0, math.pi * 2)
        for seg in range(random.randint(4, 9)):
            ang += random.uniform(-0.8, 0.8)
            l = random.uniform(4, 12)
            x2, y2 = x + math.cos(ang) * l, y + math.sin(ang) * l
            d.line([(x, y), (x2, y2)], fill=(235, 250, 255, 235), width=1)
            if random.random() < 0.3:
                a2 = ang + random.choice([-1, 1]) * random.uniform(0.6, 1.2)
                d.line([(x2, y2), (x2 + math.cos(a2) * l * 0.6, y2 + math.sin(a2) * l * 0.6)], fill=(220, 245, 255, 200), width=1)
            x, y = x2, y2
    # frosted streaks
    fr = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    fd = ImageDraw.Draw(fr)
    for k in range(10):
        y = random.uniform(0, H)
        fd.line([(0, y), (W, y + random.uniform(-20, 20))], fill=(255, 255, 255, 90), width=3)
    fr = fr.filter(ImageFilter.GaussianBlur(2))
    base = Image.alpha_composite(base, fr)
    base.save(OUT + "kryos_ice.png")


def glow():
    im = Image.new("RGBA", (32, 32))
    px = im.load()
    for y in range(32):
        for x in range(32):
            r = math.hypot(x - 15.5, y - 15.5) / 15.5
            a = max(0.0, 1 - r) ** 1.8
            px[x, y] = (255, 255, 255, clamp(255 * a))
    im.save(OUT + "kryos_glow.png")


def ice2():
    """kryos_ice.png redone after the reference: deep clear blue at the core, lighter frosted toward the faces' edges,
    a network of white cracks (fine, branching, some bolder) and cyan glowing patches inside. And kryos_cracks.png:
    only the cracks and the inner glow (alpha), drawn over the blade, glowing."""
    W, H = 128, 256
    base = Image.new("RGBA", (W, H))
    px = base.load()
    for y in range(H):
        for x in range(W):
            n = random.random()
            e = abs(x / (W - 1) - 0.5) * 2
            r = 60 + 120 * e ** 2 + 18 * n
            g = 150 + 85 * e ** 2 + 12 * n
            b = 245 + 10 * n
            px[x, y] = (clamp(r), clamp(g), clamp(b), 255)
    cr = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(cr)
    def crack(x, y, ang, depth, width, alpha):
        for seg in range(random.randint(5, 10)):
            ang += random.uniform(-0.7, 0.7)
            l = random.uniform(5, 14)
            x2, y2 = x + math.cos(ang) * l, y + math.sin(ang) * l
            d.line([(x, y), (x2, y2)], fill=(235, 252, 255, alpha), width=width)
            if depth > 0 and random.random() < 0.22:
                crack(x2, y2, ang + random.choice([-1, 1]) * random.uniform(0.5, 1.2), depth - 1, 1, int(alpha * 0.8))
            x, y = x2, y2
    for k in range(11):
        crack(random.uniform(0, W), random.uniform(0, H), random.uniform(0, math.pi * 2), 1, 2 if k < 4 else 1, 240 if k < 6 else 180)
    glowc = cr.filter(ImageFilter.GaussianBlur(2.2))
    # cyan glowing patches deep in the ice
    blob = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    bd = ImageDraw.Draw(blob)
    for k in range(9):
        x, y, r0 = random.uniform(0, W), random.uniform(0, H), random.uniform(8, 20)
        bd.ellipse([x - r0, y - r0, x + r0, y + r0], fill=(120, 235, 255, 120))
    blob = blob.filter(ImageFilter.GaussianBlur(7))
    tinted = Image.new("RGBA", (W, H), (110, 225, 255, 0))
    tinted.putalpha(glowc.getchannel("A"))
    over = Image.alpha_composite(blob, tinted)
    over = Image.alpha_composite(over, cr)
    full = Image.alpha_composite(base, over)
    full.save(OUT + "kryos_ice.png")
    over.save(OUT + "kryos_cracks.png")


def flame():
    """kryos_flame.png (64x64): tongues of cold blue fire - u along the blade, v 0 = the tips, 1 = the base."""
    W, H = 64, 64
    im = Image.new("RGBA", (W, H))
    px = im.load()
    hts = []
    for x in range(W):
        hts.append(0.45 + 0.35 * math.sin(x * 0.45) * math.sin(x * 0.13 + 1) + 0.2 * random.random())
    for y in range(H):
        for x in range(W):
            v = 1 - y / (H - 1)          # 0 at the base, 1 at the top
            hgt = hts[x]
            a = 0.0 if v > hgt else (1 - v / hgt) ** 1.4
            a *= 0.85 + 0.15 * random.random()
            px[x, y] = (255, 255, 255, clamp(255 * a))
    im = im.filter(ImageFilter.GaussianBlur(1.2))
    im.save(OUT + "kryos_flame.png")


def trail():
    """kryos_trail.png (128x64): the sheet of cold fire a thrown cleaver leaves (u along the swing, v from the chain
    (0) out to the blade (1)): fine streaks of fire running along the swing, thin at the chain, thick and bright out at
    the blade, a white-hot rim, ragged licks off the outer edge."""
    W, H = 128, 64
    rnd = random.Random(31)
    streaks = [(rnd.random(), rnd.uniform(0.004, 0.02), rnd.uniform(0.4, 1.0), rnd.uniform(0, 6.28), rnd.uniform(0.05, 0.2))
               for _ in range(70)]
    im = Image.new("RGBA", (W, H))
    px = im.load()
    for y in range(H):
        v = y / (H - 1)
        for x in range(W):
            u = x / (W - 1)
            env = v ** 1.3  # thin at the chain, thick at the blade
            a = 0.0
            for (c, w, k, ph, wob) in streaks:
                cy = c + wob * 0.15 * math.sin(u * 9 + ph)
                d = abs(v - cy)
                if d < w * 3:
                    a += k * math.exp(-(d / w) ** 2) * (0.6 + 0.4 * math.sin(u * 23 + ph * 3))
            a = min(1.0, a * 0.9) * env ** 0.8 + 0.12 * env
            # the bright rim along the outer edge, and ragged licks past it
            rim = math.exp(-((v - 0.9) / 0.05) ** 2)
            lick = max(0.0, math.sin(u * 37 + math.sin(u * 11) * 3)) ** 6 * math.exp(-((v - 0.97) / 0.04) ** 2)
            a = min(1.0, a + 0.9 * rim + 0.7 * lick)
            if v > 0.97:
                a *= (1 - v) / 0.03 * 0.6 + lick
            # premultiplied: drawn additively (RenderType.eyes), the brightness is the light
            px[x, y] = (clamp(255 * a), clamp(255 * a), clamp(255 * a), clamp(255 * a))
    im = im.filter(ImageFilter.GaussianBlur(0.6))
    im.save(OUT + "kryos_trail.png")


if __name__ == "__main__":
    trail()
    atlas()
    ice()
    glow()
    ice2()
    flame()
