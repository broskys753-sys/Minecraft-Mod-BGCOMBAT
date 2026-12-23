"""0.102: the painted effects of Seiran's Z (client/fx/SrPaintFx), drawn here from scratch, one drawing for each frame of the user's
video: flat cyan bodies torn by the hairs of the brush, ultramarine tears, black dry hairs towards the tail, a violet light round them.
Every sheet is a column (strokes) or a grid of drawings; the colours are premultiplied, so the light round the bodies adds up.
Run: python tools/srpaintgen.py [name...]   (needs numpy and pillow)
"""
import sys

import numpy as np
from PIL import Image, ImageFilter

OUT = "src/main/resources/assets/bgblades/textures/entity/"
SS = 2


def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1)
    return t * t * (3 - 2 * t)


def noise(x, y, seed, octaves=3):
    """Smooth noise, 0..1."""
    x, y = np.broadcast_arrays(np.asarray(x, float), np.asarray(y, float))
    out, amp, tot = 0.0, 1.0, 0.0
    for o in range(octaves):
        tab = np.random.RandomState(seed * 7 + 31 * o).uniform(0, 1, (256, 256))
        i, j = np.floor(x).astype(int), np.floor(y).astype(int)
        f, g = x - i, y - j
        f, g = f * f * (3 - 2 * f), g * g * (3 - 2 * g)
        a = tab[j % 256, i % 256] * (1 - f) + tab[j % 256, (i + 1) % 256] * f
        b = tab[(j + 1) % 256, i % 256] * (1 - f) + tab[(j + 1) % 256, (i + 1) % 256] * f
        out = out + amp * (a * (1 - g) + b * g)
        tot += amp
        amp *= 0.5
        x, y = x * 2.03 + 5.3, y * 2.07 + 9.1
    return out / tot


# how deep in the paint -> colour, in steps with short passages (it is drawn, not lit)
STEPS = [(0.00, (0.13, 0.05, 0.80)), (0.16, (0.12, 0.14, 0.95)), (0.30, (0.08, 0.42, 1.00)), (0.44, (0.16, 0.74, 1.00)), (0.60, (0.33, 0.93, 1.00)), (0.98, (0.62, 0.99, 1.00))]


def paint(d):
    """d < 0: nothing. Returns premultiplied rgb, alpha."""
    col = np.zeros(d.shape + (3,)) + np.array(STEPS[0][1])
    for q, c in STEPS[1:]:
        col += (np.array(c) - col) * smooth(q - 0.035, q + 0.035, d)[..., None]
    a = smooth(0.0, 0.03, d)
    return col * a[..., None], a


def shrink(im, w, h):
    return im.reshape(h, SS, w, SS, -1).mean((1, 3))


def blur(a, r):
    big = Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8))
    return np.asarray(big.filter(ImageFilter.GaussianBlur(r)), float) / 255


def lit(rgb, a, r, k=0.75, col=(0.30, 0.16, 1.0)):
    """The violet light round the paint: colour without cover."""
    g = 0.6 * blur(a, r) + 0.4 * blur(a, r * 2.6)
    # nothing may reach the edge of the drawing
    h, w = a.shape
    y, x = np.mgrid[0:h, 0:w]
    m = max(3, r * 1.3)
    g = g * smooth(0, m, np.minimum(y, h - 1 - y)) * smooth(0, m, np.minimum(x, w - 1 - x))
    g = g * (1 - a) * k
    return rgb + g[..., None] * np.array(col), np.clip(a + 0.30 * g, 0, 1)


