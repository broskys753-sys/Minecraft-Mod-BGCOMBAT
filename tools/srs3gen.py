"""Textures of Seiran's ability 3 (client/fx/SrCompassFx.java, 0.69), drawn here from scratch after the look of the user's
fourth reference video: the circle of light that opens on the ground (0.70: a snow crystal after the user's
picture), its lines alone for the first instant, the night round it, the glowing hole the fist leaves, the rays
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


def seg(u, v, a, b):
    """Distance to the segment a-b."""
    ax, ay, dx, dy = a[0], a[1], b[0] - a[0], b[1] - a[1]
    k = np.clip(((u - ax) * dx + (v - ay) * dy) / (dx * dx + dy * dy), 0, 1)
    return np.hypot(u - ax - k * dx, v - ay - k * dy)


def circle(name, flash=False):
    """0.70, after the user's picture: a snow crystal of light. Six arms like fishbones, between them six hexagons with
    cracks inside, a stem to each from the middle and a small ring on its tip; white lines, cyan round them, a dark blue
    rim, on water lit from the middle that dies away outwards. flash = the lines alone, thick, for the first instant."""
    sz = 1024
    x, y, r, th = disc(sz)
    fold = lambda off: np.abs((th - off + np.pi / 6) % (np.pi / 3) - np.pi / 6)
    a, h = fold(np.pi / 2), fold(np.pi / 2 + np.pi / 6)
    u, v = r * np.cos(a), r * np.sin(a)          # along an arm
    p, q = r * np.cos(h), r * np.sin(h)          # along the line between two arms
    e = np.full_like(r, 9.0)                     # distance to the nearest line, less half its width
    add = lambda d, w: np.minimum(e, d - w)
    e = add(seg(u, v, (0.10, 0), (0.965, 0)), 0.0125)
    s60 = (np.cos(np.radians(52)), np.sin(np.radians(52)))
    for u0, ln, w in ((0.205, 0.070, 0.0065), (0.270, 0.105, 0.0070), (0.345, 0.130, 0.0070), (0.500, 0.085, 0.0065), (0.585, 0.140, 0.0075), (0.665, 0.215, 0.0080), (0.750, 0.200, 0.0075), (0.835, 0.130, 0.0070)):
        e = add(seg(u, v, (u0, 0), (u0 + ln * s60[0], ln * s60[1])), w)
    # short bars beside the tips
    e = add(seg(u, v, (0.885, 0.045), (0.955, 0.045)), 0.0065)
    e = add(seg(u, v, (0.43, 0.052), (0.49, 0.052)), 0.005)
    # the hexagon, a corner towards the middle
    c, size = 0.565, 0.135
    du, dv = np.abs(p - c), np.abs(q)
    hexd = np.maximum(dv, du * np.cos(np.pi / 6) + dv * 0.5) - size * np.cos(np.pi / 6)
    e = add(np.abs(hexd), 0.0075)
    e = add(seg(p, q, (0.115, 0), (c - size, 0)), 0.0075)
    e = add(seg(p, q, (c + size, 0), (0.775, 0)), 0.0075)
    e = add(np.abs(np.hypot(p - 0.812, q) - 0.034), 0.0075)
    e = add(np.hypot(p - 0.812, q), 0.008)
    e = add(np.abs(r - 0.100), 0.008)
    wob = 0.0035 * noise2(x * 22 + 40, y * 22 + 40, 7, 2)
    if flash:
        g = np.exp(-np.clip(e + wob - 0.004, 0, 9) / 0.016) + 0.7 * np.exp(-(r / 0.2) ** 2)
        g = np.clip(g, 0, 1)
        save(ramp(g, [(0.0, (20, 90, 255)), (0.5, (110, 214, 255)), (1.0, (255, 255, 255))]), g * smooth(1.0, 0.8, r), sz, sz, name)
        return
    e = e + wob
    # scratches in the hexagons, another sign in each (a broken net, thinned)
    net = cells(x + 0.02 * noise2(x * 14, y * 14, 5, 2), y, 760, 31)
    signs = smooth(0.011, 0.004, net) * smooth(-0.018, -0.032, hexd) * smooth(-0.30, -0.12, noise2(x * 11 + 60, y * 11 + 5, 14, 2))
    line = smooth(0.003, -0.002, e)
    worn = 0.5 + 0.5 * noise2(x * 30 + 9, y * 30 + 70, 19, 3)
    halo = np.exp(-np.clip(e, 0, 9) / 0.010)
    rim = smooth(0.004, 0.008, e) * smooth(0.026, 0.014, e)
    # the water: cyan in the middle, blue, then deep
    glow = np.exp(-(r / 0.42) ** 2)
    mist = 0.5 + 0.5 * noise2(x * 4 + 11, y * 4 + 3, 21, 3)
    base = np.clip(0.16 + 0.50 * glow + 0.22 * mist * (1 - 0.5 * r), 0, 0.74)
    k = base * (1 - 0.72 * rim) + 0.30 * np.exp(-np.clip(e - 0.02, 0, 9) / 0.03) * (1 - rim)
    k = np.maximum(k, 0.80 * signs)
    k = np.maximum(k, line * (0.86 + 0.14 * worn))
    rgb = ramp(np.clip(k, 0, 1), [(0.0, (2, 6, 60)), (0.22, (4, 30, 170)), (0.42, (0, 92, 246)), (0.62, (0, 186, 255)), (0.80, (96, 238, 255)), (0.92, (214, 252, 255)), (1.0, (255, 255, 255))])
    alpha = np.maximum(smooth(1.0, 0.55, r) * (0.62 + 0.30 * glow), np.maximum(line, 0.85 * np.maximum(rim, signs)) * smooth(1.0, 0.93, r))
    save(rgb, np.clip(alpha, 0, 1), sz, sz, name)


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
    circle("sr_compass.png")
    circle("sr_compass_hot.png", True)
    night()
    crater()
    burst("sr_burst.png", 3)
    burst("sr_burst_b.png", 18)
    screenrays()
    star()
    gold()
