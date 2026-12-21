"""Null, the second character (original).

  - null_block_start / null_block_hold / null_block_impact: the right arm up in the middle before the chest, the forearm
    upright, the right hand pointing up; the left arm hanging loose.
  - null_dash: the forward dash (dashForwardDurationTicks = 14): the back a little bent forward, the right leg a little
    behind, the left arm out in front and a little down, the right arm out to the right; held while he runs.
  - null_dash_punch: at the end of the dash (or on reaching a target) a straight right into the opponent (dashSlashStartup
    4, active 3, recovery 9 = 16 ticks), then back to idle.
  0.84:
  - null_transform (26 ticks): from idle into the wide low stance of the user's picture (8), held half a second (18), back.
  - null_m1_1..4: right hook (3), left hook (3), right uppercut (4), the turning kick of the user's video (7: right knee
    up, down on that foot, the left leg swung round through the target); null_m1_v1..4 whoever they land on.
    Ticks = combat/SeiranM1.java; each opens where the one before leaves him. The poses: null_ik.py -> null_poses.py.
"""
from author import Pose, J, Clip
from anims_m1 import RELAXED
from anims_pose import _arm, _legs, REAL_DELAYS
from anims_seiran import s, FAST_DELAYS
from anims_seiran_combo import reel
from null_poses import POSES


def _pose(*parts, **over):
    d = {}
    for p in parts:
        d.update(p)
    d.update(over)
    return RELAXED().merged(Pose(**d))


def _block(push=0.0):
    """The right forearm upright in the middle before the chest, the hand pointing up; push = the blow taken."""
    return _pose(_arm("R", 80 - 6 * push, yaw=40, roll=0, flex=96 + 6 * push, sh=(6, 10)), _arm("L", -4, yaw=-6, roll=-14, flex=14),
                 _legs(True, 0.25 + 0.15 * push),
                 Root=J(pitch=-2 + 4 * push, pos=(0, -0.01 - 0.05 * push, -0.10 - 0.04 * push)), Torso=J(pitch=-2 + 3 * push), Chest=J(pitch=-2 + 3 * push),
                 Head=J(pitch=4 - 4 * push), Tool_R=J(pitch=0))


def null_block_start():
    keys = [(0.00, RELAXED(), None), (0.12, _block(-0.15), "snap"), (0.20, _block(), None)]
    return Clip("null_block_start", 0.20, keys, delays=REAL_DELAYS)


def null_block_hold():
    a, b = _block(), _block(0.1)
    return Clip("null_block_hold", 1.2, [(0.00, a, None), (0.6, b, None), (1.2, a, None)], loop=True)


def null_block_impact():
    keys = [(0.00, _block(), None), (0.06, _block(1.0), "snap"), (0.18, _block(0.6), None), (0.35, _block(), None)]
    return Clip("null_block_impact", 0.35, keys, delays=REAL_DELAYS)


def _glide(k=0.0):
    """The dash: bent a little forward, the right leg a little behind, the left arm out in front and a little down,
    the right arm out to the right; k = a small sway while he runs."""
    return _pose(_arm("L", 66 + 3 * k, yaw=4, roll=-6, flex=22), _arm("R", 6, yaw=-6, roll=-84 - 3 * k, flex=8),
                 Root=J(pitch=-20 - 2 * k, pos=(0, 0.02, -0.12)), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=22),
                 Thigh_L=J(pitch=34 + 3 * k, yaw=-4, roll=6), Leg_L=J(flex=48),
                 Thigh_R=J(pitch=-26 - 3 * k, yaw=4, roll=-6), Leg_R=J(flex=36))


def null_dash():
    launch = _glide().merged(Pose(Root=J(pitch=-26, pos=(0, -0.02, -0.18)), Leg_L=J(flex=66)))
    keys = [(0.00, RELAXED(), None), (s(1.2), launch, "snap"), (s(3), _glide(), None)]
    t, k = 3, 1
    while t + 3 <= 13:
        t += 3
        keys.append((s(t), _glide(k), None))
        k = -k
    keys += [(s(14), _glide(), None), (s(20), RELAXED(), "slow")]
    return Clip("null_dash", s(20), keys, delays=REAL_DELAYS)


