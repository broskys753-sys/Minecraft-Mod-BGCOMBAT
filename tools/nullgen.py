"""0.84: Null's textures (client/fx/NullFx.java) and the icons of the character wheel, drawn here from scratch.
Run: python tools/nullgen.py   (needs numpy and pillow)
  null_aura    four frames (2 x 2) of the light crackling round a fist: hollow, a jagged white edge, a pale blue veil
  null_glow    a soft ball of light;  null_ring  a shock wave;  null_streak  a dry brush stroke;  null_sweep  the one behind a limb;  null_star  a burst of ink
  null_shard   one splinter of white, jagged like torn paper;  null_puff  dust;  null_bit  a crumb
  gui/character_seiran  the snow crystal of Seiran's ultimate;  gui/character_null  an eye with a sky in its iris;
  gui/character_default (0.85)  a block of grass in white outlines on green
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


def aura(seed):
    x, y = grid(256, 256)
    r, th = np.hypot(x, y), np.arctan2(y, x)
    cx, cy = np.cos(th), np.sin(th)
    # a squarish hollow shape, its edge torn by small teeth and a few longer tongues
    shape = 0.50 * (1 - 0.05 * np.cos(4 * th)) + 0.05 * noise(cx * 2 + 9, cy * 2 + 9, seed, 2)
    teeth = np.abs(noise(cx * 9 + 40, cy * 9 + 40, seed + 5, 2)) * 0.20 + np.maximum(0, noise(cx * 4 + 3, cy * 4 + 3, seed + 9, 1)) ** 2 * 0.40
    d = r - shape
    line = smooth(0.0, 0.02, teeth * 0.75 + 0.035 - d) * smooth(-0.09, -0.055, d + 0.035 * noise(x * 16, y * 16, seed + 2, 2))
    crack = smooth(0.10, 0.03, np.abs(noise(x * 7 + 20, y * 7 + 20, seed + 13, 2))) * smooth(0.0, -0.10, d) * smooth(-0.40, -0.12, d)
    halo = np.exp(-np.maximum(d - teeth * 0.5, 0) / 0.085) * smooth(1.0, 0.72, r)
    veil = smooth(0.02, -0.04, d)
    a = np.maximum.reduce([line, 0.75 * crack, 0.55 * halo, 0.50 * veil + 0.25 * veil * smooth(-0.3, 0.0, d)])
    white = np.clip(line * 1.0 + 0.6 * crack, 0, 1)
    return pack(mix((0.24, 0.78, 1.0), (0.90, 1.0, 1.0), white), a)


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


# ================================================================== the icons
def seg(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    t = np.clip(((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy), 0, 1)
    return np.hypot(px - ax - dx * t, py - ay - dy * t)


def hexa(x, y, s):
    x, y = np.abs(x), np.abs(y)
    return np.maximum(y, x * 0.8660254 + y * 0.5) - s * 0.8660254


def fold(x, y, off):
    a = np.arctan2(y, x) - off
    f = a - np.floor(a / (np.pi / 3) + 0.5) * np.pi / 3
    r = np.hypot(x, y)
    return r * np.cos(f), r * np.sin(f)


def crystal(x, y, bold):
    """The crystal of the ultimate's film (the same lines as crystal() in shaders/core/sr_ult.fsh), thicker for a small picture."""
    ux, uy = fold(x, y, np.pi / 2)
    vx, vy = fold(x, y, np.pi / 2 + np.pi / 6)
    m, n, r = np.abs(uy), np.abs(vy), np.hypot(x, y)
    wx, wy = 0.6018, 0.7986
    e = seg(ux, m, 0.085, 0, 0.745, 0) - 0.0125
    e = np.minimum(e, np.abs(hexa(ux - 0.825, uy, 0.080)) - 0.0062)
    e = np.minimum(e, seg(ux, m, 0.905, 0, 0.938, 0) - 0.0062)
    e = np.minimum(e, np.abs(np.hypot(ux - 0.960, uy) - 0.020) - 0.0055)
    for a, ln, w in ((0.150, 0.060, 0.0060), (0.205, 0.085, 0.0065), (0.265, 0.100, 0.0070), (0.390, 0.205, 0.0085), (0.465, 0.200, 0.0085), (0.540, 0.170, 0.0080), (0.615, 0.115, 0.0075)):
        e = np.minimum(e, seg(ux, m, a, 0, a + wx * ln, wy * ln) - w)
    e = np.minimum(e, seg(vx, n, 0.085, 0, 0.400, 0) - 0.0080)
    for a, ln in ((0.190, 0.070), (0.255, 0.080), (0.320, 0.070)):
        e = np.minimum(e, seg(vx, n, a, 0, a + wx * ln, wy * ln) - 0.0060)
    e = np.minimum(e, np.abs(hexa(vx - 0.485, vy, 0.085)) - 0.0062)
    e = np.minimum(e, seg(vx, n, 0.570, 0, 0.625, 0) - 0.0062)
    e = np.minimum(e, np.abs(np.hypot(vx - 0.647, vy) - 0.020) - 0.0055)
    e = np.minimum(e, np.abs(r - 0.085) - 0.0075)
    return e - bold


