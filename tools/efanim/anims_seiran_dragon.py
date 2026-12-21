"""0.71: Seiran's ability 4 (G), after the user's three reference videos of one move (30 frames a second, tick =
(frame - 10) / 1.5). Ticks = combat/SrDragonSystem.java:
  0-7 low, the right fist wound up behind; twelve quick blows, walking the target back (HITS: U = thrown up from below,
  H = brought down from overhead, K = a hook out of a hop); 66 the right sunk into the belly and held there, the light
  gathered round it; 91-107 flat in the air, spinning about his own length like a drill, the target turning with him;
  108 down, 110 up from the ground with everything (the target leaves it), 112 the blast; 116-130 crouched in the hole,
  then up and on guard (140).
sr_s4_victim is the target's: beaten back, folded, turned in the air, thrown up, down again at LAND and left there."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P
from anims_seiran import STANCE, BARRAGE_DELAYS, s
from anims_seiran_combo import _lunge, _horse, reel

#       tick  kind side hop
HITS = [(8, "U", "R", 0.0), (16, "H", "L", 0.0), (21, "K", "R", 0.30), (25, "U", "L", 0.34), (29, "U", "R", 0.0), (35, "H", "L", 0.0),
        (38, "K", "R", 0.36), (43, "U", "L", 0.26), (48, "U", "R", 0.0), (52, "U", "L", 0.12), (56, "U", "R", 0.0), (60, "H", "L", 0.0)]
HEAVY, GATHER, SPIN0, SPIN1, LOW, UPPER, CROUCH, RISE, LAND, LEN = 66, 84, 91, 107, 108.6, 110.6, 116, 130, 138, 140
GETUP, VLEN = 172, 188
MISS_LEN = 24


def _o(side):
    return "L" if side == "R" else "R"


def _step(side, deep=0.0):
    """The foot of the fist's side behind, the other one well ahead."""
    f, b = ("L", "R") if side == "R" else ("R", "L")
    q = 1 if f == "L" else -1
    return Pose(**{"Thigh_" + f: J(pitch=64 + 14 * deep, yaw=-6 * q, roll=10 * q), "Leg_" + f: J(flex=76 + 14 * deep),
                   "Thigh_" + b: J(pitch=-32 - 10 * deep, yaw=8 * q, roll=-10 * q), "Leg_" + b: J(flex=26 - 12 * deep)})


def _wind(kind, side):
    q = 1 if side == "R" else -1
    o = _o(side)
    if kind == "U":      # sunk low, the fist down behind the hip
        return P(_w(turn=-52 * q, lean=34, crouch=0.92, shift=0.9 * q), _arm(side, -44, yaw=-6, roll=-34, flex=74), _arm(o, 74, yaw=26, roll=-14, flex=104)).merged(_horse(70, 30, 100))
    if kind == "H":      # drawn up, the fist high behind the head
        return P(_w(turn=-40 * q, lean=-10, crouch=0.42, shift=0.6 * q), _arm(side, 172, yaw=-10, roll=-26, flex=64, sh=(14, -6)), _arm(o, 64, yaw=20, roll=-16, flex=96)).merged(_step(side, -0.6))
    return P(_w(turn=-58 * q, lean=14, crouch=0.7, shift=0.6 * q), _arm(side, 40, yaw=-34, roll=-80, flex=92), _arm(o, 72, yaw=22, roll=-10, flex=110)).merged(_horse(56, 24, 84))


def _blow(kind, side, hop, over=0.0):
    """over = 1: carried through."""
    q = 1 if side == "R" else -1
    o = _o(side)
    if kind == "U":
        p = P(_w(turn=(44 + 12 * over) * q, lean=16 - 12 * over, crouch=0.74 - 0.14 * over, fwd=0.16, shift=-0.8 * q), _arm(side, 106 + 40 * over, yaw=8 + 4 * over, roll=-12, flex=26 + 6 * over, sh=(18, 20)),
              _arm(o, -30, yaw=-6, roll=-46, flex=92)).merged(_step(side, 0.5))
    elif kind == "H":
        p = P(_w(turn=(48 + 8 * over) * q, lean=36 + 14 * over, crouch=0.72 + 0.14 * over, fwd=0.18, shift=-0.7 * q), _arm(side, 84 - 46 * over, yaw=10 + 12 * over, roll=-6, flex=12 + 10 * over, sh=(12, 18)),
              _arm(o, -38, yaw=-6, roll=-52, flex=70)).merged(_step(side, 0.8))
    else:
        p = P(_w(turn=(58 + 26 * over) * q, lean=14, crouch=0.44, fwd=0.12, shift=-0.6 * q), _arm(side, 88, yaw=30 + 34 * over, roll=-30, flex=42 + 20 * over, sh=(6, 20)),
              _arm(o, 20, yaw=-24, roll=-56, flex=112)).merged(_step(side, -0.2))
    if hop:              # off the ground, the knees drawn up after him
        f = "L" if side == "R" else "R"
        p = p.merged(Pose(**{"Root": dict(p["Root"], lift=hop), "Thigh_" + f: J(pitch=70, roll=8 * q), "Leg_" + f: J(flex=98), "Thigh_" + _o(f): J(pitch=-14, roll=-8 * q), "Leg_" + _o(f): J(flex=72)}))
    return p


