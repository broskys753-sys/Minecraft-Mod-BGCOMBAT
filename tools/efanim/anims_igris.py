"""0.145: Igris, the red knight: how he stands, walks and runs with a greatsword 1.7 times his height in the right hand (skins/igris_sword.bbmodel).

The sword follows Tool_R, turned about the fist (client/IgrisSword.java). Its way is written in the space of the body (hold): heading = degrees from
straight ahead to HIS RIGHT, dip = below the horizon, roll = about its own length (0 = the big hook down); the turn of the wrist that gives it is worked
out from the pose. No delays: the arm and the sword must arrive together (a degree at the wrist is a finger's breadth at the point)."""
import math
import numpy as np
from author import Pose, J, Clip, char_rot, rx, ry, rz


def _turn(p, j):
    c = p.get(j, {})
    m = char_rot(c.get("pitch", 0), c.get("yaw", 0), c.get("roll", 0))
    if j == "Root" and c.get("tilt"): m = ry(math.radians(c["tilt"])) @ m
    return m @ rx(math.radians(c["flex"])) if c.get("flex") else m


def hold(p, heading, dip, roll=0.0):
    """The pose with the sword pointing that way."""
    m = np.eye(3)
    for j in ("Root", "Torso", "Chest", "Shoulder_R", "Arm_R", "Hand_R"): m = m @ _turn(p, j)
    want = rz(math.radians(-heading)) @ rx(math.radians(-dip)) @ ry(math.radians(roll))
    r = m.T @ want
    d = math.degrees
    return p.merged(Pose(Tool_R=J(pitch=d(math.asin(max(-1, min(1, r[2, 1])))), yaw=d(math.atan2(-r[0, 1], r[1, 1])), roll=d(math.atan2(-r[2, 0], r[2, 2])))))


def _loop(name, length, at, n):
    """A clip from a pose written for every moment of its round (0..1)."""
    keys, last = [], None
    for i in range(n + 1):
        p = at(i / n % 1.0)
        if last:  # (the same turn, written without a jump of 360 degrees)
            for c in ("yaw", "roll"):
                v = p["Tool_R"][c]; p["Tool_R"][c] = v + 360 * round((last["Tool_R"][c] - v) / 360)
        keys.append((length * i / n, p, None)); last = p
    return Clip(name, length, keys, loop=True)


