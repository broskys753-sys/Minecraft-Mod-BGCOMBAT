"""Pose helpers shared by the characters' clips: one arm, the whole body (turn, lean, crouch, weight), a pose put
together from parts over the stance, and the delays of a blow that unwinds from the ground up (REAL_DELAYS: hips,
chest, shoulder, arm, the hand last)."""
from author import Pose, J
from anims_bl import STANCE


def _st(**over):
    return STANCE().merged(Pose(**over))


def _legs(front_l=True, crouch=0.0):
    """A wide fighting stance, one foot ahead (the left by default), knees bent by 'crouch' (0..1)."""
    a, b = (26, -14) if front_l else (-14, 26)
    k = crouch
    return dict(Thigh_L=J(pitch=a + 22 * k, yaw=-10, roll=12), Leg_L=J(flex=28 + 40 * k),
                Thigh_R=J(pitch=b + 22 * k, yaw=10, roll=-12), Leg_R=J(flex=28 + 40 * k))


def _arm(side, pitch, yaw=0.0, roll=0.0, flex=0.0, sh=None):
    """One arm in RIGHT-arm terms (yaw + = across the body, roll - = out to the side); the left one mirrored."""
    if side == "R":
        d = dict(Arm_R=J(pitch=pitch, yaw=yaw, roll=roll), Hand_R=J(flex=flex))
        if sh: d["Shoulder_R"] = J(pitch=sh[0], yaw=sh[1])
    else:
        d = dict(Arm_L=J(pitch=pitch, yaw=-yaw, roll=-roll), Hand_L=J(flex=flex))
        if sh: d["Shoulder_L"] = J(pitch=sh[0], yaw=-sh[1])
    return d


def _body(turn=0.0, lean=0.0, crouch=0.2, fwd=0.0, front_l=True, spin=0.0, tilt=0.0):
    """turn + = chest towards the left (right shoulder forward); lean + = bent forward; spin = the whole body turned
    (Root yaw, + = left)."""
    d = dict(Root=J(yaw=spin + turn * 0.35, pitch=-lean * 0.45, roll=tilt, pos=(0, fwd, -0.06 - 0.3 * crouch)),
             Torso=J(yaw=turn * 0.25, pitch=-lean * 0.3), Chest=J(yaw=turn * 0.4, pitch=-lean * 0.25),
             Head=J(yaw=-turn * 0.6, pitch=lean * 0.5))
    d.update(_legs(front_l, crouch))
    return d


def P(*parts):
    d = {}
    for p in parts:
        d.update(p)
    return _st(**d)


REAL_DELAYS = {"Root": 0.0, "Torso": 0.025, "Chest": 0.045, "Head": 0.035, "Shoulder_R": 0.055, "Shoulder_L": 0.055,
               "Arm_R": 0.065, "Arm_L": 0.065, "Hand_R": 0.085, "Hand_L": 0.085}


def _w(turn=0.0, lean=0.0, crouch=0.3, fwd=0.0, front_l=True, shift=0.0, rise=0.0):
    """The body: turn + = chest round to the left, lean + = forward, shift + = weight onto the right foot (hips
    over it), rise = up on the toes."""
    d = _body(turn=turn, lean=lean, crouch=crouch, fwd=fwd, front_l=front_l, tilt=-4 * shift)
    d["Root"]["px"], d["Root"]["py"], d["Root"]["pz"] = 0.07 * shift, fwd, -0.06 - 0.3 * crouch + 0.08 * rise
    return d


def _both_arms(pitch, yaw=0.0, roll=-20.0, flex=10.0, sh=None):
    d = _arm("R", pitch, yaw=yaw, roll=roll, flex=flex, sh=sh)
    d.update(_arm("L", pitch, yaw=yaw, roll=roll, flex=flex, sh=sh))
    return d
