"""All BGCombat player animations, authored for the Epic Fight biped armature.

Timings follow the combat config defaults (20 ticks/s): the IMPACT pose of every attack is reached on the
first active tick (M1 startup 3/3/4/5 ticks = 0.15/0.15/0.20/0.25 s). Overlapping action: hips lead,
then waist, chest, shoulder, upper arm, forearm and fist (DELAYS below), so the impact key of the hips is
placed a little before the active tick and the fist lands on it.
"""
from author import Pose, J, Clip
from anims_base import GUARD, GUARD_UPPER, GUARD_LOWER

# lag (seconds) of each joint behind the key timing: the body "unwinds" from the ground up
DELAYS = {
    "Root": 0.0, "Thigh_R": 0.0, "Thigh_L": 0.0, "Leg_R": 0.005, "Leg_L": 0.005,
    "Torso": 0.008, "Chest": 0.016, "Head": 0.03,
    "Shoulder_R": 0.02, "Shoulder_L": 0.02, "Arm_R": 0.026, "Arm_L": 0.026,
    "Hand_R": 0.032, "Hand_L": 0.032, "Tool_R": 0.04, "Tool_L": 0.04,
}
SOFT_DELAYS = {k: v * 0.6 for k, v in DELAYS.items()}


def G(**over):
    """Guard with some joints overridden."""
    return GUARD().merged(Pose(**over))


# =========================================================================== M1 combo
def m1_1():
    # Right lead jab: short dip and shoulder cock, hips and chest snap the arm out, quick retract.
    keys = [
        (0.00, G(), None),
        (0.06, G(Root=J(yaw=16, pos=(0, -0.01, -0.06)), Chest=J(pitch=-2, yaw=-10), Torso=J(pitch=-3, yaw=-8),
                 Arm_R=J(pitch=66, yaw=-24, roll=-14), Hand_R=J(flex=124), Shoulder_R=J(pitch=2, yaw=-4)), "slow"),
        (0.125, G(Root=J(yaw=27, pos=(0, 0.035, -0.065)), Torso=J(pitch=-5, yaw=4), Chest=J(pitch=-6, yaw=14),
                  Head=J(pitch=4, yaw=-8), Shoulder_R=J(pitch=8, yaw=10), Shoulder_L=J(pitch=2, yaw=-4),
                  Arm_R=J(pitch=94, yaw=-3, roll=-3), Hand_R=J(flex=6), Tool_R=J(pitch=2),
                  Arm_L=J(pitch=64, yaw=22, roll=16), Hand_L=J(flex=136),
                  Thigh_R=J(pitch=22, yaw=-8, roll=-3), Leg_R=J(flex=26), Thigh_L=J(pitch=-12, yaw=-26, roll=4), Leg_L=J(flex=22)), "slow"),
        (0.20, G(Root=J(yaw=26, pos=(0, 0.03, -0.06)), Torso=J(pitch=-5, yaw=3), Chest=J(pitch=-6, yaw=12),
                 Head=J(pitch=4, yaw=-6), Shoulder_R=J(pitch=7, yaw=9),
                 Arm_R=J(pitch=91, yaw=-5, roll=-4), Hand_R=J(flex=14), Tool_R=J(pitch=0),
                 Arm_L=J(pitch=63, yaw=21, roll=17), Hand_L=J(flex=135),
                 Thigh_R=J(pitch=21, yaw=-8, roll=-3), Leg_R=J(flex=25), Thigh_L=J(pitch=-11, yaw=-26, roll=4), Leg_L=J(flex=22)), None),
        (0.45, G(), None),
    ]
    return Clip("m1_1", 0.45, keys, delays=DELAYS)


def m1_2():
    # Left cross: rear hand, the hips turn the other way, back heel pivots, weight onto the front leg.
    keys = [
        (0.00, G(), None),
        (0.05, G(Root=J(yaw=24, pos=(0, 0.0, -0.06)), Torso=J(pitch=-4, yaw=-4), Chest=J(pitch=-3, yaw=2),
                 Arm_L=J(pitch=54, yaw=20, roll=22), Hand_L=J(flex=136)), "slow"),
        (0.125, G(Root=J(yaw=-6, pos=(0, 0.05, -0.08)), Torso=J(pitch=-7, yaw=-10, roll=2), Chest=J(pitch=-8, yaw=-20, roll=2),
                  Head=J(pitch=5, yaw=30), Shoulder_L=J(pitch=9, yaw=-11), Shoulder_R=J(pitch=2, yaw=4),
                  Arm_L=J(pitch=95, yaw=4, roll=3), Hand_L=J(flex=6), Tool_L=J(pitch=2),
                  Arm_R=J(pitch=74, yaw=-26, roll=-10), Hand_R=J(flex=136),
                  Thigh_R=J(pitch=26, yaw=-2, roll=-2), Leg_R=J(flex=30), Thigh_L=J(pitch=-16, yaw=-8, roll=6), Leg_L=J(flex=16)), "slow"),
        (0.20, G(Root=J(yaw=-4, pos=(0, 0.045, -0.075)), Torso=J(pitch=-7, yaw=-9, roll=2), Chest=J(pitch=-8, yaw=-18, roll=2),
                 Head=J(pitch=5, yaw=27), Shoulder_L=J(pitch=8, yaw=-10),
                 Arm_L=J(pitch=92, yaw=6, roll=4), Hand_L=J(flex=14),
                 Arm_R=J(pitch=74, yaw=-26, roll=-10), Hand_R=J(flex=136),
                 Thigh_R=J(pitch=25, yaw=-2, roll=-2), Leg_R=J(flex=29), Thigh_L=J(pitch=-15, yaw=-8, roll=6), Leg_L=J(flex=17)), None),
        (0.45, G(), None),
    ]
    return Clip("m1_2", 0.45, keys, delays=DELAYS)


