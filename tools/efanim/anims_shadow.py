"""Ability 1 - shadow slash (key Z, held, the blade demon).

slash_ready   : loop, while the key is held: low, ready to cut - the right blade drawn back across the body to the
                left hip, the left hand forward, the weight on the front foot
slash_after   : 34 ticks, appeared 5 blocks behind the one cut, his back to it: the right arm stretched out level to
                the right side, held (t3-22), then back to the stance
slash_stunned : 40 ticks (the one cut; as long as the stun): stunned on its feet - bent over its middle, an arm
                across it, swaying, the knees giving and catching; it straightens at the end
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s
from anims_m1 import SOFT_DELAYS


def _ready(k):
    p = at(BODY(turn=24 + k, lean=16 + k, crouch=0.30 + k * 0.01, step=0.34),
           ARMS(Shoulder_R=J(pitch=10, yaw=16), Arm_R=J(pitch=26, yaw=58, roll=-50), Hand_R=J(flex=62),
                Shoulder_L=J(pitch=-6, yaw=4), Arm_L=J(pitch=58 + k * 2, yaw=10, roll=10), Hand_L=J(flex=30)))
    return p.merged(Pose(Head=J(pitch=14 - k, yaw=-20)))


def slash_ready():
    keys = [(0.0, _ready(0), None), (s(10), _ready(1.5), None), (s(20), _ready(0), None)]
    return Clip("slash_ready", s(20), keys, loop=True, delays=SOFT_DELAYS)


def _out(k=0.0, lean=4.0):
    """The right arm out level to the side, the blade along it; the left arm low by the hip; looking down."""
    p = at(BODY(turn=-6, lean=lean, crouch=0.12 + k * 0.01, step=0.22),
           ARMS(Shoulder_R=J(pitch=0, yaw=-6, roll=-4), Arm_R=J(pitch=90, yaw=-88 + k, roll=-6), Hand_R=J(flex=2),
                Shoulder_L=J(pitch=2, yaw=2), Arm_L=J(pitch=8, yaw=10, roll=12), Hand_L=J(flex=20)))
    return p.merged(Pose(Head=J(pitch=-14, yaw=8)))


def slash_after():
    keys = [(0.0, _out(-6, lean=14), None), (s(3), _out(0, lean=6), "snap"), (s(12), _out(2, lean=4), None),
            (s(22), _out(0, lean=4), None), (s(34), STANCE(), "slow")]
    return Clip("slash_after", s(34), keys, delays=SLASH_DELAYS)


def _dazed(k):
    """Bent over its middle, swaying (k -1..1)."""
    return Pose(Root=J(pitch=-16, roll=6 * k, pos=(0, -0.06 - 0.04 * abs(k), 0)),
                Torso=J(pitch=-14, yaw=6 * k), Chest=J(pitch=-10, yaw=4 * k),
                Head=J(pitch=-20, yaw=-10 * k, roll=8 * k),
                Shoulder_R=J(pitch=6), Arm_R=J(pitch=34, yaw=40, roll=-6), Hand_R=J(flex=96),
                Shoulder_L=J(pitch=4), Arm_L=J(pitch=14 - 10 * k, yaw=-10, roll=18), Hand_L=J(flex=30),
                Thigh_R=J(pitch=22 + 8 * k, roll=-4), Leg_R=J(flex=36 + 14 * max(0, k)),
                Thigh_L=J(pitch=10 - 8 * k, roll=4), Leg_L=J(flex=24 + 14 * max(0, -k)))


def slash_stunned():
    keys = [(0.0, _dazed(0), None), (s(6), _dazed(1), None), (s(12), _dazed(0), None), (s(18), _dazed(-1), None),
            (s(24), _dazed(0), None), (s(30), _dazed(0.7), None), (s(34), _dazed(0.2), None), (s(40), STANCE_PLAIN(), "slow")]
    return Clip("slash_stunned", s(40), keys, delays=SOFT_DELAYS)


def STANCE_PLAIN():
    """Standing again, arms down (a plain body: no blade stance)."""
    return Pose(Root=J(pitch=0), Torso=J(pitch=0), Chest=J(pitch=0), Head=J(pitch=0),
                Arm_R=J(pitch=4, yaw=4, roll=-4), Hand_R=J(flex=8), Arm_L=J(pitch=4, yaw=-4, roll=4), Hand_L=J(flex=8),
                Thigh_R=J(pitch=0), Leg_R=J(flex=0), Thigh_L=J(pitch=0), Leg_L=J(flex=0))


def slash_after_l():
    """slash_after mirrored: the left arm out level to the left (the right arm is gone)."""
    c = slash_after()
    return Clip("slash_after_l", c.length, [(t, p.mirrored(), e) for t, p, e in c.keys], delays=c.delays)


def slash_doomed():
    """The final's stun: the same stagger, but it never stands up again - held bent over the cut, swaying a little
    (long: the film runs over it), until it falls in two."""
    keys = [(0.0, _dazed(0), None), (s(6), _dazed(1), None), (s(12), _dazed(0), None), (s(18), _dazed(-1), None),
            (s(24), _dazed(0), None), (s(34), _dazed(0.5), "slow"), (s(48), _dazed(-0.3), "slow"),
            (s(62), _dazed(0.3), "slow"), (s(80), _dazed(0), "slow"), (s(100), _dazed(0), None)]
    return Clip("slash_doomed", s(100), keys, delays=SOFT_DELAYS)


SHADOW = [slash_ready, slash_after, slash_after_l, slash_stunned, slash_doomed]
