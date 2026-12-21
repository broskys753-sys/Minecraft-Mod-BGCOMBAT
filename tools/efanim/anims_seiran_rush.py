"""0.68: Seiran's ability 2 (X), after the user's third reference video (30 frames a second: tick = (frame - 7) / 1.5 up
to the barrage, which lasts longer here, 23 ticks instead of 10). Ticks = combat/SrRushSystem.java:
  0-10 he settles low, an open hand before him, the other fist cocked behind his head, leaning in on his prey (the close
  up), 11 the fist thrown out at the camera, 12-15 the dash in, 15-37 the barrage, 38-43 wound right round with the left
  fist high behind him, 45 the last left with the whole body, the pose it leaves him in, up on guard, the aura (66).
sr_s2 is his, sr_s2_victim the target's (one clip for the whole move, so they never drift apart)."""
import random
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P
from anims_seiran import STANCE, BARRAGE_DELAYS, FAST_DELAYS, s
from anims_seiran_combo import _lunge, _horse, reel

THROW, RUSH0, RUSH1, STEP, FIN, LAND, LEN = 11, 15, 37, 1.5, 45, 59, 72
MISS_LEN = 24


def _cocked(side, pitch=8, out=-92, flex=118):
    """The fist held high behind the ear, the elbow out."""
    return _arm(side, pitch, yaw=-30, roll=out, flex=flex)


def _barrage(t0, t1):
    """A fist every tick and a half, each thrown from behind the shoulder with the whole chest, high, low, across."""
    rnd = random.Random(68)
    out, t, i = [], t0, 0
    while t <= t1 + 0.01:
        side, other = ("R", "L") if i % 2 == 0 else ("L", "R")
        sg, k = (1 if side == "R" else -1), (t - t0) / max(1.0, t1 - t0)
        up, across, lean = rnd.uniform(-16, 14), rnd.uniform(-34, -16), rnd.uniform(10, 24)
        legs = _lunge(56 + 10 * rnd.random(), 62 + 8 * rnd.random(), -34 + 10 * k, 12)
        draw = P(_w(turn=-14 * sg, lean=lean - 4, crouch=0.55, fwd=0.08), _cocked(side, 14, -70, 120), _arm(other, 46, yaw=-6, roll=-30, flex=96)).merged(legs)
        hit = P(_w(turn=40 * sg, lean=lean + 4, crouch=0.6, fwd=0.26, shift=-0.5 * sg), _arm(side, 90 + up, yaw=across, roll=-2, flex=0, sh=(16, 22)),
                _cocked(other, 12, -74 + rnd.uniform(-14, 10), 116)).merged(legs)
        out += [(t - 0.7, draw, None), (t, hit, "snap"), (t + 0.4, hit, None)]
        t += STEP
        i += 1
    return out