def m1_3():
    # Heavier right hook: bigger load on the back leg, wide elbow, full hip rotation, longer recovery.
    keys = [
        (0.00, G(), None),
        (0.09, G(Root=J(yaw=8, pos=(0, -0.015, -0.09)), Torso=J(pitch=-3, yaw=-14, roll=-3), Chest=J(pitch=-2, yaw=-18, roll=-2),
                 Head=J(pitch=6, yaw=24), Shoulder_R=J(pitch=2, yaw=-8),
                 Arm_R=J(pitch=58, yaw=-40, roll=-34), Hand_R=J(flex=96), Arm_L=J(pitch=64, yaw=20, roll=16),
                 Thigh_R=J(pitch=12, yaw=-4, roll=-4), Leg_R=J(flex=28), Thigh_L=J(pitch=-4, yaw=-22, roll=2), Leg_L=J(flex=34)), "slow"),
        (0.175, G(Root=J(yaw=34, pos=(0, 0.045, -0.085)), Torso=J(pitch=-6, yaw=12, roll=3), Chest=J(pitch=-7, yaw=24, roll=4),
                  Head=J(pitch=5, yaw=-22, roll=-3), Shoulder_R=J(pitch=10, yaw=14),
                  Arm_R=J(pitch=90, yaw=26, roll=-62), Hand_R=J(flex=92), Tool_R=J(pitch=4, yaw=-10),
                  Arm_L=J(pitch=66, yaw=24, roll=14), Hand_L=J(flex=138),
                  Thigh_R=J(pitch=28, yaw=-10, roll=-4), Leg_R=J(flex=30), Thigh_L=J(pitch=-14, yaw=-30, roll=6), Leg_L=J(flex=20)), "slow"),
        (0.27, G(Root=J(yaw=36, pos=(0, 0.04, -0.08)), Torso=J(pitch=-6, yaw=14, roll=3), Chest=J(pitch=-7, yaw=27, roll=4),
                 Head=J(pitch=5, yaw=-25, roll=-3), Shoulder_R=J(pitch=9, yaw=14),
                 Arm_R=J(pitch=86, yaw=34, roll=-58), Hand_R=J(flex=96),
                 Arm_L=J(pitch=66, yaw=24, roll=14), Hand_L=J(flex=138),
                 Thigh_R=J(pitch=27, yaw=-10, roll=-4), Leg_R=J(flex=29), Thigh_L=J(pitch=-14, yaw=-30, roll=6), Leg_L=J(flex=20)), None),
        (0.60, G(), None),
    ]
    return Clip("m1_3", 0.60, keys, delays=DELAYS)


def m1_4():
    # Finisher: rear-hand power straight with a lunging step. Deep load, explosive hip/chest rotation,
    # full arm extension, body weight travels forward, then a heavy settle back into guard.
    keys = [
        (0.00, G(), None),
        (0.12, G(Root=J(yaw=40, pitch=4, pos=(0, -0.03, -0.12)), Torso=J(pitch=-2, yaw=-6), Chest=J(pitch=0, yaw=-10),
                 Head=J(pitch=8, yaw=-20), Shoulder_L=J(pitch=-2, yaw=6),
                 Arm_L=J(pitch=42, yaw=14, roll=30), Hand_L=J(flex=140), Arm_R=J(pitch=70, yaw=-28, roll=-12), Hand_R=J(flex=120),
                 Thigh_R=J(pitch=24, yaw=-10, roll=-2), Leg_R=J(flex=40), Thigh_L=J(pitch=-2, yaw=-30, roll=2), Leg_L=J(flex=44)), "slow"),
        (0.225, G(Root=J(yaw=-16, pitch=-6, pos=(0, 0.16, -0.10)), Torso=J(pitch=-10, yaw=-12, roll=3), Chest=J(pitch=-12, yaw=-24, roll=3),
                  Head=J(pitch=10, yaw=48), Shoulder_L=J(pitch=12, yaw=-16), Shoulder_R=J(pitch=-2, yaw=6),
                  Arm_L=J(pitch=98, yaw=6, roll=2), Hand_L=J(flex=2), Tool_L=J(pitch=4),
                  Arm_R=J(pitch=40, yaw=-30, roll=-26), Hand_R=J(flex=128),
                  Thigh_R=J(pitch=40, yaw=-2, roll=-2), Leg_R=J(flex=42), Thigh_L=J(pitch=-30, yaw=-6, roll=8), Leg_L=J(flex=10)), "slow"),
        (0.36, G(Root=J(yaw=-14, pitch=-5, pos=(0, 0.15, -0.11)), Torso=J(pitch=-10, yaw=-11, roll=3), Chest=J(pitch=-11, yaw=-22, roll=3),
                 Head=J(pitch=10, yaw=45), Shoulder_L=J(pitch=11, yaw=-15),
                 Arm_L=J(pitch=95, yaw=8, roll=3), Hand_L=J(flex=10),
                 Arm_R=J(pitch=42, yaw=-30, roll=-26), Hand_R=J(flex=128),
                 Thigh_R=J(pitch=40, yaw=-2, roll=-2), Leg_R=J(flex=46), Thigh_L=J(pitch=-28, yaw=-6, roll=8), Leg_L=J(flex=14)), None),
        (0.56, G(Root=J(yaw=6, pos=(0, 0.08, -0.09)), Arm_L=J(pitch=66, yaw=18, roll=18), Hand_L=J(flex=120),
                 Thigh_R=J(pitch=28, yaw=-6), Leg_R=J(flex=34), Thigh_L=J(pitch=-14, yaw=-18, roll=4), Leg_L=J(flex=26)), None),
        (0.80, G(), None),
    ]
    return Clip("m1_4", 0.80, keys, delays=DELAYS)


