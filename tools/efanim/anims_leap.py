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


# ============================================================================ ability 2 - the black whirl (key X)
SPIN_HIT, SPIN_TICKS = 5, 20


def _spin_arms(k=1.0):
    """Both arms flung straight out to the sides, the blades level with them."""
    return Pose(Shoulder_R=J(pitch=0, yaw=-6), Arm_R=J(pitch=88 * k, yaw=-88 * k, roll=-6), Hand_R=J(flex=4),
                Shoulder_L=J(pitch=0, yaw=6), Arm_L=J(pitch=88 * k, yaw=88 * k, roll=6), Hand_L=J(flex=4))


def _spin_body(yaw, crouch=0.2, lean=10):
    return RELAXED().merged(Pose(
        Root=J(yaw=yaw, pitch=-lean, pos=(0, 0, -crouch)), Torso=J(pitch=-4), Chest=J(pitch=-4), Head=J(pitch=6),
        Thigh_R=J(pitch=36, yaw=10, roll=-14), Leg_R=J(flex=58), Thigh_L=J(pitch=30, yaw=-10, roll=14), Leg_L=J(flex=52)))


def _wind():
    """Wound up: crouched, twisted hard to the left, both arms swung across to the left, the blades back."""
    return _spin_body(46, 0.26, 14).merged(Pose(
        Torso=J(yaw=24, pitch=-8), Chest=J(yaw=20, pitch=-6), Head=J(yaw=-40, pitch=10),
        Shoulder_R=J(pitch=8, yaw=14), Arm_R=J(pitch=80, yaw=64, roll=-10), Hand_R=J(flex=30),
        Shoulder_L=J(pitch=-4, yaw=-4), Arm_L=J(pitch=40, yaw=70, roll=30), Hand_L=J(flex=40)))


def blade_spin():
    """20 ticks: he charges the blow - wound up, twisted to the left (t0-4, 0.2 s); then one full turn to the right
    with both blades flung out (t4-8, the blow and all its darkness at t5); low and wide at the end, held a moment,
    back into the stance."""
    keys = [(0.0, STANCE(), None), (s(2), _wind(), "slow"),
            (s(4), _wind().merged(Pose(Root=J(yaw=54, pitch=-16, pos=(0, 0, -0.3)), Chest=J(yaw=24, pitch=-8))), None)]
    for i, yaw in enumerate([0, -90, -180, -270, -360]):
        p = _spin_body(yaw, 0.22, 8).merged(_spin_arms())
        keys.append((s(4.5 + i * 0.8), p, "snap" if i == 0 else None))
    end = _spin_body(-360, 0.3, 16).merged(_spin_arms(0.95)).merged(Pose(Head=J(pitch=14)))
    keys += [(s(10.5), end, None), (s(13.5), end, None), (s(SPIN_TICKS), STANCE(), "slow")]
    return Clip("blade_spin", s(SPIN_TICKS), keys, delays=SOFT_DELAYS)


LEAP = LEAP + [blade_spin]
