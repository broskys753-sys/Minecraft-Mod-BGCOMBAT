"""The M1 combo (v0.3): right punch, left punch, right+left double punch, right kick, and the aerial kick.

Every clip starts and ends in the same RELAXED stance (arms hanging, close to Epic Fight's idle: no boxing
guard), which is left/right symmetric, so the left punch is the true mirror of the right one and every clip
blends into the next one and into Epic Fight's idle without a stance change. The fist is cocked only during
the wind-up, and the free arm swings back with the body rotation instead of guarding the chin.

Timing (20 ticks/s, must match CombatConfig defaults):
    m1_1  right punch    impact 0.15 s (tick 3)                 length 0.50 s
    m1_2  left punch     impact 0.15 s (tick 3)                 length 0.50 s
    m1_3  double punch   impacts 0.15 s (tick 3), 0.35 s (tick 7) length 0.75 s
    m1_4  right kick     impact 0.30 s (tick 6)                 length 0.90 s
    m1_4_air_kick        impact 0.25 s (tick 5)                 length 0.80 s

Every punch is driven from the ground up: the back heel pivots, the hips turn, the waist and chest add their
own rotation (about 55-60 degrees in total), the punching shoulder travels forward, and only then the arm
extends. The head counter-rotates so the eyes stay on the target. DELAYS put the hips first and the fist last,
so the impact keys sit ~0.03 s before the active tick and the fist arrives exactly on it.
"""
from author import Pose, J, Clip

DELAYS = {
    "Root": 0.0, "Thigh_R": 0.0, "Thigh_L": 0.0, "Leg_R": 0.006, "Leg_L": 0.006,
    "Torso": 0.008, "Chest": 0.016, "Head": 0.024,
    "Shoulder_R": 0.02, "Shoulder_L": 0.02, "Arm_R": 0.026, "Arm_L": 0.026,
    "Hand_R": 0.032, "Hand_L": 0.032, "Tool_R": 0.036, "Tool_L": 0.036,
}
KICK_DELAYS = dict(DELAYS, Leg_R=0.012, Leg_L=0.008, Arm_R=0.03, Arm_L=0.03, Hand_R=0.036, Hand_L=0.036)


# =========================================================================== guard
def RELAXED():
    """Relaxed, symmetric stance: feet a little apart, knees soft, arms hanging at the sides (no guard)."""
    return Pose(
        Root=J(pos=(0, 0, -0.025)),
        Thigh_R=J(pitch=6, yaw=6, roll=-5), Leg_R=J(flex=12),
        Thigh_L=J(pitch=6, yaw=-6, roll=5), Leg_L=J(flex=12),
        Torso=J(pitch=-3), Chest=J(pitch=-2), Head=J(pitch=5),
        Shoulder_R=J(pitch=0), Shoulder_L=J(pitch=0),
        Arm_R=J(pitch=4, yaw=0, roll=-6), Hand_R=J(flex=12), Tool_R=J(pitch=0),
        Arm_L=J(pitch=4, yaw=0, roll=6), Hand_L=J(flex=12), Tool_L=J(pitch=0),
    )


def G(**over):
    return RELAXED().merged(Pose(**over))


def _look(root_yaw, torso_yaw, chest_yaw, spine_pitch=0.0, k=0.85):
    """Head that keeps looking at the target: cancels most of the spine rotation."""
    return J(pitch=-spine_pitch * 0.9 + 4, yaw=-(root_yaw + torso_yaw + chest_yaw) * k)