def sr_s2():
    """72 ticks (SrRushSystem)."""
    k = [(0.0, STANCE(), None)]

    def key(t, pose, shape=None):
        k.append((t, pose, shape))

    # ---- the look: low, the left hand open before him, the right fist behind his head; then he leans in, slowly
    key(2.6, P(_w(turn=-34, lean=14, crouch=0.66, shift=0.5), _arm("L", 78, yaw=34, roll=-12, flex=46), _cocked("R", 10)).merged(_lunge(50, 64, -26, 26)), "slow")
    key(4.0, P(_w(turn=-36, lean=18, crouch=0.70, shift=0.5), _arm("L", 74, yaw=26, roll=-18, flex=40), _cocked("R", 8)).merged(_lunge(54, 68, -28, 24)))
    key(9.8, P(_w(turn=-50, lean=36, crouch=0.82, fwd=0.10, shift=0.6), _arm("L", 52, yaw=-10, roll=-58, flex=30), _cocked("R", -4, -100, 104)).merged(_lunge(70, 82, -38, 16)), "slow")
    # ---- 11: the right fist straight out
    throw = P(_w(turn=44, lean=26, crouch=0.75, fwd=0.26, shift=-0.6), _arm("R", 90, yaw=-22, roll=-2, flex=0, sh=(16, 22)), _cocked("L", -10, -60, 110)).merged(_lunge(74, 84, -42, 8))
    key(THROW, throw, "snap")
    key(12.2, throw)
    # in: bent low, both fists behind, the legs stretched out in the run
    key(13.6, P(_w(turn=-10, lean=46, crouch=0.7, fwd=0.15), _arm("R", -40, yaw=-6, roll=-34, flex=60), _arm("L", -40, yaw=-6, roll=-34, flex=60)).merged(_lunge(84, 70, -54, 6)))
    k.extend(_barrage(RUSH0, RUSH1 - 1))
    # ---- 38-42: wound round to his left, his back to the side, the left fist high behind, the right low before him
    wind = P(_w(turn=74, lean=16, crouch=0.62, shift=-0.4), _cocked("L", 6, -100, 74), _arm("R", 44, yaw=16, roll=-14, flex=34)).merged(_horse(44, 26, 64))
    key(38.2, wind, None)
    key(41.6, P(_w(turn=86, lean=24, crouch=0.82, shift=-0.2), _cocked("L", -4, -108, 84), _arm("R", 26, yaw=20, roll=-12, flex=30)).merged(_horse(52, 30, 78)), "slow")
    # he drops under it and steps in, the left coming down past his hip
    key(43.6, P(_w(turn=44, lean=42, crouch=0.95, fwd=0.2), _arm("L", -34, yaw=-4, roll=-44, flex=92), _arm("R", 50, yaw=30, roll=-10, flex=70)).merged(_lunge(78, 92, -46, 8)))
    # ---- 45: up through it with everything, the right torn back behind him
    fin = P(_w(turn=-62, lean=18, crouch=0.62, fwd=0.34, shift=0.8), _arm("L", 98, yaw=-34, roll=-4, flex=0, sh=(18, 24)), _arm("R", -46, yaw=-8, roll=-42, flex=44)).merged(_lunge(64, 74, -44, 6))
    key(FIN, fin, "snap")
    key(47, P(_w(turn=-68, lean=14, crouch=0.6, fwd=0.34, shift=0.8), _arm("L", 104, yaw=-36, roll=-6, flex=4, sh=(18, 24)), _arm("R", -52, yaw=-8, roll=-48, flex=50)).merged(_lunge(62, 72, -42, 8)))
    key(52, P(_w(turn=-64, lean=12, crouch=0.6, fwd=0.28, shift=0.7), _arm("L", 96, yaw=-26, roll=-8, flex=16, sh=(12, 16)), _arm("R", -40, yaw=-10, roll=-56, flex=70)).merged(_lunge(60, 70, -38, 12)), "slow")
    # ---- he draws himself up: side on, the right bent by his head, the left hand still out before him; then on guard
    key(56.5, P(_w(turn=-52, lean=8, crouch=0.56, fwd=0.14, shift=0.5), _arm("L", 78, yaw=-6, roll=-14, flex=48), _arm("R", 30, yaw=-6, roll=-66, flex=122)).merged(_lunge(48, 62, -24, 26)), "slow")
    key(62, P(_w(turn=-30, lean=4, crouch=0.46, fwd=0.04), _arm("L", 88, yaw=30, roll=-10, flex=84), _arm("R", 72, yaw=34, roll=-14, flex=116)), "slow")
    # ---- 66: the fists pulled apart, the aura
    key(64.2, P(_w(turn=-12, lean=14, crouch=0.6), _arm("L", 60, yaw=36, roll=-8, flex=124), _arm("R", 60, yaw=36, roll=-8, flex=124)).merged(_horse(40, 24, 60)))
    flare = P(_w(turn=-8, lean=-6, crouch=0.6), _arm("L", 34, yaw=-10, roll=-52, flex=112), _arm("R", 34, yaw=-10, roll=-52, flex=112)).merged(_horse(42, 32, 64))
    key(66, flare, "snap")
    key(68.6, flare)
    key(LEN, STANCE(), "slow")
    return Clip("sr_s2", s(LEN), [(s(t), p, sh) for t, p, sh in k], delays=BARRAGE_DELAYS)


