"""0.171: Muichiro's katana and its scabbard, after the user's two pictures: python tools/muichirokatana.py  (before tools/muichiroskin.py: his icon shows it)

Writes skins/muichiro_katana.bbmodel and muichiro_katana_parts.png (not to be touched by hand). In its own space, in pixels: the guard at the
origin, the blade towards -z, its edge down (-y), the hilt towards +z. Two groups, so that the sword can leave the scabbard (the M1s, when the user
asks for them): "torso" = the sword, "root" = the scabbard (names the game's reader knows; client/MuichiroKatana.java).
HIP = how both hang at his left hip (the user's wish), in the space of the model at rest: hilt ahead, edge up.
"""
import math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont
import igrisskin as G
from igrisskin import loft, tones, hx

GREEN = [hx(c) for c in ("0A1814", "12291F", "1D4132", "2C5C47", "4C8067")]
LIME = [hx(c) for c in ("22481F", "356A2B", "4B8639", "76A85C", "B4CDA0")]
INK = [hx(c) for c in ("07080A", "101215", "1B1E23", "2B2F36", "4A505A")]
WHITE = [hx(c) for c in ("8E93A0", "B9BDC8", "DADDE4", "F0F1F5", "FFFFFF")]
SILVER = [hx(c) for c in ("4C525C", "7D858F", "AEB5BD", "D6DBE0", "FAFCFD")]
GOLD = [hx(c) for c in ("4A3214", "7A5526", "A97C3E", "CFA25C", "F0D094")]
LONG, SHEATH = 30.0, 30.6
rise = lambda s: .0026 * s * s  # (its curve: s = from the guard towards the point)


def hip():
    """A 3 x 4 matrix, row after row: from the sword's own space to him at rest."""
    dip, out = math.radians(16), math.radians(4)
    d = np.array([-math.sin(out) * math.cos(dip), -math.sin(dip), math.cos(out) * math.cos(dip)]); u = np.array([0, 1, 0]) - d * d[1]; u /= np.linalg.norm(u)
    y, z = -u, -d; x = np.cross(y, z); at = np.array([-5.9, 13.6, -4.5])  # (outside the thigh and the haori over it)
    return [round(float(q), 5) for i in range(3) for q in (x[i], y[i], z[i], at[i])]


def light(a, q=2.0): return np.full(a.t.shape, q + .9 * a.n[1] + .3 * abs(a.n[0]))


def writing():
    """The four signs cut in the blade by the guard, one below the other towards the point (as in the first picture)."""
    for f in ("YuGothB.ttc", "msgothic.ttc", "simsun.ttc", "msyh.ttc"):
        if os.path.exists("C:/Windows/Fonts/" + f): font = ImageFont.truetype("C:/Windows/Fonts/" + f, 60); break
    else: return None
    im = Image.new("L", (256, 64)); d = ImageDraw.Draw(im)
    for i, c in enumerate("惡鬼滅殺"): d.text((i * 64 + 32, 32), c, 255, font, "mm")
    return np.array(im)


