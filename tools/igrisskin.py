"""0.144: Igris' looks, after the user's pictures (the second one only for his back: the cape and the plume): python tools/igrisskin.py

Writes skins/igris.bbmodel (opens in Blockbench: the pieces are meshes), igris_skin.png (the painted body), igris_parts.png and
igris_cape.png (outside on the left half, lining on the right one, torn at the hem). The cape and the plume themselves are not in the model: they are
cloth and hair, worked out while the game runs (client/IgrisCloth.java).
Model space, in pixels: +Y up, +X HIS RIGHT, -Z ahead. Groups are named after what they follow (FighterSkin.java);
name_... prefixes: low_ = the forearm, up_ = the upper arm, knee_ = halfway thigh/shin, pauldron_ = halfway chest/arm, glow_ = always fully lit.
"""
import json, math, os, uuid, zlib
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../src/main/resources/assets/bgblades/")
S, K = 1024, 5
hx = lambda h: np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)
RED = [hx(c) for c in ("12050F", "2B0818", "480D20", "691428", "8E1E30", "B22C39", "E0544F")]
PALE = [hx(c) for c in ("22060D", "5A0F1B", "8E1D2A", "BE303A", "E04C4A", "FF8272")]
DARK = [hx(c) for c in ("08070A", "110F14", "1B181F", "28242D", "39343F", "524C59")]
STEEL = [hx(c) for c in ("15151B", "24252E", "393B47", "565967", "7E8292", "ABB0BE")]
GEM = [hx(c) for c in ("0B3A44", "14707C", "2FB3BC", "8DF0EE", "E8FFFF")]
rng = np.random.default_rng(144)

atlas = np.zeros((S, S, 4), np.uint8)
shelf = [0, 0, 0]
elements, groups = [], {}


def place(w, h):
    if shelf[0] + w > S: shelf[0] = 0; shelf[1] += shelf[2]; shelf[2] = 0
    x, y = shelf[0], shelf[1]
    assert y + h <= S, "the picture of the parts is full"
    shelf[0] += w; shelf[2] = max(shelf[2], h)
    return x, y


def tones(ramp, t):
    """Whole steps of the ramp, as in the others' looks: no soft shades."""
    t = np.clip(np.round(t), 0, len(ramp) - 1).astype(int)
    return np.array(ramp)[t]


class At:
    """The points of one side while it is painted: p (rest space), n, dist to its four edges (0 start ring, 1, 2 end ring, 3), t along the piece, u across."""


def metal(ramp=RED, light=3.2, rim=(0, 0), lines=(), scales=0, fade=0, shine=True):
    """rim: an ink line at the start and at the end of the plate (how wide, pixels) and the lit edge next to it; lines: grooves at these t; scales: height of the pointed bands engraved in it."""
    def paint(a):
        n = a.n
        q = np.full(a.t.shape, light + 1.0 * n[1] - .75 * n[2] + .3 * n[0] - .55 * abs(n[0]))
        q += .5 * (.5 - a.t) + .25 * np.sin(a.p[..., 1] * 1.1 + a.seed) * np.sin(a.p[..., 0] + a.p[..., 2] + a.seed * 2)
        if fade: q += fade * a.t
        full = a.d[1] + a.d[3]; u = a.d[3] / np.maximum(full, 1e-6)
        if shine and n[2] < -.1 and .2 < abs(n[0]) < .93:  # the light runs down one side of him in one broad hard streak, a thin one on the other
            c = np.abs(u - (.5 + .05 * np.sin(a.p[..., 1] * .7)))
            if n[0] > 0: q = np.where(c < .30, q + 1.3, q); q = np.where(c < .15, np.maximum(q, 5.6), q)
            else: q = np.where(c < .12, q + 1.6, q - .3)
        if scales:
            cx = np.abs(a.p[..., 0])
            k = ((a.p[..., 1] - .42 * cx) / scales) % 1
            q = np.where(k < .13, 0, np.where(k > .84, q + .9, q))
        for l in lines: q = np.where(np.abs(a.t - l) < .04, 0, np.where(np.abs(a.t - l - .08) < .04, q + .9, q))
        for i, w in enumerate(rim):
            if not w or not (a.first, a.last)[i]: continue
            e = a.d[0 if i == 0 else 2]
            q = np.where(e < w * .6, .2, np.where(e < w * .6 + .22, q + 1.0, q))
        return tones(ramp, q)
    return paint


def tip(ramp=RED, light=3.2, start=.35):
    start = 2.0  # (no pale points: his plates are red all over)
    """A spike: red at the root, pale towards the point."""
    def paint(a):
        n = a.n; tone = light + 1.0 * n[1] - .6 * n[2] + .3 * n[0]
        c = tones(ramp, np.full(a.t.shape, tone) + .8 * (a.t - .3))
        g = a.t + .10 * np.sin(a.p[..., 0] * 5 + a.seed) * np.sin(a.p[..., 1] * 6)
        pale = tones(PALE, tone - 1.0 + 2.6 * (a.t - start))
        return np.where((g > start)[..., None], pale, c)
    return paint


def plain(ramp, light=2.0, noise=.4):
    def paint(a):
        n = a.n
        return tones(ramp, light + 1.0 * n[1] - .4 * n[2] + noise * np.sin(a.p[..., 1] * 3.1 + a.seed) * np.sin(a.p[..., 0] * 2.7 + a.p[..., 2] * 3.3))
    return paint


def gem(a):
    n = a.n
    return tones(GEM, np.full(a.t.shape, 1.8 + 1.4 * n[1] - .5 * n[2]) + (np.minimum(a.d[1], a.d[3]) < .15))


def lit(col):
    return lambda a: np.broadcast_to(hx(col), a.t.shape + (3,)).copy()


def fur(a):
    q = 3.1 + 1.0 * a.n[1] - .5 * a.n[2] + .9 * (.5 - a.t) + .5 * np.sin(a.p[..., 0] * 4 + a.p[..., 2] * 5 + a.seed)
    return tones(RED, q)


