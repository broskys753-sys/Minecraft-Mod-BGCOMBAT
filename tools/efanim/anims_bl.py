"""The blade demon (v0.1 of Battlegrounds Blades): the transformation and the M1 slashes with the forearm blades.

bl_transform (30 ticks): hunched over in pain, arms crossed, trembling - tick 11 the arms are flung out and down
  (the blades burst out of the forearms) - tick 17 the head is thrown back (the horns tear out of the forehead) -
  tick 19 the burst - settles into the stance.
bl_retract (12 ticks): the arms pulled in to the chest, the blades sink back in, relaxed again.

M1 (impact on the first active tick of CombatConfig.m1Startup = 4/4/5/8, airKickStartup = 8):
  m1_1 right forearm sweep across the front (right to left), m1_2 the left one (mirror),
  m1_3 both blades down in an X from high up, m1_4 arms crossed then flung wide open with a lunge (finisher),
  air_m1_1..3 the same in the air, m1_4_air_kick both blades chopped down from overhead.
"""
from author import Pose, J, Clip
from anims_m1 import G, RELAXED, DELAYS, SOFT_DELAYS


def s(t):
    return t / 20.0


# =========================================================================== transformation
def _hunch(k=1.0, shake=0.0):
    """Folded over in pain, the forearms crossed against the chest, fists clenched, head down."""
    return G(Root=J(pitch=-18 * k, roll=1.5 * shake, pos=(0, 0, -0.14 * k)), Torso=J(pitch=-10 * k), Chest=J(pitch=-10 * k, roll=-1.5 * shake),
             Head=J(pitch=-22 * k + 3 * shake),
             Shoulder_R=J(pitch=8 * k, yaw=-6), Shoulder_L=J(pitch=8 * k, yaw=6),
             Arm_R=J(pitch=62 * k, yaw=-58 * k, roll=-8), Hand_R=J(flex=118 * k + 10),
             Arm_L=J(pitch=58 * k, yaw=58 * k, roll=8), Hand_L=J(flex=118 * k + 10),
             Thigh_R=J(pitch=30 * k, yaw=10, roll=-10), Leg_R=J(flex=50 * k + 12), Thigh_L=J(pitch=30 * k, yaw=-10, roll=10), Leg_L=J(flex=50 * k + 12))


def _flung(k=1.0):
    """The arms flung out and down to the sides, palms open: the blades have just come out."""
    return G(Root=J(pitch=4 * k, pos=(0, 0, -0.10)), Torso=J(pitch=2), Chest=J(pitch=8 * k), Head=J(pitch=-6),
             Shoulder_R=J(yaw=-12 * k), Shoulder_L=J(yaw=12 * k),
             Arm_R=J(pitch=-4, yaw=14, roll=-62 * k), Hand_R=J(flex=6), Arm_L=J(pitch=-4, yaw=-14, roll=62 * k), Hand_L=J(flex=6),
             Thigh_R=J(pitch=20, yaw=12, roll=-16), Leg_R=J(flex=38), Thigh_L=J(pitch=20, yaw=-12, roll=16), Leg_L=J(flex=38))


def _roar():
    """Head thrown back (the horns), chest out, arms still wide and low."""
    return _flung(1.0).merged(Pose(Root=J(pitch=8, pos=(0, 0, -0.08)), Chest=J(pitch=14), Head=J(pitch=34),
                                   Arm_R=J(pitch=-14, roll=-54), Arm_L=J(pitch=-14, roll=54)))


def STANCE():
    """The blade demon's stance: low, forearms raised in front like guards, the blades pointing forward-down."""
    return G(Root=J(yaw=-10, pos=(0, 0, -0.10)), Torso=J(pitch=-6), Chest=J(pitch=-6, yaw=-4), Head=J(pitch=10, yaw=12),
             Arm_R=J(pitch=46, yaw=-10, roll=-20), Hand_R=J(flex=74),
             Arm_L=J(pitch=58, yaw=14, roll=16), Hand_L=J(flex=66),
             Thigh_R=J(pitch=22, yaw=14, roll=-12), Leg_R=J(flex=40), Thigh_L=J(pitch=30, yaw=-14, roll=12), Leg_L=J(flex=44))


