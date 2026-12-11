"""Malakor - the poison kama fighter: transformation (the two kama pulled off the back, spun while the poison
covers them), its idle / walk / run, the four kama M1s, the forward dash with arms crossed and its closing X cut.

Conventions (anims_bl): Arm pitch 90 = straight forward, yaw - = out to the right (Arm_R) / + across to the left;
Arm_L mirrored. BODY lean + = forward. The kama follow the hands (Tool_*), drawn by KamaRenderer.
"""
import math
from author import Pose, J, Clip
from anims_m1 import RELAXED, SOFT_DELAYS
from anims_bl import BODY, SLASH_DELAYS, s


def mix(a, b, k):
    """Linear blend of two poses (every channel)."""
    p = Pose()
    for j in set(a) | set(b):
        ca, cb = a.get(j, {}), b.get(j, {})
        p[j] = {c: ca.get(c, 0.0) * (1 - k) + cb.get(c, 0.0) * k for c in set(ca) | set(cb)}
    return p


def KAMA_ARMS(spread=0.0, lift=0.0, flex=0.0):
    """Both kama held a little forward and out to the sides, points down."""
    return Pose(Shoulder_R=J(pitch=-4 + lift * 0.3, yaw=-4), Arm_R=J(pitch=28 + lift, yaw=-26 - spread, roll=-12), Hand_R=J(flex=46 + flex),
                Tool_R=J(pitch=-10),
                Shoulder_L=J(pitch=-4 + lift * 0.3, yaw=4), Arm_L=J(pitch=28 + lift, yaw=26 + spread, roll=12), Hand_L=J(flex=46 + flex),
                Tool_L=J(pitch=-10))


def MK_STANCE(sway=0.0):
    """Hunched forward, knees bent, kama out in front at the sides: ready to pounce. Symmetric."""
    body = Pose(Root=J(pitch=-6 - sway * 0.4, pos=(0, 0, -0.09)),
                Torso=J(pitch=-12 - sway), Chest=J(pitch=-12 - sway * 0.6), Head=J(pitch=20 + sway * 1.2),
                Thigh_R=J(pitch=26, yaw=10, roll=-10), Leg_R=J(flex=46), Thigh_L=J(pitch=26, yaw=-10, roll=10), Leg_L=J(flex=46))
    return body.merged(KAMA_ARMS())


def mk_at(body, arms):
    return MK_STANCE().merged(body).merged(arms)


def GRAB():
    """Both hands up behind the shoulders, closed on the kama handles on the back."""
    return RELAXED().merged(Pose(
        Torso=J(pitch=-4), Chest=J(pitch=-8), Head=J(pitch=6),
        Shoulder_R=J(pitch=-10, yaw=-6), Arm_R=J(pitch=168, yaw=-14, roll=-10), Hand_R=J(flex=124), Tool_R=J(pitch=0),
        Shoulder_L=J(pitch=-10, yaw=6), Arm_L=J(pitch=168, yaw=14, roll=10), Hand_L=J(flex=124), Tool_L=J(pitch=0),
        Thigh_R=J(pitch=10, yaw=8, roll=-6), Leg_R=J(flex=18), Thigh_L=J(pitch=10, yaw=-8, roll=6), Leg_L=J(flex=18)))


def SIDES():
    """Arms flung out to the sides, kama spinning in the hands, the body sinking into the hunch."""
    p = MK_STANCE().merged(Pose(
        Root=J(pitch=-3, pos=(0, 0, -0.06)), Torso=J(pitch=-6), Chest=J(pitch=-6), Head=J(pitch=10),
        Shoulder_R=J(pitch=-6, yaw=-6), Arm_R=J(pitch=86, yaw=-84, roll=-6), Hand_R=J(flex=16),
        Shoulder_L=J(pitch=-6, yaw=6), Arm_L=J(pitch=86, yaw=84, roll=6), Hand_L=J(flex=16)))
    return p


T_GRAB = 8      # ticks: phase 1 (0.4 s) ends, the kama are in the hands
T_DONE = 38     # 1.9 s: phase 2 as long as before (30 ticks)


