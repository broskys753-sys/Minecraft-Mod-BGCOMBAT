"""0.66: Seiran's ability 1 (Z), the combo of the user's reference video, pose by pose and at its speed
(30 frames a second there: tick = frame / 1.5 + 1.67). Ticks = combat/SrBarrageSystem.java:
  5 left body blow, 9 right over the top, 16-21 a flurry, 22 the ram in a deep lunge, 28 the right arm shot up out of a
  horse stance, then one long turn to his left: 35 spinning left kick, 40 right kick in the air, 45 left leg whipped up
  high, 49 backflip kick, 54 lands, 59 the last right out of a crouch; he is left with one arm stretched out behind him.
sr_s1 is his, sr_s1_victim the target's (one clip each for the whole move, so they never drift apart)."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P, _both_arms
from anims_seiran import STANCE, COMBO_DELAYS, s

H1, H2, RUSH0, RUSH1, RAM, RISE = 5, 9, 16, 21, 22, 28
KICK1, KICK2, KICK3, FLIP, LAND, FIN, LEN = 35, 40, 45, 49, 54, 59, 78
MISS_LEN = 24


def _at(pose, yaw, **root):
    """The same pose with the whole body turned to 'yaw' (the running total: + = to his left)."""
    r = dict(pose["Root"], yaw=pose["Root"].get("yaw", 0.0) + yaw)
    r.update(root)
    return pose.merged(Pose(Root=r))


def _lunge(front=72, knee=84, back=-42, back_knee=8):
    """The left leg deep in front, the right one stretched straight out behind."""
    return Pose(Thigh_L=J(pitch=front, yaw=-6, roll=6), Leg_L=J(flex=knee), Thigh_R=J(pitch=back, yaw=8, roll=-6), Leg_R=J(flex=back_knee))


def _horse(pitch=46, roll=36, flex=74):
    """Both knees out to the sides, sunk between them."""
    return Pose(Thigh_R=J(pitch=pitch, yaw=14, roll=-roll), Leg_R=J(flex=flex), Thigh_L=J(pitch=pitch, yaw=-14, roll=roll), Leg_L=J(flex=flex))


def _air(yaw, lift, pitch=0.0, roll=0.0, y=0.0, **joints):
    """In the air: the body upright (or pitched back, + ), the limbs given."""
    p = P(_w(crouch=0.1), _both_arms(50, yaw=40, roll=-14, flex=120))
    return p.merged(Pose(Root=J(yaw=yaw, pitch=pitch, roll=roll, lift=lift, pos=(0, y, 0)), Torso=J(), Chest=J(), Head=J())).merged(Pose(**joints))


def _combo_keys():
    k = []

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    key(0, STANCE())
    # ---- 5: the step in, sunk low with the left shoulder wound, the left fist up into the belly
    key(3.4, P(_w(turn=34, lean=20, crouch=0.78, fwd=0.05, shift=-0.8), _arm("L", -24, yaw=0, roll=-34, flex=112), _arm("R", 58, yaw=22, roll=-14, flex=112)), "slow")
    key(H1, P(_w(turn=-36, lean=24, crouch=0.62, fwd=0.14, shift=0.7), _arm("L", 62, yaw=24, roll=-20, flex=52, sh=(8, 14)), _arm("R", -26, yaw=-8, roll=-58, flex=112)), "snap")
    # ducked under, the right drawn down and back
    key(7.6, P(_w(turn=-50, lean=38, crouch=0.8, shift=1.0), _arm("R", -36, yaw=-6, roll=-40, flex=96), _arm("L", 66, yaw=26, roll=-14, flex=96)))
    # ---- 9: the right thrown up over his shoulder, the left flung back
    key(H2, P(_w(turn=50, lean=8, crouch=0.42, fwd=0.14, shift=-0.8), _arm("R", 104, yaw=20, roll=-26, flex=14, sh=(14, 18)), _arm("L", -34, yaw=-4, roll=-44, flex=44)), "snap")
    key(11.4, P(_w(turn=56, lean=4, crouch=0.40, fwd=0.14, shift=-0.9), _arm("R", 112, yaw=34, roll=-26, flex=26, sh=(16, 22)), _arm("L", -38, yaw=-4, roll=-50, flex=40)))
    # gathered: the right elbow high behind his ear, the weight on the back foot
    key(14, P(_w(turn=-34, lean=2, crouch=0.5, shift=0.8), _arm("R", 8, yaw=-30, roll=-92, flex=118), _arm("L", 74, yaw=22, roll=-10, flex=84)), "slow")
    # ---- 16-21: a fist every tick, leaning into it off the stretched back leg
    import random
    rnd = random.Random(66)
    for i, t in enumerate(range(RUSH0, RUSH1 + 1)):
        side, other = ("R", "L") if i % 2 == 0 else ("L", "R")
        turn = 30 if side == "R" else -30
        hit = P(_w(turn=turn, lean=20 + i, crouch=0.5, fwd=0.2), _arm(side, 92 + rnd.uniform(-16, 14), yaw=6 + rnd.uniform(-6, 10), roll=-2, flex=0, sh=(14, 18)),
                _arm(other, 10, yaw=-30, roll=-58, flex=120)).merged(_lunge(50, 58, -32, 10))
        key(t, hit, "snap")
        key(t + 0.3, hit)
    # ---- 22: the ram - the whole body behind the left fist, the right elbow up, a very deep lunge; then he sinks on
    ram = P(_w(turn=-24, lean=38, crouch=0.8, fwd=0.18), _arm("L", 88, yaw=12, roll=-8, flex=24, sh=(12, 16)), _arm("R", 64, yaw=10, roll=-84, flex=122)).merged(_lunge(78, 92, -50, 6))
    key(RAM, ram, "snap")
    key(26, P(_w(turn=-34, lean=52, crouch=0.95, fwd=0.18), _arm("L", 56, yaw=30, roll=-10, flex=92), _arm("R", -22, yaw=0, roll=-44, flex=104)).merged(_lunge(90, 100, -54, 6)))
    # ---- 28: up out of it, side on in a horse stance, the right arm shot out up at the chin, the left fist at the hip
    rise = P(_w(crouch=0.85), _arm("L", -22, yaw=0, roll=-30, flex=112)).merged(_horse(52, 40, 82)).merged(Pose(
        Root=J(yaw=76, pitch=-2, roll=4), Torso=J(roll=4), Chest=J(yaw=-6, roll=3), Head=J(yaw=-70, pitch=4),
        Shoulder_R=J(roll=-10), Arm_R=J(roll=-108, pitch=6), Hand_R=J(flex=2)))
    key(RISE, rise, "snap")
    key(30.6, rise.merged(Pose(Arm_R=J(roll=-114, pitch=4), Chest=J(yaw=-10, roll=2))))
    # he turns on round to his left, low, the left knee drawn up
    key(32.4, P(_w(lean=16, crouch=0.62), _arm("R", 64, yaw=40, roll=-10, flex=96), _arm("L", 20, yaw=10, roll=-60, flex=70)).merged(Pose(
        Root=J(yaw=176, pitch=-8, lift=0.0), Head=J(yaw=30, pitch=8))))
    key(33.8, P(_w(lean=8, crouch=0.6), _arm("R", 58, yaw=50, roll=-10, flex=118), _arm("L", 110, yaw=10, roll=-40, flex=80)).merged(Pose(
        Root=J(yaw=238, pitch=-4, roll=14, lift=0.0), Torso=J(roll=14, pitch=-6), Chest=J(roll=12, pitch=-6), Head=J(yaw=40, roll=-8),
        Thigh_L=J(pitch=58, roll=36), Leg_L=J(flex=104), Thigh_R=J(pitch=22, roll=-6), Leg_R=J(flex=46))))
    # ---- 35: the spinning kick, side on, the left leg straight out at the belly, the body thrown over the other way
    key(KICK1, P(_w(crouch=0.4), _arm("R", 66, yaw=58, roll=-8, flex=124), _arm("L", 52, yaw=40, roll=-16, flex=112)).merged(Pose(
        Root=J(yaw=276, roll=24, lift=0.0), Torso=J(roll=20), Chest=J(roll=16), Head=J(yaw=52, roll=-22),
        Thigh_L=J(roll=104, pitch=10), Leg_L=J(flex=0), Thigh_R=J(pitch=8, roll=-10), Leg_R=J(flex=34))), "snap")
    # carried through: off the ground, the leg trailing out behind, the chest down towards the target
    key(36.2, _air(400, 0.26, pitch=-46, Torso=J(pitch=-8), Head=J(pitch=34), Arm_R=J(pitch=40, roll=-50), Hand_R=J(flex=30), Arm_L=J(pitch=10, roll=60), Hand_L=J(flex=20),
                   Thigh_L=J(pitch=-46, roll=12), Leg_L=J(flex=12), Thigh_R=J(pitch=34), Leg_R=J(flex=40)))
    key(37.2, _air(508, 0.56, pitch=-22, Thigh_L=J(pitch=40, roll=20), Leg_L=J(flex=96), Thigh_R=J(pitch=44, roll=-14), Leg_R=J(flex=90)))
    key(38.3, _air(636, 0.78, pitch=2, Torso=J(roll=-4), Head=J(yaw=54), Arm_R=J(pitch=10, roll=-66), Hand_R=J(flex=34), Arm_L=J(pitch=70, yaw=-24, roll=14), Hand_L=J(flex=112),
                   Thigh_L=J(pitch=30, roll=52), Leg_L=J(flex=44), Thigh_R=J(pitch=12, roll=-60), Leg_R=J(flex=58)))
    # ---- 40: a full turn later, the right leg whipped round into the ribs, in the air
    kick2 = _air(764, 0.68, pitch=12, Torso=J(pitch=6, yaw=10), Chest=J(pitch=4, yaw=12), Head=J(yaw=-40, pitch=-8), Arm_R=J(pitch=-14, roll=-56), Hand_R=J(flex=40),
                 Arm_L=J(pitch=62, yaw=-30, roll=12), Hand_L=J(flex=112), Thigh_R=J(pitch=84, yaw=20, roll=-30), Leg_R=J(flex=0), Thigh_L=J(pitch=34, roll=8), Leg_L=J(flex=108))
    key(KICK2, kick2, "snap")
    key(41.5, _air(842, 0.56, pitch=6, Chest=J(yaw=10), Arm_R=J(pitch=34, roll=-50), Hand_R=J(flex=60), Thigh_R=J(pitch=62, yaw=14, roll=-12), Leg_R=J(flex=66), Thigh_L=J(pitch=40, roll=10), Leg_L=J(flex=104)))
    key(43, _air(970, 0.24, pitch=-4, Head=J(yaw=44), Arm_R=J(pitch=4, roll=-40), Hand_R=J(flex=30), Arm_L=J(pitch=74, yaw=10, roll=40), Hand_L=J(flex=24),
                 Thigh_L=J(pitch=46, roll=22), Leg_L=J(flex=92), Thigh_R=J(pitch=22, roll=-8), Leg_R=J(flex=48)))
    # ---- 45: down on the right foot, the left leg whipped straight up under the chin
    key(43.9, _air(1022, 0.0, pitch=2, Head=J(yaw=40), Arm_R=J(pitch=-10, roll=-46), Hand_R=J(flex=60), Thigh_L=J(pitch=70, roll=14), Leg_L=J(flex=30), Thigh_R=J(pitch=10, roll=-6), Leg_R=J(flex=34)))
    key(KICK3, _air(1046, 0.0, pitch=12, Torso=J(pitch=6), Head=J(yaw=26, pitch=-14), Arm_R=J(pitch=52, yaw=40, roll=-12), Hand_R=J(flex=112), Arm_L=J(pitch=50, yaw=-34, roll=12),
                    Hand_L=J(flex=112), Thigh_L=J(pitch=124, roll=8), Leg_L=J(flex=0), Thigh_R=J(pitch=-2, roll=-6), Leg_R=J(flex=24)), "snap")
    key(46.8, _air(1058, 0.0, pitch=20, Torso=J(pitch=10), Chest=J(pitch=8), Head=J(yaw=16, pitch=-24), Arm_R=J(pitch=10, roll=-74), Hand_R=J(flex=26), Arm_L=J(pitch=10, roll=74),
                    Hand_L=J(flex=26), Thigh_L=J(pitch=134, roll=8), Leg_L=J(flex=4), Thigh_R=J(pitch=-12, roll=-6), Leg_R=J(flex=16)))
    # ---- 49: over backwards off the standing leg, the right foot driven up through the target, upside down
    key(47.8, _air(1072, 0.06, pitch=52, Torso=J(pitch=16), Chest=J(pitch=14), Head=J(pitch=24), Arm_R=J(pitch=30, roll=-60), Hand_R=J(flex=30), Arm_L=J(pitch=30, roll=60),
                   Hand_L=J(flex=30), Thigh_L=J(pitch=118, roll=8), Leg_L=J(flex=14), Thigh_R=J(pitch=-30, roll=-6), Leg_R=J(flex=20)))
    key(FLIP, _air(1080, 0.42, pitch=164, y=-0.1, Torso=J(pitch=8), Chest=J(pitch=6), Head=J(pitch=16), Arm_R=J(pitch=80, yaw=30, roll=-16), Hand_R=J(flex=90), Arm_L=J(pitch=80, yaw=-30, roll=16),
                   Hand_L=J(flex=90), Thigh_R=J(pitch=-44, roll=-4), Leg_R=J(flex=0), Thigh_L=J(pitch=58, roll=10), Leg_L=J(flex=86)), "snap")
    key(50.6, _air(1080, 0.80, pitch=222, y=-0.45, Torso=J(pitch=-6), Head=J(pitch=10), Arm_R=J(pitch=70, yaw=30, roll=-24), Hand_R=J(flex=80), Arm_L=J(pitch=70, yaw=-30, roll=24),
                   Hand_L=J(flex=80), Thigh_R=J(pitch=-26, roll=-6), Leg_R=J(flex=10), Thigh_L=J(pitch=66, roll=10), Leg_L=J(flex=90)))
    key(52.2, _air(1080, 0.72, pitch=290, y=-0.5, Torso=J(pitch=-12), Head=J(pitch=20), Arm_R=J(pitch=120, roll=-40), Hand_R=J(flex=40), Arm_L=J(pitch=50, yaw=-20, roll=20),
                   Hand_L=J(flex=100), Thigh_R=J(pitch=-30, roll=-10), Leg_R=J(flex=30), Thigh_L=J(pitch=62, roll=8), Leg_L=J(flex=22)))
    # ---- 54: lands on the left foot, the right one behind, the right arm still up
    key(LAND, _at(P(_w(turn=-40, lean=4, crouch=0.6, shift=0.4), _arm("R", 152, yaw=-10, roll=-40, flex=34), _arm("L", 50, yaw=20, roll=-14, flex=104)).merged(_lunge(58, 66, -24, 30)), 1080, pitch=360 - 4, lift=0.0))
    # coiled: right down on the back leg, both arms gathered by the head
    key(55.6, _at(P(_w(turn=-56, lean=18, crouch=0.95, shift=1.0), _arm("R", 60, yaw=20, roll=-70, flex=126), _arm("L", 96, yaw=44, roll=-10, flex=112)), 1080, pitch=360 - 8, lift=0.0))
    # the long step in under him, the right arm cocked up behind, the left forearm in front of the face
    key(57.9, _at(P(_w(turn=-58, lean=44, crouch=0.95, fwd=0.22), _arm("R", -62, yaw=-10, roll=-48, flex=58), _arm("L", 84, yaw=46, roll=-8, flex=118)).merged(_lunge(88, 98, -52, 6)), 1080, pitch=360 - 22, lift=0.0))
    # ---- 59: the right driven into the belly, the left arm torn back
    fin = _at(P(_w(turn=54, lean=30, crouch=0.85, fwd=0.36, shift=-0.9), _arm("R", 80, yaw=10, roll=-6, flex=8, sh=(14, 20)), _arm("L", -56, yaw=-6, roll=-40, flex=30)).merged(_lunge(82, 92, -48, 6)), 1080, pitch=360 - 14, lift=0.0)
    key(FIN, fin, "snap")
    key(61.4, _at(P(_w(turn=60, lean=22, crouch=0.8, fwd=0.28, shift=-0.7), _arm("R", 58, yaw=20, roll=-10, flex=52, sh=(8, 10)), _arm("L", -40, yaw=-4, roll=-62, flex=26)).merged(_horse(58, 26, 84)), 1080 + 16, pitch=360 - 10, lift=0.0))
    # ---- 64-70: the pose he is left in: side on, sunk in the horse stance, the left arm straight out behind, the
    # right forearm up in front, his eyes on the target sliding away
    stay = P(_w(crouch=0.85), _arm("R", 62, yaw=36, roll=-34, flex=118)).merged(_horse(54, 40, 84)).merged(Pose(
        Root=J(yaw=1080 + 66, pitch=360 - 3, roll=3, lift=0.0), Torso=J(yaw=4), Chest=J(yaw=6), Head=J(yaw=-68, pitch=2),
        Shoulder_L=J(roll=6), Arm_L=J(roll=94, pitch=-6), Hand_L=J(flex=6)))
    key(64, stay)
    key(70, stay.merged(Pose(Arm_L=J(roll=88, pitch=-8), Chest=J(yaw=4), Hand_R=J(flex=114))))
    end = STANCE()
    key(LEN, _at(end, 1080, pitch=360 + end["Root"].get("pitch", 0.0), lift=0.0), "slow")
    return k


def sr_s1():
    """78 ticks: the combo (SrBarrageSystem)."""
    return Clip("sr_s1", s(LEN), _combo_keys(), delays=COMBO_DELAYS)


def sr_s1_miss():
    """24 ticks: nothing in reach - the first two blows into the air and back on guard."""
    keys = [k for k in _combo_keys() if k[0] <= s(11.5)] + [(s(MISS_LEN), STANCE(), "slow")]
    return Clip("sr_s1_miss", s(MISS_LEN), keys, delays=COMBO_DELAYS)


def reel(back, turn=0.0, side=0.0, head=0.0, look=0.0, knees=0.25, arms=(10, 24, 20), arms_l=None, step=0.0, lift=0.0):
    """The body of whoever he beats: back + = bent backwards (- = doubled up forwards); head + = thrown back; arms = pitch, out, elbow;
    lift = off the ground"""
    # the block bodies are wider than the video's: bent less, and the hips pushed back as they fold, so the two
    # never run through each other
    back *= 0.66 if back > 0 else 0.7
    head *= 0.72
    away = 0.45 * back / 60 if back < 0 else 0.0
    al = arms_l or arms
    return G(Root=J(lift=lift, pitch=back * 0.34, yaw=turn * 0.4, roll=side * 0.3, pos=(0, away, -0.04 - 0.25 * knees)),
             Torso=J(pitch=back * 0.36, yaw=turn * 0.3, roll=side * 0.4), Chest=J(pitch=back * 0.30, yaw=turn * 0.3, roll=side * 0.3),
             Head=J(pitch=head, yaw=look), Arm_R=J(pitch=arms[0], roll=-arms[1]), Hand_R=J(flex=arms[2]), Arm_L=J(pitch=al[0], roll=al[1]), Hand_L=J(flex=al[2]),
             Thigh_R=J(pitch=-back * 0.30 + 30 * knees - step, roll=-9), Leg_R=J(flex=12 + 62 * knees),
             Thigh_L=J(pitch=-back * 0.30 + 30 * knees + step, roll=9), Leg_L=J(flex=12 + 62 * knees))


def sr_s1_victim():
    """The target of the whole combo: doubled up, thrown back, rocked by the flurry, bent over again... and at the end
    skidding back on its feet."""
    body = reel
    guard = body(0, knees=0.35, arms=(52, 14, 100), step=14)
    keys = [(0.0, guard, None), (s(3.6), guard, None)]

    def key(t, p, shape=None):
        keys.append((s(t), p, shape))

    key(H1, body(-58, turn=-14, head=-16, knees=0.45, arms=(44, 16, 60), step=10), "snap")              # doubled up on the fist
    key(7.6, body(34, head=44, knees=0.2, arms=(-4, 66, 34), step=10))                                  # up and open, the head back
    key(H2, body(-22, turn=46, side=22, head=-8, look=48, knees=0.4, arms=(20, 30, 40), step=12), "snap")  # the head knocked round
    key(11, body(-6, turn=34, side=14, head=10, look=54, knees=0.3, arms=(10, 34, 34), step=12))
    key(13.8, body(38, head=46, knees=0.25, arms=(-6, 74, 30), step=14))                                # arms flung wide
    for i, t in enumerate(range(RUSH0, RUSH1 + 1)):                                                      # the flurry
        sd = 1 if i % 2 == 0 else -1
        key(t, body(-18 if i % 3 == 2 else 20 + 3 * i, turn=26 * sd, side=16 * sd, head=22 - 8 * (i % 3), look=24 * sd, knees=0.3 + 0.05 * (i % 2),
                    arms=(10 + 14 * (i % 3), 40 + 8 * sd, 40), arms_l=(24 - 8 * (i % 3), 40 - 8 * sd, 46), step=14), "snap")
    key(RAM, body(-30, head=-12, knees=0.45, arms=(56, 26, 30), step=16), "snap")
    key(23.4, body(46, head=40, knees=0.35, arms=(30, 40, 30), step=18))                                 # lifted back off the ram
    key(26.6, body(54, head=48, knees=0.4, arms=(16, 34, 40), step=18))
    key(RISE, body(-76, head=-10, knees=0.7, arms=(64, 18, 34), step=12), "snap")                        # folded over the rising arm
    key(30, body(-56, head=10, knees=0.6, arms=(50, 24, 40), step=12))
    key(31.6, body(44, head=50, knees=0.35, arms=(4, 44, 60), step=14))
    key(34, body(40, head=46, knees=0.35, arms=(10, 40, 70), step=14))
    key(KICK1, body(-36, turn=24, side=16, head=-10, look=30, knees=0.5, arms=(40, 26, 40), step=12), "snap")
    key(37.2, body(40, turn=8, head=48, look=10, knees=0.35, arms=(2, 46, 60), step=14))
    key(KICK2, body(-10, turn=44, side=34, head=6, look=50, knees=0.45, arms=(16, 46, 30), step=10), "snap")
    key(42, body(38, turn=14, side=8, head=46, look=16, knees=0.35, arms=(4, 44, 56), step=14))
    key(KICK3, body(30, turn=6, head=62, look=8, knees=0.15, arms=(-14, 50, 24), step=12), "snap")       # the chin kicked up
    key(47.4, body(44, head=52, knees=0.3, arms=(0, 48, 44), step=14))
    key(FLIP, body(20, head=40, knees=0.1, arms=(30, 60, 20), step=10), "snap")
    key(51, body(-62, head=6, knees=0.85, arms=(70, 34, 26), step=16))                                   # crumpled, down on its knees almost
    key(53, body(-54, head=16, knees=0.8, arms=(60, 34, 30), step=16))
    key(55.4, body(48, head=44, knees=0.35, arms=(50, 22, 60), step=16))                                 # reeling back up
    key(58, body(54, head=48, knees=0.35, arms=(44, 24, 66), step=16))
    key(FIN, body(-82, head=-6, knees=0.7, arms=(70, 16, 20), step=12), "snap")                          # doubled up over the last one
    key(61.6, body(-76, head=4, knees=0.65, arms=(78, 18, 14), step=12))
    key(64, body(-56, head=12, knees=0.6, arms=(76, 24, 14), step=20, lift=0.10))                        # 0.67: swept off its feet
    key(66.6, body(-46, head=14, knees=0.7, arms=(66, 34, 18), step=22))                                 # skidding on its heels
    key(70.2, body(36, head=36, knees=0.45, arms=(20, 36, 44), step=22))
    key(73.6, body(10, head=6, knees=0.45, arms=(40, 20, 86), step=16))
    key(LEN, guard)
    return Clip("sr_s1_victim", s(LEN), keys, delays=COMBO_DELAYS)


COMBO = [sr_s1, sr_s1_miss, sr_s1_victim]
