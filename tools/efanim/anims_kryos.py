"""Kryos, the ice character: two cleavers of ice on chains wound round his forearms.

kr_transform (KR_DONE ticks, = CleaverRenderer T_*): the two cleavers are carried crossed on his back; both hands go
  up behind the shoulders onto the grips (T_GRAB), pull them off and up over the shoulders (T_DRAWN) - the frost
  bursts off the blades as they come out - and sweep them down and out into the stance.
kr_sheathe (KR_SHEATHE ticks): the cleavers put back on the back (T_PUTBACK), arms down.
"""
from author import Pose, J, Clip
from anims_m1 import G, RELAXED, SOFT_DELAYS
from anims_bl import STANCE
from anims_malakor import GRAB
from anims_malakor import mix


def s(t):
    return t / 20.0


T_GRAB, T_DRAWN, KR_DONE = 7, 11, 22
T_PUTBACK, KR_SHEATHE = 10, 16


def _drawn():
    """Just pulled off the back: both arms high and out to the sides, the cleavers coming over the shoulders."""
    return G(Root=J(pitch=2, pos=(0, 0, -0.06)), Chest=J(pitch=8), Head=J(pitch=8),
             Shoulder_R=J(pitch=-8, yaw=-8), Arm_R=J(pitch=138, yaw=-52, roll=-18), Hand_R=J(flex=38),
             Shoulder_L=J(pitch=-8, yaw=8), Arm_L=J(pitch=138, yaw=52, roll=18), Hand_L=J(flex=38),
             Thigh_R=J(pitch=14, yaw=10, roll=-8), Leg_R=J(flex=22), Thigh_L=J(pitch=14, yaw=-10, roll=8), Leg_L=J(flex=22))


def _out():
    """The cleavers swept down and out to the sides, a little crouched: the frost bursting off them."""
    return G(Root=J(pitch=-2, pos=(0, 0, -0.12)), Torso=J(pitch=-4), Chest=J(pitch=-2), Head=J(pitch=6),
             Shoulder_R=J(pitch=-4, yaw=-6), Arm_R=J(pitch=58, yaw=-62, roll=-14), Hand_R=J(flex=22),
             Shoulder_L=J(pitch=-4, yaw=6), Arm_L=J(pitch=58, yaw=62, roll=14), Hand_L=J(flex=22),
             Thigh_R=J(pitch=22, yaw=14, roll=-12), Leg_R=J(flex=38), Thigh_L=J(pitch=26, yaw=-14, roll=12), Leg_L=J(flex=40))


def kr_transform():
    """KR_DONE ticks: both hands up behind the shoulders onto the grips (T_GRAB), the two cleavers pulled off the back
    and up over the shoulders (T_DRAWN) - frost bursting off them - swept down and out to the sides, into the stance."""
    keys = []
    a, b = RELAXED(), GRAB()
    for tk in range(0, T_GRAB + 1, 2):
        keys.append((s(tk), mix(a, b, tk / T_GRAB), None))
    keys.append((s(T_GRAB), b, None))
    keys += [(s(T_DRAWN), _drawn(), None),
             (s(T_DRAWN + 4), _out(), None),
             (s(T_DRAWN + 6), _out(), None),
             (s(KR_DONE), STANCE(), "slow")]
    return Clip("kr_transform", s(KR_DONE), keys, delays=SOFT_DELAYS)


def kr_sheathe():
    """KR_SHEATHE ticks: the cleavers put back on the back (hands behind the shoulders at T_PUTBACK), arms down."""
    keys = [(0.0, STANCE(), None), (s(T_PUTBACK), GRAB(), "slow"), (s(T_PUTBACK + 2), mix(GRAB(), RELAXED(), 0.4), None),
            (s(KR_SHEATHE), RELAXED(), None)]
    return Clip("kr_sheathe", s(KR_SHEATHE), keys, delays=SOFT_DELAYS)


# ============================================================================ the M1s: the cleavers thrown on their chains
# (after the user's video): the body here, the flight of the cleavers is KryosM1 (Java, the same paths on both sides).
def _st(**over):
    return STANCE().merged(Pose(**over))


def _legs(front_l=True, crouch=0.0):
    """A wide fighting stance, one foot ahead (the left by default), knees bent by 'crouch' (0..1)."""
    a, b = (26, -14) if front_l else (-14, 26)
    k = crouch
    return dict(Thigh_L=J(pitch=a + 22 * k, yaw=-10, roll=12), Leg_L=J(flex=28 + 40 * k),
                Thigh_R=J(pitch=b + 22 * k, yaw=10, roll=-12), Leg_R=J(flex=28 + 40 * k))


