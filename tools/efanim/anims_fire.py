"""Ability 2 - Fire Explosion Combo (v0.9): the player's and the target's clips.

charge (energy in both fists) -> burst (both arms slammed down and forward: first explosion + fire pillar on the
target) -> dash (fire-propelled rush to the target) -> dash_punch (the strike, existing clip) -> final charge
(compact crouch, fire rings round the body) -> final release (the whole body opens: the final explosion).
Target: fire_pillar_react (caught in the pillar: lifted, burning, writhing).
"""
import math
from author import Pose, J, Clip
from anims_m1 import G, _look, SOFT_DELAYS, DELAYS


def _stance(k=1.0, tremble=0.0):
    """Fighting stance charging energy: feet apart, knees bent, arms held out to the sides with clenched, glowing
    fists, weight low; tremble = a small shake of the arms and shoulders."""
    return G(Root=J(pitch=-4 * k, pos=(0.0, 0.0, -0.10 - 0.06 * k)), Torso=J(pitch=-4 * k), Chest=J(pitch=-3 * k + tremble * 0.6),
             Head=J(pitch=6),
             Shoulder_R=J(pitch=-4, yaw=-6 + tremble), Shoulder_L=J(pitch=-4, yaw=6 - tremble),
             Arm_R=J(pitch=24 + 6 * k + tremble, yaw=-10, roll=-38 - 4 * k), Hand_R=J(flex=72 + 10 * k),
             Arm_L=J(pitch=24 + 6 * k - tremble, yaw=10, roll=38 + 4 * k), Hand_L=J(flex=72 + 10 * k),
             Thigh_R=J(pitch=26 + 8 * k, yaw=8, roll=-12), Leg_R=J(flex=40 + 14 * k),
             Thigh_L=J(pitch=26 + 8 * k, yaw=-8, roll=12), Leg_L=J(flex=40 + 14 * k))


def fire_charge():
    """0.8 s: from standing into the stance, the arms open to the sides, the fists start burning; the body sinks
    and the arms shake harder and harder as the energy builds."""
    keys = [(0.00, G(), None), (0.18, _stance(0.4), "slow"), (0.40, _stance(0.8, 1.5), None), (0.52, _stance(0.9, -2.0), None),
            (0.62, _stance(1.0, 2.5), None), (0.70, _stance(1.0, -3.0), None), (0.80, _stance(1.0, 3.0), None)]
    return Clip("fire_charge", 0.80, keys, delays=SOFT_DELAYS)


def fire_burst():
    """0.00-0.10 both fists swing up past the shoulders, the chest opens; 0.10-0.20 both arms are slammed down and
    forward together, the torso folds over them, the knees drop (explosion at tick 4); hold, then the body comes
    up into a low forward lean, ready to rush."""
    up = _stance(1.0).merged(Pose(Root=J(pitch=8, pos=(0, 0, -0.08)), Torso=J(pitch=6), Chest=J(pitch=8), Head=J(pitch=-12),
                                  Arm_R=J(pitch=150, yaw=-14, roll=-30), Hand_R=J(flex=40),
                                  Arm_L=J(pitch=150, yaw=14, roll=30), Hand_L=J(flex=40)))
    slam = G(Root=J(pitch=-26, pos=(0.0, 0.06, -0.26)), Torso=J(pitch=-12), Chest=J(pitch=-10), Head=J(pitch=-6),
             Shoulder_R=J(pitch=14, yaw=10), Shoulder_L=J(pitch=14, yaw=-10),
             Arm_R=J(pitch=58, yaw=-24, roll=-6), Hand_R=J(flex=16), Arm_L=J(pitch=58, yaw=24, roll=6), Hand_L=J(flex=16),
             Thigh_R=J(pitch=56, yaw=10, roll=-12), Leg_R=J(flex=92), Thigh_L=J(pitch=30, yaw=-8, roll=10), Leg_L=J(flex=70))
    hold = slam.merged(Pose(Root=J(pitch=-24, pos=(0.0, 0.05, -0.25)), Arm_R=J(pitch=54, yaw=-22, roll=-8), Arm_L=J(pitch=54, yaw=22, roll=8)))
    ready = G(Root=J(pitch=-22, pos=(0.0, 0.0, -0.16)), Torso=J(pitch=-6), Chest=J(pitch=-6), Head=J(pitch=-14),
              Arm_R=J(pitch=-30, roll=-16), Hand_R=J(flex=60), Arm_L=J(pitch=-30, roll=16), Hand_L=J(flex=60),
              Thigh_R=J(pitch=50, roll=-6), Leg_R=J(flex=80), Thigh_L=J(pitch=10, roll=6), Leg_L=J(flex=50))
    keys = [(0.00, _stance(1.0), None), (0.10, up, "snap"), (0.20, slam, "snap"), (0.45, hold, None), (0.75, ready, None), (0.90, ready, None)]
    return Clip("fire_burst", 0.90, keys, delays=DELAYS)


