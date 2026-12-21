"""0.80: the third ability of Seiran's ultimate (C while it runs), after the user's three videos of one move, in order
"Video Project 26", "Video Project 23", "Video Project 23 (1)" (30 frames a second, tick = seconds * 20, one after the
other: 0, 188, 274). Ticks = combat/SrNovaSystem.java:
  part one: 2 the right knee drawn up; 4 the stamp (STAMP), sunk wide, held while the crystal opens, red then blue;
  108 the right forearm raised before his face (ARM); 116 sunk deep, both fists at the chest (STANCE), held while the
  red copies come up round him; 174 the right palm held out open (PALM).
  part two: the blows into the air (BLOWS: straights, hooks, from below, from above, the wide sweeps), 243 upright,
  smiling (SMILE); 262 drawn back (SEAL); 268 the great straight (GREAT), held out through part three.
  part three: 336 (LAUNCH) he lets it go and stands easy.
The target never leaves the ground and never stands in the crystal: shoved out past it by the stamp, it waits on guard,
is rocked by every shot of light (HITS), slumps, and at LAUNCH skids away on its feet and goes down on its back (LAND)."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P, _both_arms
from anims_seiran import STANCE, BARRAGE_DELAYS, s
from anims_seiran_combo import _lunge, _horse, reel
import anims_seiran_dragon as D

STAMP, EYES, ARM, STANCE_T, ROOM, PALM = 4, 102, 108, 116, 126, 174
PART2, SMILE, SEAL, GREAT, PART3 = 188, 243, 262, 268, 274
LAUNCH, LAND, LEN, GETUP, VLEN, MISS_LEN = 336, 344, 360, 376, 392, 30
#: the blows into the air: (tick, kind, arm); S = straight, K = hook, U = from below, H = from above, W = the arm swept wide
BLOWS = ((190, "W", "R"), (194, "S", "R"), (202, "S", "L"), (205, "S", "R"), (208, "S", "L"), (212, "K", "R"), (215, "K", "L"), (218, "U", "R"),
         (221, "H", "L"), (231, "S", "R"), (234, "S", "L"), (237, "S", "R"), (240, "W", "R"), (248, "S", "L"), (251, "S", "R"), (254, "S", "L"),
         (257, "S", "R"), (260, "S", "L"))
HITS = tuple(range(280, 306))


def _knee():
    """The right knee drawn up high before the stamp, the arms out to keep him steady."""
    return P(_w(turn=8, lean=4, crouch=0.15), _arm("R", 40, yaw=30, roll=-50, flex=70), _arm("L", 40, yaw=30, roll=-50, flex=70)).merged(
        Pose(Thigh_R=J(pitch=100, yaw=-6, roll=-8), Leg_R=J(flex=112), Thigh_L=J(pitch=6, roll=6), Leg_L=J(flex=14), Head=J(pitch=10)))


def _stamped(k=0.0):
    """Sunk wide on the stamp, the fists down at his sides, the head bowed."""
    return P(_w(lean=12, crouch=0.95), _both_arms(-26, yaw=-8, roll=-40, flex=22 + 4 * k)).merged(_horse(64, 40, 98)).merged(Pose(Head=J(pitch=10 + 4 * k)))


def _shield(k=0.0):
    """The right forearm raised across before his face, the left fist under its elbow."""
    return P(_w(turn=12, lean=2, crouch=0.55), _arm("R", 142 + 2 * k, yaw=34, roll=-18, flex=118), _arm("L", 72, yaw=42, roll=-10, flex=122)).merged(
        _horse(48, 32, 72)).merged(Pose(Head=J(pitch=6, yaw=-6)))


def _deep(k=0.0):
    """Sunk deep and wide, both fists at his chest, the left a little ahead."""
    return P(_w(turn=6, lean=4, crouch=0.95), _arm("L", 70, yaw=24, roll=-12, flex=116), _arm("R", 34, yaw=12, roll=-22, flex=128)).merged(
        _horse(70 + 2 * k, 44, 100)).merged(Pose(Head=J(pitch=-2 - 2 * k)))


def _palm(k=0.0):
    """The right palm held out open before him, the left fist at the hip."""
    return P(_w(turn=30, lean=6, crouch=0.8, fwd=0.06, shift=-0.3), _arm("R", 92 + k, yaw=6, roll=-6, flex=0, sh=(10, 16)), _arm("L", -6, yaw=-14, roll=-34, flex=110)).merged(
        _horse(60, 40, 90)).merged(Pose(Head=J(yaw=-14, pitch=2)))


def _straight(side, over=0.0):
    """A straight into the air before him, the whole side behind it."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=(46 + 14 * over) * q, lean=12, crouch=0.62, fwd=0.14, shift=-0.6 * q), _arm(side, 92 + 4 * over, yaw=6, roll=-8, flex=4, sh=(12, 22 + 6 * over)),
             _arm(o, 20, yaw=-20, roll=-46, flex=118)).merged(D._step(side, 0.4))