def _plant(k=0.0, low=0.0):
    """The right buried in the belly, all of him behind it; k = trembling, low = the fist drawn down to gather the light."""
    return P(_w(turn=50 + 3 * k, lean=32 + 8 * low, crouch=0.86 + 0.14 * low, fwd=0.26, shift=-0.8), _arm("R", 78 - 40 * low, yaw=10, roll=-6, flex=10 + 26 * low, sh=(14, 20)),
             _arm("L", -48 + 4 * k, yaw=-6, roll=-44, flex=64 + 8 * k)).merged(_lunge(84, 92 + 8 * low, -48, 8 + 20 * low))


def _drill(tilt, lift, arms=1.0):
    """Flat in the air, the fist ahead; tilt = how far round his own length."""
    return G(Root=J(pitch=-84, tilt=tilt, lift=lift, pos=(0, -0.62, 0)), Torso=J(pitch=-4), Chest=J(pitch=2, yaw=14), Head=J(pitch=34), Arm_R=J(pitch=166, roll=-4), Hand_R=J(flex=4),
             Arm_L=J(pitch=20 + 40 * (1 - arms), roll=26), Hand_L=J(flex=70), Thigh_R=J(pitch=-6, roll=-3), Leg_R=J(flex=10), Thigh_L=J(pitch=26, roll=5), Leg_L=J(flex=64))


def _turned(p, tilt, lift=0.0):
    return p.merged(Pose(Root=dict(p["Root"], tilt=tilt, lift=lift)))


def _kneel(k=0.0):
    """In the hole: on one knee almost, the fist that did it held before him, his head down; k = breathing."""
    return P(_w(turn=16, lean=34 + 4 * k, crouch=1.08), _arm("R", 46 + 3 * k, yaw=18, roll=-12, flex=66), _arm("L", 8, yaw=0, roll=-40, flex=60)).merged(_horse(82, 26, 118)).merged(
        Pose(Thigh_R=J(pitch=10, yaw=10, roll=-12), Leg_R=J(flex=104), Head=J(pitch=6 + 4 * k, yaw=-8)))


