"""The crow wings' textures (original, procedural).

wings.png 128x128, four columns (each feather: base at the bottom row, tip at the top), cut out by alpha:
  u 0.00-0.25  a primary: long, narrow, asymmetric (narrow outer vane), pointed-rounded tip, notched edges
  u 0.25-0.50  a secondary: broad, rounded tip
  u 0.50-0.75  a covert: short, broad, rounded
  u 0.75-1.00  the skin of the arm: black, fine bumps (opaque)
Colour: a deep night black, glossy - a blue-violet sheen across the vanes and a teal hint at the base, as on a crow;
the shaft a dark grey line, fine barbs.
crow_feather_0..2.png (16x16, particles): small black feathers at slants.
"""
import math
import os
import random

import numpy as np
from PIL import Image
from kamagen import noise

ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "bgblades", "textures")
rng = random.Random(5)


def feather(w, h, kind):
    """RGBA float image of one feather, base at the bottom."""
    ys, xs = np.mgrid[0:h, 0:w]
    v = 1.0 - ys / (h - 1)                  # 0 base .. 1 tip
    x = (xs + 0.5) / w * 2 - 1              # -1 .. 1 across
    if kind == "primary":
        wf = np.where(v < 0.3, 0.45 + 0.55 * v / 0.3, np.sqrt(np.clip(1 - ((v - 0.3) / 0.7) ** 2.2, 0, 1)))
        outer, inner = 0.42, 0.95
    elif kind == "secondary":
        wf = np.where(v < 0.55, 0.7 + 0.3 * v / 0.55, np.sqrt(np.clip(1 - ((v - 0.55) / 0.45) ** 2, 0, 1)))
        outer, inner = 0.7, 0.95
    else:
        wf = np.where(v < 0.35, 0.75 + 0.25 * v / 0.35, np.sqrt(np.clip(1 - ((v - 0.35) / 0.65) ** 2, 0, 1)))
        outer, inner = 0.92, 0.95
    half = np.where(x < 0, outer, inner) * wf
    ragged = 0.92 + 0.08 * noise(w, h, 6, 2)
    a = (np.abs(x) < half * ragged).astype(float)
    # a few splits in the vanes (barbs parted), slanting toward the tip
    for _ in range(3 if kind != "covert" else 1):
        v0 = 0.25 + rng.random() * 0.6
        side = 1 if rng.random() < 0.6 else -1
        line = np.abs((v - v0) - 0.35 * np.abs(x)) < 0.012
        a[(line) & (np.sign(x) == side) & (np.abs(x) > half * 0.45)] = 0
    a[v > 0.995] = 0
    # colour: night black; blue-violet sheen, teal near the base; barbs; the shaft
    barbs = 0.5 + 0.5 * np.sin((v * 46 - np.abs(x) * 9) * math.pi)
    sheen = np.clip(1 - np.abs(np.abs(x) - 0.45) / 0.45, 0, 1) * (0.55 + 0.45 * np.sin(v * 5.0 + 0.8))
    base = np.stack([0.016 + 0 * v, 0.016 + 0 * v, 0.026 + 0 * v], -1)
    col = base + sheen[..., None] * np.array([0.05, 0.065, 0.17]) + (np.clip(0.3 - v, 0, 0.3) / 0.3)[..., None] * np.array([0.0, 0.035, 0.04])
    col *= (0.75 + 0.35 * barbs)[..., None]
    shaft = np.abs(x) < 0.05
    col[shaft] = np.array([0.10, 0.10, 0.12]) * (0.8 + 0.4 * (1 - v[shaft]))[..., None]
    img = np.zeros((h, w, 4))
    img[..., :3] = np.clip(col, 0, 1)
    img[..., 3] = a
    return img


def wings():
    W = H = 128
    img = np.zeros((H, W, 4))
    img[:, 0:32] = feather(32, 128, "primary")
    img[:, 32:64] = feather(32, 128, "secondary")
    img[:, 64:96] = feather(32, 128, "covert")
    n = noise(32, 128, 8, 2)
    skin = np.stack([0.02 + 0.03 * n, 0.02 + 0.03 * n, 0.03 + 0.04 * n], -1)
    img[:, 96:128, :3] = skin
    img[:, 96:128, 3] = 1
    Image.fromarray((img * 255).astype(np.uint8), "RGBA").save(os.path.join(ROOT, "entity", "wings.png"))


def particles():
    for k in range(3):
        f = feather(8, 24, "secondary" if k == 1 else "primary")
        im = Image.fromarray((f * 255).astype(np.uint8), "RGBA").resize((6, 14), Image.LANCZOS)
        canvas = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        canvas.paste(im, (5, 1), im)
        canvas = canvas.rotate([35, -25, 60][k], resample=Image.BICUBIC)
        a = np.array(canvas)
        a[..., 3] = np.where(a[..., 3] > 110, 255, 0)
        Image.fromarray(a, "RGBA").save(os.path.join(ROOT, "particle", "crow_feather_%d.png" % k))


if __name__ == "__main__":
    wings()
    particles()
    print("ok")