def icon_seiran():
    x, y = grid(256, 256, 4)
    e = crystal(x / 0.97, -y / 0.97, 0.0035)
    r = np.hypot(x, y)
    line = smooth(0.003, -0.003, e)
    near = np.exp(-np.maximum(e, 0) / 0.030)
    c = np.array([0.02, 0.55, 1.0]) * (near * 0.55 * smooth(1.05, 0.6, r))[..., None]  # (its light on the black)
    c = c * (1 - line[..., None]) + mix((0.30, 0.86, 1.0), (0.94, 1.0, 1.0), smooth(0.004, -0.010, e) * 0.8 + 0.2) * line[..., None]
    return pack(c, np.ones_like(r), 4)


def icon_null():
    x, y = grid(256, 256, 4)
    y = y - 0.02
    r, th = np.hypot(x, y), np.arctan2(y, x)
    cx, cy = np.cos(th), np.sin(th)
    # the opening between the lids: two arcs meeting in the corners
    upper = -0.70 * np.clip(1 - np.abs(x / 0.94) ** 2.1, 0, 1) ** 0.85 + 0.06 * x
    lower = 0.56 * np.clip(1 - np.abs(x / 0.94) ** 2.0, 0, 1) ** 0.95 + 0.06 * x
    d = np.minimum(y - upper, lower - y)  # (inside > 0)
    inside = smooth(-0.006, 0.006, d) * (np.abs(x) < 0.94)
    # the white, shaded under the lid
    c = mix((0.60, 0.70, 0.80), (0.97, 0.99, 1.0), smooth(0.0, 0.34, d))
    # the iris: a bright sky, deeper at the top, and clouds in it
    R = 0.58
    sky = mix((0.04, 0.42, 0.98), (0.42, 0.84, 1.0), smooth(-R, R * 0.8, y))
    # clouds heaped up from round puffs: {x, y of the flat base, size}
    cloud, shade = np.zeros_like(x), np.zeros_like(x)
    ragged = 0.030 * noise(x * 9 + 21, y * 9 + 4, 77, 4)
    for bx, by, sz in ((-0.34, 0.17, 0.95), (0.33, 0.33, 1.15), (0.36, -0.16, 0.80), (-0.16, -0.32, 0.62), (-0.08, 0.50, 1.0)):
        body = np.full_like(x, -1.0)
        for px, pr in ((-0.17, 0.055), (-0.09, 0.090), (0.0, 0.120), (0.095, 0.085), (0.17, 0.050)):
            body = np.maximum(body, pr * sz - np.hypot(x - bx - px * sz, y - by + 0.62 * pr * sz))
        body = np.minimum(body, (by + 0.030 * sz - y)) + ragged
        k = smooth(-0.004, 0.022, body)
        shade = np.maximum(shade, k * smooth(by - 0.09 * sz, by + 0.03 * sz, y))
        cloud = np.maximum(cloud, k)
    sky = sky * (1 - cloud[..., None]) + mix((1.0, 1.0, 1.0), (0.70, 0.87, 1.0), shade) * cloud[..., None]
    fib = noise(cx * 22 + 60, cy * 22 + 60, 5, 2)
    sky = sky * (1 + 0.10 * (fib * smooth(0.15, 0.45, r))[..., None])
    glowing = np.exp(-np.maximum(r - 0.19, 0) / 0.05) * 0.35
    sky = sky + glowing[..., None] * np.array([0.5, 0.8, 1.0])
    sky = sky * (1 - 0.72 * smooth(R - 0.085, R, r))[..., None]
    c = np.where((r < R)[..., None], sky, c)
    c = c * (1 - 0.35 * smooth(0.14, 0.0, y - upper) * (r < R))[..., None]
    # the pupil, a glint
    c = c * (1 - smooth(0.196, 0.184, r))[..., None]
    gl = smooth(0.070, 0.055, np.hypot(x + 0.165, y + 0.185))
    c = c * (1 - gl[..., None]) + gl[..., None]
    c = c * inside[..., None]
    # the rims of the lids in pale blue, lashes swept outwards
    rim = smooth(0.030, 0.012, np.abs(y - upper)) * smooth(0.95, 0.90, np.abs(x)) + 0.7 * smooth(0.018, 0.006, np.abs(y - lower)) * smooth(0.95, 0.86, np.abs(x))
    for i in range(9):
        x0 = -0.80 + 0.2 * i
        y0 = -0.70 * (1 - abs(x0 / 0.94) ** 2.1) ** 0.85 + 0.06 * x0
        s = np.clip((y0 - y) / 0.17, 0, 1)
        rim = np.maximum(rim, smooth(0.022 * (1 - s) + 0.002, 0.0, np.abs(x - x0 - 0.35 * x0 * s ** 1.4 * 0.45)) * (y < y0 + 0.01) * (s < 1))
    rim = np.clip(rim, 0, 1)
    c = c * (1 - rim[..., None]) + np.array([0.80, 0.93, 1.0]) * rim[..., None]
    halo = np.exp(-np.maximum(-d, 0) / 0.07) * (1 - inside) * (np.abs(x) < 1) * 0.28
    c = c + halo[..., None] * np.array([0.05, 0.40, 0.95])
    return pack(c, np.ones_like(r), 4)


