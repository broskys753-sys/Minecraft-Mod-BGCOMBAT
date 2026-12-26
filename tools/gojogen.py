"""0.84: Gojo's textures (client/fx/GojoFx.java), drawn here from scratch.
Run: python tools/gojogen.py   (needs numpy and pillow)
  gojo_glow    a soft ball of light;  gojo_ring  a shock wave;  gojo_streak  a dry brush stroke;  gojo_sweep  the one behind a limb;  gojo_star  a burst of ink
  gojo_shard   one splinter of white, jagged like torn paper;  gojo_puff  dust;  gojo_bit  a crumb
(the icons of the character wheel: wheelicons.py)
"""
import os
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "..", "src", "main", "resources", "assets", "bgblades", "textures")


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def noise(x, y, seed, octaves=3):
    out, amp, tot = 0.0, 1.0, 0.0
    for o in range(octaves):
        tab = np.random.RandomState(seed + 31 * o).uniform(-1, 1, (256, 256))
        i, j = np.floor(x).astype(int), np.floor(y).astype(int)
        f, g = x - i, y - j
        f, g = f * f * (3 - 2 * f), g * g * (3 - 2 * g)
        a = tab[j % 256, i % 256] * (1 - f) + tab[j % 256, (i + 1) % 256] * f
        b = tab[(j + 1) % 256, i % 256] * (1 - f) + tab[(j + 1) % 256, (i + 1) % 256] * f
        out = out + amp * (a * (1 - g) + b * g)
        tot += amp
        x, y, amp = x * 2.03 + 17.1, y * 2.03 + 5.7, amp * 0.5
    return out / tot


def grid(w, h, ss=3):
    y, x = np.mgrid[0:h * ss, 0:w * ss]
    return (x + 0.5) / (w * ss) * 2 - 1, (y + 0.5) / (h * ss) * 2 - 1


def pack(rgb, a, ss=3):
    """rgb 0..1, averaged down weighted by the alpha."""
    a = np.clip(a, 0, 1)
    h, w = a.shape[0] // ss, a.shape[1] // ss
    rgb = np.clip(np.broadcast_to(rgb, a.shape + (3,)), 0, 1)
    al = a.reshape(h, ss, w, ss)
    col = (rgb * a[..., None]).reshape(h, ss, w, ss, 3).sum((1, 3)) / np.maximum(al.sum((1, 3)), 1e-4)[..., None]
    al = al.mean((1, 3))
    col[al < 0.004] = 1.0
    return np.concatenate([col, al[..., None]], -1)


def save(im, name):
    p = os.path.join(OUT, name + ".png")
    os.makedirs(os.path.dirname(p), exist_ok=True)
    Image.fromarray((im * 255 + 0.5).astype(np.uint8), "RGBA").save(p)
    print("written", name, im.shape[:2])


def mix(a, b, t):
    return np.asarray(a) * (1 - t[..., None]) + np.asarray(b) * t[..., None]


def ring():
    x, y = grid(256, 256)
    r, th = np.hypot(x, y), np.arctan2(y, x)
    cx, cy = np.cos(th), np.sin(th)
    d = r - 0.86 - 0.02 * noise(cx * 5 + 7, cy * 5 + 7, 3, 2)
    edge = smooth(0.05, 0.0, d) * smooth(-0.07, -0.015, d)
    ray = smooth(-0.15, 0.65, noise(cx * 26 + 50, cy * 26 + 50, 8, 2))
    tail = smooth(0.0, -0.02, d) * np.exp(d / 0.17) * (0.25 + 0.75 * ray)
    a = np.clip(edge * (0.75 + 0.25 * ray) + 0.75 * tail, 0, 1)
    return pack(mix((0.72, 0.90, 1.0), (1, 1, 1), np.clip(edge + 0.4 * ray, 0, 1)), a)


def streak():
    x, y = grid(512, 128)
    u, v = (x + 1) / 2, y
    hair = noise(u * 2.2 + 4, v * 26 + 60, 21, 3)
    env = (1 - np.abs(v) ** 2.2) * smooth(0.0, 0.10, u) * (1 - u) ** 0.35 * smooth(1.0, 0.86, u)
    a = smooth(0.30, 0.62, env + 0.42 * hair * (0.4 + 0.9 * (1 - u))) * (0.55 + 0.45 * smooth(-0.5, 0.3, hair))
    return pack(mix((0.80, 0.86, 0.92), (1, 1, 1), smooth(-0.4, 0.3, hair)), a)


