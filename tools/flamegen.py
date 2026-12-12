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


if __name__ == "__main__":
    for k in range(6):
        fire(k)
    print("fire ok")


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


if __name__ == "__main__":
    wing_strip()
    print("strip ok")
