"""Ability 3 - Impale rush (the blade demon, key C): the crouched stance with the forehead blade pointing forward
(rush_stance, 8 ticks), and the head whipped side to side to throw the impaled body off the blade (rush_shake,
12 ticks; the throw comes at t5). The rush itself is the run animation; the impaled body uses IMPALED.
Conventions (anims_bl): Arm pitch 90 = forward; Head yaw + = to the left.
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s


def _ready(k=1.0):
    """Low and leaning forward, the knees bent, both forearms guarding the chest, the head down and forward."""
    return at(BODY(turn=0, lean=16 * k, crouch=0.2 * k, step=0.12 * k),
              ARMS(Shoulder_R=J(pitch=-6, yaw=-4), Arm_R=J(pitch=58, yaw=-12, roll=-20), Hand_R=J(flex=78),
                   Shoulder_L=J(pitch=-6, yaw=4), Arm_L=J(pitch=58, yaw=12, roll=20), Hand_L=J(flex=78)))


def rush_stance():
    """8 ticks: the body drops into the rush stance, the blade on the forehead forward and down."""
    keys = [(0.0, STANCE(), None), (s(4), _ready(0.7), "slow"), (s(8), _ready(1.0), None)]
    return Clip("rush_stance", s(8), keys, delays=SLASH_DELAYS)


def rush_shake():
    """12 ticks: the head whipped left and right to throw the body off the blade; the throw at t5."""
    base = _ready(1.0)
    def head(yaw, pitch=8):
        return base.merged(Pose(Head=J(pitch=pitch, yaw=yaw), Chest=J(pitch=10, yaw=yaw * 0.25)))
    keys = [(0.0, base, None), (s(2), head(38), "snap"), (s(4), head(-42), "snap"), (s(6), head(30), "snap"),
            (s(8), head(-16), None), (s(10), head(0, 0), None), (s(12), base, None)]
    return Clip("rush_shake", s(12), keys, delays=SLASH_DELAYS)


RUSH = [rush_stance, rush_shake]