# Timing copied 1:1 from the video (0.1 s of video = 2 ticks): 1 = 10.0-10.6 s, 2 = 10.6-11.2 s, 3 = 11.2-12.3 s,
# 4 = 12.4-14.9 s of the user's clip; the hold times after each are added so the next M1 starts from a settled pose.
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


# ---- Kryos' M1s (0.48, redone for weight and realism, always thrown on the chains). Every throw is built like a
# real throw: a slow anticipation (weight back, the trunk coiled, the arm cocked), then the body unwinds from the
# ground up - the step and the hips first, then the chest, the shoulder, the arm, the hand last (REAL_DELAYS) - the
# cleaver leaves the hand at the end of that chain, the body follows through past the release, and the recovery is
# a pull with the whole back, the elbow driven behind, the cleaver caught in front. ~1 s a hit.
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


def kr_m1_1():
    """20 ticks: an overhand throw with the right cleaver (KryosM1.M1_1_R: it leaves the hand at 8.3)."""
    k = [(0.0, STANCE(), None),
         (s(3), P(_w(turn=-14, lean=-2, crouch=0.3, shift=0.4), _arm("R", 100, yaw=-20, roll=-40, flex=90), _arm("L", 70, yaw=10, roll=-10, flex=30)), "slow"),
         (s(6), P(_w(turn=-38, lean=-8, crouch=0.35, shift=1.0), _arm("R", 150, yaw=-30, roll=-55, flex=115, sh=(-14, -6)), _arm("L", 86, yaw=8, roll=-6, flex=10)), None),
         (s(7.5), P(_w(turn=-12, lean=0, crouch=0.4, fwd=0.08, shift=0.3), _arm("R", 146, yaw=-20, roll=-45, flex=110, sh=(-10, -4)), _arm("L", 70, yaw=0, roll=-14, flex=20)), None),
         (s(8.5), P(_w(turn=20, lean=10, crouch=0.45, fwd=0.16, shift=-0.6), _arm("R", 106, yaw=4, roll=-10, flex=20, sh=(6, 6)), _arm("L", 20, yaw=-10, roll=-40, flex=60)), None),
         (s(10), P(_w(turn=34, lean=16, crouch=0.5, fwd=0.2, shift=-1.0), _arm("R", 70, yaw=28, roll=-4, flex=4, sh=(8, 8)), _arm("L", -10, yaw=-6, roll=-40, flex=70)), None),
         (s(12), P(_w(turn=38, lean=18, crouch=0.5, fwd=0.2, shift=-1.0), _arm("R", 48, yaw=44, roll=-4, flex=10), _arm("L", -6, yaw=-6, roll=-40, flex=70)), None),
         (s(14.5), P(_w(turn=-4, lean=-2, crouch=0.38, fwd=0.12, shift=0.3), _arm("R", 20, yaw=-15, roll=-30, flex=112), _arm("L", 30, yaw=6, roll=-24, flex=60)), None),
         (s(16.5), P(_w(turn=-2, lean=2, crouch=0.32, fwd=0.06), _arm("R", 42, yaw=-10, roll=-24, flex=82), _arm("L", 46, yaw=10, roll=-18, flex=62)), None),
         (s(20), STANCE(), "slow")]
    return Clip("kr_m1_1", s(20), k, delays=REAL_DELAYS)


def kr_m1_2():
    """20 ticks: the left cleaver whipped out flat from the right shoulder, swept round to his left
    (KryosM1.M1_2_L: it leaves the hand at 8.3)."""
    k = [(0.0, STANCE(), None),
         (s(3), P(_w(turn=-20, lean=2, crouch=0.35, shift=0.5), _arm("L", 82, yaw=56, roll=-6, flex=40), _arm("R", 30, yaw=-10, roll=-30, flex=70)), "slow"),
         (s(6), P(_w(turn=-40, lean=4, crouch=0.45, shift=1.0, front_l=False), _arm("L", 96, yaw=82, roll=-2, flex=34, sh=(4, 8)), _arm("R", 24, yaw=-10, roll=-34, flex=70)), None),
         (s(7.5), P(_w(turn=-14, lean=6, crouch=0.45, fwd=0.06, shift=0.4, front_l=False), _arm("L", 90, yaw=48, roll=-4, flex=24, sh=(6, 6)), _arm("R", 20, yaw=-10, roll=-36, flex=66)), None),
         (s(8.5), P(_w(turn=12, lean=8, crouch=0.45, fwd=0.1, shift=-0.3, front_l=False), _arm("L", 88, yaw=2, roll=-6, flex=8, sh=(8, 0)), _arm("R", 26, yaw=-6, roll=-30, flex=60)), None),
         (s(10), P(_w(turn=34, lean=8, crouch=0.45, fwd=0.1, shift=-0.9), _arm("L", 82, yaw=-46, roll=-20, flex=4), _arm("R", 40, yaw=16, roll=-20, flex=70)), None),
         (s(12), P(_w(turn=44, lean=6, crouch=0.42, fwd=0.1, shift=-1.0), _arm("L", 68, yaw=-76, roll=-40, flex=6), _arm("R", 46, yaw=24, roll=-16, flex=74)), None),
         (s(14.5), P(_w(turn=8, lean=-2, crouch=0.38, fwd=0.08, shift=-0.2), _arm("L", 20, yaw=-15, roll=-30, flex=112), _arm("R", 36, yaw=6, roll=-24, flex=66)), None),
         (s(16.5), P(_w(turn=4, lean=2, crouch=0.32, fwd=0.04), _arm("L", 42, yaw=-10, roll=-24, flex=82), _arm("R", 46, yaw=10, roll=-18, flex=66)), None),
         (s(20), STANCE(), "slow")]
    return Clip("kr_m1_2", s(20), k, delays=REAL_DELAYS)


