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


def _r_wind():
    """The right arm drawn back across the body to the left, the trunk turned left: about to throw."""
    return _st(Root=J(yaw=12, pos=(0, 0, -0.12)), Torso=J(yaw=10), Chest=J(yaw=24, pitch=-4), Head=J(yaw=-20),
               Shoulder_R=J(yaw=-10), Arm_R=J(pitch=78, yaw=-62, roll=-8), Hand_R=J(flex=78))


def _r_out():
    """The right arm whipped straight out in front (a little left): the cleaver flying off on its chain."""
    return _st(Root=J(yaw=6, pos=(0, 0, -0.14)), Torso=J(yaw=6), Chest=J(yaw=12, pitch=-6), Head=J(yaw=-10),
               Shoulder_R=J(pitch=6), Arm_R=J(pitch=92, yaw=-26, roll=-6), Hand_R=J(flex=8))


def _r_sweep(k):
    """Swinging the chain round from the left across to the right, the arm out straight, the trunk turning with it."""
    return _st(Root=J(yaw=6 - 26 * k, pos=(0, 0, -0.14)), Torso=J(yaw=6 - 18 * k), Chest=J(yaw=12 - 44 * k, pitch=-4), Head=J(yaw=-10 + 22 * k),
               Shoulder_R=J(pitch=4, yaw=8 * k), Arm_R=J(pitch=90 - 6 * k, yaw=-26 + 100 * k, roll=-8 - 10 * k), Hand_R=J(flex=6))


def _r_yank():
    """The chain yanked back: the elbow pulled in hard, the fist by the shoulder."""
    return _st(Root=J(yaw=-8, pos=(0, 0, -0.12)), Chest=J(yaw=-10), Arm_R=J(pitch=58, yaw=28, roll=-24), Hand_R=J(flex=104))


def _over_up():
    """The right arm raised high and back over the shoulder: the cleaver going up over him."""
    return _st(Root=J(pitch=8, pos=(0, 0, -0.08)), Torso=J(pitch=6), Chest=J(pitch=10, yaw=-6), Head=J(pitch=10),
               Shoulder_R=J(pitch=-12), Arm_R=J(pitch=168, yaw=-8, roll=-14), Hand_R=J(flex=30))


def _over_down():
    """The arm brought down in front to the ground, bent forward: the cleaver slamming down far ahead."""
    return _st(Root=J(pitch=-14, pos=(0, 0, -0.22)), Torso=J(pitch=-14), Chest=J(pitch=-12), Head=J(pitch=20),
               Shoulder_R=J(pitch=10), Arm_R=J(pitch=56, yaw=-6, roll=-8), Hand_R=J(flex=8),
               Thigh_R=J(pitch=34, yaw=12, roll=-12), Leg_R=J(flex=54), Thigh_L=J(pitch=10, yaw=-14, roll=12), Leg_L=J(flex=30))


def _both(kind):
    """Both arms: 'wide' out to the sides, 'up' raised in a V, 'down' brought down crossing in front, 'yank' pulled
    back to the shoulders; the body with them."""
    arm = {"wide": dict(pitch=0, yaw=10, roll=-86), "up": dict(pitch=150, yaw=-10, roll=-30),
           "down": dict(pitch=62, yaw=-40, roll=-10), "yank": dict(pitch=58, yaw=28, roll=-24)}[kind]
    flex = 100 if kind == "yank" else 10
    down = 1.0 if kind == "down" else 0.0
    up = 1.0 if kind == "up" else 0.0
    return _st(Root=J(pitch=4 * up - 14 * down, yaw=0, pos=(0, 0, -0.12 - 0.12 * down)), Torso=J(pitch=4 * up - 12 * down, yaw=0),
               Chest=J(pitch=8 * up - 10 * down, yaw=0), Head=J(pitch=10 * up + 16 * down, yaw=0),
               Arm_R=J(**arm), Hand_R=J(flex=flex), Arm_L=J(pitch=arm["pitch"], yaw=-arm["yaw"], roll=-arm["roll"]), Hand_L=J(flex=flex),
               Thigh_R=J(pitch=26 + 10 * down, yaw=14, roll=-14), Leg_R=J(flex=44 + 14 * down),
               Thigh_L=J(pitch=26 + 10 * down, yaw=-14, roll=14), Leg_L=J(flex=44 + 14 * down))


def kr_m1_1():
    """14 ticks: the right cleaver thrown out in front on its chain, swung round from the left across to the right
    (= KryosM1), yanked back into the fist."""
    keys = [(0.0, STANCE(), None), (s(2.5), _r_wind(), "slow"), (s(4.5), _r_out(), "snap"), (s(6.5), _r_sweep(0.55), None),
            (s(8.5), _r_sweep(1.0), None), (s(10.5), _r_yank(), None), (s(14), STANCE(), "slow")]
    return Clip("kr_m1_1", s(14), keys, delays=SOFT_DELAYS)


def kr_m1_2():
    """14 ticks: the same with the left cleaver, from the right across to the left (mirrored)."""
    keys = [(0.0, STANCE(), None), (s(2.5), _r_wind().mirrored(), "slow"), (s(4.5), _r_out().mirrored(), "snap"),
            (s(6.5), _r_sweep(0.55).mirrored(), None), (s(8.5), _r_sweep(1.0).mirrored(), None), (s(10.5), _r_yank().mirrored(), None),
            (s(14), STANCE(), "slow")]
    return Clip("kr_m1_2", s(14), keys, delays=SOFT_DELAYS)


def kr_m1_3():
    """15 ticks: the right cleaver whirled up over his head on its chain and brought down far in front, into the
    ground; yanked back."""
    keys = [(0.0, STANCE(), None), (s(2.5), _r_wind(), "slow"), (s(5), _over_up(), None), (s(7.5), _over_down(), "snap"),
            (s(9.5), _over_down(), None), (s(11.5), _r_yank(), None), (s(15), STANCE(), "slow")]
    return Clip("kr_m1_3", s(15), keys, delays=SOFT_DELAYS)


def kr_m1_4():
    """18 ticks, the finisher: both cleavers flung out wide to the sides, raised on their chains into a V over him,
    brought down crossing in front into the ground (an X), yanked back."""
    keys = [(0.0, STANCE(), None), (s(2.5), _both("yank"), "slow"), (s(5), _both("wide"), None),
            (s(6.5), mix(_both("wide"), _both("up"), 0.5), None),
            (s(8), _both("up"), None), (s(9.5), _both("down"), "snap"), (s(11), _both("down"), None),
            (s(13), _both("yank"), None), (s(18), STANCE(), "slow")]
    return Clip("kr_m1_4", s(18), keys, delays=SOFT_DELAYS)


KRYOS = [kr_transform, kr_sheathe, kr_m1_1, kr_m1_2, kr_m1_3, kr_m1_4]
