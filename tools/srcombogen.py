"""Textures of Seiran's combo (ability 1, client/fx/SrComboFx.java), drawn here from scratch in the flat, inked look of
the user's reference video: a cyan body, a hard blue rim, an indigo outline, torn brush ends. All alpha-blended (the
colours read the same by day and by night).
Run: python tools/srcombogen.py   (needs numpy and pillow)
"""
import numpy as np
from PIL import Image

from srlight import lighter

OUT = "src/main/resources/assets/bgblades/textures/entity/"
SS = 2  # supersampling

# how deep inside the stroke (0 = its edge) -> colour: indigo outline, blue, azure, cyan, near white
PAL = [(0.00, (22, 10, 92)), (0.07, (40, 24, 205)), (0.15, (40, 84, 255)), (0.23, (44, 160, 255)), (0.31, (74, 222, 255)), (0.62, (128, 244, 255)), (1.0, (214, 255, 255))]


def palette(q):
    xs = [p[0] for p in PAL]
    return np.stack([np.interp(q, xs, [p[1][c] for p in PAL]) for c in range(3)], -1)


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def noise1(x, seed, octaves=3):
    """Smooth 1-D noise, about -1..1."""
    out, amp, tot = 0.0, 1.0, 0.0
    for o in range(octaves):
        rnd = np.random.RandomState(seed + 97 * o)
        tab = rnd.uniform(-1, 1, 4096)
        i = np.floor(x).astype(int)
        f = x - i
        f = f * f * (3 - 2 * f)
        out = out + amp * (tab[i % 4096] * (1 - f) + tab[(i + 1) % 4096] * f)
        tot += amp
        amp *= 0.5
        x = x * 2.03 + 11.7
    return out / tot


def noise2(x, y, seed, octaves=3):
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
        amp *= 0.5
        x, y = x * 2.1 + 5.3, y * 2.1 + 9.1
    return out / tot


def save(rgb, a, w, h, name):
    im = np.concatenate([np.clip(rgb, 0, 255), np.clip(a, 0, 1)[..., None] * 255], -1)
    # averaged down with the colour weighted by its alpha (no dark fringes)
    im = im.reshape(h, SS, w, SS, 4)
    al = im[..., 3:4]
    col = (im[..., :3] * al).sum((1, 3)) / np.maximum(al.sum((1, 3)), 1e-3)
    out = np.concatenate([col, al.mean((1, 3))], -1)
    # transparent pixels keep a blue tint
    out[out[..., 3] < 1, :3] = (36, 40, 200)
    out[..., :3] = lighter(out[..., :3], name)
    Image.fromarray(out.astype(np.uint8), "RGBA").save(OUT + name)


def strip(w, h):
    u, v = np.meshgrid((np.arange(w * SS) + 0.5) / (w * SS), (np.arange(h * SS) + 0.5) / (h * SS))
    return u, v


def disc(n):
    x, y = np.meshgrid((np.arange(n * SS) + 0.5) / (n * SS) * 2 - 1, (np.arange(n * SS) + 0.5) / (n * SS) * 2 - 1)
    return x, y, np.hypot(x, y), np.arctan2(y, x)


def slash(name, seed):
    """One sweep of the brush, U = tail -> head: a hair at the tail, thick near the head, the head torn into strands,
    long dry gaps along it, inked edges."""
    w, h = 512, 128
    u, v = strip(w, h)
    c = v - 0.5 + 0.018 * noise1(u * 5, seed)
    half = 0.43 * smooth(0.0, 0.72, u) ** 0.85 * (1 - 0.35 * smooth(0.82, 1.0, u)) + 0.012
    half = half * (1 + 0.10 * noise1(u * 26 + 7 * np.sign(c), seed + 1))
    side = (half - np.abs(c)) / 0.43
    strand = noise1(v * 17, seed + 2, 4)
    head = (0.93 + 0.075 * strand - 0.10 * np.abs(c) / 0.43 - u) * 5.0
    tail = (u - 0.02 - 0.22 * np.clip(noise1(v * 23, seed + 3, 2), 0, 1) * (np.abs(c) / 0.2)) * 7.0
    q = np.minimum(np.minimum(side, head), tail)
    # dry gaps: thin lines that run with the stroke, opening towards both ends
    gap = noise2(u * 3.2, v * 46, seed + 4, 2)
    q = q - 0.75 * smooth(0.30, 0.62, gap) * (0.45 + 0.9 * np.abs(u - 0.62) + 0.5 * np.abs(c) / 0.43)
    hair = noise2(u * 5, v * 90, seed + 5, 2)
    tone = np.clip(q * 1.15 + 0.16 * hair * smooth(0.15, 0.4, q), 0, 1)
    save(palette(tone), smooth(0.0, 0.035, q), w, h, name)


