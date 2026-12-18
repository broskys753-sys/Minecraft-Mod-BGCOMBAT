import math
"""Seiran: a bare-handed fighter (original character). His M1s follow the moves of the user's reference video
(timed from it: video seconds x 20 = ticks): 1 a coiled straight right punch (a blue burst and rings of force),
2 the same straight punch with the left arm, 3 a spring up into a forward flip ending in a heel driven down,
4 a spinning hook, a flurry of alternating punches and a last straight right (the finisher).
The hits and the effects use the same tick numbers (combat/SeiranM1.java, client/fx/SeiranFx.java)."""
from author import Pose, J, Clip
from anims_m1 import RELAXED, G
from anims_kryos import _st, _arm, _w, P, REAL_DELAYS, _both_arms


def s(t):
    return t / 20.0


SR_DONE, SR_SHEATHE = 18, 12


def STANCE():
    """Fists up, the left side leading, knees bent, weight between the feet."""
    return P(_w(turn=-12, lean=4, crouch=0.38), _arm("R", 52, yaw=18, roll=-18, flex=112), _arm("L", 70, yaw=14, roll=-10, flex=92))


def sr_transform():
    """18 ticks: fists drawn to the hips, the head lowered, then the chest thrown open (a burst of blue at 9), into
    the stance."""
    gather = P(_w(lean=10, crouch=0.3), _arm("R", -8, yaw=0, roll=-14, flex=100), _arm("L", -8, yaw=0, roll=-14, flex=100)).merged(Pose(Head=J(pitch=22)))
    open_ = P(_w(lean=-12, crouch=0.45), _arm("R", -6, yaw=-10, roll=-42, flex=14), _arm("L", -6, yaw=-10, roll=-42, flex=14)).merged(Pose(Head=J(pitch=-12)))
    keys = [(0.0, RELAXED(), None), (s(5), gather, "slow"), (s(7.5), gather, None), (s(9), open_, "snap"), (s(12), open_, None),
            (s(15), STANCE(), "slow"), (s(18), STANCE(), None)]
    return Clip("sr_transform", s(18), keys, delays=REAL_DELAYS)


def sr_sheathe():
    keys = [(0.0, STANCE(), None), (s(12), RELAXED(), "slow")]
    return Clip("sr_sheathe", s(12), keys, delays=REAL_DELAYS)


# ---- 1 (video 0.36-0.90): coil to the right, the right fist at the ribs; the hips snap round and the right fist
# drives straight out at chest height with a lunge (hit 3.5); held; he sinks, the right hand up by the head.
def _m1_1_keys():
    coil = P(_w(turn=-36, lean=4, crouch=0.52, shift=0.7), _arm("R", -18, yaw=0, roll=-28, flex=112), _arm("L", 72, yaw=12, roll=-10, flex=40))
    punch = P(_w(turn=30, lean=14, crouch=0.45, fwd=0.25, shift=-0.8), _arm("R", 90, yaw=8, roll=-4, flex=2, sh=(8, 10)), _arm("L", -10, yaw=0, roll=-26, flex=112))
    held = P(_w(turn=26, lean=14, crouch=0.47, fwd=0.24, shift=-0.8), _arm("R", 86, yaw=10, roll=-6, flex=8, sh=(6, 8)), _arm("L", -6, yaw=0, roll=-26, flex=110))
    sink = P(_w(turn=6, lean=18, crouch=0.62, fwd=0.12), _arm("R", 132, yaw=-10, roll=-30, flex=120), _arm("L", 40, yaw=10, roll=-14, flex=90))
    return [(s(2), coil, "slow"), (s(3.5), punch, "snap"), (s(6), held, None), (s(9), sink, None)]


def sr_m1_1():
    keys = [(0.0, STANCE(), None)] + _m1_1_keys() + [(s(13), STANCE(), "slow")]
    return Clip("sr_m1_1", s(13), keys, delays=REAL_DELAYS)


# ---- 2 (0.50, asked by the user): the same punch with the other arm - the left one, every pose mirrored.
def sr_m1_2():
    keys = [(0.0, STANCE(), None)] + [(t, p.mirrored(), e) for t, p, e in _m1_1_keys()] + [(s(13), STANCE(), "slow")]
    return Clip("sr_m1_2", s(13), keys, delays=REAL_DELAYS)


