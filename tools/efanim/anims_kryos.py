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


# ---- Kryos' own M1s (0.47, designed here, short): 1 a diagonal lash with the right cleaver from high on the right
# down across to the low left; 2 a flat backhand with the left one from the right across to the left; 3 both hurled
# straight out together and yanked back; 4 (finisher) crouched, both whirled up behind and over him and slammed
# together into the ground ahead. Wind up 3-4 ticks, the throw 2, a short hold, back in 3-4: not rushed.
def _pull(lean=2):
    return P(_body(turn=0, lean=lean, crouch=0.3, fwd=0.06), _arm("R", 18, yaw=-10, roll=-30, flex=100), _arm("L", 18, yaw=-10, roll=-30, flex=100))


def kr_m1_1():
    wind = P(_body(turn=-22, lean=-6, crouch=0.2), _arm("R", 150, yaw=-20, roll=-40, flex=60, sh=(-12, 0)), _arm("L", 50, yaw=14, roll=-14, flex=60))
    lash = P(_body(turn=22, lean=12, crouch=0.4, fwd=0.12), _arm("R", 72, yaw=28, roll=-8, flex=4, sh=(8, 8)), _arm("L", 10, yaw=-10, roll=-40, flex=40))
    thru = P(_body(turn=32, lean=14, crouch=0.45, fwd=0.14), _arm("R", 40, yaw=50, roll=-4, flex=8), _arm("L", 0, yaw=-10, roll=-44, flex=40))
    keys = [(0.0, STANCE(), None), (s(3), wind, "slow"), (s(5), lash, "snap"), (s(7.5), thru, None), (s(10), _pull(), None),
            (s(14), STANCE(), "slow")]
    return Clip("kr_m1_1", s(14), keys, delays=SOFT_DELAYS)


def kr_m1_2():
    wind = P(_body(turn=-26, lean=2, crouch=0.3), _arm("L", 48, yaw=62, roll=-6, flex=70), _arm("R", 30, yaw=-10, roll=-36, flex=60))
    out = P(_body(turn=0, lean=8, crouch=0.4, fwd=0.1), _arm("L", 86, yaw=0, roll=-4, flex=4, sh=(8, 6)), _arm("R", 20, yaw=-10, roll=-40, flex=50))
    wide = P(_body(turn=30, lean=8, crouch=0.4, fwd=0.1), _arm("L", 70, yaw=-56, roll=-40, flex=6), _arm("R", 40, yaw=20, roll=-20, flex=60))
    keys = [(0.0, STANCE(), None), (s(3), wind, "slow"), (s(5), out, "snap"), (s(7.5), wide, None), (s(10), _pull(), None),
            (s(14), STANCE(), "slow")]
    return Clip("kr_m1_2", s(14), keys, delays=SOFT_DELAYS)


def kr_m1_3():
    wind = P(_body(turn=0, lean=-6, crouch=0.45), _arm("R", -24, yaw=0, roll=-20, flex=90), _arm("L", -24, yaw=0, roll=-20, flex=90))
    thrust = P(_body(turn=0, lean=16, crouch=0.5, fwd=0.22), _arm("R", 90, yaw=4, roll=-2, flex=4, sh=(8, 6)), _arm("L", 90, yaw=4, roll=-2, flex=4, sh=(8, 6)))
    keys = [(0.0, STANCE(), None), (s(3.5), wind, "slow"), (s(5.5), thrust, "snap"), (s(8), thrust, None), (s(11), _pull(4), None),
            (s(16), STANCE(), "slow")]
    return Clip("kr_m1_3", s(16), keys, delays=SOFT_DELAYS)


def kr_m1_4():
    crouch = P(_body(lean=22, crouch=0.85), _arm("R", -40, yaw=0, roll=-26, flex=20), _arm("L", -40, yaw=0, roll=-26, flex=20))
    up = P(_body(lean=-10, crouch=0.2), _arm("R", 172, yaw=0, roll=-12, flex=6, sh=(-14, 0)), _arm("L", 172, yaw=0, roll=-12, flex=6, sh=(-14, 0)))
    slam = P(_body(lean=28, crouch=0.8, fwd=0.2), _arm("R", 50, yaw=14, roll=-4, flex=4), _arm("L", 50, yaw=14, roll=-4, flex=4))
    keys = [(0.0, STANCE(), None), (s(4), crouch, "slow"), (s(7.5), up, None), (s(10), slam, "snap"), (s(13), slam, None),
            (s(17), _pull(6), None), (s(22), STANCE(), "slow")]
    return Clip("kr_m1_4", s(22), keys, delays=SOFT_DELAYS)


KRYOS = [kr_transform, kr_sheathe, kr_m1_1, kr_m1_2, kr_m1_3, kr_m1_4]
