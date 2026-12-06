"""Ability 3 - Explosive Slam (v0.12): the target must be right in front. The right hand seizes it by the NECK,
slams it down on its back (first explosion), then the player runs fast, bent over, grinding it along the ground
by the neck, stands up lifting it overhead by the neck, spins round fast on itself with it at arm's length and
smashes it into the ground in front (the big explosion).

Player: slam_tackle (seize + slam down), slam_drag (run), slam_lift, slam_spin, slam_slam.
Target: slam_v_tackle, slam_v_drag, slam_v_lift, slam_v_spin, slam_v_slam - each keyed every tick in step with the
player's clip of the same step, authored in the holder's model frame, the target's NECK always on its own origin
(= the holder's right hand: the Java side puts it there).
"""
import math
import numpy as np
from author import Pose, J, Clip, char_rot
from anims_m1 import G, SOFT_DELAYS, DELAYS
from anims_pg import joint_point, _euler, HAND_R, _rig

FPS = 20
TACKLE_T, TACKLE_IMPACT = 0.70, 0.50     # 14 ticks, impact tick 10
DRAG_T = 1.40                             # 28 ticks
LIFT_T = 0.50                             # 10 ticks
SPIN_T, SPIN_DEG = 0.80, 1080.0           # 16 ticks, 3 turns
SLAM_T, SLAM_IMPACT = 1.20, 0.30          # impact tick 6
NECK = ("Head", (0, 0, 0))


# =========================================================================== player
def _seize(lift=0.0):
    """Right arm straight out at neck height, the hand closed round the throat; lift raises it (choke)."""
    return G(Root=J(pitch=3 * lift - 4, pos=(0, 0, -0.04)), Torso=J(pitch=-2), Chest=J(pitch=2 * lift), Head=J(pitch=-4),
             Shoulder_R=J(pitch=14, yaw=10), Arm_R=J(pitch=84 + 5 * lift, yaw=-8, roll=-4), Hand_R=J(flex=70),
             Arm_L=J(pitch=10, roll=24), Hand_L=J(flex=40),
             Thigh_R=J(pitch=24, roll=-6), Leg_R=J(flex=26), Thigh_L=J(pitch=-12, roll=6), Leg_L=J(flex=14))


def _down(press=1.0):
    """Bent over the body slammed on the ground in front, the right hand pressing on its throat at the floor."""
    return G(Root=J(pitch=-40, pos=(0.0, 0.12, -0.30)), Torso=J(pitch=-12), Chest=J(pitch=-10), Head=J(pitch=14),
             Shoulder_R=J(pitch=20, yaw=10), Arm_R=J(pitch=46 + 6 * press, yaw=-6, roll=-6), Hand_R=J(flex=60),
             Arm_L=J(pitch=-30, roll=36), Hand_L=J(flex=30),
             Thigh_R=J(pitch=96, yaw=6, roll=-10), Leg_R=J(flex=112), Thigh_L=J(pitch=8, yaw=-6, roll=10), Leg_L=J(flex=86))


def slam_tackle():
    """0-0.12 the right hand shoots out and closes on the throat; 0.25 it lifts it a little (choking); 0.50 the
    whole body drives it down onto its back in front (first explosion); held down."""
    keys = [(0.00, _seize(-0.5).merged(Pose(Hand_R=J(flex=10))), None), (0.12, _seize(0.0), "snap"), (0.25, _seize(1.0), None),
            (0.34, _seize(1.2).merged(Pose(Root=J(pitch=8), Chest=J(pitch=6))), None),
            (TACKLE_IMPACT, _down(1.0), "snap"), (TACKLE_T, _down(0.4), None)]
    return Clip("slam_tackle", TACKLE_T, keys, delays=DELAYS, fps=FPS)


def _run(s, b=0.0):
    """Sprinting bent over, the right arm locked down in front on the throat of the body sliding along the
    ground, the left arm pumping, long strides (s: -1..1 stride phase)."""
    return G(Root=J(pitch=-36, pos=(0.0, 0.04, -0.16 - 0.03 * abs(s))), Torso=J(pitch=-8), Chest=J(pitch=-6), Head=J(pitch=18),
             Shoulder_R=J(pitch=18, yaw=8), Arm_R=J(pitch=38 + 3 * b, yaw=-6, roll=-8), Hand_R=J(flex=60),
             Arm_L=J(pitch=40 * s, yaw=6, roll=14), Hand_L=J(flex=70),
             Thigh_R=J(pitch=40 + 46 * s, roll=-6), Leg_R=J(flex=30 + 70 * max(0.0, -s) + 20 * max(0.0, s)),
             Thigh_L=J(pitch=40 - 46 * s, roll=6), Leg_L=J(flex=30 + 70 * max(0.0, s) + 20 * max(0.0, -s)))


