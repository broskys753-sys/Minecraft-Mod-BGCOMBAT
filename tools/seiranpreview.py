"""A look at skins/seiran.bbmodel (or null.bbmodel: BGWHO=null, igris.bbmodel: BGWHO=igris) without the game: python tools/seiranpreview.py out.png [yaw,pitch,pose[,zoom,height] ...]   (pose: stand, guard, spread, cross)"""
import json, math, os, sys
import numpy as np
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/bgblades/")
WHO = os.environ.get("BGWHO", "seiran")
M = json.load(open(A + "skins/%s.bbmodel" % WHO))
TEX = [np.array(Image.open(A + "textures/entity/%s.png" % n).convert("RGBA")).astype(float) for n in (WHO + "_skin", WHO + "_parts")]
RES = M["resolution"]["width"]


def rot(e):
    x, y, z = (math.radians(t) for t in e)
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])


# upper turn, lower turn of every limb; ahead = -z: a positive x turn lifts a limb ahead
POSES = dict(stand={}, guard=dict(arm_R=((60, -35, 20), (30, 0, 0)), arm_L=((-25, 0, -25), (75, 0, 0)), leg_R=((35, 0, 48), (-60, 0, -40)), leg_L=((35, 0, -48), (-60, 0, 40))),
             spread=dict(leg_R=((12, 0, 42), (-20, 0, -8)), leg_L=((12, 0, -42), (-20, 0, 8))),
             cross=dict(arm_R=((45, 25, -8), (95, 0, 0)), arm_L=((50, -25, 8), (95, 0, 0)), leg_R=((0, 0, 4), (0, 0, 0)), leg_L=((0, 0, -4), (0, 0, 0))))
HINGE = dict(arm_R=((5, 22, 0), (6, 18, 0)), arm_L=((-5, 22, 0), (-6, 18, 0)), leg_R=((2, 12, 0), (2, 6, 0)), leg_L=((-2, 12, 0), (-2, 6, 0)))
CORN = dict(north=("110", "010", "000", "100"), south=("011", "111", "101", "001"), east=("111", "110", "100", "101"), west=("010", "011", "001", "000"),
            up=("010", "110", "111", "011"), down=("001", "101", "100", "000"))
NOR = dict(north=(0, 0, -1), south=(0, 0, 1), east=(1, 0, 0), west=(-1, 0, 0), up=(0, 1, 0), down=(0, -1, 0))


def shape(g, p):
    """His build: the same as FighterSkin.shape in the game (change both)."""
    x, y, z = p; mix = lambda a, b, k: a + (b - a) * min(1, max(0, k))
    if WHO == "igris":  # 0.144: broad plates over a narrow waist
        if g == "head": return [x * .73, 25 + (y - 24) * .82, z * .80]
        if g == "torso": k = (20 - y) / 6; return [x * mix(.95, .74, k), y, z * mix(.94, .84, k)]
        if g == "root": return [x * .80, y, z * .88]
        if g.startswith("arm"): return [math.copysign(5.5 + (abs(x) - 6) * .80, x), y, z * .80]
        if g.startswith("leg"): return [math.copysign(2.0 + (abs(x) - 2) * .84, x), y, z * .86]
        return p
    if WHO == "null":  # slim shoulders and arms, narrow waist
        if g == "head": return [x * .84, 24 + (y - 24) * .84, z * .84]
        if g == "torso": k = (20 - y) / 5; return [x * mix(.93, .8, k), y, z * mix(.95, .88, k)]
        if g == "root": return [x * .86, y, z * .92]
        if g.startswith("arm"): return [math.copysign(5.3 + (abs(x) - 6) * .76, x), y, z * .78]
        if g.startswith("leg"): k = (12.3 - y) / 5; return [x * mix(.86, 1, k), y, z * mix(.92, 1, k)]
        return p
    if g == "head": return [x * .82, 24 + (y - 24) * .82, z * .82]
    if g == "torso": k = (19 - y) / 4; return [x * mix(.86, .7, k), y, z * mix(.9, .84, k)]
    if g == "root": return [x * .78, y, z * .88]
    if g.startswith("arm"): return [math.copysign(5.4 + (abs(x) - 6) * .82, x), y, z * .84]
    if g.startswith("leg"): k = (12.3 - y) / 4.1; return [x * mix(.82, 1, k), y, z * mix(.9, 1, k)]
    return p