def mk_transform():
    """38 ticks. Phase 1 (0 -> 8, linear, 0.4 s): both hands reach behind the shoulders and close on the kama. Phase 2
    (8 -> 38, ease-out): the arms swing out to the sides while the kama spin (KamaRenderer: mirror-wise, the right
    clockwise and the left anticlockwise, same speed) and the black filaments run over them, ending right in the
    post-transformation stance (the first frame of mk_idle)."""
    keys = []
    a, b = RELAXED(), GRAB()
    for tk in range(0, T_GRAB + 1, 2):
        keys.append((s(tk), mix(a, b, tk / T_GRAB), None))
    keys += [(s(T_GRAB + 12), SIDES(), "snap"), (s(T_GRAB + 22), mix(SIDES(), MK_STANCE(), 0.85), None), (s(T_DONE), MK_STANCE(), None)]
    return Clip("mk_transform", s(T_DONE), keys, delays=SOFT_DELAYS)


def mk_sheathe():
    """24 ticks: the kama put back on the back (the hands behind the shoulders at t12), arms down."""
    keys = [(0.0, MK_STANCE(), None), (s(12), GRAB(), "slow"), (s(16), mix(GRAB(), RELAXED(), 0.45), None), (s(24), RELAXED(), None)]
    return Clip("mk_sheathe", s(24), keys, delays=SOFT_DELAYS)


def _shiver(i):
    """A small irregular shake (deterministic), degrees."""
    return math.sin(i * 2.7) * 0.6 + math.sin(i * 5.3 + 1.0) * 0.4


def mk_idle():
    """2 s loop: hunched, the trunk rocking slowly forward and back, shivering all the time as if cold."""
    keys = []
    n = 40
    for i in range(0, n + 1):
        sway = 2.6 * math.sin(2 * math.pi * i / n)
        sh = _shiver(i % n) if i < n else _shiver(0)
        p = MK_STANCE(sway).plus(Pose(
            Chest=J(roll=sh * 0.6, yaw=sh * 0.4), Head=J(roll=-sh * 0.5),
            Shoulder_R=J(pitch=sh * 0.8), Shoulder_L=J(pitch=-sh * 0.8),
            Arm_R=J(yaw=sh * 0.7), Arm_L=J(yaw=sh * 0.7), Hand_R=J(flex=sh), Hand_L=J(flex=-sh)))
        keys.append((s(i), p, None))
    return Clip("mk_idle", s(n), keys, loop=True)


def _gait_half(poses):
    half = poses[-1][0]
    keys = [(t, p, None) for t, p in poses[:-1]]
    keys += [(t + half, p.mirrored(), None) for t, p in poses[:-1]]
    keys.append((2 * half, poses[0][1], None))
    return keys, 2 * half


def _kama_swing(swing, k):
    """The kama arms kept out in front at the sides while moving, a little counter-swing."""
    return dict(Shoulder_R=J(pitch=-swing * 2 * k), Arm_R=J(pitch=30 - swing * 10 * k, yaw=-26, roll=-12), Hand_R=J(flex=48 + swing * 6 * k),
                Tool_R=J(pitch=-10),
                Shoulder_L=J(pitch=swing * 2 * k), Arm_L=J(pitch=30 + swing * 10 * k, yaw=26, roll=12), Hand_L=J(flex=48 - swing * 6 * k),
                Tool_L=J(pitch=-10))


def mk_walk():
    def pose(rt, rf, lt, lf, z, swing, pelvis, roll):
        return Pose(Root=J(yaw=pelvis, roll=roll, pos=(0, 0, z - 0.04)),
                    Torso=J(pitch=-10, yaw=-pelvis * 0.5), Chest=J(pitch=-10, yaw=-pelvis * 0.9), Head=J(pitch=18, yaw=pelvis * 0.4),
                    Thigh_R=J(pitch=rt + 6, roll=-2), Leg_R=J(flex=rf + 10), Thigh_L=J(pitch=lt + 6, roll=2), Leg_L=J(flex=lf + 10),
                    **_kama_swing(swing, 0.6))
    poses = [(0.0, pose(27, 5, -17, 20, 0.0, 1.0, 6, 0)), (0.1, pose(19, 22, -13, 44, -0.035, 0.7, 4, -2)),
             (0.2, pose(3, 10, 8, 68, -0.012, 0.0, 0, -1)), (0.3, pose(-12, 8, 24, 38, 0.012, -0.7, -4, 1)),
             (0.4, pose(-17, 20, 27, 5, 0.0, -1.0, -6, 0))]
    keys, length = _gait_half(poses)
    return Clip("mk_walk", length, keys, loop=True)


