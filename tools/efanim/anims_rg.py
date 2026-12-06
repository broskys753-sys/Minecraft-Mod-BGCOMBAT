"""Ability 3 - Explosive Rampage (v0.13), copied from the reference video. The target must be right in front.

  0-13   crouch, coiled, the right fist drawn back low
  15     gut punch: the target folds in two over the fist
  15-38  held folded, the fist buried in its gut, the left hand on its back
  42, 48 two knees into its gut, both hands pulling its head down
  58-80  a barrage of straight punches, both fists, one every 2 ticks
  85     uppercut: the target flies up (~4 blocks); the player hops after it
  100    it is caught by the wrist as it comes down
  100-118 a giant swing: the player spins fast on itself, the body flung out horizontally at arm's length
  122    swung over the top and smashed into the ground in front (the big explosion); released
  -140   the player straightens up

One player clip (rg_combo) and one target clip (rg_victim, up to the slam), keyed every tick in the player's
model frame. The target entity is put every tick at ORIGIN (player frame, see origin_table) with the player's
model yaw; its clip moves its body from there.
"""
import copy
import math
import numpy as np
from author import Pose, J, Clip
from anims_m1 import G, R_IMPACT, L_IMPACT, R_LOAD, SOFT_DELAYS
from anims_pg import joint_point, _euler, HAND_R, _rig

FPS = 20
T_PUNCH, T_KNEE1, T_KNEE2 = 15, 42, 48
BARRAGE = list(range(58, 81, 2))
T_UPPER, T_CATCH, T_SPIN_END, T_SLAM, T_END = 85, 100, 118, 122, 140
JUMP = (87, 97, 0.85)          # player hop: from, to, height (rig units)
SPIN_YAW = 630.0               # yaw at T_SPIN_END; the slam adds the last 90 (back to facing forward)
REST_ROOT = 0.764
EVENTS = {"punch": T_PUNCH, "knee": [T_KNEE1, T_KNEE2], "barrage": BARRAGE, "upper": T_UPPER, "catch": T_CATCH, "slam": T_SLAM}


def s(t):
    return t / FPS


# =========================================================================== player
def _crouch(k=1.0):
    """Low, coiled to the right, the right fist drawn back by the hip, the left hand forward."""
    return G(Root=J(yaw=-22 * k, pitch=-16 * k, pos=(0.02, -0.02, -0.24 * k)), Torso=J(pitch=-6, yaw=-8 * k), Chest=J(pitch=-6, yaw=-8 * k),
             Head=J(pitch=18 * k, yaw=34 * k),
             Shoulder_R=J(yaw=-10 * k), Arm_R=J(pitch=-30 * k, yaw=-6, roll=-14), Hand_R=J(flex=118),
             Arm_L=J(pitch=56, yaw=16, roll=10), Hand_L=J(flex=80),
             Thigh_R=J(pitch=58 * k, yaw=10, roll=-10), Leg_R=J(flex=86 * k + 10),
             Thigh_L=J(pitch=36 * k, yaw=-10, roll=10), Leg_L=J(flex=60 * k + 10))


def _gut(depth=1.0):
    """The fist driven into the gut (low, straight), the body behind it, the left hand on its back."""
    return G(Root=J(yaw=24, pitch=-20, pos=(0.0, 0.10, -0.14)), Torso=J(pitch=-8, yaw=8), Chest=J(pitch=-8, yaw=10),
             Head=J(pitch=22, yaw=-30),
             Shoulder_R=J(pitch=10, yaw=16), Arm_R=J(pitch=64 + 4 * depth, yaw=-44, roll=-4), Hand_R=J(flex=6),
             Arm_L=J(pitch=112, yaw=24, roll=16), Hand_L=J(flex=46),
             Thigh_R=J(pitch=8, yaw=-14, roll=-6), Leg_R=J(flex=30),
             Thigh_L=J(pitch=44, yaw=-20, roll=8), Leg_L=J(flex=46))