def sr_s2_miss():
    """24 ticks: nothing in reach - the fist, a few blows into the air."""
    k = [(0.0, STANCE(), None), (2.0, P(_w(turn=-40, lean=14, crouch=0.6, shift=0.5), _cocked("R", 4), _arm("L", 70, yaw=24, roll=-12, flex=70)).merged(_lunge(50, 64, -26, 20)), None)]
    k += _barrage(4, 13) + [(MISS_LEN, STANCE(), "slow")]
    return Clip("sr_s2_miss", s(MISS_LEN), [(s(t), p, sh) for t, p, sh in k], delays=FAST_DELAYS)


def sr_s2_victim():
    """The target: swaying where the last blow left it, rocked by the barrage, slumped - and thrown flat through the air."""
    rnd = random.Random(86)
    keys = []

    def key(t, p, shape=None):
        keys.append((s(t), p, shape))

    key(0, reel(0, knees=0.35, arms=(52, 14, 100), step=14))
    key(4, reel(-14, turn=8, side=6, head=-6, knees=0.42, arms=(26, 20, 50), step=12), "slow")
    key(9, reel(-20, turn=-6, side=-5, head=-10, knees=0.46, arms=(20, 18, 44), step=12), "slow")
    key(13.8, reel(8, head=14, knees=0.36, arms=(30, 26, 60), step=14))
    t, i = RUSH0, 0
    while t <= RUSH1 - 0.9:
        sd = 1 if i % 2 == 0 else -1
        fold = i % 4 == 2
        key(t, reel(rnd.uniform(-34, -20) if fold else rnd.uniform(16, 40), turn=rnd.uniform(18, 36) * sd, side=rnd.uniform(8, 24) * sd, head=-8 if fold else rnd.uniform(14, 40),
                    look=rnd.uniform(14, 34) * sd, knees=rnd.uniform(0.22, 0.42), arms=(rnd.uniform(-10, 46), rnd.uniform(26, 70), rnd.uniform(20, 60)),
                    arms_l=(rnd.uniform(-10, 46), rnd.uniform(26, 70), rnd.uniform(20, 60)), step=14), "snap")
        key(t + 0.8, reel(6, turn=8 * sd, side=5 * sd, head=10, look=8 * sd, knees=0.32, arms=(14, 40, 44), arms_l=(20, 36, 44), step=14))
        t += STEP
        i += 1
    # ---- left standing, only just: thrown back, then slumping forward over its own feet
    key(38.4, reel(40, turn=20, side=10, head=40, look=16, knees=0.3, arms=(-4, 52, 26), step=14))
    key(42.4, reel(-30, turn=10, side=4, head=-14, look=6, knees=0.42, arms=(26, 22, 34), step=12), "slow")
    key(44.2, reel(-22, turn=4, head=-6, knees=0.42, arms=(24, 22, 36), step=12))
    key(FIN, reel(-84, head=-6, knees=0.5, arms=(76, 18, 14), step=10), "snap")
    key(46.3, reel(-70, head=2, knees=0.5, arms=(86, 22, 10), step=4))

    def flying(pitch, arms, legs, head, roll=0.0):
        return G(Root=J(pitch=pitch, roll=roll), Torso=J(pitch=4), Chest=J(pitch=4), Head=J(pitch=head), Arm_R=J(pitch=arms, roll=-34), Hand_R=J(flex=22), Arm_L=J(pitch=arms - 12, roll=40),
                 Hand_L=J(flex=30), Thigh_R=J(pitch=legs, roll=-8), Leg_R=J(flex=30), Thigh_L=J(pitch=legs - 16, roll=10), Leg_L=J(flex=44))

    key(48.4, flying(44, 78, 52, -16))
    key(52, flying(66, 96, 38, 6, 8))
    key(56, flying(84, 120, 22, 16, -6))
    key(LAND, flying(90, 128, 12, 10), None)
    key(LAND + 1.6, flying(90, 84, 34, -10))
    key(LAND + 4, flying(90, 60, 6, 4))
    key(LEN, flying(90, 60, 4, 4))
    return Clip("sr_s2_victim", s(LEN), keys, delays=BARRAGE_DELAYS)


RUSH2 = [sr_s2, sr_s2_miss, sr_s2_victim]