# =========================================================================== right punch pieces
def R_LOAD(depth=1.0):
    """Wind-up for a right punch: hips and chest coil back to the right, weight sinks onto the right leg,
    the right elbow draws back. depth scales the coil (the 2nd punch of the double has a shorter one)."""
    ry, ty, cy = -10 * depth, -5 * depth, -8 * depth
    return G(
        Root=J(yaw=ry, roll=-2 * depth, pos=(0.012 * depth, -0.01, -0.075)),
        Torso=J(pitch=-5, yaw=ty), Chest=J(pitch=-4, yaw=cy, roll=-2 * depth),
        Head=_look(ry, ty, cy, -9),
        Shoulder_R=J(pitch=0, yaw=-8 * depth), Shoulder_L=J(pitch=5, yaw=4 * depth),
        Arm_R=J(pitch=38, yaw=-10, roll=-16), Hand_R=J(flex=122),
        Arm_L=J(pitch=16, yaw=4, roll=8), Hand_L=J(flex=30),
        Thigh_R=J(pitch=12, yaw=6, roll=-7), Leg_R=J(flex=30),
        Thigh_L=J(pitch=8, yaw=-8, roll=7), Leg_L=J(flex=22),
    )


def R_IMPACT(reach=1.0):
    """Right punch at full extension: hips +32, waist +13, chest +20 (65 deg of turn), right shoulder forward,
    weight moved onto the left leg, right heel pivoted (right thigh turned in), left arm swung back."""
    ry, ty, cy = 32 * reach, 13 * reach, 20 * reach
    return G(
        Root=J(yaw=ry, roll=2, pos=(-0.01, 0.06 * reach, -0.07)),
        Torso=J(pitch=-7, yaw=ty, roll=2), Chest=J(pitch=-7, yaw=cy, roll=3),
        Head=_look(ry, ty, cy, -14),
        Shoulder_R=J(pitch=9, yaw=16), Shoulder_L=J(pitch=-3, yaw=-8),
        Arm_R=J(pitch=92, yaw=-50, roll=-4), Hand_R=J(flex=3), Tool_R=J(pitch=2),
        Arm_L=J(pitch=-20, yaw=2, roll=12), Hand_L=J(flex=38), Tool_L=J(pitch=0),
        Thigh_R=J(pitch=4, yaw=-16, roll=-6), Leg_R=J(flex=24),
        Thigh_L=J(pitch=16, yaw=-30, roll=6), Leg_L=J(flex=26),
    )


def R_FOLLOW(reach=1.0):
    """A hair after impact: the arm starts to come back, the hips keep a little of the turn."""
    p = R_IMPACT(reach)
    return p.merged(Pose(
        Root=J(yaw=28 * reach, roll=1.5, pos=(-0.008, 0.055 * reach, -0.07)),
        Arm_R=J(pitch=88, yaw=-44, roll=-6), Hand_R=J(flex=24),
    ))


def L_LOAD(depth=1.0):
    return R_LOAD(depth).mirrored()


def L_IMPACT(reach=1.0):
    return R_IMPACT(reach).mirrored()


def L_FOLLOW(reach=1.0):
    return R_FOLLOW(reach).mirrored()


# =========================================================================== M1 1 - right punch
def m1_1():
    keys = [
        (0.00, G(), None),
        (0.065, R_LOAD(), "slow"),
        (0.12, R_IMPACT(), "slow"),       # fist arrives at ~0.15 s (tick 3)
        (0.20, R_FOLLOW(), None),
        (0.33, G(Root=J(yaw=8, pos=(0, 0.03, -0.06)), Chest=J(pitch=-4, yaw=4),
                 Arm_R=J(pitch=34, yaw=-16, roll=-12), Hand_R=J(flex=60),
                 Arm_L=J(pitch=-6, roll=8), Hand_L=J(flex=22),
                 Thigh_L=J(pitch=10, yaw=-12, roll=6)), None),
        (0.50, G(), None),
    ]
    return Clip("m1_1", 0.50, keys, delays=DELAYS)