def m1_4_uppercut():
    # Finisher with jump held: deep crouch, then the right fist rises from the hip in an arc while the legs
    # drive the body up onto the toes.
    keys = [
        (0.00, G(), None),
        (0.13, G(Root=J(yaw=8, pitch=8, pos=(0, -0.02, -0.20)), Torso=J(pitch=-10, yaw=-14, roll=-6), Chest=J(pitch=-8, yaw=-14),
                 Head=J(pitch=-4, yaw=18), Shoulder_R=J(pitch=-6, yaw=-6),
                 Arm_R=J(pitch=10, yaw=-10, roll=-18), Hand_R=J(flex=100), Arm_L=J(pitch=66, yaw=22, roll=16),
                 Thigh_R=J(pitch=46, yaw=-6, roll=-4), Leg_R=J(flex=78), Thigh_L=J(pitch=22, yaw=-22, roll=4), Leg_L=J(flex=80)), "slow"),
        (0.225, G(Root=J(yaw=26, pitch=-10, pos=(0, 0.05, 0.03)), Torso=J(pitch=8, yaw=10, roll=4), Chest=J(pitch=10, yaw=16, roll=3),
                  Head=J(pitch=-14, yaw=-14), Shoulder_R=J(pitch=14, yaw=8),
                  Arm_R=J(pitch=150, yaw=8, roll=-6), Hand_R=J(flex=60), Tool_R=J(pitch=-8),
                  Arm_L=J(pitch=58, yaw=22, roll=24), Hand_L=J(flex=134),
                  Thigh_R=J(pitch=8, yaw=-6), Leg_R=J(flex=6), Thigh_L=J(pitch=-14, yaw=-22, roll=4), Leg_L=J(flex=8)), "slow"),
        (0.36, G(Root=J(yaw=26, pitch=-9, pos=(0, 0.05, 0.02)), Torso=J(pitch=7, yaw=10, roll=4), Chest=J(pitch=9, yaw=15, roll=3),
                 Head=J(pitch=-12, yaw=-13), Shoulder_R=J(pitch=13, yaw=8),
                 Arm_R=J(pitch=158, yaw=6, roll=-6), Hand_R=J(flex=48),
                 Arm_L=J(pitch=56, yaw=22, roll=26), Hand_L=J(flex=134),
                 Thigh_R=J(pitch=9, yaw=-6), Leg_R=J(flex=8), Thigh_L=J(pitch=-12, yaw=-22, roll=4), Leg_L=J(flex=10)), None),
        (0.80, G(), None),
    ]
    return Clip("m1_4_uppercut", 0.80, keys, delays=DELAYS)


# =========================================================================== aerial
def AIR(**over):
    base = GUARD_UPPER().merged(Pose(
        Root=J(yaw=10, pitch=4),
        Thigh_R=J(pitch=46, yaw=-6, roll=-6), Leg_R=J(flex=70),
        Thigh_L=J(pitch=22, yaw=-10, roll=6), Leg_L=J(flex=86)))
    return base.merged(Pose(**over))


def air_m1_1():
    keys = [
        (0.00, AIR(), None),
        (0.05, AIR(Chest=J(pitch=-2, yaw=-14), Arm_R=J(pitch=60, yaw=-34, roll=-24), Hand_R=J(flex=110)), "slow"),
        (0.125, AIR(Root=J(yaw=24, pitch=8), Torso=J(pitch=-6, yaw=8), Chest=J(pitch=-8, yaw=18), Head=J(yaw=-16),
                    Shoulder_R=J(pitch=8, yaw=10), Arm_R=J(pitch=92, yaw=14, roll=-30), Hand_R=J(flex=40),
                    Thigh_R=J(pitch=30, roll=-4), Leg_R=J(flex=60), Thigh_L=J(pitch=48, roll=6), Leg_L=J(flex=96)), "slow"),
        (0.20, AIR(Root=J(yaw=23, pitch=8), Torso=J(pitch=-6, yaw=8), Chest=J(pitch=-8, yaw=17), Head=J(yaw=-15),
                   Shoulder_R=J(pitch=7, yaw=9), Arm_R=J(pitch=89, yaw=18, roll=-30), Hand_R=J(flex=48),
                   Thigh_R=J(pitch=30, roll=-4), Leg_R=J(flex=60), Thigh_L=J(pitch=48, roll=6), Leg_L=J(flex=96)), None),
        (0.45, AIR(), None),
    ]
    return Clip("air_m1_1", 0.45, keys, delays=DELAYS, grounded=False)


