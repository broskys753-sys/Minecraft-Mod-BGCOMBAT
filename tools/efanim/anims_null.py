"""0.83: Null, the second character (original): for now only his parry, his forward dash and the punch that ends it.
Everything else (stance, M1s) is still the common one.

  - null_block_start / null_block_hold / null_block_impact: the right arm up in the middle before the chest, the forearm
    upright, the right hand pointing up; the left arm hanging loose.
  - null_dash: the forward dash (dashForwardDurationTicks = 14): the back a little bent forward, the right leg a little
    behind, the left arm out in front and a little down, the right arm out to the right; held while he runs.
  - null_dash_punch: at the end of the dash (or on reaching a target) a straight right into the opponent (dashSlashStartup
    4, active 3, recovery 9 = 16 ticks), then back to idle.
"""
from author import Pose, J, Clip
from anims_m1 import RELAXED
from anims_pose import _arm, _legs, REAL_DELAYS
from anims_seiran import s, FAST_DELAYS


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
    keys = [(0.0, _glide(), None), (s(2.5), draw, None), (s(4), hit, "snap"), (s(8), hit, None), (s(16), RELAXED(), "slow")]
    return Clip("null_dash_punch", s(16), keys, delays=FAST_DELAYS)


NULL = [null_block_start, null_block_hold, null_block_impact, null_dash, null_dash_punch]
