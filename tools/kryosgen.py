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


if __name__ == "__main__":
    atlas()
    ice()
    glow()
