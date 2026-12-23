"""0.114: Seiran's looks, after the user's picture: python tools/seiranskin.py

Writes the painted body (seiran_skin.png, a common 64x64 player skin at four times the size), the picture of the parts
in relief (seiran_parts.png) and the model with those parts (skins/seiran.bbmodel: it opens in Blockbench, and the mod
reads this very file). Model space = Blockbench = Epic Fight's in pixels: +Y up, +X HIS RIGHT, -Z ahead.
Groups are named after what they follow (SeiranSkin.java); the 'base_' cubes are the body Epic Fight draws, only there to
be looked at in Blockbench.
"""
import base64, io, json, math, os, random, uuid, zlib
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/bgblades/")
K = 4  # texels per model pixel


def c(h): return np.array([int(h[i:i + 2], 16) for i in (0, 2, 4)] + [255], np.uint8)


CREAM, SHADE, GREY = c("DEDCC6"), c("C4C0A4"), c("9C978A")
BLUE, NAVY, DEEP = c("2B4A7A"), c("1D2F60"), c("1A1D50")
HAIR = [c("A8447C"), c("BE5082"), c("D6628A"), c("E5788A"), c("FF8A92")]
VEST = [c("A84876"), c("C45E80"), c("D8748E")]
WHITE = [c("B2B4C4"), c("D0D4DC"), c("E8EBF0"), c("F6F8FC")]
TEAL = [c("1286A0"), c("17A5B0"), c("1FD0BE"), c("2BEFCF")]
RED = [c("9A1846"), c("C8264F"), c("F04A6E")]
BEAD = [c("7C0C34"), c("A8123C"), c("CC2048")]
RIM = c("FFE4EC")
MOUTH = c("4A1712")

# ================================================================= the painted body
skin = np.zeros((64 * K, 64 * K, 4), np.uint8)


def face(u, v, w, h):
    return skin[v * K:(v + h) * K, u * K:(u + w) * K]


def limb(u, v, w=4, h=12, d=4):
    """The six sides of a box of the skin, each as seen from outside (its right side: left edge = back)."""
    return dict(right=face(u, v + d, d, h), front=face(u + d, v + d, w, h), left=face(u + d + w, v + d, d, h),
                back=face(u + 2 * d + w, v + d, w, h), top=face(u + d, v, w, d), bottom=face(u + d + w, v, w, d))


def blotch(a, seed, tones=(CREAM, SHADE), part=0.16, cell=(4, 3)):
    """Flat skin with a few squarish shadows."""
    r = random.Random(seed)
    a[:] = tones[0]
    h, w = a.shape[:2]
    for _ in range(int(w * h * part / (cell[0] * cell[1]))):
        x, y = r.randrange(0, w), r.randrange(0, h)
        a[y:y + r.randint(1, cell[1]), x:x + r.randint(2, cell[0] + 1)] = tones[1]


def both(a, y0, y1, d0, d1, col):
    """Rows y0..y1, columns d0..d1 counted from the middle, on both halves."""
    m = a.shape[1] // 2
    a[y0:y1 + 1, m + d0:m + d1 + 1] = col
    a[y0:y1 + 1, m - 1 - d1:m - d0] = col


