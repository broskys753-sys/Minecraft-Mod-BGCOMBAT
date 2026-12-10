"""Ability 4 - counter attack (key G, the blade demon).

counter_sheathe : 10 ticks, the right blade drawn into the forearm (gone by t6) and the forehead blade into the
                  head - the head ducks hard (t3-5) as it goes in, and comes back up
counter_stance  : loop, standing still and waiting for the blow: feet planted, the left blade across the front as a
                  guard, the empty right hand open and low by the hip
counter_grab    : loop, the blow came: the right hand up in front holding the attacker by the face, half a block off
                  the ground; looking up at it, face to face (both blades are in)
counter_burst   : 16 ticks, the right blade bursting out of the forearm (t4) and the arm driving forward to throw the
                  body away (t4-6), then the blade flicked down and out to the side; the head snaps up as the forehead
                  blade comes back out (t10-14); back to the stance
counter_rearm   : 14 ticks, nobody struck: the right forearm raised in front, the blade out of it again (t4-9), the head
                  snapping up as the forehead blade comes out with it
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


def _head(p, pitch, yaw=0.0, roll=0.0):
    return p.merged(Pose(Head=J(pitch=pitch, yaw=yaw, roll=roll)))


def counter_sheathe():
    """The right forearm raised in front, fist clenched, its blade sliding in; the head ducks hard as the forehead
    blade sinks into it (t3-5), then comes back up into the waiting stance."""
    up = _right(78, 28, 124, body=BODY(turn=-12, lean=6, crouch=0.15, step=0.06))
    tight = _right(82, 24, 132, body=BODY(turn=-14, lean=10, crouch=0.16, step=0.06))
    keys = [(0.0, STANCE(), None), (s(2), _head(up, -6), "slow"), (s(4), _head(tight, -34, 0, -4), "snap"),
            (s(6), _head(tight, -26, 0, 3), None), (s(10), _wait(0), "slow")]
    return Clip("counter_sheathe", s(10), keys, delays=SLASH_DELAYS)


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


def _holding(k=0.0, flex=16, lean=4.0, pitch=None, look=18.0):
    """The right arm up in front, a little across, the hand on the face half a block above its own head height; he
    looks up at the held face (to the right of his own a little)."""
    return _head(_right(pitch if pitch is not None else 148 + k, 8, flex, shoulder=-22,
                        body=BODY(turn=6, lean=lean + k * 0.4, crouch=0.12, step=0.16), roll=-6), look + k * 0.5, -12)


def counter_grab():
    keys = [(0.0, _holding(0), None), (s(10), _holding(2), None), (s(20), _holding(0), None)]
    return Clip("counter_grab", s(20), keys, loop=True, delays=SOFT_DELAYS)


def counter_burst():
    load = _holding(0, flex=34, lean=0)                                     # a short pull in before the thrust
    burst = _holding(0, flex=0, lean=10, pitch=118)                          # the blade out, the arm driving forward
    drive = _head(_right(98, -4, 0, shoulder=-12, body=BODY(turn=12, lean=14, crouch=0.16, step=0.34), roll=-4), 4)
    flick = _right(36, -36, 24, shoulder=0, body=BODY(turn=-14, lean=6, crouch=0.18, step=0.16), roll=-34)
    keys = [(0.0, _holding(0), None), (s(3), load, "slow"), (s(4), burst, "snap"), (s(6), drive, "snap"),
            (s(9), _head(flick, -18), None), (s(11), _head(flick, 14, 0, -4), "snap"), (s(16), STANCE(), "slow")]
    return Clip("counter_burst", s(16), keys, delays=SLASH_DELAYS)


def counter_fend():
    """20 ticks: the final's end - the forehead blade already out through the skull: the head jerks up and back (t2),
    tearing the head off it, the hand lets go (t4); then the right forearm raised in front and its blade bursting
    back out (t9-13); back to the stance."""
    jerk = _head(_holding(0, flex=8, lean=-4), 40, -8, 6)
    let_go = _head(_right(120, 0, 30, shoulder=-10, body=BODY(turn=4, lean=-2, crouch=0.12, step=0.18), roll=-10), 24)
    up = _right(80, 26, 120, body=BODY(turn=-10, lean=4, crouch=0.15, step=0.08))
    keys = [(0.0, _holding(0, look=22), None), (s(2), jerk, "snap"), (s(5), let_go, None), (s(9), up, "slow"),
            (s(11), _right(84, 22, 128, body=BODY(turn=-12, lean=6, crouch=0.15, step=0.08)), "snap"),
            (s(14), up, None), (s(20), STANCE(), "slow")]
    return Clip("counter_fend", s(20), keys, delays=SLASH_DELAYS)


def counter_rearm():
    up = _right(80, 26, 120, body=BODY(turn=-10, lean=4, crouch=0.15, step=0.08))
    keys = [(0.0, _wait(0), None), (s(4), _head(up, -16), "slow"),
            (s(7), _head(_right(84, 22, 128, body=BODY(turn=-12, lean=6, crouch=0.15, step=0.08)), 16, 0, -4), "snap"),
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
