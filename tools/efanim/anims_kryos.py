"""Kryos, the ice character: two cleavers of ice on chains wound round his forearms.

kr_transform (KR_DONE ticks, = CleaverRenderer T_*): he sinks low with the forearms crossed before his chest while
  the cold gathers (frost creeping in on the ground, snow drawn in) - at T_BURST the arms are flung down and out and a
  ring of ice spikes bursts out of the ground round him - at T_WHIP the loose ends of the chains lash up into his
  fists - from T_FORM the cleavers freeze out of them, from the ring to the point - he raises them, crosses them before
  his face (T_CROSS, the frost shockwave as they meet) and sweeps them down and apart into the stance (T_DONE).
kr_sheathe (KR_SHEATHE ticks): the cleavers swung down and shattered (T_SHATTER), relaxed again.
"""
from author import Pose, J, Clip
from anims_m1 import G, RELAXED, SOFT_DELAYS
from anims_bl import STANCE


def s(t):
    return t / 20.0


T_BURST, T_WHIP, T_FORM, T_FORMED, T_CROSS, KR_DONE = 11, 14, 16, 28, 31, 40
T_SHATTER, KR_SHEATHE = 6, 16


def _gather(k=1.0, shake=0.0):
    """Low, the forearms crossed before the chest, fists shut, head bowed: drawing the cold in."""
    return G(Root=J(pitch=-12 * k, roll=1.0 * shake, pos=(0, 0, -0.2 * k)), Torso=J(pitch=-8 * k), Chest=J(pitch=-6 * k, roll=-1.0 * shake),
             Head=J(pitch=-18 * k + 2 * shake),
             Shoulder_R=J(pitch=6 * k, yaw=-6), Shoulder_L=J(pitch=6 * k, yaw=6),
             Arm_R=J(pitch=68 * k, yaw=-52 * k, roll=-8), Hand_R=J(flex=108 * k + 8),
             Arm_L=J(pitch=64 * k, yaw=52 * k, roll=8), Hand_L=J(flex=108 * k + 8),
             Thigh_R=J(pitch=38 * k, yaw=14, roll=-14), Leg_R=J(flex=62 * k + 12), Thigh_L=J(pitch=38 * k, yaw=-14, roll=14), Leg_L=J(flex=62 * k + 12))


def _burst(k=1.0):
    """The arms flung down and out, chest up, head lifted: the ice bursts out of the ground."""
    return G(Root=J(pitch=6 * k, pos=(0, 0, -0.16)), Torso=J(pitch=4), Chest=J(pitch=10 * k), Head=J(pitch=10 * k),
             Shoulder_R=J(yaw=-12 * k), Shoulder_L=J(yaw=12 * k),
             Arm_R=J(pitch=-10, yaw=18, roll=-58 * k), Hand_R=J(flex=10), Arm_L=J(pitch=-10, yaw=-18, roll=58 * k), Hand_L=J(flex=10),
             Thigh_R=J(pitch=24, yaw=16, roll=-18), Leg_R=J(flex=44), Thigh_L=J(pitch=24, yaw=-16, roll=18), Leg_L=J(flex=44))


def _raise(k=1.0):
    """The fists brought up before him, forearms forward: the cleavers freezing out of the chains."""
    return G(Root=J(pitch=-2, pos=(0, 0, -0.12)), Torso=J(pitch=-2), Chest=J(pitch=2), Head=J(pitch=4),
             Arm_R=J(pitch=58 * k, yaw=12, roll=-28), Hand_R=J(flex=52 * k),
             Arm_L=J(pitch=58 * k, yaw=-12, roll=28), Hand_L=J(flex=52 * k),
             Thigh_R=J(pitch=20, yaw=14, roll=-12), Leg_R=J(flex=36), Thigh_L=J(pitch=26, yaw=-14, roll=12), Leg_L=J(flex=40))


def _wide():
    """Both arms swung wide and high, the new cleavers out to the sides."""
    return G(Root=J(pitch=4, pos=(0, 0, -0.1)), Chest=J(pitch=10), Head=J(pitch=8),
             Shoulder_R=J(yaw=-10), Shoulder_L=J(yaw=10),
             Arm_R=J(pitch=40, yaw=30, roll=-78), Hand_R=J(flex=24), Arm_L=J(pitch=40, yaw=-30, roll=78), Hand_L=J(flex=24),
             Thigh_R=J(pitch=22, yaw=14, roll=-14), Leg_R=J(flex=40), Thigh_L=J(pitch=26, yaw=-14, roll=14), Leg_L=J(flex=42))


def _cross():
    """The cleavers crossed before the face, the forearms in an X, crouched."""
    return G(Root=J(pitch=-6, pos=(0, 0, -0.18)), Torso=J(pitch=-4), Chest=J(pitch=-4), Head=J(pitch=-4),
             Arm_R=J(pitch=96, yaw=-40, roll=-10), Hand_R=J(flex=62), Arm_L=J(pitch=96, yaw=40, roll=10), Hand_L=J(flex=62),
             Thigh_R=J(pitch=34, yaw=14, roll=-14), Leg_R=J(flex=56), Thigh_L=J(pitch=34, yaw=-14, roll=14), Leg_L=J(flex=56))


def kr_transform():
    keys = [(0.0, RELAXED(), None), (s(4), _gather(1.0), "slow")]
    for i, tk in enumerate(range(5, T_BURST - 1)):
        keys.append((s(tk), _gather(1.0 + 0.04 * (i % 2), 1 if i % 2 else -1), None))
    keys += [(s(T_BURST - 1), _gather(1.12), None),
             (s(T_BURST), _burst(1.0), "snap"),
             (s(T_WHIP), _burst(0.92), None),
             (s(T_FORM + 2), _raise(1.0), "slow"),
             (s(T_FORM + 8), _raise(1.06), None),
             (s(T_FORMED), _wide(), None),
             (s(T_CROSS), _cross(), "snap"),
             (s(T_CROSS + 3), _cross(), None),
             (s(T_CROSS + 6), _burst(0.7), None),
             (s(KR_DONE), STANCE(), "slow")]
    return Clip("kr_transform", s(KR_DONE), keys, delays=SOFT_DELAYS)


def kr_sheathe():
    keys = [(0.0, STANCE(), None), (s(3), _raise(1.0), None), (s(T_SHATTER), _burst(0.8), "snap"),
            (s(10), _burst(0.5), None), (s(KR_SHEATHE), RELAXED(), "slow")]
    return Clip("kr_sheathe", s(KR_SHEATHE), keys, delays=SOFT_DELAYS)


KRYOS = [kr_transform, kr_sheathe]