def head():
    b = limb(0, 0, 8, 8, 8)
    for n, a in b.items(): a[:] = CREAM
    f = b["front"]
    # forehead: a stripe down the middle and three corners nested on each side; darker right under the hair
    f[0:16] = SHADE
    f[0:8] = GREY
    lines = BLUE
    f[:, 14:18] = CREAM
    both(f, 0, 19, 0, 1, lines)
    both(f, 3, 15, 4, 5, lines); both(f, 3, 3, 4, 11, lines)
    both(f, 5, 15, 7, 8, lines); both(f, 5, 6, 7, 15, lines)
    both(f, 9, 15, 10, 11, lines); both(f, 9, 10, 10, 15, lines)
    for y in range(8):
        f[y][np.all(f[y] == BLUE, axis=1)] = NAVY
    both(f, 11, 15, 12, 15, SHADE)
    f[20:22, 14:18] = SHADE
    # cheeks
    both(f, 16, 17, 11, 15, NAVY); both(f, 18, 18, 11, 15, SHADE); both(f, 19, 20, 11, 15, NAVY); both(f, 21, 21, 11, 15, SHADE)
    both(f, 22, 24, 3, 15, NAVY); both(f, 22, 24, 3, 4, BLUE)
    # eyes
    for s in (1, -1):
        def put(y, d, col):
            f[y, 16 + d if s > 0 else 15 - d] = col
        for y in range(17, 22):
            for d in range(3, 10):
                put(y, d, c("8FC4FF") if d in (3, 4, 8) or y == 19 and d == 9 else c("5E9BF5"))
        for y in range(18, 22):
            for d in range(5, 8): put(y, d, c("F5BE2E"))
        put(17, 7, c("F6EDB0")); put(17, 6, c("F5BE2E")); put(17, 5, c("C98A14")); put(18, 5, c("F6EDB0"))
        for y, d in ((18, 6), (19, 7), (20, 6), (21, 5)): put(y, d, c("5A3410"))
        for y, d in ((19, 5), (20, 7), (21, 7)): put(y, d, c("C98A14"))
        # the lid, light outside and dark inside, and the two sides of the eye
        for d in range(2, 14):
            y = 18 - round((d - 2) * 3 / 11)
            if d <= 9:
                for yy in range(16, y): put(yy, d, BLUE if d in (4, 5, 7, 8) else SHADE)
            for yy in (y - 1, y) if d <= 9 else (): put(yy, d, HAIR[2])  # (behind the lid in relief)
        for y in range(18, 23): put(y, 2, HAIR[1])
        for y in range(17, 22): put(y, 10, HAIR[2])
    # mouth
    f[29, 10:22] = MOUTH; f[28, 10] = f[28, 21] = MOUTH
    # the sides: the three stripes go on towards the ear, rising
    for n, flip in (("left", False), ("right", True)):
        a = b[n]
        a[:] = CREAM
        a[0:14] = SHADE
        for x in range(0, 13):
            up = min(4, x // 2)
            col = NAVY if x < 9 else DEEP
            xx = 31 - x if flip else x
            for y in (16, 17, 19, 20, 22, 23, 24): a[y - up, xx] = col
            for y in (18, 21): a[y - up, xx] = SHADE
        a[25:, :] = CREAM
        (a[:, 0:2] if flip else a[:, 30:32])[:] = SHADE
    b["back"][:] = SHADE
    b["top"][:] = HAIR[1]
    b["bottom"][:] = SHADE


def torso():
    b = limb(16, 16, 8, 12, 4)
    for i, (n, a) in enumerate(b.items()): blotch(a, 40 + i, part=0.06)
    f = b["front"]  # 32 x 48; row = (24 - y) * 4
    f[:] = CREAM
    f[0:4] = GREY; f[4:6] = SHADE
    both(f, 2, 17, 2, 3, SHADE); both(f, 13, 18, 2, 5, SHADE)
    both(f, 4, 15, 4, 7, BLUE); both(f, 4, 9, 4, 7, NAVY); both(f, 13, 15, 7, 8, BLUE)
    both(f, 18, 21, 7, 9, NAVY); both(f, 24, 27, 7, 9, NAVY)
    both(f, 27, 29, 2, 9, SHADE); both(f, 30, 30, 2, 9, GREY); both(f, 31, 32, 3, 6, SHADE)
    both(f, 2, 33, 0, 1, BLUE); both(f, 2, 11, 0, 1, NAVY); both(f, 28, 33, 0, 1, NAVY)
    both(f, 34, 47, 0, 0, SHADE); f[34:38, 16] = GREY; f[43:47, 16] = GREY
    both(f, 36, 37, 0, 4, SHADE); both(f, 34, 36, 3, 4, SHADE)
    both(f, 36, 36, 8, 15, NAVY); both(f, 38, 41, 6, 15, BLUE); both(f, 38, 41, 12, 15, NAVY)
    both(f, 43, 45, 7, 11, SHADE); both(f, 43, 46, 9, 10, GREY)
    a = b["back"]
    both(a, 0, 47, 1, 2, BLUE); both(a, 26, 40, 4, 5, NAVY)
    for y in (4, 12, 20, 27, 32, 37):  # ribs, sinking towards the sides
        for d in range(7, 16): both(a, y + (d - 7) // 3, y + 2 + (d - 7) // 3, d, d, NAVY)
    for n in ("left", "right"):
        a = b[n]
        for y in (4, 12, 20, 30, 35, 40): a[y:y + 3] = NAVY


def arm(u, v, right, seed):
    b = limb(u, v)
    for i, (n, a) in enumerate(b.items()): blotch(a, seed + i, part=0.10)
    outer, inner = ("right", "left") if right else ("left", "right")
    for n in ("front", "back", outer, inner):  # 16 x 48; row = (24 - y) * 4
        a = b[n]
        a[31:33] = SHADE
        for x in range(1, 16, 4): a[37:41, x] = GREY; a[37:41, x + 1] = SHADE  # the wrist, in ribs
        a[41:48] = SHADE
    for n in (outer, "back"):  # a stripe all the way down, two bands round the elbow
        a = b[n]
        a[17:20] = SHADE; a[18:20, 10:14] = GREY; a[29:32, 11:15] = GREY
        a[2:21, 6:9] = BLUE; a[26:37, 6:9] = BLUE; a[29:32, 6:9] = NAVY
        a[20:23] = BLUE; a[24:27] = BLUE; a[23] = CREAM
        a[20:23, 12:] = NAVY; a[24:27, 12:] = NAVY
    a = b["front"]  # an upside-down V: thin towards the inside, thick towards the outside and on down to the thumb
    q = a if right else a[:, ::-1]   # (q: column 0 = outside)
    q[25:30, 9:14] = SHADE; q[26:28, 11:15] = GREY; q[30:37, 7:16] = SHADE; q[14:16, 0:3] = SHADE
    for x in range(8, 16): q[15 + (x - 8):17 + (x - 8), x] = BLUE
    for x in range(3, 8): q[15 + (7 - x):18 + (7 - x), x] = BLUE
    q[20:34, 2:5] = BLUE
    q[34:41, 6:] = GREY; q[36:41, 0:6] = SHADE
    a = b[inner]
    for y in (22, 27): a[y:y + 2] = BLUE
    a[6:14, 5:9] = SHADE; a[33:41, 4:12] = SHADE; a[35:39, 6:10] = GREY
    b["bottom"][:] = SHADE
    b["top"][:] = CREAM


def leg(u, v, right, seed):
    b = limb(u, v)
    for i, (n, a) in enumerate(b.items()): blotch(a, seed + i, part=0.14)
    outer, inner = ("right", "left") if right else ("left", "right")
    for n in ("front", "back", outer, inner):
        b[n][0:30] = WHITE[2]  # under the trousers
        b[n][34:36, 3:9] = SHADE
    f = b["front"]
    f[40:48] = NAVY
    for x in (2, 3, 6, 7, 11, 14): f[40:48, x] = BLUE
    for x in (0, 5, 9, 13): f[43:48, x] = DEEP
    for n, ahead in ((outer, right), (inner, not right)):  # the sides: bare, in shadow, lighter at the heel
        a = b[n]
        a[40:48] = GREY
        (a[40:46, :5] if ahead else a[40:46, 11:])[:] = SHADE
        (a[30:40, 9:] if ahead else a[30:40, :7])[:] = SHADE
    b["back"][40:48] = SHADE; b["back"][45:48] = GREY
    b["bottom"][:] = GREY


head(); torso()
arm(40, 16, True, 100); arm(32, 48, False, 200)
leg(0, 16, True, 300); leg(16, 48, False, 400)

# ================================================================= the parts in relief
SIZE = 1024
atlas = np.zeros((SIZE, SIZE, 4), np.uint8)
shelf = [0, 0, 0]
elements, groups = [], {}
SIDES = ("north", "south", "east", "west", "up", "down")


def place(img):
    h, w = img.shape[:2]
    if shelf[0] + w > SIZE: shelf[:] = [0, shelf[1] + shelf[2], 0]
    x, y = shelf[0], shelf[1]
    assert y + h <= SIZE, "the picture of the parts is full"
    atlas[y:y + h, x:x + w] = img
    shelf[0] += w
    shelf[2] = max(shelf[2], h)
    return [x, y, x + w, y + h]


def rot(e):
    x, y, z = (math.radians(t) for t in e)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])