def quads(pose):
    P = POSES[pose]
    grp = {u: g["name"] for g in M["outliner"] for u in g["children"]}
    for e in M["elements"]:
        g = grp[e["uuid"]]
        if e.get("type") == "mesh":  # (Igris: pieces with slanted sides)
            nm = e["name"]
            for f in e["faces"].values():
                ids = f["vertices"]; ids = ids + ids[-1:] * (4 - len(ids)); p = np.array([e["vertices"][i] for i in ids], float)
                p = np.array([shape(g, q) for q in p]); n = np.cross(p[2] - p[0], p[3] - p[1]); n = n / max(1e-9, np.linalg.norm(n))
                if g in HINGE and g in P:
                    up, low = P[g]; half = nm.startswith(("knee", "pauldron")); y = np.mean([v[1] for v in e["vertices"].values()])
                    down = nm.startswith("low_") or g.startswith("leg") and (y < 6 or nm.startswith("knee"))
                    if down: L = rot([t / 2 for t in low] if nm.startswith("knee") else low); p = (p - HINGE[g][1]) @ L.T + HINGE[g][1]; n = L @ n
                    U = rot([t / 2 for t in up] if nm.startswith("pauldron") else up); p = (p - HINGE[g][0]) @ U.T + HINGE[g][0]; n = U @ n
                yield p, n, [f["uv"][i] for i in ids], int(f["texture"])
            continue
        a, b, o, R = np.array(e["from"]), np.array(e["to"]), np.array(e["origin"]), rot(e["rotation"])
        parts = [(a, b, 0, 1)]
        if g == "base" and e["name"][5:8] in ("arm", "leg"):
            mid = 18 if e["name"][5:8] == "arm" else 6
            parts = [(np.array([a[0], mid, a[2]]), b, 0, .5), (a, np.array([b[0], mid, b[2]]), .5, 1)]
            g = e["name"][5:8] + "_" + e["name"][-1].upper()
        elif g == "base": g = "head" if e["name"] == "base_head" else "torso"
        if g == "torso":  # (in slices: the waist is narrower)
            parts = [(np.array([a[0], b[1] - (b[1] - a[1]) * (i + 1) / 6, a[2]]), np.array([b[0], b[1] - (b[1] - a[1]) * i / 6, b[2]]), i / 6, (i + 1) / 6) for i in range(6)]
        for a, b, v0, v1 in parts:
            for s, f in e["faces"].items():
                if f.get("texture") is None: continue
                p = np.array([[(a, b)[int(k[i])][i] for i in range(3)] for k in CORN[s]], float)
                n = R @ np.array(NOR[s], float); p = (p - o) @ R.T + o
                if e["name"].startswith(("hair", "fringe", "lock")): n = (lambda q: q / np.linalg.norm(q))(n * 1.2 + (lambda q: q / np.linalg.norm(q))((a + b) / 2 - np.array([0, 28.5, 0.2])) + np.array([0, 0.5, 0]))  # (as in the game)
                if WHO == "igris":  # (the body under the armour: thinner than it; FighterSkin.under)
                    p = np.array([[x * .84, 28 + (y - 28) * .84, z * .84] if g == "head" else [x * .88, y, z * .84] if g in ("torso", "root") else [math.copysign(6 if "arm" in g else 2, x) * .16 + x * .84 if True else x, y, z * .84] for x, y, z in p])
                p = np.array([shape(g, q) for q in p])
                if g in HINGE and g in P:
                    up, low = P[g]
                    knee = e["name"].startswith("knee")  # (half of the bend, as in the game)
                    if knee or (a[1] + b[1]) / 2 < HINGE[g][1][1]:
                        L = rot([t / 2 for t in low] if knee else low); p = (p - HINGE[g][1]) @ L.T + HINGE[g][1]; n = L @ n
                    U = rot(up); p = (p - HINGE[g][0]) @ U.T + HINGE[g][0]; n = U @ n
                u0, w0, u1, w1 = f["uv"]
                if s not in ("up", "down"): w0, w1 = w0 + (w1 - w0) * v0, w0 + (w1 - w0) * v1
                yield p, n, [(u0, w0), (u1, w0), (u1, w1), (u0, w1)], int(f["texture"])