# =========================================================================== M1 2 - left punch
def m1_2():
    # Mirror of the right punch: the weight goes to the other side, the hips and chest turn to the left.
    keys = [
        (0.00, G(), None),
        (0.065, L_LOAD(), "slow"),
        (0.12, L_IMPACT(), "slow"),
        (0.20, L_FOLLOW(), None),
        (0.33, G(Root=J(yaw=-8, pos=(0, 0.03, -0.06)), Chest=J(pitch=-4, yaw=-4),
                 Arm_L=J(pitch=34, yaw=16, roll=12), Hand_L=J(flex=60),
                 Arm_R=J(pitch=-6, roll=-8), Hand_R=J(flex=22),
                 Thigh_R=J(pitch=10, yaw=12, roll=-6)), None),
        (0.50, G(), None),
    ]
    return Clip("m1_2", 0.50, keys, delays=DELAYS)


# =========================================================================== M1 3 - right + left
def m1_3():
    # One continuous combination: right punch, the recoil of the right arm becomes the coil of the hips for
    # the left punch (no return to guard in between), then the left punch and the recovery.
    keys = [
        (0.00, G(), None),
        (0.06, R_LOAD(0.8), "slow"),
        (0.12, R_IMPACT(0.95), "slow"),     # 1st hit, tick 3
        (0.21, R_FOLLOW(0.6).merged(L_LOAD(0.45)).merged(Pose(
            Root=J(yaw=6, pos=(0, 0.06, -0.08)), Torso=J(pitch=-6, yaw=2), Chest=J(pitch=-6, yaw=2),
            Head=_look(6, 2, 2, -12),
            Arm_R=J(pitch=26, yaw=-14, roll=-12), Hand_R=J(flex=64),
            Arm_L=J(pitch=32, yaw=10, roll=16), Hand_L=J(flex=118))), None),
        (0.32, L_IMPACT(1.0).merged(Pose(Root=J(yaw=-30, roll=-2, pos=(0.01, 0.10, -0.075)))), "slow"),  # 2nd hit, tick 7
        (0.40, L_FOLLOW(1.0).merged(Pose(Root=J(yaw=-26, roll=-1.5, pos=(0.008, 0.10, -0.075)))), None),
        (0.56, G(Root=J(yaw=-8, pos=(0, 0.06, -0.04)), Chest=J(pitch=-4, yaw=-4),
                 Arm_L=J(pitch=34, yaw=16, roll=12), Hand_L=J(flex=60),
                 Arm_R=J(pitch=-6, roll=-8), Hand_R=J(flex=22)), None),
        (0.75, G(), None),
    ]
    return Clip("m1_3", 0.75, keys, delays=DELAYS)


