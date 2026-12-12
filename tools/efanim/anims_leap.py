"""Ability 3 - the dark leap (key C, the blade demon). Replaces the impale rush.

leap_crouch : 5 ticks: sunk deep, leaning in, both arms swung down and back - the blades behind him
leap_air    : 24 ticks (the whole jump, LeapSystem.AIR_TICKS): the spring (t0-2), arms swept up; rising arched back
              with both forearms raised over the head, the blades pointing back - charging the blow (t4-16); at the
              top the arms go highest, the knees draw up (t16-22); the legs reach down for the ground (t24)
leap_slam   : 16 ticks: both blades driven down into the ground in front of him (t1), crouched over them on one knee,
              shuddering; pulled out and up into the stance
"""
from author import Pose, J, Clip
from anims_bl import STANCE, s
from anims_m1 import RELAXED, SOFT_DELAYS

CROUCH, AIR, SLAM = 5, 24, 16


def _crouch(k=1.0):
    return RELAXED().merged(Pose(
        Root=J(pitch=-20 * k, pos=(0, 0, -0.34 * k)), Torso=J(pitch=-14 * k), Chest=J(pitch=-12 * k), Head=J(pitch=30 * k),
        Shoulder_R=J(pitch=6, yaw=-4), Arm_R=J(pitch=-46 * k, yaw=-10, roll=-14), Hand_R=J(flex=20),
        Shoulder_L=J(pitch=6, yaw=4), Arm_L=J(pitch=-46 * k, yaw=10, roll=14), Hand_L=J(flex=20),
        Thigh_R=J(pitch=78 * k, yaw=8, roll=-8), Leg_R=J(flex=112 * k), Thigh_L=J(pitch=70 * k, yaw=-8, roll=8), Leg_L=J(flex=106 * k)))


def leap_crouch():
    keys = [(0.0, STANCE(), None), (s(3), _crouch(1.0), "slow"), (s(CROUCH), _crouch(1.05), None)]
    return Clip("leap_crouch", s(CROUCH), keys, delays=SOFT_DELAYS)


def _spring():
    """Fully stretched off the ground, the arms swung up ahead."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-10), Torso=J(pitch=-2), Chest=J(pitch=0), Head=J(pitch=-6),
        Arm_R=J(pitch=120, yaw=-10, roll=-10), Hand_R=J(flex=20), Arm_L=J(pitch=120, yaw=10, roll=10), Hand_L=J(flex=20),
        Thigh_R=J(pitch=-14, roll=-3), Leg_R=J(flex=12), Thigh_L=J(pitch=-6, roll=3), Leg_L=J(flex=20)))


def _charge(k=1.0, tuck=0.0, shake=0.0):
    """Arched back in the air, both forearms raised over the head, the blades pointing back: charging the blow."""
    return RELAXED().merged(Pose(
        Root=J(pitch=8 * k - 10 * tuck), Torso=J(pitch=10 * k + shake), Chest=J(pitch=12 * k - shake), Head=J(pitch=-14 * k + 8 * tuck),
        Shoulder_R=J(pitch=-14, yaw=-6), Arm_R=J(pitch=172 + 6 * k, yaw=-18, roll=-14 + shake * 2), Hand_R=J(flex=70 + 20 * k),
        Shoulder_L=J(pitch=-14, yaw=6), Arm_L=J(pitch=172 + 6 * k, yaw=18, roll=14 - shake * 2), Hand_L=J(flex=70 + 20 * k),
        Thigh_R=J(pitch=10 + 60 * tuck, roll=-4), Leg_R=J(flex=40 + 60 * tuck), Thigh_L=J(pitch=-4 + 50 * tuck, roll=4), Leg_L=J(flex=60 + 40 * tuck)))


def _reach():
    """Coming down: the arms still high, the legs reaching for the ground."""
    return _charge(0.6, 0.2).merged(Pose(Root=J(pitch=-6), Thigh_R=J(pitch=24, roll=-6), Leg_R=J(flex=30), Thigh_L=J(pitch=18, roll=6), Leg_L=J(flex=26)))


def leap_air():
    keys = [(0.0, _crouch(1.05), None), (s(2), _spring(), "snap"), (s(5), _charge(0.8), None), (s(8), _charge(1.0, 0, 2), None),
            (s(11), _charge(1.0, 0.1, -2), None), (s(14), _charge(1.05, 0.2, 2), None), (s(17), _charge(1.1, 0.45, -2), None),
            (s(20), _charge(1.1, 0.5, 2), None), (s(AIR), _reach(), None)]
    return Clip("leap_air", s(AIR), keys, delays=SOFT_DELAYS, grounded=False)


def _slammed(k=1.0, shake=0.0):
    """Crouched over the two blades driven into the ground ahead, down on the left knee."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-34 * k, pos=(0, 0.06 * k, -0.48 * k)), Torso=J(pitch=-18 * k), Chest=J(pitch=-16 * k + shake), Head=J(pitch=40 * k),
        Shoulder_R=J(pitch=12 * k, yaw=-4), Arm_R=J(pitch=34 * k, yaw=-8, roll=-6 + shake), Hand_R=J(flex=8),
        Shoulder_L=J(pitch=12 * k, yaw=4), Arm_L=J(pitch=34 * k, yaw=8, roll=6 - shake), Hand_L=J(flex=8),
        Thigh_R=J(pitch=96 * k, yaw=10, roll=-8), Leg_R=J(flex=100 * k), Thigh_L=J(pitch=14 * k, yaw=-8, roll=6), Leg_L=J(flex=120 * k)))


def leap_slam():
    keys = [(0.0, _charge(1.1, 0.2), None), (s(1), _slammed(1.08), "snap"), (s(3), _slammed(1.0, 3), None), (s(5), _slammed(1.0, -3), None),
            (s(8), _slammed(0.98), None), (s(12), _slammed(0.5), "slow"), (s(SLAM), STANCE(), None)]
    return Clip("leap_slam", s(SLAM), keys, delays=SOFT_DELAYS, grounded=False)


LEAP = [leap_crouch, leap_air, leap_slam]
