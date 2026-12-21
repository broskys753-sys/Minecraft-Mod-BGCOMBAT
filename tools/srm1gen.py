"""Textures of Seiran's M1s (client/fx/SrM1Fx.java, 0.67), drawn here from scratch after the look of the user's second
reference video: white-hot bursts of cyan crystal that open into a hollow corona, thin brushed rings, white ink.
Run: python tools/srm1gen.py   (needs numpy and pillow)
"""
import numpy as np
from srcombogen import smooth, noise1, noise2, save, strip, disc

ICE = [(0.00, (20, 96, 150)), (0.10, (34, 150, 205)), (0.24, (66, 212, 244)), (0.45, (140, 244, 255)), (0.75, (222, 255, 255)), (1.0, (255, 255, 255))]


def ice(q):
    xs = [p[0] for p in ICE]
    return np.stack([np.interp(q, xs, [p[1][c] for p in ICE]) for c in range(3)], -1)


def _splinters(r, th, rnd, n, r0, r1, wd, peak):
    """n long crystals pointing outwards, from r0 to r1 (ranges), fattest at 'peak' of their length."""
    q = np.full_like(r, -1.0)
    for i in range(n):
        a0 = (i + rnd.uniform(-0.48, 0.48)) * 2 * np.pi / n
        a, b, w = rnd.uniform(*r0), rnd.uniform(*r1), rnd.uniform(*wd)
        d = np.arctan2(np.sin(th - a0), np.cos(th - a0))
        s = (r * np.cos(d) - a) / (b - a)
        prof = w * np.clip(s / peak, 0, 1) ** 0.8 * np.clip((1 - s) / (1 - peak), 0, 1)
        q = np.maximum(q, np.where((s > 0) & (s < 1) & (np.cos(d) > 0), (prof - np.abs(np.sin(d)) * r) / 0.05, -1))
    return q


def blaze(name, seed):
    """The flash of a hit: a white mass bristling with crystals."""
    sz = 256
    x, y, r, th = disc(sz)
    rnd = np.random.RandomState(seed)
    q = _splinters(r, th, rnd, 30, (0.0, 0.15), (0.55, 0.99), (0.05, 0.12), 0.45)
    body = (0.46 * (1 + 0.22 * noise1((th + np.pi) * 6, seed + 3)) - r) * 5
    q = np.maximum(q, body)
    tone = np.clip(0.20 + 0.40 * q + 0.95 * np.clip(0.72 - r, 0, 1) - 0.18 * smooth(0.1, 0.6, noise2(x * 7 + 9, y * 7 + 9, seed, 2)) * smooth(0.35, 0.7, r), 0, 1)
    save(ice(tone), smooth(0.0, 0.12, q), sz, sz, name)


