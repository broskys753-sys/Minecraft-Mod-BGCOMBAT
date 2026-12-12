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