def wisp():
    """What a stroke leaves behind: violet-blue filaments curling along it."""
    w, h = 512, 128
    u, v = strip(w, h)
    rnd = np.random.RandomState(41)
    br = np.zeros_like(u)
    lit = np.zeros_like(u)
    for i in range(26):
        c = rnd.uniform(0.12, 0.88) + rnd.uniform(0.03, 0.14) * noise1(u * rnd.uniform(1.5, 5), 100 + i, 3)
        a, b = sorted(rnd.uniform(0, 1, 2))
        a, b = a * 0.7, min(1.0, b * 0.6 + 0.45)
        along = smooth(a, a + 0.16, u) * (1 - smooth(b - 0.2, b, u))
        wd = rnd.uniform(0.004, 0.013)
        k = rnd.uniform(0.35, 0.95)
        br += along * k * (np.exp(-((v - c) / wd) ** 2) + 0.30 * np.exp(-((v - c) / (wd * 7)) ** 2))
        lit += along * k * np.exp(-((v - c) / (wd * 0.6)) ** 2)
    br = np.clip(br, 0, 1) * smooth(0, 0.1, v) * (1 - smooth(0.9, 1, v)) * smooth(0, 0.05, u) * (1 - smooth(0.93, 1, u))
    t = np.clip(0.35 * br + 0.6 * lit, 0, 1)[..., None]
    rgb = np.array([74, 44, 236]) * (1 - t) + np.array([112, 176, 255]) * t
    save(rgb, br * 0.86, w, h, "sr_wisp.png")


def rush(name, seed):
    """The flurry: a sheaf of long straight dashes of the brush, U = back -> front."""
    w, h = 512, 128
    u, v = strip(w, h)
    rnd = np.random.RandomState(seed)
    q = np.full_like(u, -1.0)
    for i in range(30):
        c = np.clip(rnd.normal(0.5, 0.2), 0.05, 0.95)
        a = rnd.uniform(0.0, 0.55)
        b = min(0.995, a + rnd.uniform(0.3, 0.75))
        hw = rnd.uniform(0.012, 0.075) * (1 - 0.6 * abs(c - 0.5) * 2)
        s = np.clip((u - a) / (b - a), 0, 1)
        prof = hw * np.sin(np.pi * np.clip(s, 0, 1) ** 1.9) ** 0.6 * (1 + 0.25 * noise1(u * 40, seed + i, 2))
        d = (prof - np.abs(v - c)) / 0.06
        q = np.maximum(q, np.where((u > a) & (u < b), d, -1))
    q = q - 0.5 * smooth(0.35, 0.7, noise2(u * 4, v * 60, seed + 77, 2))
    save(palette(np.clip(q * 0.9, 0, 1)), smooth(0.0, 0.08, q), w, h, name)


def _spikes(th, r, seed, n, l0, l1, w0, w1):
    """The deepest any of n spikes covers a point (1 at its root, 0 at its edge)."""
    rnd = np.random.RandomState(seed)
    best = np.full_like(r, -1.0)
    for i in range(n):
        a0 = (i + rnd.uniform(-0.45, 0.45)) * 2 * np.pi / n
        ln, wd = rnd.uniform(l0, l1), rnd.uniform(w0, w1)
        d = np.abs(np.arctan2(np.sin(th - a0), np.cos(th - a0))) * np.maximum(r, 0.05)
        best = np.maximum(best, np.where(np.cos(th - a0) > 0, (1 - r / ln) - d / wd * 0.5 - 0.0, -1))
    return best


def star(name, seed, n=26, big=False):
    """The hit: a ragged star, indigo at its points, cyan inside, a white-hot cross in the middle."""
    sz = 256
    x, y, r, th = disc(sz)
    q = _spikes(th, r, seed, n, 0.38, 0.98, 0.16 if big else 0.09, 0.34 if big else 0.18)
    q = np.maximum(q, (0.40 if big else 0.30) * (1 + 0.16 * noise1((th + np.pi) * 5, seed + 5)) - r)
    # facets: thin darker lines running out from the middle
    ray = noise1((th + np.pi) * 14, seed + 9, 2)
    tone = np.clip(q * 1.9 + 0.10 * ray * smooth(0.10, 0.4, r), 0, 1)
    rgb = palette(tone)
    cross = np.exp(-(np.abs(x) / 0.035) ** 1.4) * np.clip(1 - np.abs(y) / 0.36, 0, 1) + np.exp(-(np.abs(y) / 0.035) ** 1.4) * np.clip(1 - np.abs(x) / 0.36, 0, 1)
    hot = np.clip(np.exp(-(r / 0.17) ** 2) * 1.3 + cross, 0, 1)[..., None]
    rgb = rgb * (1 - hot) + np.array([240, 255, 255]) * hot
    save(rgb, np.maximum(smooth(0.0, 0.05, q), hot[..., 0]), sz, sz, name)


def needles():
    """Thin straight rays shot out of a hit: azure at the root, violet at the tip."""
    sz = 256
    x, y, r, th = disc(sz)
    q = _spikes(th, r, 17, 40, 0.35, 1.0, 0.007, 0.020)
    t = np.clip(1 - r * 1.15, 0, 1)[..., None]
    rgb = np.array([112, 48, 255]) * (1 - t) + np.array([96, 214, 255]) * t
    save(rgb, smooth(0.0, 0.10, q), sz, sz, "sr_needles.png")


