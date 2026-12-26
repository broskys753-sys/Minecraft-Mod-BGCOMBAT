"""0.147: what Igris' greatsword leaves in the air (client/fx/IgrisFx): python tools/igrisfxgen.py
ig_trail.png: the black stroke behind the blade (left = the blade, right = its torn end; top = the point of the sword), white mask in alpha, tinted in the game;
ig_trail_red.png: the threads of red inside it; ig_arc.png: the short dark red arc of the fourth (left..right along it, top = outside); ig_bit.png; ig_cut.png."""
import os
import numpy as np
from PIL import Image
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/bgblades/textures/entity/")
r = np.random.default_rng(147)


def streaks(W, H, nx, ny):
    """Noise drawn out along x."""
    g = r.random((ny + 2, nx + 2)); y, x = np.mgrid[0:H, 0:W]; X, Y = x / W * nx, y / H * ny; i, j = X.astype(int), Y.astype(int); f, h = X - i, Y - j; f, h = f * f * (3 - 2 * f), h * h * (3 - 2 * h)
    return (g[j, i] * (1 - f) + g[j, i + 1] * f) * (1 - h) + (g[j + 1, i] * (1 - f) + g[j + 1, i + 1] * f) * h


def save(name, rgb, a):
    a = np.clip(a, 0, 1); rgb = np.clip(rgb, 0, 1) * np.ones((*a.shape, 3))
    Image.fromarray((np.dstack([rgb, a]) * 255).astype(np.uint8), "RGBA").save(OUT + name + ".png")


W, H = 256, 128
v, u = np.mgrid[0:H, 0:W]; u, v = u / (W - 1), v / (H - 1)
st = streaks(W, H, 5, 26) * .6 + streaks(W, H, 11, 54) * .4
sm = lambda x: np.clip(x, 0, 1) ** 2 * (3 - 2 * np.clip(x, 0, 1))
# dense at the blade and towards the point; torn into threads backwards and inwards
hold = 1.18 - .95 * u ** 1.3 - .75 * v ** 1.6
a = sm((hold - st * .85) * 6) * sm(v / .03) * sm((1 - u) / .05)
save("ig_trail", np.ones((H, W, 1)), a)
red = sm((st - .56 + .16 * (v < .25)) * 9) * sm((hold - st * .55) * 4) * sm((1 - u) / .2); line = np.exp(-((v - .06) / .035) ** 2) * sm((1 - u) / .5)
save("ig_trail_red", np.ones((H, W, 1)), red * .9 + line)
# the arc: thick in the middle, pointed at both ends, burning outside, black and torn inside
n = streaks(W, H, 7, 18) * .6 + streaks(W, H, 16, 40) * .4; wide = np.sin(np.pi * u) ** .7; d = v / np.maximum(wide, 1e-3)
a = sm((1 - d) * 3.2 - n * 1.5 + .25) * sm(v / .02) * (wide > .02); k = np.clip(1.15 - d * 1.5 + (n - .5) * .9, 0, 1)
ramp = np.array([[.02, 0, .01], [.13, .0, .015], [.30, .008, .03], [.42, .012, .04], [.62, .07, .07]]); rgb = np.stack([np.interp(k * 4, range(5), ramp[:, i]) for i in range(3)], -1)
save("ig_arc", rgb, a)
y, x = np.mgrid[0:16, 0:16] / 7.5 - 1; save("ig_bit", np.ones((16, 16, 1)), (np.abs(x) + np.abs(y) < .92).astype(float))
y, x = np.mgrid[0:32, 0:256]; x, y = x / 127.5 - 1, y / 15.5 - 1; w = (1 - np.abs(x)) ** .8 * .9; save("ig_cut", np.ones((32, 256, 1)), sm((w - np.abs(y)) * 5))