def slam_drag():
    keys = [(0.00, _down(0.4), None), (0.10, _run(-1), None)]
    n = 0
    t = 0.10
    while t + 0.15 <= DRAG_T + 1e-6:
        t += 0.15
        n += 1
        keys.append((t, _run(1 if n % 2 else -1, n % 2), None))
    return Clip("slam_drag", DRAG_T, keys, delays=SOFT_DELAYS, fps=FPS)


def _overhead(t=0.0):
    """Standing, braced, the right arm straight up holding the body by the neck above the head."""
    return G(Root=J(pitch=4, pos=(0, 0, -0.04)), Torso=J(pitch=3), Chest=J(pitch=4), Head=J(pitch=-20),
             Shoulder_R=J(pitch=-4, yaw=-4), Arm_R=J(pitch=158 + t, yaw=-6, roll=-6), Hand_R=J(flex=60),
             Arm_L=J(pitch=20, roll=40), Hand_L=J(flex=30),
             Thigh_R=J(pitch=16, yaw=8, roll=-14), Leg_R=J(flex=24), Thigh_L=J(pitch=16, yaw=-8, roll=14), Leg_L=J(flex=24))


def slam_lift():
    chest = G(Root=J(pitch=-10, pos=(0, 0, -0.14)), Torso=J(pitch=-4), Head=J(pitch=-6),
              Arm_R=J(pitch=100, yaw=-8, roll=-10), Hand_R=J(flex=60), Arm_L=J(pitch=10, roll=30),
              Thigh_R=J(pitch=40, roll=-12), Leg_R=J(flex=60), Thigh_L=J(pitch=30, roll=12), Leg_L=J(flex=50))
    keys = [(0.00, _run(-1), None), (0.22, chest, None), (0.42, _overhead(), "snap"), (LIFT_T, _overhead(2), None)]
    return Clip("slam_lift", LIFT_T, keys, delays=SOFT_DELAYS, fps=FPS)


def spin_yaw(t):
    """Root yaw of the spin: starts already fast, accelerates; exactly SPIN_DEG at SPIN_T."""
    v0 = 900.0
    a = (SPIN_DEG - v0 * SPIN_T) / SPIN_T ** 2
    return v0 * t + a * t * t


def _spin(t):
    k = min(1.0, t / 0.4)
    step = math.sin(math.radians(spin_yaw(t)))
    return G(Root=J(yaw=spin_yaw(t), pitch=4 + 6 * k, pos=(0, 0, -0.06)), Torso=J(pitch=3), Chest=J(pitch=4),
             Head=J(pitch=0, yaw=0, roll=0),
             Shoulder_R=J(pitch=6, yaw=10), Arm_R=J(pitch=160 - 66 * k, yaw=-8, roll=-6), Hand_R=J(flex=60),
             Arm_L=J(pitch=30 + 10 * k, yaw=10, roll=64), Hand_L=J(flex=24),
             Thigh_R=J(pitch=28 + 14 * step, yaw=6, roll=-12), Leg_R=J(flex=36 + 18 * max(0, step)),
             Thigh_L=J(pitch=28 - 14 * step, yaw=-6, roll=12), Leg_L=J(flex=36 + 18 * max(0, -step)))


def slam_spin():
    keys = [(0.00, _overhead(2), None)]
    for i in range(1, int(round(SPIN_T * FPS)) + 1):
        keys.append((i / FPS, _spin(i / FPS), None))
    return Clip("slam_spin", SPIN_T, keys, delays={}, fps=FPS)


