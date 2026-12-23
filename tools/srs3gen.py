"""Textures of Seiran's ability 3 (client/fx/SrCompassFx.java, 0.69), drawn here from scratch after the look of the user's
fourth reference video: the night round the crystal (0.113: the crystal itself is the shader sr_flake, tools/srflakegen.py), the glowing hole the fist leaves, the rays
that fill the screen, the violet feathers of the burst, a thread of gold.
Run: python tools/srs3gen.py   (needs numpy and pillow)
"""
import numpy as np
from srcombogen import smooth, noise1, noise2, save, strip, disc
from srm1gen import _splinters
from srs2gen import ramp


def cells(x, y, n, seed):
    """Distance to the nearest edge between random cells (cracked ice): 0 on an edge."""
    rnd = np.random.RandomState(seed)
    px, py = rnd.uniform(-1.1, 1.1, n), rnd.uniform(-1.1, 1.1, n)
    a = np.full_like(x, 9.0)
    b = np.full_like(x, 9.0)
    for i in range(n):
        d = np.hypot(x - px[i], y - py[i])
        b = np.where(d < a, a, np.minimum(b, d))
        a = np.minimum(a, d)
    return b - a


def night():
    """What stands behind him while the circle is open: darkness, with curtains of blue light rising from the ground
    (round him: the left edge meets the right one). And the dark ground under the circle."""
    w, h = 1024, 256
    u, v = strip(w, h)
    up, a = 1 - v, u * 2 * np.pi
    wide = 0.5 + 0.5 * noise2(np.cos(a) * 5 + 30, np.sin(a) * 5 + 30, 5, 2)
    fine = 0.5 + 0.5 * noise2(np.cos(a) * 26 + 60, np.sin(a) * 26 + 60, 8, 2)
    top = 0.26 + 0.60 * smooth(0.25, 0.75, wide) + 0.14 * fine
    lit = np.clip(1 - up / top, 0, 1) ** 0.8 * (0.35 + 0.65 * smooth(0.2, 0.7, 0.7 * wide + 0.3 * fine)) + 0.10 * np.clip(1 - up, 0, 1)
    rgb = ramp(np.clip(lit, 0, 1), [(0.0, (1, 2, 18)), (0.2, (3, 12, 92)), (0.45, (6, 50, 214)), (0.7, (4, 140, 255)), (1.0, (60, 226, 255))])
    save(rgb, np.ones_like(u), w, h, "sr_night.png")
    sz = 256
    x, y, r, th = disc(sz)
    mist = 0.5 + 0.5 * noise2(x * 5 + 9, y * 5 + 9, 3, 3)
    rgb = ramp(np.clip(0.85 * np.exp(-(r / 0.55) ** 2) + 0.18 * mist * r, 0, 1), [(0.0, (2, 6, 54)), (0.3, (3, 22, 130)), (1.0, (2, 78, 220))])
    save(rgb, np.ones_like(r), sz, sz, "sr_nightfloor.png")


def crater():
    """The light in the hole: white at the middle, broken blue water round it, gone at the rim."""
    sz = 512
    x, y, r, th = disc(sz)
    wx, wy = x + 0.05 * noise2(x * 5 + 9, y * 5 + 9, 3, 3), y + 0.05 * noise2(x * 5 + 30, y * 5 + 9, 4, 3)
    net = np.exp(-(cells(wx, wy, 90, 21) / 0.022) ** 2)
    blot = smooth(0.12, 0.34, noise2(wx * 7 + 3, wy * 7 + 3, 12, 3)) * smooth(0.95, 0.35, r)
    core = np.exp(-(r / 0.26) ** 2)
    q = np.clip(0.18 + 1.1 * core + (0.6 * net + 0.75 * blot) * (1 - 0.6 * r), 0, 1)
    rgb = ramp(q, [(0.0, (8, 10, 110)), (0.3, (20, 60, 240)), (0.55, (36, 150, 255)), (0.8, (130, 226, 255)), (1.0, (255, 255, 255))])
    save(rgb, smooth(1.0, 0.45, r + 0.10 * noise1((th + np.pi) * 5, 9)) * np.clip(0.45 + q, 0, 1), sz, sz, "sr_crater.png")