def kr_m1_3():
    """22 ticks: both drawn back low by the hips, a lunge, both thrown out together from below, held taut, hauled
    back with the whole back (KryosM1.M1_3_R/L: they leave the hands at 9.2)."""
    k = [(0.0, STANCE(), None),
         (s(3), P(_w(lean=-2, crouch=0.4), _both_arms(-20, roll=-20, flex=70)), "slow"),
         (s(7), P(_w(lean=-8, crouch=0.6, fwd=-0.08), _both_arms(-36, roll=-22, flex=58)), None),
         (s(8.5), P(_w(lean=6, crouch=0.55, fwd=0.1, front_l=False), _both_arms(36, roll=-12, flex=34)), None),
         (s(9.5), P(_w(lean=16, crouch=0.5, fwd=0.22, front_l=False), _both_arms(84, yaw=4, roll=-4, flex=6, sh=(8, 6))), None),
         (s(11.5), P(_w(lean=18, crouch=0.5, fwd=0.25, front_l=False), _both_arms(92, yaw=4, roll=-2, flex=2, sh=(8, 6))), None),
         (s(13), P(_w(lean=16, crouch=0.5, fwd=0.24, front_l=False), _both_arms(90, yaw=4, roll=-2, flex=6, sh=(6, 6))), None),
         (s(15.5), P(_w(lean=-10, crouch=0.45, fwd=0.1, front_l=False), _both_arms(30, yaw=-6, roll=-28, flex=115)), None),
         (s(17.5), P(_w(lean=0, crouch=0.38, fwd=0.05), _both_arms(50, yaw=-4, roll=-20, flex=80)), None),
         (s(22), STANCE(), "slow")]
    return Clip("kr_m1_3", s(22), k, delays=REAL_DELAYS)


def kr_m1_4():
    """28 ticks, the finisher: sinking low, both cleavers swung up from behind and over the head, the whole body
    driving down after them into the ground ahead, dragged back a little and hauled in (KryosM1.M1_4_R/L)."""
    k = [(0.0, STANCE(), None),
         (s(4), P(_w(lean=14, crouch=0.7), _both_arms(-30, roll=-24, flex=30)), "slow"),
         (s(7), P(_w(lean=22, crouch=0.92), _both_arms(-46, roll=-26, flex=20)), None),
         (s(9), P(_w(lean=-4, crouch=0.22, rise=1.0), _both_arms(92, roll=-16, flex=10)), None),
         (s(11), P(_w(lean=-14, crouch=0.08, rise=1.0), _both_arms(176, roll=-10, flex=10, sh=(-14, 0))), None),
         (s(13), P(_w(lean=16, crouch=0.6, fwd=0.14), _both_arms(112, roll=-6, flex=4)), None),
         (s(14.5), P(_w(lean=30, crouch=0.95, fwd=0.22, front_l=False), _both_arms(50, yaw=12, roll=-4, flex=4)), None),
         (s(18), P(_w(lean=24, crouch=0.85, fwd=0.18, front_l=False), _both_arms(40, yaw=8, roll=-8, flex=22)), None),
         (s(21), P(_w(lean=-8, crouch=0.42, fwd=0.08), _both_arms(30, yaw=-6, roll=-28, flex=115)), None),
         (s(23.5), P(_w(lean=0, crouch=0.36, fwd=0.04), _both_arms(48, yaw=-4, roll=-20, flex=80)), None),
         (s(28), STANCE(), "slow")]
    return Clip("kr_m1_4", s(28), k, delays=REAL_DELAYS)


KRYOS = [kr_transform, kr_sheathe, kr_m1_1, kr_m1_2, kr_m1_3, kr_m1_4]