# ---- 3 (video 1.23-1.80): crouched, a spring up with the knees tucked, a forward flip in the air, the right leg
# straight, whipped over and the heel driven down in front (hit 7-11), landing low, back up.
def _air(pitch, lift, thigh_r, flex_r, thigh_l, flex_l, arms_roll=-60, arms_pitch=40):
    p = P(_w(crouch=0.2), _arm("R", arms_pitch, yaw=0, roll=arms_roll, flex=30), _arm("L", arms_pitch, yaw=0, roll=arms_roll, flex=30))
    return p.merged(Pose(Root=J(pitch=pitch, lift=lift, pos=(0, 0.1, 0)), Torso=J(), Chest=J(), Head=J(pitch=-10),
                         Thigh_R=J(pitch=thigh_r, yaw=6, roll=-6), Leg_R=J(flex=flex_r), Thigh_L=J(pitch=thigh_l, yaw=-6, roll=6), Leg_L=J(flex=flex_l)))


def sr_m1_3():
    spring = P(_w(lean=32, crouch=0.95), _arm("R", -30, yaw=0, roll=-30, flex=30), _arm("L", -30, yaw=0, roll=-30, flex=30))
    takeoff = _air(-40, 0.9, 92, 120, 96, 124, arms_roll=-20, arms_pitch=90)
    inverted = _air(-180, 1.6, 8, 0, 104, 120, arms_roll=-70)
    over = _air(-262, 1.35, 118, 0, 100, 118, arms_roll=-80)
    down = _air(-336, 0.4, 84, 0, 104, 112, arms_roll=-60, arms_pitch=30)
    land = P(_w(lean=26, crouch=0.85, fwd=0.1), _arm("R", 30, yaw=0, roll=-36, flex=40), _arm("L", 30, yaw=0, roll=-36, flex=40)).merged(
        Pose(Root=J(pitch=-360 - 12, pos=(0, 0.1, -0.06 - 0.3 * 0.85))))
    end = STANCE().merged(Pose(Root=J(pitch=-360, yaw=-12 * 0.35, pos=(0, 0, -0.06 - 0.3 * 0.38))))
    keys = [(0.0, STANCE(), None), (s(2), spring, "slow"), (s(4), takeoff, None), (s(6), inverted, None), (s(8), over, None),
            (s(10), down, "snap"), (s(12), land, None), (s(16), end, "slow")]
    return Clip("sr_m1_3", s(16), keys, delays=REAL_DELAYS)


# ---- 4, the finisher (video 1.83-3.2): wound to the right, a spinning right hook out at the side (hit 2-5), the
# fists chambered, a flurry of six alternating punches at different heights (6, 7.5, 9, 10.5, 12, 13.5), chambered
# low, the last straight right with a lunge (16), held, a slow recovery.
FLURRY = [(6, "R", 0, 0), (7.5, "L", 14, 8), (9, "R", -12, -10), (10.5, "L", 20, -6), (12, "R", 6, 10), (13.5, "L", -4, 0)]


def _jab(side, h, y):
    other = "L" if side == "R" else "R"
    turn = 18 if side == "R" else -18
    return P(_w(turn=turn, lean=10, crouch=0.45, fwd=0.14), _arm(side, 90 + h, yaw=y, roll=-4, flex=4, sh=(6, 8)), _arm(other, 30, yaw=0, roll=-22, flex=112))


def sr_m1_4():
    wind = P(_w(turn=-46, crouch=0.5, shift=0.7), _arm("R", 80, yaw=70, roll=-4, flex=40), _arm("L", 70, yaw=14, roll=-10, flex=90))
    hook = P(_w(turn=46, lean=6, crouch=0.45, shift=-0.6), _arm("R", 82, yaw=-62, roll=-50, flex=4), _arm("L", 40, yaw=10, roll=-20, flex=100))
    chamber = P(_w(turn=0, lean=4, crouch=0.45), _arm("R", -10, yaw=0, roll=-24, flex=112), _arm("L", 150, yaw=0, roll=-14, flex=80))
    load = P(_w(turn=-40, lean=4, crouch=0.6, shift=0.8), _arm("R", -20, yaw=0, roll=-30, flex=116), _arm("L", 76, yaw=12, roll=-10, flex=30))
    final = P(_w(turn=34, lean=16, crouch=0.5, fwd=0.3, shift=-1.0), _arm("R", 90, yaw=6, roll=-2, flex=0, sh=(8, 10)), _arm("L", -14, yaw=0, roll=-28, flex=114))
    held = P(_w(turn=30, lean=16, crouch=0.52, fwd=0.28, shift=-1.0), _arm("R", 86, yaw=8, roll=-4, flex=6, sh=(6, 8)), _arm("L", -10, yaw=0, roll=-28, flex=112))
    rec = P(_w(turn=10, lean=10, crouch=0.5, fwd=0.12), _arm("R", 60, yaw=10, roll=-16, flex=80), _arm("L", 50, yaw=10, roll=-12, flex=90))
    keys = [(0.0, STANCE(), None), (s(1.5), wind, "slow"), (s(3.2), hook, "snap"), (s(4.6), chamber, None)]
    for t, side, h, y in FLURRY:
        keys.append((s(t), _jab(side, h, y), "snap"))
    keys += [(s(14.6), load, None), (s(16), final, "snap"), (s(19), held, None), (s(23), rec, None), (s(28), STANCE(), "slow")]
    return Clip("sr_m1_4", s(28), keys, delays=REAL_DELAYS)


