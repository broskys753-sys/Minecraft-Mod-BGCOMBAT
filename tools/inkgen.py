"""Ink textures for the black whirl (original, procedural), white RGB + alpha (tinted black by Photon):
ink_blot.png   128: an irregular ink blot - a dense core, soft smoky edges full of wisps
ink_swirl.png  128: a spiral of thin brush strokes, concentric, broken, varying in width
ink_stroke.png 128x32: one long brush stroke, thick in the middle, tapering, dry-brush streaks and gaps
ink_smoke.png  64: a soft smoke puff with wispy, uneven edges
"""
import math, os, random
import numpy as np
from PIL import Image

nrng = np.random.default_rng(7)

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "bgblades", "textures", "fx")
rng = random.Random(3)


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


def save(a, name):
    h, w = a.shape
    img = np.ones((h, w, 4))
    img[..., 3] = np.clip(a, 0, 1)
    Image.fromarray((img * 255).astype(np.uint8), "RGBA").save(os.path.join(OUT, name))


def blot():
    N = 128
    ys, xs = np.mgrid[0:N, 0:N] / (N - 1) * 2 - 1
    r = np.hypot(xs, ys); th = np.arctan2(ys, xs)
    n1 = noise(N, N, 3, 4); n2 = noise(N, N, 9, 3); n3 = noise(N, N, 20, 2)
    edge = 0.62 + 0.05 * np.sin(th * 3 + 1) + 0.28 * (n1 - 0.5)
    a = np.clip((edge - r) / 0.42 + 0.45, 0, 1) ** 1.2
    # smoky edge: soft lumps and holes, not a clean border
    a *= 0.7 + 0.3 * n2
    a = np.where(r > edge - 0.15, a * (0.6 + 0.6 * n3), a)
    a *= np.clip((1.0 - r) / 0.15, 0, 1)
    save(np.clip(a, 0, 1), "ink_blot.png")


def swirl():
    N = 128
    ys, xs = np.mgrid[0:N, 0:N] / (N - 1) * 2 - 1
    r = np.hypot(xs, ys); th = np.arctan2(ys, xs)
    n = noise(N, N, 5, 3)
    a = np.zeros_like(r)
    # broken concentric arcs that curl inward a little (a spiral), thin brush lines
    for i, rr0 in enumerate([0.3, 0.42, 0.55, 0.68, 0.8]):
        start = rng.random() * 2 * math.pi
        span = (0.9 + rng.random() * 0.8) * math.pi
        ph = (th - start) % (2 * math.pi)
        on = ph < span
        rr = rr0 - 0.06 * ph / (2 * math.pi)
        w = 0.008 + 0.02 * np.sin(np.clip(ph / span, 0, 1) * math.pi)
        line = np.clip(1 - np.abs(r - rr) / w, 0, 1) * on
        a = np.maximum(a, line * (0.75 + 0.25 * n))
    a *= np.clip((0.95 - r) / 0.08, 0, 1)
    save(a, "ink_swirl.png")


def stroke():
    W, H = 128, 32
    ys, xs = np.mgrid[0:H, 0:W]
    u = xs / (W - 1); v = ys / (H - 1) * 2 - 1
    width = np.sin(np.clip(u, 0, 1) * math.pi) ** 0.6 * (0.85 + 0.15 * np.sin(u * 9))
    width = width * np.where(u > 0.55, 1 - (u - 0.55) * 0.9, 1)
    a = np.clip((width * 0.9 - np.abs(v + 0.1 * np.sin(u * 5))) / 0.15, 0, 1)
    streaks = noise(W, H, 3, 2)
    dry = np.array([[1.0 if rng.random() > 0.0 else 0 for _ in range(W)] for _ in range(H)])
    rows = (0.5 + 0.5 * np.sin(v * 21 + streaks * 5)) > np.clip(u - 0.55, 0, 1) * 1.6
    a = a * np.where(rows, 1.0, 0.15)
    a *= np.clip(u / 0.04, 0, 1) * np.clip((1 - u) / 0.02, 0, 1)
    save(a, "ink_stroke.png")


def smoke():
    N = 64
    ys, xs = np.mgrid[0:N, 0:N] / (N - 1) * 2 - 1
    r = np.hypot(xs, ys)
    n = noise(N, N, 5, 4)
    a = np.clip((0.75 + 0.35 * (n - 0.5) - r) / 0.45, 0, 1) ** 1.4 * (0.7 + 0.3 * n)
    save(a, "ink_smoke.png")


def ring():
    """ink_ring.png 128: the dark circle - a dense band of black smoke near the rim, thinner grey smoke inside,
    a soft smoky outer edge with lumps."""
    N = 128
    ys, xs = np.mgrid[0:N, 0:N] / (N - 1) * 2 - 1
    r = np.hypot(xs, ys); th = np.arctan2(ys, xs)
    n1 = noise(N, N, 4, 4); n2 = noise(N, N, 10, 3)
    rim = 0.72 + 0.07 * (n1 - 0.5) * 2
    band = np.exp(-((r - rim) / (0.2 + 0.09 * n2)) ** 2) * (0.75 + 0.35 * noise(N, N, 7, 3))
    inner = 0.26 * np.clip((rim - r) / 0.3, 0, 1) ** 0.5 * (0.7 + 0.3 * n2)
    outer = np.clip((0.98 - r) / 0.2, 0, 1)
    a = np.clip(np.maximum(band * (0.8 + 0.25 * n1), inner), 0, 1) * outer
    a = np.where(r > rim, a * (0.55 + 0.6 * n2), a)
    save(np.clip(a, 0, 1), "ink_ring.png")


if __name__ == "__main__":
    blot(); swirl(); stroke(); smoke(); ring(); print("ok")
