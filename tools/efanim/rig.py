"""Epic Fight biped rig: FK, skinning and a small software renderer for previews.

Needs the Epic Fight biped armature+mesh file (assets/epicfight/animmodels/entity/biped.json from the
Epic Fight jar). That file is Epic Fight's asset (All Rights Reserved): it is READ at preview time and never
copied into this project.
"""
import json
import math
import numpy as np
from PIL import Image, ImageDraw


class Rig:
    def __init__(self, path):
        d = json.load(open(path))
        arm = d["armature"]
        self.joints = arm["joints"]
        self.index = {n: i for i, n in enumerate(self.joints)}
        self.parent = {}
        self.rest = {}
        self.children = {}

        def walk(node, parent):
            n = node["name"]
            self.parent[n] = parent
            self.rest[n] = np.array(node["transform"], dtype=float).reshape(4, 4)
            self.children[n] = [c["name"] for c in node["children"]]
            for c in node["children"]:
                walk(c, n)

        walk(arm["hierarchy"][0], None)
        self.order = []

        def order(n):
            self.order.append(n)
            for c in self.children[n]:
                order(c)

        order(self.joints[0])
        self.bind = self.fk(self.rest)
        self.bind_inv = {n: np.linalg.inv(m) for n, m in self.bind.items()}

        v = d["vertices"]
        self.pos = np.array(v["positions"]["array"], dtype=float).reshape(-1, 3)
        vc = v["vcounts"]["array"]
        vi = v["vindices"]["array"]
        w = v["weights"]["array"]
        self.infl = []
        i = 0
        for n in vc:
            lst = []
            for _ in range(n):
                lst.append((self.joints[vi[i]], w[vi[i + 1]]))
                i += 2
            self.infl.append(lst)
        self.parts = {}
        for name, p in v["parts"].items():
            arr = p["array"]
            tris = []
            for t in range(0, len(arr), 9):
                tris.append((arr[t], arr[t + 3], arr[t + 6]))
            self.parts[name] = tris

    def fk(self, local):
        g = {}
        for n in self.order:
            p = self.parent[n]
            g[n] = local[n] if p is None else g[p] @ local[n]
        return g

    def skin(self, glob):
        skinmats = {n: glob[n] @ self.bind_inv[n] for n in self.joints}
        out = np.zeros_like(self.pos)
        hp = np.c_[self.pos, np.ones(len(self.pos))]
        for k, lst in enumerate(self.infl):
            acc = np.zeros(4)
            tw = 0
            for j, wt in lst:
                acc += wt * (skinmats[j] @ hp[k])
                tw += wt
            out[k] = acc[:3] / (tw if tw else 1)
        return out


PART_COLOR = {
    "head": (222, 178, 140), "hat": (222, 178, 140),
    "torso": (64, 150, 166), "jacket": (64, 150, 166),
    "rightArm": (222, 178, 140), "leftArm": (222, 178, 140),
    "rightSleeve": (64, 150, 166), "leftSleeve": (64, 150, 166),
    "rightLeg": (60, 60, 140), "leftLeg": (60, 60, 140),
    "rightPants": (60, 60, 140), "leftPants": (60, 60, 140),
}
SKIP = {"hat", "jacket", "rightSleeve", "leftSleeve", "rightPants", "leftPants"}  # outer layers: skip in preview