def save(frames, cols, name):
    h, w, _ = frames[0].shape
    rows = -(-len(frames) // cols)
    S = np.zeros((rows * h, cols * w, 4))
    for k, f in enumerate(frames):
        S[k // cols * h:(k // cols + 1) * h, k % cols * w:(k % cols + 1) * w] = f
    Image.fromarray((np.clip(S, 0, 1) * 255 + 0.5).astype(np.uint8), "RGBA").save(OUT + name + ".png", optimize=True)
    print(name, S.shape, len(frames))


# ------------------------------------------------------------------ the haze a stroke leaves: smoke drawn in violet lines
def haze(u, v, seed, k, stretch=5.0):
    """k 0..1 how far gone."""
    wx = noise(u * 3, v * 2.0, seed + 1) - 0.5
    wy = noise(u * 3 + 7, v * 2.0, seed + 2) - 0.5
    x, y = u * stretch + 1.5 * wx, v * 2.1 + 1.3 * wy + 0.5 * k
    line = 1 - np.abs(noise(x, y, seed + 3, 2) * 2 - 1) * 2.4
    fine = 1 - np.abs(noise(x * 1.7, y * 2.1, seed + 4, 2) * 2 - 1) * 4.0
    soft = noise(x * 0.8, y * 0.9, seed + 5)
    q = 0.45 * np.clip(line, 0, 1) ** 1.5 + 0.35 * np.clip(fine, 0, 1) ** 2 + 0.42 * smooth(0.38, 0.75, soft)
    edge = smooth(0.92, 0.45, np.abs(v)) * smooth(0.0, 0.12, u) * smooth(1.0, 0.86, u)
    hole = smooth(0.15 + 0.55 * k, 0.55 + 0.45 * k, noise(u * 4, v * 1.6, seed + 6))
    return np.clip(q * edge * hole, 0, 1)


def smoke(q, al):
    col = np.array((0.36, 0.22, 1.0)) + (np.array((0.34, 0.45, 1.0)) - np.array((0.36, 0.22, 1.0))) * smooth(0.45, 0.95, q)[..., None]
    a = np.clip(q * al, 0, 1)
    return col * a[..., None], a * 0.62


def over(top, bot):
    return top[0] + bot[0] * (1 - top[1][..., None]), top[1] + bot[1] * (1 - top[1])


# ------------------------------------------------------------------ a stroke of the brush: u 0 the tail .. 1 the head, v across
def stroke(name, seed, w=1024, h=176, tail=1.35, black=1.0):
    """Ten drawings: 0-1 whole, 2-4 the tail eaten towards the head, 5-6 the last hairs of the head, and under them, then alone, the haze."""
    u, v = np.meshgrid((np.arange(w * SS) + 0.5) / (w * SS), (np.arange(h * SS) + 0.5) / (h * SS) * 2 - 1)
    # the hairs: very long along, thin across, fanning out with the width
    half = 0.045 + 0.535 * np.clip(u / 0.86, 0, 1) ** tail
    q = v / half
    hair = noise(u * 5 + 3, q * 5.0, seed, 2)
    fine = noise(u * 9, q * 15.0, seed + 11, 2)
    broad = noise(u * 2.2, q * 1.7, seed + 12, 2)
    frames = []
    erode = [0, 0.03, 0.20, 0.42, 0.62, 0.80, 0.88]
    thin = [0, 0, 0.10, 0.22, 0.40, 0.62, 0.85]
    for f in range(10):
        smk = smoke(haze(u, v, seed + 40 + f // 2 * 3, max(0, (f - 4) / 6)), [0.12, 0.15, 0.3, 0.45, 0.7, 0.9, 1.0, 0.85, 0.6, 0.32][f])
        if f < 7:
            # every hair stops where it likes at the head, starts where it likes at the tail
            end = 0.985 - 0.17 * noise(q * 7.0 + 40, f // 2, seed + 13, 2) - 0.07 * np.abs(q) ** 2
            start = erode[f] + 0.30 * erode[f] * (noise(q * 6.0, f // 2 + 9, seed + 14, 2) - 0.2)
            d = 1.02 - np.abs(q) ** 3.0 * 0.95 + (0.62 + 0.5 * np.abs(q)) * (hair - 0.5) + (0.24 + 0.45 * np.abs(q)) * (fine - 0.5) + 0.35 * (broad - 0.5)
            # toward the tail the paint runs out: blue, and dry
            d -= 0.95 * smooth(0.25, -0.85, q) * smooth(0.80, 0.12, u) * (0.45 + 0.9 * hair)
            # tears inside the body
            d -= 0.80 * smooth(0.57, 0.67, noise(u * 3.2 + 20, q * 3.6, seed + 16, 3)) * smooth(0.95, 0.60, u)
            d -= 0.62 * smooth(0.42, 0.0, u) * (0.4 + 1.1 * fine) + thin[f] * (0.35 + 0.9 * hair)
            d -= 1.6 * smooth(-0.020, 0.030, u - end) + 1.5 * smooth(0.10, -0.02, u - start) * (f > 1)
            d = np.where(np.abs(q) > 1.25, -1, d)
            # teeth at the head: the paint thickens before it breaks
            rgb, a = paint(d)
            # the black hairs on the inner side, near the tail
            dry = smooth(0.40, 0.54, noise(u * 3.0, q * 8.0, seed + 15, 2)) * smooth(0.02, 0.10, u) * smooth(0.62, 0.22, u) * smooth(1.35, 0.7, np.abs(q + 0.95)) * black * (1 - thin[f] * 1.5 if f < 4 else 0)
            dry = np.clip(dry, 0, 1) * (d < 0.42)
            rgb, a = over((np.array((0.03, 0.01, 0.22)) * dry[..., None], dry * 0.92), (rgb, a))
            rgb, a = over((rgb, a), smk)
        else:
            rgb, a = smk
        im = shrink(np.concatenate([rgb, a[..., None]], -1), w, h)
        rgb, a = lit(im[..., :3], im[..., 3], 7, 0.9 if f < 7 else 0.5)
        frames.append(np.concatenate([rgb, a[..., None]], -1))
    save(frames, 1, name)


# ------------------------------------------------------------------ splinters
def field(n):
    x, y = np.meshgrid((np.arange(n * SS) + 0.5) / (n * SS) * 2 - 1, (np.arange(n * SS) + 0.5) / (n * SS) * 2 - 1)
    return x, -y


def shard(D, x, y, ang, r0, r1, w, rnd, belly=0.35, jag=0.25, cx=0.0, cy=0.0):
    """A feather of paint from r0 to r1 along 'ang', widest at 'belly' of its length, its sides torn; kept where it is the deepest."""
    c, s = np.cos(ang), np.sin(ang)
    X, Y = x - cx, y - cy
    a, b = X * c + Y * s, -X * s + Y * c
    k = (a - r0) / (r1 - r0)
    m = (k > 0) & (k < 1) & (np.abs(b) < w * 1.6)
    if not m.any():
        return
    k, b = k[m], b[m]
    prof = np.where(k < belly, (k / belly) ** 0.6, ((1 - k) / (1 - belly)) ** 0.9)
    p = rnd.randint(0, 9999)
    # teeth pointing back from the tip, a different row on each side
    saw = ((k * (r1 - r0) / 0.07 + (b > 0) * 0.37 + p) % 1) * jag
    half = w * prof * (1 - saw)
    d = (1 - np.abs(b) / np.maximum(half, 1e-4)) * np.minimum(1, half / 0.018) * 0.95
    d = np.where(d > 0, 0.05 + d * 1.1 + 0.25 * (noise(k * 3, b / w * 5, p % 200, 2) - 0.5), -1)
    D[m] = np.maximum(D[m], d)


def needle(x, y, ang, r0, r1, w, cx=0.0, cy=0.0):
    c, s = np.cos(ang), np.sin(ang)
    X, Y = x - cx, y - cy
    a, b = X * c + Y * s, -X * s + Y * c
    k = np.clip((a - r0) / (r1 - r0), 0, 1)
    return smooth(1.0, 0.25, np.abs(b) / (w * np.sin(np.pi * k ** 0.8) + 1e-5)) * ((k > 0) & (k < 1))


def ndl(q):
    """Violet needles with a light heart."""
    q = np.clip(q, 0, 1)
    return (np.array((0.42, 0.20, 1.0)) * (0.9 * q)[..., None] + np.array((0.25, 0.45, 0.1)) * (q ** 4)[..., None]), q * 0.65


def finish(rgb, a, n, r, k):
    im = shrink(np.concatenate([rgb, a[..., None]], -1), n, n)
    rgb, a = lit(im[..., :3], im[..., 3], r, k)
    return np.concatenate([rgb, a[..., None]], -1)


def ink(x, y, seed, k, rad=0.62):
    """The black blots thrown out behind a blow."""
    r, th = np.hypot(x, y), np.arctan2(y, x)
    c, s = np.cos(th), np.sin(th)
    torn = noise(c * 2.6 + 9, s * 2.6 + 9, seed, 3)
    fr = noise(c * 11 + 20, s * 11 + 20 + r * 2, seed + 1, 2)
    blot = noise(x * 3.2, y * 3.2, seed + 2, 3)
    edge = rad * (0.62 + 0.75 * torn) + 0.10 * (fr - 0.5) - 0.12 * k
    a = smooth(0.0, 0.05, edge - r) * smooth(0.42 + 0.22 * k, 0.50 + 0.22 * k, blot + 0.12 * (fr - 0.5))
    return np.array((0.03, 0.02, 0.20)) * a[..., None], a * 0.93


def star(name, seed, n=320, big=False):
    """Six drawings of a blow landing. small: a white cross in a torn blue splash with long violet needles; big: a wide ragged cyan burst."""
    x, y = field(n)
    r, th = np.hypot(x, y), np.arctan2(y, x)
    frames = []
    size = [0.92, 1.0, 1.0, 1.05, 1.12, 1.2]
    for f in range(6):
        rnd = np.random.RandomState(seed + f // 2 * 5)
        D = np.full(x.shape, -1.0)
        gone = [0, 0, 0.15, 0.45, 0.72, 0.9][f]
        m = 70 if big else 46
        lo, hi = (0.22, 0.95) if big else (0.16, 0.66)
        for i in range(m):
            g = 2 * np.pi * (i + rnd.uniform(-0.45, 0.45)) / m
            L = (lo + (hi - lo) * rnd.uniform() ** 1.8) * size[f]
            if rnd.uniform() < gone * 0.8:
                continue
            r0 = (0.0 if f < 2 else L * (0.20 + 0.45 * gone)) + rnd.uniform(0, 0.03)
            shard(D, x, y, g, r0, max(L, r0 + 0.05), rnd.uniform(0.018, 0.070) * (1.35 if big else 1.0) * (1 - 0.75 * gone), rnd, rnd.uniform(0.2, 0.5))
        if f < 3:
            # the heart
            core = (0.24 if big else 0.13) * (1 - 0.35 * (f == 2))
            wob = core * (0.75 + 0.7 * noise(np.cos(th) * 3 + 5, np.sin(th) * 3 + 5, seed + 60 + f, 2))
            D = np.maximum(D, np.where(r < wob, 0.35 + 0.8 * (1 - r / wob), -1))
        rgb, a = paint(D)
        if f < 4:
            q = np.zeros(x.shape)
            for i in range(80 if big else 54):
                g = 2 * np.pi * rnd.uniform()
                L = rnd.uniform(0.45, 0.98)
                q = np.maximum(q, needle(x, y, g, 0.12 + 0.35 * f / 3 + rnd.uniform(0, 0.15), L, rnd.uniform(0.005, 0.014)))
            rgb, a = over((rgb, a), ndl(q * [1, 1, 0.8, 0.45][f]))
        if 1 <= f <= 4:
            rgb, a = over((rgb, a), ink(x + 0.22, y - 0.20, seed + 80 + f // 2, (f - 1) / 3, 0.60 if big else 0.44))
        if f < 3:
            # the white cross
            c = (0.22 if big else 0.22) * [0.9, 1.0, 0.7][f]
            tw = 0.10
            X, Y = x * np.cos(tw) + y * np.sin(tw), -x * np.sin(tw) + y * np.cos(tw)
            cross = np.maximum(np.exp(-np.abs(Y) / (0.020 * c / 0.3)) * smooth(c, 0, np.abs(X)), np.exp(-np.abs(X) / (0.020 * c / 0.3)) * smooth(c, 0, np.abs(Y)))
            w = np.clip(cross * 1.2 + np.exp(-(r / (0.30 * c)) ** 2), 0, 1)
            rgb, a = rgb + (1 - rgb) * w[..., None], np.maximum(a, w)
        frames.append(finish(rgb, a, n, 9, [1.0, 1.0, 0.85, 0.6, 0.4, 0.25][f]))
    save(frames, 3, name)


def fan(name, seed, spread, n=384, thin=1.0, off=0.10):
    """Eight drawings: feathers of paint thrown up from the middle of the bottom edge, whole for three, then torn into dashes that fly on."""
    x, y = field(n)
    Y = y + 1  # the root
    frames = []
    for f in range(8):
        rnd = np.random.RandomState(seed)
        D = np.full(x.shape, -1.0)
        q = np.zeros(x.shape)
        go = max(0, f - 2) / 5
        for i in range(38):
            g = np.pi / 2 + spread * rnd.uniform(-1, 1) * (0.55 + 0.45 * rnd.uniform())
            L = rnd.uniform(0.7, 1.85) * (1 - 0.35 * abs(g - np.pi / 2) / max(spread, 0.1)) * [0.75, 0.95, 1.0, 1.02, 1.05, 1.05, 1.05, 1.05][f]
            w = rnd.uniform(0.030, 0.115) * thin
            keep = rnd.uniform()
            if f < 3:
                shard(D, x, Y, g, rnd.uniform(0, off), L, w, rnd, rnd.uniform(0.15, 0.4), 0.35)
                # come off it already
                if i % 2 == 0:
                    a0 = L * rnd.uniform(0.75, 1.0)
                    shard(D, x, Y, g + rnd.uniform(-0.12, 0.12), a0, min(1.95, a0 + 0.28), w * 0.55, rnd, 0.35, 0.3)
            elif keep > go * 0.85:
                a0 = L * (0.35 + 0.75 * go) + 0.1
                shard(D, x, Y, g, a0, min(1.97, a0 + L * 0.55 * (1 - 0.4 * go)), w * 0.50 * (1 - 0.7 * go), rnd, 0.35, 0.3)
        for i in range(46):
            g = np.pi / 2 + spread * 1.15 * rnd.uniform(-1, 1)
            a0 = rnd.uniform(0.25, 1.3) + 0.5 * go
            al = min(1, 0.35 + 0.3 * f) * (1 - go) ** 0.7
            q = np.maximum(q, al * needle(x, Y, g, a0, min(1.96, a0 + rnd.uniform(0.18, 0.55)), rnd.uniform(0.005, 0.011)))
        rgb, a = paint(D)
        rgb, a = over((rgb, a), ndl(q))
        frames.append(finish(rgb, a, n, 8, 1.0 - 0.8 * go))
    save(frames, 4, name)


def rush(name, seed, w=640, h=208):
    """Five drawings of a fist of the flurry: a sheaf of torn streaks (u 0 behind .. 1 in front), a round bubble with a star at its head."""
    u, v = np.meshgrid((np.arange(w * SS) + 0.5) / (w * SS), (np.arange(h * SS) + 0.5) / (h * SS) * 2 - 1)
    X = u * w / h * 2
    head = w / h * 2 - 0.95
    frames = []
    for f in range(5):
        s = seed + f * 17
        lane = noise(v * 7 + 3, 0.5, s, 2)
        start = 0.62 * lane + 0.40 * np.abs(v) ** 1.5 - 0.08 + [0, 0, 0.08, 0.28, 0.5][f]
        end = 0.90 - 0.22 * noise(v * 9 + 60, 0.5, s + 1, 2) - 0.10 * v * v
        hair, fine = noise(u * 5, v * 13, s + 2, 2), noise(u * 9, v * 34, s + 3, 2)
        d = 0.80 - 0.75 * np.abs(v / 0.80) ** 3 + 0.95 * (hair - 0.5) + 0.8 * (fine - 0.5) - [0, 0, 0.12, 0.35, 0.6][f]
        d -= 0.55 * smooth(0.40, 0.0, u - start) + 1.6 * smooth(0.03, -0.01, u - start) + 1.5 * smooth(-0.01, 0.03, u - end)
        d = np.where(np.abs(v) > 0.88, -1, d)
        rgb, a = paint(d)
        r, th = np.hypot(X - head, v), np.arctan2(v, X - head)
        if f < 3:
            # the bubble of light
            ring = np.exp(-((r - 0.72) / 0.05) ** 2) * 0.8 + smooth(0.74, 0.2, r) * 0.35 * (r < 0.74)
            bub = np.array((0.20, 0.42, 1.0)) * ring[..., None]
            D = np.full(u.shape, -1.0)
            rnd = np.random.RandomState(s)
            for i in range(20):
                L = rnd.uniform(0.25, 0.66)
                shard(D, X, v, 2 * np.pi * (i + rnd.uniform(-.4, .4)) / 20, 0.0, L, rnd.uniform(0.03, 0.07), rnd, 0.3, 0.25, head, 0.0)
            t = paint(np.where(D > 0, D + 0.25, D))
            rgb, a = over(t, (rgb, a))
            rgb = rgb + bub * (1 - a * 0.7)[..., None]
            a = np.maximum(a, ring * 0.35)
            k = np.clip(np.exp(-(r / 0.10) ** 2) + np.exp(-np.abs(v) / 0.02) * smooth(0.45, 0, np.abs(X - head)) + np.exp(-np.abs(X - head) / 0.02) * smooth(0.45, 0, np.abs(v)), 0, 1)
            rgb, a = rgb + (1 - rgb) * k[..., None], np.maximum(a, k)
        im = shrink(np.concatenate([rgb, a[..., None]], -1), w, h)
        rgb, a = lit(im[..., :3], im[..., 3], 7, [1, 1, 0.9, 0.6, 0.35][f])
        frames.append(np.concatenate([rgb, a[..., None]], -1))
    save(frames, 1, name)


def tongue(name, seed, w=640, h=224):
    """Six drawings of what blows out behind the target: a soft cyan tongue in long curling threads (u 0 the root)."""
    u, v = np.meshgrid((np.arange(w * SS) + 0.5) / (w * SS), (np.arange(h * SS) + 0.5) / (h * SS) * 2 - 1)
    frames = []
    for f in range(6):
        k = f / 5
        bend = 0.40 * np.sin(u * 4.2 + 0.5 * k + seed) * u + 0.35 * (noise(u * 3, k * 0.5, seed + 1) - 0.5) * u
        q = (v - bend) / (0.16 + 0.52 * u ** 0.8)
        thr = noise(u * 4 - 0.6 * k, q * 5 + 2.0 * (noise(u * 3, q * 1.4, seed + 2) - 0.5), seed + 3, 2)
        line = np.clip(1 - np.abs(thr * 2 - 1) * 3.2, 0, 1)
        body = smooth(1.05, 0.5, np.abs(q)) * smooth(1.05, 0.6, u + 0.25 * thr) * smooth(0.0, 0.05 + 0.4 * k, u)
        m = np.clip(1.25 * body * (0.75 * smooth(0.30, 0.6, thr) + 0.9 * line), 0, 1) * (1 - 0.75 * k)
        t = smooth(0.25, 0.85, m)[..., None]
        col = np.array((0.24, 0.20, 1.0)) * (1 - t) + np.array((0.30, 0.86, 1.0)) * t
        im = shrink(np.concatenate([col * m[..., None], m[..., None] * 0.7], -1), w, h)
        rgb, a = lit(im[..., :3], im[..., 3], 8, 0.8 * (1 - 0.6 * k))
        frames.append(np.concatenate([rgb, a[..., None]], -1))
    save(frames, 1, name)


def dust(name, seed, w=512, h=192):
    """Six drawings of the earth torn up in a row of pale spikes leaning back (to the left), then only dust."""
    x, y = np.meshgrid((np.arange(w * SS) + 0.5) / (w * SS) * 2 * w / h, 1 - (np.arange(h * SS) + 0.5) / (h * SS))
    y = y * 2
    W = 2 * w / h
    frames = []
    for f in range(6):
        rnd = np.random.RandomState(seed)
        D = np.full(x.shape, -1.0)
        for i in range(30):
            c = rnd.uniform(0.35, W - 0.25)
            tall = (0.60 + 1.25 * np.sin(np.pi * min(1, c / W * 1.1)) * rnd.uniform(0.4, 1)) * [0.6, 1.0, 1.08, 1.1, 1.1, 1.1][f]
            shard(D, x, y, np.pi / 2 + rnd.uniform(0.15, 0.75), 0.0, tall, rnd.uniform(0.12, 0.26), rnd, 0.12, 0.3, c, 0.02)
        k = max(0, f - 2) / 3
        hole = smooth(0.25 + 0.5 * k, 0.45 + 0.5 * k, noise(x * 2.2, y * 2.2, seed + 3)) if f > 2 else 1.0
        t = smooth(0.15, 0.8, D + 0.5 * (noise(x * 5, y * 5, seed + 4) - 0.5))[..., None]
        col = np.array((0.42, 0.33, 0.30)) * (1 - t) + np.array((0.95, 0.90, 0.84)) * t
        a = smooth(0, 0.30, D) * hole * [0.85, 0.85, 0.75, 0.55, 0.35, 0.15][f]
        puff = smooth(0.40, 0.75, noise(x * 1.6, y * 1.9, seed + 5)) * smooth(1.2, 0.1, y) * smooth(0, 0.5, x) * smooth(0, 0.5, W - x) * 0.4 * (1 - 0.5 * k)
        a2 = a + puff * (1 - a)
        rgb = col * a[..., None] + np.array((0.62, 0.52, 0.46)) * (puff * (1 - a))[..., None]
        frames.append(shrink(np.concatenate([rgb, a2[..., None]], -1), w, h))
    save(frames, 1, name)


def wind(name, seed, w=1024, h=128):
    """Six drawings of a ring of air: wide pale brush hairs, half seen through."""
    u, v = np.meshgrid((np.arange(w * SS) + 0.5) / (w * SS), (np.arange(h * SS) + 0.5) / (h * SS) * 2 - 1)
    frames = []
    for f in range(6):
        k = f / 5
        half = 0.12 + 0.72 * np.sin(np.pi * np.clip(u, 0, 1) ** 0.8) ** 0.8
        q = v / half
        hair, fine = noise(u * 3, q * 6, seed, 2), noise(u * 5, q * 18, seed + 1, 2)
        a = smooth(1.0, 0.85, np.abs(q) + 0.35 * (fine - 0.5)) * smooth(0.28 + 0.45 * k, 0.50 + 0.45 * k, 0.6 * hair + 0.4 * fine + 0.12) * smooth(0, 0.1, u) * smooth(1, 0.9, u) * 0.62 * (1 - 0.6 * k)
        col = 0.62 + 0.34 * smooth(0.4, 0.7, fine)
        frames.append(shrink(np.stack([col * a, col * a, (col * 0.98) * a, a], -1), w, h))
    save(frames, 1, name)


def glow(name, n=128):
    x, y = field(n)
    g = np.clip(1 - np.hypot(x, y), 0, 1) ** 2.2
    save([shrink(np.stack([0.26 * g, 0.18 * g, 1.0 * g, 0.12 * g], -1), n, n)], 1, name)


ALL = {
    "sr_p_stroke_a": lambda n: stroke(n, 3), "sr_p_stroke_b": lambda n: stroke(n, 58), "sr_p_stroke_c": lambda n: stroke(n, 91, tail=0.75, black=0.4),
    "sr_p_star": lambda n: star(n, 5), "sr_p_star_b": lambda n: star(n, 71), "sr_p_nova": lambda n: star(n, 21, 448, True), "sr_p_nova_b": lambda n: star(n, 34, 448, True),
    "sr_p_fan": lambda n: fan(n, 8, 0.62), "sr_p_spray": lambda n: fan(n, 44, 0.95, thin=0.72, off=0.75), "sr_p_rush": lambda n: rush(n, 12), "sr_p_rush_b": lambda n: rush(n, 300),
    "sr_p_tongue": lambda n: tongue(n, 6), "sr_p_dust": lambda n: dust(n, 9), "sr_p_wind": lambda n: wind(n, 14), "sr_p_glow": glow,
}

if __name__ == "__main__":
    for k in sys.argv[1:] or ALL:
        ALL[k](k)
