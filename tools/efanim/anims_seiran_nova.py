"""0.104: the third ability of Seiran's ultimate (C while it runs), after the user's "Video Project 19" (30 frames a second, one take:
tick = 2 + frame / 1.5). Ticks = combat/SrNovaSystem.java:
  2 the right knee up, 5 the stamp; 6 (BUST) the left hand behind his head, the right arm across; 16.7 (ROOM) sunk wide, the right
  palm up before him, held while the copies come up; 36.7 (PALM) the open hand reached out, 44 closed, 48.7 the eye;
  0.105: from 54 (FIRST) to 108 a blow every 2 ticks without a rest (PUNCHES), 110 the axe kick, 114 the seal; 120.7 (BURST) the fist up at the target in the air, 146 (LAST) once more;
  196.7 (SMILE) leaning into the camera, 213.7 (FALL) on one knee in the hole, up and on guard by 226.
The target waits outside the crystal, is in the air from the white of 117 on, struck at every one of HITS, falls from FALL and lies on its back
from LAND till GETUP."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P, _both_arms
from anims_seiran import STANCE, BARRAGE_DELAYS, s
from anims_seiran_combo import _lunge, _horse, reel
from anims_seiran_compass import _open
import anims_seiran_dragon as D

STAMP, BUST, ROOM, PALM, CLENCH, EYE, FIRST = 5, 6, 16.7, 36.7, 44, 48.7, 54
# 0.106: two kicks break the volley (when they land, the leg, how high); the two punches each takes the place of are left out
KICKS = ((73, "R", 0.0), (99, "L", 1.0))
PUNCHES = tuple(t for t in range(54, 109, 2) if all(abs(t - k[0]) > 1 for k in KICKS))
SEAL, BURST, LAST, SMILE, FALL, LAND, LEN = 114, 120.7, 146, 196.7, 213.7, 226, 230
GETUP, VLEN, MISS_LEN = 248, 264, 30
HITS = (150, 154, 157, 161, 163, 166, 169, 173, 175, 177, 179, 181, 182, 183, 184, 185, 186, 187, 188, 189, 190, 191, 192)


def _at(p, yaw=0.0, pitch=0.0, **root):
    """The same pose, the whole body turned (the running totals)."""
    r = dict(p["Root"])
    r["yaw"] = r.get("yaw", 0.0) + yaw
    r["pitch"] = r.get("pitch", 0.0) + pitch
    r.update(root)
    return p.merged(Pose(Root=r))


def _knee():
    return P(_w(turn=8, lean=4, crouch=0.15), _arm("R", 40, yaw=30, roll=-50, flex=70), _arm("L", 40, yaw=30, roll=-50, flex=70)).merged(
        Pose(Thigh_R=J(pitch=84, yaw=-6, roll=-8), Leg_R=J(flex=96), Thigh_L=J(pitch=6, roll=6), Leg_L=J(flex=14), Head=J(pitch=10)))


def _stamped(k=0.0):
    return P(_w(lean=12, crouch=0.95), _both_arms(-26, yaw=-8, roll=-40, flex=22 + 4 * k)).merged(_horse(64, 40, 98)).merged(Pose(Head=J(pitch=10 + 4 * k)))


def _coiled(k=0.0):
    """The left hand up behind his head, the right arm across his chest, the chin down."""
    return P(_w(turn=14, lean=2, crouch=0.5), _arm("L", 150 + 2 * k, yaw=-16, roll=-34, flex=104), _arm("R", 66 + 2 * k, yaw=48, roll=-16, flex=64)).merged(_horse(50, 34, 76)).merged(
        Pose(Head=J(pitch=-12 + 2 * k, yaw=4, roll=-8)))


def _reach(k=0.0):
    """The right arm straight out before him, the hand open."""
    return P(_w(turn=24, lean=6, crouch=0.8, fwd=0.06, shift=-0.3), _arm("R", 92 - 10 * k, yaw=4, roll=-6 - 20 * k, flex=0 + 6 * k, sh=(10, 14)), _arm("L", -6, yaw=-14, roll=-34, flex=110)).merged(
        _horse(60, 40, 90)).merged(Pose(Head=J(yaw=-12, pitch=2)))


def _clench(k=0.0):
    """The fist closed before his face, the head turned behind it."""
    return P(_w(turn=10, lean=10 + 2 * k, crouch=0.78), _arm("R", 88 + 2 * k, yaw=12, roll=-26, flex=66), _arm("L", -14, yaw=-10, roll=-40, flex=106)).merged(
        _horse(58, 40, 88)).merged(Pose(Head=J(pitch=-6 - 2 * k, yaw=6, roll=12)))


def _straight(side, over=0.0, deep=0.0):
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    p = P(_w(turn=(46 + 14 * over) * q, lean=12 + 8 * deep, crouch=0.62 + 0.3 * deep, fwd=0.14, shift=-0.6 * q), _arm(side, 92 + 4 * over, yaw=6, roll=-8, flex=4, sh=(12, 22 + 6 * over)),
          _arm(o, 20, yaw=-20, roll=-46, flex=118))
    return p.merged(_lunge(82, 92, -48, 8) if deep else D._step(side, 0.4))


def _back(side):
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=-38 * q, lean=8, crouch=0.66, shift=0.5 * q), _arm(side, 10, yaw=-10, roll=-40, flex=122), _arm(o, 70, yaw=24, roll=-14, flex=60)).merged(_horse(56, 30, 84))


def _side_kick(high, k=0.0):
    """On the right leg, the body thrown over to the right, the left leg straight out to his left; high = 0 level, 1 up above his head."""
    return G(Root=J(tilt=52 + 10 * high, yaw=-12), Torso=J(roll=10), Chest=J(roll=12), Head=J(yaw=40, roll=-24), Arm_R=J(pitch=10, roll=-34 - 30 * high), Hand_R=J(flex=16),
             Arm_L=J(pitch=-20, roll=66 + 10 * k), Hand_L=J(flex=28), Thigh_L=J(roll=48 + 42 * high + 4 * k, pitch=6), Leg_L=J(flex=2), Thigh_R=J(roll=-50 - 10 * high, pitch=6), Leg_R=J(flex=14))


def _upper(over=0.0):
    """The right thrown up, the hips under it."""
    return P(_w(turn=52, lean=-10 - 6 * over, crouch=0.4, fwd=0.08, shift=-0.6), _arm("R", 134 + 16 * over, yaw=6, roll=-10, flex=16, sh=(18, 18)), _arm("L", -26, yaw=-6, roll=-44, flex=80)).merged(D._step("R", 0.2))


def _swing(side, k, up=0.0):
    """The arm swung wide, from across him out to its own side; up = over his head."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=(54 - 116 * k) * q, lean=10, crouch=0.6, shift=(-0.6 + 1.2 * k) * q), _arm(side, 92 + 50 * up, yaw=(62 - 146 * k), roll=-10 - 40 * k, flex=8), _arm(o, 10, yaw=-10, roll=-66, flex=70)).merged(_horse(54, 36, 82))


