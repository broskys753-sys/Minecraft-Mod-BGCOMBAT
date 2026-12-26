"""Authoring layer for Epic Fight biped animations.

Poses are written in CHARACTER space (X = right, Y = forward, Z = up), degrees:
    pitch (about X): + swings a hanging limb FORWARD/up; for the spine + leans BACK (so lean forward = -pitch)
    yaw   (about Z): + turns toward the character's LEFT (right shoulder comes forward)
    roll  (about Y): + tilts the top of a bone to the RIGHT; a hanging right arm with -roll goes outward
Rotations are hierarchical: a child's angles are relative to its parent (like Blender pose mode).
Hinges: Hand_R/Hand_L "flex" bends the elbow, Leg_R/Leg_L "flex" bends the knee (degrees, + = bent).
Root also takes "pos" = (x, y, z) offset in blocks*~1 model units (z < 0 = crouch).

Curves: every channel is a monotone cubic spline through the keys (no overshoot unless keyed), and each
joint can lag behind the timing of the key poses ("delay", seconds) to get overlapping action:
hips lead, chest follows, shoulder, arm, forearm and fist arrive last.
"""
import time
import json
import math
import numpy as np

CHANNELS = ("pitch", "yaw", "roll", "flex", "px", "py", "pz", "tilt", "lift")
# Root only: tilt = a roll of the whole body about the forward axis applied outside yaw/pitch/roll (degrees, + = to
# his right side down... see local_matrices); lift = height added AFTER grounding (a hover the floor does not undo).
HINGES = {"Hand_R": 1.0, "Hand_L": 1.0, "Leg_R": -1.0, "Leg_L": -1.0}  # sign of local-X rotation for +flex


def rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def char_rot(pitch, yaw, roll):
    d = math.radians
    return rz(d(yaw)) @ rx(d(pitch)) @ ry(d(roll))


def turned(root, by, near=0.0):
    """A Root's channels with 'by' (matrix -> matrix) done to its whole rotation, tilt and all; its yaw within half a turn of 'near'."""
    m = by(ry(math.radians(root.get("tilt", 0.0))) @ char_rot(root.get("pitch", 0.0), root.get("yaw", 0.0), root.get("roll", 0.0)))
    d = math.degrees
    yaw = d(math.atan2(-m[0, 1], m[1, 1]))
    return dict(root, tilt=0.0, pitch=d(math.asin(max(-1.0, min(1.0, m[2, 1])))), yaw=yaw + 360 * round((near - yaw) / 360), roll=d(math.atan2(-m[2, 0], m[2, 2])))


class Pose(dict):
    """joint -> {channel: value}. Missing = 0."""

    def __init__(self, **joints):
        super().__init__()
        for j, ch in joints.items():
            self[j] = dict(ch)

    def merged(self, other):
        p = Pose()
        for j in set(self) | set(other):
            p[j] = dict(self.get(j, {}))
            p[j].update(other.get(j, {}))
        return p

    def plus(self, other):
        """Additive layering: adds other's channel values onto self."""
        p = Pose()
        for j in set(self) | set(other):
            a, b = self.get(j, {}), other.get(j, {})
            p[j] = {c: a.get(c, 0.0) + b.get(c, 0.0) for c in set(a) | set(b)}
        return p

    def mirrored(self):
        """Left/right mirror (X axis): swaps _R/_L joints, negates yaw, roll and px."""
        p = Pose()
        for j, ch in self.items():
            if j.endswith("_R"):
                nj = j[:-2] + "_L"
            elif j.endswith("_L"):
                nj = j[:-2] + "_R"
            else:
                nj = j
            q = dict(ch)
            for c in ("yaw", "roll", "px"):
                if c in q:
                    q[c] = -q[c]
            p[nj] = q
        return p


def J(pitch=0.0, yaw=0.0, roll=0.0, flex=None, pos=None, tilt=None, lift=None):
    d = {"pitch": pitch, "yaw": yaw, "roll": roll}
    if tilt is not None:
        d["tilt"] = tilt
    if lift is not None:
        d["lift"] = lift
    if flex is not None:
        d["flex"] = flex
    if pos is not None:
        d["px"], d["py"], d["pz"] = pos
    return d