def mk_run():
    """Epic Fight-like run, the trunk low and forward, both kama held out in front at the sides."""
    def pose(rt, rf, lt, lf, z, swing, pelvis):
        return Pose(Root=J(yaw=pelvis, pos=(0, 0.02, z - 0.03)),
                    Torso=J(pitch=-18, yaw=-pelvis * 0.6), Chest=J(pitch=-10, yaw=-pelvis * 1.1), Head=J(pitch=24, yaw=pelvis * 0.5),
                    Thigh_R=J(pitch=rt, roll=-1), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, roll=1), Leg_L=J(flex=lf),
                    **_kama_swing(swing, 1.0))
    poses = [(0.0, pose(40, 18, -30, 42, -0.01, 1.0, 9)), (0.0667, pose(24, 42, -18, 86, -0.065, 0.7, 6)),
             (0.1333, pose(-6, 22, 30, 112, -0.02, 0.0, 0)), (0.2, pose(-28, 30, 56, 72, 0.035, -0.8, -7)),
             (0.2667, pose(-30, 42, 40, 18, -0.01, -1.0, -9))]
    keys, length = _gait_half(poses)
    return Clip("mk_run", length, keys, loop=True)


# ============================================================================ M1s (impact = the tick before the
# server's hit window opens: config mkM1Startup = impact + 1)
def mk_m1_1():
    """13 ticks, right kama: high on the right -> diagonally down across to low left (impact t4)."""
    wind = mk_at(BODY(turn=-26, lean=2, crouch=0.12, shift=0.04), Pose(Shoulder_R=J(pitch=-14, yaw=-10), Arm_R=J(pitch=156, yaw=-40, roll=-20),
                                                                       Hand_R=J(flex=64), Tool_R=J(pitch=10)))
    hit = mk_at(BODY(turn=24, lean=14, crouch=0.16, shift=-0.04, step=0.16), Pose(Shoulder_R=J(pitch=4, yaw=10), Arm_R=J(pitch=54, yaw=42, roll=-6),
                                                                                    Hand_R=J(flex=12), Tool_R=J(pitch=-20)))
    foll = mk_at(BODY(turn=32, lean=16, crouch=0.17, shift=-0.05, step=0.18), Pose(Arm_R=J(pitch=28, yaw=58, roll=0), Hand_R=J(flex=20), Tool_R=J(pitch=-24)))
    keys = [(0.0, MK_STANCE(), None), (s(2), wind, "slow"), (s(4), hit, "snap"), (s(7), foll, None), (s(13), MK_STANCE(), None)]
    return Clip("mk_m1_1", s(13), keys, delays=SLASH_DELAYS)


def mk_m1_2():
    """13 ticks, left kama: the mirror cut, high left -> low right (impact t4)."""
    c = mk_m1_1()
    return Clip("mk_m1_2", c.length, [(t, p.mirrored(), sh) for t, p, sh in c.keys], delays=SLASH_DELAYS)


def mk_m1_3():
    """12 ticks, right kama: from low behind, a fast near-vertical cut upward (impact t3)."""
    wind = mk_at(BODY(turn=-14, lean=22, crouch=0.24, shift=0.05), Pose(Shoulder_R=J(pitch=8), Arm_R=J(pitch=-28, yaw=-12, roll=-10),
                                                                        Hand_R=J(flex=14), Tool_R=J(pitch=-30)))
    hit = mk_at(BODY(turn=8, lean=-6, crouch=0.06, shift=0.0, step=0.14), Pose(Shoulder_R=J(pitch=-16), Arm_R=J(pitch=150, yaw=6, roll=-6),
                                                                                 Hand_R=J(flex=16), Tool_R=J(pitch=20)))
    foll = mk_at(BODY(turn=10, lean=-8, crouch=0.06, step=0.15), Pose(Arm_R=J(pitch=172, yaw=8, roll=-4), Hand_R=J(flex=30), Tool_R=J(pitch=24)))
    keys = [(0.0, MK_STANCE(), None), (s(2), wind, "slow"), (s(3), hit, "snap"), (s(6), foll, None), (s(12), MK_STANCE(), None)]
    return Clip("mk_m1_3", s(12), keys, delays=SLASH_DELAYS)


