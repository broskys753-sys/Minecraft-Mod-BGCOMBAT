"""Textures of Seiran's ability 2 (client/fx/SrRushFx.java, 0.68), drawn here from scratch after the look of the user's
third reference video: small blue-rimmed flashes, great pale feathered bursts, a tunnel of torn air, the inked rays and
the blur of the close ups.
Run: python tools/srs2gen.py   (needs numpy and pillow)
"""
import numpy as np
from srcombogen import smooth, noise1, noise2, save, strip, disc
from srm1gen import _splinters


def ramp(q, stops):
    xs = [p[0] for p in stops]
    return np.stack([np.interp(q, xs, [p[1][c] for p in stops]) for c in range(3)], -1)


def flash(name, seed):
    """One blow of the barrage: a white-hot ball bristling with fine blue points."""
    sz = 128
    x, y, r, th = disc(sz)
    rnd = np.random.RandomState(seed)
    q = np.maximum(_splinters(r, th, rnd, 26, (0.0, 0.1), (0.45, 0.98), (0.035, 0.075), 0.35), (0.40 * (1 + 0.2 * noise1((th + np.pi) * 7, seed)) - r) * 5)
    heat = np.clip(1.15 - r / 0.62, 0, 1) + 0.25 * np.clip(q, 0, 1) * np.clip(1 - r, 0, 1)
    rgb = ramp(heat, [(0.0, (24, 70, 235)), (0.22, (40, 130, 255)), (0.45, (90, 205, 255)), (0.7, (200, 246, 255)), (1.0, (255, 255, 255))])
    save(rgb, np.maximum(smooth(0.0, 0.15, q), 0.45 * np.exp(-(r / 0.42) ** 2)), sz, sz, name)


def plume(name, seed):
    """The great burst behind a blow: pale feathers of light round an almost empty middle, slate blue between them."""
    sz = 256
    x, y, r, th = disc(sz)
    rnd = np.random.RandomState(seed)
    a = th + np.pi
    q = np.maximum(_splinters(r, th, rnd, 20, (0.12, 0.40), (0.66, 0.99), (0.09, 0.17), 0.55), _splinters(r, th, rnd, 46, (0.2, 0.5), (0.5, 0.92), (0.03, 0.07), 0.4))
    q = q - 0.9 * smooth(0.15, 0.6, noise1(a * 1.4, seed + 5, 2))
    grain = noise2(a * 14, r * 3.2, seed + 1, 3)
    tone = np.clip(0.62 + 0.45 * grain + 0.25 * np.clip(q, 0, 1) - 0.35 * smooth(0.7, 1.0, r), 0, 1)
    rgb = ramp(tone, [(0.0, (58, 104, 150)), (0.35, (112, 176, 216)), (0.6, (186, 226, 246)), (0.85, (240, 251, 255)), (1.0, (255, 255, 255))])
    save(rgb, smooth(0.0, 0.25, q) * (0.72 + 0.28 * smooth(-0.3, 0.3, grain)) * smooth(0.08, 0.32, r), sz, sz, name)


def tunnel(name, seed):
    """Air torn round in a ring: fine brushed circles, thick and white towards the ragged rim, nothing in the middle."""
    sz = 256
    x, y, r, th = disc(sz)
    a = th + np.pi
    wob = r + 0.018 * np.sin(a * 2 + seed) + 0.012 * np.sin(a * 3 + 2 * seed)
    # seamless round the circle: the noise is read on the circle itself, stretched along it
    c, s = np.cos(th), np.sin(th)
    lines = noise2(wob * 46 + 9, (c + 2) * 1.1 + seed, seed, 2) * 0.6 + noise2(wob * 19 + 60, (s + 2) * 1.3, seed + 3, 2) * 0.6
    rim = 0.90 + 0.09 * noise2((c + 2) * 5, (s + 2) * 5, seed + 7, 3)
    body = smooth(0.40, 0.80, r) * (1 - smooth(rim - 0.05, rim, r))
    gap = 1 - 0.75 * smooth(0.1, 0.5, noise2((c + 2) * 1.6, (s + 2) * 1.6, seed + 9, 2))
    al = body * gap * smooth(-0.42, 0.22, lines + 0.5 * smooth(0.62, 0.9, r)) * (0.55 + 0.45 * r)
    rgb = ramp(np.clip(0.45 + 0.7 * lines + 0.35 * smooth(0.6, 0.9, r), 0, 1), [(0.0, (46, 62, 72)), (0.35, (120, 146, 156)), (0.7, (214, 234, 238)), (1.0, (255, 255, 255))])
    save(rgb, np.clip(al, 0, 1), sz, sz, name)


def inkrays():
    """The close up of the fist: rays of white and ink from the middle of the screen, violet underneath."""
    sz = 512
    x, y, r, th = disc(sz)
    a = (th + np.pi) / (2 * np.pi)
    f = np.zeros_like(r)
    rnd = np.random.RandomState(5)
    n = 190
    val, wid = rnd.uniform(-1, 1, n), rnd.uniform(0.25, 1.0, n)
    p = a * n
    i = np.floor(p).astype(int) % n
    d = np.abs(p - np.floor(p) - 0.5) * 2
    f = np.where(d < wid[i], val[i], 0)
    start = 0.36 + 0.22 * rnd.uniform(-1, 1, n)[i]
    al = smooth(start, start + 0.35, r)
    white, black = (f > 0.12), (f < -0.35)
    rgb = np.where(white[..., None], np.array([250, 252, 255]), np.where(black[..., None], np.array([10, 8, 26]), np.array([74, 70, 190])))
    save(rgb, al * np.where(white | black, 1.0, 0.75), sz, sz, "sr_inkrays.png")


def rushblur():
    """The dash, seen from inside it: blue and white torn sideways. Runs on at both ends."""
    w, h = 512, 256
    u, v = strip(w, h)
    c, s = np.cos(2 * np.pi * u), np.sin(2 * np.pi * u)
    big = noise2((c + 2) * 0.9 + v * 1.2, v * 4.0 + (s + 2) * 0.35, 3, 3)
    fine = noise2((c + 2) * 0.5, v * 70 + (s + 2) * 0.5, 8, 2)
    q = np.clip(0.48 + 0.75 * big + 0.28 * fine, 0, 1)
    rgb = ramp(q, [(0.0, (6, 8, 34)), (0.25, (20, 44, 150)), (0.45, (40, 108, 250)), (0.62, (120, 190, 255)), (0.8, (226, 243, 255)), (1.0, (255, 255, 255))])
    save(rgb, np.ones_like(u), w, h, "sr_rushblur.png")


if __name__ == "__main__":
    flash("sr_flash.png", 3)
    flash("sr_flash_b.png", 14)
    plume("sr_plume.png", 5)
    plume("sr_plume_b.png", 28)
    tunnel("sr_tunnel.png", 4)
    tunnel("sr_tunnel_b.png", 19)
    inkrays()
    rushblur()