# ---------------------------------------------------------------- splines
def _monotone_slopes(xs, ys):
    n = len(xs)
    if n < 2:
        return [0.0] * n
    d = [(ys[i + 1] - ys[i]) / (xs[i + 1] - xs[i]) for i in range(n - 1)]
    m = [0.0] * n
    m[0], m[-1] = d[0] * 0.0, d[-1] * 0.0  # ease in/out at the ends of the clip
    for i in range(1, n - 1):
        if d[i - 1] * d[i] <= 0:
            m[i] = 0.0
        else:
            w1 = 2 * (xs[i + 1] - xs[i]) + (xs[i] - xs[i - 1])
            w2 = (xs[i + 1] - xs[i]) + 2 * (xs[i] - xs[i - 1])
            m[i] = (w1 + w2) / (w1 / d[i - 1] + w2 / d[i])
    return m


# 0.65: the follow-through. After a blow lands (a key reached with "snap") the upper body is carried a little further
# the way it was going and swings back into the pose, the further from the hips the later and the more. It starts and
# ends at zero: the pose on the tick of the hit, and the next poses, are exactly the ones written.
SETTLE_GAIN = {"Torso": 0.05, "Chest": 0.07, "Head": 0.09, "Shoulder_R": 0.08, "Shoulder_L": 0.08,
               "Arm_R": 0.10, "Arm_L": 0.10, "Hand_R": 0.12, "Hand_L": 0.12}
SETTLE_RATE, SETTLE_DECAY, SETTLE_MAX, SETTLE_GAP = 22.0, 9.0, 70.0, 0.099
# only moves whose hands hold nothing but their own weapon: no grabs, no bodies carried, no blades in a wound
SETTLES = ("gojo_m1_1", "gojo_m1_2", "gojo_m1_3", "m1_", "air_m1_", "oa_m1_", "mk_m1_", "mk_oa_m1_", "mk_dash_x", "dash_slash", "sr_", "stun_", "hit_react",
           "block_impact", "guard_break", "bl_transform", "leap_slam", "slash_after", "fl_finish")


def _smooth(u):
    u = min(1.0, max(0.0, u))
    return u * u * (3 - 2 * u)


def settle(xs, ys, shapes, t, length, gain):
    """How far past the written curve a channel swings at time t."""
    k = max((i for i in range(1, len(xs)) if shapes[i] == "snap" and xs[i] <= t), default=0)
    if not k:
        return 0.0
    nxt = min((xs[i] for i in range(k + 1, len(xs)) if shapes[i] == "snap"), default=length)
    if nxt - xs[k] < SETTLE_GAP:
        return 0.0  # a flurry: the next blow is already on its way
    d = max(-SETTLE_MAX, min(SETTLE_MAX, ys[k] - ys[k - 1]))
    u = t - xs[k]
    return d * gain * (1 - math.cos(SETTLE_RATE * u)) * math.exp(-SETTLE_DECAY * u) * _smooth((nxt - t) / 0.08)


def spline(xs, ys, x, slopes, shape):
    if x <= xs[0]:
        return ys[0]
    if x >= xs[-1]:
        return ys[-1]
    k = max(i for i in range(len(xs) - 1) if xs[i] <= x)
    h = xs[k + 1] - xs[k]
    t = (x - xs[k]) / h
    # shape biases the segment: "snap" = fast start (impact), "slow" = slow start (wind-up), None = smooth,
    # "linear" = an even speed from key to key (no easing at all)
    if shape[k + 1] == "linear":
        return ys[k] + (ys[k + 1] - ys[k]) * t
    if shape[k + 1] == "snap":
        t = 1 - (1 - t) ** 2.2
    elif shape[k + 1] == "slow":
        t = t ** 1.8
    t2, t3 = t * t, t * t * t
    h00, h10, h01, h11 = 2 * t3 - 3 * t2 + 1, t3 - 2 * t2 + t, -2 * t3 + 3 * t2, t3 - t2
    return h00 * ys[k] + h10 * h * slopes[k] + h01 * ys[k + 1] + h11 * h * slopes[k + 1]


