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


# ---- 1 (video 10.0-10.6): the right arm swung up, the cleaver looped round over the head, hurled straight out at
# the enemy from overhead (the chain taut, a spear of fire past him), held a moment, yanked back to the fist.
def kr_m1_1():
    up = P(_body(turn=-14, lean=-6, crouch=0.15), _arm("R", 168, yaw=6, roll=-14, flex=70, sh=(-16, 0)), _arm("L", 52, yaw=16, roll=-12, flex=58))
    top = P(_body(turn=-8, lean=-8, crouch=0.15), _arm("R", 178, yaw=0, roll=-6, flex=34, sh=(-18, 0)), _arm("L", 48, yaw=14, roll=-12, flex=60))
    throw = P(_body(turn=26, lean=10, crouch=0.35, fwd=0.14), _arm("R", 92, yaw=4, roll=-4, flex=4, sh=(8, 8)), _arm("L", -10, yaw=-10, roll=-48, flex=30))
    held = P(_body(turn=22, lean=8, crouch=0.35, fwd=0.14), _arm("R", 86, yaw=8, roll=-6, flex=10, sh=(6, 6)), _arm("L", -6, yaw=-10, roll=-44, flex=32))
    pull = P(_body(turn=-6, lean=2, crouch=0.3, fwd=0.06), _arm("R", 18, yaw=-10, roll=-30, flex=100), _arm("L", 40, yaw=10, roll=-20, flex=60))
    keys = [(0.0, STANCE(), None), (s(2), up, "slow"), (s(4), top, None), (s(5.5), throw, "snap"), (s(8), held, None),
            (s(10), pull, None), (s(12), pull, None), (s(16), STANCE(), "slow")]
    return Clip("kr_m1_1", s(16), keys, delays=SOFT_DELAYS)


# ---- 2 (video 10.6-11.2): the left arm up over the head, swung down and back out to the left, the cleaver carried
# round flat at the chest all across the front to the right, over and back past the left shoulder into the fist.
def kr_m1_2():
    up = P(_body(turn=10, lean=-6, crouch=0.2), _arm("L", 168, yaw=6, roll=-14, flex=70, sh=(-16, 0)), _arm("R", 40, yaw=10, roll=-24, flex=70))
    back = P(_body(turn=34, lean=0, crouch=0.3), _arm("L", 30, yaw=-50, roll=-80, flex=6), _arm("R", 50, yaw=24, roll=-10, flex=60))
    side = P(_body(turn=18, lean=4, crouch=0.35), _arm("L", 60, yaw=-30, roll=-62, flex=4), _arm("R", 30, yaw=10, roll=-30, flex=50))
    front = P(_body(turn=-16, lean=6, crouch=0.35, fwd=0.08), _arm("L", 88, yaw=28, roll=-6, flex=4), _arm("R", 0, yaw=-10, roll=-40, flex=40))
    across = P(_body(turn=-34, lean=4, crouch=0.3, fwd=0.08), _arm("L", 100, yaw=70, roll=0, flex=40), _arm("R", -10, yaw=-10, roll=-46, flex=40))
    over = P(_body(turn=-14, lean=-4, crouch=0.25), _arm("L", 150, yaw=24, roll=-10, flex=110), _arm("R", 20, yaw=0, roll=-30, flex=60))
    keys = [(0.0, STANCE(), None), (s(2), up, "slow"), (s(4), back, None), (s(6), side, None), (s(8), front, None),
            (s(10), across, None), (s(12), over, None), (s(14), over, None), (s(18), STANCE(), "slow")]
    return Clip("kr_m1_2", s(18), keys, delays=SOFT_DELAYS)


# ---- 3 (video 11.2-12.3): a lunge, both cleavers hurled straight out together (two parallel spears), pulled back;
# the right one wound up over the left shoulder, hurled again and dragged down and out to the right over the ground;
# the left one hurled and dragged down and out to the left; both yanked back.
def kr_m1_3():
    lunge = P(_body(turn=0, lean=26, crouch=0.6, fwd=0.2), _arm("R", 40, yaw=20, roll=-10, flex=60), _arm("L", 40, yaw=20, roll=-10, flex=60))
    both = P(_body(turn=0, lean=20, crouch=0.55, fwd=0.26), _arm("R", 88, yaw=4, roll=-2, flex=4, sh=(8, 6)), _arm("L", 88, yaw=4, roll=-2, flex=4, sh=(8, 6)))
    pull2 = P(_body(turn=0, lean=4, crouch=0.4, fwd=0.14), _arm("R", 76, yaw=-8, roll=-24, flex=104), _arm("L", 76, yaw=-8, roll=-24, flex=104))
    windR = P(_body(turn=-30, lean=-4, crouch=0.35, fwd=0.1), _arm("R", 150, yaw=40, roll=0, flex=90, sh=(-14, 6)), _arm("L", -24, yaw=-10, roll=-30, flex=30))
    throwR = P(_body(turn=26, lean=10, crouch=0.4, fwd=0.18), _arm("R", 92, yaw=4, roll=-4, flex=4, sh=(8, 8)), _arm("L", -20, yaw=-10, roll=-40, flex=30))
    downR = P(_body(turn=-20, lean=14, crouch=0.5, fwd=0.18), _arm("R", 26, yaw=-20, roll=-50, flex=6), _arm("L", 96, yaw=-30, roll=-50, flex=20))
    throwL = P(_body(turn=-26, lean=10, crouch=0.4, fwd=0.2), _arm("L", 92, yaw=4, roll=-4, flex=4, sh=(8, 8)), _arm("R", -20, yaw=-10, roll=-40, flex=30))
    downL = P(_body(turn=20, lean=14, crouch=0.5, fwd=0.2), _arm("L", 26, yaw=-20, roll=-50, flex=6), _arm("R", 60, yaw=-20, roll=-40, flex=40))
    pullB = P(_body(turn=0, lean=2, crouch=0.35, fwd=0.12), _arm("R", 20, yaw=-10, roll=-30, flex=100), _arm("L", 20, yaw=-10, roll=-30, flex=100))
    keys = [(0.0, STANCE(), None), (s(2), lunge, "slow"), (s(4), both, "snap"), (s(5), both, None), (s(7), pull2, None),
            (s(9), pull2, None), (s(10.5), windR, None), (s(12), throwR, "snap"), (s(14), throwR, None), (s(16), downR, None),
            (s(18), throwL, "snap"), (s(20), downL, None), (s(22.5), pullB, None), (s(24), pullB, None), (s(28), STANCE(), "slow")]
    return Clip("kr_m1_3", s(28), keys, delays=SOFT_DELAYS)


