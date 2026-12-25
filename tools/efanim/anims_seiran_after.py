"""0.142: what Seiran's first ability goes on with when its key is pressed again at its end: the user's "Video Project 29"
(30 frames a second, tick = frame / 1.5). Ticks = combat/SrAfterSystem.java:
  0-11 low and side on, the right arm stretched out behind him while the fire grows on the fist, leaning in further and
  further; 8-12 the dash; 13 the right into the belly, held there to 25; 26 the fist goes up and throws the target away;
  27-29 crouched, the right arm across him; 30-41 he leaps away backwards, over in the air with his arms spread; 41 lands
  sunk in the horse stance, the arms out, then up; 50-60 he rises.
sr_s6_victim: dazed, folded over the fist, thrown up and far away, on its back, up again."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P
from anims_seiran import STANCE, BARRAGE_DELAYS, s
from anims_seiran_combo import _horse, _lunge, _air, reel
from anims_seiran_legs import _lying

DASH, HIT, THROW, LAND, DOWN, LEN, GETUP, VLEN = 8, 13, 26, 40, 41, 60, 66, 82


def sr_s6():
    k = []

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    # ---- side on, sunk: the left fist up before him, the right arm out behind with the fire on it
    def draw(d, lean, left, right, flex):
        return P(_w(turn=-44 - 12 * d, lean=lean, crouch=0.72 + 0.2 * d, shift=0.6 - 0.9 * d, fwd=0.12 * d), left, _arm("R", right, yaw=-6, roll=-52, flex=flex)).merged(
            _lunge(56 + 22 * d, 66 + 22 * d, -34 - 14 * d, 16)).merged(Pose(Head=J(yaw=40 + 10 * d, pitch=2 + 14 * d)))

    key(0, draw(0, 4, _arm("L", 58, yaw=16, roll=-22, flex=92), -34, 22))
    key(2.6, draw(0.15, 8, _arm("L", 62, yaw=14, roll=-24, flex=84), -40, 20))
    # the hand opened and swept down, the shoulders coming on
    key(5.4, draw(0.5, 22, _arm("L", 50, yaw=0, roll=-52, flex=14), -52, 26), "slow")
    key(8.6, draw(0.9, 36, _arm("L", 44, yaw=4, roll=-46, flex=22), -60, 52), "slow")
    key(10.6, draw(1.0, 42, _arm("L", 34, yaw=0, roll=-50, flex=30), -56, 72))
    # ---- the arm comes round, low, the left one torn back
    key(12.0, P(_w(turn=4, lean=40, crouch=0.92, fwd=0.2), _arm("R", 6, yaw=10, roll=-26, flex=54), _arm("L", -30, yaw=0, roll=-74, flex=20)).merged(_lunge(84, 94, -50, 6)))

    # ---- 13: into the belly
    # (the arms are worked out so that the knuckles are on the front of the target's body, in the middle of it: SrAfterSystem.NEAR
    # and AWAY / HIGH go with them)
    def fist(d, right, w=0.0):
        return P(_w(turn=52 + w, lean=24 + 2 * d, crouch=0.80 + 0.06 * d, fwd=0.34 + 0.02 * d, shift=-0.8), _arm("R", right[0], yaw=right[1], roll=right[2], flex=right[3], sh=(14, 20)),
                 _arm("L", -44 - 4 * d, yaw=-6, roll=-66, flex=30)).merged(_lunge(80, 90, -48, 6))

    key(HIT, fist(0, (119, -21.6, -49.4, 37)), "snap")
    for i in range(5):
        key(14.2 + i, fist(0.3 + 0.1 * i, (125.8, -22.4, -45.1, 31), 0.8 * (-1) ** i))
    key(21, fist(1.0, (139.6, -24, -33.5, 35)))
    key(24.6, P(_w(turn=48, lean=27, crouch=0.90, fwd=0.36, shift=-0.75), _arm("R", 139.2, yaw=-21.5, roll=-28.9, flex=32, sh=(12, 18)), _arm("L", -40, yaw=-6, roll=-60, flex=36)).merged(_lunge(86, 96, -46, 8)), "slow")
    # ---- 26: up with it, and away
    key(THROW, P(_w(turn=58, lean=12, crouch=0.62, fwd=0.46, shift=-0.8), _arm("R", 130, yaw=-24.7, roll=-42.3, flex=23, sh=(16, 20)), _arm("L", -40, yaw=-4, roll=-46, flex=60)).merged(_lunge(64, 74, -40, 10)), "snap")
    across = P(_w(turn=40, lean=26, crouch=0.98, fwd=0.2, shift=-0.4), _arm("R", 92, yaw=62, roll=-10, flex=72, sh=(10, 26)), _arm("L", 30, yaw=20, roll=-30, flex=96)).merged(_lunge(92, 104, -40, 30))
    key(27.8, across)
    key(29.2, across.merged(Pose(Arm_R=J(pitch=86, yaw=56, roll=-10))))
    # ---- off backwards, and over: the knees drawn up, the arms straight out
    spread = dict(Arm_R=J(roll=-86, pitch=6), Hand_R=J(flex=6), Arm_L=J(roll=86, pitch=6), Hand_L=J(flex=6))
    key(30.6, _air(0, 0.30, pitch=20, Torso=J(pitch=-10), Head=J(pitch=-6), Arm_R=J(pitch=60, roll=-50), Hand_R=J(flex=20), Arm_L=J(pitch=50, roll=54), Hand_L=J(flex=20),
                   Thigh_L=J(pitch=70, roll=8), Leg_L=J(flex=14), Thigh_R=J(pitch=24, roll=-8), Leg_R=J(flex=40)))
    key(33, _air(0, 1.15, pitch=68, Torso=J(pitch=-20), Chest=J(pitch=-14), Head=J(pitch=-10), Thigh_L=J(pitch=108, roll=16), Leg_L=J(flex=112), Thigh_R=J(pitch=102, roll=-16), Leg_R=J(flex=118), **spread))
    key(35.4, _air(0, 1.55, pitch=140, Torso=J(pitch=-22), Chest=J(pitch=-14), Head=J(pitch=-6), Thigh_L=J(pitch=112, roll=20), Leg_L=J(flex=116), Thigh_R=J(pitch=108, roll=-20), Leg_R=J(flex=122), **spread))
    key(37.6, _air(0, 1.25, pitch=214, Torso=J(pitch=-18), Chest=J(pitch=-10), Head=J(pitch=6), Thigh_L=J(pitch=104, roll=26), Leg_L=J(flex=104), Thigh_R=J(pitch=100, roll=-26), Leg_R=J(flex=108), **spread))
    key(39.4, _air(0, 0.62, pitch=290, Torso=J(pitch=-14), Chest=J(pitch=-6), Head=J(pitch=14), Thigh_L=J(pitch=92, roll=34), Leg_L=J(flex=74), Thigh_R=J(pitch=88, roll=-34), Leg_R=J(flex=78), **spread))

    # ---- 41: down, very low, back to whoever stands behind him
    def horse(lean, crouch, pitch, roll, flex, **arms):
        p = P(_w(lean=0, crouch=crouch)).merged(_horse(pitch, roll, flex))
        return p.merged(Pose(Root=J(pitch=360 - lean, lift=0.0), Torso=J(pitch=-lean * 0.4), Chest=J(pitch=-lean * 0.2), Head=J(pitch=lean * 0.8), Shoulder_R=J(), Shoulder_L=J())).merged(Pose(**arms))

    key(DOWN, horse(30, 1.0, 84, 52, 118, **spread), "snap")
    up = dict(Arm_R=J(roll=-98, pitch=90), Hand_R=J(flex=88), Arm_L=J(roll=98, pitch=90), Hand_L=J(flex=88))
    key(43.6, horse(16, 0.98, 78, 54, 112, **up), "slow")
    key(46, horse(12, 0.92, 72, 52, 104, **up))
    low = dict(Arm_R=J(roll=-66, pitch=64), Hand_R=J(flex=84), Arm_L=J(roll=66, pitch=64), Hand_L=J(flex=84))
    key(51, horse(2, 0.45, 40, 38, 58, **low), "slow")
    end = STANCE()
    key(LEN, end.merged(Pose(Root=dict(end["Root"], pitch=360 + end["Root"].get("pitch", 0.0), lift=0.0))), "slow")
    return Clip("sr_s6", s(LEN), k, delays=BARRAGE_DELAYS)


def sr_s6_victim():
    k = []

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    # ---- still seeing stars from the last right
    key(0, reel(4, head=4, knees=0.45, arms=(36, 20, 80), step=16))
    key(5, reel(-10, side=5, head=-10, knees=0.5, arms=(28, 20, 60), step=16))
    key(11.6, reel(10, side=-4, head=10, knees=0.4, arms=(26, 24, 60), step=16))

    # ---- folded right over the fist, on its toes and then off them
    def fold(d, lift):
        return reel(-62 + 3 * d, head=-34 + 6 * d, knees=0.25, arms=(66 + 6 * d, 24, 40), arms_l=(-34 + 6 * d, 30, 34), step=8, lift=lift)

    key(HIT + 0.3, fold(0, 0.04), "snap")
    for i in range(5):
        key(14.6 + i, fold((-1) ** i, 0.10 + 0.02 * i))
    key(22, fold(0, 0.22))
    key(25, fold(1.5, 0.16))
    key(THROW + 0.6, reel(-84, head=-4, knees=0.35, arms=(60, 40, 30), step=14, lift=0.2), "snap")

    # ---- thrown: it opens, falls back into a V, its arms and legs above it
    def vee(pitch, o, legs):
        return G(Root=J(pitch=pitch, lift=0.10), Torso=J(pitch=-16 * o), Chest=J(pitch=-12 * o), Head=J(pitch=14), Arm_R=J(pitch=108, roll=-22), Hand_R=J(flex=26), Arm_L=J(pitch=120, roll=30), Hand_L=J(flex=18),
                 Thigh_R=J(pitch=legs, roll=-8), Leg_R=J(flex=30), Thigh_L=J(pitch=legs - 18, roll=12), Leg_L=J(flex=44))

    key(29.4, vee(0, 1.0, 40))
    key(32.5, vee(38, 1.0, 78), "slow")
    key(36.5, vee(64, 0.7, 88))
    key(LAND, _lying(arms=40, legs=34))
    key(LAND + 1.8, _lying(lift=0.20, pitch=462, arms=70, legs=60))
    key(LAND + 4.2, _lying())
    key(LAND + 5.6, _lying(lift=0.05, arms=16, legs=8))
    key(LAND + 7, _lying())
    key(GETUP, _lying())
    key(GETUP + 5, G(Root=J(pitch=34, lift=0.0), Torso=J(pitch=-30), Chest=J(pitch=-24), Head=J(pitch=-14), Arm_R=J(pitch=-34, roll=-26), Hand_R=J(flex=14), Arm_L=J(pitch=-30, roll=30), Hand_L=J(flex=18),
                     Thigh_R=J(pitch=112, roll=-12), Leg_R=J(flex=104), Thigh_L=J(pitch=86, roll=14), Leg_L=J(flex=40)), "slow")
    key(GETUP + 10.5, reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow")
    key(VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return Clip("sr_s6_victim", s(VLEN), k, delays=BARRAGE_DELAYS)


def sr_s6_dead():
    return Clip("sr_s6_dead", s(40), [(0.0, _lying(), None), (s(40), _lying(), None)])


AFTER = [sr_s6, sr_s6_victim, sr_s6_dead]