class Clip:
    def __init__(self, name, length, keys, loop=False, delays=None, fps=None, grounded=True):
        """keys: list of (time_s, Pose, shape) where shape in (None, 'snap', 'slow') shapes the segment
        ARRIVING at that key. delays: joint -> seconds of lag (overlapping action)."""
        # 0.65: the moves at 60 frames a second (a key on any half tick lands close to a frame: the extreme poses of
        # the fast blows are no longer cut off between two frames); the loops at 30
        self.name, self.length, self.loop, self.fps = name, length, loop, fps or (30 if loop else 60)
        self.settles = not loop and name.startswith(SETTLES)
        self.keys = sorted(keys, key=lambda k: k[0])
        self.delays = delays or {}
        self.grounded = grounded
        self._ground = None

    def joints(self):
        js = set()
        for _, p, _ in self.keys:
            js |= set(p)
        return js

    def value(self, joint, ch, t):
        xs = [k[0] for k in self.keys]
        ys = [k[1].get(joint, {}).get(ch, 0.0) for k in self.keys]
        shapes = [k[2] for k in self.keys]
        if self.loop:
            # periodic: pad with wrapped keys for smooth looping
            xs = [xs[-2] - self.length] + xs + [xs[1] + self.length]
            ys = [ys[-2]] + ys + [ys[1]]
            shapes = [None] + shapes + [shapes[1]]
        slopes = _monotone_slopes(xs, ys)
        if self.loop:
            # interior slopes for the wrap keys
            pass
        tt = t - self.delays.get(joint, 0.0)
        if self.loop:
            tt = tt % self.length
        else:
            tt = max(0.0, tt)
        v = spline(xs, ys, tt, slopes, shapes)
        if self.settles and joint in SETTLE_GAIN and ch in ("pitch", "yaw", "roll", "flex"):
            v += settle(xs, ys, shapes, tt, self.length, SETTLE_GAIN[joint])
            if ch == "flex":
                v = max(v, min(0.0, min(ys)))  # an elbow never bends backwards
        return v

    def raw_pose_at(self, t):
        p = Pose()
        for j in self.joints():
            p[j] = {c: self.value(j, c, t) for c in CHANNELS}
        return p

    def bind_ground(self, rig):
        """Grounded clips: lift/lower the root on every frame so the lowest foot rests on the floor."""
        if not self.grounded:
            return
        n = int(round(self.length * 60))
        ts = [self.length * i / n for i in range(n + 1)]
        base = rig.pos[:, 2].min()
        corr = []
        for t in ts:
            raw = self.raw_pose_at(t)
            if "Root" in raw and raw["Root"].get("lift"):
                raw["Root"] = dict(raw["Root"], lift=0.0)   # the hover is not undone by the floor
            v = rig.skin(rig.fk(local_matrices(rig, raw)))
            corr.append(base - v[:, 2].min())
        self._ground = (ts, corr)

    def pose_at(self, t):
        p = self.raw_pose_at(t)
        if self._ground:
            ts, corr = self._ground
            c = float(np.interp(t if not self.loop else t % self.length, ts, corr))
            r = p.setdefault("Root", {k: 0.0 for k in CHANNELS})
            r["pz"] = r.get("pz", 0.0) + c
        return p


# ---------------------------------------------------------------- to Epic Fight matrices
def local_matrices(rig, pose):
    local = {}
    for j in rig.joints:
        rest = rig.rest[j]
        m = rest.copy()
        ch = pose.get(j)
        if ch:
            B = rig.bind[j][:3, :3]
            R = char_rot(ch.get("pitch", 0.0), ch.get("yaw", 0.0), ch.get("roll", 0.0))
            if j == "Root" and ch.get("tilt", 0.0):
                R = ry(math.radians(ch["tilt"])) @ R
            rot = rest[:3, :3] @ (B.T @ R @ B)
            if j in HINGES and ch.get("flex", 0.0):
                rot = rot @ rx(math.radians(HINGES[j] * ch["flex"]))
            m[:3, :3] = rot
            if j == "Root":
                m[:3, 3] = rest[:3, 3] + np.array([ch.get("px", 0.0), ch.get("py", 0.0), ch.get("pz", 0.0) + ch.get("lift", 0.0)])
        local[j] = m
    return local


def export_ef(rig, clip, path):
    n = int(round(clip.length * clip.fps))
    times = [round(i / clip.fps, 4) for i in range(n + 1)]
    frames = [local_matrices(rig, clip.pose_at(t)) for t in times]
    out = {"animation": []}
    for j in rig.joints:
        out["animation"].append({
            "name": j,
            "time": times,
            "transform": [[round(float(x), 6) for x in f[j].reshape(-1)] for f in frames],
        })
    text = json.dumps(out, separators=(",", ":"))
    for left in range(20, -1, -1):
        try:
            with open(path, "w") as f:
                f.write(text)
            break
        except OSError:  # Windows: something else has the file open for a moment
            if not left:
                raise
            time.sleep(0.25)
    return frames, times