def air_m1_2():
    keys = [
        (0.00, AIR(), None),
        (0.05, AIR(Chest=J(pitch=-2, yaw=10), Arm_L=J(pitch=54, yaw=30, roll=28), Hand_L=J(flex=118)), "slow"),
        (0.125, AIR(Root=J(yaw=-8, pitch=8), Torso=J(pitch=-6, yaw=-10, roll=3), Chest=J(pitch=-8, yaw=-20, roll=3), Head=J(yaw=26),
                    Shoulder_L=J(pitch=8, yaw=-10), Arm_L=J(pitch=92, yaw=-14, roll=30), Hand_L=J(flex=40),
                    Thigh_R=J(pitch=56, roll=-6), Leg_R=J(flex=96), Thigh_L=J(pitch=26, roll=6), Leg_L=J(flex=58)), "slow"),
        (0.20, AIR(Root=J(yaw=-7, pitch=8), Torso=J(pitch=-6, yaw=-9, roll=3), Chest=J(pitch=-8, yaw=-19, roll=3), Head=J(yaw=25),
                   Shoulder_L=J(pitch=7, yaw=-9), Arm_L=J(pitch=89, yaw=-18, roll=30), Hand_L=J(flex=48),
                   Thigh_R=J(pitch=56, roll=-6), Leg_R=J(flex=96), Thigh_L=J(pitch=26, roll=6), Leg_L=J(flex=58)), None),
        (0.45, AIR(), None),
    ]
    return Clip("air_m1_2", 0.45, keys, delays=DELAYS, grounded=False)


def air_m1_3():
    # Aerial knee + right elbow: knee drives up into the target while the elbow comes across.
    keys = [
        (0.00, AIR(), None),
        (0.09, AIR(Root=J(yaw=0, pitch=-4), Chest=J(pitch=2, yaw=-18), Arm_R=J(pitch=50, yaw=-30, roll=-40), Hand_R=J(flex=120),
                   Thigh_R=J(pitch=20, roll=-4), Leg_R=J(flex=50)), "slow"),
        (0.175, AIR(Root=J(yaw=30, pitch=12), Torso=J(pitch=-10, yaw=10, roll=4), Chest=J(pitch=-12, yaw=22, roll=4), Head=J(pitch=4, yaw=-20),
                    Shoulder_R=J(pitch=8, yaw=12), Arm_R=J(pitch=94, yaw=40, roll=-70), Hand_R=J(flex=128),
                    Thigh_R=J(pitch=100, yaw=-4, roll=-4), Leg_R=J(flex=118), Thigh_L=J(pitch=6, roll=6), Leg_L=J(flex=40)), "slow"),
        (0.27, AIR(Root=J(yaw=29, pitch=11), Torso=J(pitch=-10, yaw=10, roll=4), Chest=J(pitch=-11, yaw=21, roll=4), Head=J(pitch=4, yaw=-19),
                   Shoulder_R=J(pitch=7, yaw=11), Arm_R=J(pitch=90, yaw=44, roll=-68), Hand_R=J(flex=128),
                   Thigh_R=J(pitch=94, yaw=-4, roll=-4), Leg_R=J(flex=114), Thigh_L=J(pitch=8, roll=6), Leg_L=J(flex=42)), None),
        (0.60, AIR(), None),
    ]
    return Clip("air_m1_3", 0.60, keys, delays=DELAYS, grounded=False)


def air_m1_4():
    # Downslam: both fists rise overhead, the body arches back, then the whole body hammers down.
    keys = [
        (0.00, AIR(), None),
        (0.14, AIR(Root=J(yaw=0, pitch=-14, pos=(0, 0, 0.04)), Torso=J(pitch=10), Chest=J(pitch=12), Head=J(pitch=-14, yaw=0),
                   Shoulder_R=J(pitch=10), Shoulder_L=J(pitch=10),
                   Arm_R=J(pitch=168, yaw=-12, roll=-6), Hand_R=J(flex=60), Arm_L=J(pitch=168, yaw=12, roll=6), Hand_L=J(flex=60),
                   Thigh_R=J(pitch=20), Leg_R=J(flex=80), Thigh_L=J(pitch=10), Leg_L=J(flex=90)), "slow"),
        (0.225, AIR(Root=J(yaw=0, pitch=24, pos=(0, 0.06, -0.04)), Torso=J(pitch=-18), Chest=J(pitch=-22), Head=J(pitch=18, yaw=0),
                    Shoulder_R=J(pitch=12), Shoulder_L=J(pitch=12),
                    Arm_R=J(pitch=62, yaw=-14, roll=-4), Hand_R=J(flex=30), Arm_L=J(pitch=62, yaw=14, roll=4), Hand_L=J(flex=30),
                    Thigh_R=J(pitch=70), Leg_R=J(flex=110), Thigh_L=J(pitch=58), Leg_L=J(flex=104)), "slow"),
        (0.40, AIR(Root=J(yaw=0, pitch=22, pos=(0, 0.05, -0.04)), Torso=J(pitch=-16), Chest=J(pitch=-20), Head=J(pitch=16, yaw=0),
                   Arm_R=J(pitch=56, yaw=-14, roll=-4), Hand_R=J(flex=40), Arm_L=J(pitch=56, yaw=14, roll=4), Hand_L=J(flex=40),
                   Thigh_R=J(pitch=66), Leg_R=J(flex=106), Thigh_L=J(pitch=54), Leg_L=J(flex=100)), None),
        (0.80, AIR(), None),
    ]
    return Clip("air_m1_4", 0.80, keys, delays=DELAYS, grounded=False)