def _back(side):
    """Drawn back for the next one."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=-38 * q, lean=8, crouch=0.66, shift=0.5 * q), _arm(side, 10, yaw=-10, roll=-40, flex=122), _arm(o, 70, yaw=24, roll=-14, flex=60)).merged(_horse(56, 30, 84))


def _sweep(side, k):
    """The arm swept wide across the air, from the other side out to its own; k = 0 at the start, 1 out at the end."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=(50 - 110 * k) * q, lean=12, crouch=0.6, shift=(-0.5 + k) * q), _arm(side, 92, yaw=(60 - 140 * k), roll=-10 - 40 * k, flex=8),
             _arm(o, 10, yaw=-10, roll=-50, flex=100)).merged(_horse(52, 34, 80))


def _upright(k=0.0):
    """Up straight, the arms loose, the head a little back: smiling."""
    return P(_w(turn=10, lean=-4, crouch=0.2), _both_arms(-4, yaw=0, roll=-26, flex=34)).merged(Pose(Head=J(pitch=-8 - 3 * k, yaw=-10)))


def _drawn(k=0.0):
    """The right drawn far back, the left out to aim, sunk."""
    return P(_w(turn=-70, lean=16 + 4 * k, crouch=0.92, shift=0.9), _arm("R", 0, yaw=-24, roll=-46, flex=128), _arm("L", 84, yaw=18, roll=-10, flex=14)).merged(_horse(72, 30, 100))


def _great(k=0.0):
    """All of him behind the right, held out; k = trembling."""
    return P(_w(turn=64 + 2 * k, lean=20, crouch=0.8, fwd=0.24, shift=-0.9), _arm("R", 90 + 2 * k, yaw=4, roll=-4, flex=2, sh=(16, 26)),
             _arm("L", -40 + 4 * k, yaw=-6, roll=-50, flex=70)).merged(_lunge(84, 96, -50, 6))


def _blow(kind, side, over=0.0):
    if kind == "S":
        return _straight(side, over)
    if kind == "W":
        return _sweep(side, 1.0 + 0.08 * over)
    return D._blow(kind, side, 0.0, over)


def _wind(kind, side):
    if kind == "S":
        return _back(side)
    if kind == "W":
        return _sweep(side, 0.0)
    return D._wind(kind, side)


def _keys(miss=False):
    k = [(0.0, STANCE(), None)]

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    key(2, _knee(), "slow")
    key(STAMP - 0.4, _knee().merged(Pose(Thigh_R=J(pitch=80, yaw=-6, roll=-8), Leg_R=J(flex=60))))
    key(STAMP, _stamped(), "snap")
    if miss:
        key(9, _stamped(1.0))
        key(12.6, _back("R"), None)
        key(14, _straight("R"), "snap")
        key(17.6, _back("L"), None)
        key(19, _straight("L"), "snap")
        key(21, _straight("L", 0.5))
        key(MISS_LEN, STANCE(), "slow")
        return k
    for i, t in enumerate(range(16, 100, 14)):
        key(t, _stamped((-1) ** i), "slow")
    key(EYES, _stamped(1.0))
    key(ARM - 1.2, _stamped(1.5), None)
    key(ARM, _shield(), "snap")
    key(ARM + 5, _shield(1.0))
    key(STANCE_T - 0.8, _shield(1.5))
    key(STANCE_T, _deep(), "snap")
    for i, t in enumerate(range(124, 172, 8)):
        key(t, _deep((-1) ** i), "slow")
    key(PALM - 1.5, _deep(1.0), None)
    key(PALM, _palm(), "snap")
    key(PALM + 6, _palm(1.0))
    key(PART2 - 2.5, _palm(2.0))
    for t, kind, side in BLOWS:
        key(t - 1.4, _wind(kind, side), None)
        key(t, _blow(kind, side), "snap")
        key(t + 1.0, _blow(kind, side, 0.6))
        if t == 221:
            key(226, _back("R"), "slow")
        if t == 240:
            key(SMILE, _upright(), "slow")
            key(245, _upright(1.0))
    key(SEAL, _drawn(), "slow")
    key(SEAL + 4, _drawn(1.0))
    key(GREAT - 1.5, _drawn(1.2))
    key(GREAT, _great(), "snap")
    i = 0
    t = GREAT + 3.0
    while t < LAUNCH - 1:
        key(t, _great((-1) ** i))
        i += 1
        t += 3.0
    key(LAUNCH, _great(2.0))
    key(LAUNCH + 8, STANCE(), "slow")
    key(LEN, STANCE(), "slow")
    return k