def bl_transform():
    keys = [(0.0, RELAXED(), None), (s(5), _hunch(1.0), "slow")]
    for i, tk in enumerate(range(6, 10)):
        keys.append((s(tk), _hunch(1.0 + 0.05 * (i % 2), 1 if i % 2 else -1), None))
    keys += [(s(10), _hunch(1.1), None),
             (s(11), _flung(1.0), "snap"),
             (s(14), _flung(0.95), None),
             (s(16), _flung(1.0).merged(Pose(Head=J(pitch=-14))), None),
             (s(17), _roar(), "snap"),
             (s(21), _roar(), None),
             (s(26), STANCE(), "slow"),
             (s(30), STANCE(), None)]
    return Clip("bl_transform", s(30), keys, delays=SOFT_DELAYS)


def bl_retract():
    keys = [(0.0, STANCE(), None), (s(4), _hunch(0.6), None), (s(7), _hunch(0.7, 1), None), (s(12), RELAXED(), "slow")]
    return Clip("bl_retract", s(12), keys, delays=SOFT_DELAYS)


# =========================================================================== M1: right forearm sweep
def R_SLASH_LOAD(k=1.0):
    """The right arm drawn out to the right, the forearm folded back: the blade laid along it, pointing back."""
    return STANCE().merged(Pose(Root=J(yaw=-24 * k, pos=(0.01, -0.01, -0.10)), Torso=J(yaw=-8 * k), Chest=J(yaw=-14 * k), Head=J(yaw=36 * k),
                                Shoulder_R=J(yaw=-10 * k), Arm_R=J(pitch=72, yaw=46 * k, roll=-38), Hand_R=J(flex=86),
                                Arm_L=J(pitch=56, yaw=10, roll=14), Hand_L=J(flex=90)))


def R_SLASH(k=1.0):
    """The sweep at its middle: the arm straight, across the front, the hips turned into it."""
    return STANCE().merged(Pose(Root=J(yaw=30 * k, pos=(-0.01, 0.07, -0.10)), Torso=J(yaw=10 * k), Chest=J(yaw=18 * k), Head=J(yaw=-44 * k),
                                Shoulder_R=J(pitch=8, yaw=16), Arm_R=J(pitch=90, yaw=-46 * k, roll=-10), Hand_R=J(flex=12),
                                Arm_L=J(pitch=-14, yaw=4, roll=16), Hand_L=J(flex=50),
                                Thigh_R=J(pitch=8, yaw=-14, roll=-8), Leg_R=J(flex=28), Thigh_L=J(pitch=30, yaw=-26, roll=10), Leg_L=J(flex=40)))


def R_SLASH_END(k=1.0):
    return R_SLASH(k).merged(Pose(Root=J(yaw=38 * k), Arm_R=J(pitch=84, yaw=-82 * k, roll=-14), Hand_R=J(flex=34)))


def m1_1():
    keys = [(0.0, STANCE(), None), (s(2), R_SLASH_LOAD(), "slow"), (s(4), R_SLASH(), "snap"), (s(6), R_SLASH_END(), None),
            (s(9), R_SLASH_END(0.8), None), (s(12), STANCE(), "slow")]
    return Clip("m1_1", s(12), keys, delays=DELAYS)


def m1_2():
    keys = [(t, p.mirrored(), sh) for t, p, sh in m1_1().keys]
    keys[0] = (0.0, STANCE(), None)
    keys[-1] = (s(12), STANCE(), "slow")
    return Clip("m1_2", s(12), keys, delays=DELAYS)


# =========================================================================== M1 3: X from high up
def X_HIGH():
    return STANCE().merged(Pose(Root=J(yaw=0, pitch=6, pos=(0, -0.02, -0.04)), Torso=J(pitch=4), Chest=J(pitch=8, yaw=0), Head=J(pitch=-8, yaw=0),
                                Shoulder_R=J(pitch=-10), Shoulder_L=J(pitch=-10),
                                Arm_R=J(pitch=158, yaw=-6, roll=-30), Hand_R=J(flex=50), Arm_L=J(pitch=158, yaw=6, roll=30), Hand_L=J(flex=50),
                                Thigh_R=J(pitch=12, yaw=12, roll=-12), Leg_R=J(flex=24), Thigh_L=J(pitch=18, yaw=-12, roll=12), Leg_L=J(flex=28)))


def X_LOW(k=1.0):
    return STANCE().merged(Pose(Root=J(yaw=0, pitch=-16 * k, pos=(0, 0.08, -0.16)), Torso=J(pitch=-6), Chest=J(pitch=-8, yaw=0), Head=J(pitch=20, yaw=0),
                                Shoulder_R=J(pitch=12), Shoulder_L=J(pitch=12),
                                Arm_R=J(pitch=58 - 14 * (k - 1), yaw=-40, roll=-6), Hand_R=J(flex=8),
                                Arm_L=J(pitch=58 - 14 * (k - 1), yaw=40, roll=6), Hand_L=J(flex=8),
                                Thigh_R=J(pitch=36, yaw=10, roll=-12), Leg_R=J(flex=56), Thigh_L=J(pitch=14, yaw=-10, roll=12), Leg_L=J(flex=30)))