SEIRAN = [sr_transform, sr_sheathe, sr_m1_1, sr_m1_2, sr_m1_3, sr_m1_4]


# ============================================================================ ability 1 (Z) - the barrage
# (asked by the user, from his screenshots): ticks = combat/SrBarrageSystem.java
#   0-12 a right punch into the gut in slow motion (IMPACT 12): the left leg bent forward, the right one stretched
#        back, the left arm open out to the side; the target is lifted half a block and hangs there, stunned;
#   20 a left punch, 26 a right one (not too fast);
#   30-80 a barrage of fast punches into the chest (one every 2 ticks, alternating: 31, 33, ... 79);
#   82-94 in slow motion the right kick loaded (bent over to his left, the knee drawn up); 96 the knee straightened throws it away to his left;
#   112 the end.
# 0.62: the new combo (right, left, spinning kick in the air, the final right) - ticks = SrBarrageSystem
B_P1, B_P2, B_JUMP, B_SPIN, B_LAND, B_FIN, B_LEN = 10, 20, 26, 32, 38, 48, 64
B_IMPACT, B_KICK = B_P1, B_FIN
FAST_DELAYS = {"Root": 0.0, "Torso": 0.008, "Chest": 0.015, "Head": 0.01, "Shoulder_R": 0.018, "Shoulder_L": 0.018,
               "Arm_R": 0.02, "Arm_L": 0.02, "Hand_R": 0.028, "Hand_L": 0.028}


def _gut_punch():
    """The slow gut punch at full stretch: lunging, the left knee bent forward, the right leg straight back, the right
    fist driven in low, the left arm thrown open out to the side."""
    # 0.55: a right HOOK - the upper arm raised out to the side, the elbow bent square, the fist swung round across
    return P(_w(turn=44, lean=16, crouch=0.55, fwd=0.32, shift=-0.9), _arm("R", 34, yaw=0, roll=-86, flex=96, sh=(10, 14)),
             _arm("L", 40, yaw=-30, roll=-72, flex=22)).merged(Pose(
        Thigh_L=J(pitch=62, yaw=-8, roll=8), Leg_L=J(flex=78), Thigh_R=J(pitch=-34, yaw=8, roll=-6), Leg_R=J(flex=10)))


def _jab(side, h=0.0, y=0.0, k=1.0):
    other = "L" if side == "R" else "R"
    turn = (18 if side == "R" else -18) * k
    return P(_w(turn=turn, lean=12, crouch=0.5, fwd=0.16), _arm(side, 86 + h, yaw=y, roll=-4, flex=4, sh=(6, 8)),
             _arm(other, 34, yaw=0, roll=-22, flex=110))


AIM_UP = 4  # 0.56: the target stands on the ground: the straight arm points at its torso, almost level


def _open(side):
    """An arm drawn back and opened out (not all the way), the elbow almost at shoulder height."""
    return _arm(side, 18, yaw=-34, roll=-62, flex=118)


def _rush_open(side, other, k):
    """Both arms drawn back open; 'side' (the one about to strike) a little on its way already (k)."""
    return P(_w(turn=(10 if side == "R" else -10) * k, lean=10, crouch=0.5, fwd=0.12), _open(side), _open(other))


