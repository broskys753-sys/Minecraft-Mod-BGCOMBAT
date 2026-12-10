"""Ability 4 - garden of blades (key G, the blade demon). Replaces the counter.

forest_plunge : 14 ticks: a short spring up, both arms raised high over the head, the blades up (t4); then down on
                one knee, both forearm blades driven down into the ground in front of him (t8, the hit), held
forest_hold   : loop, 20 ticks: kneeling, both blades in the ground, the head up, breathing; a little shudder
forest_rip    : 12 ticks: ripped out - both arms torn up and out into a wide V over the head as he stands (t3, the
                hit: the blades in the ground shatter), then down to the stance
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s
from anims_m1 import SOFT_DELAYS


def _legs(rt, rf, lt, lf, rroll=-4, lroll=4):
    return Pose(Thigh_R=J(pitch=rt, roll=rroll), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, roll=lroll), Leg_L=J(flex=lf))


def _raised():
    """Sprung up, both arms high over the head, the forearms up: the blades raised to strike down."""
    p = at(BODY(turn=0, lean=-10, crouch=0.0, step=0.0),
           ARMS(Shoulder_R=J(pitch=-10, yaw=-6), Arm_R=J(pitch=165, yaw=-14, roll=-8), Hand_R=J(flex=30),
                Shoulder_L=J(pitch=-10, yaw=6), Arm_L=J(pitch=165, yaw=14, roll=8), Hand_L=J(flex=30)))
    return p.merged(_legs(20, 30, 10, 20)).merged(Pose(Head=J(pitch=18)))


def _kneel(k=0.0):
    """Down on the right knee, bent over, both forearms driven straight down into the ground ahead of him."""
    p = at(BODY(turn=0, lean=46 + 3 * k, crouch=0.55, step=0.1),
           ARMS(Shoulder_R=J(pitch=10, yaw=-4), Arm_R=J(pitch=74 + 2 * k, yaw=-12, roll=-6), Hand_R=J(flex=4),
                Shoulder_L=J(pitch=10, yaw=4), Arm_L=J(pitch=74 + 2 * k, yaw=12, roll=6), Hand_L=J(flex=4)))
    return p.merged(_legs(-14, 100, 78, 92)).merged(Pose(Head=J(pitch=40 - 4 * k, yaw=0)))


def forest_plunge():
    keys = [(0.0, STANCE(), None), (s(4), _raised(), "slow"), (s(8), _kneel(1), "snap"), (s(14), _kneel(0), "slow")]
    return Clip("forest_plunge", s(14), keys, delays=SLASH_DELAYS)


def forest_hold():
    keys = [(0.0, _kneel(0), None), (s(10), _kneel(1), None), (s(20), _kneel(0), None)]
    return Clip("forest_hold", s(20), keys, loop=True, delays=SOFT_DELAYS)


def _ripped():
    """Up, both arms torn up and out into a wide V over the head, the chest open, the head back."""
    p = at(BODY(turn=0, lean=-14, crouch=0.08, step=0.1),
           ARMS(Shoulder_R=J(pitch=-14, yaw=-14), Arm_R=J(pitch=150, yaw=-50, roll=-20), Hand_R=J(flex=8),
                Shoulder_L=J(pitch=-14, yaw=14), Arm_L=J(pitch=150, yaw=50, roll=20), Hand_L=J(flex=8)))
    return p.merged(_legs(10, 20, 20, 24)).merged(Pose(Head=J(pitch=30)))


def forest_rip():
    keys = [(0.0, _kneel(0), None), (s(3), _ripped(), "snap"), (s(6), _ripped(), None), (s(12), STANCE(), "slow")]
    return Clip("forest_rip", s(12), keys, delays=SLASH_DELAYS)


FOREST = [forest_plunge, forest_hold, forest_rip]