def _clinch():
    """Both hands on the back of its head, pulling it down."""
    return G(Root=J(pitch=-10, pos=(0, 0.04, -0.06)), Torso=J(pitch=-6), Chest=J(pitch=-8), Head=J(pitch=16),
             Shoulder_R=J(pitch=10), Shoulder_L=J(pitch=10),
             Arm_R=J(pitch=104, yaw=-26, roll=-8), Hand_R=J(flex=64), Arm_L=J(pitch=104, yaw=26, roll=8), Hand_L=J(flex=64),
             Thigh_R=J(pitch=10, roll=-6), Leg_R=J(flex=20), Thigh_L=J(pitch=14, roll=6), Leg_L=J(flex=24))


def _knee():
    return _clinch().merged(Pose(Root=J(pitch=-14, pos=(0, 0.06, 0.02)), Arm_R=J(pitch=86), Arm_L=J(pitch=86), Hand_R=J(flex=90), Hand_L=J(flex=90),
                                 Thigh_R=J(pitch=112, roll=-4), Leg_R=J(flex=118), Thigh_L=J(pitch=-6), Leg_L=J(flex=8)))


def _jab(side, hit):
    """Barrage punch into the gut: side 1 = right, -1 = left; hit = at full extension."""
    if hit:
        p = R_IMPACT(0.7).merged(Pose(Root=J(pitch=-10), Arm_R=J(pitch=74, yaw=-50), Head=J(pitch=16)))
    else:
        p = R_LOAD(0.7).merged(Pose(Root=J(pitch=-10), Arm_R=J(pitch=24, yaw=-10), Hand_R=J(flex=120), Arm_L=J(pitch=40, roll=10), Hand_L=J(flex=110)))
    p = p.merged(Pose(Thigh_R=J(pitch=26, roll=-8), Leg_R=J(flex=40), Thigh_L=J(pitch=26, roll=8), Leg_L=J(flex=40),
                      Root=J(pos=(0, 0.04, -0.12))))
    return p if side > 0 else p.mirrored()


def _upper_wind():
    return G(Root=J(yaw=-26, pitch=-18, pos=(0.02, 0.0, -0.28)), Torso=J(pitch=-6, yaw=-8), Chest=J(pitch=-6, yaw=-8), Head=J(pitch=10, yaw=30),
             Arm_R=J(pitch=-6, yaw=-8, roll=-18), Hand_R=J(flex=124), Arm_L=J(pitch=60, yaw=14, roll=10), Hand_L=J(flex=90),
             Thigh_R=J(pitch=66, yaw=10, roll=-10), Leg_R=J(flex=104), Thigh_L=J(pitch=50, yaw=-10, roll=10), Leg_L=J(flex=82))


def _upper():
    return G(Root=J(yaw=26, pitch=8, pos=(0.0, 0.10, 0.06)), Torso=J(pitch=4, yaw=8), Chest=J(pitch=6, yaw=10), Head=J(pitch=-30, yaw=-20),
             Shoulder_R=J(pitch=-6, yaw=12), Arm_R=J(pitch=168, yaw=-26, roll=-4), Hand_R=J(flex=16),
             Arm_L=J(pitch=-34, roll=14), Hand_L=J(flex=70),
             Thigh_R=J(pitch=-14, yaw=-10, roll=-4), Leg_R=J(flex=8), Thigh_L=J(pitch=34, yaw=-12, roll=8), Leg_L=J(flex=40))


def _air(k):
    """In the air after it: knees tucked, the right arm reaching up."""
    return G(Root=J(pitch=-4), Torso=J(pitch=-4), Head=J(pitch=-30),
             Arm_R=J(pitch=150 - 20 * k, yaw=-10, roll=-10), Hand_R=J(flex=20), Arm_L=J(pitch=40, roll=30), Hand_L=J(flex=60),
             Thigh_R=J(pitch=70, roll=-8), Leg_R=J(flex=100), Thigh_L=J(pitch=40, roll=8), Leg_L=J(flex=70))