def euler(m):
    return [math.degrees(t) for t in (math.atan2(m[2, 1], m[2, 2]), -math.asin(max(-1, min(1, m[2, 0]))), math.atan2(m[1, 0], m[0, 0]))]


def cube(group, name, a, b, paint, turn=(0, 0, 0), pivot=None, skip=(), fine=1):
    """A box from a to b; paint(side, w, h, box) -> its picture as seen from outside, or a ready uv on the skin."""
    a, b = [min(p, q) for p, q in zip(a, b)], [max(p, q) for p, q in zip(a, b)]
    if not name.startswith(("lock", "bead", "lid", "brow")):  # every box a hair bigger than the one before: no two sides on the same plane (they would flicker)
        g = 0.013 * (len(elements) // 2 % 11 + 1)
        a, b = [p - g for p in a], [q + g for q in b]
    d = [q - p for p, q in zip(a, b)]
    faces = {}
    for s in SIDES:
        if s in skip:
            faces[s] = dict(uv=[0, 0, 0, 0], texture=None)
            continue
        w, h = (d[0], d[1]) if s in ("north", "south") else (d[2], d[1]) if s in ("east", "west") else (d[0], d[2])
        w, h = max(1, round(w * K * fine)), max(1, round(h * K * fine))
        random.seed(zlib.crc32((name + s).encode()))
        faces[s] = dict(uv=place(paint(s, w, h, (a, b))), texture=1)
    add(group, name, a, b, faces, turn, pivot)


def add(group, name, a, b, faces, turn=(0, 0, 0), pivot=None):
    u = str(uuid.UUID(int=zlib.crc32(name.encode()) << 64 | len(elements)))
    r = lambda v: [round(float(t), 3) for t in v]
    elements.append({"name": name, "box_uv": False, "rescale": False, "locked": False, "from": r(a), "to": r(b), "autouv": 0, "color": len(groups) % 8,
                     "origin": r(pivot if pivot is not None else [(p + q) / 2 for p, q in zip(a, b)]), "rotation": r(turn), "faces": faces, "type": "cube", "uuid": u})
    groups.setdefault(group, []).append(u)


def pair(part, name, a, b, paint, turn=(0, 0, 0), pivot=None, skip=(), fine=1):
    """The same on his right (+x, as written) and on his left. part = 'arm' / 'leg' (each its own group), or one group."""
    f = lambda v: None if v is None else [-v[0], v[1], v[2]]
    rg, lg = (part + "_R", part + "_L") if part in ("arm", "leg") else (part, part)
    cube(rg, name + "_r", a, b, paint, turn, pivot, skip, fine)
    cube(lg, name + "_l", f(a), f(b), paint, (turn[0], -turn[1], -turn[2]), f(pivot), [dict(east="west", west="east").get(s, s) for s in skip], fine)


# ----------------------------------------------------------------- what they are painted with
def cells(w, h, cw, ch, smooth=0):
    """Random numbers in cells of cw x ch texels, the rows shifted: a curly grain."""
    g = np.array([[random.random() for _ in range(w // cw + 3)] for _ in range(h // ch + 3)])
    for _ in range(smooth): g = (g + np.roll(g, 1, 0) + np.roll(g, 1, 1) + np.roll(g, -1, 0) + np.roll(g, -1, 1)) / 5
    if smooth: g = (g - g.min()) / max(1e-6, g.max() - g.min())
    out = np.zeros((h, w))
    for y in range(h):
        sh = (y // ch) * 7 % cw
        for x in range(w): out[y, x] = g[y // ch, (x + sh) // cw]
    return out


def tone(v, pal):
    return np.array(pal)[np.clip((v * len(pal)).astype(int), 0, len(pal) - 1)]


def heights(s, w, h, box):
    y0, y1 = box[0][1], box[1][1]
    if s in ("up", "down"): return np.full((h, w), y1 if s == "up" else y0)
    return np.repeat((y1 - (np.arange(h) + 0.5) / h * (y1 - y0))[:, None], w, 1)


def hair(s, w, h, box):
    """Locks falling straight, each a little lighter or darker; darker along the lower edge."""
    y = heights(s, w, h, box)
    if s in ("up", "down"):
        a = 3 + (cells(w, h, 4, 3) > 0.45).astype(int) - (cells(w, h, 5, 4) > 0.8) if s == "up" else np.zeros((h, w), int)
        return np.array(HAIR)[np.clip(a, 0, 4)]
    a = np.where(y > 31.2, 3, 2)
    for _ in range(max(2, w * h // 16)):
        x, yy, l = random.randint(0, w // 2) * 2, random.randint(-4, h - 1), random.randint(3, 9)
        k = random.choice((1, 1, 1, 2, -1))
        r = slice(max(0, yy), max(0, yy + l)); q = a[r, x:x + 2]
        a[r, x:x + 2] = np.clip(np.where(y[r, x:x + 2] > 31.2, 3, 2) + k, 1, 4)
    if box[0][1] < 26.5: a[y < box[0][1] + 0.9] = 1; a[y < box[0][1] + 0.3] = 0
    return np.array(HAIR)[a]


def dash(s, w, h, box):
    """A thin lock at the edge of a layer."""
    y = (box[0][1] + box[1][1]) / 2
    t = random.choice((4, 4, 3)) if y > 32.4 else 3 if y > 30.5 else random.choice((2, 2, 3))
    a = np.full((h, w), t)
    if s == "down": a[:] = max(0, t - 2)
    elif w > 3: a[:, random.randrange(w - 1):][:, :2] = max(0, t - 1)
    return np.array(HAIR)[a]


def strip(tones, sideways=True):
    """An eyebrow: light outside, dark towards the nose."""
    def paint(s, w, h, box):
        out = box[0][0] > 0
        x = np.linspace(0, 0.999, w)
        if (s in ("north", "down", "up")) and (out == (s == "north")): x = x[::-1]
        if s == "down" or s == "up": x = x if out else x
        return np.repeat(tone(x, tones)[None], h, 0)
    return paint


def vest(s, w, h, box):
    a = np.full((h, w), 2)
    a[-3:] = 1; a[-2:, :3] = 0; a[-2:, -3:] = 0
    if w > 6:
        inner = slice(-2, None) if box[0][0] > 0 else slice(0, 2)
        if s == "north": a[:, inner] = 0
        a[h // 3:h // 3 + 3, w // 2:w // 2 + 4] = 1; a[1:4, w // 2:w // 2 + 4] = 1; a[-9:-3, 0:3] = 1
    if s in ("up", "down"): a[:] = 1
    p = np.array(VEST)[a]
    if s == "south" and w > 20:  # three dark lines down the back, the outer two joined below
        ink, m = c("4A1C2C"), w // 2
        p[0:h - 4, m - 11:m - 9] = ink; p[0:h - 4, m + 9:m + 11] = ink; p[h - 6:h - 4, m - 11:m + 11] = ink
        p[0:h - 11, m - 1:m + 1] = ink
    return p


def cloth(s, w, h, box):
    """White cloth in upright folds, square like the rest: white at the hips, greyer and greyer below."""
    y = heights(s, w, h, box)[:, 0]
    a = np.repeat(np.where(y > 9.2, 3, np.where(y > 7.2, 2, 1))[:, None], w, 1)
    if s == "up": a[:] = 3
    if s == "down": a[:] = 0
    if s in ("up", "down"): return np.array(WHITE)[a]
    dark = s in ("east", "west") and (s == "east") != (box[1][0] > 0 and box[0][0] > -1)  # between the legs
    for _ in range(max(2, w * h // 46)):
        pw, ph = random.choice((2, 4, 4, 6)), random.choice((4, 6, 8, 10))
        x, yy, d = random.randint(-1, w // 2) * 2, random.randint(-1, h // 2) * 2, random.choice((-1, 0, 0, 0, 1)) * 2
        k = random.choice((-1, -1, 1, 1, 0))
        for j in range(ph):  # each fold may lean a little
            r = yy + j
            if not 0 <= r < h: continue
            x0 = max(0, x + d * (j // 4)); x1 = min(w, x + d * (j // 4) + pw)
            base = 3 if y[r] > 9.2 else 2 if y[r] > 7.2 else 1
            a[r, x0:x1] = np.clip(base + k, 0, 3)
    a[0] = np.minimum(3, a[0] + 1)
    if dark: a = np.maximum(0, a - 1)
    return np.array(WHITE)[a]


def belt(s, w, h, box):
    v = 0.86 + (cells(w, h, 5, 20) - 0.5) * 0.5
    v[-3:] -= 0.12
    return tone(np.clip(v, 0.3, 0.999), WHITE)


def cord(s, w, h, box):
    a = np.full((h, w), 2)
    if h > 5 and w < 9:  # a knot: a light spot ahead, darker round it and below
        a[:] = 1; a[1:-2, w // 4:3 * w // 4 + 1] = 2; a[1:h // 2 + 1, w // 3:2 * w // 3 + 1] = 3; a[-2:] = 0
    else:  # two strands
        a[0] = 3; a[1: max(2, h // 2)] = 3 if s == "north" else 2; a[-1] = 1
        if h > 2: a[h // 2] = 1; a[h // 2 + 1:-1] = 2
    if s == "down": a[:] = 0
    return np.array(TEAL)[a]


def tassel(s, w, h, box):
    a = np.array([[(0, 2, 1, 2)[(x + (y > h // 2)) % 4] for x in range(w)] for y in range(h)])
    a[0] = 0
    p = np.array(RED)[a]
    if s in ("north", "south"): p[-1, w // 2] = 0
    return p


def bead(s, w, h, box):
    """A bead seen from outside: six sides, a point below, a thin white line round it, a white spot."""
    p = np.zeros((h, w, 4), np.uint8)
    for y in range(h):
        for x in range(w):
            X, Y = (x + 0.5) / w * 2 - 1, (y + 0.5) / h * 2 - 1
            r = max(abs(X) * 1.06, abs(Y) + abs(X) * 0.45)
            if r > 1.0: continue
            p[y, x] = RIM if r > 0.83 else BEAD[2] if X + Y < -0.25 else BEAD[1] if X + Y < 0.45 else BEAD[0]
            if abs(X - 0.05) < 0.2 and abs(Y + 0.05) < 0.2: p[y, x] = RIM
    return p


def fingers(s, w, h, box):
    """Four fingers side by side, each in three blues."""
    p = np.zeros((h, w, 4), np.uint8); p[:] = NAVY
    if s == "down":
        p[:] = SHADE; p[h // 2:] = GREY
        q = slice(0, w * 2 // 5) if box[0][0] > 0 else slice(w - w * 2 // 5, w)
        p[:max(3, h // 2), q] = NAVY  # (rows from the front)
        return p
    if s in ("north", "south"):
        for x in range(w):
            k = x % max(3, round(w / 4.3))
            p[:, x] = BLUE if k == 0 else NAVY if k == 1 else DEEP if k == 3 else NAVY
        if s == "north": p[h // 2:, ::max(3, round(w / 4.3))] = NAVY; p[:2] = np.where(p[:2] == DEEP, NAVY, p[:2])
    elif s != "up":
        p[:] = BLUE; p[h // 2:] = NAVY; p[1:h // 2, w // 3:2 * w // 3] = c("355A8C")
        (p[:, :1] if s == "east" else p[:, -1:])[:] = CREAM
    return p


def thumb(s, w, h, box):
    p = np.zeros((h, w, 4), np.uint8); p[:] = NAVY; p[h // 2:, w // 2:] = DEEP
    if s == "up": p[:] = BLUE
    return p


def ear(s, w, h, box):
    p = np.zeros((h, w, 4), np.uint8); p[:] = CREAM
    if s in ("east", "west"):
        p[:3] = SHADE; p[-2:] = c("EDEBDA")
        m = w // 2
        p[h // 2 - 1:h // 2 + 3, m - 1:m + 3] = GREY
        p[2:h // 2 - 1, :] = SHADE
    return p


# ----------------------------------------------------------------- hair
H = "head"


def crest_picture():
    """The sheet over the forehead, 40 x 20 texels, both halves alike: its upper edge is cut in steps, with a notch in the middle and a few holes."""
    # one letter a texel, from the middle outwards: . nothing, 0 dark ... 4 light
    rows = """
        ..44444.............
        ..444444............
        .444443.44444.......
        ..44444.444444......
        4.444444443..4444...
        4444444444444.443...
        44434444444444444444
        4433444344444344..44
        44444443344444434444
        3444344444434444433.
        34443444434443344444
        33443334433444334444
        23332333322333443444
        42223332222233433344
        41123322222223333434
        10012332211222333344
        00112332100112333344
        01122321000011233344
        11222321100001223444
        22223222110011223444
    """.split()
    p = np.zeros((20, 40, 4), np.uint8)
    for y, line in enumerate(rows):
        for x, t in enumerate(line):
            if t != ".": p[y, 20 + x] = p[y, 19 - x] = np.append(np.array(HAIR[int(t)])[:3], 255)
    return p


CREST = crest_picture()


def crest(s, w, h, box):
    return CREST[np.clip((np.arange(h) + 0.5) * 20 / h, 0, 19).astype(int)][:, np.clip((np.arange(w) + 0.5) * 40 / w, 0, 39).astype(int)]


def flank_picture():
    """A whole side, 4 texels a pixel, z from -6 to 6 and y from 36 down to 24: a big curl over the temple, locks falling behind it."""
    r = random.Random(19)
    a = np.full((48, 48), 2)
    Z, Y = np.meshgrid((np.arange(48) + 0.5) / 4 - 6, 36 - (np.arange(48) + 0.5) / 4)
    for x in range(14, 48, 2):  # locks, two texels wide, lighter above
        y0 = r.randint(-4, 2)
        while y0 < 48:
            l = r.randint(4, 9); t = r.choice((3, 3, 4, 2)) if y0 < 26 else r.choice((3, 2, 2, 1))
            a[max(0, y0):max(0, y0 + l), x:x + 2] = t; y0 += l
    def box(z0, z1, y0, y1, t): a[(Z > z0) & (Z < z1) & (Y > y0) & (Y < y1)] = t
    box(-5.1, -1.0, 28.0, 36, 2)
    box(-5.1, -2.6, 30.8, 34, 3); box(-4.6, -2.3, 32.6, 33.1, 4); box(-2.75, -2.25, 31.4, 33.0, 4); box(-4.0, -3.0, 31.3, 32.3, 4)   # the curl
    box(-2.25, -1.7, 30.6, 32.2, 1); box(-2.7, -2.0, 30.4, 31.2, 0); box(-4.6, -3.9, 30.2, 30.8, 0); box(-3.9, -2.9, 30.0, 30.7, 1)
    box(-1.7, -0.9, 31.5, 34.2, 3); box(-1.5, -1.1, 32.6, 34.4, 4); box(-2.0, -1.0, 29.0, 29.8, 3); box(-3.2, -2.5, 28.8, 29.4, 3)
    box(-0.9, 0.0, 29.6, 30.6, 1); box(-0.2, 0.8, 28.5, 29.2, 3); box(2.8, 3.2, 30.2, 30.7, 4)
    a[(Y < 26.2)] = np.minimum(a, 2)[Y < 26.2]
    return a


FLANK = flank_picture()


def flank(s, w, h, box):
    (x0, y0, z0), (x1, y1, z1) = box
    if s not in ("east", "west"): return locks(s, w, h, box)
    zs = z0 + (np.arange(w) + 0.5) / w * (z1 - z0); ys = y1 - (np.arange(h) + 0.5) / h * (y1 - y0)
    if s == "east": zs = zs[::-1]  # (his right, seen from outside: the face is on the right)
    return np.array(HAIR)[FLANK[np.clip(((36 - ys) * 4).astype(int), 0, 47)][:, np.clip(((zs + 6) * 4).astype(int), 0, 47)]]


def back_picture():
    """What lies behind the crest, from the top over the back down to the neck, unrolled: 40 columns, 72 rows; locks falling straight."""
    r = random.Random(5)
    a = np.full((72, 40), 3)
    for x in range(0, 40, 2):
        y0 = r.randint(-6, 0)
        while y0 < 72:
            l = r.randint(4, 11); d = y0 / 64
            a[max(0, y0):max(0, y0 + l), x:x + 2] = r.choice((4, 4, 3, 3) if d < 0.3 else (4, 3, 3, 2, 2) if d < 0.65 else (3, 2, 2, 2, 1)); y0 += l
    return a


BACK = back_picture()


def locks(s, w, h, box):
    if s == "down": return np.tile(HAIR[0], (h, w, 1))
    return tone(np.full((h, w), 0.5), HAIR)


def behind(at, long):
    """The painter of the piece of the unrolled back that starts at row `at`."""
    def paint(s, w, h, box):
        if s not in ("north", "south"): return np.tile(HAIR[0 if s == "down" else 3], (h, w, 1))
        rows = at + (np.arange(h) + 0.5) / h * long * 4
        if s == "north": rows = rows[::-1]  # (on the vault the texels run from its lower end)
        return np.array(HAIR)[BACK[np.clip(rows.astype(int), 0, 71)][:, np.clip((np.arange(w) + 0.5) * 40 / w, 0, 39).astype(int)]]
    return paint


rnd = random.Random(3)
# seen from the side: the sheet over the forehead, then the round body behind it down to the neck: (z, y)
SHEET = dict(turn=(38, 0, 0), pivot=(0, 31.05, -5.05))
OUTLINE = [(-4.9, 31.1), (-2.85, 33.6), (0.0, 34.05), (2.5, 33.55), (4.2, 32.2), (5.0, 30.4)]


def over(z):
    for (z0, y0), (z1, y1) in zip(OUTLINE, OUTLINE[1:]):
        if z0 <= z <= z1: return y0 + (y1 - y0) * (z - z0) / (z1 - z0)
    return OUTLINE[0][1] if z < 0 else OUTLINE[-1][1]


cube(H, "lock_crest", (-5.1, 31.05, -5.17), (5.1, 36.05, -5.0), crest, skip=("up", "down", "east", "west"), **SHEET)
row = 0
for i, ((z0, y0), (z1, y1)) in enumerate(zip(OUTLINE, OUTLINE[1:])):
    long, lean = math.hypot(z1 - z0, y1 - y0), math.degrees(math.atan2(z1 - z0, y1 - y0))
    cube(H, "hair_vault_%d" % i, (-5.03, y0 - 0.05, z0), (5.03, y0 + long + 0.05, z0 + 0.4), behind(row, long) if i else (lambda s, w, h, b: np.tile(HAIR[3], (h, w, 1))), skip=("up", "down", "south"), turn=(lean, 0, 0), pivot=(0, y0, z0))
    if i: row += long * 4
cube(H, "hair_back", (-4.98, 24.2, 4.2), (4.98, 30.6, 4.95), behind(row, 6.25), skip=("up", "east", "west"))
z = -4.95
while z < 4.75:  # the sides: a lobe down to the ears, and behind these down to the neck
    hi = min(4.8, z + 0.25)
    low = 30.5 if z < -4.4 else 29.9 if z < -3.9 else 29.3 if z < -3.4 else 28.85 if z < -2.6 else 28.6 if z < 0.9 else 24.2
    pair(H, "lock_side_%d" % round(z * 100), (3.95, low, z), (4.98, min(over(z), over(hi)) - 0.05, hi), flank, skip=("up", "west", "south"))
    z = hi
pair(H, "hair_under", (3.6, 24.2, -0.7), (4.55, 25.4, 1.0), lambda s, w, h, b: np.tile(HAIR[1 if s != "down" else 0], (h, w, 1)))
# at the corners of the forehead: a thin strip hanging down, its end turned outwards
one = lambda t: (lambda s, w, h, b: np.tile(HAIR[t], (h, w, 1)))
pair(H, "fringe_strip", (4.5, 29.95, -5.0), (5.0, 31.2, -4.55), one(3), skip=("south",))
pair(H, "lock_strip_end", (4.7, 29.65, -5.0), (5.35, 29.95, -4.65), one(4))
# the few tips breaking the outline behind
for i, (x, y, z, w, l) in enumerate(((4.2, 32.6, 3.3, 1.1, 0.8), (-5.35, 31.5, 4.2, 1.2, 0.6), (4.5, 30.9, 4.5, 0.75, 0.75), (-5.2, 29.3, 4.5, 0.6, 0.7), (4.6, 27.7, 4.45, 0.8, 0.65), (-5.3, 26.1, 4.4, 0.7, 0.6))):
    cube(H, "lock_corner_%d" % i, (x, y, z), (x + w, y + 0.27, z + l), one(3))
for i, (z, up) in enumerate(((1.3, 0.2), (2.9, 0.26))):  # on top, behind the crest
    for k, x in enumerate((-4.2, -1.9, 0.8, 3.1)):
        x += (i % 2) * 0.9 + rnd.uniform(-0.3, 0.3)
        cube(H, "lock_top_%d_%d" % (i, k), (x, over(z) - 0.1, z), (x + rnd.uniform(0.6, 0.95), over(z) + up, z + 0.75), one(4), (rnd.uniform(5, 14), 0, 0))
# ----------------------------------------------------------------- face
pair(H, "ear", (3.9, 25.3, -1.5), (4.75, 28.6, 0.9), ear)
pair(H, "lid", (0.5, 27.3, -4.17), (3.6, 27.72, -3.95), strip([HAIR[1], HAIR[2], HAIR[3], HAIR[4], HAIR[4]]), (0, 0, 16), (0.5, 27.4, -4))
pair(H, "brow", (0.7, 28.75, -4.2), (3.4, 29.12, -3.95), strip([HAIR[1], HAIR[2], HAIR[3], HAIR[4], HAIR[4]]), (0, 0, 9), (0.7, 28.8, -4))
# ----------------------------------------------------------------- the open jacket
T = "torso"
pair(T, "vest_front", (2.05, 15.0, -2.75), (4.6, 24.0, -2.05), vest, (2.5, 0, 0), (3, 24, -2))
pair(T, "vest_shoulder", (1.75, 23.8, -2.7), (4.45, 24.5, 2.7), vest)
pair(T, "vest_side", (3.95, 15.4, -2.6), (4.5, 23.9, 2.4), vest, (0, 0, 5), (4.2, 23.9, 0))
cube(T, "vest_back", (-4.6, 16.6, 2.0), (4.6, 24.4, 2.7), vest)
cube(T, "vest_neck", (-2.6, 23.6, 1.7), (2.6, 24.9, 2.9), vest)
# ----------------------------------------------------------------- waist
R = "root"
cube(R, "belt", (-4.62, 10.5, -2.68), (4.62, 13.0, 2.68), belt)
for i in range(9):  # its gathered upper edge
    x = -4.4 + i * 1.1
    for z, s in ((-2.8, "f"), (2.2, "b")):
        cube(R, "frill_%s%d" % (s, i), (x - 0.5, 12.5, z), (x + 0.5, 13.15 + 0.22 * (i % 2), z + 0.6), belt)
for i in range(4): pair(R, "frill_side%d" % i, (4.2, 12.5, -1.9 + i * 1.05), (4.78, 13.2 + 0.2 * (i % 2), -0.95 + i * 1.05), belt)
cube(R, "cord_bar", (-1.4, 10.9, -3.35), (1.4, 11.75, -2.65), cord)
pair(R, "cord_knot", (1.35, 10.45, -3.75), (2.6, 12.3, -2.5), cord)
pair(R, "cord_knot_wide", (1.12, 10.75, -3.6), (2.83, 12.0, -2.5), cord)
pair(R, "cord_nub", (2.6, 10.8, -3.45), (3.1, 11.75, -2.6), cord)
pair(R, "cord_front", (3.0, 11.3, -3.0), (4.85, 11.75, -2.6), cord, (0, 0, 6), (3, 11.4, -2.8))
pair(R, "cord_side", (4.6, 11.55, -2.9), (4.9, 12.0, 2.9), cord)
cube(R, "cord_back", (-4.9, 11.55, 2.6), (4.9, 12.0, 2.95), cord)
pair(R, "tassel_out", (1.95, 8.9, -3.35), (2.6, 10.7, -2.95), tassel, (0, 0, 7), (2.2, 10.7, -3.1))
pair(R, "tassel_in", (1.25, 8.9, -3.4), (1.95, 10.7, -3.0), tassel, (0, 0, -6), (1.7, 10.7, -3.1))
# ----------------------------------------------------------------- trousers: two boxes meet at the knee, one on each half of the leg
pair("leg", "hip", (-0.05, 7.0, -2.5), (4.45, 12.3, 2.5), cloth)
pair("leg", "thigh", (-0.03, 6.6, -2.8), (4.95, 9.6, 2.8), cloth)
pair("leg", "knee", (-0.02, 5.1, -3.3), (5.45, 8.3, 3.15), cloth)
pair("leg", "calf", (0.02, 4.3, -3.15), (5.3, 6.9, 3.25), cloth)
pair("leg", "calf_low", (0.12, 3.95, -2.8), (4.95, 4.5, 2.85), cloth)
pair("leg", "hem", (0.3, 3.5, -2.45), (4.5, 4.1, 2.5), cloth)
# ----------------------------------------------------------------- ankles and feet
for i in range(12):  # three on each side of the ankle, the ring lower ahead
    a = (i + 0.5) / 12 * 2 * math.pi
    r = 2.72 / max(abs(math.cos(a)), abs(math.sin(a))) ** 0.45
    x, z = 2.0 + r * math.cos(a), r * math.sin(a)
    y, t = 2.2 + 0.28 * z / 2.7, (0, -math.degrees(a) - 90, 0)
    inner = ("south", "east", "west", "up", "down")
    pair("leg", "bead_%d" % i, (x - 0.78, y - 0.86, z - 0.42), (x + 0.78, y + 0.86, z + 0.2), bead, t, skip=inner, fine=2)
    pair("leg", "bead_core_%d" % i, (x - 0.56, y - 0.52, z - 0.38), (x + 0.56, y + 0.52, z + 0.3), lambda s, w, h, b: np.tile(BEAD[1 if s != "down" else 0], (h, w, 1)), t)
    a += math.pi / 12
    x, z = 2.0 + (r + 0.12) * math.cos(a), (r + 0.12) * math.sin(a)
    pair("leg", "bead_knot_%d" % i, (x - 0.17, y - 0.2, z - 0.17), (x + 0.17, y + 0.14, z + 0.17), lambda s, w, h, b: np.tile(RIM, (h, w, 1)), t)


def part_planes():
    """Two sides facing the same way on the same plane would flicker: the later box is moved out by a hair."""
    axis = dict(north=(2, "from", -1), south=(2, "to", 1), west=(0, "from", -1), east=(0, "to", 1), up=(1, "to", 1), down=(1, "from", -1))
    flat = [e for e in elements if not any(e["rotation"])]
    moved = 0
    for _ in range(4):
        for i, e in enumerate(flat):
            for o in flat[:i]:
                for side, (k, end, d) in axis.items():
                    if e["faces"][side]["texture"] is None or o["faces"][side]["texture"] is None or abs(e[end][k] - o[end][k]) > 0.012: continue
                    if all(min(e["to"][q], o["to"][q]) - max(e["from"][q], o["from"][q]) > 0.05 for q in range(3) if q != k):
                        e[end][k] = round(o[end][k] + d * 0.02, 3); moved += 1
    print("planes parted:", moved)


part_planes()


# ----------------------------------------------------------------- arms: the same painted skin, in steps
def shell(right, name, y0, y1, g):
    u, v = (40, 16) if right else (32, 48)
    x0, x1 = (4, 8) if right else (-8, -4)
    t, b = v + 4 + 24 - y1, v + 4 + 24 - y0
    S = SIZE / 64
    uv = lambda *q: dict(uv=[t_ * S for t_ in q], texture=0)
    f = dict(east=uv(u, t, u + 4, b), north=uv(u + 4, t, u + 8, b), west=uv(u + 8, t, u + 12, b), south=uv(u + 12, t, u + 16, b),
             up=uv(u + 8, t + .5, u + 4, t), down=uv(u + 4, b, u + 8, b - .5))
    if y1 >= 24: f["up"] = uv(u + 8, v + 4, u + 4, v)
    if y0 <= 12: f["down"] = uv(u + 8, v, u + 12, v + 4)
    add("arm_R" if right else "arm_L", name + ("_r" if right else "_l"), (x0 - g, y0 - (g if y0 <= 12 else 0), -2 - g), (x1 + g, y1 + (g if y1 >= 24 else 0), 2 + g), f)


for right in (True, False):
    shell(right, "shoulder", 20.5, 24, 0.16)
    shell(right, "forearm", 14.6, 17.6, 0.18)
    shell(right, "wrist", 13.7, 14.8, 0.12)
pair("arm", "palm", (3.9, 11.95, -2.0), (8.1, 13.9, 2.12), lambda s, w, h, b: np.tile(SHADE if s != "north" else GREY, (h, w, 1)))
pair("arm", "fingers", (3.95, 11.75, -2.4), (8.05, 13.5, 0.1), fingers)       # the four fingers, closed
pair("arm", "thumb", (6.55, 13.35, -2.75), (7.95, 14.75, -1.4), thumb, (0, 0, 8))


# ----------------------------------------------------------------- the body itself, for Blockbench only
def base(name, u, v, a, b, w, h, d):
    S = SIZE / 64
    uv = lambda *q: dict(uv=[t * S for t in q], texture=0)
    add("base", "base_" + name, a, b, dict(east=uv(u, v + d, u + d, v + d + h), north=uv(u + d, v + d, u + d + w, v + d + h), west=uv(u + d + w, v + d, u + 2 * d + w, v + d + h),
        south=uv(u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h), up=uv(u + d + w, v + d, u + d, v), down=uv(u + d + w, v, u + d + 2 * w, v + d)))


base("head", 0, 0, (-4, 24, -4), (4, 32, 4), 8, 8, 8)
base("body", 16, 16, (-4, 12, -2), (4, 24, 2), 8, 12, 4)
base("arm_r", 40, 16, (4, 12, -2), (8, 24, 2), 4, 12, 4); base("arm_l", 32, 48, (-8, 12, -2), (-4, 24, 2), 4, 12, 4)
base("leg_r", 0, 16, (0, 0, -2), (4, 12, 2), 4, 12, 4); base("leg_l", 16, 48, (-4, 0, -2), (0, 12, 2), 4, 12, 4)


# ================================================================= out
def png(a):
    b = io.BytesIO(); Image.fromarray(a).save(b, "PNG", optimize=True); return b.getvalue()


os.makedirs(OUT + "skins", exist_ok=True)
tex = []
for i, (n_, a) in enumerate((("seiran_skin", skin), ("seiran_parts", atlas))):
    d = png(a)
    open(OUT + "textures/entity/%s.png" % n_, "wb").write(d)
    tex.append({"name": n_ + ".png", "id": str(i), "width": a.shape[1], "height": a.shape[0], "uv_width": SIZE, "uv_height": SIZE, "visible": True, "render_mode": "default",
                "uuid": str(uuid.UUID(int=i + 1)), "source": "data:image/png;base64," + base64.b64encode(d).decode()})
PIV = dict(head=(0, 24, 0), torso=(0, 12, 0), root=(0, 12, 0), arm_R=(5, 22, 0), arm_L=(-5, 22, 0), leg_R=(2, 12, 0), leg_L=(-2, 12, 0), base=(0, 0, 0))
json.dump({"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": "seiran", "resolution": {"width": SIZE, "height": SIZE}, "elements": elements,
           "outliner": [{"name": g, "origin": list(PIV[g]), "uuid": str(uuid.UUID(int=100 + i)), "export": True, "isOpen": False, "children": ch} for i, (g, ch) in enumerate(groups.items())],
           "textures": tex}, open(OUT + "skins/seiran.bbmodel", "w", newline="\n"), separators=(",", ":"))
print(len(elements), "cubes, picture filled to", shelf[1] + shelf[2], "of", SIZE)