def sr_u5():
    return Clip("sr_u5", s(LEN), _keys(), delays=BARRAGE_DELAYS)


def sr_u5_miss():
    """Nobody in reach: the stamp, two blows into the air, and back on guard."""
    return Clip("sr_u5_miss", s(MISS_LEN), _keys(miss=True), delays=BARRAGE_DELAYS)


def _lying(**o):
    p = D._laid(**o)
    q = dict(p["Root"], tilt=0)
    q["pitch"] -= 360
    return p.merged(Pose(Root=q))


def sr_u5_victim():
    k = []

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    guard = reel(-6, knees=0.45, arms=(56, 14, 96), step=18)
    key(0, guard)
    key(STAMP, guard)
    # ---- shoved out past the crystal by the stamp, skidding on its feet, the arms up before its face
    key(STAMP + 0.5, reel(34, head=24, knees=0.55, arms=(96, 30, 110), step=10), "snap")
    key(STAMP + 6, reel(20, head=10, knees=0.7, arms=(90, 26, 116), step=14))
    key(STAMP + 12, guard, "slow")
    # ---- on guard, looking round
    for i, t in enumerate(range(26, PART3, 16)):
        key(t, reel(-6 + 4 * (i % 2), knees=0.45, look=18 * (-1) ** i, arms=(56, 14, 96), step=18), "slow")
    # ---- struck by every shot of light, its feet on the ground all the time
    for i, t in enumerate(HITS):
        q = 1 if i % 2 == 0 else -1
        b = 26 + 10 * (i % 3) + 0.4 * i
        key(t + 0.4, reel(b, turn=14 * q, side=8 * q, head=30 + 4 * (i % 2), knees=0.35 + 0.006 * i, arms=(-6, 70 + 10 * q, 24), arms_l=(-6, 70 - 10 * q, 24), step=10), "snap")
    # ---- slumped, still standing
    key(HITS[-1] + 4, reel(-30, head=-26, knees=0.85, arms=(10, 20, 30), step=12), "slow")
    key(LAUNCH - 1, reel(-34, head=-30, knees=0.9, arms=(6, 18, 30), step=12))
    # ---- it goes off: skidding back on its feet, then down on its back
    key(LAUNCH + 0.5, reel(64, head=56, knees=0.2, arms=(30, 70, 20), step=6), "snap")
    key(LAUNCH + 4, reel(70, head=60, knees=0.3, arms=(60, 70, 20), step=4))
    key(LAND - 1.5, G(Root=J(pitch=60, lift=0.12), Torso=J(pitch=-10), Chest=J(pitch=-8), Head=J(pitch=20), Arm_R=J(pitch=110, roll=-30), Hand_R=J(flex=20), Arm_L=J(pitch=116, roll=34),
                      Hand_L=J(flex=20), Thigh_R=J(pitch=40, roll=-8), Leg_R=J(flex=30), Thigh_L=J(pitch=26, roll=10), Leg_L=J(flex=40)))
    key(LAND, _lying(arms=40, legs=34))
    key(LAND + 2, _lying(lift=0.18, pitch=462, arms=70, legs=60))
    key(LAND + 4.4, _lying())
    key(GETUP, _lying())
    key(GETUP + 5, G(Root=J(pitch=34, lift=0.0), Torso=J(pitch=-30), Chest=J(pitch=-24), Head=J(pitch=-14), Arm_R=J(pitch=-34, roll=-26), Hand_R=J(flex=14), Arm_L=J(pitch=-30, roll=30), Hand_L=J(flex=18),
                     Thigh_R=J(pitch=112, roll=-12), Leg_R=J(flex=104), Thigh_L=J(pitch=86, roll=14), Leg_L=J(flex=40)), "slow")
    key(GETUP + 10.5, reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow")
    key(VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return Clip("sr_u5_victim", s(VLEN), k, delays=BARRAGE_DELAYS)


def sr_u5_dead():
    return Clip("sr_u5_dead", s(40), [(0.0, _lying(), None), (s(40), _lying(), None)])


NOVA_CLIPS = [sr_u5, sr_u5_miss, sr_u5_victim, sr_u5_dead]
