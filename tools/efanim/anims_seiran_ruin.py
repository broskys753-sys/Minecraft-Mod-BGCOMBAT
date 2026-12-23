"""0.77: the first ability of Seiran's ultimate. The first half is the series of ability 4 as it was (anims_seiran_dragon); the
second is the user's "Video Project 17" (30 frames a second, tick = 66 + frame / 1.5). Ticks = combat/SrRuinSystem.java:
  66-74 one hand over, one under, the sphere between them growing; 75 it bursts; 78 the arms flung wide, a light on each
  fist, the chest out; 84-95 the head thrown back, laughing; 98 both fists into its belly together, a very deep lunge, held
  till 125; 126-137 crouched, drawn together; 141 the blast; 160-176 upright, the hand raised to the sky, then lowered.
sr_u2_victim: the series; on its feet; doubled up forward over the two fists; thrown, on its back from LAND to GETUP."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P, _both_arms
from anims_seiran import STANCE, BARRAGE_DELAYS, s
from anims_seiran_combo import _horse, reel
import anims_seiran_dragon as D

HIT, NIGHT, BLAST, LAND, LEN, GETUP, VLEN = 98, 126, 141, 160, 198, 196, 212


def _sphere(k):
    """The right hand above, the left below, palms to each other; k = how big it has grown between them."""
    return P(_w(turn=-14, lean=8 - 6 * k, crouch=0.62 + 0.1 * k), _arm("R", 100 + 12 * k, yaw=30, roll=-30 - 14 * k, flex=54 - 12 * k),
             _arm("L", 40 - 14 * k, yaw=30, roll=-8, flex=62 - 6 * k)).merged(_horse(46, 24, 72)).merged(Pose(Head=J(pitch=8 + 2 * k, yaw=10)))


def _wide(k=0.0, head=-8, shake=0.0):
    """Both arms straight out to the sides, the chest thrown out; k = thrown further back."""
    p = P(_w(lean=-14 - 8 * k, crouch=0.56), _both_arms(10 + 3 * shake, yaw=-8, roll=-92 - 6 * k + 2 * shake, flex=6)).merged(_horse(48, 30, 76))
    return p.merged(Pose(Head=J(pitch=head, yaw=2 * shake)))


def _two(k=0.0, deep=0.0):
    """Both fists driven in side by side, the front leg bent double, the other stretched right out behind."""
    p = P(_w(lean=26 + 3 * deep, crouch=0.98 + 0.06 * deep, fwd=0.24), _both_arms(100 + 1.5 * k, yaw=15, roll=-2, flex=4, sh=(16, 20)))
    return p.merged(Pose(Thigh_L=J(pitch=92, yaw=-10, roll=10), Leg_L=J(flex=96 + 3 * deep), Thigh_R=J(pitch=-50, yaw=12, roll=-10), Leg_R=J(flex=2), Head=J(pitch=26 - 4 * deep, yaw=-6)))


def _coil(k=0.0):
    """Low, the arms crossed before him, his head down: all of it drawn into him."""
    return P(_w(lean=28 + 8 * k, crouch=1.08), _arm("R", 62, yaw=48, roll=-6, flex=96), _arm("L", 54, yaw=50, roll=-4, flex=104)).merged(_horse(84, 34, 112)).merged(Pose(Head=J(pitch=-6)))


def sr_u2():
    k = D._keys(60.95)

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    # ---- he draws up out of the last blow, the hands coming together
    key(63.6, P(_w(turn=-20, lean=14, crouch=0.6), _arm("R", 70, yaw=20, roll=-50, flex=96), _arm("L", 20, yaw=20, roll=-30, flex=96)).merged(_horse(44, 20, 68)))
    key(65.6, _sphere(0.0), None)
    key(72.5, _sphere(1.0), "slow")
    # ---- closed on it: it bursts
    key(75.0, P(_w(turn=-6, lean=14, crouch=0.7), _arm("R", 78, yaw=40, roll=-14, flex=66), _arm("L", 62, yaw=40, roll=-10, flex=66)).merged(_horse(48, 26, 74)), None)
    key(77.4, _wide(0.2), "snap")
    key(80, _wide(0.5, shake=0.4))
    key(84, _wide(0.6, head=-14), "slow")
    for i in range(5):  # laughing
        key(85.6 + 1.8 * i, _wide(0.8, head=-22 - 5 * (i % 2), shake=(-1) ** i * 0.5))
    # ---- both arms behind him, and in
    key(95.6, P(_w(lean=20, crouch=0.7), _both_arms(-40, yaw=-4, roll=-24, flex=70)).merged(_horse(60, 12, 80)), None)
    key(HIT - 0.3, _two(), "snap")
    for i in range(9):
        key(99.5 + 2.9 * i, _two((-1) ** i, 0.12 * i))
    # ---- (cut) low in the middle of the spiral; the blast throws his arms open
    key(125.3, _two(0, 1.0))
    key(NIGHT + 0.1, _coil(), "linear")
    key(BLAST - 2, _coil(1.0), "slow")
    key(BLAST + 0.6, P(_w(lean=-10, crouch=0.5), _both_arms(40, yaw=-10, roll=-84, flex=8)).merged(_horse(44, 26, 70)), "snap")
    key(156, P(_w(lean=-4, crouch=0.2), _both_arms(20, yaw=-6, roll=-50, flex=20)), "slow")
    # ---- the light still on him: a hand up to the sky, then down, and on guard
    high = P(_w(turn=14, lean=-8, crouch=0.12), _arm("R", 164, yaw=14, roll=-12, flex=30, sh=(12, 6)), _arm("L", 4, yaw=0, roll=-18, flex=26)).merged(Pose(Head=J(pitch=-22, yaw=-8)))
    key(164, high, "slow")
    key(176, high.merged(Pose(Hand_R=J(flex=38))))
    low = P(_w(turn=-4, lean=2, crouch=0.10), _arm("R", 24, yaw=8, roll=-12, flex=34), _arm("L", 10, yaw=4, roll=-12, flex=26)).merged(Pose(Head=J(pitch=2)))
    key(184, low, "slow")
    key(190, low)
    key(LEN, STANCE(), "slow")
    return Clip("sr_u2", s(LEN), k, delays=BARRAGE_DELAYS)


def _lying(**o):
    p = D._laid(**o)
    return p.merged(Pose(Root=dict(p["Root"], tilt=0)))


def sr_u2_victim():
    v = D.sr_s4_victim()
    k = [q for q in v.keys if q[0] <= s(62.7)]

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    # ---- it staggers back, on its feet, and stands swaying
    key(64.5, reel(-20, head=-10, knees=0.5, arms=(26, 20, 30), step=-18))
    key(70, reel(10, head=8, knees=0.35, arms=(10, 22, 30), step=12), "slow")
    key(80, reel(-12, head=-14, knees=0.45, arms=(16, 16, 26), step=12), "slow")
    key(92, reel(6, head=2, knees=0.35, arms=(12, 20, 30), step=12), "slow")
    key(HIT - 0.4, reel(4, head=4, knees=0.35, arms=(20, 24, 30), step=12))

    # ---- both fists in its belly (0.108: as the yellow figure of the user's picture): carried on them, its feet off the ground, its back
    # bowed out behind, the head and both arms hanging forward over his, the legs trailing out ahead of it
    def fold(d=0.0, deep=0.0):
        return G(Root=J(pitch=26 + 1.5 * d + 3 * deep, lift=0.20, pos=(0, 0.06, 0)), Torso=J(pitch=-38 - 4 * deep), Chest=J(pitch=-40 - 4 * deep), Head=J(pitch=30 + 5 * d - 6 * deep),
                 Arm_R=J(pitch=144 + 3 * d + 6 * deep, yaw=-16, roll=-8), Hand_R=J(flex=4), Arm_L=J(pitch=140 - 3 * d + 6 * deep, yaw=16, roll=8), Hand_L=J(flex=8),
                 Thigh_R=J(pitch=46 + 2 * d, roll=-6), Leg_R=J(flex=16 - 3 * d), Thigh_L=J(pitch=38 - 2 * d, roll=6), Leg_L=J(flex=22 + 3 * d))

    key(HIT + 0.5, fold(), "snap")
    for i in range(9):
        key(99.8 + 2.9 * i, fold((-1) ** i, 0.12 * i))
    key(BLAST - 0.4, fold(0, 1.0))

    # ---- thrown: over backwards, one turn, on its back
    def flung(pitch, o):
        return G(Root=J(pitch=pitch, lift=0.10), Torso=J(pitch=20 * o), Chest=J(pitch=18 * o), Head=J(pitch=26 * o), Arm_R=J(pitch=-20 + 60 * (1 - o), roll=-70), Hand_R=J(flex=20),
                 Arm_L=J(pitch=-6 + 50 * (1 - o), roll=80), Hand_L=J(flex=26), Thigh_R=J(pitch=-14 + 30 * (1 - o), roll=-16), Leg_R=J(flex=34), Thigh_L=J(pitch=10 + 26 * (1 - o), roll=18), Leg_L=J(flex=52))

    key(BLAST + 1, flung(40, 1.0), "snap")
    key(147, flung(130, 0.8))
    key(153, flung(270, 0.5))
    key(157.5, flung(400, 0.3))
    key(LAND, _lying())
    key(LAND + 1.8, _lying(lift=0.18, pitch=442, arms=52, legs=30))
    key(LAND + 3.8, _lying())
    key(GETUP, _lying())

    def up(p):
        q = dict(p["Root"])
        return p.merged(Pose(Root=dict(q, pitch=360 + q.get("pitch", 0.0), lift=0.0)))

    key(GETUP + 5, G(Root=J(pitch=360 + 34, lift=0.0), Torso=J(pitch=-30), Chest=J(pitch=-24), Head=J(pitch=-14), Arm_R=J(pitch=-34, roll=-26), Hand_R=J(flex=14), Arm_L=J(pitch=-30, roll=30), Hand_L=J(flex=18),
                     Thigh_R=J(pitch=112, roll=-12), Leg_R=J(flex=104), Thigh_L=J(pitch=86, roll=14), Leg_L=J(flex=40)), "slow")
    key(GETUP + 10.5, up(reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34)), "slow")
    key(VLEN, up(reel(0, knees=0.3, arms=(40, 14, 84), step=12)), "slow")
    return Clip("sr_u2_victim", s(VLEN), k, delays=BARRAGE_DELAYS)


def sr_u2_dead():
    return Clip("sr_u2_dead", s(40), [(0.0, _lying(), None), (s(40), _lying(), None)])


RUIN = [sr_u2, sr_u2_victim, sr_u2_dead]