def loft(group, name, rings, paint, caps=(True, True), hub=None):
    """A piece from rings of as many points each (a ring may shrink to a point): the sides between them and the two ends."""
    rings = [np.array(r, float) for r in rings]
    m = len(rings[0]); N = len(rings) - 1
    seed = (zlib.crc32(name.encode()) % 628) / 100
    verts, faces = [], {}
    clean = lambda v: [round(float(q), 4) for q in v]

    def side(quad, t0, t1, out, cap=None, first=False, last=False):
        quad = np.array(quad, float)
        # the plane
        n = np.cross(quad[2] - quad[0], quad[3] - quad[1])
        if np.linalg.norm(n) < 1e-6: return
        n /= np.linalg.norm(n)
        if n @ out < 0: quad = quad[[1, 0, 3, 2]] if cap is None else quad[::-1]; n = -n
        e1 = quad[1] - quad[0] if np.linalg.norm(quad[1] - quad[0]) > 1e-4 else quad[2] - quad[3]
        e1 = e1 - n * (e1 @ n); e1 /= np.linalg.norm(e1); e2 = np.cross(n, e1)
        q2 = np.stack([(quad - quad[0]) @ e1, (quad - quad[0]) @ e2], 1)
        lo, hi = q2.min(0), q2.max(0)
        w, h = (max(2, int(math.ceil((hi[i] - lo[i]) * K)) + 2) for i in (0, 1))
        x0, y0 = place(w, h)
        X, Y = np.meshgrid((np.arange(w) - .5) / K + lo[0], (np.arange(h) - .5) / K + lo[1])
        a = At(); a.n = n; a.seed = seed; a.first, a.last = first, last
        a.p = quad[0] + X[..., None] * e1 + Y[..., None] * e2
        a.d = []
        for i in range(4):
            p, q = q2[i], q2[(i + 1) % 4]; v = q - p; L = np.linalg.norm(v)
            a.d.append(np.full(X.shape, 9.) if L < 1e-4 else np.abs((X - p[0]) * v[1] - (Y - p[1]) * v[0]) / L)
        s = a.d[0] / np.maximum(a.d[0] + a.d[2], 1e-6)
        if a.d[0].min() > 8: s = 1 - np.clip(a.d[2] / max(a.d[2].max(), 1e-6), 0, 1)
        if a.d[2].min() > 8: s = np.clip(a.d[0] / max(np.linalg.norm((quad[2] + quad[3] - quad[0] - quad[1]) / 2), 1e-6), 0, 1)
        a.t = t0 + (t1 - t0) * np.clip(s, 0, 1)
        if cap is not None: a.t[:] = t0; a.d = [np.full(X.shape, 9.)] * 4
        atlas[y0:y0 + h, x0:x0 + w, :3] = np.clip(paint(a), 0, 255); atlas[y0:y0 + h, x0:x0 + w, 3] = 255
        ids, uv = [], {}
        for v, c in zip(quad, q2):
            if ids and np.linalg.norm(np.array(verts[int(ids[-1][1:])]) - v) < 1e-3: continue
            if len(ids) > 2 and np.linalg.norm(np.array(verts[int(ids[0][1:])]) - v) < 1e-3: continue
            verts.append(clean(v)); k = "v%d" % (len(verts) - 1); ids.append(k)
            uv[k] = [round(x0 + 1 + (c[0] - lo[0]) * K, 3), round(y0 + 1 + (c[1] - lo[1]) * K, 3)]
        if len(ids) >= 3: faces["f%d" % len(faces)] = {"uv": uv, "vertices": ids, "texture": 1}

    mids = [r.mean(0) for r in rings]
    for i in range(N):
        mid = (mids[i] + mids[i + 1]) / 2 if hub is None else np.array(hub, float)
        for j in range(m):
            k = (j + 1) % m; quad = [rings[i][j], rings[i][k], rings[i + 1][k], rings[i + 1][j]]
            side(quad, i / N, (i + 1) / N, np.mean(quad, 0) - mid, first=i == 0, last=i == N - 1)
    for which, r, o in ((0, rings[0], mids[0] - mids[1]), (1, rings[-1], mids[-1] - mids[-2])):
        if not caps[which] or np.ptp(r, 0).max() < 1e-3: continue
        for j in range(1, m - 1, 2):
            q = [r[0], r[j], r[j + 1], r[min(j + 2, m - 1)]]
            side(q, which, which, o, cap=1)
    u = str(uuid.uuid5(uuid.NAMESPACE_OID, "igris" + group + name))
    elements.append({"name": name, "type": "mesh", "uuid": u, "origin": [0, 0, 0], "rotation": [0, 0, 0], "color": 0, "visibility": True, "locked": False,
                     "vertices": {"v%d" % i: v for i, v in enumerate(verts)}, "faces": faces})
    groups.setdefault(group, []).append(u)


def flip(r): return [[-x, y, z] for x, y, z in r]


def pair(group, name, rings, paint, caps=(True, True)):
    limb = group in ("arm", "leg")
    loft(group + "_R" if limb else group, name + "_r", rings, paint, caps)
    loft(group + "_L" if limb else group, name + "_l", [flip(r) for r in rings], paint, caps)


def turn(p, rot, pivot):
    x, y, z = (math.radians(t) for t in rot)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    R = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    return ((np.array(p, float) - pivot) @ R.T + pivot).tolist()


# ----------------------------------------------------------------- the shapes of the rings
def body(y, w, f, b, keel=.0, cx=0., cz=0., tilt=0.):
    """Nine points round a trunk or a limb: a ridge ahead (keel further out), rounded corners. tilt: the front lower (-) or higher (+)."""
    pts = [(0, -f - keel), (w * .58, -f * .86), (w, -f * .30), (w, b * .45), (w * .58, b), (0, b * 1.03), (-w * .58, b), (-w, b * .45), (-w, -f * .30), (-w * .58, -f * .86)]
    return [[cx + x, y + tilt * (-z / max(f, .1)), cz + z] for x, z in pts]


