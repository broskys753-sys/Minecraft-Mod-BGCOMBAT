"""Ability 3 - Explosive Slam (v0.11), after the reference video: rush and grab, tackle into the ground (first
explosion, crater), drag the pinned body along the ground, lift it overhead, slam it down (the big explosion:
the ground caves in, the body bounces high and falls back).

Player: slam_rush, slam_tackle, slam_drag, slam_lift, slam_slam. Target: slam_held (caught, thrown on its back,
then lying face up across the player's front: pinned, dragged, lifted, slammed - the Java side moves it).
"""
import math
from author import Pose, J, Clip
from anims_m1 import G, SOFT_DELAYS, DELAYS

TACKLE_IMPACT = 0.40   # tick 8
SLAM_IMPACT = 0.30     # tick 6


def slam_rush():
    """Explosive lunge at the target: body low and forward, both arms reaching out to seize it (held)."""
    def RUN(s):
        return G(Root=J(pitch=-30, pos=(0.0, 0.0, -0.14)), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=-26),
                 Shoulder_R=J(pitch=14, yaw=14), Shoulder_L=J(pitch=14, yaw=-14),
                 Arm_R=J(pitch=100 + 6 * s, yaw=-14, roll=-14), Hand_R=J(flex=20), Arm_L=J(pitch=100 - 6 * s, yaw=14, roll=14), Hand_L=J(flex=20),
                 Thigh_R=J(pitch=50 + 30 * s, roll=-6), Leg_R=J(flex=60 + 30 * max(0, s)), Thigh_L=J(pitch=50 - 30 * s, roll=6), Leg_L=J(flex=60 + 30 * max(0, -s)))
    keys = [(0.00, G(), None), (0.08, G(Root=J(pitch=-20, pos=(0, 0, -0.22)), Thigh_R=J(pitch=70), Leg_R=J(flex=100), Thigh_L=J(pitch=40), Leg_L=J(flex=80)), "snap"),
            (0.16, RUN(1), "snap"), (0.34, RUN(-1), None), (0.52, RUN(1), None), (0.70, RUN(-1), None), (0.88, RUN(1), None)]
    return Clip("slam_rush", 0.88, keys, delays=SOFT_DELAYS)


def _kneel(k=1.0, press=0.0):
    """Down on one knee over the pinned body, leaning into it, both hands pressing on its chest ~1 block ahead."""
    return G(Root=J(pitch=-30 - 6 * press, pos=(0.0, 0.10, -0.42 * k)), Torso=J(pitch=-12), Chest=J(pitch=-10), Head=J(pitch=10),
             Shoulder_R=J(pitch=14, yaw=10), Shoulder_L=J(pitch=14, yaw=-10),
             Arm_R=J(pitch=58 + 4 * press, yaw=-16, roll=-8), Hand_R=J(flex=14), Arm_L=J(pitch=58 + 4 * press, yaw=16, roll=8), Hand_L=J(flex=14),
             Thigh_R=J(pitch=100, yaw=8, roll=-10), Leg_R=J(flex=110), Thigh_L=J(pitch=10, yaw=-8, roll=10), Leg_L=J(flex=100))


def slam_tackle():
    """0-0.10 the hands close on the target; 0.10-0.40 the whole body drives it down and drops onto one knee,
    slamming it on its back (first explosion at 0.40); pinned."""
    seize = G(Root=J(pitch=-18, pos=(0, 0, -0.10)), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=-10),
              Shoulder_R=J(pitch=16, yaw=16), Shoulder_L=J(pitch=16, yaw=-16),
              Arm_R=J(pitch=92, yaw=-20, roll=-10), Hand_R=J(flex=60), Arm_L=J(pitch=92, yaw=20, roll=10), Hand_L=J(flex=60),
              Thigh_R=J(pitch=40, roll=-6), Leg_R=J(flex=50), Thigh_L=J(pitch=-10, roll=6), Leg_L=J(flex=20))
    drive = _kneel(0.7, 1.0).merged(Pose(Arm_R=J(pitch=74, yaw=-18), Arm_L=J(pitch=74, yaw=18)))
    keys = [(0.00, seize, None), (0.10, seize.merged(Pose(Arm_R=J(pitch=96, yaw=-20, roll=-10), Hand_R=J(flex=80), Arm_L=J(pitch=96, yaw=20, roll=10), Hand_L=J(flex=80))), "snap"),
            (0.26, drive, None), (TACKLE_IMPACT, _kneel(1.0, 1.0), "snap"), (0.60, _kneel(1.0, 0.3), None)]
    return Clip("slam_tackle", 0.60, keys, delays=DELAYS)


def slam_drag():
    """Kneeling over it and shoving it along the ground: the body pumps forward, the hands press (held)."""
    keys = [(0.00, _kneel(1.0, 0.3), None)]
    for i in range(1, 9):
        keys.append((i * 0.16, _kneel(1.0, 1.0 if i % 2 else 0.0), None))
    return Clip("slam_drag", 8 * 0.16, keys, delays=SOFT_DELAYS)


