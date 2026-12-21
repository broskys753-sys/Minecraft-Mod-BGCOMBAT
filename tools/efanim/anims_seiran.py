import math
"""Seiran: a bare-handed fighter (original character): his stance and the dash punch. His M1s are in
anims_seiran_m1.py, ability 1 in anims_seiran_combo.py, ability 2 in anims_seiran_rush.py."""
from author import Pose, J, Clip
from anims_m1 import RELAXED
from anims_pose import _arm, _w, P, REAL_DELAYS


def s(t):
    return t / 20.0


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


SEIRAN = [sr_transform, sr_sheathe]  # his M1s: anims_seiran_m1.py (0.67)


# ============================================================================ ability 1 (Z): anims_seiran_combo.py
# (0.66), ability 2 (X): anims_seiran_rush.py (0.68). Here: what they share.
FAST_DELAYS = {"Root": 0.0, "Torso": 0.008, "Chest": 0.015, "Head": 0.01, "Shoulder_R": 0.018, "Shoulder_L": 0.018,
               "Arm_R": 0.02, "Arm_L": 0.02, "Hand_R": 0.028, "Hand_L": 0.028}


BARRAGE_DELAYS = {"Root": 0.0, "Torso": 0.005, "Chest": 0.008, "Head": 0.008, "Shoulder_R": 0.006, "Shoulder_L": 0.006,
                  "Arm_R": 0.006, "Arm_L": 0.006, "Hand_R": 0.008, "Hand_L": 0.008}  # small lags: the arms reach full stretch


# 0.65: ability 1 - the hips lead, the fist arrives last (under a tick: with the comets and the flash, at P + 1)
COMBO_DELAYS = {"Root": 0.0, "Torso": 0.010, "Chest": 0.020, "Head": 0.012, "Shoulder_R": 0.026, "Shoulder_L": 0.026,
                "Arm_R": 0.032, "Arm_L": 0.032, "Hand_R": 0.040, "Hand_L": 0.040}


def sr_dash_punch():
    """0.57: the forward dash run into a target: still leaning from the run, the right fist drawn back, then a long
    straight right driven into it (the blast at 5), held a moment, back on guard by 16."""
    draw = P(_w(turn=-30, lean=18, crouch=0.5, fwd=0.2, shift=0.6), _arm("R", -24, yaw=0, roll=-30, flex=116), _arm("L", 70, yaw=14, roll=-10, flex=60))
    hit = P(_w(turn=36, lean=18, crouch=0.55, fwd=0.34, shift=-0.9), _arm("R", 90, yaw=8, roll=-2, flex=0, sh=(10, 10)), _arm("L", -10, yaw=0, roll=-30, flex=112)).merged(
        Pose(Thigh_L=J(pitch=56, yaw=-8, roll=8), Leg_L=J(flex=70), Thigh_R=J(pitch=-30, yaw=8, roll=-6), Leg_R=J(flex=10)))
    keys = [(0.0, draw, None), (s(2.5), draw, None), (s(4), hit, "snap"), (s(8), hit, None), (s(16), STANCE(), "slow")]
    return Clip("sr_dash_punch", s(16), keys, delays=FAST_DELAYS)


SEIRAN += [sr_dash_punch]