RUSH_STEP = 2.0  # 0.58: ticks between two fists of the barrage (0.61: slower, 2)
BARRAGE_DELAYS = {"Root": 0.0, "Torso": 0.005, "Chest": 0.008, "Head": 0.008, "Shoulder_R": 0.006, "Shoulder_L": 0.006,
                  "Arm_R": 0.006, "Arm_L": 0.006, "Hand_R": 0.008, "Hand_L": 0.008}  # small lags: the arms reach full stretch


def _rush_hit(side, up=0.0, across=0.0):
    """'side' driven out fully straight at the target's torso, the other arm drawn back open."""
    other = "L" if side == "R" else "R"
    turn = 28 if side == "R" else -28
    return P(_w(turn=turn, lean=12, crouch=0.5, fwd=0.22), _arm(side, 90 + AIM_UP + up, yaw=6 + across, roll=-2, flex=0, sh=(14, 18)), _open(other))


def _guard():
    return P(_w(lean=8, crouch=0.5, fwd=0.1), _arm("R", 50, yaw=14, roll=-18, flex=105), _arm("L", 50, yaw=14, roll=-18, flex=105))


def _barrage_keys():
    """0.62 (the user's new combo): right punch, left punch, a spinning kick in the air, a final right swung out from the
    chest. A step forward with every blow (the server moves him and the target the same distance)."""
    def lunge(side, k=1.0):
        """0.62: a HOOK with 'side' (the user): the elbow up out at shoulder height, the forearm bent square, the fist
        come round from outside in across in front of him, the whole torso turned into it, weight onto the front leg"""
        other = "L" if side == "R" else "R"
        turn = 44 if side == "R" else -44
        return P(_w(turn=turn * k, lean=12, crouch=0.5, fwd=0.26, shift=-0.8 if side == "R" else 0.8),
                 _arm(side, 38, yaw=34, roll=-84, flex=96, sh=(10, 14)), _arm(other, 62, yaw=18, roll=-12, flex=112)).merged(Pose(
            Thigh_L=J(pitch=46, yaw=-6, roll=6), Leg_L=J(flex=54), Thigh_R=J(pitch=-24, yaw=6, roll=-6), Leg_R=J(flex=14)))

    def wind(side):
        """loaded for the hook: the torso turned away, the arm swung out wide to that side and back, elbow up"""
        other = "L" if side == "R" else "R"
        turn = -34 if side == "R" else 34
        return P(_w(turn=turn, lean=4, crouch=0.5, fwd=0.0, shift=0.7 if side == "R" else -0.7),
                 _arm(side, -6, yaw=-46, roll=-82, flex=92), _arm(other, 70, yaw=16, roll=-10, flex=100))

    guard = STANCE()
    keys = [(0.0, guard, None),
            (s(6), wind("R"), "slow"), (s(B_P1), lunge("R"), "snap"), (s(B_P1 + 2), lunge("R"), None),
            (s(B_P1 + 4.5), guard, None),
            (s(B_P2 - 4), wind("L"), "slow"), (s(B_P2), lunge("L"), "snap"), (s(B_P2 + 2), lunge("L"), None)]
    # the spinning kick in the air: a crouch, the jump, a full turn and a quarter (to the left) with the right leg
    # stretched out to his right, so it comes round into the target's head at B_SPIN, another three quarters, down
    tuck = P(_w(turn=0, lean=4, crouch=0.75, shift=0.0), _both_arms(40, yaw=40, roll=-10, flex=120))
    keys += [(s(B_JUMP - 2), tuck, "slow")]
    spin_keys = []
    t0, t1 = B_JUMP, B_SPIN
    for i in range(6):                       # 0 -> 450 degrees by the hit
        t = t0 + (t1 - t0) * i / 5
        spin_keys.append((t, 90.0 * i))
    for i in range(1, 3):                    # 450 -> 630, 720 at the landing key
        spin_keys.append((B_SPIN + (B_LAND - B_SPIN) * i / 3, 450 + 90.0 * i))
    for t, yaw in spin_keys:
        u = (t - B_JUMP) / (B_LAND - B_JUMP)
        lift = 1.15 * math.sin(math.pi * min(1, max(0, u)))
        out = 1.0 if B_SPIN - 3 <= t <= B_SPIN + 1.5 else 0.35
        pose = P(_w(turn=0, lean=-6, crouch=0.2), _both_arms(30, yaw=50, roll=-8, flex=125)).merged(Pose(
            Root=J(yaw=yaw, pitch=-4, lift=lift),
            Thigh_R=J(pitch=10 + 40 * (1 - out), roll=-85 * out - 10, yaw=0), Leg_R=J(flex=90 * (1 - out)),
            Thigh_L=J(pitch=60, roll=6), Leg_L=J(flex=110)))
        keys.append((s(t), pose, None))
    land = P(_w(turn=0, lean=10, crouch=0.8, shift=0.0), _arm("R", 50, yaw=20, roll=-20, flex=110), _arm("L", 60, yaw=20, roll=-10, flex=100)).merged(
        Pose(Root=J(yaw=720, lift=0.0)))
    keys += [(s(B_LAND), land, None), (s(B_LAND + 2), land.merged(Pose(Root=J(yaw=720, lift=0.0))), None)]
    # the finish: the right fist gathered in at the chest (across the body, the hips turned away), then swung out
    # wide to his right - opening outwards - into the target, the whole body turning after it
    gather = P(_w(turn=-34, lean=8, crouch=0.55, shift=0.6), _arm("R", 70, yaw=70, roll=-18, flex=130), _arm("L", 50, yaw=10, roll=-20, flex=100)).merged(
        Pose(Root=J(yaw=720 - 12, lift=0.0)))
    swing = P(_w(turn=40, lean=16, crouch=0.5, fwd=0.3, shift=-0.9), _arm("R", 92, yaw=-60, roll=-24, flex=6, sh=(10, 14)), _arm("L", 30, yaw=10, roll=-30, flex=110)).merged(
        Pose(Root=J(yaw=720 + 14, lift=0.0), Thigh_L=J(pitch=50, yaw=-6, roll=6), Leg_L=J(flex=58), Thigh_R=J(pitch=-28, yaw=6, roll=-6), Leg_R=J(flex=12)))
    keys += [(s(B_FIN - 6), gather, "slow"), (s(B_FIN - 1), gather, None), (s(B_FIN), swing, "snap"), (s(B_FIN + 5), swing, None),
             (s(B_LEN), guard.merged(Pose(Root=J(yaw=720, lift=0.0))), "slow")]
    return keys