def sweep():
    """The stroke behind a limb: solid white in the middle, its edges and its tail combed out (u: 0 = the head)."""
    x, y = grid(512, 128)
    u, v = (x + 1) / 2, y
    hair = noise(u * 1.6 + 4, v * 17 + 60, 51, 3)
    env = 1.25 - np.abs(v) ** 1.8 * 1.25 - 0.75 * u ** 1.6
    a = smooth(0.0, 0.30, env + 0.62 * hair * (0.35 + 0.65 * u) - 0.06) * smooth(0.0, 0.05, u + 0.03 * hair) * smooth(1.0, 0.80, u)
    return pack(mix((0.82, 0.87, 0.92), (1, 1, 1), smooth(-0.6, 0.0, hair)), a)


def star():
    x, y = grid(256, 256)
    r, th = np.hypot(x, y), np.arctan2(y, x)
    rnd = np.random.RandomState(4)
    q = (0.24 - r) * 6
    for i in range(26):
        a0, ln, w = (i + rnd.uniform(-0.45, 0.45)) * 2 * np.pi / 26, rnd.uniform(0.45, 0.98), rnd.uniform(0.045, 0.11)
        d = np.arctan2(np.sin(th - a0), np.cos(th - a0))
        s = r * np.cos(d) / ln
        q = np.maximum(q, np.where((np.cos(d) > 0) & (s < 1), (w * np.clip(1 - s, 0, 1) ** 0.8 - np.abs(np.sin(d)) * r) / 0.035, -1))
    rough = noise(x * 20 + 5, y * 20 + 5, 14, 2)
    a = smooth(-0.05, 0.25, q + 0.25 * rough)
    return pack(mix((0.34, 0.36, 0.40), (1, 1, 1), smooth(0.05, 0.75, q + 0.35 * rough)), a)


def shard():
    x, y = grid(256, 128)
    u, v = (x + 1) / 2, y
    # a bundle of bristles, each ending where it likes: torn at both ends
    k = np.floor((v + 1) * 11 + 1.2 * noise(u * 3, v * 2 + 8, 6, 1)).astype(int) % 64
    rnd = np.random.RandomState(12)
    n0, n1 = rnd.uniform(0, 0.42, 64), rnd.uniform(0.35, 1.0, 64)
    mid = 1 - np.abs(v)
    a = smooth(n0[k] * (1.1 - mid), n0[k] * (1.1 - mid) + 0.07, u) * smooth(np.maximum(n1[k], 0.75) * (0.25 + 0.75 * mid ** 1.3), np.maximum(n1[k], 0.75) * (0.25 + 0.75 * mid ** 1.3) - 0.12, u)
    a = a * smooth(0.0, 0.12, (0.10 + 0.80 * np.sin(np.pi * np.clip(u * 0.85 + 0.14, 0, 1))) - np.abs(v)) * smooth(-0.75, -0.45, noise(u * 6, v * 24, 17, 2))
    return pack(np.array([1.0, 1.0, 1.0]), a)


def puff():
    x, y = grid(128, 128)
    r = np.hypot(x, y)
    n = noise(x * 2.6 + 11, y * 2.6 + 11, 33, 4)
    return pack(mix((0.62, 0.60, 0.56), (0.93, 0.92, 0.89), smooth(-0.5, 0.5, n - 0.5 * y)), 0.85 * smooth(0.95, 0.25, r - 0.42 * n))


def bit():
    x, y = grid(32, 32, 4)
    r, th = np.hypot(x, y), np.arctan2(y, x)
    return pack(np.array([1.0, 1.0, 1.0]), smooth(0.02, -0.02, r - 0.62 - 0.22 * np.sin(3 * th + 1) - 0.12 * np.sin(5 * th)), 4)


def glow():
    x, y = grid(128, 128)
    r = np.hypot(x, y)
    a = np.clip(np.exp(-r * r * 5.5) - 0.012, 0, 1) * smooth(1.0, 0.8, r)
    im = pack(np.array([1.0, 1.0, 1.0]), np.ones_like(a))
    al = pack(np.array([1.0, 1.0, 1.0]), a)[..., 3]
    im[..., :3] = al[..., None]  # (additive: black outside)
    return im


def drops():
    """A torn drop with a hard edge, white (it is coloured when drawn)."""
    x, y = grid(64, 64)
    g = np.arctan2(y, x)
    r = np.hypot(x * 0.8, y * 1.25)
    edge = 0.60 + 0.07 * np.sin(g * 2 + 1) + 0.05 * np.sin(g * 3 + 0.4) + 0.03 * np.sin(g * 7)
    a = smooth(0.02, -0.02, r - edge)
    return pack(np.ones(x.shape + (3,)), a)


if __name__ == "__main__":
    save(drops(), "entity/gojo_drop")
    for name, fn in (("ring", ring), ("streak", streak), ("sweep", sweep), ("star", star), ("shard", shard), ("puff", puff), ("bit", bit), ("glow", glow)):
        save(fn(), "entity/gojo_" + name)
