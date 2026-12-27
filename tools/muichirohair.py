"""0.178: Muichiro's hair (the user's four pictures): charcoal, drawn up to a high tail tied with a dark cord, big curved tufts over the brow, long locks before
the ears, all the long ends green. Used by muichiroskin.py, which writes it all; what of the tail swings is in locks() (client/MuichiroCloth moves it).

Every piece is a net of points with ONE picture laid over all of it (no seams between its sides); its name starts with "soft_": the game gives it rounded light
(FighterSkin.mesh). Model space of the cube head, pixels: +Y up, +X HIS RIGHT, -Z ahead; FighterSkin.shapeMuichiro makes it smaller with the head.
"""
import base64, io, json, os
import math, uuid, zlib
import numpy as np
from PIL import Image, ImageDraw

hx = lambda h: np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)], float)
W, H = 1024, 2048  # its place on the sheet: the right half
elements, groups, patches = [], {}, []
sm = lambda a, b, x: (lambda t: t * t * (3 - 2 * t))(np.clip((x - a) / (b - a), 0, 1))


def mix(ramp, q):
    """Between the tones, not from one to the next."""
    q = np.clip(q, 0, len(ramp) - 1.001); i = q.astype(int); R = np.array(ramp); k = (q - i)[..., None]
    return R[i] * (1 - k) + R[i + 1] * k


def table(x, rows):
    """Smooth values between the rows of a table (first column = where)."""
    rows = sorted(rows); X = [r[0] for r in rows]; out = []
    for j in range(1, len(rows[0])):
        Y = np.array([r[j] for r in rows], float); m = np.gradient(Y, X); i = int(np.clip(np.searchsorted(X, x) - 1, 0, len(X) - 2)); h = X[i + 1] - X[i]; t = min(1, max(0, (x - X[i]) / h))
        out.append((2 * t ** 3 - 3 * t * t + 1) * Y[i] + (t ** 3 - 2 * t * t + t) * h * m[i] + (3 * t * t - 2 * t ** 3) * Y[i + 1] + (t ** 3 - t * t) * h * m[i + 1])
    return out


def curve(P, n):
    P = [np.array(p, float) for p in P]; P = [2 * P[0] - P[1]] + P + [2 * P[-1] - P[-2]]; out = []
    for i in range(n + 1):
        q = i / n * (len(P) - 3); k = min(int(q), len(P) - 4); t = q - k; a, b, c, d = P[k:k + 4]
        out.append(.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3))
    return np.array(out)


def sample(A, h, w):
    """The net seen at h x w places."""
    r = np.linspace(0, A.shape[0] - 1, h); c = np.linspace(0, A.shape[1] - 1, w); i = np.minimum(r.astype(int), A.shape[0] - 2); j = np.minimum(c.astype(int), A.shape[1] - 2); a = (r - i)[:, None, None]; b = (c - j)[None, :, None]
    g = lambda x, y: A[np.ix_(i + x, j + y)]
    return (g(0, 0) * (1 - b) + g(0, 1) * b) * (1 - a) + (g(1, 0) * (1 - b) + g(1, 1) * b) * a


HAT = dict(mid=(0, 32.5, -.3), bow=math.radians(14), wide=10.6, high=5.5, sink=1.2)  # as in muichirohat.js: change both


def under(P):
    """The hair that would come through the hat lies pressed under it (0.187); all the rest stays as it was."""
    c, s = math.cos(HAT["bow"]), math.sin(HAT["bow"]); q = P - HAT["mid"]; h = q[..., 1] * c - q[..., 2] * s; z = q[..., 1] * s + q[..., 2] * c; r = np.hypot(q[..., 0], z)
    top = HAT["high"] * np.clip(1 - r / HAT["wide"], 0, 1) ** HAT["sink"] - .30
    free = top - h; low = np.where(free < .55, .10 + .45 * np.exp(np.minimum(0, free - .55) / 2.5), free); out = P.copy(); d = low - free
    out[..., 1] -= d * c; out[..., 2] += d * s; return out


