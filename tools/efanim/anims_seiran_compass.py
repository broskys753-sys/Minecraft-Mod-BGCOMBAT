"""0.69: Seiran's ability 3 (C), after the user's fourth reference video (30 frames a second, tick = (frame - 4) / 1.5).
Ticks = combat/SrCompassSystem.java:
  0-5 he draws himself up on one leg, the arms raised before him, 6 the foot stamped down (the circle opens on the
  ground, the blast reaches the target), held low, square to the front (the user's picture); 21 sunk right down; 22 off the
  mark, flat out (the close ups: face, eye); 36 over the target, the leg straight up, 38.5 the heel driven down on its
  back (0.70, a fist before), held there; 50-56 a backward flip off it, 60.5 on his toes, 62.5 low, 66 on guard.
sr_s3_victim is the target's: caught by the blast, bent over, and flattened - it stays down till GETUP."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P
from anims_seiran import STANCE, BARRAGE_DELAYS, FAST_DELAYS, s
from anims_seiran_combo import _lunge, _horse, reel

STOMP, DASH, SLAM, FLIP, TIP, LEN = 6, 22, 38.5, 50, 60.5, 74
GETUP, VLEN = 94, 110
MISS_LEN = 26


def _raised():
    """On the right leg, the left knee up to the belt, the right fist by the brow, the left arm out before him."""
    return P(_w(turn=-30, lean=-4, crouch=0.12, shift=1.1), _arm("R", 108, yaw=30, roll=-30, flex=122), _arm("L", 96, yaw=6, roll=-6, flex=34)).merged(
        Pose(Thigh_L=J(pitch=96, yaw=-4, roll=6), Leg_L=J(flex=88), Thigh_R=J(pitch=2, yaw=10, roll=-6), Leg_R=J(flex=16)))


def _palm(sink=0.0):
    """Low between his knees, the left palm out at the target, the right fist drawn back at the hip."""
    return P(_w(turn=-58, lean=6 + 6 * sink, crouch=0.80 + 0.1 * sink), _arm("L", 88, yaw=-34, roll=-4, flex=6, sh=(8, 12)), _arm("R", -22, yaw=4, roll=-34, flex=112)).merged(
        Pose(Thigh_L=J(pitch=76 + 6 * sink, yaw=-8, roll=14), Leg_L=J(flex=88 + 8 * sink), Thigh_R=J(pitch=-26, yaw=16, roll=-24), Leg_R=J(flex=46 + 10 * sink)))


def _open(k=0.0):
    """0.70, the user's picture: square to the front, low over feet set wide, the right forearm up before him with the
    palm out, the left fist by the ribs, the elbow back."""
    return P(_w(turn=8, lean=4 + 3 * k, crouch=0.92 + 0.06 * k), _arm("R", 96, yaw=-4, roll=-14, flex=62, sh=(6, 8)), _arm("L", -26, yaw=0, roll=-42, flex=104)).merged(_horse(66, 46, 96)).merged(
        Pose(Head=J(pitch=2, yaw=-6)))


def _prowl(k=0.0):
    """Flat out: the body thrown forward, both arms swept back like wings."""
    return P(_w(turn=-40 + 4 * k, lean=62 + 6 * k, crouch=0.72, fwd=0.2), _arm("R", -38 - 6 * k, yaw=-10, roll=-52, flex=26), _arm("L", 34, yaw=-20, roll=-92, flex=14)).merged(
        _lunge(82, 78, -54, 14)).merged(Pose(Head=J(pitch=44, yaw=22)))


def _heel(k=0.0):
    """Standing on its back on the right foot (k 0 = the weight still coming down, 1 = straightened up), the left leg
    folded behind, the arms thrown back by the fall."""
    return G(Root=J(pitch=-10 + 4 * k, yaw=-10, lift=0.27, pos=(-0.11, 0.98 - 0.10 * k, 0)), Torso=J(pitch=-26 + 14 * k, yaw=-4), Chest=J(pitch=-22 + 12 * k, yaw=-8), Head=J(pitch=-4 - 12 * k, yaw=10),
             Arm_R=J(pitch=-50 + 24 * k, roll=-56), Hand_R=J(flex=24), Arm_L=J(pitch=-34 + 30 * k, roll=62), Hand_L=J(flex=28 + 20 * k),
             Thigh_R=J(pitch=62 - 34 * k, roll=6), Leg_R=J(flex=74 - 40 * k), Thigh_L=J(pitch=-16 + 10 * k, roll=14), Leg_L=J(flex=98 - 10 * k))


def sr_s3():
    k = [(0.0, STANCE(), None)]

    def key(t, pose, shape=None):
        k.append((t, pose, shape))

    key(3.2, _raised(), "slow")
    key(4.9, _raised().merged(Pose(Thigh_L=J(pitch=106, yaw=-4, roll=6))))
    key(STOMP, _palm(), "snap")
    key(7.2, _palm(1.0))
    # ---- square to the front, as in the picture, while the circle is seen whole
    key(12.5, _open(), "slow")
    key(19.8, _open(1.0), "slow")
    # ---- the head goes down, the fists to the ground beside his knees: a spring pressed flat
    coil = P(_w(turn=0, lean=58, crouch=1.12), _arm("R", 34, yaw=-12, roll=-56, flex=72), _arm("L", 34, yaw=-12, roll=-56, flex=72)).merged(_horse(80, 34, 112)).merged(Pose(Head=J(pitch=-26)))
    key(21.2, coil, None)
    key(23.2, _prowl(), None)
    key(32.6, _prowl(1.0), "slow")
    # ---- over it, the right leg straight up beside his head; then the heel comes down with all of him behind it
    key(35.4, G(Root=J(pitch=14, yaw=-10, lift=0.95, pos=(0, 0.25, 0)), Torso=J(pitch=4), Chest=J(pitch=-6), Head=J(pitch=-26, yaw=8), Arm_R=J(pitch=-30, roll=-58), Hand_R=J(flex=30), Arm_L=J(pitch=40, roll=70), Hand_L=J(flex=30),
                Thigh_R=J(pitch=146, roll=-12), Leg_R=J(flex=6), Thigh_L=J(pitch=-6, roll=8), Leg_L=J(flex=62)))
    key(37.0, G(Root=J(pitch=12, yaw=-10, lift=1.05, pos=(0, 0.5, 0)), Torso=J(pitch=0), Chest=J(pitch=-10), Head=J(pitch=-28, yaw=8), Arm_R=J(pitch=-40, roll=-60), Hand_R=J(flex=30), Arm_L=J(pitch=56, roll=66), Hand_L=J(flex=30),
                Thigh_R=J(pitch=154, roll=-12), Leg_R=J(flex=2), Thigh_L=J(pitch=-14, roll=8), Leg_L=J(flex=70)))
    key(SLAM, _heel(), "snap")
    key(40.3, _heel(-0.12))
    key(44.5, _heel(0.9), "slow")
    key(47.5, _heel(1.0))
    key(48.9, _heel(0.15))

    # ---- a ball, over backwards, opened again at the top
    def tuck(pitch, lift, knees, arms, flex=100):
        return G(Root=J(pitch=pitch, lift=lift), Torso=J(pitch=-30), Chest=J(pitch=-26), Head=J(pitch=-18), Arm_R=J(pitch=arms, roll=-16), Hand_R=J(flex=60),
                 Arm_L=J(pitch=arms - 8, roll=18), Hand_L=J(flex=66), Thigh_R=J(pitch=knees, roll=-8), Leg_R=J(flex=flex), Thigh_L=J(pitch=knees - 8, roll=8), Leg_L=J(flex=flex))

    key(FLIP, tuck(10, 0.15, 92, 72))
    key(51.8, tuck(130, 0.85, 116, 84, 122))
    key(53.6, tuck(250, 1.25, 108, 80, 116))

    def hang(lift, pitch, knees, right, left):
        return G(Root=J(pitch=360 + pitch, lift=lift, yaw=-14), Torso=J(pitch=-6, yaw=-6), Chest=J(pitch=-6, yaw=-8), Head=J(pitch=-8, yaw=20), Arm_R=J(pitch=right, yaw=-6, roll=-14),
                 Hand_R=J(flex=26), Arm_L=J(pitch=left, roll=44), Hand_L=J(flex=40), Thigh_R=J(pitch=knees, roll=-5), Leg_R=J(flex=knees * 1.5 + 8), Thigh_L=J(pitch=knees * 0.2 - 10, roll=6),
                 Leg_L=J(flex=knees * 0.8 + 10))

    key(55.5, hang(1.30, -26, 52, 96, 30))
    key(58, hang(0.92, -10, 22, 122, 20))
    key(TIP, hang(0.0, 0, 8, 138, 40))

    def after(p):
        r = dict(p.get("Root", {}))
        r["pitch"] = 360 + r.get("pitch", 0.0)
        r["lift"] = 0.0
        return p.merged(Pose(Root=r))

    key(62.6, after(P(_w(turn=-36, lean=26, crouch=1.05, shift=0.3), _arm("L", 62, yaw=24, roll=-22, flex=70), _arm("R", 30, yaw=10, roll=-40, flex=96)).merged(_horse(84, 30, 116))))
    key(65, after(P(_w(turn=-34, lean=20, crouch=0.95), _arm("L", 70, yaw=18, roll=-18, flex=56), _arm("R", 20, yaw=10, roll=-46, flex=108)).merged(_horse(74, 32, 102))), "slow")
    key(69.5, after(P(_w(turn=-24, lean=2, crouch=0.72), _arm("L", 30, yaw=-8, roll=-52, flex=66), _arm("R", 26, yaw=-8, roll=-54, flex=74)).merged(_horse(54, 34, 78))), "slow")
    key(LEN, after(STANCE()), "slow")
    return Clip("sr_s3", s(LEN), [(s(t), p, sh) for t, p, sh in k], delays=BARRAGE_DELAYS)


def sr_s3_miss():
    """26 ticks: the stamp and the circle, nobody in it."""
    k = [(0.0, STANCE(), None), (3.2, _raised(), "slow"), (4.9, _raised(), None), (STOMP, _palm(), "snap"), (7.2, _palm(1.0), None), (18, _palm(0.3), "slow"), (MISS_LEN, STANCE(), "slow")]
    return Clip("sr_s3_miss", s(MISS_LEN), [(s(t), p, sh) for t, p, sh in k], delays=FAST_DELAYS)


def _flat(lift=0.0, head=6, arms=112, legs=0, spread=34, roll=0.0):
    """Face down on the ground, its chest where the fist is (the root behind it), limbs thrown wide."""
    return G(Root=J(pitch=-90, roll=roll, lift=lift, pos=(0, -0.42, 0)), Torso=J(pitch=2), Chest=J(pitch=2), Head=J(pitch=head, yaw=26), Arm_R=J(pitch=arms, roll=-spread - 26),
             Hand_R=J(flex=30), Arm_L=J(pitch=arms - 22, roll=spread + 34), Hand_L=J(flex=44), Thigh_R=J(pitch=legs, roll=-14), Leg_R=J(flex=6), Thigh_L=J(pitch=legs + 5, roll=18), Leg_L=J(flex=16))


def sr_s3_victim():
    """110 ticks."""
    k = []

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    key(0, reel(0, knees=0.35, arms=(52, 14, 100), step=14))
    key(6.2, reel(-6, knees=0.4, arms=(56, 14, 104), step=14))
    # ---- the blast: folded round it, swept back on its heels
    key(7.4, reel(-74, turn=22, side=10, head=-10, knees=0.5, arms=(70, 34, 24), step=20, lift=0.06), "snap")
    key(10, reel(-60, turn=26, side=12, head=4, look=10, knees=0.6, arms=(40, 50, 36), step=24))
    key(15, reel(-46, turn=14, side=-4, head=-10, knees=0.55, arms=(24, 26, 40), step=20), "slow")
    key(24, reel(-54, turn=6, side=5, head=-16, knees=0.6, arms=(30, 18, 24), step=18), "slow")
    key(34, reel(-64, turn=-4, side=-3, head=-12, knees=0.66, arms=(44, 18, 18), step=16), "slow")
    key(37.2, reel(-92, head=-16, knees=0.8, arms=(70, 24, 14), step=12))
    # ---- driven into the ground, one short bounce, then nothing moves
    key(SLAM + 0.3, _flat(arms=96, legs=4), "snap")
    key(40.2, _flat(lift=0.16, head=26, arms=70, legs=-26, spread=46))
    key(42.2, _flat(arms=118, legs=2))
    key(43.2, _flat(lift=0.03, head=10, arms=110, legs=-6))
    key(44.4, _flat(arms=114))
    key(GETUP, _flat(arms=114))
    # ---- up: on its hands, on a knee, on its feet
    key(GETUP + 5, G(Root=J(pitch=-74, pos=(0, -0.36, -0.2)), Torso=J(pitch=-2), Chest=J(pitch=8), Head=J(pitch=10), Arm_R=J(pitch=78, roll=-14), Hand_R=J(flex=16),
                     Arm_L=J(pitch=78, roll=14), Hand_L=J(flex=16), Thigh_R=J(pitch=70, roll=-8), Leg_R=J(flex=80), Thigh_L=J(pitch=58, roll=8), Leg_L=J(flex=78)), "slow")
    key(GETUP + 10, reel(-52, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow")
    key(VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return Clip("sr_s3_victim", s(VLEN), k, delays=BARRAGE_DELAYS)


def sr_s3_dead():
    """Killed by the fist: it stays as it lies."""
    return Clip("sr_s3_dead", s(40), [(0.0, _flat(arms=114), None), (s(40), _flat(arms=114), None)])


COMPASS = [sr_s3, sr_s3_miss, sr_s3_victim, sr_s3_dead]