def slam_slam():
    """Out of the spin the arm swings the body up over the head (0.12), then everything comes down: the arm whips
    it into the ground in front, the torso folds, the knees drop (impact 0.30, the big explosion); held in the
    crater, then it straightens up."""
    end_spin = _spin(SPIN_T).merged(Pose(Root=J(yaw=0)))
    wind = _overhead().merged(Pose(Root=J(pitch=14, pos=(0, -0.04, -0.06)), Chest=J(pitch=10), Arm_R=J(pitch=178)))
    down = _down(1.2).merged(Pose(Root=J(pitch=-46, pos=(0.0, 0.16, -0.34)), Arm_R=J(pitch=40)))
    keys = [(0.00, end_spin, None), (0.12, wind, None), (SLAM_IMPACT, down, "snap"), (0.70, _down(0.8), None),
            (1.00, G(Root=J(pitch=-8, pos=(0, 0, -0.10))), None), (SLAM_T, G(), None)]
    return Clip("slam_slam", SLAM_T, keys, delays=DELAYS, fps=FPS)


PLAYER = [slam_tackle, slam_drag, slam_lift, slam_spin, slam_slam]


# =========================================================================== target
def _frames(clip):
    clip.bind_ground(_rig())
    n = int(round(clip.length * FPS))
    return [clip.pose_at(i / FPS) for i in range(n + 1)]


def _norm(v):
    v = np.asarray(v, dtype=float)
    return v / np.linalg.norm(v)


def _orient(up, front_hint):
    """Rotation with the body's head-ward axis = up and its face as close to front_hint as possible."""
    up = _norm(up)
    f = np.asarray(front_hint, dtype=float) - up * float(np.dot(front_hint, up))
    if np.linalg.norm(f) < 1e-3:
        f = np.array([0, 0, 1.0]) - up * up[2]
    f = _norm(f)
    return np.column_stack([np.cross(f, up), f, up])


def _body(R, arms, legs, prev, choke=False, drag=False):
    y, p, r = _euler(R, prev)
    if choke:
        a = dict(Arm_R=J(pitch=140 + arms, yaw=-30, roll=-10), Hand_R=J(flex=60), Arm_L=J(pitch=140 - arms, yaw=30, roll=10), Hand_L=J(flex=60))
    elif drag:
        a = dict(Arm_R=J(pitch=150 + arms, roll=-30), Hand_R=J(flex=30), Arm_L=J(pitch=150 - arms, roll=30), Hand_L=J(flex=30))
    else:
        a = dict(Arm_R=J(pitch=30 + arms, roll=-60 - arms * 0.3), Hand_R=J(flex=30), Arm_L=J(pitch=30 - arms, roll=60 + arms * 0.3), Hand_L=J(flex=30))
    pose = Pose(Root=J(yaw=y, pitch=p, roll=r), Torso=J(pitch=4), Chest=J(pitch=4), Head=J(pitch=-24),
                Thigh_R=J(pitch=legs, roll=-8), Leg_R=J(flex=20 + abs(legs) * 0.8),
                Thigh_L=J(pitch=-legs, roll=8), Leg_L=J(flex=20 + abs(legs) * 0.8), **a)
    n = joint_point(pose, *NECK)
    pose["Root"]["px"], pose["Root"]["py"], pose["Root"]["pz"] = -n[0], -n[1], -n[2]
    return pose, (y, p, r)


BODY = 1.45  # neck to feet (rig units)


def _lying(h):
    """On its back, the neck at height h, the body stretched out forward (feet away from the holder)."""
    s = max(-0.9, min(0.9, h / BODY))
    c = math.sqrt(1 - s * s)
    return np.array([0, -c, s]), np.array([0, s, c])


def _target_clip(name, player_clip, orient):
    """orient(i, t, hand, player_pose) -> (up, front_hint, arms, legs, mode) per tick."""
    frames = _frames(player_clip)
    keys = []
    prev = None
    for i, ap in enumerate(frames):
        t = i / FPS
        hand = joint_point(ap, *HAND_R)
        up, fh, arms, legs, mode = orient(i, t, hand, ap)
        p, prev = _body(_orient(up, fh), arms, legs, prev, choke=(mode == "choke"), drag=(mode == "drag"))
        keys.append((t, p, None))
    return Clip(name, player_clip.length, keys, delays={}, grounded=False, fps=FPS)


def _mix(a, b, k):
    return np.asarray(a, dtype=float) * (1 - k) + np.asarray(b, dtype=float) * k


def _smooth(k):
    k = max(0.0, min(1.0, k))
    return k * k * (3 - 2 * k)


STAND = (np.array([0, 0.0, 1.0]), np.array([0, -1.0, 0]))