def blade(p, across, thick, w, d, n=4):
    """A flat rhombus round p: half width w along across, half thickness d along thick."""
    p, a, t = np.array(p, float), np.array(across, float), np.array(thick, float)
    a /= np.linalg.norm(a); t /= np.linalg.norm(t)
    return [(p + a * w).tolist(), (p + t * d).tolist(), (p - a * w).tolist(), (p - t * d).tolist()]


def spike(group, name, path, w, d, thick=(0, 0, 1), paint=None, both=True):
    """A flat thorn along a path, from half width w and half thickness d down to a point."""
    P = [np.array(p, float) for p in path]; n = len(P) - 1; rings = []
    for i, p in enumerate(P):
        v = P[min(i + 1, n)] - P[max(i - 1, 0)]; t = np.array(thick, float); a = np.cross(v, t); t2 = np.cross(a, v); k = (1 - i / n) ** .8
        rings.append(blade(p, a, t2, w * k, d * k))
    (pair if both else loft)(group, name, rings, paint or tip())


def plate(group, name, poly, z0, z1, paint, rot=(0, 0, 0), pivot=(0, 0, 0), both=True, inset=.35, bow=0.):
    """A cut-out plate: an outline (x, y), z0 its back and z1 its front, the front a little smaller (bevelled edges). bow: the middle further ahead than the sides."""
    c = np.mean(poly, 0); z1b = z1
    grow = lambda q, k: [c[0] + (q[0] - c[0]) * k, c[1] + (q[1] - c[1]) * k]
    size = np.abs(np.array(poly) - c).max(); k = max(.3, 1 - inset / size)
    ring = lambda q, z: turn([[x, y, z + bow * x * x] for x, y in q], rot, pivot)
    rings = [ring(poly, z0), ring(poly, z0 + (z1 - z0) * .45), ring([grow(q, k) for q in poly], z1)]
    (pair if both else loft)(group, name, rings, paint, (False, True))


def edged(ramp=RED, light=3.4, edge=PALE, lines=False, shine=0):
    """For plates: an ink line round the foot, the bevel lit from above, the face flat; shine: where a streak of light crosses it (x)."""
    def paint(a):
        n = a.n; base = light + 1.0 * n[1] - .7 * n[2] + .2 * n[0]
        if a.t.min() > .99:
            q = base + .35 * np.sin(a.p[..., 1] * 1.3 + a.seed) * np.sin(a.p[..., 0] * 1.1 + a.seed)
            if lines:
                k = (a.p[..., 1] - np.abs(a.p[..., 0]) * .42) % 1.5
                q = np.where(k < .2, 0, np.where(k > 1.3, q + .9, q))
            if shine:
                k = np.abs(np.abs(a.p[..., 0]) - shine - .22 * (a.p[..., 1] % 4 - 2))
                q = np.where(k < .5, q + 1.2, q); q = np.where(k < .2, np.maximum(q, 5.6), q)
            return tones(ramp, q)
        if a.t.min() < .49: return tones(ramp, 0 * a.t)
        return tones(edge, 2.3 + 1.7 * n[1] - .4 * n[2] + .3 * n[0] + 0 * a.t)
    return paint


# ================================================================= the painted body
def paint_skin():
    im = np.zeros((256, 256, 4), np.uint8); k = 4

    def region(u, v, w, h, fn):
        Y, X = np.mgrid[0:h * k, 0:w * k]
        c = fn(X / k, Y / k, w, h)
        im[v * k:(v + h) * k, u * k:(u + w) * k, :3] = np.clip(c, 0, 255); im[v * k:(v + h) * k, u * k:(u + w) * k, 3] = 255

    def limb(u, v, w, h, d, fn):
        for n, (a, b, W, H) in dict(right=(u, v + d, d, h), front=(u + d, v + d, w, h), left=(u + d + w, v + d, d, h), back=(u + 2 * d + w, v + d, w, h), top=(u + d, v, w, d), bottom=(u + d + w, v, w, d)).items():
            region(a, b, W, H, lambda X, Y, ww, hh, n=n: fn(n, X, Y, ww, hh))
    mail = lambda X, Y, l=1.6: tones(DARK, l + ((np.floor(X * 4) + np.floor(Y * 4)) % 2) * .9 - ((Y * 4 % 4) < 1) * .8)
    limb(0, 0, 8, 8, 8, lambda n, X, Y, w, h: tones(DARK, .6 + 0 * X))
    limb(16, 16, 8, 12, 4, lambda n, X, Y, w, h: mail(X, Y))

    def arm(n, X, Y, w, h):  # (seen bare in first person: a whole gauntlet)
        if n == "top": return tones(RED, 3 + 0 * X)
        if n == "bottom": return tones(DARK, 2 + 0 * X)
        q = 3.4 + .8 * ((Y * 1.0 % 1.5) > 1.2) - 1.7 * ((Y % 1.5) < .25) - .8 * (np.abs(X - w / 2) > w / 2 - .3) + .7 * (np.abs(X - w / 2) < .3)
        c = tones(RED, q)
        c = np.where((Y < 5.2)[..., None], mail(X, Y), c)
        c = np.where(((Y > 5.2) & (Y < 5.7) | (Y > 9.2) & (Y < 9.6))[..., None], tones(PALE, 3 + 0 * X), c)
        return np.where((Y > 9.6)[..., None], tones(DARK, 2.2 + 1.2 * ((X % 1) > .3) - 1.2 * ((Y % 1.1) < .25)), c)
    limb(40, 16, 4, 12, 4, arm); limb(32, 48, 4, 12, 4, arm)
    leg = lambda n, X, Y, w, h: mail(X, Y) if n not in ("bottom",) else tones(DARK, 1 + 0 * X)
    limb(0, 16, 4, 12, 4, leg); limb(16, 48, 4, 12, 4, leg)
    return Image.fromarray(im)


