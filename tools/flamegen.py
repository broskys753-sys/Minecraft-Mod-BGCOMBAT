"""Black flame tongues for the Blades wings: black_flame_0..4.png (32x32), a near-black tongue with a thin, very dark
violet rim, flickering from frame to frame. Original, procedural."""
import math, os
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/assets/bgblades/textures/particle")
N = 32


def frame(k, frames=5):
    ph = k / frames * math.tau
    ys, xs = np.mgrid[0:N, 0:N].astype(float)
    v = 1 - (ys + 0.5) / N            # 0 at the bottom, 1 at the top
    u = (xs + 0.5) / N - 0.5
    # the tongue: wide and round at the base, licking up to a curled point, its axis swaying
    sway = 0.10 * np.sin(v * 5.5 + ph) * v ** 1.2 + 0.04 * np.sin(v * 11 + ph * 2) * v
    vb = np.clip((v - 0.04) / 0.26, 0, 1)
    half = 0.30 * np.sqrt(np.clip(1 - (1 - vb) ** 2, 0, 1)) * np.clip((1 - v) / 0.7, 0, 1) ** 1.1
    half = half * (1 + 0.12 * np.sin(v * 9 - ph * 1.5))
    dist = np.abs(u - sway) / np.maximum(half, 1e-3)          # 0 on the axis, 1 at the edge
    inside = np.clip((1.05 - dist) / 0.18, 0, 1) * (v > 0.04)
    rim = np.clip(1 - np.abs(dist - 0.86) / 0.16, 0, 1) * inside
    # a second, smaller lick on one side
    sway2 = sway + 0.16 * np.sin(ph) * v
    half2 = half * 0.55 * (v > 0.25)
    dist2 = np.abs(u - sway2 - 0.1 * np.cos(ph)) / np.maximum(half2, 1e-3)
    inside2 = np.clip((1.05 - dist2) / 0.2, 0, 1) * (v > 0.25)
    a = np.clip(np.maximum(inside, inside2 * 0.85), 0, 1)
    rim = np.maximum(rim, np.clip(1 - np.abs(dist2 - 0.86) / 0.18, 0, 1) * inside2)
    col_in = np.array([8, 5, 12], float)
    col_rim = np.array([86, 36, 140], float)
    rgb = col_in[None, None] * (1 - rim[..., None]) + col_rim[None, None] * rim[..., None]
    img = np.dstack([rgb, a * 255]).clip(0, 255).astype(np.uint8)
    Image.fromarray(img, "RGBA").save(os.path.join(OUT, f"black_flame_{k}.png"))


if __name__ == "__main__":
    for k in range(5):
        frame(k)
    print("ok")


# ---------------------------------------------------------------------------------------------------------------------
# black_fire_0..5.png (64x64): the big smoky black flames on the wings' top edge - several tongues curling up, black
# with grey smoke at the sides and pale violet-white heat streaks inside, breaking into wisps at the top.

def _noise(h, w, cells, seed, oy=0.0):
    rng = np.random.default_rng(seed)
    rows = cells + 2
    g = rng.random((rows, cells + 1))
    ys = (np.arange(h) / h * cells + oy) % rows
    xs = np.arange(w) / w * cells
    y0 = np.floor(ys).astype(int); x0 = np.floor(xs).astype(int)
    fy = (ys - y0)[:, None]; fx = (xs - x0)[None, :]
    fy = fy * fy * (3 - 2 * fy); fx = fx * fx * (3 - 2 * fx)
    y1 = (y0 + 1) % rows
    a = g[y0][:, x0]; b = g[y0][:, x0 + 1]; c = g[y1][:, x0]; d = g[y1][:, x0 + 1]
    return a * (1 - fx) * (1 - fy) + b * fx * (1 - fy) + c * (1 - fx) * fy + d * fx * fy