def m1_3():
    keys = [(0.0, STANCE(), None), (s(3), X_HIGH(), "slow"), (s(5), X_LOW(1.0), "snap"), (s(7), X_LOW(1.3), None),
            (s(10), X_LOW(1.2), None), (s(12), STANCE(), "slow")]
    return Clip("m1_3", s(12), keys, delays=DELAYS)


# =========================================================================== M1 4: crossed, flung wide open (finisher)
def CROSS(k=1.0):
    return STANCE().merged(Pose(Root=J(yaw=0, pitch=-14 * k, pos=(0, -0.02, -0.20 * k)), Torso=J(pitch=-8), Chest=J(pitch=-8, yaw=0), Head=J(pitch=24, yaw=0),
                                Arm_R=J(pitch=74, yaw=-70, roll=-4), Hand_R=J(flex=104), Arm_L=J(pitch=70, yaw=70, roll=4), Hand_L=J(flex=104),
                                Thigh_R=J(pitch=50 * k, yaw=10, roll=-12), Leg_R=J(flex=84 * k), Thigh_L=J(pitch=44 * k, yaw=-10, roll=12), Leg_L=J(flex=76 * k)))


def OPEN(k=1.0):
    return STANCE().merged(Pose(Root=J(yaw=0, pitch=2, pos=(0, 0.16 * k, -0.06)), Torso=J(pitch=2), Chest=J(pitch=8, yaw=0), Head=J(pitch=-2, yaw=0),
                                Shoulder_R=J(yaw=-14), Shoulder_L=J(yaw=14),
                                Arm_R=J(pitch=86, yaw=72 * k, roll=-18), Hand_R=J(flex=4), Arm_L=J(pitch=86, yaw=-72 * k, roll=18), Hand_L=J(flex=4),
                                Thigh_R=J(pitch=4, yaw=-6, roll=-6), Leg_R=J(flex=16), Thigh_L=J(pitch=40, yaw=-10, roll=10), Leg_L=J(flex=46)))


def m1_4():
    keys = [(0.0, STANCE(), None), (s(3), CROSS(0.8), "slow"), (s(7), CROSS(1.05), "slow"), (s(8), OPEN(1.0), "snap"), (s(11), OPEN(1.15), None),
            (s(16), OPEN(0.9), None), (s(24), STANCE(), "slow")]
    return Clip("m1_4", s(24), keys, delays=DELAYS)


# =========================================================================== aerial
AIR_LEGS = Pose(Thigh_R=J(pitch=46, yaw=-6, roll=-6), Leg_R=J(flex=70), Thigh_L=J(pitch=22, yaw=-10, roll=6), Leg_L=J(flex=86))


def _air(clip, name, length):
    keys = [(t, p.merged(AIR_LEGS), sh) for t, p, sh in clip.keys if t <= length + 1e-6]
    return Clip(name, length, keys, delays=DELAYS, grounded=False)


def air_m1_1():
    return _air(m1_1(), "air_m1_1", s(9))


def air_m1_2():
    return _air(m1_2(), "air_m1_2", s(9))


def air_m1_3():
    return _air(m1_3(), "air_m1_3", s(10))


def m1_4_air_kick():
    """Both blades chopped down from overhead, the body folding over them."""
    up = X_HIGH().merged(Pose(Root=J(pitch=16), Arm_R=J(pitch=172, roll=-14), Arm_L=J(pitch=172, roll=14))).merged(AIR_LEGS)
    down = X_LOW(1.3).merged(Pose(Root=J(pitch=-34, pos=(0, 0.06, 0)), Arm_R=J(pitch=40, yaw=-14), Arm_L=J(pitch=40, yaw=14),
                                  Thigh_R=J(pitch=70), Leg_R=J(flex=100), Thigh_L=J(pitch=60), Leg_L=J(flex=100)))
    keys = [(0.0, STANCE().merged(AIR_LEGS), None), (s(4), up, "slow"), (s(7), up.merged(Pose(Root=J(pitch=20))), None), (s(8), down, "snap"),
            (s(12), down, None), (s(21), STANCE(), "slow")]
    return Clip("m1_4_air_kick", s(21), keys, delays=DELAYS, grounded=False)


BLADES = [bl_transform, bl_retract, m1_1, m1_2, m1_3, m1_4, air_m1_1, air_m1_2, air_m1_3, m1_4_air_kick]