def sword():
    T = "torso"; signs = writing(); G.K = 24
    def steel(a):
        s = -a.p[..., 2]; v = a.p[..., 1] - rise(s)  # (v: -.55 = the edge, .45 = the back)
        q = 1.2 + .9 * a.n[1] + .4 * abs(a.n[0]) + .5 * ((s * 7 + v * 2) % 3 < .4); c = tones(INK, q + 0 * s)
        if a.n[1] > .8: return c
        # the green flame along the edge: rounded tongues that lean back to the hilt
        w = np.clip(v + .55, 0, 1); k = ((s + 1.1 * w ** 1.5) / 1.12) % 1; into = (w < .22) | (k < .88 * np.clip(1 - w / .74, 0, 1) ** .55)
        g = np.where(v < -.43, 3.6, np.where(v < -.34, 2.7, 2.0)); c = np.where(into[..., None], tones(LIME, g), c)
        if signs is not None:
            X = np.clip(((s - .95) / .62 * 64), 0, 255).astype(int); Y = np.clip((.38 - v) / .58 * 64, 0, 63).astype(int)
            if a.n[0] < 0: Y = 63 - Y; X = X // 64 * 64 + 63 - X % 64
            c = np.where(((signs[Y, X] > 110) & (s > .95) & (s < .95 + 4 * .62) & (v < .38) & (v > -.2))[..., None], tones(WHITE, 3 + 0 * s), c)
        return c
    def ring(s, edge=-.55, back=.45, w=.15): r = rise(s); return [[w * .8, r + back, -s], [w, r + max(edge, .12), -s], [0, r + edge, -s], [-w, r + max(edge, .12), -s], [-w * .8, r + back, -s]]
    loft(T, "blade", [ring(s) for s in (.2, 2.8, 5.6, 8.4, 11.2, 14, 16.8, 19.6, 22.4, 25.2, 27.4, 28.6)] + [ring(29.35, -.30), ring(29.8, .06, w=.12), ring(LONG, .40, .42, .03)], steel)
    G.K = 16
    box = lambda s, w, h, l: [[w, h, -s], [w, l, -s], [-w, l, -s], [-w, h, -s]]
    loft(T, "habaki", [box(.1, .24, .50, -.60), box(.85, .22, .50, -.60)], lambda a: tones(GOLD, light(a, 2.2) - .8 * (np.abs(-a.p[..., 2] - .72) < .06)))
    # the guard: a star of eight petals, green with a silver rim, a gold stud in each
    G.K = 22; far, near, half = 1.72, 1.20, math.pi / 8
    for i in range(8):
        g = i * math.pi / 4 + half; at = lambda r, w: np.array([r * math.cos(g + w), r * math.sin(g + w)]); A, B, C = at(near, -half), at(far, 0), at(near, half)
        def petal(a, g=g):
            if abs(a.n[2]) < .5: return tones(SILVER, light(a, 2.4))
            x, y = a.p[..., 0], a.p[..., 1]; along = x * math.cos(g) + y * math.sin(g); w = np.abs(-x * math.sin(g) + y * math.cos(g))
            tx, ty = near * math.cos(half) - far, near * math.sin(half); L = math.hypot(tx, ty); d = np.abs((along - far) * ty - w * tx) / L
            c = tones(GREEN, 2.2 + .8 * (along > .85) - .9 * (w > along * math.tan(half) - .05))
            c = np.where((d < .30)[..., None], tones(INK, 0 * d), c); c = np.where((d < .22)[..., None], tones(SILVER, 3.2 - .9 * (d > .16) + .6 * (d < .06)), c)
            return np.where((np.hypot(along - .92, w) < .10)[..., None], tones(GOLD, 3 + 0 * d), c)
        z = .17 if i % 2 else .13  # (one over the next, as folded)
        loft(T, "guard_%d" % i, [[[0, 0, z], [*A, z], [*B, z], [*C, z]], [[0, 0, -z], [*A, -z], [*B, -z], [*C, -z]]], petal)
    # the hilt: white cord, a stretch of green cord crossed in lozenges, dark green ends
    G.K = 18
    oval = lambda z, w, h: [[w * math.cos(k * math.pi / 4 + .3927), rise(z) + h * math.sin(k * math.pi / 4 + .3927), z] for k in range(8)]
    def grip(a):
        z = a.p[..., 2]; g = np.arctan2(a.p[..., 1] - rise(z), a.p[..., 0] * 1.3) / math.pi * 4
        c = tones(WHITE, light(a, 2.5) - 1.1 * ((z + .015 * g) % .24 < .07)); k, j = (z / .52 + g / 2) % 1, (z / .52 - g / 2) % 1
        green = tones(GREEN, light(a, 2.0) + .9 * ((k < .24) | (j < .24))); green = np.where(((k > .42) & (k < .82) & (j > .42) & (j < .82))[..., None], tones(INK, 0 * z), green)
        c = np.where(((z > 2.3) & (z < 5.9))[..., None], green, c); return np.where((np.minimum(np.abs(z - 2.3), np.abs(z - 5.9)) < .06)[..., None], tones(INK, 0 * z), c)
    loft(T, "hilt", [oval(z, .43, .56) for z in (.45, 2.3, 4.1, 5.9, 8.0)], grip, (False, False))
    cap = lambda a: tones(GREEN, light(a, 2.2)); band = lambda a: tones(SILVER, light(a, 2.4))
    loft(T, "collar", [oval(.12, .50, .64), oval(.48, .49, .62)], cap); loft(T, "pommel_ring", [oval(7.92, .50, .64), oval(8.06, .50, .64)], band); loft(T, "pommel", [oval(8.04, .50, .63), oval(8.56, .49, .62), oval(8.7, .36, .48)], cap)


def scabbard():
    R = "root"; G.K = 16; r = np.random.default_rng(8); marks = [(1.9 + i * 1.32 + r.uniform(-.15, .15), *r.uniform(0, 6.28, 4), r.uniform(.13, .22)) for i in range(21)]
    oval = lambda s, w=.47, h=.70: [[w * math.cos(k * math.pi / 4 + .3927), rise(s) - .05 + h * math.sin(k * math.pi / 4 + .3927), -s] for k in range(8)]
    def lacquer(a):
        s = -a.p[..., 2]; g = np.arctan2(a.p[..., 1] - rise(s) + .05, a.p[..., 0] * 1.4); c = tones(INK, light(a, 1.1) + .9 * (np.abs(np.sin(g) - .75) < .08))
        for at, p0, p1, p2, p3, w in marks:  # white strokes torn across it
            d = np.abs(s - at - .42 * np.sin(g + p0) - .20 * np.sin(2 * g + p1)); wide = w + .16 * np.sin(3 * g + p2) + .07 * np.sin(7 * g + p3)
            c = np.where((d < wide)[..., None], tones(WHITE, light(a, 2.7)), c)
        return c
    loft(R, "lacquer", [oval(s) for s in (.55, 2.4, 4.8, 7.2, 9.6, 12, 14.4, 16.8, 19.2, 21.6, 24, 26.4, 28, 29.6)], lacquer, (False, False))
    cap = lambda a: tones(GREEN, light(a, 2.2) - .9 * (np.minimum(a.d[0], a.d[2]) < .08))
    loft(R, "mouth", [oval(.17, .55, .79), oval(.75, .54, .78)], cap); loft(R, "end", [oval(29.5, .54, .78), oval(SHEATH - .25, .53, .76), oval(SHEATH, .38, .58)], cap)
    # the cord that ties it to his belt
    cord = lambda a: tones(GREEN, light(a, 2.6) - 1.2 * ((-a.p[..., 2] + .12 * np.arctan2(a.p[..., 1], a.p[..., 0])) % .3 < .09))
    loft(R, "cord", [oval(2.5, .58, .81), oval(3.4, .58, .81)], cord)
    knot = lambda x: [[x, .30, -2.55], [x, .30, -3.35], [x, -.35, -3.35], [x, -.35, -2.55]]
    loft(R, "knot", [knot(.5), knot(1.6)], cord)  # (towards his body, against the belt)


if __name__ == "__main__":
    import muichiroskin as M
    M.clean(); sword(); scabbard(); parts = Image.fromarray(G.atlas.copy()); parts.save(G.OUT + "textures/entity/muichiro_katana_parts.png")
    M.write("muichiro_katana", [("muichiro_katana_parts.png", parts), ("muichiro_katana_parts.png", parts)], False)