def hat():
    """The hat made in Blockbench (tools/muichiro_hat.bbmodel, from muichirohat.js), on his head."""
    m = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "muichiro_hat.bbmodel"), encoding="utf8")); im = Image.open(io.BytesIO(base64.b64decode(m["textures"][0]["source"].split(",")[1]))).convert("RGB")
    patches.append(np.array(im)); n = len(patches) - 1
    for e in m["elements"]:
        o = np.array(e.get("origin", (0, 0, 0)), float); add("head", e["name"], {i: [round(float(t), 4) for t in np.array(v) + o] for i, v in e["vertices"].items()}, {k: dict(uv=f["uv"], vertices=f["vertices"], texture=1) for k, f in e["faces"].items()}, n)


def net(group, name, P, paint, closed=True, k=20, flat=False, out=None):
    """P[row][column]; closed: round and back to the first column. paint(p, n, u, v) -> colours. out: a point (or line per row) it looks away from."""
    P = under(np.array(P, float))
    if closed: P = np.concatenate([P, P[:, :1]], 1)
    R, C = P.shape[:2]; F = np.cross(P[1:, 1:] - P[:-1, :-1], P[1:, :-1] - P[:-1, 1:])
    mid = (P[1:, 1:] + P[:-1, :-1] + P[1:, :-1] + P[:-1, 1:]) / 4; o = np.array(out, float) if out is not None else P[:, :-1].mean(1)[:-1, None] * .5 + P[:, :-1].mean(1)[1:, None] * .5
    if (F * (mid - o)).sum() < 0: P = P[:, ::-1]; F = -F[:, ::-1]
    N = np.zeros_like(P)
    for a, b in ((0, 0), (0, 1), (1, 0), (1, 1)): N[a:R - 1 + a, b:C - 1 + b] += F
    if closed: N[:, 0] = N[:, -1] = N[:, 0] + N[:, -1]
    for r in (0, -1):
        if np.ptp(P[r], 0).max() < 1e-6: N[r] = N[r].sum(0)
    N /= np.maximum(1e-9, np.linalg.norm(N, axis=-1))[..., None]
    w = int(np.clip(np.linalg.norm(np.diff(P, axis=1), axis=-1).sum(1).max() * k, 6, W - 4)); h = int(np.clip(np.linalg.norm(np.diff(P, axis=0), axis=-1).sum(0).max() * k, 6, H - 4))
    p, n = sample(P, h, w), sample(N, h, w); n /= np.maximum(1e-9, np.linalg.norm(n, axis=-1))[..., None]
    v, u = np.mgrid[0:h, 0:w]; col = np.clip(paint(p, n, u / max(1, w - 1), v / max(1, h - 1)), 0, 255)
    patches.append(np.pad(col, ((1, 1), (1, 1), (0, 0)), "edge").astype(np.uint8))
    ids, verts = {}, {}
    def vid(r, c, f):
        q = tuple(round(float(t), 4) for t in P[r, c]); key = (q, f if flat else -1)
        if key not in ids: ids[key] = "v%d" % len(ids); verts[ids[key]] = list(q)
        return ids[key]
    faces = {}
    for r in range(R - 1):
        for c in range(C - 1):
            q, uv = [], {}
            for a, b in ((0, 0), (0, 1), (1, 1), (1, 0)):
                i = vid(r + a, c + b, r * C + c)
                if i in q: continue
                q.append(i); uv[i] = [1.5 + (c + b) / (C - 1) * (w - 1), 1.5 + (r + a) / (R - 1) * (h - 1)]
            if len(q) >= 3: faces["f%d" % len(faces)] = {"uv": uv, "vertices": q, "texture": 1}
    add(group, name, verts, faces, len(patches) - 1)


def add(group, name, verts, faces, patch):
    uid = str(uuid.uuid5(uuid.NAMESPACE_OID, "muichiro3" + group + name))
    elements.append({"patch": patch, "name": "soft_" + name, "type": "mesh", "uuid": uid, "origin": [0, 0, 0], "rotation": [0, 0, 0], "color": 0, "visibility": True, "locked": False, "vertices": verts, "faces": faces}); groups.setdefault(group, []).append(uid)