def fire(k, frames=6):
    M = 64
    ph = k / frames
    ys, xs = np.mgrid[0:M, 0:M].astype(float)
    v = 1 - (ys + 0.5) / M
    u = (xs + 0.5) / M - 0.5
    # turbulence scrolling upward with the frames
    t1 = _noise(M, M, 5, 11, oy=-ph * 5) * 0.6 + _noise(M, M, 11, 12, oy=-ph * 11) * 0.4
    t2 = _noise(M, M, 7, 13, oy=-ph * 7)
    a = np.zeros((M, M)); heat = np.zeros((M, M))
    for (cx, top, wid, sd) in [(0.0, 0.98, 0.30, 0.0), (-0.2, 0.72, 0.2, 1.7), (0.22, 0.8, 0.2, 3.1), (0.05, 0.6, 0.16, 4.4)]:
        vv = v / top
        sway = 0.12 * np.sin(vv * 4.5 + ph * math.tau + sd) * vv + (t1 - 0.5) * 0.22 * vv
        vb = np.clip((vv - 0.02) / 0.25, 0, 1)
        half = wid * np.sqrt(np.clip(1 - (1 - vb) ** 2, 0, 1)) * np.clip(1 - vv, 0, 1) ** 0.9
        dist = np.abs(u - cx - sway) / np.maximum(half, 1e-3)
        inside = np.clip((1.0 - dist) / 0.35, 0, 1) * (vv < 1)
        a = np.maximum(a, inside)
        # heat: streaks inside, near the lower middle of each tongue and along its edges
        streak = np.clip((t2 - 0.55) / 0.2, 0, 1) * np.clip(1 - np.abs(dist - 0.55) / 0.35, 0, 1)
        heat = np.maximum(heat, inside * streak * np.clip(1 - vv * 1.1, 0, 1))
    # wisps: the top breaks up
    a *= np.clip((t1 + 0.55 - v * 0.75) / 0.25, 0, 1)
    # soft smoke round it
    smoke = np.clip(a * 1.0, 0, 1)
    from PIL import ImageFilter
    halo = np.asarray(Image.fromarray((smoke * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(2.5))) / 255.0
    alpha = np.maximum(a * 0.95, halo * 0.45)
    body = np.array([10, 8, 14], float); grey = np.array([70, 68, 80], float); hot = np.array([225, 215, 245], float)
    edge = np.clip(halo - a, 0, 1)
    rgb = body[None, None] * (1 - edge[..., None]) + grey[None, None] * edge[..., None]
    rgb = rgb * (1 - heat[..., None]) + hot[None, None] * heat[..., None]
    img = np.dstack([rgb, alpha * 255]).clip(0, 255).astype(np.uint8)
    Image.fromarray(img, "RGBA").save(os.path.join(OUT, f"black_fire_{k}.png"))



# ---------------------------------------------------------------------------------------------------------------------
# textures/entity/wing_fire.png: the flames burning on the wings themselves (drawn by WingsRenderer, stuck to the
# feathers). Row 0: the six big smoky fire frames; row 1: the five small flame frames, each cell 64x64.

def wing_strip():
    for k in range(6):
        fire(k)
    for k in range(5):
        frame(k)
    strip = Image.new("RGBA", (6 * 64, 128), (0, 0, 0, 0))
    for k in range(6):
        strip.paste(Image.open(os.path.join(OUT, f"black_fire_{k}.png")), (k * 64, 0))
    for k in range(5):
        im = Image.open(os.path.join(OUT, f"black_flame_{k}.png")).resize((64, 64), Image.BILINEAR)
        strip.paste(im, (k * 64, 64))
    ent = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/assets/bgblades/textures/entity/wing_fire.png")
    strip.save(ent)



# ---------------------------------------------------------------------------------------------------------------------
# A cluster of black fire (128x128), the kind that burns over several feather tips at once: a dense black base of many
# thin curling tongues with grey edges, turning into translucent grey smoky wisps above, a few black specks.

def cluster(k, size=128, seed=0):
    S = size * 2
    rng = np.random.default_rng(1000 + seed * 17 + k)
    ys, xs = np.mgrid[0:S, 0:S].astype(float)
    v = 1 - (ys + 0.5) / S
    ph = k / 6 * math.tau
    # turbulence bends everything: the flames lick and wave
    t1 = _noise(S, S, 4, 70 + seed, oy=-ph * 1.5); t2 = _noise(S, S, 9, 71 + seed, oy=-ph * 3)
    u = (xs + 0.5) / S + (t1 - 0.5) * 0.14 * v + (t2 - 0.5) * 0.05 * v
    a = np.zeros((S, S)); rim = np.zeros((S, S))
    for i in range(30):
        x0 = min(0.8, max(0.2, 0.5 + rng.normal(0, 0.14))) if i >= 3 else 0.5 + rng.uniform(-0.06, 0.06)
        top = (0.86 - 1.5 * abs(x0 - 0.5)) * (rng.uniform(0.85, 1.0) if i < 3 else rng.uniform(0.4, 0.9)) + 0.1
        wid = rng.uniform(0.06, 0.11) * (1.25 - abs(x0 - 0.5))
        amp = rng.uniform(0.04, 0.08); p0 = rng.uniform(0, math.tau)
        curl = rng.choice([-1, 1]) * rng.uniform(0.04, 0.11)
        vv = v / top
        cx = x0 + amp * np.sin(vv * 3.6 + p0 + ph) * vv + curl * vv ** 2.5
        half = wid * np.clip(1 - vv, 0, 1) ** 0.5 * np.clip(vv * 2.5 + 0.6, 0, 1)
        d = np.abs(u - cx) / np.maximum(half, 1e-4)
        ins = np.clip((1 - d) / 0.45, 0, 1) * (vv < 1)
        rim = np.maximum(rim * (1 - ins * 0.7), np.clip(1 - np.abs(d - 0.85) / 0.2, 0, 1) * (vv < 1) * np.clip(vv * 3 - 0.3, 0, 1))
        a = np.maximum(a, ins)
    bed = np.clip((0.1 + 0.1 * np.clip(1 - np.abs(u - 0.5) / 0.42, 0, 1) - v) / 0.08, 0, 1) * np.clip(1 - np.abs(u - 0.5) / 0.44, 0, 1)
    a = np.maximum(a, bed)
    # smoke: wisps rising in a cone above the flames
    n1 = _noise(S, S, 5, 50 + seed, oy=-ph * 2) * 0.55 + _noise(S, S, 12, 51 + seed, oy=-ph * 4) * 0.45
    ridge = (1 - np.abs(2 * n1 - 1)) ** 2.5
    cone = np.clip(1 - np.abs(u - 0.5) / (0.48 - 0.24 * v), 0, 1) * np.clip((v - 0.15) / 0.25, 0, 1) * np.clip((1.0 - v) / 0.25, 0, 1)
    smoke = np.clip(ridge * cone, 0, 1) * 0.65
    solid = np.clip(1.25 - v * 0.8, 0.5, 1)
    base = 0.03 + 0.3 * (2 * np.abs(u - 0.5)) ** 2             # a rounded root, lower in the middle
    fa = a * solid * np.clip((v - base) / 0.16, 0, 1) ** 1.3   # the root fades into the feathers
    alpha = np.maximum(fa, smoke)
    # inside the black: faint grey folds from the turbulence, more toward the top
    fold = (1 - np.abs(2 * t2 - 1)) ** 16 * 0.08 * np.clip(v * 2 - 0.6, 0, 1)
    # grey toward the tips and along the edges of the tongues, so the black fire reads even over black feathers
    fl = 0.03 + 0.26 * np.clip(v * 1.5 - 0.25, 0, 1) + rim * 0.3 + fold
    gray = np.where(fa >= smoke, fl, 0.5)
    rgb = np.dstack([gray * 255] * 3)
    img = Image.fromarray(np.dstack([rgb, alpha * 255]).clip(0, 255).astype(np.uint8), "RGBA")
    img = img.resize((size, size), Image.LANCZOS)
    from PIL import ImageDraw
    dr = ImageDraw.Draw(img)
    for _ in range(10):
        x = rng.uniform(0.2, 0.8) * size; y = rng.uniform(0.15, 0.55) * size; r = rng.uniform(0.4, 1.0) * size / 128
        dr.ellipse([x - r, y - r, x + r, y + r], fill=(8, 8, 8, 230))
    return img


def cluster_paint(k, size=256, seed=0):
    """Painted version of cluster(): soft curling black tongues (the tallest in the middle), a faint grey halo round
    them so they read over black feathers, darker-grey streaks inside, grey smoke wisps curling up, a few specks."""
    from PIL import ImageDraw, ImageFilter
    S = 512
    rng = np.random.default_rng(3000 + seed * 31 + k)
    ph = k / 6 * math.tau

    def tongue(bx, by, H, W, p0, curl):
        L, R, C = [], [], []
        n = 28
        for i in range(n + 1):
            s = i / n
            x = bx + W * 1.0 * math.sin(3.2 * s + p0 + ph * 0.6) * s ** 1.2 + curl * W * 2.6 * s ** 2.4
            y = by - H * s
            hw = W / 2 * (1 - s) ** 0.6 * min(1, s * 3 + 0.45)
            L.append((x - hw, y)); R.append((x + hw, y)); C.append((x, y))
        return L + R[::-1], C

    tongues = []
    for i in range(30):
        if i < 3:
            bx = S / 2 + rng.uniform(-25, 25); H = S * rng.uniform(0.62, 0.78)
        else:
            bx = S / 2 + rng.normal(0, S * 0.15)
            H = S * (0.62 - 1.4 * abs(bx - S / 2) / S) * rng.uniform(0.45, 0.95)
        H = max(H, S * 0.12)
        W = rng.uniform(0.06, 0.11) * S * (1.1 - abs(bx - S / 2) / S)
        by = S * 0.97 - rng.uniform(0, 0.05) * S - (abs(bx - S / 2) / S) ** 2 * S * 0.5
        tongues.append(tongue(bx, by, H, W, rng.uniform(0, math.tau), rng.choice([-1, 1]) * rng.uniform(0.2, 0.7)))

    smoke = Image.new("RGBA", (S, S)); ds = ImageDraw.Draw(smoke)
    for j in range(22):
        poly, c = tongues[rng.integers(0, 12)]
        x, y = c[-1]
        pts = []
        amp = rng.uniform(8, 22); p0 = rng.uniform(0, math.tau); drift = rng.uniform(-1.6, 1.6); step = rng.uniform(6, 8)
        for t in range(30):
            yy = y - t * step
            pts.append((x + amp * math.sin(t * 0.28 + p0 + ph) * (t / 30) + drift * t, yy))
            if yy < S * 0.04: break
        if len(pts) > 2:
            ds.line(pts, fill=(150, 150, 158, 75), width=int(rng.uniform(12, 24)))
            ds.line(pts, fill=(130, 130, 136, 150), width=3)
    smoke = smoke.filter(ImageFilter.GaussianBlur(5))
    sa = np.asarray(smoke).astype(float)
    sa[..., 3] *= np.clip((np.arange(S)[:, None] / S - 0.02) / 0.55, 0, 1)   # the smoke thins out as it rises
    smoke = Image.fromarray(sa.clip(0, 255).astype(np.uint8), "RGBA")

    halo = Image.new("RGBA", (S, S)); dh = ImageDraw.Draw(halo)
    body = Image.new("RGBA", (S, S)); db = ImageDraw.Draw(body)
    streak = Image.new("RGBA", (S, S)); dk = ImageDraw.Draw(streak)
    for poly, c in tongues:
        cx = sum(p[0] for p in poly) / len(poly)
        dh.polygon([(cx + (x - cx) * 1.25, y - 10) for x, y in poly], fill=(120, 120, 128, 200))
        db.polygon(poly, fill=(8, 8, 10, 235))
        off = rng.uniform(-6, 6)
        dk.line([(x + off, y) for x, y in c[3:-4]], fill=(60, 60, 66, 150), width=2)
    halo = halo.filter(ImageFilter.GaussianBlur(7))
    body = body.filter(ImageFilter.GaussianBlur(1.6))
    streak = streak.filter(ImageFilter.GaussianBlur(1.2))
    img = Image.new("RGBA", (S, S))
    for lay in (smoke, halo, body, streak):
        img.alpha_composite(lay)
    # the root fades into the feathers, rounded (lower in the middle)
    ys, xs = np.mgrid[0:S, 0:S].astype(float)
    v = 1 - ys / S; u = xs / S
    base = 0.05 + 0.3 * (2 * np.abs(u - 0.5)) ** 2
    m = np.clip((v - base) / 0.12, 0, 1) ** 1.2
    arr = np.asarray(img).astype(float); arr[..., 3] *= m
    img = Image.fromarray(arr.clip(0, 255).astype(np.uint8), "RGBA")
    d = ImageDraw.Draw(img)
    for _ in range(14):
        x = rng.uniform(0.2, 0.8) * S; y = rng.uniform(0.1, 0.55) * S; r = rng.uniform(1, 2.5)
        d.ellipse([x - r, y - r, x + r, y + r], fill=(10, 10, 10, 230))
    return img.resize((size, size), Image.LANCZOS)


# ---------------------------------------------------------------------------------------------------------------------
# textures/entity/wing_flame.png (64x48): the flames that carry on the wing feathers (WingsRenderer.drawFlames).
# u runs along the flame (0 = where it leaves the feather, 1 = its point), v across it. Three rows of 16 px:
# the black body, the violet-black glow round it, the very dark violet core.

def wing_flame_tex():
    """One layer per flame: across it (v) a violet-black glow at the edges, the black body inside, the very dark violet
    core in the middle low down; along it (u) it fades in where it leaves the feather."""
    W, H = 64, 32
    u = ((np.arange(W) + 0.5) / W)[None, :]
    v = ((np.arange(H) + 0.5) / H)[:, None]
    x = np.abs(2 * v - 1)                                  # 0 in the middle, 1 at the edge
    fade_in = np.clip(u / 0.12, 0, 1)
    body = np.clip((0.67 - x) / 0.12, 0, 1)
    glow = 0.8 * np.exp(-(x / 0.75) ** 2) * (1 - 0.45 * u)
    core = np.exp(-(x / 0.28) ** 2) * np.clip((1 - u) / 0.55, 0, 1) * np.clip(u / 0.12, 0, 1) * 0.95
    a = np.maximum(body * 0.95, glow) * fade_in
    col_glow = np.array([14, 4, 22.]); col_body = np.array([8, 6, 10.]); col_core = np.array([62, 34, 100.])
    w_body = (body * 0.95 / np.maximum(a / np.maximum(fade_in, 1e-3), 1e-3)).clip(0, 1)[..., None]
    rgb = col_glow * (1 - w_body) + col_body * w_body
    rgb = rgb * (1 - core[..., None]) + col_core * core[..., None]
    img = np.dstack([rgb, (a * 255)[..., None] * np.ones((1, 1, 1))]).clip(0, 255).astype(np.uint8)
    ent = os.path.join(os.path.dirname(__file__), "..", "src/main/resources/assets/bgblades/textures/entity/wing_flame.png")
    Image.fromarray(img, "RGBA").save(ent)


if __name__ == "__main__":
    wing_flame_tex()
    print("wing flame ok")