def icon_default():
    """The block of Minecraft that is grass on top, seen from its corner, all in white lines on green."""
    x, y = grid(256, 256, 4)
    r = np.hypot(x, y)
    c = mix((0.36, 0.74, 0.25), (0.13, 0.42, 0.12), smooth(0.0, 1.05, np.hypot(x + 0.15, y + 0.25)))
    # the cube: its corners (y down)
    w, h, tall, cy = 0.60, 0.33, 0.64, -0.36
    top, lft, rgt, mid = (0, cy - h), (-w, cy), (w, cy), (0, cy + h)
    e = np.full_like(x, 9.0)

    def line(a, b, half):
        return seg(x, y, a[0], a[1], b[0], b[1]) - half

    dn = lambda p, k=1.0: (p[0], p[1] + tall * k)
    for a, b in ((top, lft), (lft, mid), (mid, rgt), (rgt, top), (lft, dn(lft)), (mid, dn(mid)), (rgt, dn(rgt)), (dn(lft), dn(mid)), (dn(mid), dn(rgt))):
        e = np.minimum(e, line(a, b, 0.024))
    # the grass hanging over the two sides, in steps as wide as pixels
    hang = (0.20, 0.34, 0.20, 0.42, 0.28, 0.20, 0.36, 0.24)
    for a, b, order in ((lft, mid, hang), (mid, rgt, hang[::-1])):
        p = lambda u, k: (a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u + tall * k)
        for i, k in enumerate(order):
            e = np.minimum(e, line(p(i / 8, k), p((i + 1) / 8, k), 0.013))
            if i:
                e = np.minimum(e, line(p(i / 8, order[i - 1]), p(i / 8, k), 0.013))
        # a few stones in the earth: small outlined tiles
        for u, k in ((0.20, 0.62), (0.58, 0.72), (0.76, 0.50)):
            q = (p(u, k), p(u + 0.125, k), p(u + 0.125, k + 0.13), p(u, k + 0.13))
            for i in range(4):
                e = np.minimum(e, line(q[i], q[(i + 1) % 4], 0.010))
    # tufts on the top: tiles lying in its plane
    t = lambda u, v: (top[0] + (rgt[0] - top[0]) * u + (lft[0] - top[0]) * v, top[1] + (rgt[1] - top[1]) * u + (lft[1] - top[1]) * v)
    for u, v in ((0.22, 0.28), (0.60, 0.20), (0.44, 0.60), (0.72, 0.66)):
        q = (t(u, v), t(u + 0.14, v), t(u + 0.14, v + 0.14), t(u, v + 0.14))
        for i in range(4):
            e = np.minimum(e, line(q[i], q[(i + 1) % 4], 0.010))
    k = smooth(0.004, -0.004, e)
    near = np.exp(-np.maximum(e, 0) / 0.05) * 0.22
    c = c * (1 - 0.35 * near[..., None])
    c = c * (1 - k[..., None]) + k[..., None]
    return pack(c, np.ones_like(r), 4)


# ============================================================================ 0.85: the film of the Z
def drops():
    """A torn drop with a hard edge, white (it is coloured when drawn)."""
    x, y = grid(64, 64)
    g = np.arctan2(y, x)
    r = np.hypot(x * 0.8, y * 1.25)
    edge = 0.60 + 0.07 * np.sin(g * 2 + 1) + 0.05 * np.sin(g * 3 + 0.4) + 0.03 * np.sin(g * 7)
    a = smooth(0.02, -0.02, r - edge)
    return pack(np.ones(x.shape + (3,)), a)


if __name__ == "__main__":
    save(drops(), "entity/null_drop")
    f = [aura(s) for s in (101, 202, 303, 404)]
    save(np.concatenate([np.concatenate(f[:2], 1), np.concatenate(f[2:], 1)], 0), "entity/null_aura")
    for name, fn in (("ring", ring), ("streak", streak), ("sweep", sweep), ("star", star), ("shard", shard), ("puff", puff), ("bit", bit), ("glow", glow)):
        save(fn(), "entity/null_" + name)
    save(icon_seiran(), "gui/character_seiran")
    save(icon_null(), "gui/character_null")
    save(icon_default(), "gui/character_default")
