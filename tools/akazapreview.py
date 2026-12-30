"""A look at skins/akaza.bbmodel (or gojo.bbmodel: BGWHO=gojo, igris.bbmodel: BGWHO=igris, genos.bbmodel: BGWHO=genos, BGHOT=1 = his arms alight; muichiro.bbmodel: BGWHO=muichiro, his haori and long hair at rest) without the game: python tools/akazapreview.py out.png [yaw,pitch,pose[,zoom,height] ...]   (pose: stand, guard, spread, cross)"""
import json, math, os, sys
import numpy as np
from PIL import Image
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../src/main/resources/assets/bgblades/")
WHO = os.environ.get("BGWHO", "akaza")
M = json.load(open(A + "skins/%s.bbmodel" % WHO))
TEX = [np.array(Image.open(A + "textures/entity/%s.png" % n).convert("RGBA")).astype(float) for n in (WHO + "_skin", WHO + "_parts")]
RES = M["resolution"]["width"]
if WHO == "genos" and os.environ.get("BGHOT"): TEX[1] = (lambda h: np.where(h[..., 3:] > 0, h, TEX[1]))(np.array(Image.open(A + "textures/entity/genos_embers.png").convert("RGBA")).astype(float))  # (0.203: the arms alight)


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
    if WHO == "genos": return [x * .9, 24 + (y - 24) * .9, z * .9] if g == "head" else p  # 0.222: his model already has its true measures, only the head a little smaller (FighterSkin.shapeGenos)
    if WHO == "muichiro":  # 0.169: slim, Gojo's arms, the head on a neck
        if g == "head": return [x * .84, 24.75 + (y - 24) * .84, z * .84]
        if g == "torso": k = (20 - y) / 5; return [x * mix(.90, .78, k), y, z * mix(.92, .86, k)]
        if g == "root": return [x * .82, y, z * .90]
        if g.startswith("leg"): return [math.copysign(1.9 + (abs(x) - 2) * .86, x), y, z * .88]
    if WHO in ("gojo", "muichiro"):  # slim shoulders and arms, narrow waist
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


def loose():
    """0.169: what the game moves by itself (Muichiro's haori and long hair), as it hangs at rest."""
    C = json.load(open(A + "skins/muichiro_cloth.json"))
    if len(TEX) < 4: TEX.extend(np.array(Image.open(A + "textures/entity/muichiro_%s.png" % n).convert("RGBA")).astype(float) for n in ("haori", "hair"))
    turned = lambda q: (lambda n: n / max(1e-9, np.linalg.norm(n)))(np.cross(q[2] - q[0], q[3] - q[1]))
    for s in C["sheets"]:
        n, m = s["n"], s["m"]; p = np.array(s["at"]).reshape(m, n, 3); w = n if s["closed"] else n - 1; sg = -1 if s["joint"] == "arm_L" else 1
        for r in range(m - 1):
            for c in range(w):
                q = p[[r, r, r + 1, r + 1], [c, (c + 1) % n, (c + 1) % n, c]]; nn = turned(q); mid = p[r].mean(0) if s["closed"] else np.array([0, q[0][1], 0])
                if nn @ (q.mean(0) - mid) < 0: nn = -nn
                for side in (0, 2):
                    u0, u1 = s["uv"][side:side + 2]; u = lambda i: (u0 + (u1 - u0) * i / w) * RES
                    yield q + nn * (.06 if side == 0 else -.06), nn if side == 0 else -nn, [(u(c), r / (m - 1) * RES), (u(c + 1), r / (m - 1) * RES), (u(c + 1), (r + 1) / (m - 1) * RES), (u(c), (r + 1) / (m - 1) * RES)], 2
    K = C["k"]
    for l in C["locks"]:
        p = np.cumsum(np.vstack([l["root"], np.array(l["way"]).reshape(-1, 3)]), 0); p[:, 2] = np.where((l["group"] == 0) & (p[:, 1] < 24), np.maximum(p[:, 2], 3.2), p[:, 2]); a = np.array([math.cos(l["turn"]), 0, math.sin(l["turn"])]); line = []
        for k in range(K):  # (the curl of the lock is drawn, not worked out: as in MuichiroCloth.lock)
            t = p[min(K - 1, k + 1)] - p[max(0, k - 1)]; t /= np.linalg.norm(t); a = a - t * (a @ t); a /= np.linalg.norm(a); g = k / (K - 1); line.append((p[k] + a * l["curl"] * g ** 1.1 * math.sin(math.pi * (g * l["waves"] + l["phase"])), a))
        rings = []
        for k in range(K):
            t = line[min(K - 1, k + 1)][0] - line[max(0, k - 1)][0]; t /= np.linalg.norm(t); c, a = line[k]; a = a - t * (a @ t); a /= np.linalg.norm(a); g = k / (K - 1); w = l["thick"] * (.65 + .35 * g / .2 if g < .2 else (1 - ((g - .2) / .8) ** 2.2) ** .9)
            up = np.cross(a, t); rings.append([c + a * w * math.cos(q * math.pi / 3) + up * w * .34 * math.sin(q * math.pi / 3) for q in range(6)])
        for k in range(K - 1):
            for c in range(6):
                q = np.array([rings[k][c], rings[k][(c + 1) % 6], rings[k + 1][(c + 1) % 6], rings[k + 1][c]]); nn = turned(q); nn = nn if nn @ (q.mean(0) - (line[k][0] + line[k + 1][0]) / 2) > 0 else -nn
                u = lambda i: (l["tint"] * .5 + i / 12) * RES; yield q, nn, [(u(c), k / (K - 1) * RES), (u(c + 1), k / (K - 1) * RES), (u(c + 1), (k + 1) / (K - 1) * RES), (u(c), (k + 1) / (K - 1) * RES)], 3