def _catch():
    return G(Root=J(pitch=6, pos=(0, 0, -0.14)), Torso=J(pitch=2), Head=J(pitch=-24),
             Shoulder_R=J(pitch=4, yaw=-8), Arm_R=J(pitch=146, yaw=-10, roll=-6), Hand_R=J(flex=50),
             Arm_L=J(pitch=30, roll=40), Hand_L=J(flex=40),
             Thigh_R=J(pitch=40, roll=-12), Leg_R=J(flex=64), Thigh_L=J(pitch=40, roll=12), Leg_L=J(flex=64))


def spin_yaw(tick):
    """0 at the catch, SPIN_YAW at T_SPIN_END: speeds up, then keeps going fast."""
    k = (tick - T_CATCH) / (T_SPIN_END - T_CATCH)
    k = max(0.0, min(1.0, k))
    return SPIN_YAW * (0.55 * k * k + 0.45 * k)


def _swing(tick):
    """Spinning on itself, leaning away (to the left) from the body flung out on the right at arm's length."""
    k = max(0.0, min(1.0, (tick - T_CATCH) / 6))
    st = math.sin(math.radians(spin_yaw(tick)) * 2)
    return G(Root=J(yaw=spin_yaw(tick), pitch=4, roll=-16 * k, pos=(0, 0, -0.10)), Torso=J(pitch=2, roll=-4 * k), Chest=J(pitch=2),
             Head=J(pitch=-6, roll=10 * k),
             Shoulder_R=J(pitch=-6, yaw=-6), Arm_R=J(pitch=124 - 30 * k, yaw=-10, roll=-30 - 52 * k), Hand_R=J(flex=50 - 30 * k),
             Arm_L=J(pitch=30, roll=50), Hand_L=J(flex=40),
             Thigh_R=J(pitch=30 + 14 * st, yaw=6, roll=-14), Leg_R=J(flex=40 + 14 * max(0, st)),
             Thigh_L=J(pitch=30 - 14 * st, yaw=-6, roll=8), Leg_L=J(flex=40 + 14 * max(0, -st)))


def _over():
    """The last quarter turn: the arm comes up over the top."""
    return G(Root=J(yaw=SPIN_YAW + 50, pitch=10, roll=-4, pos=(0, -0.02, -0.04)), Torso=J(pitch=6), Chest=J(pitch=8), Head=J(pitch=-20),
             Shoulder_R=J(pitch=-8), Arm_R=J(pitch=176, yaw=-10, roll=-14), Hand_R=J(flex=30),
             Arm_L=J(pitch=40, roll=40), Hand_L=J(flex=40),
             Thigh_R=J(pitch=20, roll=-10), Leg_R=J(flex=30), Thigh_L=J(pitch=30, roll=10), Leg_L=J(flex=40))


def _smash(k=1.0):
    """Folded over the body smashed into the ground in front, the right hand still on its wrist at the floor."""
    return G(Root=J(yaw=SPIN_YAW + 90, pitch=-46 * k, pos=(0.0, 0.20 * k, -0.36 * k)), Torso=J(pitch=-12 * k), Chest=J(pitch=-10 * k), Head=J(pitch=18),
             Shoulder_R=J(pitch=18, yaw=8), Arm_R=J(pitch=48, yaw=-6, roll=-8), Hand_R=J(flex=40),
             Arm_L=J(pitch=-20, roll=40), Hand_L=J(flex=30),
             Thigh_R=J(pitch=100 * k, yaw=6, roll=-10), Leg_R=J(flex=118 * k), Thigh_L=J(pitch=10, yaw=-6, roll=12), Leg_L=J(flex=90 * k))


class AirClip(Clip):
    """A grounded clip with a hop added on top of the ground binding."""
    def pose_at(self, t):
        p = super().pose_at(t)
        a, b, h = JUMP
        tick = t * FPS
        if a < tick < b:
            r = p.setdefault("Root", {})
            r["pz"] = r.get("pz", 0.0) + h * math.sin(math.pi * (tick - a) / (b - a))
        return p