def corona(name, seed, n=30, black=True):
    """What the flash opens into: crystals standing on a circle, white teeth inside, splashes of black between them."""
    sz = 256
    x, y, r, th = disc(sz)
    rnd = np.random.RandomState(seed)
    a = th + np.pi
    q = np.maximum(_splinters(r, th, rnd, n, (0.42, 0.60), (0.74, 0.99), (0.05, 0.11), 0.30),
                   _splinters(r, th, rnd, n * 2, (0.50, 0.64), (0.66, 0.88), (0.03, 0.06), 0.25))
    # some of the ring missing, so it never looks like a wheel
    q = q - 1.5 * smooth(0.22, 0.55, noise1(a * 1.6, seed + 5, 2))
    teeth = _splinters(1.16 - r, th + 0.07, rnd, n, (0.36, 0.50), (0.58, 0.74), (0.03, 0.07), 0.15)
    teeth = teeth - 1.3 * smooth(-0.1, 0.3, noise1(a * 2.3, seed + 8, 2))
    ink = _splinters(r, th + 0.11, rnd, n // 2, (0.40, 0.55), (0.66, 0.92), (0.03, 0.09), 0.5) - 0.8 * smooth(-0.15, 0.3, noise1(a * 2.1, seed + 7, 2))
    tone = np.clip(0.16 + 0.32 * q + 0.9 * np.clip(0.80 - r, 0, 1) * 1.2, 0, 1)
    rgb, al = ice(tone), smooth(0.0, 0.15, q)
    w = smooth(0.0, 0.2, teeth)[..., None]
    rgb = rgb * (1 - w) + np.array([250, 255, 255]) * w
    al = np.maximum(al, w[..., 0])
    # a breath of blue on the air along the ring
    mist = np.exp(-((r - 0.74) / 0.13) ** 2) * (0.45 + 0.35 * noise2(x * 4 + 9, y * 4 + 9, seed + 2, 2)) * (1 - al) * (1 - smooth(0.25, 0.6, noise1(a * 1.6, seed + 5, 2)))
    rgb = (rgb * al[..., None] + np.array([52, 176, 226]) * mist[..., None]) / np.maximum(al + mist, 1e-3)[..., None]
    al = al + mist
    if black:
        k = smooth(0.0, 0.2, ink) * (1 - al) * 0.9
        rgb = (rgb * al[..., None] + np.array([4, 8, 20]) * k[..., None]) / np.maximum(al + k, 1e-3)[..., None]
        al = al + k
    save(rgb, al, sz, sz, name)


def swirl(name, seed, rings):
    """Thin rings of the brush one round the other, none of them closed."""
    sz = 256
    x, y, r, th = disc(sz)
    rnd = np.random.RandomState(seed)
    a = th + np.pi
    al = np.zeros_like(r)
    hot = np.zeros_like(r)
    for i in range(rings):
        rad = 0.36 + 0.58 * (i + rnd.uniform(0, 0.6)) / rings
        ox, oy = rnd.uniform(-0.045, 0.045, 2)
        rr = np.hypot(x - ox, y - oy)
        ph = rnd.uniform(0, 2 * np.pi)
        arc = np.clip((1 + np.cos(th - ph)) * 0.5, 0, 1)
        w = rnd.uniform(0.008, 0.036) * (0.25 + arc) * (1 + 0.3 * noise1(a * 20, seed + i, 2))
        cov = smooth(0.12, 0.45, arc) * (1 - 0.8 * smooth(0.15, 0.5, noise2(a * 3, rr * 60, seed + 50 + i, 2)))
        k = np.exp(-((rr - rad) / np.maximum(w, 1e-3)) ** 2) * cov
        al = np.maximum(al, k)
        hot = np.maximum(hot, k * (w > 0.018))
    t = np.clip(0.25 + 0.75 * hot, 0, 1)[..., None]
    rgb = np.array([104, 226, 236]) * (1 - t) + np.array([236, 255, 255]) * t
    save(rgb, np.clip(al * 1.25, 0, 1) * smooth(0, 0.03, 1 - r), sz, sz, name)


def whiteink(name, seed):
    """White ink flung out of the middle of the bottom edge, black between the strokes."""
    sz = 256
    u, v = strip(sz, sz)
    x, y = u * 2 - 1, 1 - v
    r, th = np.hypot(x, y), np.arctan2(x, y)
    fan = 1.25
    n = noise2(th * 9 + 40, r * 1.6, seed, 3) + 0.35 * noise2(th * 34 + 90, r * 2.5, seed + 4, 2)
    reach = 0.74 + 0.26 * noise1(th * 11 + 50, seed + 2, 3) - 0.25 * (np.abs(th) / fan) ** 2
    edge = np.minimum((reach - r) * 4, (fan - np.abs(th)) * 5)
    wht = np.minimum(n + 0.30 - 0.60 * smooth(0.25, 1.0, r), edge)
    blk = np.minimum(0.42 - np.abs(n + 0.16) - 0.30 * smooth(0.4, 1.0, r), edge) - 0.04
    aw = smooth(0.0, 0.10, wht)
    ab = smooth(0.0, 0.10, blk) * (1 - aw) * 0.92
    al = aw + ab
    rgb = (np.array([255, 255, 255]) * aw[..., None] + np.array([5, 5, 12]) * ab[..., None]) / np.maximum(al, 1e-3)[..., None]
    save(rgb, al, sz, sz, name)


def ray():
    """A line of light, U = back -> front: a white core, blue round it, violet at the edge."""
    w, h = 512, 64
    u, v = strip(w, h)
    prof = np.sin(np.pi * np.clip(u, 0, 1) ** 1.4) ** 0.7
    d = np.abs(v - 0.5) / np.maximum(prof, 1e-3)
    core, halo = np.exp(-(d / 0.07) ** 2), np.exp(-(d / 0.20) ** 2)
    rgb = np.array([70, 60, 255]) * (1 - halo[..., None]) + np.array([70, 170, 255]) * halo[..., None]
    rgb = rgb * (1 - core[..., None]) + np.array([240, 252, 255]) * core[..., None]
    save(rgb, np.clip(np.exp(-(d / 0.26) ** 2) * 0.75 + core, 0, 1) * smooth(0, 0.06, u) * (1 - smooth(0.94, 1, u)), w, h, "sr_ray.png")


def cloud():
    """Dust hanging in the air, dark and heavy."""
    sz = 128
    x, y, r, th = disc(sz)
    n = noise2(x * 2.6 + 9, y * 2.6 + 9, 3, 4)
    al = smooth(0.0, 0.40, 0.86 - r + 0.55 * n) * smooth(0, 0.22, 1 - r)
    g = 0.5 + 0.5 * np.clip(noise2(x * 3 + 20, y * 3 + 20, 8, 3) - 0.5 * y, -1, 1)
    save(np.array([112, 112, 122]) * (0.55 + 0.75 * g[..., None]), al * 0.92, sz, sz, "sr_cloud.png")


if __name__ == "__main__":
    blaze("sr_blaze.png", 4)
    blaze("sr_blaze_b.png", 15)
    corona("sr_corona.png", 6)
    corona("sr_corona_b.png", 22, 38)
    swirl("sr_swirl.png", 9, 9)
    swirl("sr_swirl_b.png", 31, 6)
    whiteink("sr_whiteink.png", 12)
    ray()
    cloud()