def _axe(k):
    """k = 0 the right leg straight up beside his head, 1 brought down."""
    return G(Root=J(pitch=14 - 34 * k, yaw=-10), Torso=J(pitch=2 - 20 * k), Chest=J(pitch=-6 - 10 * k), Head=J(pitch=-10 + 10 * k), Arm_R=J(pitch=-24, roll=-64), Hand_R=J(flex=26), Arm_L=J(pitch=30, roll=70), Hand_L=J(flex=26),
             Thigh_R=J(pitch=150 - 74 * k, roll=-8), Leg_R=J(flex=2), Thigh_L=J(pitch=-4 + 20 * k, roll=8), Leg_L=J(flex=18 + 40 * k))


def _skyward(k=0.0):
    """All of him behind the right, held up at the one in the air."""
    return P(_w(turn=60 + 2 * k, lean=2, crouch=0.72, fwd=0.2, shift=-0.9), _arm("R", 92 + 2 * k, yaw=4, roll=-6, flex=2, sh=(14, 24)), _arm("L", -40 + 4 * k, yaw=-6, roll=-50, flex=70)).merged(
        _lunge(74, 84, -46, 6)).merged(Pose(Head=J(pitch=22, yaw=-34)))


def _leer(k=0.0):
    """Leaning into the camera: the left arm thrust down past it, the right fist cocked up behind his head."""
    return P(_w(turn=-26, lean=26 + 1.5 * k, crouch=0.7, shift=-0.4), _arm("L", 82, yaw=-16, roll=-16, flex=4, sh=(8, 14)), _arm("R", 26 + 2 * k, yaw=-30, roll=-104, flex=96)).merged(
        _lunge(70, 80, -40, 10)).merged(Pose(Head=J(pitch=16, yaw=14, roll=10)))


