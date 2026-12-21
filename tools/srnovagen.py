"""Textures of the third ability of Seiran's ultimate (client/fx/SrNovaFx.java, 0.80): the room of blue fog that closes
round him (the user asked for "uno sfondo tipo con nebbia blu") and its dark misty floor.
Run: python tools/srnovagen.py   (needs numpy and pillow)
"""
import numpy as np
from srcombogen import smooth, noise2, save, strip, disc
from srs2gen import ramp


def _ring(u, v, k, seed, octaves=3, stretch=1.0):
    """Noise round the wall (the left edge meets the right one), k = how fine."""
    a = u * 2 * np.pi
    return noise2(np.cos(a) * k + seed + v * k * stretch, np.sin(a) * k + seed * 0.7 + v * k * 0.6 * stretch, seed, octaves)


def fog():
    """The wall: blue fog, thick and lit low down, thinning into the dark above; soft banks of it. v = 0 at the top."""
    w, h = 1024, 256
    u, v = strip(w, h)
    up = 1 - v
    banks = 0.5 + 0.5 * _ring(u, v, 5, 11, 4, 0.9)
    wisps = 0.5 + 0.5 * _ring(u, v * 3, 14, 23, 3, 0.5)
    low = np.exp(-up / 0.35)
    k = 0.10 + 0.55 * low * (0.55 + 0.45 * banks) + 0.28 * smooth(0.35, 0.85, banks) * (1 - 0.6 * up) + 0.12 * wisps * (1 - up)
    rgb = ramp(np.clip(k, 0, 1), [(0.0, (2, 4, 22)), (0.25, (8, 24, 84)), (0.5, (24, 70, 170)), (0.75, (70, 140, 230)), (1.0, (170, 215, 255))])
    save(rgb, np.ones_like(u), w, h, "sr_nova_fog.png")


def floor():
    """The floor: dark, with mist lying on it, lighter towards the middle, lost at the edge."""
    sz = 512
    x, y, r, th = disc(sz)
    mist = 0.5 + 0.5 * noise2(x * 4 + 9, y * 4 + 9, 3, 4)
    glow = np.exp(-(r / 0.5) ** 2)
    k = 0.08 + 0.28 * glow + 0.22 * mist * (0.4 + 0.6 * glow)
    rgb = ramp(np.clip(k, 0, 1), [(0.0, (1, 3, 18)), (0.3, (6, 20, 80)), (0.6, (20, 60, 160)), (1.0, (90, 150, 240))])
    save(rgb, smooth(1.0, 0.85, r), sz, sz, "sr_nova_floor.png")


def tunnel():
    """Part three, behind the target (from "Video Project 23 (1)"): speed lines bursting out of a deep blue middle, light blue and
    white, a few pink ones."""
    sz = 768
    x, y, r, th = disc(sz)
    a, b = np.cos(th), np.sin(th)
    lines = 0.5 + 0.5 * noise2(a * 48 + 7, b * 48 + 3 + r * 0.8, 5, 2)
    pink = 0.5 + 0.5 * noise2(a * 20 + 70, b * 20 + 11, 9, 2)
    k = smooth(0.52, 0.8, lines) * smooth(0.08, 0.7, r)
    base = ramp(np.clip(r * 0.9, 0, 1), [(0.0, (4, 10, 60)), (0.4, (12, 40, 150)), (1.0, (40, 110, 220))])
    lit = ramp(np.clip(k, 0, 1), [(0.0, (0, 0, 0)), (0.5, (90, 200, 255)), (1.0, (235, 250, 255))])
    rgb = base * (1 - k[..., None]) + lit * k[..., None]
    pk = smooth(0.82, 0.9, pink) * smooth(0.2, 0.8, r) * 0.7
    rgb = rgb * (1 - pk[..., None]) + np.array([235, 120, 200]) * pk[..., None]
    save(rgb, np.ones_like(r), sz, sz, "sr_nova_tunnel.png")


def streaks():
    """Long straight streaks of light, side by side (u wraps round): the diagonal rush of part three and the dive into the crystal."""
    w, h = 512, 512
    u, v = strip(w, h)
    a = u * 2 * np.pi
    n = 0.5 + 0.5 * noise2(v * 110, np.full_like(v, 3.3), 13, 2)
    m = 0.5 + 0.5 * noise2(np.cos(a) * 2 + v * 40, np.sin(a) * 2 + 9, 17, 2)
    k = np.clip(smooth(0.5, 0.78, n) * (0.25 + 0.75 * smooth(0.35, 0.65, m)), 0, 1)
    rgb = ramp(k, [(0.0, (6, 20, 110)), (0.35, (20, 70, 220)), (0.7, (110, 210, 255)), (1.0, (240, 252, 255))])
    save(rgb, np.ones_like(u), w, h, "sr_nova_streaks.png")


def bokeh():
    """The dark behind him as he holds his fist out: soft blue lights of every size, specks."""
    sz = 512
    x, y, r, th = disc(sz)
    rng = np.random.RandomState(80)
    k = np.zeros_like(x)
    for i in range(26):
        cx, cy, rad = rng.uniform(-1, 1), rng.uniform(-1, 1), rng.uniform(0.05, 0.22)
        d = np.hypot(x - cx, y - cy) / rad
        k = np.maximum(k, smooth(1.0, 0.75, d) * rng.uniform(0.35, 1.0))
    for i in range(160):
        cx, cy = rng.uniform(-1, 1), rng.uniform(-1, 1)
        k = np.maximum(k, smooth(1.0, 0.0, np.hypot(x - cx, y - cy) / 0.008))
    base = ramp(np.clip(0.5 + 0.5 * noise2(x * 2 + 5, y * 2 + 5, 21, 3), 0, 1), [(0.0, (2, 4, 20)), (1.0, (14, 22, 70))])
    lit = ramp(k, [(0.0, (0, 0, 0)), (0.6, (40, 120, 255)), (1.0, (170, 225, 255))])
    rgb = base * (1 - k[..., None]) + lit * k[..., None]
    save(rgb, np.ones_like(x), sz, sz, "sr_nova_bokeh.png")


if __name__ == "__main__":
    fog()
    floor()
    tunnel()
    streaks()
    bokeh()
