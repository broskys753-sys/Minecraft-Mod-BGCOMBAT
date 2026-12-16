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
    """12 ticks, right kama: from low behind on the right, one fast cut up at a slant across to high on the left,
    the point turned up along the cut (impact t3)."""
    wind = mk_at(BODY(turn=-22, lean=22, crouch=0.24, shift=0.05), Pose(Shoulder_R=J(pitch=8, yaw=-6), Arm_R=J(pitch=-20, yaw=-38, roll=-14),
                                                                        Hand_R=J(flex=10), Tool_R=J(pitch=-10, roll=25)))
    hit = mk_at(BODY(turn=18, lean=-4, crouch=0.07, shift=-0.02, step=0.14), Pose(Shoulder_R=J(pitch=-16, yaw=8), Arm_R=J(pitch=142, yaw=34, roll=-8),
                                                                                   Hand_R=J(flex=8), Tool_R=J(pitch=40, roll=25)))
    foll = mk_at(BODY(turn=24, lean=-6, crouch=0.07, step=0.15), Pose(Arm_R=J(pitch=160, yaw=44, roll=-6), Hand_R=J(flex=14), Tool_R=J(pitch=44, roll=25)))
    keys = [(0.0, MK_STANCE(), None), (s(2), wind, "slow"), (s(3), hit, "snap"), (s(6), foll, None), (s(12), MK_STANCE(), None)]
    return Clip("mk_m1_3", s(12), keys, delays=SLASH_DELAYS)


def mk_m1_4():
    """19 ticks, right kama laid flat (the handle out of the fist along the forearm, the blade horizontal with its
    point out to the right): the arm swings from far left, across at head height, out to the far right and stays
    there to the end (impact t5) - the finisher."""
    flat = J(pitch=-105, yaw=0, roll=-90)   # the kama turned 90 deg: blade flat, point to the right
    wind = mk_at(BODY(turn=36, lean=4, crouch=0.13, shift=-0.04), Pose(Shoulder_R=J(pitch=-8, yaw=12), Arm_R=J(pitch=92, yaw=70, roll=-30),
                                                                       Hand_R=J(flex=10), Tool_R=flat))
    hit = mk_at(BODY(turn=-34, lean=8, crouch=0.15, shift=0.05, step=0.2), Pose(Shoulder_R=J(pitch=-8, yaw=-6), Arm_R=J(pitch=94, yaw=18, roll=-30),
                                                                                  Hand_R=J(flex=10), Tool_R=flat))
    foll = mk_at(BODY(turn=-40, lean=10, crouch=0.16, shift=0.06, step=0.22), Pose(Shoulder_R=J(pitch=-8, yaw=-12), Arm_R=J(pitch=92, yaw=-6, roll=-30),
                                                                                     Hand_R=J(flex=10), Tool_R=flat))
    end = mk_at(BODY(turn=-24, lean=8, crouch=0.15, shift=0.04, step=0.16), Pose(Shoulder_R=J(pitch=-6, yaw=-10), Arm_R=J(pitch=88, yaw=-24, roll=-28),
                                                                                   Hand_R=J(flex=12), Tool_R=flat))
    keys = [(0.0, MK_STANCE(), None), (s(3), wind, "slow"), (s(5), hit, "snap"), (s(9), foll, None), (s(13), foll, None),
            (s(19), end, None)]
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


# ============================================================================ block: arms crossed, right in front
def MK_BLOCK(push=0.0):
    """The parry: the two forearms crossed in an X in front of the face, the right one in front of the left, both
    kama gripped with the blades out to the sides; hunched low behind them. push 0..1: rocked back by a hit."""
    return MK_STANCE().merged(Pose(
        Root=J(pitch=-4 + push * 4, pos=(0, -0.02 - push * 0.05, -0.08 - push * 0.04)),
        Torso=J(pitch=-10 + push * 8), Chest=J(pitch=-10 + push * 6), Head=J(pitch=18 - push * 6),
        Shoulder_R=J(pitch=8, yaw=10), Arm_R=J(pitch=95 - push * 8, yaw=70, roll=0), Hand_R=J(flex=32 + push * 10), Tool_R=J(pitch=-20),
        Shoulder_L=J(pitch=0, yaw=-6), Arm_L=J(pitch=90 - push * 8, yaw=-84, roll=20), Hand_L=J(flex=40 + push * 10), Tool_L=J(pitch=-20)))


def mk_block_start():
    keys = [(0.00, MK_STANCE(), None), (0.12, MK_BLOCK(-0.1), "snap"), (0.20, MK_BLOCK(), None)]
    return Clip("mk_block_start", 0.20, keys, delays=SOFT_DELAYS)


def mk_block_hold():
    a, b = MK_BLOCK(), MK_BLOCK(0.12)
    keys = [(0.00, a, None), (0.6, b, None), (1.2, a, None)]
    return Clip("mk_block_hold", 1.2, keys, loop=True)


def mk_block_impact():
    keys = [(0.00, MK_BLOCK(), None), (0.06, MK_BLOCK(1.0), "snap"), (0.18, MK_BLOCK(0.6), None), (0.35, MK_BLOCK(), None)]
    return Clip("mk_block_impact", 0.35, keys, delays=SOFT_DELAYS)


# ============================================================================ ability 1 - the eye gouge (Z)
# Timings shared with MkStrikeSystem (server): cut 1 hits at S1_HIT1; cut 2 hits S1_HIT2 ticks after the first
# teleport; on the shoulders the kama gouge at S1_GOUGE, the 180 deg turn takes S1_SPIN ticks, the fall S1_FALL.
S1_HIT1, S1_HIT2, S1_GOUGE, S1_SPIN, S1_FALL = 6, 6, 4, 12, 10
# The final (the move would kill): behind it again, held S1_F_HOLD ticks in the crossed pose, the two flat cuts land at
# S1_F_CUT (head and pelvis), then one turn of both kama back into the stance by S1_F_END.
S1_F_HOLD, S1_F_CUT, S1_F_END = 6, 8, 18
# 0.39: after the two cuts he comes out of the smoke behind it and kicks it (K_KICK, back in the stance by K_END):
# it is thrown 4 blocks and goes down. The final (= MkStrikeSystem FK_*): the kick (FK_KICK) sends it rolling slowly
# 2 blocks (mk_s1_rolled), he walks up to it (FK_WALK0-FK_WALK1), steps on it (FK_STEP: it stops, on its back),
# raises the right kama back twirling it, stabs the head (FK_HEAD, 2 ticks of hit-lag), tears it off (FK_RIP),
# flings it away (FK_FLING), takes the foot off (FK_OFF), the stance (FK_END).
K_KICK, K_END = 4, 14
FK_KICK, FK_WALK0, FK_WALK1, FK_STEP, FK_HEAD, FK_RIP, FK_FLING, FK_OFF, FK_END = 4, 12, 40, 42, 56, 59, 68, 72, 82
MOUNT_DROP = -0.62          # hips lowered to sit (entity placed on the victim's neck, MkStrikeSystem)


def mk_s1_cut1():
    """13 ticks, left kama: raised above the left shoulder (t1.5), then one cut down at a slant close to the
    vertical, across the front to low right, at an even speed (linear): the whole cut takes 0.3 s (impact t6)."""
    wind = mk_at(BODY(turn=22, lean=-4, crouch=0.10, shift=-0.04), Pose(Shoulder_L=J(pitch=-16, yaw=6), Arm_L=J(pitch=172, yaw=16, roll=14),
                                                                        Hand_L=J(flex=56), Tool_L=J(pitch=14)))
    hit = mk_at(BODY(turn=-16, lean=20, crouch=0.18, shift=0.04, step=0.2), Pose(Shoulder_L=J(pitch=6, yaw=-6), Arm_L=J(pitch=46, yaw=-20, roll=8),
                                                                                  Hand_L=J(flex=10), Tool_L=J(pitch=-22)))
    foll = mk_at(BODY(turn=-22, lean=24, crouch=0.2, shift=0.05, step=0.22), Pose(Arm_L=J(pitch=14, yaw=-32, roll=6), Hand_L=J(flex=18), Tool_L=J(pitch=-26)))
    keys = [(0.0, MK_STANCE(), None), (s(1.5), wind, "slow"), (s(S1_HIT1), hit, "linear"), (s(8), foll, None), (s(13), MK_STANCE(), None)]
    return Clip("mk_s1_cut1", s(13), keys, delays=SLASH_DELAYS)


def mk_s1_cut2():
    """15 ticks, right kama laid flat: from across on the left, one flat cut at chest height out to the right, a
    little slower than before (wind t3, impact t6)."""
    flat = J(pitch=-105, yaw=0, roll=-90)
    wind = mk_at(BODY(turn=34, lean=6, crouch=0.14, shift=-0.04), Pose(Shoulder_R=J(pitch=-8, yaw=12), Arm_R=J(pitch=84, yaw=70, roll=-30),
                                                                       Hand_R=J(flex=10), Tool_R=flat))
    hit = mk_at(BODY(turn=-30, lean=10, crouch=0.16, shift=0.05, step=0.2), Pose(Shoulder_R=J(pitch=-8, yaw=-6), Arm_R=J(pitch=86, yaw=16, roll=-30),
                                                                                  Hand_R=J(flex=10), Tool_R=flat))
    foll = mk_at(BODY(turn=-38, lean=12, crouch=0.17, shift=0.06, step=0.22), Pose(Arm_R=J(pitch=84, yaw=-8, roll=-30), Hand_R=J(flex=12), Tool_R=flat))
    keys = [(0.0, MK_STANCE(), None), (s(3), wind, "slow"), (s(S1_HIT2), hit, None), (s(9), foll, None), (s(15), MK_STANCE(), None)]
    return Clip("mk_s1_cut2", s(15), keys, delays=SLASH_DELAYS)


