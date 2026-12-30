"""Genos' M1s on his own model, without the game: python tools/genosm1.py <biped.json> out.png clip,yaw,pitch,zoom,height,tick ...   (clip = ge_m1_1 ...; yaw 0 = from the front, 180 = from behind, 90 = from his right; BGHOT=1 = alight)"""
import os, sys
import numpy as np
os.environ["BGWHO"] = "genos"
H = os.path.dirname(os.path.abspath(__file__)); sys.path[:0] = [H, os.path.join(H, "efanim")]
import akazapreview as sp, rig as R, author as A, anims_genos_m1 as G, anims_genos_grab as H2
from PIL import Image, ImageDraw
C = np.array([[1, 0, 0], [0, 0, -1], [0, 1, 0]], float)  # model -> the space of the clips
rig = R.Rig(sys.argv[1]) if len(sys.argv) > 1 else None


def rest():
    grp = {u: g["name"] for g in sp.M["outliner"] for u in g["children"]}; out = []
    for e in sp.M["elements"]:
        g, nm = grp[e["uuid"]], e["name"]
        if g == "base" or not sp.shown(nm, g): continue
        a, b, o, T = np.array(e["from"], float), np.array(e["to"], float), np.array(e["origin"], float), sp.rot(e["rotation"]); y = (a[1] + b[1]) / 2; s = g[-2:]
        by = {"head": "Head", "root": "Root", "torso": "trunk"}.get(g) or ("shoulder" + s if nm.startswith("pauldron") else "knee" + s if nm.startswith("knee") else ("Hand" if y < 18 or nm.startswith("low_") else "Arm") + s if g.startswith("arm") else ("Leg" if y < 6 else "Thigh") + s)
        for k, f in e["faces"].items():
            if f.get("texture") is None: continue
            p = np.array([[(a, b)[int(q[i])][i] for i in range(3)] for q in sp.CORN[k]], float); p = np.array([sp.shape(g, q) for q in (p - o) @ T.T + o])
            u0, w0, u1, w1 = f["uv"]; out.append((by, p, T @ np.array(sp.NOR[k], float), [(u0, w0), (u1, w0), (u1, w1), (u0, w1)], int(f["texture"]), "ember_" in nm and bool(os.environ.get("BGHOT")) or nm.startswith("glow")))
    return out


def quads(D, rest):
    go = lambda n, p: p @ D[n][0].T + D[n][1]
    for by, p, n, uv, t, hot in rest:
        if by == "trunk":
            k = np.interp(p[:, 1], [12, 14, 16, 20, 22, 24], [0, .25, .25, .74, .77, 1])[:, None]; q = go("Torso", p) * (1 - k) + go("Chest", p) * k; m = D["Chest"][0] @ n
        elif by[:-2] in ("knee", "shoulder"):
            a, b = ("Thigh" + by[-2:], "Leg" + by[-2:]) if by[:-2] == "knee" else ("Chest", "Arm" + by[-2:]); q = (go(a, p) + go(b, p)) / 2; m = D[b][0] @ n
        else: q = go(by, p); m = D[by][0] @ n
        yield q, np.array([0, 1, 0]) if hot else m, uv, t


def shot(v):
    name, yaw, pitch, zoom, cy, tick = v; rg = R.Rig(sys.argv[1]); c = (getattr(G, name, None) or getattr(H2, name))(); c.bind_ground(rg); g = rg.fk(A.local_matrices(rg, c.pose_at(tick / 20)))
    D = {n: (C.T @ (g[n] @ rg.bind_inv[n])[:3, :3] @ C, C.T @ (g[n] @ rg.bind_inv[n])[:3, 3] * 16) for n in rg.joints}; re = rest(); sp.quads = lambda pose: quads(D, re)
    im = sp.render(yaw, pitch, None, zoom, cy, 330, 330); ImageDraw.Draw(im).text((6, 4), "%s t%g" % (name, tick), fill=(255, 255, 255)); return im


if __name__ == "__main__":
    from concurrent.futures import ProcessPoolExecutor
    vs = [(a.split(",")[0], *map(float, a.split(",")[1:])) for a in sys.argv[3:]]
    with ProcessPoolExecutor(6) as pool: ims = list(pool.map(shot, vs))
    w = 6; o = Image.new("RGB", (330 * min(w, len(ims)), 330 * ((len(ims) + w - 1) // w)))
    for i, m in enumerate(ims): o.paste(m, (330 * (i % w), 330 * (i // w)))
    o.save(sys.argv[2])
