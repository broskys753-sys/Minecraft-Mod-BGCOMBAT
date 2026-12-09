"""Ability 4 - counter attack (key G, the blade demon).

counter_sheathe : 8 ticks, the right blade drawn into the forearm (it is gone by t6)
counter_stance  : loop, standing still and waiting for the blow: feet planted, the left blade across the front as a
                  guard, the empty right hand open and low by the hip
counter_grab    : loop, the blow came: the right hand up in front holding the attacker by the face, half a block off
                  the ground; the head turned aside so the forehead blade passes beside it
counter_burst   : 16 ticks, the right blade bursting out of the forearm (t4) and the arm driving forward to throw the
                  body away (t4-6), then the blade flicked down and out to the side and back to the stance
counter_rearm   : 14 ticks, nobody struck: the right forearm raised in front, the blade out of it again (t4-8)
counter_grabbed : loop (the one held): lifted by the face, both hands up clutching the forearm in front of its face,
                  the head forced back, the legs kicking under it
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s
from anims_m1 import SOFT_DELAYS

GUARD_L = dict(Shoulder_L=J(pitch=-4, yaw=4), Arm_L=J(pitch=34, yaw=14, roll=14), Hand_L=J(flex=84))


def _right(pitch, yaw, flex, shoulder=-6, body=None, left=None, roll=-8):
    b = body or BODY(turn=0, lean=6, crouch=0.14, step=0.12)
    return at(b, ARMS(Shoulder_R=J(pitch=shoulder, yaw=-4), Arm_R=J(pitch=pitch, yaw=yaw, roll=roll), Hand_R=J(flex=flex),
                      **(left or GUARD_L)))


def counter_sheathe():
    up = _right(78, 28, 124, body=BODY(turn=-12, lean=6, crouch=0.15, step=0.06))
    keys = [(0.0, STANCE(), None), (s(2), up, "slow"),
            (s(5), _right(82, 24, 132, body=BODY(turn=-14, lean=8, crouch=0.15, step=0.06)), None), (s(8), _wait(0), None)]
    return Clip("counter_sheathe", s(8), keys, delays=SLASH_DELAYS)


def _wait(k):
    """Waiting for the blow: low and square, the left blade across the front, the right hand open by the hip."""
    left = dict(Shoulder_L=J(pitch=-2, yaw=6), Arm_L=J(pitch=62 + k * 2, yaw=34, roll=12), Hand_L=J(flex=72))
    p = _right(18 + k * 2, -22, 26, shoulder=2, body=BODY(turn=-10, lean=8 + k, crouch=0.22 + k * 0.01, step=0.2), left=left, roll=-22)
    return p.merged(Pose(Head=J(pitch=6 - k * 2, yaw=10), Thigh_R=J(pitch=16, yaw=18, roll=-16), Thigh_L=J(pitch=30, yaw=-16, roll=16)))


def counter_stance():
    keys = [(0.0, _wait(0), None), (s(12), _wait(1), None), (s(24), _wait(0), None)]
    return Clip("counter_stance", s(24), keys, loop=True, delays=SOFT_DELAYS)


def _aside(p):
    """The head turned to the left and up (the body is held on the right): the forehead blade passes beside it."""
    return p.merged(Pose(Head=J(pitch=14, yaw=34, roll=6)))


def _holding(k=0.0, flex=16, lean=4.0, pitch=None):
    """The right arm up in front, a little across, the hand on the face half a block above its own head height."""
    return _aside(_right(pitch if pitch is not None else 148 + k, 8, flex, shoulder=-22,
                         body=BODY(turn=6, lean=lean + k * 0.4, crouch=0.12, step=0.16), roll=-6))


def counter_grab():
    keys = [(0.0, _holding(0), None), (s(10), _holding(2), None), (s(20), _holding(0), None)]
    return Clip("counter_grab", s(20), keys, loop=True, delays=SOFT_DELAYS)


def counter_burst():
    load = _holding(0, flex=34, lean=0)                                     # a short pull in before the thrust
    burst = _holding(0, flex=0, lean=10, pitch=118)                          # the blade out, the arm driving forward
    drive = _aside(_right(98, -4, 0, shoulder=-12, body=BODY(turn=12, lean=14, crouch=0.16, step=0.34), roll=-4))
    flick = _right(36, -36, 24, shoulder=0, body=BODY(turn=-14, lean=6, crouch=0.18, step=0.16), roll=-34)
    keys = [(0.0, _holding(0), None), (s(3), load, "slow"), (s(4), burst, "snap"), (s(6), drive, "snap"),
            (s(10), flick, None), (s(16), STANCE(), "slow")]
    return Clip("counter_burst", s(16), keys, delays=SLASH_DELAYS)


def counter_fend():
    """14 ticks: the final's end - the blade already out through the skull, the arm thrust up as the head goes
    (t2), then the blade flicked down and out to the side (t7) and back to the stance."""
    up = _aside(_right(164, 4, 0, shoulder=-24, body=BODY(turn=8, lean=-4, crouch=0.08, step=0.2), roll=-4))
    flick = _right(36, -36, 24, shoulder=0, body=BODY(turn=-14, lean=6, crouch=0.18, step=0.16), roll=-34)
    keys = [(0.0, _holding(0, flex=0), None), (s(2), up, "snap"), (s(7), flick, "snap"), (s(14), STANCE(), "slow")]
    return Clip("counter_fend", s(14), keys, delays=SLASH_DELAYS)


def counter_rearm():
    up = _right(80, 26, 120, body=BODY(turn=-10, lean=4, crouch=0.15, step=0.08))
    keys = [(0.0, _wait(0), None), (s(4), up, "slow"),
            (s(7), _right(84, 22, 128, body=BODY(turn=-12, lean=6, crouch=0.15, step=0.08)), "snap"),
            (s(10), up, None), (s(14), STANCE(), None)]
    return Clip("counter_rearm", s(14), keys, delays=SOFT_DELAYS)


def _grabbed(k, jolt=0.0):
    """Held up by the face: both hands up in front of it clutching the forearm, the head forced back, kicking."""
    return Pose(Root=J(pitch=6 + jolt * 4, roll=2 * k, pos=(0, 0, 0)),
                Torso=J(pitch=4, yaw=2 * k), Chest=J(pitch=6 + jolt * 4, yaw=3 * k),
                Head=J(pitch=28 + jolt * 8, yaw=-4 * k),
                Shoulder_R=J(pitch=-10, yaw=10), Arm_R=J(pitch=96 + jolt * 6, yaw=34, roll=-10), Hand_R=J(flex=86 - jolt * 8),
                Shoulder_L=J(pitch=-10, yaw=-10), Arm_L=J(pitch=96 + jolt * 6, yaw=-34, roll=10), Hand_L=J(flex=86 - jolt * 8),
                Thigh_R=J(pitch=26 + 30 * k, roll=-4), Leg_R=J(flex=36 + 30 * max(0, k)),
                Thigh_L=J(pitch=26 - 30 * k, roll=4), Leg_L=J(flex=36 + 30 * max(0, -k)))


def counter_grabbed():
    keys = [(0.0, _grabbed(1, 1.0), None), (s(2), _grabbed(0.3), None), (s(4), _grabbed(-0.7), None),
            (s(6), _grabbed(-1, 1.0), None), (s(8), _grabbed(-0.3), None), (s(10), _grabbed(0.7), None),
            (s(12), _grabbed(1, 1.0), None)]
    return Clip("counter_grabbed", s(12), keys, loop=True, grounded=False)


COUNTER = [counter_sheathe, counter_stance, counter_grab, counter_burst, counter_rearm, counter_grabbed, counter_fend]