# ---------------------------------------------------------------------------- the final
# Gripped at the end of the handle, the handle in line with the forearm, the blade flat with its point out to its own
# side (right kama -> right, left kama -> left).
_F_TOOL_R = dict(pitch=-90, yaw=0, roll=-90)
_F_TOOL_L = dict(pitch=-90, yaw=0, roll=90)


def F_CROSSED(tension=0.0):
    """Behind it: both arms out forward and crossed (the right over the left) at the height of its neck, each kama
    held by the end of its handle with its point out to its own side. tension 0..1: the cross pulled a little tighter."""
    return mk_at(BODY(turn=0, lean=8, crouch=0.14), Pose(
        Shoulder_R=J(pitch=-6, yaw=10), Arm_R=J(pitch=98, yaw=38 + 8 * tension, roll=-10), Hand_R=J(flex=6), Tool_R=J(**_F_TOOL_R),
        Shoulder_L=J(pitch=-6, yaw=-10), Arm_L=J(pitch=92, yaw=-38 - 8 * tension, roll=10), Hand_L=J(flex=6), Tool_L=J(**_F_TOOL_L)))


def F_CUT(follow=0.0):
    """The cut done: the two arms swept open outward, level, at the same height - one scissor cut through the neck."""
    return mk_at(BODY(turn=0, lean=10, crouch=0.16, step=0.08), Pose(
        Shoulder_R=J(pitch=-6, yaw=-8), Arm_R=J(pitch=96, yaw=-72 - 8 * follow, roll=-10), Hand_R=J(flex=6), Tool_R=J(**_F_TOOL_R),
        Shoulder_L=J(pitch=-6, yaw=8), Arm_L=J(pitch=96, yaw=72 + 8 * follow, roll=10), Hand_L=J(flex=6), Tool_L=J(**_F_TOOL_L)))


def _twirl(pose, turn):
    """The kama turning in the hands: 'turn' degrees on top of where they are, both the same way (mirrored)."""
    p = Pose()
    for j in pose:
        p[j] = dict(pose[j])
    for t in ("Tool_R", "Tool_L"):
        p[t] = dict(p.get(t, {}))
        p[t]["pitch"] = p[t].get("pitch", 0.0) - turn
    return p


def _kick(k):
    """The kick from behind: k 0 = ready, 0.5 = the knee drawn up, 1 = the leg driven straight out (a push kick),
    leaning back a little, the kama out at his sides."""
    chamber = min(1.0, k * 2.0)
    out = max(0.0, k * 2.0 - 1.0)
    p = MK_STANCE().merged(Pose(Thigh_R=J(pitch=10 + 70 * chamber + 8 * out, yaw=4, roll=-6), Leg_R=J(flex=20 + 90 * chamber - 105 * out),
                                Thigh_L=J(pitch=8, yaw=-10, roll=8), Leg_L=J(flex=22 + 6 * chamber)))
    return _root(p, pitch=4 + 10 * out + 4 * chamber)


def mk_s1_kick():
    """K_END ticks: out of the smoke behind it, the knee drawn up, the kick (K_KICK), the leg back down, the stance."""
    keys = [(0.0, _kick(0.0), None), (s(2), _kick(0.5), None), (s(K_KICK), _kick(1.0), "snap"), (s(K_KICK + 2), _kick(1.0), None),
            (s(K_KICK + 5), _kick(0.45), None), (s(K_END), MK_STANCE(), "slow")]
    return Clip("mk_s1_kick", s(K_END), keys, delays=SOFT_DELAYS)


def _foot_on(p):
    """The right foot raised forward onto the one lying there."""
    return p.merged(Pose(Thigh_R=J(pitch=58, yaw=-14, roll=-6), Leg_R=J(flex=62)))


def mk_s1_final():
    """FK_END ticks, the final of the eye gouge (= MkStrikeSystem FK_*): the kick from behind (FK_KICK), a slow
    heavy walk up to it rolling away (FK_WALK0-FK_WALK1; the server moves him), the foot down on it (FK_STEP); the right
    arm raised back high while the kama twirls (ClientMkStrike.twirl), bent forward and down into its head (FK_HEAD),
    held 2 ticks (hit-lag), the head torn off on the point (FK_RIP) and held up, a snap of the arm that flings it
    (FK_FLING), the foot off it (FK_OFF), back into the stance."""
    import math
    keys = [(0.0, _kick(0.0), None), (s(2), _kick(0.5), None), (s(FK_KICK), _kick(1.0), "snap"), (s(FK_KICK + 2), _kick(1.0), None),
            (s(FK_KICK + 5), _kick(0.4), None), (s(FK_WALK0), MK_STANCE(), "slow")]
    tk = FK_WALK0 + 1
    while tk <= FK_WALK1 - 1:
        ph = (tk - FK_WALK0) * 2 * math.pi / 14.0
        p = MK_STANCE().merged(_walk_legs(ph)).merged(Pose(Torso=J(pitch=-6, yaw=4 * math.sin(ph)), Head=J(pitch=10)))
        keys.append((s(tk), p, None))
        tk += 1
    keys.append((s(FK_WALK1), MK_STANCE(), None))
    keys.append((s(FK_STEP), _foot_on(MK_STANCE().merged(Pose(Root=J(pos=(0, 0, -0.04))))), "snap"))
    keys.append((s(FK_STEP + 3), _foot_on(S3_KEY("side", _s3_body(yaw=-8, step=0.3, lean=-4, chest_yaw=-8))), "slow"))
    keys.append((s(FK_HEAD - 2), _foot_on(S3_KEY("up", _s3_body(yaw=-14, step=0.3, lean=4, chest_yaw=-12))), "slow"))
    keys.append((s(FK_HEAD - 0.8), _foot_on(S3_KEY("down", _s3_body(yaw=-2, step=0.3, lean=-18, crouch=0.14))), "snap"))
    head = _foot_on(S3_KEY("stab", _s3_body(yaw=4, step=0.3, lean=-34, crouch=0.22, chest_yaw=6)))
    keys.append((s(FK_HEAD), head, None))
    keys.append((s(FK_HEAD + 2), head, None))   # the hit-lag
    keys.append((s(FK_RIP + 1), _foot_on(S3_KEY("pull", _s3_body(yaw=0, step=0.3, lean=-18, crouch=0.16))), "snap"))
    keys.append((s(FK_RIP + 4), _foot_on(S3_KEY("rip", _s3_body(yaw=-4, step=0.3, lean=-4, crouch=0.08, chest_yaw=-4))), None))
    keys.append((s(FK_FLING - 1), _foot_on(S3_KEY("rip", _s3_body(yaw=-6, step=0.3, lean=-2, crouch=0.06, chest_yaw=-6))), None))
    keys.append((s(FK_FLING + 1), _foot_on(S3_KEY("snap", _s3_body(yaw=-24, step=0.3, lean=4, crouch=0.08, chest_yaw=-24))), "snap"))
    keys.append((s(FK_OFF), _foot_on(S3_KEY("snap", _s3_body(yaw=-20, step=0.3, lean=2, crouch=0.08, chest_yaw=-20))), None))
    keys.append((s(FK_OFF + 4), S3_KEY("snap", _s3_body(yaw=-12, step=0.5, lean=0, crouch=0.08, chest_yaw=-12)), "slow"))
    keys.append((s(FK_END), MK_STANCE(), "slow"))
    return Clip("mk_s1_final", s(FK_END), _unwrap(keys), delays=SOFT_DELAYS)


def _lying(tilt, turn=0.0, fall=1.0):
    """The one kicked: fall 0..1 from standing (still turned 'turn' degrees left, the way it faced) to flat on its
    front, head ahead (its forward is across the way it goes); tilt = rolled about its length (- = over to its left:
    -180 flat on its back)."""
    p = RELAXED().merged(Pose(Shoulder_R=J(pitch=-4), Arm_R=J(pitch=6, roll=-8), Shoulder_L=J(pitch=-4), Arm_L=J(pitch=6, roll=8),
                              Head=J(pitch=-10 * fall)))
    return _root(p, pitch=-90 * fall, yaw=turn, tilt=tilt)


def mk_s1_rolled():
    """The final of the eye gouge, on the one kicked (from FK_KICK): down flat at once, then it rolls over and over
    along the ground, slower and slower, a turn and a half (the server moves it 2 blocks), and stops on its back
    where his foot comes down (FK_STEP); it lies there, pinned, to the end."""
    roll_end = FK_STEP - FK_KICK
    keys = [(0.0, _lying(0, 90, 0.0), None), (s(1.5), _lying(0, 50, 0.55), None), (s(3.5), _lying(0, 0, 1.0), None)]
    n = 10
    for i in range(1, n + 1):
        u = i / n
        k = 1 - (1 - u) ** 2
        keys.append((s(3.5 + (roll_end - 3.5) * u), _lying(-540 * k), None))
    keys.append((s(roll_end + 2), _lying(-540).merged(Pose(Head=J(pitch=-20), Chest=J(pitch=-6))), None))
    keys.append((s(FK_END), _lying(-540), None))
    return Clip("mk_s1_rolled", s(FK_END), keys)