def burst(name, seed):
    """One sheaf of the burst: long feathers rising from the bottom middle, blue inside, violet and magenta at the ends."""
    w, h = 256, 256
    u, v = strip(w, h)
    x, y = (u - 0.5) * 2, 1 - v
    r, th = np.hypot(x, y), np.arctan2(x, y)
    rnd = np.random.RandomState(seed)
    q = np.full_like(r, -1.0)
    for i in range(17):
        a0 = np.interp(i, [0, 16], [-1.0, 1.0]) * 0.86 + rnd.uniform(-0.05, 0.05)
        ln, wd = rnd.uniform(0.6, 0.98) * (1 - 0.16 * abs(a0)), rnd.uniform(0.05, 0.10)
        d = th - a0
        s = r * np.cos(d) / ln
        prof = wd * np.clip(s / 0.6, 0, 1) ** 0.7 * np.clip((1 - s) / 0.4, 0, 1)
        q = np.maximum(q, np.where((s > 0) & (s < 1), (prof - np.abs(np.sin(d)) * r) / 0.06, -1))
    grain = noise2(th * 16 + 40, r * 2.6, seed + 1, 3)
    tone = np.clip(r * 0.95 + 0.22 * grain, 0, 1)
    rgb = ramp(tone, [(0.0, (255, 255, 255)), (0.18, (170, 240, 255)), (0.38, (40, 150, 255)), (0.6, (44, 50, 240)), (0.8, (120, 30, 230)), (1.0, (206, 40, 210))])
    save(rgb, smooth(0.0, 0.22, q) * (0.75 + 0.25 * smooth(-0.3, 0.2, grain)), w, h, name)


def screenrays():
    """The instant of the blow, filling the screen: rays of white and blue, deep blue between them, the middle open."""
    sz = 512
    x, y, r, th = disc(sz)
    a = (th + np.pi) / (2 * np.pi)
    rnd = np.random.RandomState(9)
    n = 120
    lit, wid, st = rnd.uniform(0, 1, n), rnd.uniform(0.3, 1.0, n), rnd.uniform(0.10, 0.5, n)
    p = a * n
    i = np.floor(p).astype(int) % n
    d = np.abs(p - np.floor(p) - 0.5) * 2
    ray = np.where(lit[i] > 0.42, np.clip((wid[i] - d) * 2.2, 0, 1), 0) * smooth(st[i], st[i] + 0.18, r)
    mist = 0.5 + 0.5 * noise2(np.cos(th) * 3 + 9, np.sin(th) * 3 + 9 + r * 2, 4, 3)
    q = np.clip(0.16 + 0.22 * mist + ray * (0.55 + 0.45 * lit[i]), 0, 1)
    rgb = ramp(q, [(0.0, (4, 8, 60)), (0.3, (16, 60, 210)), (0.6, (60, 170, 255)), (0.85, (200, 244, 255)), (1.0, (255, 255, 255))])
    save(rgb, smooth(0.10, 0.55, r) * (0.55 + 0.45 * ray), sz, sz, "sr_screenrays.png")


def star():
    """A flash of light with eight long thin rays."""
    sz = 256
    x, y, r, th = disc(sz)
    g = np.exp(-(r / 0.13) ** 2)
    for i, ln in enumerate((0.98, 0.62, 0.86, 0.55, 0.98, 0.66, 0.80, 0.58)):
        d = np.arctan2(np.sin(th - i * np.pi / 4 - 0.28), np.cos(th - i * np.pi / 4 - 0.28))
        u, v = r * np.cos(d), np.abs(r * np.sin(d))
        g = np.maximum(g, np.where((u > 0) & (np.cos(d) > 0), np.exp(-(v / (0.05 * np.clip(1 - u / ln, 0, 1) + 1e-4)) ** 2) * np.clip(1 - u / ln, 0, 1) ** 0.6, 0))
    g = np.clip(g, 0, 1)
    rgb = ramp(g, [(0.0, (16, 60, 255)), (0.4, (50, 160, 255)), (0.7, (170, 236, 255)), (1.0, (255, 255, 255))])
    save(rgb, smooth(0.02, 0.6, g), sz, sz, "sr_star8.png")


def gold():
    w, h = 128, 16
    u, v = strip(w, h)
    g = np.exp(-((v - 0.5) / 0.16) ** 2)
    rgb = ramp(g, [(0.0, (190, 70, 0)), (0.5, (255, 170, 40)), (1.0, (255, 250, 200))])
    save(rgb, np.clip(g * 1.3, 0, 1), w, h, "sr_gold.png")


if __name__ == "__main__":
    night()
    crater()
    burst("sr_burst.png", 3)
    burst("sr_burst_b.png", 18)
    screenrays()
    star()
    gold()
