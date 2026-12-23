"""0.114: Seiran's looks, after the user's picture: python tools/seiranskin.py

Writes the painted body (seiran_skin.png, a common 64x64 player skin at four times the size), the picture of the parts
in relief (seiran_parts.png) and the model with those parts (skins/seiran.bbmodel: it opens in Blockbench, and the mod
reads this very file). Model space = Blockbench = Epic Fight's in pixels: +Y up, +X HIS RIGHT, -Z ahead.
Groups are named after what they follow (FighterSkin.java); the 'base_' cubes are the body Epic Fight draws, only there to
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
LASH = [c("A8447C"), c("BE5082"), c("D6628A"), c("E5788A"), c("FF8A92")]  # around the eyes
HAIR = [c("A03458"), c("B83C5A"), c("D24A60"), c("E45E64"), c("FC7070")]  # (0.120: a little redder than the pink of the image, as the user asked)
VEST = [c("A03850"), c("BE4A58"), c("D25C62")]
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
            for yy in (y - 1, y) if d <= 9 else (): put(yy, d, LASH[2])  # (behind the lid in relief)
        for y in range(18, 23): put(y, 2, LASH[1])
        for y in range(17, 22): put(y, 10, LASH[2])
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
        a[0:5] = HAIR[1]  # the skin under the hair is pink too: nothing pale shows between the locks
        (a[:19, 0:11] if flip else a[:19, 21:])[:] = HAIR[1]
        q = a[:, ::-1] if flip else a  # (column 31 = the back edge) the bands of the neck, rising towards the back
        for x in range(20, 32):
            up = (x - 20) // 4
            q[27 - up:29 - up, x] = NAVY; q[30 - up:32 - up, x] = NAVY
    f[0:3] = HAIR[1]
    b["back"][:] = HAIR[1]; b["back"][21:] = CREAM; b["back"][21:23] = SHADE
    b["back"][25:27] = NAVY; b["back"][28:30] = NAVY; b["back"][31] = SHADE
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
    if not name.startswith(("lock", "bead", "lid", "brow", "knee")):  # every box a hair bigger than the one before: no two sides on the same plane (they would flicker)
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
    if name.startswith("knee"): a, b = [t - 0.03 for t in a], [t + 0.03 for t in b]  # (the two knees touch: not on the same planes)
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


# The folds of the trousers, half a pixel a letter, 0 = the darkest grey ... 3 = white; from the belt (12.4) down to the hem (3.9).
# Ahead: from the outer edge to the inner one; beside: from the front to the back.
FOLD_A = """333332233333 333322233322 333322333221 333222332211 332223322111 332233221110 322332211100 223322111000
333322211000 333221111100 332211111110 332211111100 322211111000 332221110001 322200000011 332221100111 222111000000""".split()
FOLD_B = """333333323332 333332223322 333322233321 333322333211 333223332110 332233321100 322333221000 223332211000
333322233321 332223333321 322233333211 322233333211 332233333221 322223332211 221111222211 332222111100 222211111000""".split()
FOLD_SIDE = """33333322333333 33332223333322 33322233333222 33322333332223 33223333322233 32233332222333 22333322223332 23333222233322
33333333333333 33332233333222 33322223332221 33222223322211 32222233222111 32221133221112 22111122211122 33222233322222 22111122211111""".split()


def slant(a):
    """Twice as fine, the steps of a slanting edge cut at 45 degrees (Scale2x)."""
    q = np.pad(a, 1, mode="edge"); up, dn, lf, rt = q[:-2, 1:-1], q[2:, 1:-1], q[1:-1, :-2], q[1:-1, 2:]
    o = np.repeat(np.repeat(a, 2, 0), 2, 1); go = (up != dn) & (lf != rt)
    for y, x, v, z in ((0, 0, up, lf), (0, 1, up, rt), (1, 0, dn, lf), (1, 1, dn, rt)): o[y::2, x::2] = np.where(go & (v == z), v, a)
    return o


FOLDS = [np.kron(slant(np.array([[int(c_) for c_ in r] for r in f])), np.ones((2, 2), int)) for f in (FOLD_A, FOLD_B, FOLD_SIDE)]  # (8 to the pixel)


def cloth(s, w, h, box, dim=0):
    """White cloth in big slanting folds that run on from one box to the next."""
    if s in ("up", "down"): return np.tile(np.array(WHITE)[3 if s == "up" else 0], (h, w, 1)).reshape(h, w, -1)
    right = box[0][0] + box[1][0] > 0
    out = np.zeros((h, w), int)
    for x in range(w):
        k = (x + 0.5) / w
        if s in ("north", "south"):
            at = box[1][0] + (box[0][0] - box[1][0]) * (k if s == "north" else 1 - k)
            f, c_ = FOLDS[int(right == (s == "south"))], 5.3 - abs(at)
        else:
            at = box[0][2] + (box[1][2] - box[0][2]) * (k if s == "west" else 1 - k)
            f, c_ = FOLDS[2], (at + 2.9) * 1.2
        for y in range(h):
            r = 12.4 - (box[1][1] + (box[0][1] - box[1][1]) * (y + 0.5) / h)
            out[y, x] = f[min(max(int(r * 8), 0), f.shape[0] - 1), min(max(int(c_ * 8), 0), f.shape[1] - 1)]
    if h > 5 and s in ("east", "west"): out[0] = np.minimum(3, out[0] + 1)
    if s in ("east", "west") and (s == "east") != right: out = np.maximum(0, out - 1)  # between the legs
    return np.array(WHITE)[np.maximum(0, out - dim)]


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
    a = np.full((20, 40), -1)
    for y, line in enumerate(rows):
        for x, t in enumerate(line):
            if t != ".": a[y, 20 + x] = a[y, 19 - x] = int(t)
    # nobody's hair is the same on both sides: some tips shorter, longer or moved on his left
    a[0, 14:18] = -1; a[1, 17] = 4; a[2, 5:8] = -1; a[3, 4:6] = 4; a[4, 0:3] = -1; a[5, 1:3] = 4; a[1, 27:29] = 4; a[0, 26] = 4; a[2, 33] = 4; a[7, 38:] = -1; a[8, 39] = 3
    for y, most in enumerate((13, 14, 14, 15, 16, 16, 17, 17, 18, 18, 19, 19)):  # rounder towards the top
        a[y, :20 - most] = -1; a[y, 20 + most + (y % 3 == 1):] = -1
    for y in range(10, 15):  # the band over the forehead lies in shadow
        q = a[y, 5 + y % 2:35 - y % 2]; q[q >= 3] -= 1
    a[13, 19:21] = 4; a[14, 19:21] = 3
    r = random.Random(23)
    for _ in range(34):
        x, y, w, h = r.randint(0, 37), r.randint(2, 9), r.choice((2, 3, 4)), r.choice((1, 2))
        q = a[y:y + h, x:x + w]; q[q >= 0] = r.choice((2, 3, 3, 4))
    return a


CREST = crest_picture()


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


rnd = random.Random(3)
# seen from the side: the sheet over the forehead, then the round body behind it down to the neck: (z, y)
OUTLINE = [(-4.6, 31.1), (-2.6, 33.3), (0.0, 33.6), (2.2, 33.0), (4.0, 32.15), (4.27, 30.1)]


def over(z):
    for (z0, y0), (z1, y1) in zip(OUTLINE, OUTLINE[1:]):
        if z0 <= z <= z1: return y0 + (y1 - y0) * (z - z0) / (z1 - z0)
    return OUTLINE[0][1] if z < 0 else OUTLINE[-1][1]


one = lambda t: (lambda s, w, h, b: np.tile(HAIR[t], (h, w, 1)))
DEEP_IN = (0.0, 0.06, 0.12, 0.18, 0.24)  # how far a lock stands out: the lighter, the further


def drop(x):
    """How much lower the top lies towards the two sides."""
    return 0.7 * max(0.0, (abs(x) - 2.6) / 2.3) ** 2


def tuft(t):
    """The skin of one lock: its own pink, a lighter root or tip, a darker underside and edge."""
    def paint(s, w, h, box):
        a = np.full((h, w), t)
        if s == "down": a[:] = max(0, t - 2)
        elif s == "up": a[:] = min(4, t + 1)
        elif h > 2:
            a[-1] = max(0, t - 1)
            if w > 1 and random.random() < 0.5: a[random.randrange(h - 1), random.randrange(w)] = min(4, t + 1)
        return np.array(HAIR)[a]
    return paint


def blocks(a, wide, tall, r):
    """Cuts a picture of tones into boxes of one tone, never larger than wide x tall: (row, column, height, width, tone)."""
    left, out = a >= 0, []
    for y in range(a.shape[0]):
        for x in range(a.shape[1]):
            if not left[y, x]: continue
            W, T, t, w, h = r.randint(1, wide), r.randint(max(2, tall // 2), tall), a[y, x], 1, 1
            while w < W and x + w < a.shape[1] and left[y, x + w] and a[y, x + w] == t: w += 1
            while h < T and y + h < a.shape[0] and left[y + h, x:x + w].all() and (a[y + h, x:x + w] == t).all(): h += 1
            left[y:y + h, x:x + w] = False; out.append((y, x, h, w, int(t)))
    return out


G = 0.02  # neighbours overlap by a hair
# ahead: every lock of the picture a block of its own, its free end upwards; some lift off
for n, (y, x, h, w, t) in enumerate(blocks(CREST, 4, 3, rnd)):
    x0, x1 = (x - 20) / 4 * 0.94, (x + w - 20) / 4 * 0.94
    y0, y1, out = 31.05 + (20 - y - h) / 5.8, 31.05 + (20 - y) / 5.8, DEEP_IN[t] + rnd.uniform(0, 0.09)
    rim = y < 12 and (y == 0 or (CREST[y - 1, x:x + w] < 0).any())
    e = rnd.choice((0.08, 0.2, 0.32)) if rim else rnd.choice((0, 0, 0.12, 0.25)) if t > 2 and y < 12 else 0
    lift = rnd.uniform(-4, 14) if rim else rnd.uniform(6, 16) if e else 0
    py, pz = 31.05 + (y0 - 31.05) * math.cos(math.radians(37)), -4.72 + (y0 - 31.05) * math.sin(math.radians(37))
    cube(H, "lock_crest_%d" % n, (x0 - G, py - G, pz - out), (x1 + G, py + y1 - y0 + G + e, pz + 0.3), tuft(t), (37 - lift, 0, 0), (0, py, pz))
for sg in (1, -1):
    for n in range(12):
        z = -4.45 + n * 0.22; y = over(z) - 0.12 + rnd.uniform(-0.1, 0.12); X = sorted((sg * 3.7, sg * (4.58 - max(0, n - 6) * 0.07 + rnd.uniform(0, 0.06))))
        cube(H, "lock_join_%d%s" % (n, "r" if sg > 0 else "l"), (X[0], y - 0.95, z), (X[1], y, z + 0.42), tuft(rnd.choice((3, 4, 3, 2))))
# behind: a dark ground under it all, and on it the locks falling from the top down to the neck
row, pieces = 0, []
for i, ((z0, y0), (z1, y1)) in enumerate(zip(OUTLINE, OUTLINE[1:])):
    long, lean = math.hypot(z1 - z0, y1 - y0), math.degrees(math.atan2(z1 - z0, y1 - y0))
    cube(H, "hair_ground_%d" % i, (-3.7, y0 - 0.05, z0 + 0.35), (3.7, y0 + long + 0.05, z0 + 0.8), one(1), skip=("up", "down", "south"), turn=(lean, 0, 0), pivot=(0, y0, z0))
    if i: pieces.append((row, y0, z0, long, lean)); row += long * 4
cube(H, "hair_ground_back", (-4.4, 25.75, 3.7), (4.4, 30.2, 4.14), one(1), skip=("up", "east", "west"))
pieces.append((row, 30.1, 4.27, 5.05, 180))
for i, (at, y0, z0, long, lean) in enumerate(pieces):
    first, last = round(at), round(at + long * 4)
    d = (math.sin(math.radians(lean)), math.cos(math.radians(lean)))  # the way down along the head (z, y)
    for n, (y, x, h, w, t) in enumerate(blocks(BACK[first:last], 3, 8, rnd)):
        a0, a1 = y / 4, (y + h) / 4 + rnd.choice((0, 0.1, 0.3))
        if i == len(pieces) - 1: a1 = a1 if a1 < long - 0.3 else long + rnd.choice((-0.4, -0.15, 0, 0.2, 0.45))
        out = DEEP_IN[t] + rnd.uniform(0, 0.08)
        out *= 0.65  # (close to the head behind)
        if i < len(pieces) - 1: out -= drop((x + w / 2 - 20) / 4) * (1.0 if i < len(pieces) - 3 else 0.35 if i < len(pieces) - 2 else 0.0)
        py, pz = y0 + a0 * d[1], z0 + a0 * d[0]
        lift = rnd.uniform(3, 7) if rnd.random() < 0.3 else 0
        cube(H, "lock_back_%d_%d" % (i, n), ((x - 20) / 4 * 0.92 - G, py - G, pz - out), ((x + w - 20) / 4 * 0.92 + G, py + a1 - a0 + G, pz + max(0.25, 0.4 - out)), tuft(t), (lean - lift, 0, 0), (0, py, pz), skip=("south",))
# the sides: a lobe down to the ears, and behind these down to the neck; the two are not alike
for right in (True, False):
    sg = 1 if right else -1
    a = FLANK.copy(); r = random.Random(41 if right else 77)
    for _ in range(26):
        x, y, w, h = r.randint(2, 44), r.randint(4, 44), 2, r.randint(2, 5); q = a[y:y + h, x:x + w]; q[:] = np.clip(q + r.choice((-1, 1)), 0, 4)
    for yy in range(48):
        for xx in range(48):
            z, y = (xx + 0.5) / 4 - 6, 36 - (yy + 0.5) / 4
            low = 30.5 if z < -4.4 else 29.9 if z < -3.9 else 29.3 if z < -3.4 else 28.85 if z < -2.6 else 28.1 if -2.5 < z < -1.75 else 28.6 if z < 0.9 else 27.3 if z < 1.7 else 26.2 if z < 2.9 else 25.1
            if (xx // 2 + (0 if right else 1)) % 3 == 0 and z < 0.9: low += 0.25
            if z < -4.65 or z > 4.25 or y < low or y > over(z) - (0.3 if z < 3.5 else 0.15): a[yy, xx] = -1
    lo, hi = (3.95, 4.4) if right else (-4.4, -3.95)
    for k, (z0, z1, y0) in enumerate(((-4.3, -3.2, 30.0), (-3.2, 0.95, 28.9), (0.95, 4.1, 26.4))):  # the ground
        zz = z0
        while zz < z1 - 0.01:
            ze = min(z1, zz + 0.55); cube(H, "lock_ground_%d_%d%s" % (k, round(zz * 100), "r" if right else "l"), (lo, y0, zz), (hi, min(over(zz), over(ze)) - 0.75, ze), one(1), skip=("up", "west" if right else "east")); zz = ze
    for n, (y, x, h, w, t) in enumerate(blocks(a, 3, 7, rnd)):
        z0, z1, y1, y0 = x / 4 - 6, (x + w) / 4 - 6, 36 - y / 4, 36 - (y + h) / 4 - rnd.choice((0, 0.1, 0.25))
        if y0 < 28.6 and -1.75 <= z0 < 0.9: y0 = 28.6
        out = DEEP_IN[t] + rnd.uniform(0, 0.08)
        lift = sg * rnd.uniform(4, 11) if rnd.random() < 0.3 and h > 3 else 0  # (the lower end comes away)
        X0, X1 = sorted((sg * 4.25, sg * (4.5 + out)))
        cube(H, "lock_side_%d%s" % (n, "r" if right else "l"), (X0, y0, z0 - G), (X1, y1, z1 + G), tuft(t), (0, 0, lift), (sg * 4.5, y1, z0), skip=("west" if right else "east",))
# tips breaking the outline: short, uneven, pointing up and back on top, outwards at the back edges
for n in range(30):
    z = rnd.uniform(-1.6, 3.4); x = rnd.uniform(-4.4, 3.8); l = rnd.uniform(0.6, 1.15)
    cube(H, "lock_tip_%d" % n, (x, over(z) - 0.1 - drop(x), z), (x + rnd.uniform(0.4, 0.85), over(z) - drop(x) + rnd.uniform(0.18, 0.36), z + l), tuft(rnd.choice((4, 4, 3))), (rnd.uniform(-12, 22), rnd.uniform(-22, 22), 0))
for n in range(13):
    sg = 1 if n % 2 else -1; y = 25.4 + n * 0.43 + rnd.uniform(-0.2, 0.2); z = rnd.uniform(2.8, 3.7) if y < 30.5 else rnd.uniform(1.6, 2.8); X = sorted((sg * 4.2, sg * rnd.uniform(4.75, 5.0)))
    cube(H, "lock_edge_%d" % n, (X[0], y, z), (X[1], y + 0.28, z + rnd.uniform(0.45, 0.8)), tuft(rnd.choice((3, 3, 4, 2))), (0, 0, -sg * rnd.uniform(0, 22)), (sg * 4.5, y, z))
# at the corners of the forehead: a thin strip hanging down, its end turned outwards
pair(H, "fringe_strip", (4.15, 29.95, -4.68), (4.62, 31.2, -4.25), one(3), skip=("south",))
pair(H, "fringe_strip_low", (4.25, 29.65, -4.62), (4.66, 30.6, -4.0), one(2))
pair(H, "lock_strip_end", (4.35, 29.65, -4.7), (4.95, 29.95, -4.35), one(4))
# ----------------------------------------------------------------- face
pair(H, "ear", (3.9, 25.3, -1.5), (4.75, 28.6, 0.9), ear)
pair(H, "lid", (0.5, 27.3, -4.17), (3.6, 27.72, -3.95), strip([LASH[1], LASH[2], LASH[3], LASH[4], LASH[4]]), (0, 0, 16), (0.5, 27.4, -4))
pair(H, "brow", (0.7, 28.75, -4.2), (3.4, 29.12, -3.95), strip([HAIR[1], HAIR[2], HAIR[3], HAIR[4], HAIR[4]]), (0, 0, 9), (0.7, 28.8, -4))
# ----------------------------------------------------------------- the open jacket
T = "torso"
pair(T, "vest_front", (2.05, 16.6, -2.75), (4.6, 24.0, -2.05), vest, (2.5, 0, 0), (3, 24, -2))
pair(T, "vest_shoulder", (1.75, 23.8, -2.7), (4.45, 24.5, 2.7), vest)
pair(T, "vest_side", (3.95, 16.6, -2.6), (4.5, 23.9, 2.4), vest, (0, 0, 5), (4.2, 23.9, 0))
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
# ----------------------------------------------------------------- trousers: narrow on the thigh, then one small step around the knee (wider was refused: "troppo gonfia")
# (the "knee" boxes turn half as much as the knee does: thigh and shin would otherwise carry two boxes that cross each other)
# As in the outline the user drew: the thigh straight; a step on both flanks, each hanging down outwards (two halves, leaning
# apart), the cloth narrowing below it; its lower edge ragged, a second, narrower layer coming out from under it.
pair("leg", "hip", (-0.05, 6.4, -2.26), (4.22, 12.3, 2.26), cloth)
pair("leg", "knee_outer", (1.6, 5.4, -2.6), (4.62, 8.4, 2.6), cloth, (0, 0, -10), (1.9, 6.8, 0))
pair("leg", "knee_inner", (-0.2, 5.4, -2.56), (2.4, 8.4, 2.56), cloth, (0, 0, 10), (1.9, 6.8, 0))
for i, low in enumerate((5.15, 5.3, 4.7, 4.9, 5.05, 5.25)):  # the ragged edge, from the inner side to the outer one
    x = -0.05 + i * 0.74
    pair("leg", "knee_rag_f%d" % i, (x, low, -2.64), (x + 0.74, 5.9, -2.1), cloth, skip=("up",))
    pair("leg", "knee_rag_b%d" % i, (x, low + 0.12 * (i % 3) - 0.1, 2.1), (x + 0.74, 5.9, 2.64), cloth, skip=("up",))
for i, low in enumerate((5.2, 4.8, 5.0, 4.7, 5.15)):
    pair("leg", "knee_rag_s%d" % i, (3.8, low, -2.2 + i * 0.88), (4.5, 5.9, -1.32 + i * 0.88), cloth, skip=("up",))
pair("leg", "knee_low", (0.1, 4.3, -2.4), (4.28, 5.7, 2.4), lambda *q: cloth(*q, dim=1))
pair("leg", "calf", (0.1, 4.3, -2.14), (4.1, 5.9, 2.14), cloth)
pair("leg", "hem", (0.2, 3.95, -2.08), (4.08, 4.6, 2.08), cloth)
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
pair("arm", "palm", (3.9, 11.95, -2.0), (8.1, 13.9, 2.12), lambda s, w, h, b: np.tile(SHADE if s != "north" else GREY, (h, w, 1)), (0, 90, 0), (6, 12.8, 0))  # (the closed fingers face his side)
pair("arm", "fingers", (3.95, 11.75, -2.4), (8.05, 13.5, 0.1), fingers, (0, 90, 0), (6, 12.8, 0))       # the four fingers, closed
pair("arm", "thumb", (6.55, 13.35, -2.75), (7.95, 14.75, -1.4), thumb, (0, 90, 0), (6, 12.8, 0))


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