# ---------------------------------------------------------------------------- ability 2 - the storm of cuts (X)
# Timings shared with MkStormSystem (CombatConfig): the wind-up S2_WIND, the storm S2_TICKS, then S2_END to settle.
S2_WIND, S2_TICKS, S2_END = 5, 60, 8


def S2_BENT(turn=0.0, bob=0.0):
    """Bent right over forward, low, legs wide and deep, head up looking ahead: the body the storm is cut from."""
    return MK_STANCE().merged(Pose(
        Root=J(pitch=-30 - bob * 3, yaw=turn, pos=(0, 0, -0.28 - bob * 0.03)),
        Torso=J(pitch=-16 - bob * 2, yaw=turn * 0.4), Chest=J(pitch=-12, yaw=turn * 0.5), Head=J(pitch=48),
        Thigh_R=J(pitch=70, yaw=26, roll=-16), Leg_R=J(flex=88), Thigh_L=J(pitch=70, yaw=-26, roll=16), Leg_L=J(flex=88)))


# The storm's cuts: for each arm (1 right, -1 left) a chain of wide oblique sweeps across the front, from
# (shoulder pitch, shoulder yaw, arm pitch, arm yaw, arm roll, hand flex) to the next, and for each sweep the Tool
# angles (pitch, yaw, roll) solved offline so that the blade's tip points the way the hand moves: the tip leads every
# cut (tools: prev/gen_storm.py, seed 5).
S2_CUTS = [
    (1, 0, (-7.8, 8.8, 163.7, 48.4, 14.4, 37.7), (-0.6, 12.3, 67.8, -49.3, 17.8, 14.2), (-45, 155, 135)),   # q=0.99
    (1, 1, (-0.6, 12.3, 67.8, -49.3, 17.8, 14.2), (-4.2, 11.4, 135.9, 50.6, 2.4, 30.3), (-57, 90, 225)),   # q=0.96
    (1, 2, (-4.2, 11.4, 135.9, 50.6, 2.4, 30.3), (0.3, -2.7, 35.6, -61.5, -11.9, 28.1), (-47, 180, 135)),   # q=0.99
    (1, 3, (0.3, -2.7, 35.6, -61.5, -11.9, 28.1), (-6.5, 10.9, 121.0, 30.6, -8.0, 27.4), (-57, 150, 270)),   # q=0.99
    (1, 4, (-6.5, 10.9, 121.0, 30.6, -8.0, 27.4), (7.2, 12.8, 45.9, -23.9, 1.5, 33.3), (-40, 172, 152)),   # q=0.97
    (1, 5, (7.2, 12.8, 45.9, -23.9, 1.5, 33.3), (-12.9, 9.0, 163.8, 38.9, -27.8, 38.4), (-28, 48, 213)),   # q=0.95
    (1, 6, (-12.9, 9.0, 163.8, 38.9, -27.8, 38.4), (2.5, 0.2, 44.5, -46.9, -25.3, 14.5), (-25, 150, 130)),   # q=0.96
    (1, 7, (2.5, 0.2, 44.5, -46.9, -25.3, 14.5), (-9.9, -1.3, 152.7, 35.0, -2.7, 22.7), (-40, 90, 225)),   # q=0.98
    (1, 8, (-9.9, -1.3, 152.7, 35.0, -2.7, 22.7), (2.0, 0.8, 32.6, -34.6, 16.9, 36.0), (-59, 215, 180)),   # q=0.98
    (1, 9, (2.0, 0.8, 32.6, -34.6, 16.9, 36.0), (-10.4, 9.7, 162.6, 19.9, 9.8, 32.8), (-45, 12, 180)),   # q=0.97
    (1, 10, (-10.4, 9.7, 162.6, 19.9, 9.8, 32.8), (1.7, -1.5, 30.8, -52.6, -11.0, 15.4), (-50, 160, 135)),   # q=0.99
    (1, 11, (1.7, -1.5, 30.8, -52.6, -11.0, 15.4), (-8.5, 0.8, 151.9, 50.2, 19.1, 22.6), (-52, 150, 270)),   # q=0.99
    (1, 12, (-8.5, 0.8, 151.9, 50.2, 19.1, 22.6), (5.8, 6.8, 47.2, -51.5, 5.8, 26.9), (-45, 167, 135)),   # q=0.99
    (1, 13, (5.8, 6.8, 47.2, -51.5, 5.8, 26.9), (-13.9, 4.7, 135.1, 47.6, 16.9, 17.4), (-50, 115, 225)),   # q=0.97
    (1, 14, (-13.9, 4.7, 135.1, 47.6, 16.9, 17.4), (3.7, 6.1, 66.7, -54.6, 15.6, 19.0), (-57, 192, 135)),   # q=0.99
    (1, 15, (3.7, 6.1, 66.7, -54.6, 15.6, 19.0), (-8.7, 0.7, 136.3, 0.9, -2.1, 20.8), (-45, 5, 180)),   # q=0.96
    (1, 16, (-8.7, 0.7, 136.3, 0.9, -2.1, 20.8), (6.1, -1.6, 61.6, 53.8, 12.7, 14.0), (-40, 181, 213)),   # q=0.98
    (1, 17, (6.1, -1.6, 61.6, 53.8, 12.7, 14.0), (-7.8, -5.1, 126.0, -16.4, -25.7, 11.7), (-45, 325, 180)),   # q=1.0
    (1, 18, (-7.8, -5.1, 126.0, -16.4, -25.7, 11.7), (-2.2, 6.6, 54.3, 48.4, 3.3, 28.6), (-40, 90, 180)),   # q=1.0
    (1, 19, (-2.2, 6.6, 54.3, 48.4, 3.3, 28.6), (-11.7, 1.4, 160.5, -39.4, 12.8, 29.7), (-30, 290, 135)),   # q=0.95
    (-1, 0, (-13.1, 7.4, 125.0, -45.6, 5.6, 17.2), (6.5, 3.6, 44.8, 33.5, -28.2, 31.8), (-69, 137, 180)),   # q=0.94
    (-1, 1, (6.5, 3.6, 44.8, 33.5, -28.2, 31.8), (-4.3, 7.3, 165.1, -43.9, 7.5, 20.6), (-28, -5, 175)),   # q=0.94
    (-1, 2, (-4.3, 7.3, 165.1, -43.9, 7.5, 20.6), (-3.6, 12.5, 47.2, 51.9, 11.3, 30.2), (-45, 180, 225)),   # q=0.98
    (-1, 3, (-3.6, 12.5, 47.2, 51.9, 11.3, 30.2), (-6.7, -2.7, 131.1, -57.1, -16.2, 12.3), (-45, 240, 135)),   # q=0.99
    (-1, 4, (-6.7, -2.7, 131.1, -57.1, -16.2, 12.3), (0.9, -5.1, 56.5, 58.6, 1.1, 20.5), (-59, 168, 225)),   # q=0.99
    (-1, 5, (0.9, -5.1, 56.5, 58.6, 1.1, 20.5), (-13.1, -4.6, 169.4, -3.5, 26.1, 11.6), (-35, 295, 135)),   # q=0.94
    (-1, 6, (-13.1, -4.6, 169.4, -3.5, 26.1, 11.6), (-1.1, -5.0, 48.7, -62.2, -14.7, 22.2), (-40, 263, 180)),   # q=1.0
    (-1, 7, (-1.1, -5.0, 48.7, -62.2, -14.7, 22.2), (-10.9, -5.0, 122.1, 51.7, -19.2, 25.3), (-38, 110, 225)),   # q=0.97
    (-1, 8, (-10.9, -5.0, 122.1, 51.7, -19.2, 25.3), (0.8, 4.6, 32.4, -29.2, -23.5, 26.3), (-47, 175, 135)),   # q=0.97
    (-1, 9, (0.8, 4.6, 32.4, -29.2, -23.5, 26.3), (-6.4, 5.5, 144.3, 33.9, 9.3, 38.6), (-35, 90, 225)),   # q=0.99
    (-1, 10, (-6.4, 5.5, 144.3, 33.9, 9.3, 38.6), (5.2, 5.1, 29.4, -63.4, -22.2, 20.7), (-59, 180, 135)),   # q=0.99
    (-1, 11, (5.2, 5.1, 29.4, -63.4, -22.2, 20.7), (-10.7, -5.8, 152.1, 35.1, 13.6, 12.9), (-52, 140, 260)),   # q=0.99
    (-1, 12, (-10.7, -5.8, 152.1, 35.1, 13.6, 12.9), (1.8, 11.6, 48.4, -42.0, -13.4, 16.0), (-40, 150, 135)),   # q=0.99
    (-1, 13, (1.8, 11.6, 48.4, -42.0, -13.4, 16.0), (-4.2, 10.8, 166.7, 11.1, -5.9, 14.3), (-33, 85, 225)),   # q=0.99
    (-1, 14, (-4.2, 10.8, 166.7, 11.1, -5.9, 14.3), (6.0, 3.8, 30.0, -48.0, -24.1, 31.5), (-33, 155, 135)),   # q=0.99
    (-1, 15, (6.0, 3.8, 30.0, -48.0, -24.1, 31.5), (-9.2, 8.1, 142.0, 53.0, 18.9, 37.7), (-50, 145, 270)),   # q=0.99
    (-1, 16, (-9.2, 8.1, 142.0, 53.0, 18.9, 37.7), (4.2, 4.4, 42.8, -59.9, -24.8, 20.7), (-45, 180, 130)),   # q=0.99
    (-1, 17, (4.2, 4.4, 42.8, -59.9, -24.8, 20.7), (-6.8, -4.6, 161.4, 17.0, 27.4, 36.9), (-45, 90, 225)),   # q=0.99
    (-1, 18, (-6.8, -4.6, 161.4, 17.0, 27.4, 36.9), (6.6, -1.7, 43.9, -35.2, 7.3, 36.9), (-45, 240, 180)),   # q=1.0
    (-1, 19, (6.6, -1.7, 43.9, -35.2, 7.3, 36.9), (-8.1, 6.9, 158.0, 23.8, -26.3, 24.5), (-45, 110, 270)),   # q=0.92
]