# =========================================================================== M1 4 - right kick
def m1_4():
    # Weight onto the left leg, hips open, right knee chambers high, the leg snaps out (hips turned ~45 deg,
    # upper body leaning back as a counterweight, right arm swinging down/back), re-chamber, step down.
    keys = [
        (0.00, G(), None),
        (0.10, G(Root=J(yaw=-8, roll=4, pos=(-0.03, -0.01, -0.08)),
                 Torso=J(pitch=-3, yaw=-4), Chest=J(pitch=-2, yaw=-6), Head=_look(-8, -4, -6, -5),
                 Thigh_R=J(pitch=22, yaw=4, roll=-4), Leg_R=J(flex=40),
                 Thigh_L=J(pitch=6, yaw=-8, roll=4), Leg_L=J(flex=30),
                 Arm_R=J(pitch=18, yaw=-10, roll=-20), Hand_R=J(flex=40), Arm_L=J(pitch=24, yaw=10, roll=20), Hand_L=J(flex=40)), "slow"),
        (0.20, G(Root=J(yaw=18, pitch=6, roll=5, pos=(-0.04, 0.0, -0.06)),
                 Torso=J(pitch=2, yaw=4, roll=-3), Chest=J(pitch=2, yaw=-6), Head=_look(18, 4, -6, 10),
                 Thigh_R=J(pitch=82, yaw=-8, roll=-10), Leg_R=J(flex=118),
                 Thigh_L=J(pitch=-2, yaw=-14, roll=3), Leg_L=J(flex=24),
                 Shoulder_R=J(pitch=-2), Arm_R=J(pitch=8, yaw=-14, roll=-34), Hand_R=J(flex=50),
                 Arm_L=J(pitch=40, yaw=20, roll=30), Hand_L=J(flex=60)), "slow"),
        (0.285, G(Root=J(yaw=44, pitch=14, roll=6, pos=(-0.04, 0.03, -0.05)),    # impact, tick 6
                  Torso=J(pitch=6, yaw=-4, roll=-4), Chest=J(pitch=4, yaw=-12, roll=-2), Head=_look(44, -4, -12, 24),
                  Thigh_R=J(pitch=92, yaw=-34, roll=-14), Leg_R=J(flex=4),
                  Thigh_L=J(pitch=-6, yaw=-26, roll=4), Leg_L=J(flex=18),
                  Shoulder_R=J(pitch=-6, yaw=-6), Arm_R=J(pitch=-28, yaw=-10, roll=-26), Hand_R=J(flex=40),
                  Shoulder_L=J(pitch=6, yaw=6), Arm_L=J(pitch=46, yaw=26, roll=36), Hand_L=J(flex=50)), "slow"),
        (0.40, G(Root=J(yaw=42, pitch=13, roll=6, pos=(-0.04, 0.03, -0.05)),
                 Torso=J(pitch=5, yaw=-4, roll=-4), Chest=J(pitch=4, yaw=-11, roll=-2), Head=_look(42, -4, -11, 22),
                 Thigh_R=J(pitch=88, yaw=-32, roll=-14), Leg_R=J(flex=16),
                 Thigh_L=J(pitch=-6, yaw=-26, roll=4), Leg_L=J(flex=20),
                 Shoulder_R=J(pitch=-6, yaw=-6), Arm_R=J(pitch=-24, yaw=-10, roll=-26), Hand_R=J(flex=44),
                 Arm_L=J(pitch=44, yaw=26, roll=34), Hand_L=J(flex=52)), None),
        (0.54, G(Root=J(yaw=24, pitch=6, roll=4, pos=(-0.03, 0.04, -0.07)),
                 Torso=J(pitch=0, yaw=0), Chest=J(pitch=0, yaw=-4), Head=_look(24, 0, -4, 6),
                 Thigh_R=J(pitch=70, yaw=-14, roll=-8), Leg_R=J(flex=108),
                 Thigh_L=J(pitch=2, yaw=-18, roll=4), Leg_L=J(flex=28),
                 Arm_R=J(pitch=12, yaw=-14, roll=-24), Hand_R=J(flex=40), Arm_L=J(pitch=26, yaw=14, roll=22), Hand_L=J(flex=44)), None),
        (0.70, G(Root=J(yaw=6, pos=(0, 0.08, -0.08)),
                 Thigh_R=J(pitch=16, yaw=6, roll=-7), Leg_R=J(flex=34),
                 Thigh_L=J(pitch=6, yaw=-10, roll=7), Leg_L=J(flex=30)), None),
        (0.90, G(), None),
    ]
    return Clip("m1_4", 0.90, keys, delays=KICK_DELAYS)