def shards(name, seed):
    """A fan of thick splinters bursting upwards out of the middle of the bottom edge."""
    sz = 256
    u, v = strip(sz, sz)
    x, y = u * 2 - 1, 1 - v          # the root at (0, 0.06), up = +y
    rr, th = np.hypot(x, y - 0.06), np.arctan2(x, y - 0.06)
    rnd = np.random.RandomState(seed)
    q = np.full_like(x, -1.0)
    for i in range(19):
        a0 = -1.45 + 2.9 * (i + rnd.uniform(-0.4, 0.4)) / 18
        ln = rnd.uniform(0.45, 0.95) * (1 - 0.35 * (abs(a0) / 1.5) ** 2)
        wd = rnd.uniform(0.10, 0.2)
        d = np.abs(th - a0) * rr
        prof = wd * np.clip(rr / (ln * 0.45), 0, 1) ** 0.8 * np.clip((ln - rr) / (ln * 0.55), 0, 1)
        q = np.maximum(q, (prof * 0.5 - d) / 0.09)
    q = np.maximum(q, (0.26 - rr) * 3)
    tone = np.clip(q * 0.85 + 0.35 * np.clip(0.6 - rr, 0, 1), 0, 1)
    hot = np.clip(1 - rr / 0.42, 0, 1)[..., None] ** 1.5
    rgb = palette(tone) * (1 - hot) + np.array([222, 255, 255]) * hot
    save(rgb, smooth(0.0, 0.10, q), sz, sz, name)


def glow():
    """Soft blue light on the air (additive)."""
    sz = 64
    x, y, r, th = disc(sz)
    f = np.clip(1 - r, 0, 1)[..., None] ** 2.2
    save(np.array([255, 255, 255]) * f, np.ones_like(r), sz, sz, "sr_glow.png")


def ink():
    """The black flash behind a heavy hit: a torn blot of dark navy."""
    sz = 128
    x, y, r, th = disc(sz)
    edge = 0.60 + 0.22 * noise1((th + np.pi) * 6, 7, 4) + 0.10 * noise1((th + np.pi) * 30, 8, 2)
    q = (edge - r) - 0.35 * smooth(0.25, 0.6, noise2(x * 5 + 9, y * 5 + 9, 12, 3))
    t = smooth(0.0, 0.35, q)[..., None]
    rgb = np.array([26, 18, 120]) * (1 - t) + np.array([4, 4, 22]) * t
    save(rgb, smooth(0.0, 0.08, q) * 0.95, sz, sz, "sr_inkblot.png")


def halo():
    """The ring of force thrown out by a hit: splinters of light standing on a circle."""
    sz = 256
    x, y, r, th = disc(sz)
    a = (th + np.pi)
    inner = 0.66 + 0.05 * noise1(a * 5, 21, 3)
    outer = 0.80 + 0.17 * np.clip(noise1(a * 22, 22, 2), -0.4, 1)
    q = np.minimum(r - inner, outer - r) / 0.12
    q = q - 0.9 * smooth(0.12, 0.45, noise1(a * 4, 23, 2))
    rgb = palette(np.clip(q * 0.9 + 0.18, 0, 1))
    save(rgb, smooth(0.0, 0.2, q), sz, sz, "sr_halo.png")


def crown():
    """What the last blow tears off the ground: a ragged wall of pale splinters, U round it, V = 1 at the ground."""
    w, h = 512, 128
    u, v = strip(w, h)
    y = 1 - v
    rnd = np.random.RandomState(5)
    q = np.full_like(u, -1.0)
    shade = np.zeros_like(u)
    for i in range(44):
        c = (i + rnd.uniform(-0.5, 0.5)) / 44
        ht = rnd.uniform(0.35, 0.97) if i % 3 == 0 else rnd.uniform(0.25, 0.6)
        wd, lean = rnd.uniform(0.012, 0.03), rnd.uniform(-0.03, 0.03)
        d = u - c - lean * y
        d = d - np.round(d)
        k = (1 - y / ht) - np.abs(d) / wd
        shade = np.where(k > q, np.clip(0.5 + d / wd * 0.8, 0, 1), shade)
        q = np.maximum(q, k)
    q = np.maximum(q, 0.16 + 0.05 * noise1(u * 40, 3) - y)
    t = np.clip(shade * 0.75 + 0.25 * noise2(u * 60, v * 4, 8, 2), 0, 1)[..., None]
    rgb = np.array([186, 180, 184]) * (1 - t) + np.array([255, 253, 248]) * t
    save(rgb, smooth(0.0, 0.10, q) * (0.55 + 0.45 * smooth(0, 0.25, y)), w, h, "sr_crown.png")


if __name__ == "__main__":
    slash("sr_slash.png", 3)
    slash("sr_slash_b.png", 19)
    wisp()
    rush("sr_rush.png", 5)
    rush("sr_rush_b.png", 23)
    star("sr_star.png", 2)
    star("sr_star_b.png", 11)
    star("sr_nova.png", 8, 34, True)
    star("sr_nova_b.png", 29, 30, True)
    needles()
    shards("sr_shards.png", 4)
    shards("sr_shards_b.png", 13)
    ink()
    glow()
    halo()
    crown()