def null_dash_punch():
    """From the dash pose: the right fist drawn back by the hip, a straight right driven forward at 4, held, back to idle."""
    draw = _pose(_arm("R", -20, yaw=0, roll=-30, flex=112), _arm("L", 62, yaw=10, roll=-8, flex=40), _legs(True, 0.45),
                 Root=J(yaw=-14, pitch=-10, pos=(0, 0.0, -0.18)), Torso=J(yaw=-8, pitch=-4), Chest=J(yaw=-12, pitch=-2), Head=J(yaw=14, pitch=8))
    hit = _pose(_arm("R", 88, yaw=8, roll=-2, flex=0, sh=(10, 12)), _arm("L", -8, yaw=0, roll=-28, flex=110),
                Root=J(yaw=26, pitch=-12, pos=(0, 0.22, -0.18)), Torso=J(yaw=12, pitch=-4), Chest=J(yaw=16, pitch=-3), Head=J(yaw=-28, pitch=6),
                Thigh_L=J(pitch=52, yaw=-8, roll=8), Leg_L=J(flex=66), Thigh_R=J(pitch=-28, yaw=8, roll=-6), Leg_R=J(flex=12))
    keys = [(0.0, _glide(), None), (s(2.5), draw, None), (s(4), hit, "snap"), (s(8), hit, None), (s(16), IDLE(), "slow")]
    return Clip("null_dash_punch", s(16), keys, delays=FAST_DELAYS)


# ============================================================================ 0.84: the transformation, the M1s
# (under a tick between the hips and the fists: the blows are fast)
QUICK = {"Root": 0.0, "Torso": 0.006, "Chest": 0.012, "Head": 0.008, "Shoulder_R": 0.014, "Shoulder_L": 0.014,
         "Arm_R": 0.018, "Arm_L": 0.018, "Hand_R": 0.022, "Hand_L": 0.022}
LEN1, LEN2, LEN3, LEN4 = 10, 10, 12, 27


def IDLE(yaw=0.0):
    """The pose his idle (bg_idle) starts from; yaw = turns already made."""
    import anims
    p = anims.bg_idle().keys[0][1]
    return p.merged(Pose(Root=dict(p["Root"], yaw=p["Root"].get("yaw", 0.0) + yaw)))


def _p(name):
    return RELAXED().merged(Pose(**POSES[name]))


def _keys(name, length, keys, delays=QUICK):
    return Clip(name, s(length), [(s(t), _p(p) if isinstance(p, str) else p, e) for t, p, e in keys], delays=delays)


def null_transform():
    return _keys("null_transform", 26, [(0, IDLE(), None), (8, "t_pose", None), (13, "t_sway", None), (18, "t_pose", None), (26, IDLE(), None)], REAL_DELAYS)


def null_m1_1():
    return _keys("null_m1_1", LEN1, [(0, IDLE(), None), (1.4, "h1_load", None), (3, "h1_hit", "snap"), (4.4, "h1_end", None), (7, "h2_load", None), (LEN1, IDLE(), "slow")])


def null_m1_2():
    return _keys("null_m1_2", LEN2, [(0, "h2_load", None), (1.2, "h2_load", None), (3, "h2_hit", "snap"), (4.4, "h2_end", None), (7, "u_load", None), (LEN2, IDLE(), "slow")])


def null_m1_3():
    return _keys("null_m1_3", LEN3, [(0, "u_load", None), (1.8, "u_dip", None), (4, "u_hit", "snap"), (5.6, "u_top", None), (8, "k_go", None), (LEN3, IDLE(), "slow")])