def rg_combo():
    k = []
    add = lambda tick, pose, shape=None: k.append((s(tick), pose, shape))
    add(0, G())
    add(6, _crouch(0.8))
    add(13, _crouch(1.0), "slow")
    add(T_PUNCH, _gut(1.0), "snap")
    for i, tk in enumerate(range(19, 39, 4)):
        add(tk, _gut(1.0 if i % 2 else 0.6))
    add(38, _gut(0.8))
    for kt in (T_KNEE1, T_KNEE2):
        add(kt - 3, _clinch())
        add(kt, _knee(), "snap")
        add(kt + 2, _knee())
    add(T_KNEE2 + 5, _clinch())
    add(54, _jab(1, False))
    for i, tk in enumerate(BARRAGE):
        side = 1 if i % 2 == 0 else -1
        add(tk - 1, _jab(side, False))
        add(tk, _jab(side, True), "snap")
    add(T_UPPER - 3, _upper_wind(), "slow")
    add(T_UPPER, _upper(), "snap")
    add(JUMP[0], _upper().merged(Pose(Thigh_R=J(pitch=10), Leg_R=J(flex=30))))
    add(JUMP[0] + 3, _air(0))
    add(JUMP[1] - 2, _air(1))
    add(JUMP[1], _catch())
    add(T_CATCH, _catch().merged(Pose(Arm_R=J(pitch=100, roll=-24))))
    for tk in range(T_CATCH + 1, T_SPIN_END + 1):
        add(tk, _swing(tk))
    add(T_SPIN_END + 2, _over())
    add(T_SLAM, _smash(1.0), "snap")
    add(T_SLAM + 8, _smash(0.9))
    add(132, G(Root=J(yaw=SPIN_YAW + 90, pitch=-10, pos=(0, 0, -0.12))))
    add(T_END, G(Root=J(yaw=SPIN_YAW + 90)))
    return AirClip("rg_combo", s(T_END), k, delays=SOFT_DELAYS, fps=FPS)


# =========================================================================== target
def _norm(v):
    v = np.asarray(v, dtype=float)
    n = np.linalg.norm(v)
    return v / n if n > 1e-9 else v


def _orient(up, front_hint):
    up = _norm(up)
    f = np.asarray(front_hint, dtype=float) - up * float(np.dot(front_hint, up))
    if np.linalg.norm(f) < 1e-3:
        f = np.array([0, 0, 1.0]) - up * up[2]
        if np.linalg.norm(f) < 1e-3:
            f = np.array([0, -1.0, 0])
    f = _norm(f)
    return np.column_stack([np.cross(f, up), f, up])


def _mix(a, b, k):
    return np.asarray(a, dtype=float) * (1 - k) + np.asarray(b, dtype=float) * k


def _sm(k):
    k = max(0.0, min(1.0, k))
    return k * k * (3 - 2 * k)


