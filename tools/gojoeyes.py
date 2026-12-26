"""0.131: Gojo's eyes for the film of his ultimate: half closed, opening, wide open. The painted body (gojo_skin.png) with the front of the
face four times as fine, only the eyes done again: python tools/gojoeyes.py -> gojo_skin_half.png, gojo_skin_open.png, gojo_skin_wide.png"""
import os
import numpy as np
from PIL import Image
D = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/bgblades/textures/entity/")
K = 4
base = Image.open(D + "gojo_skin.png").convert("RGBA")


def rgb(h): return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)


SKIN, SHADE = None, None
for name, top, low, r in (("half", 17.8, 20.3, 1.75), ("open", 17.0, 20.8, 1.75), ("wide", 15.7, 21.5, 1.85)):  # rows of the upper and lower lid, the iris
    im = np.array(base.resize((base.width * K, base.height * K), Image.NEAREST)).astype(float)
    f = im[8 * 4 * K:16 * 4 * K, 8 * 4 * K:16 * 4 * K]  # the front of the head: 32 x 32 of his picture
    skin, shade = f[23 * K, 8 * K, :3].copy(), f[16 * K, 11 * K, :3].copy()
    lid, lash, line = rgb("2B2536"), rgb("16121F"), rgb("8E5A4A")
    white, dim = rgb("F6F9FF"), rgb("B9C4DC")
    deep, blue, sky, ice = rgb("14489C"), rgb("2F9BEA"), rgb("7FDCFF"), rgb("DDFBFF")
    if name == "wide":  # (the brows go up with the lids)
        g, up = f.copy(), 5
        f[9 * K:16 * K, 2 * K:30 * K] = *skin, 255
        f[9 * K:16 * K - up, 2 * K:30 * K] = g[9 * K + up:16 * K, 2 * K:30 * K]
    for y in range(13 * K, 24 * K):
        for x in range(32 * K):
            side = 1 if x >= 16 * K else -1
            d, v = ((x + .5) / K - 16) * side, (y + .5) / K  # d = away from the nose
            if not 2.4 < d < 13.2 or y < 16 * K - (6 if name == "wide" else 0): continue
            u = (d - 7.1) / 4.3  # -1 the inner corner, 1 the outer
            if v > 15.8: f[y, x, :3] = skin
            a = max(0, 1 - abs(u) ** 2.2)
            hi, lo = 19.4 - (19.4 - top) * a ** .55 - .35 * u, 19.6 + (low - 19.6) * a ** .7 - .15 * u
            if abs(u) < 1 and hi < v < lo:
                q = np.hypot(d - 6.9, (v - (19.0 if name != "half" else 18.9)))
                c = white if v > hi + .55 else dim
                if q < r:
                    k = q / r; ray = .5 + .5 * np.cos(np.arctan2(v - 19, d - 6.9) * 9)
                    c = deep if k > .86 else blue * (1 - ray * .45) + sky * ray * .45
                    if k < .80 and v > 19.1: c = c * .45 + sky * .55
                    if k < .62 and v > 19.6: c = ice
                    if k < .34: c = rgb("0B2150")
                    if np.hypot((d - 6.9) * side + .75, v - 18.35) < .42: c = np.array([255., 255, 255])
                f[y, x, :3] = c
            elif abs(u) < 1.13 and hi - (.75 if name != "half" else 1.0) * (.55 + .45 * max(0, u + .3)) < v <= hi + .05 or 1 <= abs(u) < 1.1 and abs(v - 19.5 + .3 * u) < .3: f[y, x, :3] = lash if v > hi - .4 else lid
            elif abs(u) < 1 and lo <= v < lo + .32: f[y, x, :3] = line
            elif name != "wide" and abs(u) < .9 and hi - 1.9 < v < hi - 1.55: f[y, x, :3] = shade * .9
    im[8 * 4 * K:16 * 4 * K, 8 * 4 * K:16 * 4 * K] = f
    Image.fromarray(np.clip(im, 0, 255).astype(np.uint8)).save(D + "gojo_skin_%s.png" % name, optimize=True)
