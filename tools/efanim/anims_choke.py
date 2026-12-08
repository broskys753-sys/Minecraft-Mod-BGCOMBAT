"""Ability 3 - Choke (the blade demon): the left blade drawn in and the filament shot from the open left hand
(choke_shoot, out at t9), the jerk back (choke_yank), holding it up by the throat (choke_hold, loop), four stabs of
the right blade (choke_stabs: in at t3, 9, 15, 21), the throw with the left hand (choke_throw, let go at t4), the left
blade back out (choke_rearm).
Conventions (anims_bl): Arm pitch 90 = forward; Arm_R yaw - = out to the right, Arm_L yaw + = out to the left.
"""
from author import Pose, J, Clip
from anims_m1 import SOFT_DELAYS
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s

GUARD_R = dict(Shoulder_R=J(pitch=-4, yaw=-4), Arm_R=J(pitch=30, yaw=-14, roll=-14), Hand_R=J(flex=84))


def _left(pitch, yaw, flex, shoulder=-6, body=None, right=None):
    b = body or BODY(turn=0, lean=6, crouch=0.14, step=0.12)
    r = right or GUARD_R
    return at(b, ARMS(Shoulder_L=J(pitch=shoulder, yaw=4), Arm_L=J(pitch=pitch, yaw=yaw, roll=8), Hand_L=J(flex=flex), **r))


def choke_shoot():
    """20 ticks: the left forearm up in front, the blade drawn into it (t2-6), the open hand thrust forward (t9),
    held out while the filament flies."""
    draw = _left(70, -30, 130, body=BODY(turn=16, lean=2, crouch=0.15, step=0.06))
    thrust = _left(94, -4, 0, shoulder=-12, body=BODY(turn=-18, lean=14, crouch=0.16, step=0.24))
    keys = [(0.0, STANCE(), None), (s(3), draw, "slow"), (s(7), draw, None), (s(9), thrust, "snap"), (s(20), thrust, None)]
    return Clip("choke_shoot", s(20), keys, delays=SLASH_DELAYS)


def choke_yank():
    """6 ticks: the left arm jerked back, elbow behind the body, a little open; leaning back into it."""
    pulled = _left(-26, 26, 112, shoulder=-14, body=BODY(turn=-10, lean=-12, crouch=0.16, step=-0.08))
    keys = [(0.0, _left(94, -4, 0, body=BODY(turn=-18, lean=14, crouch=0.16, step=0.24)), None), (s(2), pulled, "snap"), (s(6), pulled, None)]
    return Clip("choke_yank", s(6), keys, delays=SLASH_DELAYS)


def _hold(k=0.0, right=None):
    """The left hand out in front at throat height, gripping; the right arm drawn back, blade ready."""
    return _left(104 + k, -6, 14, shoulder=-16, body=BODY(turn=-8, lean=4 + k * 0.5, crouch=0.12, step=0.16),
                 right=right or dict(Shoulder_R=J(pitch=4, yaw=-8), Arm_R=J(pitch=8, yaw=-26, roll=-16), Hand_R=J(flex=112)))


def choke_hold():
    """1 s loop: holding it up, a slow strain."""
    keys = [(0.0, _hold(0), None), (s(10), _hold(2), None), (s(20), _hold(0), None)]
    return Clip("choke_hold", s(20), keys, loop=True, delays=SOFT_DELAYS)


def choke_stabs():
    """24 ticks: four stabs with the right blade into the body held up in front (in at t3, 9, 15, 21)."""
    back = dict(Shoulder_R=J(pitch=6, yaw=-10), Arm_R=J(pitch=4, yaw=-28, roll=-16), Hand_R=J(flex=118))
    keys = [(0.0, _hold(0), None)]
    for i in range(4):
        t0 = i * 6
        inn = dict(Shoulder_R=J(pitch=-6, yaw=10), Arm_R=J(pitch=86 - i * 4, yaw=8, roll=-6), Hand_R=J(flex=4))
        keys.append((s(t0 + 1.5), _hold(0, right=back), None))
        keys.append((s(t0 + 3), _hold(1, right=inn), "snap"))
        keys.append((s(t0 + 4.5), _hold(1, right=inn), None))
    keys.append((s(24), _hold(0, right=back), None))
    return Clip("choke_stabs", s(24), keys, delays=SLASH_DELAYS)


def choke_throw():
    """14 ticks: the left arm drawn across, then flung out to the left letting go (t4), the body turning with it."""
    across = _left(98, -40, 20, body=BODY(turn=24, lean=6, crouch=0.14, step=0.12))
    fling = _left(84, 84, 6, body=BODY(turn=-30, lean=10, crouch=0.16, step=0.2))
    keys = [(0.0, _hold(0), None), (s(2), across, "slow"), (s(4), fling, "snap"), (s(9), fling, None), (s(14), STANCE(), None)]
    return Clip("choke_throw", s(14), keys, delays=SLASH_DELAYS)


def choke_rearm():
    """16 ticks: the left forearm raised in front, fist clenched, the blade bursting back out of it (t4-10)."""
    up = _left(80, -26, 120, body=BODY(turn=10, lean=4, crouch=0.15, step=0.08))
    keys = [(0.0, STANCE(), None), (s(4), up, "slow"), (s(7), _left(84, -22, 128, body=BODY(turn=12, lean=6, crouch=0.15, step=0.08)), "snap"),
            (s(11), up, None), (s(16), STANCE(), None)]
    return Clip("choke_rearm", s(16), keys, delays=SOFT_DELAYS)


CHOKE = [choke_shoot, choke_yank, choke_hold, choke_stabs, choke_throw, choke_rearm]