def twin(group, name, P, paint, **kw):
    """On his right and mirrored on his left, with the same picture."""
    net(group, name + "_r", P, paint, **kw); e = elements[-1]
    add(group, name + "_l", {i: [-v[0], v[1], v[2]] for i, v in e["vertices"].items()}, {i: dict(f, vertices=f["vertices"][::-1]) for i, f in e["faces"].items()}, e["patch"])


def pack():
    """The pictures of all the pieces, the tall ones first, on one sheet."""
    im = np.zeros((H, W, 4), np.uint8); at = {}; x = y = tall = 0
    for i in sorted(range(len(patches)), key=lambda i: -patches[i].shape[0]):
        h, w = patches[i].shape[:2]
        if x + w > W: x = 0; y += tall; tall = 0
        assert y + h <= H, "the picture is full"
        im[y:y + h, x:x + w, :3] = patches[i]; im[y:y + h, x:x + w, 3] = 255; at[i] = (x, y); x += w; tall = max(tall, h)
    for e in elements:
        a, b = at[e.pop("patch")]; e["faces"] = {k: dict(f, uv={v: [round(q[0] + a + W, 2), round(q[1] + b, 2)] for v, q in f["uv"].items()}) for k, f in e["faces"].items()}
    print("picture used to", y + tall, "of", H)
    return Image.fromarray(im)


def ring(y, w, f, b, n=28, e=1., cx=0., cz=0., ef=None):
    """w half width, f ahead, b behind; e < 1 = squarer (ef: ahead)."""
    out = []
    for i in range(n):
        g = 2 * math.pi * i / n; c, s = math.cos(g), math.sin(g); q = (ef or e) if s < 0 else e; x = math.copysign(abs(c) ** q, c); z = math.copysign(abs(s) ** q, s); out.append([cx + w * x, y, cz + (b if s > 0 else f) * z])
    return np.array(out)


def light(n, q, up=.7, front=.35, side=.0): return q + up * n[..., 1] - front * n[..., 2] + side * n[..., 0]


HAIR = [hx(c) for c in ("08080B", "131317", "1E1E24", "2D2E36", "4E505B", "8A8C98")]
GREEN = [hx(c) for c in ("10301F", "1D5238", "2F754E", "4A9468", "82BF99")]
TIE, AXIS = np.array([0, 32.3, 4.5]), np.array([0, .50, .866])  # where it is tied, and which way the tail leaves


def on(az, el, off=0.):
    """A place over the head (a rounded cube): az 0 = ahead, 90 = his right, 180 = behind."""
    a, e = math.radians(az), math.radians(el); d = np.array([math.cos(e) * math.sin(a), math.sin(e), -math.cos(e) * math.cos(a)]); h = np.array([4.22, 4.5, 4.3])
    return np.array([0, 28.3, 0]) + d * ((np.abs(d / h) ** 7).sum() ** (-1 / 7) + off)