def _table(rows, k):
    """Periodic smooth values: rows = (phase, values...)."""
    n = len(rows); i = max((i for i in range(n) if rows[i][0] <= k), default=n - 1)
    r = lambda j: (rows[j % n][0] + j // n, rows[j % n][1:])
    (x0, a), (x1, b), (x2, c), (x3, d) = (r(i + o) for o in (-1, 0, 1, 2)); t = (k - x1) / (x2 - x1); out = []
    for a, b, c, d in zip(a, b, c, d):
        m1, m2 = (c - a) / (x2 - x0) * (x2 - x1), (d - b) / (x3 - x1) * (x2 - x1)
        out.append((2 * t ** 3 - 3 * t * t + 1) * b + (t ** 3 - 2 * t * t + t) * m1 + (3 * t * t - 2 * t ** 3) * c + (t ** 3 - t * t) * m2)
    return out


S = lambda k, off=0.0: math.sin(2 * math.pi * (k + off))


def igris_idle():
    """Upright, feet apart, the sword held low out to his right, its point a hair above the ground; he breathes slowly and the weight drifts."""
    def at(k):
        b, w = S(2 * k), S(k, .1)
        p = Pose(Root=J(yaw=-12, roll=1.2 * w, pos=(.012 * w, 0, 0)), Torso=J(pitch=-2 - .5 * b, yaw=-2, roll=-.6 * w), Chest=J(pitch=2 + 1.1 * b, yaw=-4),
                 Head=J(pitch=-3 - .5 * b, yaw=16 + 1.5 * S(k, .3)),
                 Shoulder_R=J(roll=-1.0 * b), Shoulder_L=J(roll=1.0 * b),
                 Arm_R=J(pitch=10 + .8 * b, yaw=-12, roll=-30 - .8 * b), Hand_R=J(yaw=-26, flex=18),
                 Arm_L=J(pitch=-8 + 1.0 * b, yaw=8, roll=17 + 1.0 * b), Hand_L=J(flex=30 + 1.5 * b),
                 Thigh_R=J(pitch=9, yaw=-16, roll=-10 - 1.2 * w), Leg_R=J(flex=9), Thigh_L=J(pitch=-7, yaw=16, roll=8 - 1.2 * w), Leg_L=J(flex=7))
        return hold(p, 40 + 1.0 * w, 18.6 + .35 * b, 6)
    return _loop("igris_idle", 5.0, at, 20)


# the legs: phase (0 = the right heel strikes), thigh, knee
WALK = [(0, 27, 6), (.125, 20, 20), (.25, 5, 9), (.375, -9, 6), (.5, -18, 18), (.625, -12, 45), (.75, 10, 66), (.875, 25, 36)]
RUN = [(0, 42, 18), (.125, 26, 40), (.25, -4, 24), (.375, -27, 26), (.5, -31, 46), (.625, -14, 88), (.75, 30, 110), (.875, 56, 66)]


def igris_walk():
    """A slow heavy step, the chest leaning against the weight of the sword that he trails behind on his right, its point skimming the ground."""
    def at(k):
        s, sink = math.cos(2 * math.pi * k), math.cos(4 * math.pi * (k - .125))
        (rt, rf), (lt, lf) = _table(WALK, k), _table(WALK, (k + .5) % 1)
        p = Pose(Root=J(yaw=6 * s - 6, pitch=-3, roll=-2.0 * S(k)), Torso=J(pitch=-5 - .8 * sink, yaw=-3 * s - 2, roll=-3), Chest=J(pitch=-3, yaw=-5 * s - 6, roll=-2),
                 Head=J(pitch=8 + .8 * sink, yaw=3 * s + 13, roll=3),
                 Shoulder_R=J(pitch=-2 * s, roll=-1.5 * sink), Shoulder_L=J(pitch=3 * s),
                 Arm_R=J(pitch=-22 - 4 * s, yaw=-14, roll=-30), Hand_R=J(yaw=-110, flex=10),
                 Arm_L=J(pitch=4 + 24 * s, yaw=6, roll=13), Hand_L=J(flex=34 + 10 * s),
                 Thigh_R=J(pitch=rt, yaw=-5, roll=-2), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, yaw=5, roll=2), Leg_L=J(flex=lf))
        return hold(p, 160 + 2 * s, 17.2 - .8 * sink + 1.5 * S(k), 10)
    return _loop("igris_walk", .88, at, 16)


def igris_run():
    """Low and forward, the sword streaming behind him on his right, almost level: his arm is stretched back and barely swings, the left one drives."""
    def at(k):
        s, sink = math.cos(2 * math.pi * k), math.cos(4 * math.pi * (k - .14))
        (rt, rf), (lt, lf) = _table(RUN, k), _table(RUN, (k + .5) % 1)
        p = Pose(Root=J(yaw=8 * s - 8, pitch=-8, pos=(0, .02, 0), lift=.03 - .03 * sink), Torso=J(pitch=-14 - 1.5 * sink, yaw=-4 * s - 4, roll=-2), Chest=J(pitch=-8, yaw=-7 * s - 10, roll=-2),
                 Head=J(pitch=27 + 1.5 * sink, yaw=3 * s + 20),
                 Shoulder_R=J(pitch=-3 * s, roll=-2 * sink), Shoulder_L=J(pitch=5 * s),
                 Arm_R=J(pitch=-24 - 6 * s, yaw=-14, roll=-34 + 1.5 * sink), Hand_R=J(yaw=-115, flex=8),
                 Arm_L=J(pitch=22 + 44 * s, yaw=8, roll=14), Hand_L=J(flex=84 + 8 * s),
                 Thigh_R=J(pitch=rt + 6, yaw=-3, roll=-1), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt + 6, yaw=3, roll=1), Leg_L=J(flex=lf))
        return hold(p, 163 + 2.5 * s, 7.5 - 2.0 * sink + 1.5 * S(k), 12)
    return _loop("igris_run", .56, at, 16)


IGRIS = [igris_idle, igris_walk, igris_run]