S2_CUT, S2_REGRIP = 2.2, 0.8   # ticks of each sweep, ticks to turn the kama round for the next


def _s2_arm(side, a, t):
    S, k = ('R', 1) if side > 0 else ('L', -1)
    sp, sy, ap, ay, ar, fl = a
    return {'Shoulder_' + S: J(pitch=sp, yaw=sy * k), 'Arm_' + S: J(pitch=ap, yaw=ay * k, roll=ar * k),
            'Hand_' + S: J(flex=fl), 'Tool_' + S: J(pitch=t[0], yaw=t[1] * k, roll=t[2] * k)}


def _lerp(a, b, u):
    return tuple(x + (y - x) * u for x, y in zip(a, b))


def _s2_arm_at(side, tk):
    """Where an arm is at tick tk of the storm (0 = its start): in a sweep (fast out, slowing at the end) or turning
    the kama round between two."""
    cuts = [c for c in S2_CUTS if c[0] == side]
    period = S2_CUT + S2_REGRIP
    tk -= 0 if side > 0 else period / 2   # the left out of step with the right
    if tk < 0:
        c = cuts[0]
        return _s2_arm(side, c[2], c[4])
    i = int(tk // period)
    if i >= len(cuts):
        c = cuts[-1]
        return _s2_arm(side, c[3], c[4])
    c = cuts[i]
    u = tk - i * period
    if u <= S2_CUT:
        k = u / S2_CUT
        k = 1 - (1 - k) ** 2.2
        return _s2_arm(side, _lerp(c[2], c[3], k), c[4])
    nxt = cuts[i + 1] if i + 1 < len(cuts) else c
    k = (u - S2_CUT) / S2_REGRIP
    return _s2_arm(side, c[3], _lerp(c[4], nxt[4], k))


def mk_s2_storm():
    """S2_WIND + S2_TICKS + S2_END ticks: he drops low, bent right over forward, the kama drawn back; then for 3 s he
    cuts wildly with both, wide oblique sweeps across the front one after the other, the two arms out of step, every
    cut led by the blade's tip; the body bobs and twists under them. Then back up into the stance."""
    import math
    first = S2_BENT().merged(Pose(**_s2_arm(1, S2_CUTS[0][2], S2_CUTS[0][4]))).merged(
        Pose(**_s2_arm(-1, [c for c in S2_CUTS if c[0] < 0][0][2], [c for c in S2_CUTS if c[0] < 0][0][4])))
    keys = [(0.0, MK_STANCE(), None), (s(S2_WIND), first, "slow")]
    tk = 0.5
    while tk < S2_TICKS - 0.25:
        body = S2_BENT(turn=10 * math.sin(tk * 0.9), bob=0.5 + 0.5 * math.sin(tk * 1.7))
        p = body.merged(Pose(**_s2_arm_at(1, tk))).merged(Pose(**_s2_arm_at(-1, tk)))
        keys.append((s(S2_WIND + tk), p, None))
        tk += 0.5
    keys.append((s(S2_WIND + S2_TICKS + S2_END), MK_STANCE(), "slow"))
    return Clip("mk_s2_storm", s(S2_WIND + S2_TICKS + S2_END), keys, delays=SOFT_DELAYS)


# ---------------------------------------------------------------------------- ability 3: the reaping
# Timings shared with MkReaperSystem (keep in step): the step and the arm drawn back (prep), the first cut (impact
# S3_HIT1), the arms joined and the slow full turn with the big cut (impact S3_HIT2), the spin S3_SPIN0..S3_SPIN1
# (counter-clockwise, he advances), the right kama raised and driven into the ground (S3_STAB), pulled out, idle.
S3_HIT1, S3_HIT2, S3_SPIN0, S3_SPIN1, S3_STAB, S3_PULL, S3_LEN = 9, 27, 41, 46, 52, 58, 67
S3_TAKEOFF = 33.5   # the jump: crouch from 29.5, off the ground at S3_TAKEOFF, the top of it at 38.5, the spin from S3_SPIN0
S3_HOVER = 1.5    # the spin in the air: the body a block and a half off the ground
# The final (mk_s3_final, from the stab): pulled out, walks to the fallen one (F_WALK0-F_WALK1), raises the right arm
# twirling the kama, drives it into the head (F_HEAD, 2 ticks of hitlag), tears the head off (F_RIP), holds it up on
# the point and flings it off behind with a snap of the arm (F_FLING); idle by F_LEN. = MkReaperSystem.F_*
F_PULL, F_WALK0, F_WALK1, F_HEAD, F_RIP, F_FLING, F_LEN = 18, 40, 86, 93, 96, 106, 119
F_SLOW = 40   # the slow motion (everything: him, the one thrown, the limbs): the stab and the pull, slowed to ~1/3
S3_SPIN_RATE = 48.0   # degrees a tick of the spin in the air (it lasts only 0.25 s, then straight into the landing)

# Tool angles (pitch, yaw, roll) per key and arm, solved offline (prev/gen_s3.py) so that each kama's tip points the
# way the move wants it (up along the first cut, down along the big cut, to the left in the spin, down into the ground).
S3_TOOLS = {'guard': {-1: (6, 20, -50)}, 'raise': {1: (18, 22, -40)}, 'c1a': {1: (-20, -62, 94)}, 'c1b': {1: (-32, -62, 104)}, 'hit1': {1: (-32, -62, 104)}, 'c1end': {1: (-16, -62, 80)}, 'join': {1: (-58, -64, 110), -1: (-62, 54, -120)}, 'rise': {1: (22, -64, 64), -1: (30, 54, -60)}, 'top': {1: (2, 12, 106), -1: (-6, 26, 92)}, 'cutmid': {1: (-20, 12, 26), -1: (-24, 26, 22)}, 'cut2': {1: (4, 2, 26), -1: (4, 12, 6)}, 'spin': {1: (4, -10, 52), -1: (-2, -6, 84)}, 'side': {1: (16, 36, -50), -1: (14, -2, -10)}, 'up': {1: (4, 4, -194), -1: (14, -2, -10)}, 'down': {1: (-10, 22, -302), -1: (16, -2, -10)}, 'stab': {1: (0, 20, -366), -1: (18, 0, -12)}, 'pull': {1: (72, 12, -368), -1: (18, 4, -24)}, 'rip': {1: (52, 12, -368), -1: (18, 6, -24)}, 'snap': {1: (-26, 12, -368), -1: (20, 8, -24)}, 'cstance': {1: (16, 6, -356), -1: (-6, 4, 2)}, 'tpose': {1: (16, 4, -352), -1: (-6, 0, -90)}, 'swing': {1: (26, 4, -362), -1: (6, 2, -38)}, 'bow': {1: (-4, 4, -362), -1: (-4, 2, -6)}}


def _s3_arm(side, sp, sy, ap, ay, ar, fl):
    S = 'R' if side > 0 else 'L'
    return {'Shoulder_' + S: J(pitch=sp, yaw=sy), 'Arm_' + S: J(pitch=ap, yaw=ay, roll=ar), 'Hand_' + S: J(flex=fl)}


def _s3_body(yaw=0.0, crouch=0.12, lean=-8.0, step=1.0, chest_yaw=0.0):
    """Left foot forward (step 0..1), knees bent, leaning a little."""
    return Pose(Root=J(pitch=-4 + lean * 0.4, yaw=yaw, pos=(0, 0, -crouch)), Torso=J(pitch=lean, yaw=chest_yaw * 0.5),
                Chest=J(pitch=lean * 0.6, yaw=chest_yaw * 0.5), Head=J(pitch=-lean * 1.2 + 8, yaw=-chest_yaw),
                Thigh_L=J(pitch=26 + 26 * step, yaw=-10, roll=10), Leg_L=J(flex=40 + 6 * step),
                Thigh_R=J(pitch=26 - 34 * step, yaw=10, roll=-10), Leg_R=J(flex=46 - 10 * step))


# Arms at each key: name -> {side: (shoulder pitch, shoulder yaw, arm pitch, arm yaw, arm roll, hand flex)}
# (Arm_R yaw - = out to the right, + = across; Arm_L yaw + = out to the left, - = across; arm pitch 0 down, 90
# forward, 180 up, below 0 = back behind him.)
S3_ARMS = {
    "guard":  {-1: (-4, 4, 40, 18, 12, 40)},
    "raise":  {1: (-14, -10, -155, -25, -10, 20)},
    "c1a":    {1: (-6, -8, -70, -30, -10, 20)},
    "c1b":    {1: (0, -6, 0, -35, -12, 24)},
    "hit1":   {1: (-4, 6, 65, 0, -8, 18)},
    "c1end":  {1: (-12, 12, 120, 30, -8, 16)},
    "join":   {1: (-6, 10, 75, 14, -6, 20), -1: (-6, -10, 75, -14, 6, 20)},
    "rise":   {1: (-14, 8, 168, 6, -6, 20), -1: (-14, -8, 168, -6, 6, 20)},
    "top":    {1: (-14, 4, 174, -16, -8, 16), -1: (-14, -4, 174, -2, 8, 16)},
    "cutmid": {1: (-6, 10, 95, 26, -6, 18), -1: (-6, 2, 95, 40, 10, 18)},
    "cut2":   {1: (0, 12, 35, 44, -6, 22), -1: (0, 4, 35, 60, 10, 22)},
    "spin":   {1: (-6, 12, 68, 14, -10, 24), -1: (-6, -12, 68, -14, 10, 24)},
    "side":   {1: (-10, -8, 95, -80, -10, 20), -1: (-4, -6, 50, -8, 10, 30)},
    "up":     {1: (-16, -6, 180, -22, -10, 14), -1: (-4, -6, 50, -8, 10, 30)},
    "down":   {1: (-8, 6, 120, -4, -8, 16), -1: (-4, -6, 45, -6, 10, 30)},
    "stab":   {1: (0, 12, 52, 16, -6, 12), -1: (-2, -6, 40, -4, 10, 30)},
    "pull":   {1: (-8, 6, 78, 0, -8, 30), -1: (-4, -4, 40, 6, 10, 36)},
    "rip":    {1: (-12, 6, 128, 2, -8, 20), -1: (-4, -4, 36, 6, 10, 36)},
    "snap":   {1: (-6, -8, -48, -22, -10, 24), -1: (-4, -4, 30, 6, 10, 36)},
    "cstance": {1: (-8, -12, 92, -82, -12, 14), -1: (-4, -8, 72, -24, 14, 40)},
    "tpose":  {1: (-8, -12, 92, -86, -12, 14), -1: (-8, 12, 92, 86, 12, 14)},
    "swing":  {1: (-2, 8, 28, 24, -8, 20), -1: (-2, -6, 40, 20, 8, 26)},
    "bow":    {1: (2, 8, 14, 14, -6, 30), -1: (2, -8, 14, -14, 6, 30)},
}

# The way each kama's tip should point at each key (rig space: +X his right, +Y forward, +Z up; Root not turned).
S3_TIPS = {
    "guard":  {-1: (0.3, 0.6, -0.6)},
    "raise":  {1: (0.2, -0.6, 1.0)},
    "c1a":    {1: (0.0, 0.3, -1.0)},
    "c1b":    {1: (0.0, 1.0, 0.1)},
    "hit1":   {1: (-0.35, 0.45, 0.8)},
    "c1end":  {1: (-0.3, 0.0, 1.0)},
    "join":   {1: (0.0, 0.3, 1.0), -1: (0.0, 0.3, 1.0)},
    "rise":   {1: (0.0, -0.4, 1.0), -1: (0.0, -0.4, 1.0)},
    "top":    {1: (-0.4, 0.6, -0.7), -1: (-0.4, 0.6, -0.7)},
    "cutmid": {1: (-0.5, 0.15, -1.0), -1: (-0.5, 0.15, -1.0)},
    "cut2":   {1: (-0.7, -0.2, -0.7), -1: (-0.7, -0.2, -0.7)},
    "spin":   {1: (-1.0, 0.15, -0.3), -1: (-1.0, 0.15, -0.3)},
    "side":   {1: (0.2, 0.0, 1.0), -1: (0.3, 0.6, -0.6)},
    "up":     {1: (0.0, 0.15, -1.0), -1: (0.3, 0.6, -0.6)},
    "down":   {1: (-0.2, 0.5, -0.85), -1: (0.3, 0.6, -0.6)},
    "stab":   {1: (0.0, 0.45, -1.0), -1: (0.3, 0.6, -0.6)},
    "pull":   {1: (0.0, 0.5, 0.8), -1: (0.3, 0.6, -0.6)},
    "rip":    {1: (0.0, 0.55, 0.85), -1: (0.3, 0.6, -0.6)},
    "snap":   {1: (0.0, -0.8, 0.6), -1: (0.3, 0.6, -0.6)},
    "cstance": {1: (1.0, 0.1, 0.3), -1: (0.2, 0.6, -0.7)},
    "tpose":  {1: (1.0, 0.1, 0.3), -1: (-0.3, 0.3, -1.0)},
    "swing":  {1: (-0.3, 0.6, -0.8), -1: (0.2, 0.4, -0.9)},
    "bow":    {1: (0.0, -0.3, -1.0), -1: (0.0, -0.3, -1.0)},
}


def S3_KEY(name, body, left=None):
    """The body plus the arms (and their kama) of a key; arms not in the key keep 'left' / the guard."""
    p = MK_STANCE().merged(body)
    arms = dict(S3_ARMS.get("guard"))
    if left:
        arms.update(S3_ARMS[left])
    arms.update(S3_ARMS[name])
    for side, a in arms.items():
        p = p.merged(Pose(**_s3_arm(side, *a)))
        src = name if side in S3_ARMS[name] else (left if left and side in S3_ARMS[left] else "guard")
        t = S3_TOOLS.get(src, {}).get(side)
        if t is not None:
            S = 'R' if side > 0 else 'L'
            p = p.merged(Pose(**{'Tool_' + S: J(pitch=t[0], yaw=t[1], roll=t[2])}))
    return p


def mk_s3_reaper():
    """S3_LEN ticks, the third move:
    prep  - the left foot forward (t3), the right arm swung back and up behind him (t6);
    1     - the right arm round in a half circle going DOWN (behind, low at the side, then forward and up): an oblique
            rising cut in front, the tip pointing up along it (impact t9);
    2     - the arms joined in front (t13) and one slow full turn counter-clockwise (t13-28); the joined arms rise over
            the first half and stay up; near the end the big oblique cut down with both kama, tips down along it (t27);
    3     - counter-clockwise spin, S3_TURNS turns in 1.5 s (t31-60), arms joined in front a little low, both kama
            pointing left and a little down (the cut trail runs off their tips); he advances (MkReaperSystem);
    4     - the right arm out to the side of the shoulder (t63), raised high tip down (t66), the oblique cut down in
            front into the ground before his middle (t70), stuck;
    post  - pulled out with the same arm (t78), back to the stance."""
    import math
    keys = [(0.0, MK_STANCE(), None)]
    keys.append((s(3), S3_KEY("guard", _s3_body(yaw=-6, step=1.0)), "slow"))
    keys.append((s(6), S3_KEY("raise", _s3_body(yaw=-28, step=1.0, lean=-4, chest_yaw=-14)), "slow"))
    keys.append((s(7.2), S3_KEY("c1a", _s3_body(yaw=-22, step=1.0, lean=-8, chest_yaw=-10)), "snap"))
    keys.append((s(8), S3_KEY("c1b", _s3_body(yaw=-8, step=1.0, lean=-12, crouch=0.18)), None))
    keys.append((s(S3_HIT1), S3_KEY("hit1", _s3_body(yaw=12, step=1.0, lean=-12, crouch=0.18, chest_yaw=10)), None))
    keys.append((s(10.5), S3_KEY("c1end", _s3_body(yaw=20, step=1.0, lean=-6, chest_yaw=14)), None))
    # 2: joined, then the slow full turn (counter-clockwise = Root yaw +)
    keys.append((s(13), S3_KEY("join", _s3_body(yaw=0, step=0.6)), "slow"))

    def turn(t):
        u = max(0.0, min(1.0, (t - 13) / 15.0))
        return 360.0 * (u * u * (3 - 2 * u))
    for tk in (15, 17, 19):
        k = (tk - 13) / 7.0
        keys.append((s(tk), mix(S3_KEY("join", _s3_body(yaw=turn(tk), step=0.5)), S3_KEY("rise", _s3_body(yaw=turn(tk), step=0.5)), k), None))
    keys.append((s(20), S3_KEY("rise", _s3_body(yaw=turn(20), step=0.4, lean=-2)), None))
    keys.append((s(22), S3_KEY("rise", _s3_body(yaw=turn(22), step=0.4, lean=-2)), None))
    keys.append((s(24), S3_KEY("top", _s3_body(yaw=turn(24), step=0.4, lean=0, chest_yaw=-10)), None))
    keys.append((s(25.8), S3_KEY("cutmid", _s3_body(yaw=turn(25.8), step=0.6, lean=-14, crouch=0.2, chest_yaw=8)), "snap"))
    keys.append((s(S3_HIT2 + 1), S3_KEY("cut2", _s3_body(yaw=360, step=0.7, lean=-18, crouch=0.24, chest_yaw=16)), None))
    keys.append((s(29.5), S3_KEY("cut2", _s3_body(yaw=360, step=0.7, lean=-16, crouch=0.24, chest_yaw=16)), None))
    # 3: a jump, and the spin turned over 90 degrees to his left: lying on his side in the air a quarter block off
    # the ground, he turns round the line through his body the way he turned standing - the kama go round in a
    # vertical wheel in front of him
    def air(p, tilt, lift):
        p = Pose(**{k: dict(v) for k, v in p.items()})
        p["Root"] = dict(p.get("Root", {}), tilt=tilt, lift=lift)
        return p
    # the jump, unhurried: he gathers himself low, springs up, and turns over onto his side as he rises
    keys.append((s(31), air(S3_KEY("spin", _s3_body(yaw=360, step=0.8, lean=-14, crouch=0.28)), 0, 0), "slow"))
    keys.append((s(32.8), air(S3_KEY("spin", _s3_body(yaw=360, step=0.8, lean=-18, crouch=0.42)), 0, 0), "slow"))
    keys.append((s(S3_TAKEOFF), air(S3_KEY("spin", _s3_body(yaw=362, step=0.6, lean=-10, crouch=0.12)), -4, 0.25), "slow"))
    keys.append((s(35.5), air(S3_KEY("spin", _s3_body(yaw=372, step=0.4, lean=-6, crouch=0.0)), -28, 1.5), None))
    keys.append((s(37.2), air(S3_KEY("spin", _s3_body(yaw=388, step=0.35, lean=-8, crouch=0.0)), -58, 2.3), None))
    keys.append((s(38.8), air(S3_KEY("spin", _s3_body(yaw=404, step=0.4, lean=-10, crouch=0.0)), -80, 2.55), None))
    span = S3_SPIN1 - S3_SPIN0
    for i in range(span + 1):
        tk = S3_SPIN0 + i
        yaw = 360 + 60 + S3_SPIN_RATE * i
        b = _s3_body(yaw=yaw, step=0.5 + 0.2 * math.sin(i * 0.8), lean=-10, crouch=0.0)
        keys.append((s(tk), air(S3_KEY("spin", b), -90, S3_HOVER + max(0.0, 0.85 - 0.22 * i)), None))
    # 4: comes down out of it upright, smoothly, onto his feet with the right kama driven into the ground in front
    end_yaw = 360 + 60 + S3_SPIN_RATE * span
    land_yaw = 360.0 * round(end_yaw / 360.0 + 0.5)
    keys.append((s(S3_SPIN1 + 2), air(S3_KEY("up", _s3_body(yaw=min(end_yaw + 70, land_yaw - 8), step=0.6, lean=-4, crouch=0.05)), -40, 1.1), None))
    keys.append((s(S3_STAB - 0.8), air(S3_KEY("down", _s3_body(yaw=land_yaw - 4, step=1.0, lean=-16, crouch=0.24)), -4, 0.12), None))
    keys.append((s(S3_STAB), air(S3_KEY("stab", _s3_body(yaw=land_yaw, step=1.0, lean=-30, crouch=0.38, chest_yaw=6)), 0, 0), None))
    keys.append((s(S3_PULL - 1), S3_KEY("stab", _s3_body(yaw=land_yaw, step=1.0, lean=-28, crouch=0.34, chest_yaw=6)), None))
    keys.append((s(S3_PULL + 1.5), S3_KEY("pull", _s3_body(yaw=land_yaw, step=0.8, lean=-12, crouch=0.2)), "snap"))
    stance = MK_STANCE().merged(Pose(Root=J(pitch=-6, yaw=land_yaw, pos=(0, 0, -0.09))))
    keys.append((s(S3_LEN), stance, "slow"))
    return Clip("mk_s3_reaper", s(S3_LEN), keys, delays=SOFT_DELAYS)


def mk_s3_miss():
    """10 ticks: the first cut found nobody - from the end of the cut back into the stance (the move stops there)."""
    keys = [(0.0, S3_KEY("hit1", _s3_body(yaw=12, step=1.0, lean=-12, crouch=0.18, chest_yaw=10)), None),
            (s(1.5), S3_KEY("c1end", _s3_body(yaw=20, step=1.0, lean=-6, chest_yaw=14)), None),
            (s(10), MK_STANCE(), "slow")]
    return Clip("mk_s3_miss", s(10), keys, delays=SOFT_DELAYS)


def _walk_legs(ph):
    """Legs of a slow, heavy walk at phase ph (radians)."""
    import math
    sw = math.sin(ph)
    return Pose(Thigh_R=J(pitch=26 * sw + 8, yaw=6), Leg_R=J(flex=18 + 22 * max(0.0, -math.cos(ph))),
                Thigh_L=J(pitch=-26 * sw + 8, yaw=-6), Leg_L=J(flex=18 + 22 * max(0.0, math.cos(ph))),
                Root=J(pitch=-8, pos=(0, 0, -0.06 - 0.03 * abs(math.cos(ph)))))


def mk_s3_final():
    """F_LEN ticks, the final of the reaping, from the stab: the kama stuck in the ground (as in mk_s3_reaper at its
    stab), pulled out (F_PULL), a slow walk up to the one lying there (F_WALK0-F_WALK1, his client moves him), the
    right arm raised high while the kama twirls (KamaRenderer twirl, counter-clockwise), down into the head (F_HEAD)
    and held there 2 ticks (the hitlag), the head torn off on the point (F_RIP) and held up, then a sharp snap of the
    arm back that flings it off (F_FLING), back into the stance."""
    import math
    # the slow motion (to F_SLOW): the kama stays in the ground, then comes out, slowly, as the one hit flies
    keys = [(0.0, S3_KEY("stab", _s3_body(yaw=0, step=1.0, lean=-30, crouch=0.38, chest_yaw=6)), None),
            (s(F_PULL - 4), S3_KEY("stab", _s3_body(yaw=0, step=1.0, lean=-28, crouch=0.34, chest_yaw=6)), None),
            (s(F_PULL + 6), S3_KEY("pull", _s3_body(yaw=0, step=0.8, lean=-12, crouch=0.2)), "slow"),
            (s(F_SLOW - 4), S3_KEY("pull", _s3_body(yaw=0, step=0.5, lean=-9, crouch=0.12)), "slow"),
            (s(F_WALK0), S3_KEY("pull", _s3_body(yaw=0, step=0.3, lean=-8, crouch=0.08)), None)]
    # the walk: kama low at his sides, slow heavy steps
    walk_arms = MK_STANCE()
    tk = F_WALK0 + 1
    while tk <= F_WALK1 - 1:
        ph = (tk - F_WALK0) * 2 * math.pi / 16.0   # slow, heavy steps
        p = S3_KEY("pull", Pose()).merged(walk_arms).merged(_walk_legs(ph))
        p = p.merged(Pose(Torso=J(pitch=-6, yaw=4 * math.sin(ph)), Head=J(pitch=10)))
        keys.append((s(tk), p, None))
        tk += 1
    keys.append((s(F_WALK1), MK_STANCE(), None))
    keys.append((s(F_WALK1 + 3), S3_KEY("side", _s3_body(yaw=-8, step=0.8, lean=-4, chest_yaw=-8)), "slow"))
    keys.append((s(F_HEAD - 2), S3_KEY("up", _s3_body(yaw=-14, step=1.0, lean=0, chest_yaw=-12)), "slow"))
    keys.append((s(F_HEAD - 0.8), S3_KEY("down", _s3_body(yaw=-2, step=1.0, lean=-16, crouch=0.2)), "snap"))
    head = S3_KEY("stab", _s3_body(yaw=4, step=1.0, lean=-32, crouch=0.4, chest_yaw=6))
    keys.append((s(F_HEAD), head, None))
    keys.append((s(F_HEAD + 2), head, None))   # the hitlag
    keys.append((s(F_RIP + 1), S3_KEY("pull", _s3_body(yaw=0, step=1.0, lean=-18, crouch=0.24)), "snap"))
    keys.append((s(F_RIP + 4), S3_KEY("rip", _s3_body(yaw=-4, step=0.8, lean=-4, crouch=0.1, chest_yaw=-4)), None))
    keys.append((s(F_FLING - 1), S3_KEY("rip", _s3_body(yaw=-6, step=0.8, lean=-2, crouch=0.08, chest_yaw=-6)), None))
    keys.append((s(F_FLING + 1), S3_KEY("snap", _s3_body(yaw=-24, step=0.8, lean=4, crouch=0.1, chest_yaw=-24)), "snap"))
    keys.append((s(F_FLING + 4), S3_KEY("snap", _s3_body(yaw=-20, step=0.7, lean=2, crouch=0.1, chest_yaw=-20)), None))
    keys.append((s(F_LEN), MK_STANCE(), "slow"))
    return Clip("mk_s3_final", s(F_LEN), keys, delays=SOFT_DELAYS)


# ---------------------------------------------------------------------------- ability 4: the counter
# = MkCounterSystem: the stance (mk_s4_stance) - the window from S4_WIN0 to S4_WIN1, over at S4_LEN if nobody
# strikes; the counter (mk_s4_counter, from the blow it catches): the one who struck lifted into the air in front of
# him, a low spin, the jump up to it (C_JUMP), three cuts in the air (C_H1-C_H3), the blast (C_BLAST), down
# (C_LAND), it is thrown away (C_THROW), idle by C_LEN.
S4_WIN0, S4_WIN1, S4_LEN = 3, 22, 38
# the counter (from the blow caught) = MkCounterSystem: a quick back flip 4 blocks away (C_FLIP0-C_FLIP1), up at once
# into the crossed pose leaning back a little (C_SET), the dash at it (C_DASH0) bent forward, the scissor cut as he
# reaches it (C_HIT, no hit-lag), straight on through it to 5 blocks behind it (C_PAST), the cuts through it
# (C_HIT-C_SEQ1), back to idle (C_IDLE); it is pushed 5 blocks back (C_PUSH0-C_PUSH1, mk_s4_pushed).
C_FLIP0, C_FLIP1, C_SET, C_DASH0, C_HIT, C_PAST, C_IDLE = 1, 8, 10, 12, 14, 17, 24
C_PUSH0, C_PUSH1 = 31, 39
C_FIN_LAG = 4   # the final's hit-lag on the scissor cut (0.2 s)


def _unwrap(keys):
    """The kama's angles at each key taken as the equal angle (+-360) nearest the key before: no extra turns of
    the kama in the hand between keys solved apart."""
    prev = {}
    out = []
    for t, p, sh in keys:
        p = Pose(**{k: dict(v) for k, v in p.items()})
        for tool in ("Tool_R", "Tool_L"):
            ch = p.get(tool)
            if not ch:
                continue
            for c in ("pitch", "yaw", "roll"):
                if c not in ch:
                    continue
                v = ch[c]
                if (tool, c) in prev:
                    v += 360.0 * round((prev[(tool, c)] - v) / 360.0)
                ch[c] = v
                prev[(tool, c)] = v
        out.append((t, p, sh))
    return out


def _air(p, lift, tilt=0.0):
    p = Pose(**{k: dict(v) for k, v in p.items()})
    p["Root"] = dict(p.get("Root", {}), tilt=tilt, lift=lift)
    return p


def _upright(yaw=0.0, crouch=0.1, lean=0.0, step=0.0):
    """Facing straight ahead, feet apart, a little low."""
    return Pose(Root=J(pitch=lean * 0.4, yaw=yaw, pos=(0, 0, -crouch)), Torso=J(pitch=lean), Chest=J(pitch=lean * 0.5),
                Head=J(pitch=-lean * 0.8),
                Thigh_L=J(pitch=10 + 10 * step, yaw=-14, roll=12), Leg_L=J(flex=18 + 40 * crouch),
                Thigh_R=J(pitch=10 + 10 * step, yaw=14, roll=-12), Leg_R=J(flex=18 + 40 * crouch))


def mk_s4_stance():
    """S4_LEN ticks, like the reference: a flare, both arms swept out to his sides (the right kama held out from his
    hand, its aura a long red blade; ClientMkCounter turns him red a moment), facing ahead, held to S4_WIN1; then the
    right arm swings down across him, he bows low, hunched over the kama (as if putting it away), and straightens
    into the stance - all of it flowing, no snaps."""
    keys = [(0.0, MK_STANCE(), None),
            (s(1.6), S3_KEY("join", _upright(crouch=0.16, lean=-10)), "slow")]
    for tk, bob in ((4.5, 0.0), (9, 1.0), (14, 0.0), (19, 1.0), (S4_WIN1, 0.3)):
        keys.append((s(tk), S3_KEY("tpose", _upright(crouch=0.12 + 0.025 * bob, lean=-2 - 1.5 * bob)), None))
    keys.append((s(S4_WIN1 + 3), S3_KEY("swing", _upright(yaw=8, crouch=0.2, lean=-14)), None))
    keys.append((s(S4_WIN1 + 7), S3_KEY("bow", _upright(crouch=0.38, lean=-32)), None))
    keys.append((s(S4_WIN1 + 10.5), S3_KEY("bow", _upright(crouch=0.36, lean=-28)), None))
    keys.append((s(S4_LEN), MK_STANCE(), "slow"))
    return Clip("mk_s4_stance", s(S4_LEN), _unwrap(keys), delays=SOFT_DELAYS)


def _arms_of(p):
    return Pose(**{k: dict(v) for k, v in p.items() if k.startswith(("Shoulder", "Arm", "Hand", "Tool"))})


def _root(p, **ch):
    q = Pose(**{k: dict(v) for k, v in p.items()})
    q["Root"] = dict(q.get("Root", {}), **ch)
    return q


def _tuck(k):
    """Knees pulled up for the flip (k 0..1)."""
    return Pose(Thigh_L=J(pitch=10 + 95 * k, yaw=-10, roll=10), Leg_L=J(flex=20 + 110 * k),
                Thigh_R=J(pitch=10 + 95 * k, yaw=10, roll=-10), Leg_R=J(flex=20 + 110 * k),
                Torso=J(pitch=12 * k), Chest=J(pitch=10 * k), Head=J(pitch=14 * k))


def mk_s4_counter(lag=0, name="mk_s4_counter"):
    """C_IDLE ticks, from the blow caught (= MkCounterSystem C_*): a quick back flip, knees tucked, the kama crossed
    before him (the server carries him 4 blocks back, C_FLIP0-C_FLIP1); up at once, smoothly, into the crossed pose of
    the eye gouge's final, his back bent a little backward (C_SET); the dash bent forward (C_DASH0), the scissor cut
    swept open as he reaches it (C_HIT), the follow-through as he goes straight
    on past it (C_PAST), and quickly but smoothly back into the stance (C_IDLE)."""
    crossed = _arms_of(F_CROSSED(0.0))
    tense = _arms_of(F_CROSSED(1.0))
    cut = _arms_of(F_CUT(0.0))
    follow = _arms_of(F_CUT(1.0))
    up = _upright(crouch=0.1, lean=4)
    keys = [(0.0, S3_KEY("tpose", up), None),
            # the flip: a dip, off the ground, over backward
            (s(C_FLIP0), _root(MK_STANCE().merged(BODY(lean=6, crouch=0.24)).merged(crossed), pitch=-8), None)]
    for tk, ang, lift, k in ((2.5, 70, 0.55, 0.6), (4.0, 165, 1.0, 1.0), (5.5, 260, 0.95, 1.0), (7.0, 335, 0.4, 0.5)):
        keys.append((s(tk), _air(MK_STANCE().merged(_tuck(k)).merged(crossed), lift).merged(Pose(Root=J(pitch=ang, lift=lift))), None))
    keys += [(s(C_FLIP1), _root(MK_STANCE().merged(BODY(lean=10, crouch=0.3)).merged(crossed), pitch=360), None),
             # up at once into the crossed pose, the back bent a little backward
             (s(C_SET), _root(MK_STANCE().merged(BODY(lean=-12, crouch=0.1)).merged(Pose(Head=J(pitch=8))).merged(crossed), pitch=360), "slow"),
             (s(C_DASH0 - 0.5), _root(MK_STANCE().merged(BODY(lean=-14, crouch=0.12)).merged(Pose(Head=J(pitch=10))).merged(tense), pitch=360), None),
             # the dash, bent forward
             (s(C_DASH0 + 1), _root(MK_STANCE().merged(BODY(lean=24, crouch=0.22, step=0.12)).merged(tense), pitch=360), None),
             (s(C_HIT - 0.4), _root(MK_STANCE().merged(BODY(lean=26, crouch=0.24, step=0.14)).merged(tense), pitch=360), None),
             # the scissor cut, swept open as he goes straight on through it
             (s(C_HIT), _root(MK_STANCE().merged(BODY(lean=22, crouch=0.24, step=0.14)).merged(cut), pitch=360), "snap")]
    if lag:
        # the final's hit-lag: dead still on the cut
        keys.append((s(C_HIT + lag), _root(MK_STANCE().merged(BODY(lean=22, crouch=0.24, step=0.14)).merged(cut), pitch=360), None))
    keys += [(s(C_PAST + lag), _root(MK_STANCE().merged(BODY(lean=16, crouch=0.2, step=0.06)).merged(follow), pitch=360), None),
             (s(C_PAST + 3 + lag), _root(mix(MK_STANCE().merged(BODY(lean=10, crouch=0.16)).merged(follow), MK_STANCE(), 0.55), pitch=360), None),
             (s(C_IDLE + lag), _root(MK_STANCE(), pitch=360), "slow")]
    return Clip(name, s(C_IDLE + lag), _unwrap(keys))


def mk_s4_counter_fin():
    """The counter's final: the same, with the hit-lag on the scissor cut (C_FIN_LAG ticks, both dead still)."""
    return mk_s4_counter(C_FIN_LAG, "mk_s4_counter_fin")


def _pushed(arch):
    """Shoved backward: arch 1 = the hips carried back, head and legs bent back behind; -1 = head and legs bent
    forward (it is stopped), the arms hanging loose."""
    a, f = max(arch, 0.0), max(-arch, 0.0)
    return RELAXED().merged(Pose(
        Root=J(pitch=-6 * a, pos=(0, 0, -0.04 - 0.12 * f)),
        Torso=J(pitch=-6 * a - 18 * f), Chest=J(pitch=-4 * a - 12 * f), Head=J(pitch=38 * a - 30 * f),
        Shoulder_R=J(pitch=-4), Arm_R=J(pitch=34 * a + 26 * f, roll=-16), Hand_R=J(flex=20),
        Shoulder_L=J(pitch=-4), Arm_L=J(pitch=30 * a + 24 * f, roll=16), Hand_L=J(flex=20),
        Thigh_R=J(pitch=-28 * a + 34 * f, roll=-6), Leg_R=J(flex=34 * a + 46 * f),
        Thigh_L=J(pitch=-22 * a + 28 * f, roll=6), Leg_L=J(flex=28 * a + 40 * f)))


def mk_s4_pushed():
    """The one countered, pushed 5 blocks back (C_PUSH0-C_PUSH1): head and legs bent back behind it the whole way,
    then bent forward as it stops, held a moment."""
    n = C_PUSH1 - C_PUSH0
    keys = [(0.0, _pushed(0.3), None), (s(1.2), _pushed(1.0), None), (s(n - 1.5), _pushed(0.9), None),
            (s(n + 0.5), _pushed(-1.0), None), (s(n + 4), _pushed(-0.9), None)]
    return Clip("mk_s4_pushed", s(n + 4), keys, delays=SOFT_DELAYS)


# ---------------------------------------------------------------------------- one arm left
def mk_oa_m1_2():
    """13 ticks, right kama only (the left arm lost): the 2nd M1 as a rising backhand, from low across on the left
    up to high on the right (impact t4)."""
    wind = mk_at(BODY(turn=30, lean=14, crouch=0.18, shift=-0.04), Pose(Shoulder_R=J(pitch=6, yaw=10), Arm_R=J(pitch=22, yaw=56, roll=-10),
                                                                        Hand_R=J(flex=20), Tool_R=J(pitch=-30)))
    hit = mk_at(BODY(turn=-26, lean=2, crouch=0.1, shift=0.04, step=0.16), Pose(Shoulder_R=J(pitch=-14, yaw=-10), Arm_R=J(pitch=138, yaw=-44, roll=-16),
                                                                                  Hand_R=J(flex=14), Tool_R=J(pitch=24)))
    foll = mk_at(BODY(turn=-32, lean=0, crouch=0.1, step=0.18), Pose(Arm_R=J(pitch=154, yaw=-56, roll=-18), Hand_R=J(flex=20), Tool_R=J(pitch=28)))
    keys = [(0.0, MK_STANCE(), None), (s(2), wind, "slow"), (s(4), hit, "snap"), (s(7), foll, None), (s(13), MK_STANCE(), None)]
    return Clip("mk_oa_m1_2", s(13), keys, delays=SLASH_DELAYS)


def _mk_mirror(clip, name):
    return Clip(name, clip.length, [(t, p.mirrored(), sh) for t, p, sh in clip.keys], delays=SLASH_DELAYS)


def mk_oa_m1_2_l(): return _mk_mirror(mk_oa_m1_2(), "mk_oa_m1_2_l")
def mk_oa_m1_3_l(): return _mk_mirror(mk_m1_3(), "mk_oa_m1_3_l")
def mk_oa_m1_4_l(): return _mk_mirror(mk_m1_4(), "mk_oa_m1_4_l")


def MOUNTED(jab=0.0, sway=0.0, lean_back=0.0):
    """Sitting on the victim's shoulders facing the way it faces: the thighs out round its neck, the shins locked in
    front of its chest; bent over its head, both kama hooked down into its eyes. jab 0..1 drives the points in."""
    return Pose(
        Root=J(pitch=lean_back, roll=sway, pos=(0, 0.02, MOUNT_DROP)),
        Torso=J(pitch=-4 + jab * 2), Chest=J(pitch=-6 + jab * 3), Head=J(pitch=34),
        # arms over its head, the blades hooked down into its eyes; jab pulls them in
        # arms raised high over its head, very close together (almost parallel), the blades hooked down into its eyes
        # without crossing (solved for the tips at the eyes; option "C" chosen by the user)
        Shoulder_R=J(pitch=-6, yaw=16), Arm_R=J(pitch=148 - jab * 6, yaw=-6, roll=-15), Hand_R=J(flex=-8 + jab * 6), Tool_R=J(pitch=-36, yaw=146, roll=174),
        Shoulder_L=J(pitch=-6, yaw=-16), Arm_L=J(pitch=148 - jab * 6, yaw=6, roll=15), Hand_L=J(flex=-8 + jab * 6), Tool_L=J(pitch=-36, yaw=-146, roll=-174),
        Thigh_R=J(pitch=88, yaw=-12, roll=-10), Leg_R=J(flex=108), Thigh_L=J(pitch=88, yaw=12, roll=10), Leg_L=J(flex=108))


def mk_s1_mount():
    """22 ticks on the shoulders: the kama driven into the eyes (t4) and twisted, then held through the turn."""
    keys = [(0.0, MOUNTED(0.2), None), (s(2), MOUNTED(-0.3), "slow"), (s(S1_GOUGE), MOUNTED(1.0), "snap"), (s(6), MOUNTED(0.8, 4), None),
            (s(8), MOUNTED(0.9, -4), None), (s(13), MOUNTED(0.85, 6), None), (s(18), MOUNTED(0.9, -3), None), (s(22), MOUNTED(0.9), None)]
    return Clip("mk_s1_mount", s(22), keys, delays=SOFT_DELAYS, grounded=False)


def _fall_k(t):
    """How far the fall has gone at tick t (0..S1_FALL): it speeds up like a body toppling. Same curve on the server."""
    u = max(0.0, min(1.0, t / S1_FALL))
    return u * u


def mk_s1_fall():
    """24 ticks: still locked round its neck he throws himself backward and the two go over together (on the ground
    at t10), then he rolls back off it and comes up into the stance."""
    keys = []
    for tk in range(0, S1_FALL + 1, 2):
        k = _fall_k(tk)
        p = MOUNTED(0.9 - 0.5 * k).merged(Pose(Root=J(pitch=95 * k, pos=(0, 0.02, MOUNT_DROP + 0.02 * k)), Head=J(pitch=30 - 50 * k)))
        keys.append((s(tk), p, None))
    lying = MOUNTED(0.4).merged(Pose(Root=J(pitch=95, pos=(0, 0.02, -0.6)), Head=J(pitch=-20), Thigh_R=J(pitch=120, yaw=-20, roll=-10), Leg_R=J(flex=60),
                                    Thigh_L=J(pitch=120, yaw=20, roll=10), Leg_L=J(flex=60)))
    roll = MK_STANCE().merged(Pose(Root=J(pitch=30, pos=(0, -0.1, -0.52)), Torso=J(pitch=-26), Chest=J(pitch=-26), Head=J(pitch=30),
                                   Thigh_R=J(pitch=110, yaw=12, roll=-10), Leg_R=J(flex=125), Thigh_L=J(pitch=110, yaw=-12, roll=10), Leg_L=J(flex=125)))
    crouch = MK_STANCE().merged(BODY(lean=26, crouch=0.34)).merged(KAMA_ARMS())
    keys += [(s(13), lying, None), (s(17), roll, None), (s(20), crouch, None), (s(24), MK_STANCE(), None)]
    return Clip("mk_s1_fall", s(24), keys, delays=SOFT_DELAYS, grounded=False)


def GOUGED(shake=0.0, k=1.0):
    """The victim with him on its shoulders: head wrenched back, hands clawing up at its face, knees buckling."""
    return RELAXED().merged(Pose(
        Root=J(pos=(0, 0, -0.06 * k)), Torso=J(pitch=8 * k), Chest=J(pitch=10 * k + shake), Head=J(pitch=-34 * k, roll=shake * 2),
        Shoulder_R=J(pitch=-10, yaw=-6), Arm_R=J(pitch=150 * k, yaw=-30, roll=-20 + shake * 3), Hand_R=J(flex=110 * k),
        Shoulder_L=J(pitch=-10, yaw=6), Arm_L=J(pitch=150 * k, yaw=30, roll=20 - shake * 3), Hand_L=J(flex=110 * k),
        Thigh_R=J(pitch=14 * k, roll=-6), Leg_R=J(flex=26 * k), Thigh_L=J(pitch=10 * k, roll=6), Leg_L=J(flex=22 * k)))


def mk_s1_gouged():
    """Loop: held up under him, shaking."""
    keys = [(0.0, GOUGED(0), None), (s(3), GOUGED(3), None), (s(6), GOUGED(-3), None), (s(9), GOUGED(2), None), (s(12), GOUGED(0), None)]
    return Clip("mk_s1_gouged", s(12), keys, loop=True, delays=SOFT_DELAYS)


def mk_s1_toppled():
    """10 ticks: pulled over backward with him on top, flat on its back at t10 (the hips slide back 0.5 and drop)."""
    keys = []
    for tk in range(0, S1_FALL + 1, 2):
        k = _fall_k(tk)
        p = GOUGED(0, 1 - 0.5 * k).merged(Pose(Root=J(pitch=84 * k, pos=(0, -0.5 * k, -0.06 * (1 - k) - 0.6 * k)), Head=J(pitch=-34 + 10 * k)))
        keys.append((s(tk), p, None))
    return Clip("mk_s1_toppled", s(S1_FALL), keys, delays=SOFT_DELAYS, grounded=False)


MALAKOR = [mk_transform, mk_sheathe, mk_m1_1, mk_m1_2, mk_m1_3, mk_m1_4, mk_dash, mk_dash_x,
           mk_block_start, mk_block_hold, mk_block_impact,
           mk_s1_cut1, mk_s1_cut2, mk_s1_mount, mk_s1_fall, mk_s1_gouged, mk_s1_toppled, mk_s1_final, mk_s1_kick, mk_s1_rolled,
           mk_s2_storm, mk_s3_reaper, mk_s3_miss, mk_s3_final, mk_s4_stance, mk_s4_counter, mk_s4_counter_fin, mk_s4_pushed, mk_oa_m1_2, mk_oa_m1_2_l, mk_oa_m1_3_l, mk_oa_m1_4_l]
MALAKOR_LOCOMOTION = [mk_idle, mk_walk, mk_run]