def drawn():
    """All that is drawn back, in one piece: from the cord over the head to the line where the hair begins."""
    pole = on(180, 47) - [0, 28.3, 0]; pole /= np.linalg.norm(pole); e1 = np.array([1., 0, 0]); e2 = np.cross(pole, e1); N, M = 96, 18; P = np.zeros((M, N, 3)); r = np.random.default_rng(5); teeth = r.uniform(0, 1, 32)
    edge = lambda az: float(np.interp(az, (0, 45, 62, 74, 92, 104, 122, 180), (30, 30, 22, 7, 4, -16, -33, -36)))
    for j in range(N):
        g = 2 * math.pi * j / N; side = e1 * math.cos(g) + e2 * math.sin(g); end = 1.
        for t in np.linspace(.35, 2.9, 240):
            d = pole * math.cos(t) + side * math.sin(t); az = abs(math.degrees(math.atan2(d[0], -d[2]))); el = math.degrees(math.asin(np.clip(d[1], -1, 1)))
            if el < edge(az) - (7 * teeth[j // 3 % 32] * (1 - abs(j % 3 - 1)) if az > 98 else 0): break
            end = t
        for i in range(M):
            t = .10 + (end - .10) * i / (M - 1); d = pole * math.cos(t) + side * math.sin(t); wave = .10 * math.sin(12 * g + 1.2 * math.sin(3 * g)) + .06 * math.sin(23 * g + 2)
            P[i, j] = on(math.degrees(math.atan2(d[0], -d[2])), math.degrees(math.asin(np.clip(d[1], -1, 1))), .16 + wave * math.sin(math.pi * min(1, i / 9) / 2) - .18 * (i == M - 1) + .30 * max(0, 1 - i / 3))
    lines = [(r.random(), r.uniform(.0012, .0045), r.uniform(-1.1, 1.1), r.uniform(-.1, .5), r.uniform(.3, .8)) for _ in range(190)]
    def paint(p, n, u, v):
        q = np.zeros(u.shape)
        for c, w, a, y0, l in lines: q += a * sm(w, w * .4, np.abs((u - c + .5) % 1 - .5)) * sm(y0, y0 + .08, v) * sm(y0 + l, y0 + l - .12, v)
        shine = sm(.13, 0, np.abs(v - .42 - .05 * np.sin(u * 40) - .03 * np.sin(u * 131))) * (np.sin(u * 211) + np.sin(u * 87) > .1)
        return mix(HAIR, light(n, 1.75, .5, .1) + .7 * q + 1.7 * shine - 1.0 * sm(.14, .0, v) - .6 * sm(.75, 1, v))
    net("head", "drawn", P, paint, k=15, out=(0, 28.3, 0))


def strand(name, path, w, d=.4, tip=None, broad=.42, root=.5, n=10, k=22):
    """A tuft: broad, bent, to a point, its outside away from the head. tip: from where it is green, in tongues."""
    C = curve(path, n); T = np.gradient(C, axis=0); T /= np.linalg.norm(T, axis=1)[:, None]; o = C[n // 2] - [0, 28.3, 0]; a = np.cross(C[-1] - C[0], o); A = np.zeros_like(C); t = np.linspace(0, 1, n + 1)
    for i in range(n + 1): a = a - T[i] * (a @ T[i]); a /= np.linalg.norm(a); A[i] = a  # (carried along: it never turns over at the end)
    O = np.cross(A, T); W = w * np.where(t < broad, root + (1 - root) * np.sin(t / broad * math.pi / 2), np.clip(1 - np.clip((t - broad) / (1 - broad), 0, 1) ** 1.6, 0, 1)); g = [2 * math.pi * j / 8 for j in range(8)]
    P = [[C[i] + A[i] * W[i] * math.cos(q) + O[i] * d * min(1, .05 + 1.2 * W[i] / w) * (math.sin(q) if math.sin(q) > 0 else .5 * math.sin(q)) for q in g] for i in range(n + 1)]
    r = np.random.default_rng(zlib.crc32(name.encode())); lines = [(r.uniform(.02, .48), r.uniform(.006, .02), r.uniform(-1.3, 1.0), r.uniform(-.1, .5), r.uniform(.3, .7)) for _ in range(9)]; at = r.uniform(.28, .42)
    def paint(p, nn, u, v):
        if (p[len(p) // 2, p.shape[1] // 4] - C[n // 2]) @ O[n // 2] < 0: u = 1 - u  # (u 0 to .5 = its outside)
        q = np.zeros(u.shape)
        for c, ww, a, y0, l in lines: q += a * sm(ww, ww * .4, np.abs(u - c)) * sm(y0, y0 + .1, v) * sm(y0 + l, y0 + l - .15, v)
        rim = sm(.14, .05, np.abs(np.sin(u * 2 * math.pi))); shine = sm(.10, 0, np.abs(v - at - .04 * np.sin(u * 60))) * (np.sin(u * 95 + at * 50) > -.1) * (u > .08) * (u < .40)
        c = mix(HAIR, light(nn, 1.85, .7, .15) + .8 * q + 1.6 * shine - 1.6 * rim - .8 * (u > .5) - .5 * sm(.2, 0, v))
        if tip is None: return c
        e = tip + .16 * np.abs(((u * 7 + at * 9) % 1) * 2 - 1) - .05; k = sm(-.10, .10, v - e)[..., None]
        return c * (1 - k) + mix(GREEN, light(nn, 1.9, .8, .2) + 1.3 * sm(e, 1, v) + .7 * q - 1.6 * rim - .8 * (u > .5)) * k
    net("head", name, P, paint, k=k, out=C[:-1, None] * .5 + C[1:, None] * .5)


def both(name, path, w, d=.4, left=None, **kw):
    """On his right, and nearly the same on his left."""
    strand(name + "_r", path, w, d, **kw); strand(name + "_l", [(-x, y, z) for x, y, z in (left or path)], w * .96, d, **kw)


def head():
    drawn()
    # the cord
    e1 = np.array([1., 0, 0]); e2 = np.cross(AXIS, e1); g = np.linspace(0, 2 * math.pi, 23)[:-1]
    net("head", "cord", [[TIE + AXIS * (.30 + h) + (e1 * math.cos(a) + e2 * math.sin(a)) * q for a in g] for h, q in ((-.62, 1.0), (-.55, 1.32), (-.30, 1.42), (-.06, 1.30), (.18, 1.40), (.42, 1.28), (.50, .9))], lambda p, n, u, v: mix(HAIR, light(n, 2.9, .9, .2) + .5 * np.sin(u * 150 + v * 14) - 1.3 * (np.abs(v - .5) < .05)), k=24, out=TIE)
    # out of the cord: tufts that stand up and back, then those that fall over the beginning of the tail
    a = TIE + AXIS * .5
    for i, (m, p, w, tip) in enumerate((((.5, 34.9, 5.9), (1.3, 37.4, 6.6), 1.0, None), ((-.9, 34.8, 6.2), (-2.6, 36.9, 7.6), 1.0, None), ((.2, 35.2, 7.4), (-.6, 36.4, 10.2), 1.25, None), ((2.0, 34.4, 7.0), (4.1, 34.9, 9.2), 1.15, None), ((-2.1, 34.1, 7.2), (-4.4, 33.6, 9.6), 1.15, None),
                                        ((1.0, 34.4, 8.6), (1.9, 32.6, 12.0), 1.35, None), ((-1.2, 34.0, 8.8), (-2.2, 31.4, 12.1), 1.3, None), ((2.8, 32.6, 7.6), (4.7, 28.6, 9.2), 1.2, .78), ((-2.8, 32.3, 7.6), (-4.8, 27.6, 9.0), 1.2, .78), ((.1, 33.4, 9.2), (.6, 27.6, 11.6), 1.4, None),
                                        ((2.0, 31.6, 7.6), (3.1, 25.0, 7.4), 1.2, .80), ((-2.0, 31.6, 7.6), (-2.9, 24.4, 7.6), 1.2, .80))):
        m, p = np.array(m), np.array(p); out = p - m; strand("tie_%d" % i, [a + (m - a) * [.4, .2, .2], a * .35 + m * .65, m, m * .45 + p * .55 + [0, -.35 if out[1] > 0 else .45, .35], p], w, .55, tip=tip, broad=.45, root=.45)
    # over his brow: parted, great tufts that swing out at the sides; one falls between his eyes
    both("sweep", [(.7, 33.0, -2.2), (2.3, 33.4, -4.2), (3.7, 31.6, -5.0), (4.7, 29.7, -4.9), (6.7, 29.4, -4.5)], 1.15, .5, [(.7, 33.0, -2.2), (2.4, 33.5, -4.2), (3.8, 31.9, -5.0), (4.9, 30.2, -4.8), (6.9, 30.2, -4.3)])
    both("brow", [(.5, 33.0, -2.5), (1.7, 33.3, -4.6), (2.8, 31.3, -5.2), (3.5, 29.2, -5.1), (4.5, 27.3, -4.9)], 1.05, .42, [(.5, 33.0, -2.5), (2.2, 33.3, -4.6), (3.5, 31.7, -5.2), (4.0, 29.9, -5.1), (4.7, 28.1, -4.9)])
    both("inner", [(.3, 33.0, -2.7), (1.3, 33.2, -4.8), (2.1, 31.6, -5.3), (2.3, 30.1, -5.0), (1.9, 28.7, -4.6)], .72, .32)
    strand("between", [(.2, 33.0, -2.8), (.7, 33.1, -5.0), (1.15, 31.3, -5.6), (.95, 29.4, -5.3), (.1, 27.2, -4.7)], .82, .36, n=12); strand("between_b", [(-.1, 33.0, -2.8), (-.5, 33.0, -4.9), (-1.0, 31.7, -5.4), (-1.1, 30.4, -5.1), (-.6, 29.1, -4.6)], .55, .28)
    both("over_ear", [(2.2, 33.2, -1.6), (4.3, 32.6, -2.9), (5.2, 30.8, -2.4), (5.6, 29.5, -.9), (6.5, 29.2, 1.2)], 1.05, .42); both("over_ear_b", [(2.4, 33.3, -.8), (4.5, 32.6, -1.4), (5.1, 31.6, -.2), (5.5, 31.0, 1.2), (6.5, 31.2, 2.8)], .80, .36)
    both("low", [(3.4, 32.2, -3.2), (4.7, 30.6, -4.2), (5.0, 28.9, -4.0), (5.3, 27.6, -3.5), (6.2, 26.7, -3.0)], .75, .32)
    both("temple", [(3.3, 32.0, -3.4), (4.45, 30.4, -4.3), (4.6, 27.6, -4.2), (4.4, 24.9, -4.2), (4.9, 21.9, -4.7)], .72, .30, tip=.60, n=12); both("temple_b", [(3.6, 32.0, -3.0), (4.55, 30.2, -3.6), (4.75, 27.6, -3.5), (4.65, 25.4, -3.5), (5.3, 23.2, -3.6)], .55, .26, tip=.62)
    # points that stand up over the brow
    for i, (x, z, tx, ty, tz, w) in enumerate(((1.3, -2.6, 2.6, 36.3, -2.6, .60), (2.4, -2.0, 4.2, 35.2, -1.6, .55), (-1.0, -2.6, -1.7, 36.5, -2.8, .60), (-2.2, -2.2, -3.9, 35.5, -2.0, .58), (.2, -1.6, .7, 35.6, -.6, .5), (-2.6, -.6, -3.6, 34.7, .8, .5))):
        strand("point_%d" % i, [(x * .8, 32.7, z + .9), (x, 33.6, z), (x * .5 + tx * .5 - .2 * np.sign(tx), 34.7, z - .3), (tx, ty, tz)], w, .38, broad=.4, root=.7, n=8)
    # between the brow and the tail (0.179, the user's wish): tufts that lie back over the head and lift their points out of it
    both("back_top", [(.9, 32.5, -1.0), (1.3, 33.5, .2), (1.8, 34.4, 1.3), (2.5, 36.0, 2.3)], .95, .42, [(.7, 32.5, -.4), (1.0, 33.5, .7), (1.4, 34.6, 1.7), (1.8, 36.4, 2.5)], root=.7)
    both("back_edge", [(2.5, 32.4, -1.2), (3.3, 33.2, .1), (4.1, 33.8, 1.3), (5.5, 35.2, 2.2)], .95, .42, [(2.4, 32.4, -.8), (3.2, 33.2, .5), (4.0, 33.8, 1.6), (5.2, 35.0, 2.9)], root=.7)
    both("back_high", [(3.6, 32.0, -1.4), (4.6, 31.9, .2), (5.1, 31.7, 2.0), (6.6, 32.7, 3.5)], .95, .42, [(3.6, 32.0, -1.0), (4.6, 32.0, .5), (5.1, 32.0, 2.0), (6.6, 33.2, 3.3)], root=.7)
    both("back_side", [(4.1, 31.0, -.4), (4.7, 30.4, 1.0), (5.0, 29.5, 2.5), (6.4, 29.3, 4.2)], .85, .38, [(4.1, 30.9, -.2), (4.7, 30.2, 1.2), (5.0, 29.1, 2.6), (6.3, 28.7, 4.2)], root=.7)
    both("back_low", [(4.2, 29.6, .6), (4.7, 28.7, 1.6), (4.7, 27.4, 2.6), (5.4, 26.2, 3.6)], .70, .32, root=.7)
    # short ends under the drawn hair, at the nape
    r = np.random.default_rng(9)
    for i, az in enumerate(np.linspace(116, 244, 9)): az += r.uniform(-4, 4); strand("nape_%d" % i, [on(az, -14, .02), on(az, -24, .22), on(az, -33, .26), on(az + r.uniform(-5, 5), -41 - r.uniform(0, 5), .42)], .72, .22, broad=.4, root=.7, n=6)


K = 15


def locks():
    """What swings: the tail. It rises out of the cord, turns over and falls; the locks end one tier below the other, each in a hook outwards."""
    r = np.random.default_rng(169); out = []; n = 30
    for i in range(n):
        t = i / (n - 1); L = 9.5 + 11.5 * t; g = i * 2.39996 + .4; q = .45 + .55 * math.sqrt((i * .618 + .3) % 1); x, z = q * math.cos(g), q * math.sin(g) * .8 + 1.0 * (1 - t)  # (the short ones lie outside)
        root = TIE + AXIS * .5 + [x * .85, .5 * z, .2 * z]; d = np.array([x * 1.7, .5 + .4 * z, 1.5 + .9 * z]); d /= np.linalg.norm(d); seg = L / (K - 1); steps = []
        for k in range(1, K):
            s = k / (K - 1); fall = min(1, s * L / 4.4) ** .8; v = d * (1 - fall) + np.array([0, -1, 0]) * fall + np.array([.10 * x, 0, 0]) * s; steps += [round(float(q), 4) for q in v / np.linalg.norm(v) * seg]
        w = L / 9; out.append(dict(group=0, root=[round(float(q), 4) for q in root], way=steps, thick=round(1.55 + .5 * r.random(), 3), turn=round(float(r.random() * .5 - .25), 3), tint=int(i % 2), curl=round((1 if x > 0 else -1) * (1.9 + 1.0 * r.random()) * (-.6 if r.random() < .3 else 1), 3), phase=round((.45 - w) % 2, 3), waves=round(w, 3)))
    return out


def hair_picture():
    """1024 x 1024: two kinds of lock (u halves, once round it), v from the root to the tip: charcoal, then tongues of green, lighter to the tip."""
    W, H = 512, 1024; v, u = np.mgrid[0:H, 0:W] / np.array([H, W]).reshape(2, 1, 1); out = np.zeros((H, W * 2, 4), np.uint8); out[..., 3] = 255
    for h, start in ((0, .70), (1, .62)):
        r = np.random.default_rng(80 + h); fine = np.zeros(u.shape)
        for i in range(60): c, w, a, y0, l = r.random(), r.uniform(.004, .014), r.uniform(-1.2, 1.1), r.uniform(-.2, .7), r.uniform(.2, .7); fine += a * sm(w, w * .3, np.abs((u - c + .012 * np.sin(v * 9 + c * 20) + .5) % 1 - .5)) * sm(y0, y0 + .1, v) * sm(y0 + l, y0 + l - .15, v)
        jag = np.zeros(u.shape)
        for i in range(9): c, d, w = (i + r.uniform(.2, .8)) / 9, r.uniform(.05, .18), r.uniform(.04, .08); jag = np.maximum(jag, d * np.clip(1 - np.abs((u - c + .5) % 1 - .5) / w, 0, 1))
        shine = sm(.05, 0, np.abs(v - .26 - .02 * np.sin(u * 38))) * (np.sin(u * 75 + h) > 0); k = sm(-.05, .05, v - (start + .16 - jag))[..., None]; rim = sm(.10, .03, np.abs(np.sin(u * 2 * math.pi)))
        c = mix(HAIR, 1.9 + .75 * fine + 1.5 * shine - 1.3 * rim) * (1 - k) + mix(GREEN, 1.5 + 1.5 * sm(start + .1, 1, v) + .6 * fine - 1.0 * rim) * k; out[:, h * W:(h + 1) * W, :3] = np.clip(c, 0, 255)
    return Image.fromarray(out)


def build():
    elements.clear(); groups.clear(); patches.clear(); head(); hat()
    return pack()