# ---- 4, the finisher (video 12.4-14.9): a full turn on the spot with both arms out, the cleavers sweeping round low;
# crouched, the right one whipped up into a great arc overhead and down on the right; both flung out wide to the
# sides (arms in a T), brought down low ahead (a V), swept up crossing (an X), down to the ground at the sides, looped
# round beside the legs, up into a high V, out wide, down ahead, crossing low (X) and back to the fists, arms in a T.
F4 = [0, 2, 4, 6, 8, 10, 12, 14]


def _t(spin=0.0, crouch=0.4, lean=6, pitch=4, roll=-88):
    return P(_body(spin=spin, lean=lean, crouch=crouch), _arm("R", pitch, yaw=0, roll=roll, flex=6), _arm("L", pitch, yaw=0, roll=roll, flex=6))


def kr_m1_4():
    spins = [0, -45, -110, -180, -250, -315, -360]
    keys = [(0.0, STANCE(), None), (s(2), _t(0, 0.45, lean=10, pitch=20, roll=-70), "slow")]
    for k, a in enumerate(spins[1:]):
        keys.append((s(3 + 1.6 * (k + 1)), _t(a, 0.55 if k % 2 else 0.45, lean=12, pitch=14, roll=-78), None))
    # (t 12.6) ... coming round: crouched, gathered
    crouch = P(_body(spin=-360, lean=24, crouch=0.95, fwd=0.04), _arm("R", 30, yaw=30, roll=-20, flex=70), _arm("L", 30, yaw=30, roll=-20, flex=70))
    whipR = P(_body(spin=-360, turn=-10, lean=-8, crouch=0.3), _arm("R", 172, yaw=-6, roll=-20, flex=6, sh=(-16, 0)), _arm("L", 20, yaw=0, roll=-40, flex=40))
    downR = P(_body(spin=-360, turn=10, lean=8, crouch=0.45), _arm("R", 70, yaw=-30, roll=-60, flex=6), _arm("L", 30, yaw=0, roll=-40, flex=40))
    tee = _t(-360, 0.4, lean=0, pitch=6, roll=-90)
    lowV = P(_body(spin=-360, lean=16, crouch=0.6), _arm("R", 44, yaw=0, roll=-36, flex=4), _arm("L", 44, yaw=0, roll=-36, flex=4))
    highV = P(_body(spin=-360, lean=-10, crouch=0.25), _arm("R", 150, yaw=0, roll=-46, flex=4), _arm("L", 150, yaw=0, roll=-46, flex=4))
    sides = P(_body(spin=-360, lean=12, crouch=0.6), _arm("R", -4, yaw=0, roll=-44, flex=10), _arm("L", -4, yaw=0, roll=-44, flex=10))
    loop = P(_body(spin=-360, lean=16, crouch=0.7), _arm("R", 20, yaw=0, roll=-30, flex=30), _arm("L", 20, yaw=0, roll=-30, flex=30))
    cross = P(_body(spin=-360, lean=10, crouch=0.55), _arm("R", 56, yaw=34, roll=-6, flex=10), _arm("L", 56, yaw=34, roll=-6, flex=10))
    keys += [(s(15), crouch, None), (s(17), crouch, None), (s(19), whipR, "snap"), (s(21), whipR, None), (s(23), downR, None),
             (s(26), tee, None), (s(28), lowV, None), (s(30), highV, "snap"), (s(32), sides, None), (s(34), loop, None),
             (s(36), loop, None), (s(38), cross, None), (s(40), highV, None), (s(42), tee, None), (s(44), lowV, None),
             (s(46), cross, None), (s(48), tee, None), (s(50), tee, None), (s(56), STANCE().merged(Pose(Root=J(yaw=-370))), "slow")]
    return Clip("kr_m1_4", s(56), keys, delays=SOFT_DELAYS)


KRYOS = [kr_transform, kr_sheathe, kr_m1_1, kr_m1_2, kr_m1_3, kr_m1_4]