def _punch(i):
    """Blow i of the volley: right, left, right..., now straight, now a hook, now from below, always out of the same deep lunge."""
    side = "R" if i % 2 == 0 else "L"
    q = 1 if side == "R" else -1
    kind = (0, 0, 1, 0, 2, 1, 0, 0, 2, 0, 1, 0)[i % 12]
    if kind == 1:
        p = _swing(side, 0.42, 0.1 * (i % 3))
    elif kind == 2:
        o = "L" if side == "R" else "R"
        p = P(_w(turn=50 * q, lean=2, crouch=0.8, fwd=0.12, shift=-0.6 * q), _arm(side, 122, yaw=6, roll=-10, flex=18, sh=(16, 20)), _arm(o, 0, yaw=-14, roll=-44, flex=112))
    else:
        p = _straight(side, 0.3 * (i % 3), 1.0)
    return p.merged(_lunge(82, 92, -48, 8))


def _kick(side, high, k):
    """The body thrown back off the standing leg; k = 0 the knee drawn up, 1 the leg driven straight out (high = 1: at the head)."""
    p = G(Root=J(pitch=6 + (20 + 8 * high) * k, yaw=8 + 14 * k), Torso=J(pitch=4 - 8 * k, yaw=6), Chest=J(pitch=2 - 6 * k, yaw=8), Head=J(pitch=-6 - 12 * k, yaw=-14),
          Arm_R=J(pitch=30 - 66 * k, roll=-40), Hand_R=J(flex=80 - 40 * k), Arm_L=J(pitch=50 + 10 * k, roll=40 + 14 * k), Hand_L=J(flex=96 - 20 * k),
          Thigh_R=J(pitch=96 - 16 * k + 30 * high * k, yaw=-4, roll=-6), Leg_R=J(flex=112 - 110 * k), Thigh_L=J(pitch=8 - 30 * k, roll=8), Leg_L=J(flex=30 - 14 * k))
    return p if side == "R" else p.mirrored()


def _keys(miss=False):
    k = [(0.0, STANCE(), None)]

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    key(2, _knee(), "slow")
    key(STAMP - 0.9, _knee().merged(Pose(Thigh_R=J(pitch=92, yaw=-6, roll=-8))))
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
    key(BUST + 0.3, _coiled(), "snap")
    key(ROOM - 1.4, _coiled(1.5))
    key(ROOM, _open(), "snap")
    for i, t in enumerate((22, 27, 32)):
        key(t, _open(0.5 + 0.5 * (-1) ** i), "slow")
    key(PALM - 0.8, _open(0.6))
    # ---- the hand: open, reached out, closed before his face; the eye
    key(PALM, _reach(), "snap")
    key(PALM + 3, _reach(0.1))
    key(CLENCH - 0.6, _reach(1.0), "slow")
    key(CLENCH + 0.7, _clench(), "snap")
    key(EYE - 0.4, _clench(1.0))
    key(FIRST - 1.6, _clench(2.0).merged(Pose(Head=J(pitch=-2, yaw=4, roll=4))))
    # ---- the volley: never a rest
    for t, side, high in KICKS:
        key(t - 1.4, _kick(side, high, 0.0))
        key(t, _kick(side, high, 1.0), "snap")
        key(t + 0.7, _kick(side, high, 0.94))
    for t in PUNCHES:
        i = (t - FIRST) // 2
        if i:
            key(t - 1.0, _back("R" if i % 2 == 0 else "L").merged(_lunge(82, 92, -48, 8)))
        key(t, _punch(i), "snap")
    # ---- the axe kick, low round
    key(109.1, _axe(0.0))
    key(110.2, _axe(1.0), "snap")
    key(111.0, _at(_axe(1.1)))
    key(112.4, _at(_back("R")))
    key(SEAL - 0.2, _at(_side_kick(1.0)), "snap")
    key(117.4, _at(_side_kick(1.0, 1.0)))
    # ---- (the white) the fist up at it, held; drawn back; once more
    key(119, _at(_back("R")))
    key(BURST - 0.5, _at(_skyward()), "snap")
    for i, t in enumerate(range(124, 140, 3)):
        key(t, _at(_skyward((-1) ** i)))
    key(143.6, _at(_back("R").merged(Pose(Head=J(pitch=20, yaw=24)))), "slow")
    key(LAST, _at(_skyward()), "snap")
    key(152, _at(_skyward(1.0)))
    key(190, _at(_skyward()))
    # ---- (the white) his face; then on one knee where he struck from, and up on guard
    key(SMILE - 1.4, _at(_leer()))
    key(205, _at(_leer(1.0)))
    key(FALL - 0.5, _at(_leer(2.0)))
    key(FALL + 0.1, _at(D._kneel()))
    key(218, _at(D._kneel(1.0)), "slow")
    key(223, _at(P(_w(turn=6, lean=6, crouch=0.5), _arm("R", 84, yaw=22, roll=-20, flex=112), _arm("L", 20, yaw=6, roll=-34, flex=90))), "slow")
    key(LEN, _at(STANCE()), "slow")
    return sorted(k, key=lambda e: e[0])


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


