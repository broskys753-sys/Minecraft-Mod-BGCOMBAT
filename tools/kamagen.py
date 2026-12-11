"""Malakor's demon kama textures (original, procedural):

kama_demon.png (64x64), three columns sampled by KamaRenderer:
  u 0.25-0.266 plain white (the glowing edge, tinted by the vertex colour)
  u 0.00-0.24  the handle core: dark sinew, wrapped in ridges, red between them
  u 0.27-0.73  the blade's flesh: crimson, lumpy, dark pores, thin veins (v runs root -> point)
  u 0.76-0.98  the black filaments: glossy black, a thin highlight down the middle
kama_aura.png (64x64): the red aura ribbons - white, alpha bright on the centre line (v 0.5) fading out to v 0 / 1,
  ragged like flames along u.
"""
import math
import os
import random

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "bgblades", "textures", "entity")
rng = random.Random(7)
nrng = np.random.default_rng(7)


def noise(w, h, scale, octaves=3):
    """Smooth value noise in 0..1, tileable along both axes."""
    out = np.zeros((h, w))
    amp, tot = 1.0, 0.0
    for o in range(octaves):
        n = max(2, int(scale * 2 ** o))
        g = nrng.random((n, n))
        ys = np.linspace(0, n, h, endpoint=False)
        xs = np.linspace(0, n, w, endpoint=False)
        y0 = ys.astype(int); x0 = xs.astype(int)
        fy = ys - y0; fx = xs - x0
        fy = fy * fy * (3 - 2 * fy); fx = fx * fx * (3 - 2 * fx)
        a = g[np.ix_(y0 % n, x0 % n)]; b = g[np.ix_(y0 % n, (x0 + 1) % n)]
        c = g[np.ix_((y0 + 1) % n, x0 % n)]; d = g[np.ix_((y0 + 1) % n, (x0 + 1) % n)]
        top = a + (b - a) * fx[None, :]; bot = c + (d - c) * fx[None, :]
        out += amp * (top + (bot - top) * fy[:, None])
        tot += amp
        amp *= 0.5
    return out / tot


def kama_demon():
    W = H = 64
    img = np.zeros((H, W, 4))
    img[..., 3] = 1.0
    xs = np.arange(W) / W
    ys = np.arange(H) / H
    U, V = np.meshgrid(xs, ys)

    # ---- handle core: dark sinew with spiral ridges, red showing between them
    ridge = 0.5 + 0.5 * np.sin((V * 9 + U * 3) * 2 * math.pi)
    n = noise(W, H, 6)
    hand = np.stack([0.20 + 0.30 * (1 - ridge) * n, 0.03 + 0.04 * n, 0.04 + 0.04 * n], -1) * (0.55 + 0.45 * ridge[..., None])

    # ---- the blade's flesh
    base = noise(W, H, 4, 4)
    lumps = noise(W, H, 9, 2)
    flesh = np.stack([0.44 + 0.30 * base, 0.05 + 0.08 * base, 0.07 + 0.07 * base], -1)
    hi = np.clip((lumps - 0.55) * 3, 0, 1)[..., None]
    flesh = flesh * (1 - hi) + np.array([0.95, 0.42, 0.45]) * hi          # wet highlights on the lumps
    # pores / holes: dark ovals
    for _ in range(26):
        cx, cy = rng.random(), rng.random()
        rx, ry = 0.04 + rng.random() * 0.05, 0.02 + rng.random() * 0.03
        d = ((U - cx) / rx) ** 2 + ((V - cy) / ry) ** 2
        k = np.clip(1.2 - d, 0, 1)[..., None]
        flesh = flesh * (1 - 0.85 * k) + np.array([0.06, 0.0, 0.02]) * 0.85 * k
    # veins: thin dark wavy lines along v
    for i in range(5):
        x0 = rng.random(); a = rng.random() * 0.06; f = 2 + rng.random() * 3
        line = np.abs(U - (x0 + a * np.sin(V * f * 2 * math.pi + i)))
        k = np.clip(1 - line / 0.012, 0, 1)[..., None] * 0.6
        flesh = flesh * (1 - k) + np.array([0.25, 0.0, 0.03]) * k

    # ---- glossy black filament
    across = np.abs(((U * 64) % 16) / 16 - 0.5) * 2         # 0 centre .. 1 sides (any 16 px band)
    fil = np.stack([0.025 + 0.0 * U] * 3, -1)
    gl = np.clip(1 - across / 0.18, 0, 1)[..., None]
    fil = fil + gl * np.array([0.32, 0.30, 0.36])           # the shine down the middle
    rim = np.clip((across - 0.75) / 0.25, 0, 1)[..., None]
    fil = fil + rim * np.array([0.18, 0.02, 0.03])          # a hint of the red aura on the rims

    col = np.where((U < 0.255)[..., None], hand, np.where((U < 0.745)[..., None], flesh, fil))
    col[:, 16:17] = 1.0                                     # a plain white column (u 0.25..0.266): the glowing edge
    img[..., :3] = np.clip(col, 0, 1)
    Image.fromarray((img * 255).astype(np.uint8), "RGBA").save(os.path.join(OUT, "kama_demon.png"))


def kama_aura():
    W = H = 64
    xs = np.arange(W) / W
    ys = np.arange(H) / H
    U, V = np.meshgrid(xs, ys)
    n = noise(W, H, 5, 3)
    edge = np.abs(V - 0.5) * 2                               # 0 on the centre line, 1 at the borders
    reach = 0.55 + 0.45 * n                                  # ragged flame tongues
    a = np.clip(1 - edge / reach, 0, 1) ** 1.6
    a *= 0.75 + 0.25 * noise(W, H, 8, 2)
    img = np.zeros((H, W, 4))
    img[..., 0] = 1.0
    img[..., 1] = 1.0
    img[..., 2] = 1.0
    img[..., 3] = np.clip(a, 0, 1)
    Image.fromarray((img * 255).astype(np.uint8), "RGBA").save(os.path.join(OUT, "kama_aura.png"))


def aura_wisps():
    """demon_aura_0..2 (16x16 particle sprites): soft white flame tongues, brightest low, licking upward."""
    pdir = os.path.join(OUT, "..", "particle")
    for k in range(3):
        W = 16
        ys, xs = np.mgrid[0:W, 0:W] / (W - 1)
        cx = 0.5 + 0.08 * np.sin(ys * 6 + k * 2)
        width = 0.36 * (0.35 + 0.65 * ys) * (1 - 0.25 * k)  # narrow at the top
        d = np.abs(xs - cx) / width
        a = np.clip(1 - d, 0, 1) * np.clip(ys * 1.6, 0, 1) * np.clip((1.02 - ys) * 6, 0, 1)
        a = np.clip(a ** 0.8 * 1.2, 0, 1)
        img = np.zeros((W, W, 4))
        img[..., :3] = 1.0
        img[..., 3] = a
        Image.fromarray((img * 255).astype(np.uint8), "RGBA").save(os.path.join(pdir, "demon_aura_%d.png" % k))


if __name__ == "__main__":
    kama_demon()
    kama_aura()
    aura_wisps()
    print("ok")