# ================================================================= the helmet: a pointed shield on the brow, a slit like a Y, one tall horn and a broken one
def helmet():
    H = "head"; m = metal
    F, X = (0, 0, 1), (1, 0, 0)

    def brow(y, w, f, b, drop):
        r = body(y, w, f, b, .4)
        for i, q in ((0, 1.0), (1, .45), (9, .45)): r[i][1] -= drop * q
        return r
    loft(H, "helm_in", [body(23.5, 2.2, 3.9, 3.0), body(24.7, 3.6, 4.3, 4.2), body(29.6, 4.3, 4.4, 4.5)], lit("060406"), (True, False))
    loft(H, "helm_skull", [brow(29.35, 4.75, 4.9, 4.75, .9), brow(30.6, 4.75, 4.8, 4.8, .3), body(32.2, 4.2, 4.2, 4.5), body(33.5, 2.9, 2.8, 3.4), body(34.2, 1.2, 1.2, 1.6)], m(light=3.0, rim=(.4, 0), lines=(.42,)), (False, True))
    loft(H, "helm_nape", [body(29.6, 4.8, .9, 4.8), body(27.0, 4.75, .9, 4.75), body(24.6, 4.2, .7, 4.1), body(23.2, 4.5, .7, 4.5)], m(light=2.8, rim=(.3, .35), lines=(.36, .68)), (False, False))
    # the cheeks: each a bent plate from the slit round to the ear, its lower edge running down to the chin
    st = lambda x, z, top, low, nx, nz: [[x, top, z], [x, low, z], [x - nx * .45, low, z - nz * .45], [x - nx * .45, top, z - nz * .45]]
    pair(H, "helm_cheek", [st(.5, -5.95, 26.75, 22.6, 0, -1), st(2.1, -5.2, 27.55, 23.3, .3, -.9), st(3.75, -3.7, 28.35, 24.3, .7, -.7), st(4.95, -.9, 28.9, 25.0, 1, 0), st(5.0, .9, 28.7, 25.4, 1, 0)], cheek, (True, True))
    pair(H, "helm_cheek_ridge", [blade((1.1, 23.7, -5.95), (.8, .6, 0), F, .1, .15), blade((2.55, 25.1, -5.25), (.8, .6, 0), F, .5, .35), blade((4.35, 27.6, -3.3), (.6, .6, .5), (.7, 0, -.7), .75, .4), blade((5.2, 29.4, -.6), (0, .5, 1), X, .2, .2)], m(light=3.9, shine=False))
    # the eyes: two white slits, slanting to the nose
    for s in (1, -1):
        r = lambda z, k: [[s * (.85 - k), 26.95 - k * .6, z], [s * (3.35 + k), 28.42 - k * .4, z + .95], [s * (3.35 + k), 28.75 + k, z + .95], [s * (1.15 - k), 27.72 + k, z]]
        loft(H, "glow_halo_" + "rl"[s < 0], [r(-4.55, .16), r(-4.72, .16)], lit("E8564A"), (False, True))
        loft(H, "glow_eye_" + "rl"[s < 0], [r(-4.6, 0), r(-4.86, 0)], lit("FFFFFF"), (False, True))
    # the shield on the brow: from between the eyes up to its own point
    sh = lambda k, dz: [blade((0, y + (y - 31.5) * k * .06, z + dz), X, F, w + k * .35, d) for y, w, d, z in ((27.2, .12, .15, -5.75), (28.9, .95, .6, -5.45), (31.0, 2.25, 1.0, -4.95), (33.0, 2.75, 1.15, -4.3), (34.7, 1.75, .85, -3.6), (37.4, .05, .08, -2.7))]
    loft(H, "brow_seam", sh(1, .45), lit("0B0407"))
    loft(H, "brow_shield", sh(0, 0), shield)
    # his right horn, tall; the left one broken off short
    horn = m(light=3.6, shine=False)
    loft(H, "horn_r", [blade(p, a, t, w, d) for p, a, t, w, d in (((3.3, 29.6, -2.6), (1, .3, 0), F, 1.35, .7), ((4.75, 32.0, -2.7), (1, .45, 0), F, 1.35, .62), ((5.35, 34.8, -2.4), (1, .05, 0), F, 1.12, .52), ((5.15, 37.6, -1.9), (1, -.15, 0), F, .8, .4), ((4.45, 41.0, -1.2), (1, -.3, 0), F, .05, .05))], horn)
    loft(H, "horn_l", [blade(p, a, t, w, d) for p, a, t, w, d in (((-3.3, 29.6, -2.6), (1, -.3, 0), F, 1.35, .7), ((-4.8, 31.8, -2.7), (1, -.5, 0), F, 1.4, .62), ((-5.5, 33.8, -2.4), (1, -.5, 0), F, 1.05, .52), ((-5.55, 35.5, -2.1), (1, -1.6, 0), F, .55, .35))], horn)
    # the fins at the temples
    pair(H, "fin", [blade(p, (0, .35, 1), (1, 0, .2), w, d) for p, w, d in (((4.6, 27.2, -.9), 1.3, .5), ((5.5, 29.2, -.9), 1.35, .42), ((6.25, 31.2, -.5), .85, .32), ((6.55, 33.2, .1), .04, .04))], horn)
    # the comb the plume grows out of
    loft(H, "comb", [blade((0, 34.0, -2.4), X, (0, 1, 0), .35, .4), blade((0, 34.9, .0), X, (0, 1, 0), .95, .8), blade((0, 34.4, 2.8), X, (0, 1, 0), .95, .8), blade((0, 31.8, 4.6), X, (0, 1, .6), .7, .5), blade((0, 28.6, 5.0), X, F, .1, .1)], m(light=3.4))


def cheek(a):
    q = metal(light=3.4)(a)
    edge = np.minimum(a.d[0] * 0 + 9, np.minimum(a.d[1], a.d[3]))  # its upper and lower edges, lit
    q = np.where((edge < .34)[..., None], RED[5], q)
    if a.first: q = np.where((a.d[0] < .3)[..., None], RED[5], q)
    return q


