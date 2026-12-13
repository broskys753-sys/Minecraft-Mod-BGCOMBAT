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


def mk_s1_final():
    """18 ticks: he comes out of the smoke already crossed and holds it 0.3 s (t0-6); both arms sweep open at once,
    one level scissor cut through the neck (impact t8); then both kama turn once in his hands while he settles back
    into the stance (t8-18, 0.5 s)."""
    a = mix(F_CUT(1.0), MK_STANCE(), 0.35)
    b = mix(F_CUT(1.0), MK_STANCE(), 0.7)
    stance = MK_STANCE()

    def tools(p, k, turn):
        q = Pose()
        for j in p:
            q[j] = dict(p[j])
        for t, src in (("Tool_R", _F_TOOL_R), ("Tool_L", _F_TOOL_L)):
            dst = dict(stance.get(t, {}))
            q[t] = {c: src.get(c, 0.0) * (1 - k) + dst.get(c, 0.0) * k for c in set(src) | set(dst)}
            q[t]["pitch"] = q[t].get("pitch", 0.0) - turn
        return q
    keys = [(0.0, F_CROSSED(0.0), None), (s(S1_F_HOLD), F_CROSSED(1.0), "slow"), (s(S1_F_CUT), F_CUT(0.0), "snap"),
            (s(10), F_CUT(1.0), None),
            (s(12.5), tools(a, 0.3, 120), None), (s(15), tools(b, 0.65, 240), None), (s(S1_F_END), tools(stance, 1.0, 360), None)]
    return Clip("mk_s1_final", s(S1_F_END), keys, delays=SLASH_DELAYS)


# ---------------------------------------------------------------------------- ability 2 - the storm of cuts (X)
# Timings shared with MkStormSystem (CombatConfig): the wind-up S2_WIND, the storm S2_TICKS, then S2_END to settle.
S2_WIND, S2_TICKS, S2_END = 5, 60, 8


def S2_ARCHED(turn=0.0, bounce=0.0):
    """Back arched, chest thrown up and out, head back, knees bent wide: the body the storm is cut from."""
    return MK_STANCE().merged(Pose(
        Root=J(pitch=4 + bounce * 2, yaw=turn, pos=(0, 0, -0.12 - bounce * 0.03)),
        Torso=J(pitch=13 + bounce * 2, yaw=turn * 0.4), Chest=J(pitch=12 + bounce * 2, yaw=turn * 0.5), Head=J(pitch=-12),
        Thigh_R=J(pitch=34, yaw=16, roll=-14), Leg_R=J(flex=58), Thigh_L=J(pitch=34, yaw=-16, roll=14), Leg_L=J(flex=58)))


def _storm_arm(r, side):
    """One wild oblique cut position for an arm (side 1 = right, -1 = left): anywhere from low behind to high over."""
    pitch = r.uniform(-20, 175)
    yaw = r.uniform(-75, 60)
    roll = r.uniform(-35, 35)
    tool = r.uniform(-40, 40)
    flex = r.uniform(5, 50)
    if side > 0:
        return {"Arm_R": J(pitch=pitch, yaw=yaw, roll=roll), "Hand_R": J(flex=flex), "Tool_R": J(pitch=tool, roll=r.uniform(-30, 30))}
    return {"Arm_L": J(pitch=pitch, yaw=-yaw, roll=-roll), "Hand_L": J(flex=flex), "Tool_L": J(pitch=tool, roll=r.uniform(-30, 30))}


def mk_s2_storm():
    """S2_WIND + S2_TICKS + S2_END ticks: he arches back and raises both kama, then for 3 s cuts wildly, obliquely,
    every way, the two arms out of step (a new cut every ~2.5 ticks for each), the body twisting under them; then he
    comes back down into the stance."""
    import random
    r = random.Random(77)
    keys = [(0.0, MK_STANCE(), None)]
    wind = S2_ARCHED().merged(Pose(Shoulder_R=J(pitch=-12, yaw=-8), Arm_R=J(pitch=160, yaw=-30, roll=-20), Hand_R=J(flex=40),
                                   Shoulder_L=J(pitch=-12, yaw=8), Arm_L=J(pitch=160, yaw=30, roll=20), Hand_L=J(flex=40)))
    keys.append((s(S2_WIND), wind, "slow"))
    t = S2_WIND + 1.5
    i = 0
    right = {}
    left = {}
    while t < S2_WIND + S2_TICKS - 1:
        # each key moves one arm to a new cut (alternating), the other keeps going where it was headed
        if i % 2 == 0:
            right = _storm_arm(r, 1)
        else:
            left = _storm_arm(r, -1)
        p = S2_ARCHED(turn=r.uniform(-22, 22), bounce=r.uniform(0, 1)).merged(Pose(**right)).merged(Pose(**left))
        keys.append((s(t), p, "snap"))
        t += r.uniform(1.1, 1.6)
        i += 1
    keys.append((s(S2_WIND + S2_TICKS), wind, None))
    keys.append((s(S2_WIND + S2_TICKS + S2_END), MK_STANCE(), "slow"))
    return Clip("mk_s2_storm", s(S2_WIND + S2_TICKS + S2_END), keys, delays=SOFT_DELAYS)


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
           mk_s1_cut1, mk_s1_cut2, mk_s1_mount, mk_s1_fall, mk_s1_gouged, mk_s1_toppled, mk_s1_final,
           mk_s2_storm, mk_oa_m1_2, mk_oa_m1_2_l, mk_oa_m1_3_l, mk_oa_m1_4_l]
MALAKOR_LOCOMOTION = [mk_idle, mk_walk, mk_run]
