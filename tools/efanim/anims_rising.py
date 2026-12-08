"""Ability 3 - Rising slash (the blade demon): the upward cut that throws the body up (rising_up: impact t5), the
leap after it, tucked (rising_leap), both blades brought down onto it and the landing (rising_slam: impact t3,
the ground at t6).
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s


def rising_up():
    """16 ticks: low, the right blade drawn down and back (t3), cut straight up (t5), the body rising with it."""
    low = at(BODY(turn=-22, lean=26, crouch=0.3, shift=0.04, step=0.1), ARMS(
        Shoulder_R=J(pitch=10, yaw=-6), Arm_R=J(pitch=-46, yaw=-20, roll=-16), Hand_R=J(flex=16),
        Shoulder_L=J(pitch=-4), Arm_L=J(pitch=40, yaw=24, roll=20), Hand_L=J(flex=70)))
    up = at(BODY(turn=14, lean=-10, crouch=0.04, shift=-0.02, step=0.22), ARMS(
        Shoulder_R=J(pitch=-20, yaw=4), Arm_R=J(pitch=170, yaw=6, roll=-10), Hand_R=J(flex=14),
        Shoulder_L=J(pitch=-2), Arm_L=J(pitch=30, yaw=30, roll=24), Hand_L=J(flex=60)))
    foll = at(BODY(turn=18, lean=-12, crouch=0.04, step=0.22), ARMS(Arm_R=J(pitch=182, yaw=10, roll=-8), Hand_R=J(flex=30),
                                                                   Arm_L=J(pitch=30, yaw=30, roll=24), Hand_L=J(flex=60)))
    keys = [(0.0, STANCE(), None), (s(3), low, "slow"), (s(5), up, "snap"), (s(9), foll, None), (s(16), STANCE(), None)]
    return Clip("rising_up", s(16), keys, delays=SLASH_DELAYS)


def _tuck(k=0.0):
    """In the air: knees drawn up, both blades raised over the head, ready to come down."""
    return at(BODY(turn=0, lean=10 + k, crouch=0.0, step=0.0), ARMS(
        Shoulder_R=J(pitch=-18, yaw=6), Arm_R=J(pitch=168 + k, yaw=14, roll=-12), Hand_R=J(flex=50),
        Shoulder_L=J(pitch=-18, yaw=-6), Arm_L=J(pitch=168 + k, yaw=-14, roll=12), Hand_L=J(flex=50))).merged(Pose(
        Head=J(pitch=24), Thigh_R=J(pitch=96, roll=-8), Leg_R=J(flex=118), Thigh_L=J(pitch=84, roll=8), Leg_L=J(flex=124)))


def rising_leap():
    """10 ticks: the spring off the ground, then tucked in the air with the blades up."""
    spring = at(BODY(turn=0, lean=22, crouch=0.32, step=0.0), ARMS(
        Shoulder_R=J(pitch=8), Arm_R=J(pitch=-30, yaw=-14, roll=-14), Hand_R=J(flex=20),
        Shoulder_L=J(pitch=8), Arm_L=J(pitch=-30, yaw=14, roll=14), Hand_L=J(flex=20)))
    keys = [(0.0, spring, None), (s(3), _tuck(0), "snap"), (s(7), _tuck(4), None), (s(10), _tuck(2), None)]
    return Clip("rising_leap", s(10), keys, loop=False, delays=SLASH_DELAYS, grounded=False)


def rising_slam():
    """16 ticks: from over the head both blades driven straight down (impact t3), down with the body onto the
    ground (t6), crouched in the crater, back up."""
    down = at(BODY(turn=0, lean=36, crouch=0.06, step=0.0), ARMS(
        Shoulder_R=J(pitch=8, yaw=-6), Arm_R=J(pitch=34, yaw=-6, roll=-10), Hand_R=J(flex=6),
        Shoulder_L=J(pitch=8, yaw=6), Arm_L=J(pitch=34, yaw=6, roll=10), Hand_L=J(flex=6))).merged(Pose(
        Thigh_R=J(pitch=70, roll=-8), Leg_R=J(flex=96), Thigh_L=J(pitch=60, roll=8), Leg_L=J(flex=100)))
    land = at(BODY(turn=0, lean=38, crouch=0.38, step=0.1), ARMS(
        Shoulder_R=J(pitch=10, yaw=-8), Arm_R=J(pitch=18, yaw=-20, roll=-12), Hand_R=J(flex=10),
        Shoulder_L=J(pitch=10, yaw=8), Arm_L=J(pitch=18, yaw=20, roll=12), Hand_L=J(flex=10)))
    keys = [(0.0, _tuck(2), None), (s(1.5), _tuck(8), "slow"), (s(3), down, "snap"), (s(6), land, "snap"), (s(10), land, None),
            (s(16), STANCE(), None)]
    return Clip("rising_slam", s(16), keys, delays=SLASH_DELAYS, grounded=False)


RISING = [rising_up, rising_leap, rising_slam]