# =========================================================================== dashes (0.30 s dash + settle)
def dash_forward():
    # Explosive push off the back leg, chest low and forward, arms swept back, then a braking step.
    lunge = G(Root=J(yaw=0, pitch=-12, pos=(0, 0.05, -0.18)), Torso=J(pitch=-14), Chest=J(pitch=-10), Head=J(pitch=24, yaw=0),
              Arm_R=J(pitch=-30, yaw=-10, roll=-20), Hand_R=J(flex=70), Arm_L=J(pitch=-24, yaw=10, roll=20), Hand_L=J(flex=70),
              Shoulder_R=J(pitch=-6), Shoulder_L=J(pitch=-6),
              Thigh_R=J(pitch=72, yaw=0, roll=-2), Leg_R=J(flex=96), Thigh_L=J(pitch=-16, yaw=0, roll=2), Leg_L=J(flex=36))
    glide = lunge.merged(Pose(Root=J(yaw=0, pitch=-10, pos=(0, 0.04, -0.16)),
                              Thigh_R=J(pitch=58, roll=-2), Leg_R=J(flex=80), Thigh_L=J(pitch=-6, roll=2), Leg_L=J(flex=52)))
    keys = [
        (0.00, G(), None),
        (0.06, lunge, "snap"),
        (0.26, glide, None),
        (0.36, G(Root=J(yaw=10, pitch=-4, pos=(0, 0.04, -0.10)), Thigh_R=J(pitch=34, yaw=-4), Leg_R=J(flex=44),
                 Thigh_L=J(pitch=-6, yaw=-14), Leg_L=J(flex=40)), None),
        (0.50, G(), None),
    ]
    return Clip("dash_forward", 0.50, keys, delays=SOFT_DELAYS)


def dash_back():
    hop = G(Root=J(yaw=10, pitch=10, pos=(0, -0.04, -0.10)), Torso=J(pitch=4), Chest=J(pitch=2), Head=J(pitch=-6, yaw=4),
            Arm_R=J(pitch=82, yaw=-24, roll=-10), Hand_R=J(flex=124), Arm_L=J(pitch=74, yaw=22, roll=14), Hand_L=J(flex=134),
            Thigh_R=J(pitch=-4, yaw=-6), Leg_R=J(flex=38), Thigh_L=J(pitch=-34, yaw=-12, roll=4), Leg_L=J(flex=58))
    land = hop.merged(Pose(Root=J(yaw=12, pitch=6, pos=(0, -0.03, -0.12)),
                           Thigh_R=J(pitch=10, yaw=-6), Leg_R=J(flex=40), Thigh_L=J(pitch=-20, yaw=-16, roll=4), Leg_L=J(flex=54)))
    keys = [
        (0.00, G(), None),
        (0.07, hop, "snap"),
        (0.26, land, None),
        (0.50, G(), None),
    ]
    return Clip("dash_back", 0.50, keys, delays=SOFT_DELAYS)


def _dash_side(sign):
    # sign = +1 right, -1 left (built for the right, mirrored joints for the left)
    slide = Pose(Root=J(yaw=4 * sign, roll=14 * sign, pos=(0.02 * sign, 0, -0.14)),
                 Torso=J(pitch=-6, roll=-10 * sign), Chest=J(pitch=-6, roll=-8 * sign, yaw=-4 * sign), Head=J(pitch=6, roll=-10 * sign, yaw=6 * sign),
                 Thigh_R=J(pitch=14, roll=-30 * sign if sign > 0 else 10, yaw=-6), Leg_R=J(flex=50 if sign > 0 else 30),
                 Thigh_L=J(pitch=14, roll=-10 if sign > 0 else 30, yaw=6), Leg_L=J(flex=30 if sign > 0 else 50))
    return slide


def dash_right():
    slide = G().merged(_dash_side(+1)).merged(Pose(
        Arm_R=J(pitch=70, yaw=-22, roll=-12), Hand_R=J(flex=120),
        Arm_L=J(pitch=30, yaw=0, roll=44), Hand_L=J(flex=60)))
    settle = slide.merged(Pose(Root=J(yaw=6, roll=6, pos=(0.01, 0, -0.10)), Torso=J(pitch=-5, roll=-4), Chest=J(pitch=-5, roll=-3)))
    keys = [(0.00, G(), None), (0.06, slide, "snap"), (0.27, settle, None), (0.50, G(), None)]
    return Clip("dash_right", 0.50, keys, delays=SOFT_DELAYS)