def _keys(last=99):
    k = [(0.0, STANCE(), None)]

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    prev = 0
    for i, (t, kind, side, hop) in enumerate(HITS):
        gap = t - prev
        w = _wind(kind, side)
        if i == 0:
            key(4.2, w, "slow")
            key(6.4, w.merged(Pose(Chest=dict(w["Chest"], yaw=w["Chest"]["yaw"] - 6))))
        else:
            if gap >= 6:
                key(prev + 2.6, _blow(*HITS[i - 1][1:3], 0.0, 1.0).merged(Pose(Root=dict(_blow(*HITS[i - 1][1:3], 0.0, 1.0)["Root"], lift=0.0))))
            key(t - min(2.0, gap * 0.45), w if not hop else w.merged(Pose(Root=dict(w["Root"], lift=0.0))), None)
        key(t, _blow(kind, side, hop), "snap")
        key(t + 0.9, _blow(kind, side, hop * 0.8, 0.8))
        prev = t
    # ---- 66: the one that stays in
    w = _wind("U", "R")
    key(63.4, w.merged(_lunge(60, 84, -30, 40)), None)
    key(64.8, w)
    key(HEAVY, _plant(), "snap")
    key(67.6, _plant(0.6))
    for i in range(8):
        key(69.5 + 1.8 * i, _plant((-1) ** i * (0.3 + 0.1 * i)))
    key(GATHER + 1.5, _plant(0.4, 0.75), "slow")
    key(SPIN0 - 1.8, _plant(-0.4, 1.0))
    # ---- 91: off the ground, and round
    key(SPIN0 + 1.0, _drill(-70, 0.55, 0.3), "slow")
    n = 6
    for i in range(n + 1):
        key(SPIN0 + 2 + i * 2.2, _drill(-150 - i * 215, 0.80 + 0.10 * (i % 2)), "linear" if i else None)
    end = -1440
    # ---- 108: down into a knot, the fist at the ground; 110: up
    coil = P(_w(turn=-50, lean=58, crouch=1.16, shift=0.6), _arm("R", 4, yaw=10, roll=-18, flex=14), _arm("L", 60, yaw=30, roll=-18, flex=100)).merged(_horse(88, 32, 120))
    key(LOW, _turned(coil, end), None)
    up = P(_w(turn=52, lean=-16, crouch=0.1, fwd=0.10, shift=-0.6), _arm("R", 168, yaw=8, roll=-6, flex=4, sh=(20, 16)), _arm("L", -30, yaw=-6, roll=-40, flex=58)).merged(
        Pose(Thigh_L=J(pitch=34, roll=8), Leg_L=J(flex=52), Thigh_R=J(pitch=-22, roll=-6), Leg_R=J(flex=10), Head=J(pitch=-30, yaw=-20)))
    key(UPPER, _turned(up, end, 0.10), "snap")
    key(112.4, _turned(up.merged(Pose(Arm_R=J(pitch=176, yaw=12, roll=-8), Hand_R=J(flex=10))), end, 0.16))
    key(CROUCH, _turned(_kneel(), end), None)
    key(CROUCH + 6, _turned(_kneel(1.0), end), "slow")
    key(RISE, _turned(_kneel(-0.3), end), "slow")
    key(LEN, _turned(STANCE(), end), "slow")
    return [q for q in k if q[0] <= s(last) + 1e-6] if last < 99 else k


def sr_s4():
    return Clip("sr_s4", s(LEN), _keys(), delays=BARRAGE_DELAYS)


def sr_s4_miss():
    """24 ticks: the first two blows, and nobody there."""
    return Clip("sr_s4_miss", s(MISS_LEN), _keys(16.9) + [(s(MISS_LEN), STANCE(), "slow")], delays=BARRAGE_DELAYS)


