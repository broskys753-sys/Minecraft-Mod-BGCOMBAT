"""0.78: the second ability of Seiran's ultimate, the user's "Video Project 18" (30 frames a second, tick = (frame - 3) / 1.5).
Ticks = combat/SrLegsSystem.java:
  0-2 side on in a wide horse stance, the aura bursts; 4-5 round to his right on the right foot, the left knee up by his
  face; 6-18 nine kicks of the left leg, the right one never leaving the ground, the body thrown back, the left arm over
  his head; 19-22 the leg drawn in; 23-28 he steps down with his back to it and curls up, head by the knees; 29 the right
  heel driven up behind him, hands on the ground, held; 41 he comes up and round, the right knee high; 47 the wide stance.
sr_u3_victim: rocked by the nine, bent over, swaying back on its feet, folded over the leg, thrown up and back, on its back."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P, _both_arms
from anims_seiran import STANCE, BARRAGE_DELAYS, s
from anims_seiran_combo import _horse, reel
import anims_seiran_dragon as D

KICKS = (6, 7, 9, 10, 12, 13, 15, 16, 18)
#: how high each one goes (the angle of the leg: 90 = level)
RAISE = (92, 124, 84, 104, 58, 116, 78, 62, 70)
HIT, LAND, LEN, GETUP, VLEN, MISS_LEN = 29, 51, 62, 84, 100, 24


def _stand(yaw=74, k=0.0):
    """Side on, his back to whoever looks from his right: sunk between his knees, the arms bent at his sides."""
    p = P(_w(crouch=0.80 - 0.1 * k), _both_arms(-6, yaw=4, roll=-34, flex=66)).merged(_horse(38, 64, 78))
    return p.merged(Pose(Root=J(yaw=yaw, pitch=-3), Torso=J(), Chest=J(yaw=-6), Head=J(yaw=-62, pitch=2)))


def _on_one(leg, knee, back=0.0, yaw=-72, fwd=8, sway=0.0):
    """On the right foot, the chest to his right; the left leg raised to 'leg', bent by 'knee'; back = thrown back from it."""
    p = P(_w(crouch=0.12), _arm("R", 24, yaw=-16, roll=-74, flex=124), _arm("L", 96, yaw=0, roll=-70 - 20 * back, flex=96))
    return p.merged(Pose(Root=J(yaw=yaw + sway, roll=15 * back, lift=0.0), Torso=J(roll=13 * back, yaw=sway), Chest=J(roll=12 * back), Head=J(yaw=56, roll=-20 * back, pitch=4),
                         Thigh_L=J(roll=leg, pitch=fwd), Leg_L=J(flex=knee), Thigh_R=J(pitch=6, roll=-15 * back - 2), Leg_R=J(flex=16)))


def _keys(kicks=len(KICKS)):
    k = []

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    key(0, _stand())
    key(1.4, _stand(k=1.0))
    # ---- round to his right over the right foot, the left leg swung up from behind
    key(2.4, P(_w(turn=20, lean=18, crouch=0.5), _arm("L", 70, yaw=20, roll=-50, flex=70), _arm("R", -10, yaw=0, roll=-50, flex=80)).merged(Pose(
        Root=J(yaw=26, lift=0.0), Thigh_R=J(pitch=44, roll=-8), Leg_R=J(flex=56), Thigh_L=J(pitch=-26, roll=14), Leg_L=J(flex=40))))
    key(3.6, _on_one(92, 124, 0.2, yaw=-44, fwd=26))
    key(4.9, _on_one(146, 142, 0.35, yaw=-64, fwd=6), "slow")
    # ---- the nine
    for i, t in enumerate(KICKS[:kicks]):
        sway = 3 * (-1) ** i
        key(t - 0.42, _on_one(RAISE[i] - 10, 96, 0.8, fwd=26, sway=-sway))
        key(t + 0.05, _on_one(RAISE[i], 0, 1.0, sway=sway), "snap")
        key(t + 0.35, _on_one(RAISE[i] + 2, 4, 1.0, sway=sway))
    return k


def sr_u3():
    k = _keys()

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    # ---- the leg drawn in, the knee still up
    key(19.6, _on_one(88, 112, 0.9, fwd=24))
    key(21.8, _on_one(80, 124, 0.45, fwd=34), "slow")
    # ---- down with his back to it, the right arm swung out
    key(23.6, P(_w(crouch=0.4), _arm("R", 70, yaw=-30, roll=-70, flex=10), _arm("L", 40, yaw=20, roll=-40, flex=110)).merged(Pose(
        Root=J(yaw=40, pitch=-8, lift=0.0), Head=J(yaw=10, pitch=10), Thigh_L=J(pitch=22, roll=16), Leg_L=J(flex=44), Thigh_R=J(pitch=26, roll=-24), Leg_R=J(flex=48))))
    key(25.2, P(_w(lean=34, crouch=0.6), _both_arms(40, yaw=34, roll=-14, flex=104)).merged(Pose(
        Root=J(yaw=140, pitch=-22, lift=0.0), Head=J(pitch=-14), Thigh_L=J(pitch=62, roll=6), Leg_L=J(flex=76), Thigh_R=J(pitch=-6, roll=-6), Leg_R=J(flex=76))))

    # curled up on the left foot: head by the knees, the right one drawn up under him
    def curl(d):
        return P(_w(crouch=0.9), _both_arms(58 + 4 * d, yaw=40, roll=-20, flex=118)).merged(Pose(
            Root=J(yaw=180, pitch=-46 - 6 * d, lift=0.0), Torso=J(pitch=-30 - 3 * d), Chest=J(pitch=-26 - 3 * d), Head=J(pitch=-34),
            Thigh_L=J(pitch=112 + 6 * d, roll=4), Leg_L=J(flex=96 + 4 * d), Thigh_R=J(pitch=96 + 6 * d, roll=-8), Leg_R=J(flex=132)))

    key(26.8, curl(0.0), "slow")
    key(28.3, curl(1.0))

    # ---- 29: the heel straight up behind him, his hands on the ground
    def mule(d=0.0, sink=0.0):
        return P(_w(crouch=0.5), _arm("R", 150 + 4 * sink, yaw=0, roll=-22, flex=14), _arm("L", 146 + 4 * sink, yaw=0, roll=-34, flex=20)).merged(Pose(
            Root=J(yaw=180, pitch=-88 - 5 * sink, roll=0, lift=0.0), Torso=J(pitch=-14), Chest=J(pitch=-10 - 2 * d), Head=J(pitch=34 + 4 * d),
            Thigh_L=J(pitch=100 + 10 * sink, roll=4), Leg_L=J(flex=26 + 26 * sink), Thigh_R=J(pitch=-54 - 2 * d, roll=-3), Leg_R=J(flex=0)))

    key(HIT, mule(), "snap")
    for i in range(4):
        key(30 + 0.9 * i, mule((-1) ** i, 0.1 * i))
    key(35.5, mule(0, 0.8), "slow")
    key(38, mule(0, 1.0))
    # ---- up and round: the knee that kicked carried through, high
    key(40.6, P(_w(lean=26, crouch=0.8), _both_arms(30, yaw=20, roll=-40, flex=60)).merged(Pose(
        Root=J(yaw=128, pitch=-30, lift=0.0), Head=J(yaw=-30, pitch=10), Thigh_L=J(pitch=80, roll=10), Leg_L=J(flex=92), Thigh_R=J(pitch=20, roll=-50), Leg_R=J(flex=90))))
    knee = P(_w(crouch=0.25), _arm("R", 34, yaw=20, roll=-34, flex=110), _arm("L", 30, yaw=10, roll=-40, flex=96)).merged(Pose(
        Root=J(yaw=78, lift=0.0), Torso=J(roll=-3), Chest=J(yaw=-8), Head=J(yaw=-64, pitch=2), Thigh_L=J(pitch=10, roll=6), Leg_L=J(flex=26), Thigh_R=J(pitch=64, roll=-52), Leg_R=J(flex=110)))
    key(42.6, knee, "slow")
    key(45.6, knee.merged(Pose(Thigh_R=J(pitch=70, roll=-54), Chest=J(yaw=-4))))
    # ---- 47: stamped down wide
    key(47.2, _stand(80), "snap")
    key(52, _stand(78, 0.3))
    key(LEN, STANCE(), "slow")
    return Clip("sr_u3", s(LEN), k, delays=BARRAGE_DELAYS)


def sr_u3_miss():
    """Nobody in reach: four of the nine into the air, and down on guard."""
    k = _keys(4)
    k += [(s(11.6), _on_one(80, 118, 0.6, fwd=30), None), (s(MISS_LEN), STANCE(), "slow")]
    return Clip("sr_u3_miss", s(MISS_LEN), k, delays=BARRAGE_DELAYS)


def _lying(**o):
    p = D._laid(**o)
    q = dict(p["Root"], tilt=0)
    q["pitch"] -= 360
    return p.merged(Pose(Root=q))


def sr_u3_victim():
    k = []

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    guard = reel(-8, knees=0.5, arms=(58, 14, 96), step=20)
    key(0, guard)
    key(5.4, guard)
    # ---- what each of the nine does to it: back, side, head, how the knees give
    blows = ((-46, 10, -20, 0.45), (40, -14, 40, 0.35), (-52, -16, -26, 0.55), (26, 16, 26, 0.40), (-40, 12, -10, 0.85), (44, -10, 44, 0.35), (-50, 14, -20, 0.55),
             (-34, -14, 6, 0.85), (-56, 8, -24, 0.7))
    for i, (t, (back, side, head, knees)) in enumerate(zip(KICKS, blows)):
        key(t + 0.35, reel(back, turn=side * 1.4, side=side, head=head, knees=knees, arms=(30 - back * 0.4, 34 + 10 * (i % 2), 30), step=14 * (-1) ** i), "snap")
    # ---- bent over, then swaying back on its toes, its arms gone out
    key(20.5, reel(-58, side=4, head=-20, knees=0.6, arms=(54, 18, 26), step=10))
    key(23.5, reel(34, side=-4, head=34, knees=0.3, arms=(-6, 46, 40), step=10), "slow")
    key(28.6, reel(44, side=-6, head=44, knees=0.22, arms=(-14, 60, 36), step=16), "slow")

    # ---- folded right over the leg, off its feet
    def fold(d):
        return reel(-104 + 3 * d, head=-34 + 6 * d, knees=0.3, arms=(104 + 6 * d, 18, 14), step=6, lift=0.10)

    key(HIT + 0.4, fold(0), "snap")
    key(30.6, fold(1))
    key(32, fold(-1))

    # ---- up: it opens, falls back into a V, its legs and arms above it
    def vee(pitch, o, legs):
        return G(Root=J(pitch=pitch, lift=0.10), Torso=J(pitch=-16 * o), Chest=J(pitch=-12 * o), Head=J(pitch=14), Arm_R=J(pitch=108, roll=-22), Hand_R=J(flex=26), Arm_L=J(pitch=120, roll=30), Hand_L=J(flex=18),
                 Thigh_R=J(pitch=legs, roll=-8), Leg_R=J(flex=30), Thigh_L=J(pitch=legs - 18, roll=12), Leg_L=J(flex=44))

    key(34.5, vee(10, 1.0, 50))
    key(38, vee(52, 1.0, 84), "slow")
    key(44, vee(64, 0.8, 92))
    key(48.5, vee(84, 0.3, 70))
    key(LAND, _lying(arms=40, legs=34))
    key(LAND + 2, _lying(lift=0.20, pitch=462, arms=70, legs=60))
    key(LAND + 4.4, _lying())
    key(LAND + 6, _lying(lift=0.05, arms=16, legs=8))
    key(LAND + 7.4, _lying())
    key(GETUP, _lying())
    key(GETUP + 5, G(Root=J(pitch=34, lift=0.0), Torso=J(pitch=-30), Chest=J(pitch=-24), Head=J(pitch=-14), Arm_R=J(pitch=-34, roll=-26), Hand_R=J(flex=14), Arm_L=J(pitch=-30, roll=30), Hand_L=J(flex=18),
                     Thigh_R=J(pitch=112, roll=-12), Leg_R=J(flex=104), Thigh_L=J(pitch=86, roll=14), Leg_L=J(flex=40)), "slow")
    key(GETUP + 10.5, reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow")
    key(VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return Clip("sr_u3_victim", s(VLEN), k, delays=BARRAGE_DELAYS)


def sr_u3_dead():
    return Clip("sr_u3_dead", s(40), [(0.0, _lying(), None), (s(40), _lying(), None)])


LEGS = [sr_u3, sr_u3_miss, sr_u3_victim, sr_u3_dead]
