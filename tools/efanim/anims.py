"""All BGBlades player animations, authored for the Epic Fight biped armature.

Timings follow the combat config defaults (20 ticks/s): the IMPACT pose of every attack is reached on the
first active tick (M1 startup 3/3/4/5 ticks = 0.15/0.15/0.20/0.25 s). Overlapping action: hips lead,
then waist, chest, shoulder, upper arm, forearm and fist (DELAYS below), so the impact key of the hips is
placed a little before the active tick and the fist lands on it.
"""
from author import Pose, J, Clip
import anims_m1
import anims_limbs
import anims_akaza
import anims_akaza_combo
import anims_akaza_after
import anims_akaza_m1
import anims_akaza_rush
import anims_akaza_dragon
import anims_akaza_air
import anims_akaza_ult
import anims_akaza_claws
import anims_akaza_ruin
import anims_akaza_legs
import anims_akaza_nova
import anims_akaza_compass
import anims_gojo
import anims_igris
import anims_igris_m1
import anims_muichiro_m1
import anims_genos_m1
import anims_genos_grab
import anims_genos_hurl
import anims_genos_kick
from anims_base import GUARD, GUARD_UPPER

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
# =========================================================================== aerial
# =========================================================================== dashes (0.30 s dash + settle)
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


ALL = (anims_akaza.AKAZA + anims_akaza_combo.COMBO + anims_akaza_after.AFTER + anims_akaza_m1.M1S + anims_akaza_rush.RUSH2 + anims_akaza_compass.COMPASS
       + anims_akaza_dragon.DRAGON + anims_akaza_air.AIR + anims_akaza_ult.ULT + anims_akaza_claws.CLAWS + anims_akaza_ruin.RUIN + anims_akaza_legs.LEGS + anims_akaza_nova.NOVA_CLIPS + anims_limbs.LIMBS + anims_m1.DASHES + [anims_m1.blast_flying] + anims_m1.STUNS + anims_gojo.GOJO + anims_igris_m1.M1S + anims_muichiro_m1.M1S + anims_genos_m1.M1S + anims_genos_grab.GRAB + anims_genos_hurl.HURLS + anims_genos_kick.KICKS) + [
       block_start, block_hold, block_impact, guard_break,  # block: the v0.3.0 one (anims.py), as asked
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


LOCOMOTION = [bg_idle, bg_walk, bg_run] + anims_igris.IGRIS