def sr_s1():
    """112 ticks: the barrage (SrBarrageSystem)."""
    return Clip("sr_s1", s(B_LEN), _barrage_keys(), delays=BARRAGE_DELAYS)


def sr_s1_miss():
    """24 ticks: nothing in reach - the gut punch into the air and back."""
    keys = [k for k in _barrage_keys() if k[0] <= s(B_P1 + 2)] + [(s(24), STANCE(), "slow")]
    return Clip("sr_s1_miss", s(24), keys, delays=FAST_DELAYS)


SEIRAN += [sr_s1, sr_s1_miss]


def sr_s1_hooked():
    """0.55: the target of the right hook (held to the barrage): the head snapped round to its left, the body bent over
    to its left, the arms flung loose."""
    hit = G(Root=J(roll=-7, pos=(0, 0, -0.03)), Torso=J(roll=-13, yaw=10), Chest=J(roll=-11, yaw=14), Head=J(yaw=58, roll=-22, pitch=6),
            Arm_R=J(pitch=22, roll=-34), Hand_R=J(flex=20), Arm_L=J(pitch=-8, roll=40), Hand_L=J(flex=30),
            Thigh_R=J(pitch=10, roll=-6), Leg_R=J(flex=16), Thigh_L=J(pitch=-4, roll=-8), Leg_L=J(flex=8))
    over = G(Root=J(roll=-10, pos=(0, 0, -0.04)), Torso=J(roll=-17, yaw=14), Chest=J(roll=-14, yaw=16), Head=J(yaw=66, roll=-28, pitch=10),
             Arm_R=J(pitch=28, roll=-40), Hand_R=J(flex=24), Arm_L=J(pitch=-12, roll=48), Hand_L=J(flex=34),
             Thigh_R=J(pitch=12, roll=-6), Leg_R=J(flex=20), Thigh_L=J(pitch=-4, roll=-10), Leg_L=J(flex=10))
    return Clip("sr_s1_hooked", s(10), [(0.0, G(), None), (s(1.5), hit, "snap"), (s(5), over, None), (s(10), over, None)], delays=FAST_DELAYS)


def sr_s1_hooked_r():
    """0.63: the same for the left hook: head and body thrown to its right (the mirror)."""
    c = sr_s1_hooked()
    return Clip("sr_s1_hooked_r", c.length, [(t, p.mirrored(), m) for (t, p, m) in c.keys], delays=FAST_DELAYS)