def shield(a):
    n = a.n; q = np.full(a.t.shape, 3.3 + .9 * n[1] + .9 * n[0] - .3 * n[2])
    e = np.minimum(a.d[1], a.d[3])
    x, y = np.abs(a.p[..., 0]), a.p[..., 1]
    q = np.where((x > .5) & (x < 1.9) & (y > 30.4) & (y < 34) & (x < 1.9 - np.abs(y - 32.2) * .5), q - 1.1, q)  # the hollow either side of the ridge
    q = np.where(e < .2, q + 1.4, q)
    return tones(RED, q)


# ================================================================= the trunk
def trunk():
    T = "torso"; m = metal
    loft(T, "chest", [body(24.1, 3.3, 2.0, 2.3), body(23.2, 4.4, 2.8, 2.75, .1), body(21.0, 4.75, 3.35, 2.9, .35), body(19.2, 4.5, 3.1, 2.75, .35), body(18.0, 4.05, 2.7, 2.5, .3)], m(light=2.7, rim=(0, .3), lines=(.5,)), (True, False))
    # the breastplate: two broad halves meeting on a ridge, a second pair of plates sliding out from under them
    plate(T, "breast", [(.12, 23.0), (2.4, 23.6), (4.5, 23.0), (4.85, 21.2), (4.1, 19.6), (2.2, 18.9), (.12, 19.5)], -2.9, -4.05, edged(light=3.5, shine=2.9), (0, -14, 0), (0, 21, -3.4), inset=.5)
    plate(T, "breast_low", [(.12, 19.9), (2.3, 19.5), (4.3, 20.1), (4.15, 18.3), (2.0, 17.2), (.12, 16.5)], -2.7, -3.6, edged(light=3.1, shine=2.6), (0, -14, 0), (0, 18, -3.0), inset=.4)
    plate(T, "collar_bone", [(.9, 24.3), (2.9, 24.5), (4.2, 23.9), (3.2, 23.1), (1.0, 22.9)], -2.6, -3.75, edged(light=3.8), (0, -14, 0), (0, 23, -3.2), inset=.3)
    # the belly: pointed bands, each sliding under the one above
    for i, y in enumerate((17.9, 16.7, 15.5, 14.3)):
        loft(T, "belly_%d" % i, [body(y + .3, 3.9, 2.75, 2.35, .3, tilt=-.7), body(y - 1.25, 4.2, 3.0, 2.5, .5, tilt=-.95)], m(light=3.25 - .1 * i, rim=(0, .3)), (False, False))
    # the dark stars that hold the cape
    star = [(math.cos(math.pi / 2 + i * math.pi / 4) * (1.3 if i % 2 == 0 else .5) + 3.75, math.sin(math.pi / 2 + i * math.pi / 4) * (1.3 if i % 2 == 0 else .5) + 23.0) for i in range(8)]
    plate(T, "star", star, -3.4, -4.3, edged(STEEL, 2.4, STEEL), (0, -20, 0), (3.6, 22.9, -3.6), inset=.45)
    # the neck: dark, two red bands; the torn red cloth lies on the shoulders and leaves the throat free
    loft(T, "neck", [body(23.4, 2.6, 2.2, 2.4), body(26.6, 2.5, 2.1, 2.4)], plain(DARK, .8), (False, False))
    for i, (y, w, f) in enumerate(((26.2, 2.75, 2.35), (25.3, 2.85, 2.5), (24.4, 3.2, 2.75))):
        loft(T, "gorget_%d" % i, [body(y, w - .1, f - .1, 2.5, .25, tilt=-.3), body(y - 1.15, w + .15 + .1 * i, f + .15, 2.65, .35, tilt=-.55)], m(light=3.2, rim=(0, .22)), (False, False))
    n = 17
    for i in range(n):
        g = 2 * math.pi * i / n; c, s = math.sin(g), -math.cos(g)
        if s < -.72: continue
        L = 1.9 + 1.2 * rng.random(); y = 24.7 + .4 * rng.random()
        pts = [np.array([c * (3.2 + r), y + dy, s * (2.7 + r * .8)]) for r, dy in ((0, 0), (1.3, .25), (L + .3, -.5 - .6 * rng.random()), (L + .8, -1.6 - 1.1 * rng.random()))]
        loft(T, "cloth_%d" % i, [blade(p, (-s, 0, c), (c, .8, s), w, .2) for p, w in zip(pts, (.95, 1.1, .75 + .4 * rng.random(), .08))], fur)
    # the back (the cape hides most of it): bands from the shoulders to the belt
    for i, y in enumerate((23.0, 21.3, 19.6, 17.9, 16.2, 14.6)):
        plate(T, "spine_%d" % i, [(-2.6 + .15 * i, y), (2.6 - .15 * i, y), (2.2 - .15 * i, y - 1.2), (0, y - 1.95), (-2.2 + .15 * i, y - 1.2)], -2.45, -2.95, edged(light=3.0), (0, 180, 0), (0, y, 0), both=False, inset=.25)


def waist():
    R = "root"; m = metal
    loft(R, "hips", [body(12.9, 4.2, 2.7, 2.6, .1), body(11.4, 4.75, 2.85, 2.8, .1), body(10.0, 4.4, 2.6, 2.6)], plain(DARK, 1.2), (False, True))
    loft(R, "belt", [body(13.35, 4.5, 3.05, 2.9, .1), body(11.9, 4.75, 3.2, 3.05, .1)], m(DARK, 2.0, (.2, .2)), (True, True))
    plate(R, "buckle", [(-1.35, 13.6), (-.5, 13.35), (0, 13.9), (.5, 13.35), (1.35, 13.6), (1.2, 12.0), (0, 10.4), (-1.2, 12.0)], -3.05, -4.0, edged(STEEL, 3.4, STEEL), both=False, inset=.45)
    # torn red cloth caught in the belt
    for i, (g, L) in enumerate(((34, 1.5), (52, 2.6), (72, 1.9), (92, 2.9), (114, 2.1), (140, 2.6), (-38, 2.3), (-58, 1.6), (-76, 2.7), (-96, 2.0), (-120, 2.9), (-146, 2.1))):
        c, s = math.sin(math.radians(g)), -math.cos(math.radians(g))
        loft(R, "rag_%d" % i, [blade((c * (4.5 + r), y, s * (2.9 + r)), (-s, 0, c), (c, 0, s), w, .15) for r, y, w in ((0, 12.6, 1.0), (.4, 12.0 - L * .4, 1.15), (.5, 11.9 - L, .06))], lambda a: tones(RED, 4.4 + .8 * a.n[1] - .8 * (a.t > .6) + .4 * np.sin(a.p[..., 0] * 4 + a.seed)))