def dash_left():
    slide = G().merged(_dash_side(-1)).merged(Pose(
        Arm_L=J(pitch=62, yaw=18, roll=18), Hand_L=J(flex=130),
        Arm_R=J(pitch=30, yaw=0, roll=-44), Hand_R=J(flex=60)))
    settle = slide.merged(Pose(Root=J(yaw=-6, roll=-6, pos=(-0.01, 0, -0.10)), Torso=J(pitch=-5, roll=4), Chest=J(pitch=-5, roll=3)))
    keys = [(0.00, G(), None), (0.06, slide, "snap"), (0.27, settle, None), (0.50, G(), None)]
    return Clip("dash_left", 0.50, keys, delays=SOFT_DELAYS)


# =========================================================================== block
def BLOCK(push=0.0):
    return G(Root=J(yaw=14, pos=(0, -0.02 - push * 0.06, -0.09 - push * 0.03)),
             Torso=J(pitch=-8 + push * 10, yaw=-2), Chest=J(pitch=-8 + push * 8), Head=J(pitch=14 - push * 6, yaw=-12),
             Shoulder_R=J(pitch=10, yaw=8), Shoulder_L=J(pitch=10, yaw=-8),
             Arm_R=J(pitch=96 - push * 10, yaw=30, roll=-6), Hand_R=J(flex=104 + push * 10), Tool_R=J(pitch=-14),
             Arm_L=J(pitch=104 - push * 10, yaw=-26, roll=8), Hand_L=J(flex=100 + push * 10), Tool_L=J(pitch=-14),
             Thigh_R=J(pitch=20, yaw=-6, roll=-4), Leg_R=J(flex=32 + push * 10), Thigh_L=J(pitch=-10, yaw=-22, roll=4), Leg_L=J(flex=34 + push * 10))


def block_start():
    keys = [(0.00, G(), None), (0.12, BLOCK(-0.1), "snap"), (0.20, BLOCK(), None)]
    return Clip("block_start", 0.20, keys, delays=SOFT_DELAYS)


def block_hold():
    a, b = BLOCK(), BLOCK(0.12)
    keys = [(0.00, a, None), (0.6, b, None), (1.2, a, None)]
    return Clip("block_hold", 1.2, keys, loop=True)


def block_impact():
    keys = [(0.00, BLOCK(), None), (0.06, BLOCK(1.0), "snap"), (0.18, BLOCK(0.6), None), (0.35, BLOCK(), None)]
    return Clip("block_impact", 0.35, keys, delays=SOFT_DELAYS)


def guard_break():
    flung = G(Root=J(yaw=8, pitch=12, pos=(0, -0.10, -0.06)), Torso=J(pitch=12, yaw=-6), Chest=J(pitch=14), Head=J(pitch=-20, yaw=-10, roll=8),
              Shoulder_R=J(pitch=6, roll=-10), Shoulder_L=J(pitch=6, roll=10),
              Arm_R=J(pitch=100, yaw=-10, roll=-70), Hand_R=J(flex=30), Arm_L=J(pitch=96, yaw=10, roll=72), Hand_L=J(flex=26),
              Thigh_R=J(pitch=0, yaw=-6), Leg_R=J(flex=26), Thigh_L=J(pitch=-26, yaw=-20), Leg_L=J(flex=40))
    stagger = G(Root=J(yaw=4, pitch=-6, pos=(0, -0.06, -0.16)), Torso=J(pitch=-16), Chest=J(pitch=-14), Head=J(pitch=22, yaw=-4),
                Shoulder_R=J(pitch=-4), Shoulder_L=J(pitch=-4),
                Arm_R=J(pitch=14, yaw=-6, roll=-14), Hand_R=J(flex=40), Arm_L=J(pitch=10, yaw=6, roll=16), Hand_L=J(flex=36),
                Thigh_R=J(pitch=30, yaw=-6), Leg_R=J(flex=56), Thigh_L=J(pitch=4, yaw=-20), Leg_L=J(flex=60))
    keys = [(0.00, BLOCK(), None), (0.10, flung, "snap"), (0.45, flung.merged(Pose(Head=J(pitch=-14, yaw=-8, roll=6))), None),
            (0.85, stagger, None), (1.25, stagger, None), (1.50, G(), None)]
    return Clip("guard_break", 1.50, keys, delays=SOFT_DELAYS)


# =========================================================================== reactions
def hit_react_1():
    snap = G(Root=J(yaw=10, pitch=6, pos=(0, -0.05, -0.08)), Torso=J(pitch=8, yaw=-10), Chest=J(pitch=10, yaw=-12),
             Head=J(pitch=-18, yaw=-10, roll=-10), Arm_R=J(pitch=40, yaw=-20, roll=-24), Hand_R=J(flex=90),
             Arm_L=J(pitch=52, yaw=20, roll=26), Hand_L=J(flex=110), Thigh_L=J(pitch=-16, yaw=-24, roll=4), Leg_L=J(flex=30))
    keys = [(0.00, G(), None), (0.07, snap, "snap"), (0.18, snap.merged(Pose(Head=J(pitch=-12, yaw=-8, roll=-7))), None), (0.40, G(), None)]
    return Clip("hit_react_1", 0.40, keys, delays=SOFT_DELAYS)


