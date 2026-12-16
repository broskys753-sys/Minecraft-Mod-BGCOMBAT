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


# ---- 1: the right cleaver raised up behind the head, hurled straight ahead on its chain (a spear of cold fire),
# yanked back
def _h1_wind():
    """Right arm up high, the elbow up, the fist behind the head; the trunk wound to the right and back."""
    return _st(Root=J(yaw=-14, pitch=4, pos=(0, -0.08, -0.08)), Torso=J(yaw=-10, pitch=4), Chest=J(yaw=-22, pitch=8), Head=J(yaw=26, pitch=4),
               Shoulder_R=J(pitch=-14, yaw=6), Arm_R=J(pitch=156, yaw=24, roll=-38), Hand_R=J(flex=104),
               Shoulder_L=J(pitch=4), Arm_L=J(pitch=48, yaw=10, roll=34), Hand_L=J(flex=30), **_legs(True, 0.2))


def _h1_throw():
    """The arm hurled straight out in front at the shoulder, the trunk whipped round to the left, a lunge forward."""
    return _st(Root=J(yaw=14, pitch=-10, pos=(0, 0.2, -0.16)), Torso=J(yaw=10, pitch=-6), Chest=J(yaw=24, pitch=-8), Head=J(yaw=-22, pitch=8),
               Shoulder_R=J(pitch=10, yaw=-10), Arm_R=J(pitch=94, yaw=-12, roll=-4), Hand_R=J(flex=4),
               Shoulder_L=J(pitch=-6), Arm_L=J(pitch=-34, yaw=8, roll=30), Hand_L=J(flex=40), **_legs(True, 0.45))


def _h1_pull():
    """The chain yanked back: the elbow driven back past the hip, the trunk turning back to the right."""
    return _st(Root=J(yaw=-10, pitch=-2, pos=(0, 0.06, -0.12)), Chest=J(yaw=-18), Head=J(yaw=14),
               Arm_R=J(pitch=-12, yaw=24, roll=-30), Hand_R=J(flex=110),
               Arm_L=J(pitch=40, yaw=-6, roll=28), Hand_L=J(flex=30), **_legs(True, 0.3))


def kr_m1_1():
    """14 ticks (= KryosM1.M1_1_R): wound up (3), hurled straight ahead (4.5), the chain taut (6), yanked back (9),
    caught (10.5)."""
    keys = [(0.0, STANCE(), None), (s(3), _h1_wind(), "slow"), (s(4.5), _h1_throw(), "snap"), (s(7), _h1_throw(), None),
            (s(9), _h1_pull(), None), (s(10.5), _h1_pull(), None), (s(14), STANCE(), "slow")]
    return Clip("kr_m1_1", s(14), keys, delays=SOFT_DELAYS)


# ---- 2: the left cleaver swung round flat and low, from behind him on the left across the front to the right
# (a sheet of cold fire over the ground), the body turning all the way with it
def _h2_wind():
    """The left arm drawn back and out behind on the left, the trunk wound to the left, crouched."""
    return _st(Root=J(yaw=24, pitch=-4, pos=(0, -0.04, -0.2)), Torso=J(yaw=14), Chest=J(yaw=28, pitch=-4), Head=J(yaw=-30),
               Shoulder_L=J(pitch=-6), Arm_L=J(pitch=-20, yaw=-36, roll=56), Hand_L=J(flex=20),
               Arm_R=J(pitch=62, yaw=-30, roll=-20), Hand_R=J(flex=70), **_legs(False, 0.55))


def _h2_sweep(k):
    """Sweeping: the left arm straight, low, carried round from the left (k 0) across the front to the right (k 1),
    the trunk turning with it."""
    return _st(Root=J(yaw=18 - 50 * k, pitch=-10, pos=(0, 0.12, -0.26)), Torso=J(yaw=10 - 22 * k, pitch=-6),
               Chest=J(yaw=20 - 56 * k, pitch=-10), Head=J(yaw=-20 + 40 * k, pitch=10),
               Shoulder_L=J(pitch=6, yaw=-8 * k), Arm_L=J(pitch=62 + 8 * k, yaw=-20 + 96 * k, roll=24 - 20 * k), Hand_L=J(flex=4),
               Arm_R=J(pitch=-20 + 10 * k, yaw=20, roll=-36), Hand_R=J(flex=40), **_legs(False, 0.6))


def kr_m1_2():
    """15 ticks (= KryosM1.M1_2_L): wound up (3), the sweep from the left (4.5) across the front (6-7.5) to the
    right (9), yanked back (10.5-12)."""
    keys = [(0.0, STANCE(), None), (s(3), _h2_wind(), "slow"), (s(4.5), _h2_sweep(0.0), "snap"), (s(6), _h2_sweep(0.45), None),
            (s(7.5), _h2_sweep(0.8), None), (s(9), _h2_sweep(1.0), None), (s(10.5), _h1_pull().mirrored(), None),
            (s(12), _h1_pull().mirrored(), None), (s(15), STANCE(), "slow")]
    return Clip("kr_m1_2", s(15), keys, delays=SOFT_DELAYS)


# ---- 3: both arms drawn back like a javelin, the right cleaver hurled straight out, then the long chain raised
# and brought down in a great arc on the right, into the ground ahead
def _h3_wind():
    """Javelin: the right fist drawn back by the shoulder, the elbow out behind, the left arm pointing ahead, leaning
    back."""
    return _st(Root=J(yaw=-20, pitch=8, pos=(0, -0.14, -0.1)), Torso=J(yaw=-10, pitch=6), Chest=J(yaw=-26, pitch=8), Head=J(yaw=30),
               Shoulder_R=J(pitch=-8, yaw=12), Arm_R=J(pitch=72, yaw=56, roll=-44), Hand_R=J(flex=118),
               Arm_L=J(pitch=88, yaw=12, roll=10), Hand_L=J(flex=10), **_legs(True, 0.3))


