"""Kryos, the ice character: two cleavers of ice on chains wound round his forearms.

kr_transform (KR_DONE ticks, = CleaverRenderer T_*): the two cleavers are carried crossed on his back; both hands go
  up behind the shoulders onto the grips (T_GRAB), pull them off and up over the shoulders (T_DRAWN) - the frost
  bursts off the blades as they come out - and sweep them down and out into the stance.
kr_sheathe (KR_SHEATHE ticks): the cleavers put back on the back (T_PUTBACK), arms down.
"""
from author import Pose, J, Clip
from anims_m1 import G, RELAXED, SOFT_DELAYS
from anims_bl import STANCE
from anims_malakor import GRAB
from anims_malakor import mix


def s(t):
    return t / 20.0


T_GRAB, T_DRAWN, KR_DONE = 7, 11, 22
T_PUTBACK, KR_SHEATHE = 10, 16


def _drawn():
    """Just pulled off the back: both arms high and out to the sides, the cleavers coming over the shoulders."""
    return G(Root=J(pitch=2, pos=(0, 0, -0.06)), Chest=J(pitch=8), Head=J(pitch=8),
             Shoulder_R=J(pitch=-8, yaw=-8), Arm_R=J(pitch=138, yaw=-52, roll=-18), Hand_R=J(flex=38),
             Shoulder_L=J(pitch=-8, yaw=8), Arm_L=J(pitch=138, yaw=52, roll=18), Hand_L=J(flex=38),
             Thigh_R=J(pitch=14, yaw=10, roll=-8), Leg_R=J(flex=22), Thigh_L=J(pitch=14, yaw=-10, roll=8), Leg_L=J(flex=22))


def _out():
    """The cleavers swept down and out to the sides, a little crouched: the frost bursting off them."""
    return G(Root=J(pitch=-2, pos=(0, 0, -0.12)), Torso=J(pitch=-4), Chest=J(pitch=-2), Head=J(pitch=6),
             Shoulder_R=J(pitch=-4, yaw=-6), Arm_R=J(pitch=58, yaw=-62, roll=-14), Hand_R=J(flex=22),
             Shoulder_L=J(pitch=-4, yaw=6), Arm_L=J(pitch=58, yaw=62, roll=14), Hand_L=J(flex=22),
             Thigh_R=J(pitch=22, yaw=14, roll=-12), Leg_R=J(flex=38), Thigh_L=J(pitch=26, yaw=-14, roll=12), Leg_L=J(flex=40))


def kr_transform():
    """KR_DONE ticks: both hands up behind the shoulders onto the grips (T_GRAB), the two cleavers pulled off the back
    and up over the shoulders (T_DRAWN) - frost bursting off them - swept down and out to the sides, into the stance."""
    keys = []
    a, b = RELAXED(), GRAB()
    for tk in range(0, T_GRAB + 1, 2):
        keys.append((s(tk), mix(a, b, tk / T_GRAB), None))
    keys.append((s(T_GRAB), b, None))
    keys += [(s(T_DRAWN), _drawn(), None),
             (s(T_DRAWN + 4), _out(), None),
             (s(T_DRAWN + 6), _out(), None),
             (s(KR_DONE), STANCE(), "slow")]
    return Clip("kr_transform", s(KR_DONE), keys, delays=SOFT_DELAYS)


def kr_sheathe():
    """KR_SHEATHE ticks: the cleavers put back on the back (hands behind the shoulders at T_PUTBACK), arms down."""
    keys = [(0.0, STANCE(), None), (s(T_PUTBACK), GRAB(), "slow"), (s(T_PUTBACK + 2), mix(GRAB(), RELAXED(), 0.4), None),
            (s(KR_SHEATHE), RELAXED(), None)]
    return Clip("kr_sheathe", s(KR_SHEATHE), keys, delays=SOFT_DELAYS)


KRYOS = [kr_transform, kr_sheathe]