def katana():
    """0.171: Muichiro's sword in its scabbard at his left hip (BGSWORD=1: the sword alone, drawn, across the picture)."""
    m = json.load(open(A + "skins/muichiro_katana.bbmodel")); H = np.array(json.load(open(A + "skins/muichiro_cloth.json"))["hip"]).reshape(3, 4)
    if len(TEX) < 5: list(loose()); TEX.append(np.array(Image.open(A + "textures/entity/muichiro_katana_parts.png").convert("RGBA")).astype(float))
    alone = os.environ.get("BGSWORD"); grp = {u: g["name"] for g in m["outliner"] for u in g["children"]}
    for e in m["elements"]:
        for f in e["faces"].values():
            ids = f["vertices"]; ids = ids + ids[-1:] * (4 - len(ids)); p = np.array([e["vertices"][i] for i in ids], float)
            if alone: p = np.stack([p[:, 2] + 4.5, p[:, 1] + (18.2 if grp[e["uuid"]] == "torso" else 15), p[:, 0]], 1) * [1, 1, -1]
            else: p = p @ H[:, :3].T + H[:, 3]
            n = np.cross(p[2] - p[0], p[3] - p[1]); yield p, n / max(1e-9, np.linalg.norm(n)), [f["uv"][i] for i in ids], 4


def shown(name, g):
    """0.228: Genos' right hand: closed; BGOPEN=1 = open (as FighterSkin.java)."""
    if name.startswith("pauldron_ult_"): return bool(os.environ.get("BGULT"))  # (0.234: the thrusters of the ultimate)
    if name.startswith("rig_"): return bool(os.environ.get("BGRIG"))  # (0.242: the furnace of the fourth ultimate)
    if name.startswith("low_open"): return bool(os.environ.get("BGOPEN"))
    if name.startswith(("low_gun_", "low_blade_")): return bool(os.environ.get("BGCANNON"))  # (0.240: the cannon of his left arm)
    if os.environ.get("BGCANNON") and g == "arm_L" and name.startswith(("low_hand", "low_finger", "low_thumb")): return False
    return not (os.environ.get("BGOPEN") and g == "arm_R" and name.startswith(("low_hand", "low_finger", "low_thumb")))