def _h3_up():
    """The straight arm raised high over the right shoulder: the chain lifted up in an arc, leaning back."""
    return _st(Root=J(yaw=4, pitch=6, pos=(0, 0.1, -0.1)), Torso=J(pitch=4), Chest=J(yaw=-6, pitch=10), Head=J(pitch=-6),
               Shoulder_R=J(pitch=-16), Arm_R=J(pitch=164, yaw=10, roll=-30), Hand_R=J(flex=6),
               Arm_L=J(pitch=-20, yaw=10, roll=30), Hand_L=J(flex=40), **_legs(True, 0.35))


def _h3_down():
    """Brought down hard across in front to the left, bent over, crouched: the cleaver crashing into the ground."""
    return _st(Root=J(yaw=16, pitch=-18, pos=(0, 0.22, -0.3)), Torso=J(yaw=8, pitch=-14), Chest=J(yaw=18, pitch=-14), Head=J(pitch=24, yaw=-10),
               Shoulder_R=J(pitch=10, yaw=-10), Arm_R=J(pitch=48, yaw=-46, roll=-6), Hand_R=J(flex=6),
               Arm_L=J(pitch=-30, yaw=10, roll=34), Hand_L=J(flex=40), **_legs(True, 0.75))


def kr_m1_3():
    """16 ticks (= KryosM1.M1_3_R): javelin (3), hurled (4.5-5.5), raised (7), down (9.5), in the ground (11),
    yanked back (12.5)."""
    keys = [(0.0, STANCE(), None), (s(3), _h3_wind(), "slow"), (s(4.5), _h1_throw(), "snap"), (s(5.5), _h1_throw(), None),
            (s(7.2), _h3_up(), None), (s(9.5), _h3_down(), "snap"), (s(11), _h3_down(), None), (s(12.8), _h1_pull(), None),
            (s(16), STANCE(), "slow")]
    return Clip("kr_m1_3", s(16), keys, delays=SOFT_DELAYS)


# ---- 4, the finisher: crouched, both cleavers whirled up behind and over him, down in front and flung out wide to
# the sides, raised into a V and brought down crossing into the ground ahead (an X)
def _both(arm, flex=10, root=None, torso=None, chest=None, head=None, crouch=0.4):
    pose = dict(Arm_R=J(**arm), Hand_R=J(flex=flex),
                Arm_L=J(pitch=arm.get("pitch", 0), yaw=-arm.get("yaw", 0), roll=-arm.get("roll", 0)), Hand_L=J(flex=flex))
    pose.update(Root=root or J(), Torso=torso or J(), Chest=chest or J(), Head=head or J())
    pose.update(Thigh_R=J(pitch=22 + 26 * crouch, yaw=14, roll=-16), Leg_R=J(flex=30 + 50 * crouch),
                Thigh_L=J(pitch=22 + 26 * crouch, yaw=-14, roll=16), Leg_L=J(flex=30 + 50 * crouch))
    return _st(**pose)


def _f_crouch():
    return _both(dict(pitch=-28, yaw=-6, roll=-22), 30, J(pitch=-14, pos=(0, 0.04, -0.34)), J(pitch=-14), J(pitch=-10), J(pitch=22), 0.95)


def _f_up():
    return _both(dict(pitch=176, yaw=4, roll=-14), 8, J(pitch=8, pos=(0, -0.04, -0.02)), J(pitch=6), J(pitch=12), J(pitch=-14), 0.1)


def _f_front():
    return _both(dict(pitch=86, yaw=-14, roll=-10), 6, J(pitch=-6, pos=(0, 0.1, -0.14)), J(pitch=-6), J(pitch=-4), J(pitch=6), 0.45)


def _f_wide():
    return _both(dict(pitch=10, yaw=6, roll=-88), 4, J(pos=(0, 0, -0.18)), J(), J(pitch=4), J(pitch=2), 0.5)


def _f_v():
    return _both(dict(pitch=140, yaw=8, roll=-44), 6, J(pitch=6, pos=(0, -0.04, -0.06)), J(pitch=4), J(pitch=12), J(pitch=-10), 0.2)


def _f_slam():
    return _both(dict(pitch=46, yaw=-34, roll=-6), 6, J(pitch=-20, pos=(0, 0.2, -0.36)), J(pitch=-16), J(pitch=-12), J(pitch=26), 0.9)


def kr_m1_4():
    """20 ticks (= KryosM1.M1_4_R/L): crouched (3), whirled up behind and over (5.5), down in front (7.5), flung out
    wide (10), raised into a V (11.5), brought down crossing into the ground (13), yanked back (16)."""
    keys = [(0.0, STANCE(), None), (s(3), _f_crouch(), "slow"), (s(5.5), _f_up(), None), (s(7.5), _f_front(), "snap"),
            (s(10), _f_wide(), None), (s(11.5), _f_v(), None), (s(13), _f_slam(), "snap"), (s(14.5), _f_slam(), None),
            (s(16), _h1_pull().merged(Pose(Arm_L=_h1_pull().mirrored()["Arm_L"], Hand_L=_h1_pull().mirrored()["Hand_L"])), None), (s(20), STANCE(), "slow")]
    return Clip("kr_m1_4", s(20), keys, delays=SOFT_DELAYS)


KRYOS = [kr_transform, kr_sheathe, kr_m1_1, kr_m1_2, kr_m1_3, kr_m1_4]