def fire_dash():
    """Fire-propelled rush: the body drops low for an instant, then shoots forward almost flat, leaning hard into
    the run, arms swept back with burning fists, back leg driving, front knee up (held for the whole rush)."""
    drop = G(Root=J(pitch=-30, pos=(0.0, 0.0, -0.24)), Torso=J(pitch=-8), Chest=J(pitch=-8), Head=J(pitch=-20),
             Arm_R=J(pitch=-40, roll=-14), Hand_R=J(flex=50), Arm_L=J(pitch=-40, roll=14), Hand_L=J(flex=50),
             Thigh_R=J(pitch=70, roll=-8), Leg_R=J(flex=100), Thigh_L=J(pitch=20, roll=8), Leg_L=J(flex=80))

    def RUSH(k):
        return G(Root=J(pitch=-34 - 3 * k, pos=(0.0, 0.0, -0.16)), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=-30),
                 Shoulder_R=J(pitch=-10), Shoulder_L=J(pitch=-10),
                 Arm_R=J(pitch=-70 - 6 * k, yaw=-8, roll=-18), Hand_R=J(flex=36), Arm_L=J(pitch=-66 + 6 * k, yaw=8, roll=18), Hand_L=J(flex=36),
                 Thigh_R=J(pitch=70 - 6 * k, roll=-6), Leg_R=J(flex=90), Thigh_L=J(pitch=-30 + 6 * k, roll=6), Leg_L=J(flex=40))
    keys = [(0.00, G(Root=J(pitch=-22, pos=(0, 0, -0.16))), None), (0.06, drop, "snap"), (0.14, RUSH(0), "snap"),
            (0.40, RUSH(1), None), (0.70, RUSH(0), None), (1.00, RUSH(1), None), (1.30, RUSH(0), None)]
    return Clip("fire_dash", 1.30, keys, delays=SOFT_DELAYS)


def _compact(k, tremble=0.0):
    """Gathering all the energy: crouched low and compact, leaning forward, knees deep, arms pulled in with the
    fists in front of the chest."""
    return G(Root=J(pitch=-14 - 8 * k, roll=tremble * 0.3, pos=(0.0, 0.02, -0.24 - 0.10 * k)), Torso=J(pitch=-8), Chest=J(pitch=-8 + tremble * 0.5),
             Head=J(pitch=8),
             Shoulder_R=J(pitch=8, yaw=8), Shoulder_L=J(pitch=8, yaw=-8),
             Arm_R=J(pitch=34 + tremble, yaw=-34, roll=-10), Hand_R=J(flex=124), Arm_L=J(pitch=34 - tremble, yaw=34, roll=10), Hand_L=J(flex=124),
             Thigh_R=J(pitch=70 + 12 * k, yaw=12, roll=-14), Leg_R=J(flex=104 + 16 * k), Thigh_L=J(pitch=70 + 12 * k, yaw=-12, roll=14), Leg_L=J(flex=104 + 16 * k))


