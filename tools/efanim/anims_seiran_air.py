"""0.76: Seiran's ability 4 (G), the spheres, after the user's videos "Video Project 15" (from the ground, tick =
(frame - 3) / 1.5) and "16" (jump + G, tick = (frame - 4) / 1.5). Ticks = combat/SrAirSystem.java:
sr_s5: 0 legs wide, arms low and open; 1-5 it bursts round him, he gathers; BLOWS 7 right (side on, in a horse stance),
  14 left (a lunge, sunk low), 21 right (the other elbow high behind his head), 28 left (bent over it), 35 right, held;
  then slowly up again (58).
sr_s5_air: 0 a crouch in the air, 2 he is up there, a knee drawn up; 5-8 wound up, both legs folded under him; FLURRY a fist
  every tick and a half; 24 a leg let down, arms open, floating; 28 he drops (the last pose is held till he lands).
sr_s5_land: down on one knee and a hand, then up. sr_s5_v1 / _v2: hit by a sphere - folded over it, then flung back.
The eyes' pitch is added to the chest by BGAnimations.aim."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P
from anims_seiran import STANCE, BARRAGE_DELAYS, s
from anims_seiran_combo import _horse, _lunge, reel

BLOWS = (7, 14, 21, 28, 35)
FLURRY = (9, 10, 12, 13, 15, 16, 18, 19, 21, 22)
LEN, AIR_LEN, DOWN_LEN, V_LEN = 58, 112, 14, 22
# 0.79: the same two while his ultimate runs (sr_u4, sr_u4_air): nine from the ground, twenty from the air
BLOWS_U = (7, 13, 19, 25, 31, 37, 43, 49, 56)
FLURRY_U = tuple(9 + 3 * j + i for j in range(10) for i in (0, 1))
LEN_U, AIR_LEN_U = 79, 128


def mirror(p):
    """The same pose, left for right."""
    out = {}
    for k, v in p.items():
        d = dict(v)
        for q in ("yaw", "roll", "px"):
            if q in d: d[q] = -d[q]
        if d.get("pos"): d["pos"] = (-d["pos"][0],) + tuple(d["pos"][1:])
        out[k[:-2] + ("_L" if k.endswith("_R") else "_R") if k[-2:] in ("_R", "_L") else k] = d
    return Pose(**out)


def _side(back=0.0, deep=0.0, elbow="low", fist=0.0):
    """Side on to the target, the right arm straight out at it along his shoulders; back = drawn in again (1: wound up)."""
    b = back
    p = P(_w(turn=0, lean=6 - 4 * b, crouch=0.80 + 0.25 * deep),
          _arm("R", 86 - 30 * b, yaw=-80 + 62 * b, roll=0, flex=4 + 112 * b, sh=(0, -10 * (1 - b))),
          _arm("L", -20, yaw=-4, roll=-52, flex=104) if elbow == "low" else _arm("L", 70, yaw=-62, roll=-34, flex=132)).merged(_horse(58, 46, 84))
    r = dict(p["Root"], yaw=66 - 96 * b, pitch=-4, pz=-0.30 - 0.06 * deep)
    return p.merged(Pose(Root=r, Torso=J(yaw=8 - 18 * b, pitch=-4), Chest=J(yaw=12 - 26 * b, pitch=-3), Head=J(yaw=-70 + 108 * b, pitch=4)))


def _cross(back=0.0, lean=0.0):
    """The left driven through out of a low lunge, the right foot ahead; back 1 = wound up."""
    b = back
    p = P(_w(turn=-58 + 92 * b, lean=26 + 18 * lean - 10 * b, crouch=0.86 + 0.1 * lean, fwd=0.14 * (1 - b)),
          _arm("L", 88 - 70 * b, yaw=8, roll=-4 - 26 * b, flex=6 + 104 * b, sh=(10, 22 * (1 - b))),
          _arm("R", 30 + 34 * b, yaw=6, roll=-30, flex=118))
    return p.merged(mirror(_lunge(76, 84 + 8 * lean, -46, 10)))


def sr_s5():
    k = [(0.0, STANCE(), None)]

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    wide = P(_w(turn=0, lean=-4, crouch=0.55), _arm("R", 2, yaw=-6, roll=-52, flex=22), _arm("L", 2, yaw=-6, roll=-52, flex=22)).merged(_horse(48, 44, 66))
    key(1.0, wide, "snap")
    key(2.6, wide.merged(Pose(Chest=J(pitch=8), Head=J(pitch=10), Arm_R=J(pitch=-8, roll=-60), Arm_L=J(pitch=-8, roll=60))))
    key(5.2, _side(1.0, 0.4), "slow")
    key(6.2, _side(1.1, 0.6))
    key(7, _side(), "snap")
    key(9.6, _side(-0.03, 0.15))
    key(12.2, _cross(1.0), None)
    key(13.1, _cross(1.1))
    key(14, _cross(), "snap")
    key(16.4, _cross(-0.04, 0.2))
    key(19.2, _side(1.0, 0.1, "high"), None)
    key(20.1, _side(1.08, 0.2, "high"))
    key(21, _side(0, 0, "high"), "snap")
    key(23.6, _side(-0.03, 0.1, "high"))
    key(26.2, _cross(1.0, 0.5), None)
    key(27.1, _cross(1.1, 0.5))
    key(28, _cross(0, 1.0), "snap")
    key(30.4, _cross(-0.03, 1.1))
    key(33.0, _side(1.1, 0.6), None)
    key(34.1, _side(1.2, 0.9))
    key(35, _side(-0.04, 0.3), "snap")
    key(38, _side(-0.06, 0.45))
    key(44, _side(0.0, 0.3), "slow")
    # up again, the fists low, then his guard
    calm = P(_w(turn=18, lean=2, crouch=0.42), _arm("R", 34, yaw=10, roll=-24, flex=58), _arm("L", 22, yaw=4, roll=-28, flex=62)).merged(_horse(30, 24, 44))
    key(51, calm, "slow")
    key(LEN, STANCE(), "slow")
    return Clip("sr_s5", s(LEN), k, delays=BARRAGE_DELAYS)


def sr_u4():
    """The blows of sr_s5 gone round twice, a little faster, and the same last one."""
    k = [(0.0, STANCE(), None)]

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    wide = P(_w(turn=0, lean=-6, crouch=0.62), _arm("R", 2, yaw=-6, roll=-60, flex=18), _arm("L", 2, yaw=-6, roll=-60, flex=18)).merged(_horse(50, 46, 70))
    key(1.0, wide, "snap")
    key(2.6, wide.merged(Pose(Chest=J(pitch=10), Head=J(pitch=12), Arm_R=J(pitch=-10, roll=-68), Arm_L=J(pitch=-10, roll=68))))
    # back 0..1, held
    kinds = (lambda b: _side(b, 0.4 * min(1, max(b, 0))), lambda b: _cross(b), lambda b: _side(b, 0.1, "high"), lambda b: _cross(b, 0.5 if b > 0.5 else 1.0))
    key(5.2, kinds[0](1.0), "slow")
    key(6.2, kinds[0](1.1))
    for i, t in enumerate(BLOWS_U[:-1]):
        q = kinds[i % 4]
        if i:
            key(t - 1.8, q(1.0), None)
            key(t - 0.9, q(1.1))
        key(t, q(0.0), "snap")
        key(t + 2.2, q(-0.04))
    last = BLOWS_U[-1]
    key(last - 2.4, _side(1.1, 0.6), None)
    key(last - 0.9, _side(1.25, 1.0))
    key(last, _side(-0.04, 0.3), "snap")
    key(last + 3, _side(-0.06, 0.5))
    key(last + 9, _side(0.0, 0.3), "slow")
    calm = P(_w(turn=18, lean=2, crouch=0.42), _arm("R", 34, yaw=10, roll=-24, flex=58), _arm("L", 22, yaw=4, roll=-28, flex=62)).merged(_horse(30, 24, 44))
    key(last + 16, calm, "slow")
    key(LEN_U, STANCE(), "slow")
    return Clip("sr_u4", s(LEN_U), k, delays=BARRAGE_DELAYS)


# =========================================================================== in the air
def _legs(r=(96, 118), l=(70, 108), rr=-16, ll=16):
    return Pose(Thigh_R=J(pitch=r[0], yaw=8, roll=rr), Leg_R=J(flex=r[1]), Thigh_L=J(pitch=l[0], yaw=-8, roll=ll), Leg_L=J(flex=l[1]))


def _up(turn, lean, arms, legs, pitch=0.0):
    """Off the ground: the hips where they are, no feet to stand on."""
    p = P(_w(turn=turn, lean=lean, crouch=0.0), *arms).merged(legs)
    return p.merged(Pose(Root=J(yaw=turn * 0.45, pitch=-lean * 0.45 + pitch, pos=(0, 0, 0.0))))


FOLDED = _legs((64, 128), (48, 122), -24, 24)


def _fist(side, k=0.0):
    """A fist of the flurry: the arm out, the other one drawn back past the ribs."""
    p = _up(38, 22 + 4 * k, (_arm("R", 88, yaw=12, roll=-4, flex=4, sh=(8, 20)), _arm("L", -18, yaw=-4, roll=-38, flex=118)), _legs((60 + 6 * k, 126), (50 - 6 * k, 124), -26, 24))
    return p if side == "R" else mirror(p)


def sr_s5_air(name="sr_s5_air", FLURRY=FLURRY, AIR_LEN=AIR_LEN):
    k, end = [], FLURRY[-1] - 22

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    ball = _up(0, 44, (_arm("R", 40, yaw=34, roll=-10, flex=112), _arm("L", 40, yaw=34, roll=-10, flex=112)), _legs((96, 122), (92, 126))).merged(Pose(Head=J(pitch=-16)))
    key(0, ball)
    key(1.4, ball.merged(Pose(Chest=J(pitch=-22))))
    rise = _up(10, -10, (_arm("R", 14, yaw=-8, roll=-40, flex=34), _arm("L", 6, yaw=-8, roll=-46, flex=40)), _legs((82, 104), (-6, 16), -10, 8))
    key(2.2, rise, "snap")
    key(4.0, rise.merged(_legs((88, 112), (12, 44), -12, 10)))
    wind = _up(-56, 6, (_arm("R", 18, yaw=-12, roll=-44, flex=122), _arm("L", 78, yaw=24, roll=-10, flex=70)), FOLDED)
    key(6.4, wind, "slow")
    key(8.0, _up(-66, 4, (_arm("R", 10, yaw=-16, roll=-50, flex=126), _arm("L", 84, yaw=18, roll=-8, flex=50)), FOLDED))
    for i, t in enumerate(FLURRY):
        key(t, _fist("RL"[i % 2], (i % 3) * 0.5), "snap")
        if i + 1 < len(FLURRY) and FLURRY[i + 1] - t > 1: key(t + 0.6, _fist("RL"[i % 2], 1.0))
    key(end + 23.2, _fist("L", 1.2))
    float_ = _up(-14, -8, (_arm("R", 10, yaw=-14, roll=-58, flex=26), _arm("L", 22, yaw=-10, roll=-50, flex=38)), _legs((74, 98), (2, 22), -10, 10))
    key(end + 26.4, float_, "slow")
    key(end + 28.2, float_.merged(Pose(Head=J(pitch=-10))))
    fall = _up(0, 16, (_arm("R", -24, yaw=-6, roll=-62, flex=24), _arm("L", -20, yaw=-6, roll=-66, flex=28)), _legs((62, 84), (28, 60), -14, 14))
    key(end + 30.5, fall, None)
    key(AIR_LEN, fall)
    return Clip(name, s(AIR_LEN), k, delays=BARRAGE_DELAYS)


def sr_u4_air():
    return sr_s5_air("sr_u4_air", FLURRY_U, AIR_LEN_U)


def sr_s5_land():
    down = P(_w(turn=14, lean=44, crouch=1.12), _arm("R", 40, yaw=6, roll=-18, flex=14), _arm("L", -26, yaw=-4, roll=-60, flex=30)).merged(_horse(88, 34, 122)).merged(Pose(Head=J(pitch=-6)))
    return Clip("sr_s5_land", s(DOWN_LEN), [(0.0, down, None), (s(4.5), down.merged(Pose(Chest=J(pitch=-18, yaw=6))), "slow"), (s(DOWN_LEN), STANCE(), "slow")], delays=BARRAGE_DELAYS)


# =========================================================================== whoever is hit
def _hit(name, q):
    k = [(0.0, reel(-58, turn=26 * q, side=8 * q, head=-6, look=16 * q, knees=0.55, arms=(64, 26, 14), step=16 * q), None),
         (s(1.6), reel(-66, turn=20 * q, side=6 * q, head=-2, look=10 * q, knees=0.6, arms=(74, 22, 10), step=18 * q), None),
         (s(5.0), reel(44, turn=-18 * q, side=-8 * q, head=40, look=-14 * q, knees=0.35, arms=(-16, 66, 26), step=-20 * q), None),
         (s(9.0), reel(38, turn=-14 * q, side=-6 * q, head=34, look=-10 * q, knees=0.4, arms=(-8, 70, 30), step=-20 * q), None),
         (s(14.0), reel(16, turn=-6 * q, head=12, knees=0.4, arms=(18, 40, 50), step=-12 * q), "slow"),
         (s(V_LEN), reel(0, knees=0.3, arms=(40, 14, 84), step=10), "slow")]
    return Clip(name, s(V_LEN), k, delays=BARRAGE_DELAYS)


def sr_s5_v1():
    return _hit("sr_s5_v1", 1)


def sr_s5_v2():
    return _hit("sr_s5_v2", -1)


AIR = [sr_s5, sr_s5_air, sr_u4, sr_u4_air, sr_s5_land, sr_s5_v1, sr_s5_v2]