def sr_s4_victim():
    """188 ticks: the whole move, then on its back till GETUP."""
    k = []

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    guard = reel(0, knees=0.35, arms=(52, 14, 100), step=14)
    key(0, guard)
    key(7.2, guard)
    # how each blow leaves it: right on the blow / a moment after
    U1, U2 = dict(back=44, head=52, knees=0.2, arms=(-10, 62, 30)), dict(back=30, head=30, knees=0.35, arms=(4, 54, 40))
    H1, H2 = dict(back=-72, head=-18, knees=0.6, arms=(60, 22, 16)), dict(back=-84, head=-10, knees=0.75, arms=(74, 20, 10))
    K1, K2 = dict(back=-16, head=4, knees=0.5, arms=(16, 48, 30)), dict(back=-34, head=-4, knees=0.75, arms=(36, 34, 30))
    side = {"R": 1, "L": -1}
    for i, (t, kind, sd, hop) in enumerate(HITS):
        a, b = {"U": (U1, U2), "H": (H1, H2), "K": (K1, K2)}[kind]
        q = side[sd]
        tw = {"U": 14, "H": 10, "K": 54}[kind] * q
        st = 16 if i % 2 else -10
        key(t + 0.35, reel(turn=tw, side=(26 if kind == "K" else 8) * q, look=tw * 0.7, step=st, lift=0.22 if kind == "U" else 0.0, **a), "snap")
        nxt = HITS[i + 1][0] if i + 1 < len(HITS) else HEAVY
        key(t + min(2.6, (nxt - t) * 0.62), reel(turn=tw * 0.6, side=(14 if kind == "K" else 4) * q, look=tw * 0.4, step=-st, **b))
    # ---- folded over the fist, held there, shaken
    fold = lambda d, l=0.08: reel(-82 + 3 * d, turn=5 * d, side=3 * d, head=-4 + 5 * d, knees=0.5, arms=(66 + 5 * d, 22, 14 - 3 * d), step=8 * d, lift=l)
    key(HEAVY + 0.35, fold(0, 0.16), "snap")
    for i in range(9):
        key(68.4 + 2.2 * i, fold((-1) ** i))
    key(SPIN0 - 0.5, fold(0))

    # ---- taken round by the drill: limbs flung out, head over heels about the line between them
    def whirl(tilt, lift, o):
        return G(Root=J(tilt=tilt, lift=lift, pitch=8 * o, yaw=12 * o), Torso=J(pitch=14 * o), Chest=J(pitch=12 * o, yaw=8 * o), Head=J(pitch=20 * o), Arm_R=J(pitch=20 * o, roll=-104 - 16 * o), Hand_R=J(flex=24),
                 Arm_L=J(pitch=-20 * o, roll=96 - 16 * o), Hand_L=J(flex=30), Thigh_R=J(pitch=20 * o, roll=-34), Leg_R=J(flex=30), Thigh_L=J(pitch=-20 * o, roll=30), Leg_L=J(flex=40))

    key(SPIN0 + 1.4, whirl(50, 0.35, -1), None)
    for i in range(7):
        key(SPIN0 + 2.2 + i * 2.2, whirl(110 + i * 146, 0.62 + 0.06 * (i % 2), (-1) ** i), "linear")
    key(LOW + 0.6, reel(-40, head=-6, knees=0.8, arms=(50, 40, 20), step=10).merged(Pose(Root=dict(reel(-40, knees=0.8)["Root"], tilt=1080, lift=0.15))), None)

    # ---- up, arched, turning over backwards slowly; it comes down on its back
    def flung(pitch, o):
        return G(Root=J(pitch=pitch, tilt=1080, lift=0.10), Torso=J(pitch=20 * o), Chest=J(pitch=18 * o), Head=J(pitch=26 * o), Arm_R=J(pitch=-20 + 60 * (1 - o), roll=-70), Hand_R=J(flex=20),
                 Arm_L=J(pitch=-6 + 50 * (1 - o), roll=80), Hand_L=J(flex=26), Thigh_R=J(pitch=-14 + 30 * (1 - o), roll=-16), Leg_R=J(flex=34), Thigh_L=J(pitch=10 + 26 * (1 - o), roll=18), Leg_L=J(flex=52))

    key(UPPER + 0.4, flung(40, 1.0), "snap")
    key(115, flung(96, 1.0))
    key(124, flung(250, 0.5))
    key(133, flung(400, 0.3))
    key(LAND, _laid())
    # ---- one bounce, then it lies there
    key(LAND + 1.8, _laid(lift=0.20, pitch=442, arms=52, legs=30))
    key(LAND + 3.8, _laid())
    key(LAND + 4.8, _laid(lift=0.04, arms=20, legs=10))
    key(LAND + 6, _laid())
    key(GETUP, _laid())

    # ---- sits up, a knee under it, on its feet
    def up(p):
        q = dict(p["Root"])
        return p.merged(Pose(Root=dict(q, pitch=360 + q.get("pitch", 0.0), tilt=1080, lift=0.0)))

    key(GETUP + 5, G(Root=J(pitch=360 + 34, tilt=1080, lift=0.0), Torso=J(pitch=-30), Chest=J(pitch=-24), Head=J(pitch=-14), Arm_R=J(pitch=-34, roll=-26), Hand_R=J(flex=14), Arm_L=J(pitch=-30, roll=30), Hand_L=J(flex=18),
                     Thigh_R=J(pitch=112, roll=-12), Leg_R=J(flex=104), Thigh_L=J(pitch=86, roll=14), Leg_L=J(flex=40)), "slow")
    key(GETUP + 10.5, up(reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34)), "slow")
    key(VLEN, up(reel(0, knees=0.3, arms=(40, 14, 84), step=12)), "slow")
    return Clip("sr_s4_victim", s(VLEN), k, delays=BARRAGE_DELAYS)


def _laid(lift=0.0, pitch=450, arms=8, legs=2):
    """On its back, arms thrown wide."""
    return G(Root=J(pitch=pitch, tilt=1080, lift=lift), Torso=J(pitch=-2), Chest=J(pitch=-2), Head=J(pitch=-4, yaw=24), Arm_R=J(pitch=arms, roll=-72), Hand_R=J(flex=16), Arm_L=J(pitch=arms + 4, roll=58), Hand_L=J(flex=34),
             Thigh_R=J(pitch=legs, roll=-14), Leg_R=J(flex=4), Thigh_L=J(pitch=legs + 12, roll=16), Leg_L=J(flex=26))


def sr_s4_dead():
    """Killed by it: it stays as it fell."""
    return Clip("sr_s4_dead", s(40), [(0.0, _laid(), None), (s(40), _laid(), None)])


DRAGON = [sr_s4, sr_s4_miss, sr_s4_victim, sr_s4_dead]