def sr_s1_held():
    # 0.62: played from the first punch to the final one
    """0.55: the target of the barrage (to the kick, 78 ticks): rocked by the blows - the torso knocked back and to
    either side, the head snapping, the arms and legs flapping loose - a new jolt every tick or two."""
    import random
    rnd = random.Random(55)
    def rocked(back, side, head):
        return G(Root=J(pitch=back * 0.5, roll=side * 0.4, pos=(0, -0.02 * back / 10, -0.03)), Torso=J(pitch=back * 0.6, roll=side * 0.6, yaw=side * 0.4),
                 Chest=J(pitch=back * 0.5, roll=side * 0.5, yaw=side * 0.6), Head=J(pitch=-head, yaw=side * 1.4, roll=side * 0.5),
                 Arm_R=J(pitch=10 + rnd.uniform(-14, 24), roll=-20 + rnd.uniform(-20, 10)), Hand_R=J(flex=20 + rnd.uniform(0, 30)),
                 Arm_L=J(pitch=10 + rnd.uniform(-14, 24), roll=20 + rnd.uniform(-10, 20)), Hand_L=J(flex=20 + rnd.uniform(0, 30)),
                 Thigh_R=J(pitch=14 + rnd.uniform(-8, 14)), Leg_R=J(flex=18 + rnd.uniform(0, 20)),
                 Thigh_L=J(pitch=14 + rnd.uniform(-8, 14)), Leg_L=J(flex=18 + rnd.uniform(0, 20)))
    keys = [(0.0, rocked(8, -14, 10), None)]
    t = 1.0
    while t < 78:
        back = rnd.uniform(6, 22)          # knocked back (the blows come into the chest)
        side = rnd.choice([-1, 1]) * rnd.uniform(6, 20)
        keys.append((s(t), rocked(back, side, back * 0.8 + rnd.uniform(0, 12)), "snap"))
        keys.append((s(t + 0.6), rocked(back * 0.4, side * 0.4, back * 0.3), None))
        t += rnd.choice([1.0, 1.0, 1.5, 2.0])
    return Clip("sr_s1_held", s(78), keys, delays=FAST_DELAYS)


SEIRAN += [sr_s1_hooked, sr_s1_hooked_r, sr_s1_held]


def sr_dash_punch():
    """0.57: the forward dash run into a target: still leaning from the run, the right fist drawn back, then a long
    straight right driven into it (the blast at 5), held a moment, back on guard by 16."""
    draw = P(_w(turn=-30, lean=18, crouch=0.5, fwd=0.2, shift=0.6), _arm("R", -24, yaw=0, roll=-30, flex=116), _arm("L", 70, yaw=14, roll=-10, flex=60))
    hit = P(_w(turn=36, lean=18, crouch=0.55, fwd=0.34, shift=-0.9), _arm("R", 90, yaw=8, roll=-2, flex=0, sh=(10, 10)), _arm("L", -10, yaw=0, roll=-30, flex=112)).merged(
        Pose(Thigh_L=J(pitch=56, yaw=-8, roll=8), Leg_L=J(flex=70), Thigh_R=J(pitch=-30, yaw=8, roll=-6), Leg_R=J(flex=10)))
    keys = [(0.0, draw, None), (s(2.5), draw, None), (s(4), hit, "snap"), (s(8), hit, None), (s(16), STANCE(), "slow")]
    return Clip("sr_dash_punch", s(16), keys, delays=FAST_DELAYS)


SEIRAN += [sr_dash_punch]


# ================================================================== ability 2 (X): the 0.59 barrage, as the user asked
# (the gut hook in slow motion, the barrage with the wall of energy arms, the right kick throwing it to his left)
R_IMPACT, R_RUSH0, R_RUSH1, R_LOAD0, R_KICK, R_LEN = 12, 18, 80, 82, 96, 112
R_STEP = 1.5


