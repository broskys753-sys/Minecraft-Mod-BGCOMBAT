"""Igris, armour and sword, in the poses of his own clips, without the game: python tools/igrispose.py <biped.json> out.png clip,phase,yaw,pitch[,zoom,height] ...   (yaw 0 = from the front, 180 = from behind, 90 = from his right)"""
import json, os, sys
import numpy as np
os.environ["BGWHO"] = "igris"
H = os.path.dirname(os.path.abspath(__file__)); sys.path[:0] = [H, os.path.join(H, "efanim")]
import seiranpreview as sp, rig as R, author as A, anims_igris
from PIL import Image

rig = R.Rig(sys.argv[1]); B = os.path.join(H, "../src/main/resources/assets/bgblades/")
SW = json.load(open(B + "skins/igris_sword.bbmodel")); sp.TEX.append(np.array(Image.open(B + "textures/entity/igris_sword_parts.png").convert("RGBA")).astype(float))
GRIP = np.array([4.95, 12.55, 0.])
C = np.array([[1, 0, 0], [0, 0, -1], [0, 1, 0]], float)  # model -> the space of the clips


def rest():
    """Every side of him at rest, with what it follows."""
    grp = {u: g["name"] for g in sp.M["outliner"] for u in g["children"]}; out = []
    for e in sp.M["elements"]:
        g, nm = grp[e["uuid"]], e["name"]
        if e.get("type") != "mesh": continue
        s = g[-2:]; y = np.mean([v[1] for v in e["vertices"].values()])
        by = {"head": "Head", "root": "Root", "torso": "trunk"}.get(g) or (("shoulder" if nm.startswith("pauldron") else "Hand" if nm.startswith("low_") else "Arm") + s if g.startswith("arm") else ("knee" if nm.startswith("knee") else "Leg" if y < 6 else "Thigh") + s)
        for f in e["faces"].values():
            ids = f["vertices"]; ids = ids + ids[-1:] * (4 - len(ids))
            out.append((by, np.array([sp.shape(g, e["vertices"][i]) for i in ids]), [f["uv"][i] for i in ids], int(f["texture"])))
    for e in SW["elements"]:
        for f in e["faces"].values():
            ids = f["vertices"]; ids = ids + ids[-1:] * (4 - len(ids)); out.append(("sword", np.array([e["vertices"][i] for i in ids], float), [f["uv"][i] for i in ids], 2))
    return out


REST = rest(); CLIPS = {}


def joints(name, phase):
    if name not in CLIPS: CLIPS[name] = next(f for f in anims_igris.IGRIS if f.__name__ == "igris_" + name)(); CLIPS[name].bind_ground(rig)
    c = CLIPS[name]; g = rig.fk(A.local_matrices(rig, c.pose_at(phase * c.length)))
    out = {}
    for n in rig.joints:
        m = g[n] @ rig.bind_inv[n]; out[n] = (C.T @ m[:3, :3] @ C, C.T @ m[:3, 3] * 16)
    return out


def quads(D):
    go = lambda n, p: p @ D[n][0].T + D[n][1]
    off = go("Hand_R", GRIP) - go("Tool_R", GRIP)
    for by, p, uv, t in REST:
        if by == "sword": q = go("Tool_R", p) + off
        elif by == "trunk":
            k = np.interp(p[:, 1], [12, 14, 16, 20, 22, 24], [0, .25, .25, .74, .77, 1])[:, None]; q = go("Torso", p) * (1 - k) + go("Chest", p) * k
        elif by[:-2] in ("knee", "shoulder"):
            a, b = (("Thigh", "Leg") if by[:-2] == "knee" else ("Chest", "Arm")); a += by[-2:] if a == "Thigh" else ""; b += by[-2:]; q = (go(a, p) + go(b, p)) / 2
        else: q = go(by, p)
        n = np.cross(q[2] - q[0], q[3] - q[1]); n = n / max(1e-9, np.linalg.norm(n)); yield q, n, uv, t


def tip(name, phase):
    """The point and the lowest point of the sword, the fist (model space, pixels)."""
    D = joints(name, phase); go = lambda n, q: np.array(q, float) @ D[n][0].T + D[n][1]; off = go("Hand_R", GRIP) - go("Tool_R", GRIP)
    # the handle against the trunk, in its own space: how far outside of it (pixels; the trunk is 4 wide on each side and 3 deep)
    near = 99
    for z in np.linspace(3, 12, 10):
        q = go("Tool_R", GRIP + [0, 0, z]) + off
        for n, a, b in (("Root", 9, 13), ("Torso", 12, 18), ("Chest", 18, 24)):
            l = (q - D[n][1]) @ D[n][0]
            if a <= l[1] <= b: near = min(near, max(abs(l[0]) - 3.8, abs(l[2]) - 2.9))
    P = np.concatenate([q for (q, n, uv, t) in quads(D) if t == 2]); return P[np.argmax(np.linalg.norm(P - (GRIP @ D["Hand_R"][0].T + D["Hand_R"][1]), axis=1))], P[:, 1].min(), near


if __name__ == "__main__":
    ims = []
    for a in sys.argv[3:]:
        n, k, yaw, pitch, *z = a.split(","); D = joints(n, float(k)); sp.quads = lambda pose: quads(D)
        ims.append(sp.render(float(yaw), float(pitch), None, float(z[0]) if z else 10, float(z[1]) if len(z) > 1 else 15, 520, 440))
    w = 3; o = Image.new("RGB", (520 * min(w, len(ims)), 440 * ((len(ims) + w - 1) // w)))
    for i, m in enumerate(ims): o.paste(m, (520 * (i % w), 440 * (i // w)))
    o.save(sys.argv[2])
    for n in dict.fromkeys(a.split(",")[0] for a in sys.argv[3:]):
        print(n, " ".join("%.1f/%.1f/%.1f" % (p[1], lo, near) for p, lo, near in (tip(n, i / 8) for i in range(8))), "(height of the point / of the lowest part of the sword / between the handle and the trunk)")