def render(rig, verts, yaw_deg=30, size=240, scale=95, ground=True, label=None, offset=(0, 0)):
    """Orthographic render, Z-up model; camera rotates around Z by yaw."""
    a = math.radians(yaw_deg)
    # view: x' = x cos - y sin (screen x), depth = x sin + y cos, screen y = z
    img = Image.new("RGB", (size, size), (238, 240, 244))
    dr = ImageDraw.Draw(img)
    cx, cy = size / 2 + offset[0], size - 18 + offset[1]
    if ground:
        dr.line([(10, cy), (size - 10, cy)], fill=(180, 184, 192), width=1)
    light = np.array([0.4, -0.6, 0.7])
    light /= np.linalg.norm(light)
    polys = []
    for name, tris in rig.parts.items():
        if name in SKIP:
            continue
        col = np.array(PART_COLOR.get(name, (150, 150, 150)))
        for (i0, i1, i2) in tris:
            p0, p1, p2 = verts[i0], verts[i1], verts[i2]
            n = np.cross(p1 - p0, p2 - p0)
            ln = np.linalg.norm(n)
            if ln < 1e-9:
                continue
            n /= ln
            shade = 0.45 + 0.55 * max(0.0, float(n @ light))
            pts = []
            depth = 0
            for p in (p0, p1, p2):
                sx = p[0] * math.cos(a) - p[1] * math.sin(a)
                dz = p[0] * math.sin(a) + p[1] * math.cos(a)
                pts.append((cx + sx * scale, cy - p[2] * scale))
                depth += dz
            polys.append((depth / 3, pts, tuple(int(c * shade) for c in col)))
    polys.sort(key=lambda t: -t[0])
    for _, pts, c in polys:
        dr.polygon(pts, fill=c)
    if label:
        dr.text((6, 4), label, fill=(40, 40, 40))
    return img


def load_ef_anim(path):
    d = json.load(open(path))
    out = {}
    for j in d["animation"]:
        out[j["name"]] = (np.array(j["time"], dtype=float), [np.array(m, dtype=float).reshape(4, 4) for m in j["transform"]])
    return out


def _quat_from_mat(m):
    r = m[:3, :3]
    t = np.trace(r)
    if t > 0:
        s = math.sqrt(t + 1.0) * 2
        return np.array([0.25 * s, (r[2, 1] - r[1, 2]) / s, (r[0, 2] - r[2, 0]) / s, (r[1, 0] - r[0, 1]) / s])
    i = int(np.argmax([r[0, 0], r[1, 1], r[2, 2]]))
    if i == 0:
        s = math.sqrt(1.0 + r[0, 0] - r[1, 1] - r[2, 2]) * 2
        return np.array([(r[2, 1] - r[1, 2]) / s, 0.25 * s, (r[0, 1] + r[1, 0]) / s, (r[0, 2] + r[2, 0]) / s])
    if i == 1:
        s = math.sqrt(1.0 + r[1, 1] - r[0, 0] - r[2, 2]) * 2
        return np.array([(r[0, 2] - r[2, 0]) / s, (r[0, 1] + r[1, 0]) / s, 0.25 * s, (r[1, 2] + r[2, 1]) / s])
    s = math.sqrt(1.0 + r[2, 2] - r[0, 0] - r[1, 1]) * 2
    return np.array([(r[1, 0] - r[0, 1]) / s, (r[0, 2] + r[2, 0]) / s, (r[1, 2] + r[2, 1]) / s, 0.25 * s])


def _mat_from_quat(q):
    w, x, y, z = q / np.linalg.norm(q)
    return np.array([[1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)],
                     [2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)],
                     [2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y)]])


def slerp(q0, q1, f):
    d = float(q0 @ q1)
    if d < 0:
        q1, d = -q1, -d
    if d > 0.9995:
        q = q0 + f * (q1 - q0)
        return q / np.linalg.norm(q)
    th = math.acos(d)
    return (math.sin((1 - f) * th) * q0 + math.sin(f * th) * q1) / math.sin(th)


def sample_anim(rig, anim, t):
    local = dict(rig.rest)
    for n, (times, mats) in anim.items():
        if n not in local:
            continue
        if t <= times[0]:
            local[n] = mats[0]
            continue
        if t >= times[-1]:
            local[n] = mats[-1]
            continue
        k = int(np.searchsorted(times, t)) - 1
        f = (t - times[k]) / (times[k + 1] - times[k])
        a, b = mats[k], mats[k + 1]
        q = slerp(_quat_from_mat(a), _quat_from_mat(b), f)
        m = np.eye(4)
        m[:3, :3] = _mat_from_quat(q)
        m[:3, 3] = a[:3, 3] + (b[:3, 3] - a[:3, 3]) * f
        local[n] = m
    return local