def null_m1_4():
    """The kick, at the speed of the video (tick = (frame - 1.5) / 1.5): struck at 7, held to 10, through, down, up straight."""
    return _keys("null_m1_4", LEN4, [
        (0, "k_go", None), (1.5, "k_face", None), (2.7, "k_knee", None), (3.7, "k_high", None), (4.7, "k_step", None), (5.5, "k_wind", None), (6.2, "k_swing", None),
        (7, "k_hit", "snap"), (10, "k_held", None), (12, "k_thru", None), (14, "k_fall", None), (16, "k_down", None), (18.5, "k_low", None), (23, "k_rise", None), (LEN4, IDLE(-360), None)])


# ---- the targets: from the blow on
def _victim(name, length, keys):
    guard = reel(0, knees=0.35, arms=(52, 14, 100), step=14)
    return Clip(name, s(length), [(s(t), p, e) for t, p, e in keys] + [(s(length), guard, "slow")], delays=QUICK)


def _hooked():
    """The fist on the left of its face: the head thrown to its right, the body after it."""
    return [(0, reel(6, head=4, knees=0.3, arms=(44, 20, 80), step=12), None),
            (0.6, reel(16, turn=-26, side=16, head=8, look=-46, knees=0.4, arms=(22, 44, 50), step=14), "snap"),
            (3, reel(14, turn=-34, side=18, head=4, look=-38, knees=0.45, arms=(16, 52, 40), step=16), None),
            (7, reel(-8, turn=-18, side=8, head=-2, look=-16, knees=0.45, arms=(34, 34, 70), step=14), None)]


def null_m1_v1():
    return _victim("null_m1_v1", 17, _hooked())


def null_m1_v2():
    return _victim("null_m1_v2", 17, [(t, p.mirrored(), e) for t, p, e in _hooked()])


def null_m1_v3():
    """Under the chin: the head snapped back, up on its toes."""
    return _victim("null_m1_v3", 18, [
        (0, reel(-10, head=-6, knees=0.4, arms=(44, 20, 70), step=12), None),
        (0.6, reel(30, head=58, knees=0.05, arms=(4, 40, 40), step=6, lift=0.10), "snap"), (2.4, reel(40, head=62, knees=0.05, arms=(-8, 58, 26), step=8, lift=0.20), None),
        (5, reel(34, head=44, knees=0.25, arms=(0, 60, 30), step=16, lift=0.0), None), (9, reel(18, head=20, knees=0.4, arms=(20, 44, 50), step=16), None)])


def null_m1_v4():
    """Folded over the shin for the instant the kick stays in it, then off backwards through the air, on its back."""
    fold = reel(-70, turn=-14, side=10, head=-12, knees=0.45, arms=(72, 24, 14), step=10)
    held = reel(-78, turn=-16, side=12, head=-16, knees=0.5, arms=(80, 26, 10), step=10, lift=0.04)
    out = reel(-46, turn=-8, side=4, head=-24, knees=0.3, arms=(84, 22, 10), step=4).merged(Pose(Thigh_R=J(pitch=62, roll=-6), Leg_R=J(flex=20), Thigh_L=J(pitch=54, roll=8), Leg_L=J(flex=30)))
    air = out.merged(Pose(Root=dict(out["Root"], pitch=34, lift=0.12)))
    back = reel(10, head=10, knees=0.2, arms=(110, 40, 20), step=4).merged(Pose(Root=J(pitch=72, lift=0.10), Thigh_R=J(pitch=34, roll=-8), Leg_R=J(flex=36), Thigh_L=J(pitch=22, roll=10), Leg_L=J(flex=50)))
    return Clip("null_m1_v4", s(24), [(0, reel(-10, head=0, knees=0.4, arms=(44, 20, 70), step=12), None), (s(0.6), fold, "snap"), (s(3), held, None), (s(4.2), out, "snap"),
                                      (s(6.5), air, None), (s(11), back, None), (s(24), back, None)], delays=QUICK)


M1S = [null_m1_1, null_m1_2, null_m1_3, null_m1_4, null_m1_v1, null_m1_v2, null_m1_v3, null_m1_v4]
NULL = [null_block_start, null_block_hold, null_block_impact, null_dash, null_dash_punch, null_transform] + M1S