def _tbody(kind, w=0.0, ph=0.0):
    """The target's limbs (relative to its Root) for each phase."""
    fl = math.sin(ph)
    if kind == "stand":
        return dict(Torso=J(pitch=-2), Chest=J(pitch=-2), Head=J(pitch=4), Arm_R=J(pitch=4, roll=-6), Arm_L=J(pitch=4, roll=6),
                    Hand_R=J(flex=12), Hand_L=J(flex=12), Thigh_R=J(pitch=4, roll=-4), Leg_R=J(flex=8), Thigh_L=J(pitch=4, roll=4), Leg_L=J(flex=8))
    if kind == "fold":  # folded in two over the fist; w = how much (0..1.4)
        return dict(Torso=J(pitch=-34 * w), Chest=J(pitch=-30 * w), Head=J(pitch=34 * w + 6 * fl),
                    Arm_R=J(pitch=60 * w + 8 * fl, roll=-14), Hand_R=J(flex=40), Arm_L=J(pitch=60 * w - 8 * fl, roll=14), Hand_L=J(flex=40),
                    Thigh_R=J(pitch=20 * w, roll=-6), Leg_R=J(flex=26 * w), Thigh_L=J(pitch=16 * w, roll=6), Leg_L=J(flex=20 * w))
    if kind == "fly":   # limp, limbs flailing
        return dict(Torso=J(pitch=6), Chest=J(pitch=6), Head=J(pitch=-20 + 10 * fl),
                    Arm_R=J(pitch=150 + 20 * fl, roll=-30), Hand_R=J(flex=20), Arm_L=J(pitch=130 - 20 * fl, roll=40), Hand_L=J(flex=20),
                    Thigh_R=J(pitch=30 + 20 * fl, roll=-10), Leg_R=J(flex=40), Thigh_L=J(pitch=-10 - 20 * fl, roll=10), Leg_L=J(flex=30))
    # "held": hanging from the right wrist, the right arm straight overhead
    return dict(Torso=J(pitch=4), Chest=J(pitch=4), Head=J(pitch=-14 + 8 * fl),
                Arm_R=J(pitch=176, roll=-6), Hand_R=J(flex=4), Arm_L=J(pitch=120 + 30 * fl, roll=50), Hand_L=J(flex=30),
                Thigh_R=J(pitch=10 + 16 * fl, roll=-14), Leg_R=J(flex=20 + 10 * abs(fl)), Thigh_L=J(pitch=-10 - 16 * fl, roll=14), Leg_L=J(flex=24))


def _tpose(root_at, R, limbs, prev):
    """Target pose with its Root joint at root_at (player frame) and orientation R."""
    y, p, r = _euler(R, prev)
    pose = Pose(Root=J(yaw=y, pitch=p, roll=r), **limbs)
    pose["Root"]["px"], pose["Root"]["py"], pose["Root"]["pz"] = root_at[0], root_at[1], root_at[2] - REST_ROOT
    return pose, (y, p, r)


TGRIP = ("Tool_R", (0, 0, -0.04))
STAND_AT = np.array([0.0, 1.00, REST_ROOT])
FACE = np.array([0, -1.0, 0])


def _player_frames():
    c = rg_combo()
    c.bind_ground(_rig())
    return [c.pose_at(s(i)) for i in range(T_END + 1)]


def _rot_x(deg):
    a = math.radians(deg)
    return np.array([[1, 0, 0], [0, math.cos(a), -math.sin(a)], [0, math.sin(a), math.cos(a)]])