def mk_m1_4():
    """19 ticks, right kama: a flat cut at head height from the left out to the right (impact t5) - the finisher."""
    wind = mk_at(BODY(turn=36, lean=4, crouch=0.13, shift=-0.04), Pose(Shoulder_R=J(pitch=-8, yaw=12), Arm_R=J(pitch=96, yaw=78, roll=-30),
                                                                       Hand_R=J(flex=58), Tool_R=J(pitch=0)))
    hit = mk_at(BODY(turn=-34, lean=8, crouch=0.15, shift=0.05, step=0.2), Pose(Shoulder_R=J(pitch=-8, yaw=-10), Arm_R=J(pitch=98, yaw=-58, roll=-30),
                                                                                  Hand_R=J(flex=6), Tool_R=J(pitch=0)))
    foll = mk_at(BODY(turn=-48, lean=10, crouch=0.16, shift=0.06, step=0.22), Pose(Arm_R=J(pitch=92, yaw=-92, roll=-28), Hand_R=J(flex=14)))
    keys = [(0.0, MK_STANCE(), None), (s(3), wind, "slow"), (s(5), hit, "snap"), (s(9), foll, None), (s(13), foll, None),
            (s(19), MK_STANCE(), None)]
    return Clip("mk_m1_4", s(19), keys, delays=SLASH_DELAYS)


# ============================================================================ forward dash and its X cut
def _crossed(k=0.0):
    """Arms crossed in front of the chest in an X, kama gripped, the back bent far forward like an animal."""
    return mk_at(BODY(lean=34 + k, crouch=0.24, step=0.24), Pose(
        Head=J(pitch=34),
        Shoulder_R=J(pitch=-6, yaw=10), Arm_R=J(pitch=82 + k, yaw=42, roll=-20), Hand_R=J(flex=74), Tool_R=J(pitch=0),
        Shoulder_L=J(pitch=-6, yaw=-10), Arm_L=J(pitch=90 + k, yaw=-42, roll=20), Hand_L=J(flex=70), Tool_L=J(pitch=0),
        Thigh_R=J(pitch=50, roll=-6), Leg_R=J(flex=74), Thigh_L=J(pitch=-12, roll=6), Leg_L=J(flex=48)))


def mk_dash():
    """14 ticks: the rush, low and crossed."""
    keys = [(0.0, MK_STANCE(), None), (s(2), _crossed(0), "snap"), (s(6), _crossed(3), None), (s(10), _crossed(1), None),
            (s(14), _crossed(2), None)]
    return Clip("mk_dash", s(14), keys, delays=SOFT_DELAYS)


def mk_dash_x():
    """12 ticks: from crossed high, both kama cut down and out at once tracing an X (impact t3)."""
    high = mk_at(BODY(lean=18, crouch=0.18, step=0.2), Pose(
        Shoulder_R=J(pitch=-14, yaw=8), Arm_R=J(pitch=136, yaw=36, roll=-16), Hand_R=J(flex=50), Tool_R=J(pitch=10),
        Shoulder_L=J(pitch=-14, yaw=-8), Arm_L=J(pitch=136, yaw=-36, roll=16), Hand_L=J(flex=50), Tool_L=J(pitch=10)))
    cut = mk_at(BODY(lean=30, crouch=0.26, step=0.3), Pose(
        Shoulder_R=J(pitch=6, yaw=-6), Arm_R=J(pitch=34, yaw=-62, roll=-14), Hand_R=J(flex=8), Tool_R=J(pitch=-20),
        Shoulder_L=J(pitch=6, yaw=6), Arm_L=J(pitch=34, yaw=62, roll=14), Hand_L=J(flex=8), Tool_L=J(pitch=-20)))
    foll = mk_at(BODY(lean=32, crouch=0.27, step=0.3), Pose(Arm_R=J(pitch=16, yaw=-74, roll=-12), Hand_R=J(flex=16),
                                                            Arm_L=J(pitch=16, yaw=74, roll=12), Hand_L=J(flex=16)))
    keys = [(0.0, _crossed(2), None), (s(1.5), high, "slow"), (s(3), cut, "snap"), (s(6), foll, None), (s(12), MK_STANCE(), None)]
    return Clip("mk_dash_x", s(12), keys, delays=SLASH_DELAYS)


MALAKOR = [mk_transform, mk_sheathe, mk_m1_1, mk_m1_2, mk_m1_3, mk_m1_4, mk_dash, mk_dash_x]
MALAKOR_LOCOMOTION = [mk_idle, mk_walk, mk_run]
