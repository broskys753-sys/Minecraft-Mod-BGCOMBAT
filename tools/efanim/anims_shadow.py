"""Ability 3 - Shadow (the blade demon): the set before the rush, the rush (loop: low, arms swept back, legs a blur),
waiting behind the target while the black copies strike (loop; the copies are drawn with this pose), the flash-in X.
"""
from author import Pose, J, Clip
from anims_m1 import SOFT_DELAYS
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s


def shadow_ready():
    """6 ticks: dropping low into a sprinter's set, blades swept back."""
    p = at(BODY(turn=0, lean=30, crouch=0.3, step=0.0), ARMS(
        Shoulder_R=J(pitch=10, yaw=-6), Arm_R=J(pitch=-40, yaw=-18, roll=-14), Hand_R=J(flex=20),
        Shoulder_L=J(pitch=10, yaw=6), Arm_L=J(pitch=-40, yaw=18, roll=14), Hand_L=J(flex=20))).merged(Pose(
        Thigh_R=J(pitch=58, roll=-6), Leg_R=J(flex=96), Thigh_L=J(pitch=-14, roll=6), Leg_L=J(flex=60), Head=J(pitch=30)))
    keys = [(0.0, STANCE(), None), (s(4), p, "snap"), (s(6), p, None)]
    return Clip("shadow_ready", s(6), keys, delays=SLASH_DELAYS)


def _rush(rt, rf, lt, lf, z):
    return at(BODY(turn=0, lean=44, crouch=0.2, step=0.1), ARMS(
        Shoulder_R=J(pitch=12, yaw=-8), Arm_R=J(pitch=-52, yaw=-22, roll=-16), Hand_R=J(flex=14),
        Shoulder_L=J(pitch=12, yaw=8), Arm_L=J(pitch=-52, yaw=22, roll=16), Hand_L=J(flex=14))).merged(Pose(
        Head=J(pitch=38), Root=J(pitch=-20, pos=(0, 0.1, z - 0.2)),
        Thigh_R=J(pitch=rt, roll=-2), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, roll=2), Leg_L=J(flex=lf)))


def shadow_rush():
    """A 6-tick running loop, bent nearly flat, the blades trailing behind."""
    keys = [(0.0, _rush(70, 40, -30, 60, 0.0), None), (s(1.5), _rush(20, 100, 10, 30, -0.04), None),
            (s(3), _rush(-30, 60, 70, 40, 0.0), None), (s(4.5), _rush(10, 30, 20, 100, -0.04), None),
            (s(6), _rush(70, 40, -30, 60, 0.0), None)]
    return Clip("shadow_rush", s(6), keys, loop=True, delays=SOFT_DELAYS)


def _wait(k):
    """Low, side-on, blades crossed down in front, ready to flash in."""
    return at(BODY(turn=-10, lean=18 + k, crouch=0.2, step=0.04), ARMS(
        Shoulder_R=J(pitch=-2, yaw=6), Arm_R=J(pitch=40 + k, yaw=30, roll=-20), Hand_R=J(flex=70),
        Shoulder_L=J(pitch=-2, yaw=-6), Arm_L=J(pitch=46 + k, yaw=-30, roll=20), Hand_L=J(flex=66))).merged(Pose(Head=J(pitch=22)))


def shadow_wait():
    """1 s loop: crouched, still, breathing."""
    keys = [(0.0, _wait(0), None), (s(10), _wait(2), None), (s(20), _wait(0), None)]
    return Clip("shadow_wait", s(20), keys, loop=True, delays=SOFT_DELAYS)


def shadow_x():
    """18 ticks: the flash-in (t0-3, crossed, flat out), the X - both blades cut down and out at once (impact t4) -
    held, then up into the stance."""
    crossed = at(BODY(turn=0, lean=34, crouch=0.22, step=0.2), ARMS(
        Shoulder_R=J(pitch=-14, yaw=8), Arm_R=J(pitch=140, yaw=40, roll=-16), Hand_R=J(flex=60),
        Shoulder_L=J(pitch=-14, yaw=-8), Arm_L=J(pitch=140, yaw=-40, roll=16), Hand_L=J(flex=60)))
    cut = at(BODY(turn=0, lean=30, crouch=0.28, step=0.34), ARMS(
        Shoulder_R=J(pitch=6, yaw=-8), Arm_R=J(pitch=30, yaw=-66, roll=-12), Hand_R=J(flex=8),
        Shoulder_L=J(pitch=6, yaw=8), Arm_L=J(pitch=30, yaw=66, roll=12), Hand_L=J(flex=8)))
    foll = at(BODY(turn=0, lean=32, crouch=0.3, step=0.36), ARMS(Arm_R=J(pitch=14, yaw=-80, roll=-10), Hand_R=J(flex=14),
                                                               Arm_L=J(pitch=14, yaw=80, roll=10), Hand_L=J(flex=14)))
    keys = [(0.0, _wait(0), None), (s(2), crossed, "snap"), (s(3.2), crossed, None), (s(4), cut, "snap"), (s(8), foll, None),
            (s(12), foll, None), (s(18), STANCE(), None)]
    return Clip("shadow_x", s(18), keys, delays=SLASH_DELAYS)


SHADOW = [shadow_ready, shadow_rush, shadow_wait, shadow_x]