def fire_final_charge():
    """1.2 s: the body folds into a compact crouch and shakes harder and harder while the fire turns round it."""
    keys = [(0.00, G(Root=J(pitch=-10, pos=(0, 0, -0.10))), None), (0.20, _compact(0.4), "slow")]
    for i, t in enumerate([0.36, 0.48, 0.58, 0.68, 0.77, 0.86, 0.94, 1.02, 1.10, 1.20]):
        k = min(1.0, t / 1.0)
        keys.append((t, _compact(k, (2 + 4 * k) * (1 if i % 2 == 0 else -1)), None))
    return Clip("fire_final_charge", 1.20, keys, delays=SOFT_DELAYS)


def fire_final_release():
    """The whole body bursts open (release at tick 2): legs straighten wide, the chest arches back, the head comes
    up, both arms are flung out and up to the sides; held for a moment in the blast, then back to standing."""
    burst = G(Root=J(pitch=10, pos=(0.0, -0.04, 0.06)), Torso=J(pitch=8), Chest=J(pitch=10), Head=J(pitch=-26),
              Shoulder_R=J(pitch=-6, yaw=-10), Shoulder_L=J(pitch=-6, yaw=10),
              Arm_R=J(pitch=110, yaw=-20, roll=-86), Hand_R=J(flex=6), Arm_L=J(pitch=110, yaw=20, roll=86), Hand_L=J(flex=6),
              Thigh_R=J(pitch=-6, yaw=6, roll=-22), Leg_R=J(flex=6), Thigh_L=J(pitch=-6, yaw=-6, roll=22), Leg_L=J(flex=6))
    hold = burst.merged(Pose(Root=J(pitch=8, pos=(0.0, -0.03, 0.04)), Arm_R=J(pitch=104, yaw=-18, roll=-80), Arm_L=J(pitch=104, yaw=18, roll=80)))
    keys = [(0.00, _compact(1.0), None), (0.10, burst, "snap"), (0.45, hold, None),
            (0.75, G(Root=J(pos=(0, 0, -0.04))), None), (1.00, G(), None)]
    return Clip("fire_final_release", 1.00, keys, delays=DELAYS)


def fire_pillar_react():
    """Target caught in the fire pillar: a jolt, then lifted on its toes and writhing in the flames, arms thrown
    up and flailing, head back, legs kicking (1.8 s, held)."""
    jolt = G(Root=J(pitch=14, pos=(0.0, -0.06, 0.04)), Torso=J(pitch=8), Chest=J(pitch=10), Head=J(pitch=-30),
             Arm_R=J(pitch=60, roll=-60), Hand_R=J(flex=50), Arm_L=J(pitch=60, roll=60), Hand_L=J(flex=50),
             Thigh_R=J(pitch=-10), Leg_R=J(flex=20), Thigh_L=J(pitch=20), Leg_L=J(flex=40))

    def WRITHE(s):
        return G(Root=J(pitch=10, yaw=8 * s, roll=6 * s, pos=(0.0, -0.04, 0.06)), Torso=J(pitch=6, yaw=-6 * s), Chest=J(pitch=10, yaw=-8 * s),
                 Head=J(pitch=-28, yaw=14 * s, roll=10 * s),
                 Arm_R=J(pitch=150 + 14 * s, yaw=-10, roll=-30 - 10 * s), Hand_R=J(flex=60 - 20 * s),
                 Arm_L=J(pitch=150 - 14 * s, yaw=10, roll=30 - 10 * s), Hand_L=J(flex=60 + 20 * s),
                 Thigh_R=J(pitch=20 + 24 * s, roll=-6), Leg_R=J(flex=50 + 20 * s), Thigh_L=J(pitch=20 - 24 * s, roll=6), Leg_L=J(flex=50 - 20 * s))
    keys = [(0.00, G(), None), (0.06, jolt, "snap")]
    for i in range(1, 11):
        keys.append((0.06 + i * 0.17, WRITHE(1 if i % 2 else -1), None))
    return Clip("fire_pillar_react", 0.06 + 10 * 0.17, keys, delays=SOFT_DELAYS, grounded=False)


FIRE = [fire_charge, fire_burst, fire_dash, fire_final_charge, fire_final_release, fire_pillar_react]