def quads(pose):
    if os.environ.get("BGSWORD"): yield from katana(); return
    if WHO == "muichiro" and pose == "stand": yield from katana()
    P = POSES[pose]
    if WHO == "muichiro" and not P and not os.environ.get("BGBARE"): yield from loose()
    grp = {u: g["name"] for g in M["outliner"] for u in g["children"]}
    for e in M["elements"]:
        g = grp[e["uuid"]]
        if e.get("type") == "mesh":  # (Igris: pieces with slanted sides)
            nm = e["name"]; N = {}
            if nm.startswith("soft_"):  # (0.178: rounded light, as FighterSkin.mesh)
                for f in e["faces"].values():
                    q = [np.array(e["vertices"][i], float) for i in f["vertices"]]; c = np.cross(q[2] - q[0], q[-1] - q[1]) if len(q) > 3 else np.cross(q[2] - q[0], q[2] - q[1])
                    for i in f["vertices"]: N[i] = N.get(i, 0) + c
            for f in e["faces"].values():
                ids = f["vertices"]; ids = ids + ids[-1:] * (4 - len(ids)); p = np.array([e["vertices"][i] for i in ids], float)
                p = np.array([shape(g, q) for q in p]); n = np.cross(p[2] - p[0], p[3] - p[1]); n = n / max(1e-9, np.linalg.norm(n))
                if N: yield p, np.array([N[i] / max(1e-9, np.linalg.norm(N[i])) for i in ids]), [f["uv"][i] for i in ids], int(f["texture"]); continue
                if g in HINGE and g in P:
                    up, low = P[g]; half = nm.startswith(("knee", "pauldron")); y = np.mean([v[1] for v in e["vertices"].values()])
                    down = nm.startswith("low_") or g.startswith("leg") and (y < 6 or nm.startswith("knee"))
                    if down: L = rot([t / 2 for t in low] if nm.startswith("knee") else low); p = (p - HINGE[g][1]) @ L.T + HINGE[g][1]; n = L @ n
                    U = rot([t / 2 for t in up] if nm.startswith("pauldron") else up); p = (p - HINGE[g][0]) @ U.T + HINGE[g][0]; n = U @ n
                yield p, np.array([0, 1, 0]) if nm.startswith("glow") or "ember" in nm and os.environ.get("BGHOT") else n, [f["uv"][i] for i in ids], int(f["texture"])
            continue
        if WHO == "muichiro" and ("leg" in e["name"] or "head" in e["name"]): continue  # (his head is a piece of its own, his legs are all trousers, wraps and sandals)
        if not shown(e["name"], g): continue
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
                    U = rot([t / 2 for t in up] if e["name"].startswith("pauldron") else up); p = (p - HINGE[g][0]) @ U.T + HINGE[g][0]; n = U @ n
                if e["name"].startswith("glow") or "ember_" in e["name"] and os.environ.get("BGHOT"): n = np.array([0, 1, 0])
                u0, w0, u1, w1 = f["uv"]
                if s not in ("up", "down"): w0, w1 = w0 + (w1 - w0) * v0, w0 + (w1 - w0) * v1
                yield p, n, [(u0, w0), (u1, w0), (u1, w1), (u0, w1)], int(f["texture"])


def render(yaw, pitch, pose, zoom=15, cy=17, W=560, H=640):
    V = rot((pitch, 0, 0)) @ rot((0, yaw, 0))
    img = np.zeros((H, W, 3)); img[:] = (45, 25, 45); Z = np.full((H, W), 1e9)
    for p, n, uv, t in quads(pose):
        q = (p - [0, cy, 0]) @ V.T; q[:, 2] += 90; k = zoom * 90 / q[:, 2]
        sx, sy = W / 2 - q[:, 0] * k, H / 2 - q[:, 1] * k
        lit = np.minimum(1, 0.62 + 0.38 * np.maximum(0, np.broadcast_to(n @ np.array([-0.2, 0.85, -0.5]), 4) * 0.7 + 0.45))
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
            U = sum(bb * ww * uv[i][0] for bb, ww, i in zip((b0, b1, b2), w, tri)) * z / (1024 if t == 4 else RES); T = sum(bb * ww * uv[i][1] for bb, ww, i in zip((b0, b1, b2), w, tri)) * z / (1024 if t == 4 else RES)
            tx = TEX[t]; c = tx[np.clip((T * tx.shape[0]).astype(int), 0, tx.shape[0] - 1), np.clip((U * tx.shape[1]).astype(int), 0, tx.shape[1] - 1)]
            ok &= c[..., 3] > 25
            img[y0:y1, x0:x1][ok] = c[ok][:, :3] * sum(bb * lit[i] for bb, i in zip((b0, b1, b2), tri))[ok][:, None]; Z[y0:y1, x0:x1][ok] = z[ok]
    return Image.fromarray(img.astype(np.uint8))


def view(v): return render(float(v[0]), float(v[1]), v[2], *(float(x) for x in v[3:]))


if __name__ == "__main__":
    views = [v.split(",") for v in sys.argv[2:]] or [["0", "-12", "stand"]]
    from concurrent.futures import ProcessPoolExecutor
    with ProcessPoolExecutor(min(6, len(views))) as pool: ims = list(pool.map(view, views))
    o = Image.new("RGB", (560 * min(3, len(ims)), 640 * ((len(ims) + 2) // 3)))
    for i, m in enumerate(ims): o.paste(m, (560 * (i % 3), 640 * (i // 3)))
    o.save(sys.argv[1])