# ================================================================= the arms
def arms():
    A = "arm"; m = metal
    c = 6.2

    def shell(y, w, d, dx=0., drop=.0):
        r = body(y, w, d, d, 0, cx=c + dx)
        for q in r: q[1] -= drop * (q[0] - c)
        return r
    # the shoulder: one broad plate running out into a corner, then bands down the arm, each narrower
    def cap(y, w, d, dx, out=0., lift=0.):
        r = shell(y, w, d, dx, .10)
        for i in (2, 3): r[i][0] += out; r[i][1] += lift
        return r
    top = m(light=3.5, rim=(0, .32), lines=(.40,))
    loft(A + "_R", "pauldron_top_r", [cap(25.6, .8, .9, -.7), cap(25.2, 2.0, 2.1, -.3, .2), cap(24.2, 2.75, 2.85, .1, .55, -.1), cap(22.9, 2.9, 3.05, .25, .45), cap(21.9, 2.9, 3.0, .25, .25)], top, (True, False))
    loft(A + "_L", "pauldron_top_l", [flip(q) for q in (cap(25.9, .8, .9, -.6), cap(25.8, 2.1, 2.2, -.1, 1.7, .9), cap(24.6, 2.8, 2.95, .2, 1.9, .9), cap(22.9, 2.9, 3.1, .3, 1.1, .3), cap(21.7, 2.9, 3.0, .25, .6, .1))], top, (True, False))
    pair(A, "pauldron_neck", [blade((3.0, 24.4, -.1), (0, 0, 1), (0, 1, 0), 1.9, .3), blade((4.0, 25.6, -.1), (0, 0, 1), (.4, 1, 0), 2.0, .35), blade((5.2, 26.1, -.1), (0, 0, 1), (0, 1, 0), 1.5, .3)], m(light=3.4, shine=False))
    for i, (y, w) in enumerate(((22.3, 2.75), (21.2, 2.62), (20.15, 2.5), (19.1, 2.4))):
        pair(A, ("pauldron_" if i < 1 else "up_") + "band_%d" % i, [shell(y, w - .15, w - .1, .05, .06), shell(y - 1.25, w, w + .05, .1, .10)], m(light=3.2 - .1 * i, rim=(0, .3)), (False, True))
    # the elbow, its plate standing off the arm; the forearm: a broad cuff, bands down to the wrist
    pair(A, "low_elbow", [body(18.7, 2.3, 2.3, 2.5, cx=6), body(17.8, 2.75, 2.6, 2.9, .2, cx=6.1), body(16.9, 2.6, 2.5, 2.6, cx=6)], m(light=3.6, rim=(.28, .28)), (True, False))
    pair(A, "low_wing", [blade((8.3, 16.6, .3), (0, 0, 1), (1, 0, 0), .9, .35), blade((9.15, 17.8, .4), (0, 0, 1), (1, .3, 0), 1.7, .4), blade((9.75, 19.0, .7), (0, 0, 1), (1, .3, 0), 1.1, .3), blade((10.0, 19.9, 1.1), (0, 0, 1), (1, 0, 0), .06, .05)], m(light=3.7, shine=False))
    for i, (y, h, w0, w1) in enumerate(((17.1, 1.75, 2.6, 2.72), (15.6, 1.35, 2.42, 2.5), (14.5, 1.2, 2.2, 2.3))):
        pair(A, "low_band_%d" % i, [body(y, w0, w0, w0, .1, cx=6), body(y - h, w1, w1, w1, .15, cx=6, tilt=-.15)], m(light=3.4 - .1 * i, rim=(0, .3)), (False, True))
    # the hand: closed, its fingers towards his side (as the others')
    PV = (6, 12.8, 0); Rt = (0, 90, 0)
    box = lambda a, b: [turn([[a[0], y, a[2]], [b[0], y, a[2]], [b[0], y, b[2]], [a[0], y, b[2]]], Rt, PV) for y in (b[1], a[1])]
    pair(A, "low_palm", box((3.95, 11.95, -1.9), (8.05, 13.6, 2.05)), plain(DARK, 1.4))
    pair(A, "low_knuckles", box((3.85, 12.75, -2.4), (8.15, 13.8, 1.4)), m(light=3.6, rim=(0, .2)))
    for i in range(4):
        x = 3.95 + i * 1.04
        pair(A, "low_finger_%d" % i, box((x, 11.6, -2.55 - .12 * (i in (1, 2))), (x + .92, 13.0, .1)), m(light=3.1, rim=(0, .18), lines=(.5,)))
    pair(A, "low_thumb", box((6.6, 13.1, -2.95), (7.7, 14.1, -1.3)), m(light=3.4))