def _rush2_keys():
    coil = P(_w(turn=-40, lean=4, crouch=0.55, shift=0.8), _arm("R", -24, yaw=0, roll=-80, flex=92), _arm("L", 72, yaw=12, roll=-10, flex=40))
    keys = [(0.0, STANCE(), None), (s(3), coil, "slow"), (s(6), coil.merged(Pose(Root=J(yaw=-36 * 0.35 - 2, pitch=-2, pos=(0, 0.02, -0.06 - 0.3 * 0.58)))), None),
            (s(R_IMPACT), _gut_punch(), None), (s(15.5), _gut_punch(), None)]
    # 0.55: straight from the hook into the barrage
    keys += [(s(17.2), _rush_open("R", "L", 0.0), None)]
    # the barrage (0.54): the arm that comes back opens out, the elbow almost at shoulder height and drawn back; the
    # one that strikes goes out fully straight, pointing at the target's torso (it hangs up there, so a bit upwards
    # and in towards the middle), each blow aimed at a different spot
    import random
    rnd = random.Random(54)
    # 0.58: a little slower - a fist every 1.5 ticks - and each arm seen going all the way out: drawn back, driven
    # out straight (the shoulder pushed in after it), held stretched a moment, then pulled back
    t, i = R_RUSH0 + 1.0, 0
    while t < R_RUSH1:
        side = "R" if i % 2 == 0 else "L"
        other = "L" if side == "R" else "R"
        up, across = rnd.uniform(-12, 12), rnd.uniform(-6, 14)
        keys.append((s(t - 0.75), _rush_open(side, other, 0.5), None))
        keys.append((s(t), _rush_hit(side, up, across), "snap"))
        keys.append((s(t + 0.4), _rush_hit(side, up, across), None))
        t += R_STEP
        i += 1
    keys.append((s(R_RUSH1 + 1), _rush_open("R", "L", 0.0), None))
    # the RIGHT kick (0.52, as the user asked), its load in slow motion: the body bent over to his left, the right
    # leg raised with the knee bent; then the knee straightened - the kick - sweeping it away to his left
    def lean_left(p, tilt):
        """Bent over to his left (Root tilt: -90 = lying on the left side)."""
        return p.merged(Pose(Root={"tilt": -tilt}))

    load = P(_w(turn=20, lean=-4, crouch=0.3, shift=-1.0), _arm("R", 30, yaw=-10, roll=-50, flex=60), _arm("L", 60, yaw=20, roll=-30, flex=100)).merged(Pose(
        Thigh_R=J(pitch=100, yaw=-10, roll=-38), Leg_R=J(flex=124), Thigh_L=J(pitch=12, yaw=-10, roll=8), Leg_L=J(flex=30)))
    kick = P(_w(turn=-10, lean=-6, crouch=0.3, shift=-1.0), _arm("R", 20, yaw=-10, roll=-60, flex=40), _arm("L", 50, yaw=20, roll=-40, flex=90)).merged(Pose(
        Thigh_R=J(pitch=98, yaw=-4, roll=-30), Leg_R=J(flex=2), Thigh_L=J(pitch=10, yaw=-10, roll=8), Leg_L=J(flex=26)))
    follow = P(_w(turn=-30, lean=-2, crouch=0.35, shift=-0.6), _arm("R", 30, yaw=-10, roll=-50, flex=60), _arm("L", 50, yaw=20, roll=-30, flex=90)).merged(Pose(
        Thigh_R=J(pitch=82, yaw=26, roll=-12), Leg_R=J(flex=24)))
    keys += [(s(R_LOAD0 + 3), lean_left(load.merged(Pose(Thigh_R=J(pitch=70, yaw=10, roll=-20), Leg_R=J(flex=100))), 18), None),
             (s(R_KICK - 2), lean_left(load, 38), "slow"),
             (s(R_KICK), lean_left(kick, 44), "snap"), (s(R_KICK + 3), lean_left(kick, 40), None), (s(R_KICK + 7), lean_left(follow, 16), None),
             (s(R_LEN), STANCE(), "slow")]
    return keys


def sr_s2():
    """112 ticks: the barrage (SrBarrageSystem)."""
    return Clip("sr_s2", s(R_LEN), _rush2_keys(), delays=BARRAGE_DELAYS)


def sr_s2_miss():
    """24 ticks: nothing in reach - the gut punch into the air and back."""
    keys = [k for k in _rush2_keys() if k[0] <= s(15.5)] + [(s(24), STANCE(), "slow")]
    return Clip("sr_s2_miss", s(24), keys, delays=FAST_DELAYS)



SEIRAN += [sr_s2, sr_s2_miss]


def sr_s1_hooked_l():
    """0.63: the target of the LEFT hook: sr_s1_hooked mirrored (head and body thrown to its right)."""
    c = sr_s1_hooked()
    return Clip("sr_s1_hooked_l", c.length, [(t, p.mirrored(), sh) for (t, p, sh) in c.keys], delays=c.delays)


SEIRAN += [sr_s1_hooked_l]