def slam_v_tackle():
    def o(i, t, hand, ap):
        kick = 30 * math.sin(t * 22)
        if t <= 0.34:
            up = _mix(STAND[0], [0, 0.25, 1], _smooth(t / 0.34))
            return up, STAND[1], 20 * math.sin(t * 30), kick, "choke"
        lu, lf = _lying(max(0.0, hand[2]))
        k = _smooth((t - 0.34) / (TACKLE_IMPACT - 0.34))
        up = _mix([0, 0.25, 1], lu, k)
        fr = _mix(STAND[1], lf, k)
        return up, fr, 10 * math.sin(t * 14), 12 * math.sin(t * 9), "choke" if k < 0.5 else "drag"
    return _target_clip("slam_v_tackle", slam_tackle(), o)


def slam_v_drag():
    def o(i, t, hand, ap):
        lu, lf = _lying(max(0.0, hand[2]))
        return lu, lf, 20 * math.sin(t * 11), 10 * math.sin(t * 13), "drag"
    return _target_clip("slam_v_drag", slam_drag(), o)


def slam_v_lift():
    def o(i, t, hand, ap):
        lu, lf = _lying(max(0.0, hand[2]))
        k = _smooth(t / 0.42)
        up = _mix(lu, [0, 0.1, 1], k)
        fr = _mix(lf, [0, -1, 0.1], k)
        return up, fr, 24 * math.sin(t * 20), 30 * math.sin(t * 18), "choke" if k > 0.5 else "drag"
    return _target_clip("slam_v_lift", slam_lift(), o)


def _spin_target(ap, w):
    """Flung out at arm's length: feet outward from the spin axis (centrifugal) blended with hanging down."""
    hand = joint_point(ap, *HAND_R)
    root = joint_point(ap, "Root")
    v = hand - root
    radial = np.array([v[0], v[1], 0.0])
    radial = radial / max(1e-6, np.linalg.norm(radial))
    feet = _norm(radial * w + np.array([0, 0, -1.0]) * (1 - w))
    return -feet, np.array([0, 0, 1.0])


def slam_v_spin():
    def o(i, t, hand, ap):
        w = min(0.92, 0.25 + t / 0.45)
        up, fh = _spin_target(ap, w)
        return up, fh, 26 * math.sin(t * 16), 8, "flail"
    return _target_clip("slam_v_spin", slam_spin(), o)


def slam_v_slam():
    spin_end = _frames(slam_spin())[-1]
    u0, _ = _spin_target(spin_end, 0.92)
    # the spin ends with the yaw back to 0 (3 turns): the same orientation in slam_slam's frame
    def o(i, t, hand, ap):
        lu, lf = _lying(0.05)
        if t <= 0.12:
            k = _smooth(t / 0.12)
            up = _mix(u0, [0, 0.35, 1], k)
            return up, [0, 0, 1], 26 * math.sin(t * 16), 8, "flail"
        k = _smooth((t - 0.12) / (SLAM_IMPACT - 0.12))
        up = _mix([0, 0.35, 1], [0, -0.3, 1.0], min(1, k * 2)) if k < 0.5 else _mix([0, -0.3, 1.0], lu, (k - 0.5) * 2)
        return up, _mix([0, -0.2, 1], lf, k), 30, 14, "flail"
    return _target_clip("slam_v_slam", slam_slam(), o)


TARGET = [slam_v_tackle, slam_v_drag, slam_v_lift, slam_v_spin, slam_v_slam]
SLAM = PLAYER + TARGET


# =========================================================================== hand table
def hand_table():
    """Right hand (char space x right, y forward, z up, rig units, ground-bound) at every tick: tackle 0..13,
    drag 0..27, lift 0..9, spin 0..15, slam 0..SLAM_IMPACT (one block per step, in this order)."""
    out = []
    for clip, last in ((slam_tackle(), False), (slam_drag(), False), (slam_lift(), False), (slam_spin(), False), (slam_slam(), True)):
        fr = _frames(clip)
        n = int(round(SLAM_IMPACT * FPS)) + 1 if last else len(fr) - 1
        out += [joint_point(f, *HAND_R) for f in fr[:n]]
    return out


if __name__ == "__main__":
    tab = hand_table()
    vals = []
    for p in tab:
        vals += ["%.3ff" % v for v in p]
    print("    // %d ticks" % len(tab))
    print("    static final float[] HAND = {")
    for i in range(0, len(vals), 12):
        print("            " + ", ".join(vals[i:i + 12]) + ",")
    print("    };")