# ================================================================= the legs
def legs():
    L = "leg"; m = metal
    c = 2.05
    r = lambda y, w, f, b, k=.0, t=0.: body(y, w, f, b, k, cx=c, tilt=t)
    pair(L, "thigh", [r(12.3, 2.05, 2.2, 2.2), r(9.5, 2.1, 2.1, 2.1), r(6.4, 2.0, 2.0, 2.0)], plain(DARK, 1.2), (False, False))
    # long plates down the thigh, pointed ahead
    for i, y in enumerate((12.1, 10.8, 9.5, 8.2)):
        pair(L, "cuisse_%d" % i, [r(y, 2.25, 2.35, 2.3, .1, -.25), r(y - 1.6, 2.42 - .04 * i, 2.6 - .04 * i, 2.4, .3, -.45)], m(light=3.3 - .08 * i, rim=(0, .3)), (False, False))
    # two bands from the belt over the hip
    for i, (y, x) in enumerate(((12.7, 4.3), (11.4, 4.55))):
        pair(L, "hip_%d" % i, [blade((x - .15, y, 0), (0, 0, 1), (1, 0, 0), 2.2, .35), blade((x + .3, y - .9, 0), (0, 0, 1), (1, 0, 0), 2.35, .42), blade((x + .35, y - 1.8, 0), (0, 0, 1), (1, 0, 0), 1.3, .3)], m(light=3.5 - .2 * i, rim=(0, .25), shine=False))
    # the knee: a plate standing up into a point
    pair(L, "knee_cop", [r(7.5, 2.35, 2.55, 2.3, .2), r(6.2, 2.6, 2.95, 2.35, .5), r(5.0, 2.4, 2.6, 2.3, .2)], m(light=3.5, rim=(.3, .3)), (False, False))
    pair(L, "knee_point", [blade((c, 4.9, -3.0), (1, 0, 0), (0, 0, 1), .4, .25), blade((c, 6.4, -3.6), (1, 0, 0), (0, 0, 1), 1.6, .7), blade((c, 7.6, -3.55), (1, 0, 0), (0, 0, 1), 1.35, .5), blade((c, 9.1, -3.75), (1, 0, 0), (0, 0, 1), .05, .05)], m(light=3.9, shine=False))
    pair(L, "knee_wing", [blade((4.45, 5.4, .1), (0, 0, 1), (1, 0, 0), .8, .3), blade((5.0, 6.4, .3), (0, 0, 1), (1, 0, 0), 1.35, .35), blade((5.35, 7.9, .9), (0, 0, 1), (1, 0, 0), .06, .05)], m(light=3.6, shine=False))
    # the greave: one plate with a ridge, bands over the ankle
    pair(L, "greave", [r(5.5, 2.35, 2.5, 2.45, .3), r(3.9, 2.4, 2.45, 2.6, .5), r(2.0, 2.05, 2.1, 2.1, .3)], m(light=3.4, rim=(.3, .3)), (False, False))
    plate(L, "shin", [(.95, 5.2), (2.05, 5.7), (3.15, 5.2), (2.85, 3.0), (2.05, 1.6), (1.25, 3.0)], -2.55, -3.35, edged(light=3.8), inset=.35)
    foot = lambda z, w, h, y0=0.: [[c - w, y0, z], [c - w, y0 + h * .55, z], [c - w * .5, y0 + h, z], [c + w * .5, y0 + h, z], [c + w, y0 + h * .55, z], [c + w, y0, z]]
    pair(L, "shoe", [foot(2.55, 1.6, 1.5), foot(1.2, 2.1, 2.2), foot(-1.6, 2.15, 1.9), foot(-3.4, 1.7, 1.15), foot(-5.2, .12, .3, .1)], m(light=3.1, shine=False))
    for i, (z, w, h) in enumerate(((-1.0, 2.25, 2.2), (-2.2, 2.1, 1.8), (-3.3, 1.8, 1.35))):
        pair(L, "lame_%d" % i, [foot(z + .7, w * .97, h), foot(z - .55, w, h * .93)], m(light=3.4, rim=(0, .25), shine=False), (True, True))
    pair(L, "ankle", [r(2.6, 2.1, 2.2, 2.2, .1), r(1.35, 2.35, 2.45, 2.4, .2)], m(light=3.4, rim=(0, .28)), (True, True))


# ================================================================= the cape: outside (left half) and lining (right half), 256 x 512 each
def cape():
    W, H = 256, 512
    yy, xx = np.mgrid[0:H, 0:W]; v, u = (yy + .5) / H, (xx + .5) / W

    def noise(cx, cy, seed):
        r = np.random.default_rng(seed); g = r.random((cy + 2, cx + 2)); X, Y = u * cx, v * cy
        i, j = X.astype(int), Y.astype(int); fx, fy = X - i, Y - j; fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        return (g[j, i] * (1 - fx) + g[j, i + 1] * fx) * (1 - fy) + (g[j + 1, i] * (1 - fx) + g[j + 1, i + 1] * fx) * fy
    cloud = noise(5, 8, 1) * .5 + noise(13, 21, 2) * .3 + noise(34, 60, 3) * .2
    thread = noise(120, 14, 4) * .6 + noise(70, 240, 5) * .4
    # the hem: long tatters between deep cuts, frayed
    r = np.random.default_rng(9); edge = np.zeros(W); x = 0
    while x < W:
        w = int(r.integers(13, 34)); d = r.uniform(.82, 1.0); base = r.uniform(.78, .88); m = r.uniform(.3, .7)
        for i in range(x, min(W, x + w)):
            k = (i - x) / w; k = k / m if k < m else (1 - k) / (1 - m); edge[i] = base + (d - base) * k ** .8
        x += w
    SLITS = (3, 7, 10, 13)  # (between which columns of the 17: IgrisCloth.SLITS)
    for c in SLITS:
        for i in range(W):
            q = abs((i + .5) / W * 16 - c - .5)
            if q < .62: edge[i] = min(edge[i], .70 + .16 * (q / .62) ** 1.6)
    edge += (noise(90, 1, 6)[0] - .5) * .05
    a = v < edge[None, :]
    for _ in range(13):  # holes, more of them near the hem
        cx, cy = r.uniform(.06, .94), 1 - abs(r.normal(0, .13)) - .10; rx, ry = r.uniform(.008, .03), r.uniform(.012, .035)
        q = ((u - cx) / rx) ** 2 + ((v - cy) / ry) ** 2 + (noise(60, 110, 7) - .5) * 2.2
        a &= q > 1
    near = np.clip((edge[None, :] - v) / .12, 0, 1)  # 0 at the hem
    a &= ~((u < .012 + .02 * noise(1, 40, 8)) | (u > .988 - .02 * noise(1, 40, 11))) | (v < .25)

    def ramp(cols, t):
        t = np.clip(np.round(t * 2) / 2, 0, len(cols) - 1); i = np.minimum(t.astype(int), len(cols) - 2); f = (t - i)[..., None]; c = np.array(cols)
        return c[i] * (1 - f) + c[i + 1] * f
    OUTER = [hx(c) for c in ("12040A", "2C070D", "4E0C13", "74131A", "981E20", "B83229")]
    INNER = [hx(c) for c in ("06060B", "0D0E17", "161926", "222638", "313750")]
    t = 3.9 - 1.3 * v + (cloud - .5) * 1.7 + (thread - .5) * .9
    t -= 2.4 * (1 - near) ** 1.5 + 1.6 * np.clip((noise(22, 40, 12) - .62) * 6, 0, 1) * np.clip((v - .55) * 3, 0, 1)  # burnt
    out = ramp(OUTER, t)
    seam = (np.abs(u - .035) < .008) | (np.abs(u - .965) < .008) | (v < .012)
    out = np.where(seam[..., None], ramp([hx("5A2A1C"), hx("9A5B3A"), hx("C99264")], 1.2 + (thread - .5) * 2), out)
    inn = ramp(INNER, 2.1 - .7 * v + (cloud - .5) * 1.6 + (thread - .5) * .8 - 1.0 * (1 - near))
    im = np.zeros((H, W * 2, 4), np.uint8)
    im[:, :W, :3] = np.clip(out, 0, 255); im[:, W:, :3] = np.clip(inn, 0, 255)
    im[:, :W, 3] = im[:, W:, 3] = np.where(a, 255, 0)
    return Image.fromarray(im)