# =========================================================================== M1 4 in the air - flying kick
def m1_4_air_kick():
    # In the air: both knees tucked, the body coils (hips turned away, right knee pulled to the chest), then it
    # uncoils: hips turn ~40 deg, the upper body lays back and the right leg drives out and DOWN through the
    # target, the left leg stays tucked; arms open for balance. Then both legs come under the body for landing.
    keys = [
        (0.00, Pose(Root=J(pitch=-4), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=10),
                    Thigh_R=J(pitch=40, yaw=6, roll=-6), Leg_R=J(flex=70),
                    Thigh_L=J(pitch=30, yaw=-6, roll=6), Leg_L=J(flex=60),
                    Arm_R=J(pitch=24, yaw=-10, roll=-24), Hand_R=J(flex=40),
                    Arm_L=J(pitch=24, yaw=10, roll=24), Hand_L=J(flex=40)), None),
        (0.12, Pose(Root=J(yaw=-22, pitch=-8, roll=-4), Torso=J(pitch=-8, yaw=-8), Chest=J(pitch=-6, yaw=-8),
                    Head=_look(-22, -8, -8, -22),
                    Thigh_R=J(pitch=96, yaw=10, roll=-8), Leg_R=J(flex=128),
                    Thigh_L=J(pitch=58, yaw=-8, roll=6), Leg_L=J(flex=104),
                    Shoulder_R=J(pitch=2, yaw=-6), Arm_R=J(pitch=40, yaw=-20, roll=-24), Hand_R=J(flex=90),
                    Arm_L=J(pitch=44, yaw=18, roll=20), Hand_L=J(flex=88)), "slow"),
        (0.225, Pose(Root=J(yaw=38, pitch=26, roll=8), Torso=J(pitch=4, yaw=-6, roll=-4), Chest=J(pitch=2, yaw=-10, roll=-2),   # impact, tick 5
                     Head=_look(38, -6, -10, 32),
                     Thigh_R=J(pitch=50, yaw=-30, roll=-10), Leg_R=J(flex=2),
                     Thigh_L=J(pitch=72, yaw=-10, roll=8), Leg_L=J(flex=118),
                     Shoulder_R=J(pitch=-4, yaw=-8), Arm_R=J(pitch=24, yaw=-8, roll=-58), Hand_R=J(flex=40),
                     Shoulder_L=J(pitch=4, yaw=8), Arm_L=J(pitch=58, yaw=30, roll=42), Hand_L=J(flex=60)), "slow"),
        (0.36, Pose(Root=J(yaw=34, pitch=24, roll=7), Torso=J(pitch=4, yaw=-6, roll=-4), Chest=J(pitch=2, yaw=-9, roll=-2),
                    Head=_look(34, -6, -9, 30),
                    Thigh_R=J(pitch=46, yaw=-28, roll=-10), Leg_R=J(flex=12),
                    Thigh_L=J(pitch=70, yaw=-10, roll=8), Leg_L=J(flex=114),
                    Arm_R=J(pitch=22, yaw=-8, roll=-54), Hand_R=J(flex=44),
                    Arm_L=J(pitch=58, yaw=30, roll=40), Hand_L=J(flex=64)), None),
        (0.56, Pose(Root=J(yaw=12, pitch=4, roll=2), Torso=J(pitch=-4, yaw=-2), Chest=J(pitch=-4, yaw=-4),
                    Head=_look(12, -2, -4, -8),
                    Thigh_R=J(pitch=44, yaw=8, roll=-6), Leg_R=J(flex=62),
                    Thigh_L=J(pitch=40, yaw=-8, roll=6), Leg_L=J(flex=66),
                    Arm_R=J(pitch=28, yaw=-14, roll=-30), Hand_R=J(flex=50),
                    Arm_L=J(pitch=30, yaw=14, roll=28), Hand_L=J(flex=50)), None),
        (0.80, Pose(Root=J(pitch=-2), Torso=J(pitch=-4), Chest=J(pitch=-3), Head=J(pitch=8),
                    Thigh_R=J(pitch=26, yaw=6, roll=-6), Leg_R=J(flex=44),
                    Thigh_L=J(pitch=24, yaw=-6, roll=6), Leg_L=J(flex=42),
                    Arm_R=J(pitch=12, yaw=-6, roll=-16), Hand_R=J(flex=24),
                    Arm_L=J(pitch=12, yaw=6, roll=16), Hand_L=J(flex=24)), None),
    ]
    return Clip("m1_4_air_kick", 0.80, keys, delays=KICK_DELAYS, grounded=False)


M1 = [m1_1, m1_2, m1_3, m1_4, m1_4_air_kick]