def _spread(k, q=1, back=20.0, pitch=0.0, yaw=0.0):
    """In the air, thrown open: the arms out, the head back; q = which side it was struck on."""
    return G(Root=J(pitch=pitch + back * 0.5, yaw=yaw + 16 * q * k), Torso=J(pitch=back * 0.6, yaw=10 * q * k), Chest=J(pitch=back * 0.5, yaw=12 * q * k, roll=8 * q * k), Head=J(pitch=24 + 10 * k, yaw=-14 * q),
             Arm_R=J(pitch=16 + 24 * q * k, roll=-66 - 14 * k), Hand_R=J(flex=22), Arm_L=J(pitch=16 - 24 * q * k, roll=66 + 14 * k), Hand_L=J(flex=26),
             Thigh_R=J(pitch=14 + 20 * k * q, roll=-14), Leg_R=J(flex=36), Thigh_L=J(pitch=14 - 20 * k * q, roll=14), Leg_L=J(flex=46))


def sr_u5_victim():
    k = []

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    guard = reel(-6, knees=0.45, arms=(56, 14, 96), step=18)
    key(0, guard)
    key(STAMP, guard)
    key(STAMP + 0.5, reel(34, head=24, knees=0.55, arms=(96, 30, 110), step=10), "snap")
    key(STAMP + 6, reel(20, head=10, knees=0.7, arms=(90, 26, 116), step=14))
    key(STAMP + 12, guard, "slow")
    for i, t in enumerate(range(26, 112, 16)):
        key(t, reel(-6 + 4 * (i % 2), knees=0.45, look=18 * (-1) ** i, arms=(56, 14, 96), step=18), "slow")
    # ---- in the air: driven off by the first, floating, struck again
    key(116, guard)
    key(118.5, _spread(0.4, 1, -50))
    key(BURST, _spread(1.0, 1, -60), "snap")
    key(140, _spread(0.3, -1, -44), "slow")
    key(LAST, _spread(0.2, 1, -30))
    key(LAST + 0.6, _spread(1.0, 1, -66), "snap")
    # ---- every shot of light: from before it, upright; then rolled over level; upright again, limp
    for i, t in enumerate(HITS):
        q = 1 if i % 2 == 0 else -1
        if t < 160:
            p = _spread(1.0, q, 26)
        elif t < 172:
            p = _spread(1.0, q, -34, pitch=-62, yaw=30)
        else:
            p = _spread(0.8, q, 8, pitch=-14, yaw=70)
        key(t + 0.4, p, "snap")
        if i + 1 < len(HITS) and HITS[i + 1] - t > 2:
            key(HITS[i + 1] - 0.6, p.merged(Pose(Head=J(pitch=10, yaw=10 * q))))
    # ---- (the white) hung in the air doubled up, over on its back as it falls
    key(FALL - 3, reel(-70, head=-24, knees=0.7, arms=(40, 20, 40), step=8))
    key(FALL + 1, reel(-76, head=-26, knees=0.7, arms=(44, 22, 40), step=8))

    def fall(pitch, knees, arms):
        return G(Root=J(pitch=pitch), Torso=J(pitch=-20), Chest=J(pitch=-14), Head=J(pitch=-8), Arm_R=J(pitch=arms, roll=-30), Hand_R=J(flex=24), Arm_L=J(pitch=arms + 8, roll=36), Hand_L=J(flex=26),
                 Thigh_R=J(pitch=knees, roll=-8), Leg_R=J(flex=56), Thigh_L=J(pitch=knees - 14, roll=10), Leg_L=J(flex=40))

    key(219, fall(14, 66, 80))
    key(LAND - 2, fall(66, 82, 104))
    key(LAND, _lying(arms=40, legs=34))
    key(LAND + 2, _lying(lift=0.14, arms=60, legs=44))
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