def _overhead(k=1.0, t=0.0):
    return G(Root=J(pitch=4 * k, pos=(0.0, -0.02, -0.08 * k)), Torso=J(pitch=4 * k), Chest=J(pitch=6 * k), Head=J(pitch=-24 * k),
             Shoulder_R=J(pitch=-6, yaw=-6), Shoulder_L=J(pitch=-6, yaw=6),
             Arm_R=J(pitch=158 + t, yaw=-10, roll=-14), Hand_R=J(flex=28), Arm_L=J(pitch=158 - t, yaw=10, roll=14), Hand_L=J(flex=28),
             Thigh_R=J(pitch=22, yaw=8, roll=-14), Leg_R=J(flex=34), Thigh_L=J(pitch=22, yaw=-8, roll=14), Leg_L=J(flex=34))


def slam_lift():
    """It stands up dragging the body up to its chest (0.30), then presses it straight up above the head (0.60),
    arms locked, legs braced; the energy gathers (held)."""
    chest = G(Root=J(pitch=-6, pos=(0.0, 0.0, -0.20)), Torso=J(pitch=-4), Chest=J(pitch=-2), Head=J(pitch=-6),
              Arm_R=J(pitch=110, yaw=-10, roll=-20), Hand_R=J(flex=70), Arm_L=J(pitch=110, yaw=10, roll=20), Hand_L=J(flex=70),
              Thigh_R=J(pitch=50, yaw=8, roll=-12), Leg_R=J(flex=80), Thigh_L=J(pitch=40, yaw=-8, roll=12), Leg_L=J(flex=70))
    keys = [(0.00, _kneel(1.0, 0.0), None), (0.30, chest, None), (0.60, _overhead(1.0), None), (0.70, _overhead(1.0, 3), None),
            (0.80, _overhead(1.0, -3), None), (0.90, _overhead(1.0, 3), None)]
    return Clip("slam_lift", 0.90, keys, delays=SOFT_DELAYS)


def slam_slam():
    """A little lean back with the body overhead (0.12), then everything comes down: the arms whip the body into
    the ground in front, the torso folds, the knees drop (impact 0.30, the big explosion); held in the crater,
    then it straightens up."""
    wind = _overhead(1.0).merged(Pose(Root=J(pitch=12, pos=(0, -0.04, -0.06)), Chest=J(pitch=10), Arm_R=J(pitch=166), Arm_L=J(pitch=166)))
    down = G(Root=J(pitch=-38, pos=(0.0, 0.14, -0.34)), Torso=J(pitch=-14), Chest=J(pitch=-12), Head=J(pitch=6),
             Shoulder_R=J(pitch=18, yaw=12), Shoulder_L=J(pitch=18, yaw=-12),
             Arm_R=J(pitch=54, yaw=-14, roll=-8), Hand_R=J(flex=10), Arm_L=J(pitch=54, yaw=14, roll=8), Hand_L=J(flex=10),
             Thigh_R=J(pitch=86, yaw=10, roll=-12), Leg_R=J(flex=110), Thigh_L=J(pitch=20, yaw=-8, roll=12), Leg_L=J(flex=86))
    keys = [(0.00, _overhead(1.0), None), (0.12, wind, None), (SLAM_IMPACT, down, "snap"), (0.70, down.merged(Pose(Root=J(pitch=-34))), None),
            (1.00, G(Root=J(pitch=-8, pos=(0, 0, -0.10))), None), (1.20, G(), None)]
    return Clip("slam_slam", 1.20, keys, delays=DELAYS)


def _lying(s=0.0):
    """Lying on its back, its middle on the entity origin (the Java side carries the origin), writhing a little."""
    return Pose(Root=J(pitch=90, roll=4 * s, pos=(0.0, 0.10, -0.62)), Torso=J(pitch=6 * s), Chest=J(pitch=4), Head=J(pitch=-20 + 8 * s, yaw=10 * s),
                Arm_R=J(pitch=40 + 20 * s, roll=-50), Hand_R=J(flex=40), Arm_L=J(pitch=40 - 20 * s, roll=50), Hand_L=J(flex=40),
                Thigh_R=J(pitch=20 + 16 * s, roll=-8), Leg_R=J(flex=40 + 20 * s), Thigh_L=J(pitch=20 - 16 * s, roll=8), Leg_L=J(flex=40 - 20 * s))


def slam_held():
    """Seized (jolt), thrown on its back (0.35), then lying face up, pinned, dragged, lifted and brought down - the
    limbs struggling (4 s, held)."""
    jolt = Pose(Root=J(pitch=10, pos=(0, -0.04, 0)), Chest=J(pitch=8), Head=J(pitch=-20),
                Arm_R=J(pitch=50, roll=-30), Arm_L=J(pitch=50, roll=30), Thigh_R=J(pitch=10), Thigh_L=J(pitch=-6))
    keys = [(0.00, Pose(), None), (0.06, jolt, "snap"), (0.35, _lying(0), None)]
    for i in range(1, 15):
        keys.append((0.35 + i * 0.26, _lying(1 if i % 2 else -1), None))
    return Clip("slam_held", 0.35 + 14 * 0.26, keys, delays=SOFT_DELAYS, grounded=False)


SLAM = [slam_rush, slam_tackle, slam_drag, slam_lift, slam_slam, slam_held]