def plume():
    """64 x 128: u round the lock, v from the root to the tip."""
    v, u = np.mgrid[0:128, 0:64]; v = v / 128; u = u / 64
    r = np.random.default_rng(5); st = r.random(64); st = (st + np.roll(st, 1)) / 2
    t = 1.9 + 2.0 * st[None, :] + 1.0 * np.sin(v * 3.0) + .5 * np.sin(v * 21 + st[None, :] * 9) - 1.5 * np.clip(.1 - v, 0, .1) * 10
    H = [hx(c) for c in ("2A0408", "4E080D", "760D13", "9C1419", "BE2222", "DE4038")]
    im = np.zeros((128, 64, 4), np.uint8); im[..., :3] = tones(H, t); im[..., 3] = 255
    return Image.fromarray(im)


if __name__ == "__main__":
    import base64, io
    helmet(); trunk(); waist(); arms(); legs()
    skin = paint_skin(); parts = Image.fromarray(atlas)
    T = OUT + "textures/entity/"
    skin.save(T + "igris_skin.png"); parts.save(T + "igris_parts.png"); cape().save(T + "igris_cape.png"); plume().save(T + "igris_plume.png")

    def src(im): b = io.BytesIO(); im.save(b, "PNG"); return "data:image/png;base64," + base64.b64encode(b.getvalue()).decode()
    base = [e for e in json.load(open(OUT + "skins/null.bbmodel"))["elements"] if e["name"].startswith("base_")]  # (the plain body: only to look at)
    out = [{"name": g, "origin": [0, 0, 0], "uuid": str(uuid.uuid5(uuid.NAMESPACE_OID, "igris-g-" + g)), "export": True, "isOpen": False, "children": c} for g, c in groups.items()]
    out.append({"name": "base", "origin": [0, 0, 0], "uuid": str(uuid.uuid5(uuid.NAMESPACE_OID, "igris-g-base")), "export": True, "isOpen": False, "children": [e["uuid"] for e in base]})
    tex = [{"name": n, "id": str(i), "width": im.width, "height": im.height, "uv_width": S, "uv_height": S, "visible": True, "render_mode": "default", "uuid": str(uuid.uuid5(uuid.NAMESPACE_OID, n)), "source": src(im)}
           for i, (n, im) in enumerate((("igris_skin.png", skin), ("igris_parts.png", parts)))]
    json.dump({"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": "igris", "resolution": {"width": S, "height": S}, "elements": base + elements, "outliner": out, "textures": tex},
              open(OUT + "skins/igris.bbmodel", "w", newline="\n"), separators=(",", ":"))
    print(len(elements), "pieces,", sum(len(e["faces"]) for e in elements), "sides, picture used to", shelf[1] + shelf[2], "of", S)
    # the icon of the wheel: his helmet, on dark red
    os.environ["BGWHO"] = "igris"
    import seiranpreview as sp
    face = np.array(sp.render(24, -4, "stand", 25, 31.5, 512, 512)).astype(float)
    y, x = np.mgrid[0:512, 0:512] / 255.5 - 1; r = np.hypot(x, y)
    bg = (np.abs(face - (45, 25, 45)).max(-1) < 1)[..., None]
    halo = np.clip(1.15 - r, 0, 1)[..., None] * np.array([150, 22, 30]) + np.array([22, 4, 8])
    # (the plume, behind him)
    for i in range(26):
        k = np.linspace(0, 1, 500); w = .035 * (1 - k) ** .6; o = (i - 13) / 13
        px, py = .05 - 1.15 * k + .05 * np.sin(i), -.42 - (.62 + .10 * o) * np.sin(k * 2.2) + 1.25 * k ** 2.2 + .10 * o * k
        for a, b, c, e in zip(px, py, w, k): halo[(np.hypot(x - a, y - b) < c)] = hx(("7E0E12", "A81718", "D02A22")[i % 3]) * (1 - .35 * e)
    face = np.where(bg, halo, np.minimum(255, face * 1.12))
    Image.fromarray(face.astype(np.uint8)).convert("RGBA").resize((256, 256), Image.LANCZOS).save(OUT + "textures/gui/character_igris.png")