def victim_frames():
    """(pose, root_world) per tick up to the slam, in the player's model frame."""
    pf = _player_frames()
    out = []
    prev = None
    # flight: launched at T_UPPER from the folded pose
    z0, apex_t, apex_z = 0.80, 8.0, 3.9
    v = 2 * (apex_z - z0) / apex_t
    g = v / apex_t
    for i in range(T_SLAM + 1):
        ph = i * 0.9
        hand = joint_point(pf[i], *HAND_R)
        if i < T_PUNCH:
            at, R, limbs = STAND_AT, _orient([0, 0, 1], FACE), _tbody("stand")
        elif i < T_UPPER:
            # folded over the fist: jolts on every blow
            w = 1.0
            jolt = np.zeros(3)
            for e in [T_PUNCH, T_KNEE1, T_KNEE2] + BARRAGE:
                d = i - e
                if 0 <= d < 4:
                    big = 1.0 if e in (T_PUNCH, T_KNEE1, T_KNEE2) else 0.45
                    f = (1 - d / 4) * big
                    jolt += np.array([0, 0.10 * f, (0.12 if e in (T_KNEE1, T_KNEE2) else 0.03) * f])
                    w += 0.25 * f
            if i >= BARRAGE[0]:
                w *= 1.0 - 0.35 * _sm((i - BARRAGE[0]) / (BARRAGE[-1] - BARRAGE[0]))
            if i >= T_UPPER - 3:
                w *= 0.7
            k = _sm((i - T_PUNCH) / 3)
            lean = -24 * w * k
            R = np.array([[-1, 0, 0], [0, -1, 0], [0, 0, 1.0]]) @ _rot_x(lean)  # faces the player, leaning toward it
            at = STAND_AT + np.array([0, 0.18 * k, -0.06 * k]) + jolt
            limbs = _tbody("fold", w * k, ph)
        elif i < T_CATCH - 4:
            d = i - T_UPPER
            z = z0 + v * d - 0.5 * g * d * d
            at = np.array([0.0, 1.0 + 0.012 * d, z])
            R = np.array([[-1, 0, 0], [0, -1, 0], [0, 0, 1.0]]) @ _rot_x(14 + 70 * _sm(d / 12))  # tipping over backwards
            limbs = _tbody("fly", 0, ph)
        else:
            # held by the right wrist on the player's right hand
            root = joint_point(pf[i], "Root")
            if i <= T_SPIN_END:
                radial = np.array([hand[0] - root[0], hand[1] - root[1], 0.0])
                wgt = min(0.95, 0.55 + (i - T_CATCH) / 8)
                up = _norm(-_norm(radial) * wgt + np.array([0, 0, 1.0]) * (1 - wgt))
                tang = np.cross([0, 0, 1.0], _norm(radial))
                R = _orient(up, _mix(tang, [0, 0, 1], 0.6))
                limbs = _tbody("held", 0, ph)
            else:
                sh = joint_point(pf[i], "Arm_R")
                up = _norm(sh - hand)
                kk = _sm((i - T_SPIN_END) / (T_SLAM - T_SPIN_END))
                up = _norm(_mix(up, [0, -1, 0.05], kk * kk))
                R = _orient(up, _mix([0, 0, 1], [0, 0, 1], kk))
                limbs = _tbody("held", 0, ph)
            pose, _ = _tpose(np.zeros(3), R, limbs, prev)
            grip = joint_point(pose, *TGRIP)
            at = hand - grip + np.array([0, 0, REST_ROOT])
            if i == T_SLAM:
                at[2] = max(at[2], 0.16)
            if i < T_CATCH:
                # coming down into the hand: blend the free flight into the hold
                d = i - T_UPPER
                z = z0 + v * d - 0.5 * g * d * d
                free = np.array([0.0, 1.0 + 0.012 * d, z])
                kb = _sm((i - (T_CATCH - 4)) / 5)
                Rf = np.array([[-1, 0, 0], [0, -1, 0], [0, 0, 1.0]]) @ _rot_x(14 + 70 * _sm(d / 12))
                R = _orient(_mix(Rf[:, 2], R[:, 2], kb), _mix(Rf[:, 1], R[:, 1], kb))
                pose, _ = _tpose(np.zeros(3), R, limbs, prev)
                at = _mix(free, hand - joint_point(pose, *TGRIP) + np.array([0, 0, REST_ROOT]), kb)
        pose, prev = _tpose(at, R, limbs, prev)
        out.append((pose, np.array(at)))
    return out


def origin_of(root):
    """The target ENTITY's origin for a Root joint at root: under it, never below the ground."""
    return np.array([root[0], root[1], max(0.0, root[2] - REST_ROOT)])


def rg_victim():
    keys = []
    for i, (pose, root) in enumerate(victim_frames()):
        o = origin_of(root)
        p = copy.deepcopy(pose)
        p["Root"]["px"] -= o[0]
        p["Root"]["py"] -= o[1]
        p["Root"]["pz"] -= o[2]
        keys.append((s(i), p, None))
    return Clip("rg_victim", s(T_SLAM), keys, delays={}, grounded=False, fps=FPS)


RAMPAGE = [rg_combo, rg_victim]


def origin_table():
    return [origin_of(root) for _, root in victim_frames()]


if __name__ == "__main__":
    tab = origin_table()
    vals = []
    for p in tab:
        vals += ["%.3ff" % v for v in p]
    print("    // %d ticks" % len(tab))
    print("    static final float[] ORIGIN = {")
    for i in range(0, len(vals), 12):
        print("            " + ", ".join(vals[i:i + 12]) + ",")
    print("    };")