def hit_react_2():
    snap = G(Root=J(yaw=28, pitch=5, pos=(0, -0.05, -0.08)), Torso=J(pitch=6, yaw=12, roll=4), Chest=J(pitch=8, yaw=14, roll=4),
             Head=J(pitch=-14, yaw=14, roll=12), Arm_R=J(pitch=50, yaw=-30, roll=-30), Hand_R=J(flex=104),
             Arm_L=J(pitch=36, yaw=10, roll=30), Hand_L=J(flex=90), Thigh_R=J(pitch=6, yaw=-6), Leg_R=J(flex=30))
    keys = [(0.00, G(), None), (0.07, snap, "snap"), (0.18, snap.merged(Pose(Head=J(pitch=-9, yaw=12, roll=9))), None), (0.40, G(), None)]
    return Clip("hit_react_2", 0.40, keys, delays=SOFT_DELAYS)


def knockback():
    thrown = Pose(Root=J(pitch=22, yaw=0, pos=(0, -0.08, 0.02)), Torso=J(pitch=14), Chest=J(pitch=16), Head=J(pitch=-12),
                  Shoulder_R=J(pitch=8), Shoulder_L=J(pitch=8),
                  Arm_R=J(pitch=110, roll=-40, yaw=-10), Hand_R=J(flex=40), Arm_L=J(pitch=104, roll=44, yaw=10), Hand_L=J(flex=40),
                  Thigh_R=J(pitch=56), Leg_R=J(flex=70), Thigh_L=J(pitch=40), Leg_L=J(flex=50))
    fly = thrown.merged(Pose(Root=J(pitch=26, pos=(0, -0.06, 0.02)), Head=J(pitch=-6),
                             Arm_R=J(pitch=96, roll=-50, yaw=-10), Arm_L=J(pitch=90, roll=54, yaw=10),
                             Thigh_R=J(pitch=48), Leg_R=J(flex=60), Thigh_L=J(pitch=34), Leg_L=J(flex=56)))
    keys = [(0.00, G(), None), (0.08, thrown, "snap"), (0.80, fly, None)]
    return Clip("knockback", 0.80, keys, delays=SOFT_DELAYS, grounded=False)


def knockdown_getup():
    # Hard landing from a finisher: deep squat with one knee near the ground and a hand down, then rising to guard.
    down = Pose(Root=J(yaw=10, pitch=-18, pos=(0, 0.02, -0.34)), Torso=J(pitch=-16), Chest=J(pitch=-12), Head=J(pitch=24),
                Arm_R=J(pitch=30, yaw=-8, roll=-14), Hand_R=J(flex=16), Arm_L=J(pitch=70, yaw=20, roll=18), Hand_L=J(flex=110),
                Thigh_R=J(pitch=96, yaw=-6, roll=-4), Leg_R=J(flex=122), Thigh_L=J(pitch=34, yaw=-16, roll=8), Leg_L=J(flex=116))
    keys = [(0.00, down.merged(Pose(Root=J(yaw=10, pitch=-12, pos=(0, 0.02, -0.24)))), None), (0.10, down, "snap"),
            (0.45, down, None), (0.65, G(Root=J(yaw=16, pitch=-8, pos=(0, 0.02, -0.14)), Thigh_R=J(pitch=40), Leg_R=J(flex=60),
                                       Thigh_L=J(pitch=4, yaw=-20), Leg_L=J(flex=56), Chest=J(pitch=-10), Head=J(pitch=12, yaw=-8)), None),
            (0.80, G(), None)]
    return Clip("knockdown_getup", 0.80, keys, delays=SOFT_DELAYS)


# =========================================================================== stance (composite, upper body)
def combat_stance():
    a = GUARD_UPPER(0.0, 0.0)
    b = GUARD_UPPER(1.6, 1.2)
    c = GUARD_UPPER(0.4, -1.0)
    keys = [(0.0, a, None), (0.8, b, None), (1.6, c, None), (2.4, a, None)]
    return Clip("combat_stance", 2.4, keys, loop=True, grounded=False)


ALL = [m1_1, m1_2, m1_3, m1_4, m1_4_uppercut, air_m1_1, air_m1_2, air_m1_3, air_m1_4,
       dash_forward, dash_back, dash_right, dash_left, block_start, block_hold, block_impact, guard_break,
       hit_react_1, hit_react_2, knockback, knockdown_getup, combat_stance]


# =========================================================================== locomotion (base layer, Epic Fight living motions)
def _gait_half(poses):
    """poses: list of (t, Pose) for the RIGHT step; returns keys for a full loop with the mirrored LEFT step."""
    half = poses[-1][0]
    keys = [(t, p, None) for t, p in poses[:-1]]
    keys += [(t + half, p.mirrored(), None) for t, p in poses[:-1]]
    keys.append((2 * half, poses[0][1], None))
    return keys, 2 * half