def render(yaw, pitch, pose, zoom=15, cy=17, W=560, H=640):
    V = rot((pitch, 0, 0)) @ rot((0, yaw, 0))
    img = np.zeros((H, W, 3)); img[:] = (45, 25, 45); Z = np.full((H, W), 1e9)
    for p, n, uv, t in quads(pose):
        q = (p - [0, cy, 0]) @ V.T; q[:, 2] += 90; k = zoom * 90 / q[:, 2]
        sx, sy = W / 2 - q[:, 0] * k, H / 2 - q[:, 1] * k
        lit = 0.62 + 0.38 * max(0, float(n @ np.array([-0.2, 0.85, -0.5])) * 0.7 + 0.45)
        lit = min(1, lit)
        for tri in ((0, 1, 2), (0, 2, 3)):
            X, Y = sx[list(tri)], sy[list(tri)]; w = 1 / q[list(tri), 2]
            x0, x1, y0, y1 = max(0, int(X.min())), min(W - 1, int(X.max()) + 1), max(0, int(Y.min())), min(H - 1, int(Y.max()) + 1)
            if x0 >= x1 or y0 >= y1: continue
            gx, gy = np.meshgrid(np.arange(x0, x1) + .5, np.arange(y0, y1) + .5)
            d = (X[1] - X[0]) * (Y[2] - Y[0]) - (X[2] - X[0]) * (Y[1] - Y[0])
            if abs(d) < 1e-6: continue
            b1 = ((gx - X[0]) * (Y[2] - Y[0]) - (X[2] - X[0]) * (gy - Y[0])) / d; b2 = ((X[1] - X[0]) * (gy - Y[0]) - (gx - X[0]) * (Y[1] - Y[0])) / d; b0 = 1 - b1 - b2
            iw = b0 * w[0] + b1 * w[1] + b2 * w[2]
            ok = (b0 >= 0) & (b1 >= 0) & (b2 >= 0); z = 1 / np.where(iw == 0, 1, iw)
            ok &= z < Z[y0:y1, x0:x1]
            U = sum(bb * ww * uv[i][0] for bb, ww, i in zip((b0, b1, b2), w, tri)) * z / RES; T = sum(bb * ww * uv[i][1] for bb, ww, i in zip((b0, b1, b2), w, tri)) * z / RES
            tx = TEX[t]; c = tx[np.clip((T * tx.shape[0]).astype(int), 0, tx.shape[0] - 1), np.clip((U * tx.shape[1]).astype(int), 0, tx.shape[1] - 1)]
            ok &= c[..., 3] > 25
            img[y0:y1, x0:x1][ok] = c[ok][:, :3] * lit; Z[y0:y1, x0:x1][ok] = z[ok]
    return Image.fromarray(img.astype(np.uint8))


if __name__ == "__main__":
    views = [v.split(",") for v in sys.argv[2:]] or [["0", "-12", "stand"]]
    ims = [render(float(v[0]), float(v[1]), v[2], *(float(x) for x in v[3:])) for v in views]
    o = Image.new("RGB", (560 * min(3, len(ims)), 640 * ((len(ims) + 2) // 3)))
    for i, m in enumerate(ims): o.paste(m, (560 * (i % 3), 640 * (i // 3)))
    o.save(sys.argv[1])
