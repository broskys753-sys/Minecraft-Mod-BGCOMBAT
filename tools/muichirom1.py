"""Muichiro's M1s without the game: python tools/muichirom1.py <biped.json> out.png clip yaw,pitch,zoom,height tick tick ...   (clip = 1..4 his M1s, 9 the cut of the dash, 10-12 the parry; yaw 180 = from behind, 90 = from his right)
python tools/muichirom1.py <biped.json> --write   -> skins/muichiro_blade.json: fist and point of the katana at every frame of the clip (three a tick), for the trails and the cuts in the ground (client/fx/MuichiroFx)"""
import json, os, sys
import numpy as np
os.environ["BGWHO"] = "muichiro"
H = os.path.dirname(os.path.abspath(__file__)); sys.path[:0] = [H, os.path.join(H, "efanim")]
import akazapreview as sp, rig as R, author as A, anims_muichiro_m1 as m1
from PIL import Image, ImageDraw
rig = R.Rig(sys.argv[1]); C = np.array([[1, 0, 0], [0, 0, -1], [0, 1, 0]], float); GRIP = np.array([4.95, 12.55, 0.])


def rest():
    grp = {u: g["name"] for g in sp.M["outliner"] for u in g["children"]}; out = []
    for e in sp.M["elements"]:
        g, nm = grp[e["uuid"]], e["name"]
        if e.get("type") == "mesh": F = [([e["vertices"][i] for i in (f["vertices"] + f["vertices"][-1:] * (4 - len(f["vertices"])))], [f["uv"][i] for i in (f["vertices"] + f["vertices"][-1:] * (4 - len(f["vertices"])))], int(f["texture"])) for f in e["faces"].values()]
        else:
            if "leg" in nm or "head" in nm: continue
            a, b, o, Q = np.array(e["from"], float), np.array(e["to"], float), np.array(e["origin"]), sp.rot(e["rotation"]); F = []
            if g == "base": g = nm[5:8] + "_" + nm[-1].upper() if nm[5:8] == "arm" else "torso"
            for k, f in e["faces"].items():
                if f.get("texture") is None: continue
                p = (np.array([[(a, b)[int(c[i])][i] for i in range(3)] for c in sp.CORN[k]], float) - o) @ Q.T + o; u0, w0, u1, w1 = f["uv"]; F.append((p, [(u0, w0), (u1, w0), (u1, w1), (u0, w1)], int(f["texture"])))
        y = np.mean([v[1] for f in F for v in f[0]]) if F else 0; s = g[-2:]
        by = {"head": "Head", "root": "Root", "torso": "Chest"}.get(g) or (("Hand" if y < 18 else "Arm") if g.startswith("arm") else "Leg" if y < 6 else "Thigh") + s
        for p, uv, t in F: out.append((by, np.array([sp.shape(g, q) for q in p]), uv, t))
    m = json.load(open(sp.A + "skins/muichiro_katana.bbmodel")); grp = {u: g["name"] for g in m["outliner"] for u in g["children"]}
    list(sp.katana())
    for e in m["elements"]:
        for f in e["faces"].values():
            ids = f["vertices"]; ids = ids + ids[-1:] * (4 - len(ids)); out.append(("sword" if grp[e["uuid"]] == "torso" else "sheath", np.array([e["vertices"][i] for i in ids], float), [f["uv"][i] for i in ids], 4))
    return out


def joints(c, t):
    g = rig.fk(A.local_matrices(rig, c.pose_at(t / 20))); out = {}
    for n in rig.joints: m = g[n] @ rig.bind_inv[n]; out[n] = (C.T @ m[:3, :3] @ C, C.T @ m[:3, 3] * 16)
    return out


def main():
    if sys.argv[2] == "--write":
        out = {}
        for f, n in m1.WAYS:
            c = f(); c.bind_ground(rig); out[c.name] = [c.way(rig, k / 3) for k in range(0, int(3 * n + .5) + 1)]
        json.dump(out, open(sp.A + "skins/muichiro_blade.json", "w"), separators=(",", ":")); print("written"); return
    REST = rest(); HIP = np.array(m1.HIP).reshape(3, 4); c = m1.M1S[int(sys.argv[3]) - 1](); c.bind_ground(rig); v = [float(x) for x in sys.argv[4].split(",")]; ims = []
    if hasattr(c, "miss"): print(c.name, "length %g; hands off the hilt by (blocks): right %.3f left %.3f" % (c.length * 20, *c.miss))
    for t in map(float, sys.argv[5:]):
        D = joints(c, t); go = lambda n, p: p @ D[n][0].T + D[n][1]; off = go("Hand_R", GRIP) - go("Tool_R", GRIP)
        def quads(_):
            for by, p, uv, tx in REST:
                q = go("Tool_R", p + GRIP - [0, 0, m1.GRIP * 16]) + off if by == "sword" else go("Root", p @ HIP[:, :3].T + HIP[:, 3]) if by == "sheath" else go(by, p)
                if by == "sword" and not hasattr(c, "miss"): continue
                n = np.cross(q[2] - q[0], q[3] - q[1]); yield q, n / max(1e-9, np.linalg.norm(n)), uv, tx
        sp.quads = quads; im = sp.render(v[0], v[1], None, v[2], v[3], 400, 330); w = c.way(rig, t) if hasattr(c, "way") else [0] * 6
        ImageDraw.Draw(im).text((6, 4), "t%g  point %.2f right %.2f up %.2f ahead" % (t, *w[3:]), fill=(255, 255, 255)); ims.append(im)
    w = 4; o = Image.new("RGB", (400 * min(w, len(ims)), 330 * ((len(ims) + w - 1) // w)))
    for i, m in enumerate(ims): o.paste(m, (400 * (i % w), 330 * (i // w)))
    o.save(sys.argv[2])


main()