def bg_idle():
    # Fighter idle: guard up, slow breathing, weight drifting from one leg to the other, small head moves.
    def stance(breath, shift, look):
        p = GUARD(breath=breath, sway=shift * 2.0, dip=breath * 0.004)
        return p.merged(Pose(
            Root=J(yaw=20 + shift * 1.5, roll=shift * 1.6, pos=(shift * 0.012, 0, -0.045 - breath * 0.004)),
            Head=J(pitch=6 + breath * 0.4, yaw=10 - shift * 2.4 + look, roll=-shift * 0.8),
            Thigh_R=J(pitch=16, yaw=-6, roll=-3 - shift * 1.5), Leg_R=J(flex=20 - shift * 4),
            Thigh_L=J(pitch=-8, yaw=-24, roll=4 - shift * 1.5), Leg_L=J(flex=24 + shift * 4)))
    keys = [(0.0, stance(0.0, 0.0, 0.0), None), (0.8, stance(1.6, 0.6, 1.5), None),
            (1.6, stance(0.2, 1.0, 0.0), None), (2.4, stance(1.5, 0.3, -2.0), None),
            (3.2, stance(0.0, -0.6, -0.5), None), (4.0, stance(1.4, -1.0, 1.0), None),
            (4.8, stance(0.0, 0.0, 0.0), None)]
    return Clip("bg_idle", 4.8, keys, loop=True)


def _walk_arms(swing):
    # relaxed guard: fists at chest height, counter-swinging with the legs
    return dict(
        Arm_R=J(pitch=34 - swing * 12, yaw=-12, roll=-10), Hand_R=J(flex=78 + swing * 6), Tool_R=J(pitch=-6),
        Arm_L=J(pitch=34 + swing * 12, yaw=12, roll=10), Hand_L=J(flex=78 - swing * 6), Tool_L=J(pitch=-6),
        Shoulder_R=J(pitch=-swing * 2), Shoulder_L=J(pitch=swing * 2),
    )


def bg_walk():
    # swing = +1 when the RIGHT leg is forward (left arm forward)
    def pose(rt, rf, lt, lf, z, swing, pelvis, roll):
        return Pose(
            Root=J(yaw=pelvis, roll=roll, pos=(0, 0, z)),
            Torso=J(pitch=-3, yaw=-pelvis * 0.5), Chest=J(pitch=-2, yaw=-pelvis * 0.9),
            Head=J(pitch=3, yaw=pelvis * 0.4),
            Thigh_R=J(pitch=rt, roll=-1), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, roll=1), Leg_L=J(flex=lf),
            **_walk_arms(swing))
    poses = [
        (0.0, pose(27, 5, -17, 20, 0.0, 1.0, 6, 0)),        # contact: right heel strikes
        (0.1, pose(19, 22, -13, 44, -0.035, 0.7, 4, -2)),   # down: weight absorbed on the right knee
        (0.2, pose(3, 10, 8, 68, -0.012, 0.0, 0, -1)),      # passing: left leg swings through, bent
        (0.3, pose(-12, 8, 24, 38, 0.012, -0.7, -4, 1)),    # up: right leg pushes, left reaches forward
        (0.4, pose(-17, 20, 27, 5, 0.0, -1.0, -6, 0)),      # (= contact left, mirrored first pose)
    ]
    keys, length = _gait_half(poses)
    return Clip("bg_walk", length, keys, loop=True)


def bg_run():
    def pose(rt, rf, lt, lf, z, swing, pelvis):
        return Pose(
            Root=J(yaw=pelvis, pos=(0, 0.02, z)),
            Torso=J(pitch=-12, yaw=-pelvis * 0.6), Chest=J(pitch=-5, yaw=-pelvis * 1.1),
            Head=J(pitch=14, yaw=pelvis * 0.5),
            Thigh_R=J(pitch=rt, roll=-1), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, roll=1), Leg_L=J(flex=lf),
            Arm_R=J(pitch=10 - swing * 46, yaw=-8, roll=-10), Hand_R=J(flex=88 + swing * 8), Tool_R=J(pitch=-4),
            Arm_L=J(pitch=10 + swing * 46, yaw=8, roll=10), Hand_L=J(flex=88 - swing * 8), Tool_L=J(pitch=-4),
            Shoulder_R=J(pitch=-swing * 4), Shoulder_L=J(pitch=swing * 4))
    poses = [
        (0.0, pose(40, 18, -30, 42, -0.01, 1.0, 9)),             # contact right
        (0.0667, pose(24, 42, -18, 86, -0.065, 0.7, 6)),          # down: deepest point
        (0.1333, pose(-6, 22, 30, 112, -0.02, 0.0, 0)),           # passing / push
        (0.2, pose(-28, 30, 56, 72, 0.035, -0.8, -7)),            # flight
        (0.2667, pose(-30, 42, 40, 18, -0.01, -1.0, -9)),         # (= contact left)
    ]
    keys, length = _gait_half(poses)
    return Clip("bg_run", length, keys, loop=True)


LOCOMOTION = [bg_idle, bg_walk, bg_run]
