"""Seiran: a bare-handed fighter (original character). His M1s follow the moves of the user's reference video
(timed from it: video seconds x 20 = ticks): 1 a coiled straight right punch (a blue burst and rings of force),
2 a drop and a right fist hammered into the ground, 3 a spring up into a forward flip ending in a heel driven down,
4 a spinning hook, a flurry of alternating punches and a last straight right (the finisher).
The hits and the effects use the same tick numbers (combat/SeiranM1.java, client/fx/SeiranFx.java)."""
from author import Pose, J, Clip
from anims_m1 import RELAXED
from anims_kryos import _st, _arm, _w, P, REAL_DELAYS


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
def sr_m1_1():
    coil = P(_w(turn=-36, lean=4, crouch=0.52, shift=0.7), _arm("R", -18, yaw=0, roll=-28, flex=112), _arm("L", 72, yaw=12, roll=-10, flex=40))
    punch = P(_w(turn=30, lean=14, crouch=0.45, fwd=0.25, shift=-0.8), _arm("R", 90, yaw=8, roll=-4, flex=2, sh=(8, 10)), _arm("L", -10, yaw=0, roll=-26, flex=112))
    held = P(_w(turn=26, lean=14, crouch=0.47, fwd=0.24, shift=-0.8), _arm("R", 86, yaw=10, roll=-6, flex=8, sh=(6, 8)), _arm("L", -6, yaw=0, roll=-26, flex=110))
    sink = P(_w(turn=6, lean=18, crouch=0.62, fwd=0.12), _arm("R", 132, yaw=-10, roll=-30, flex=120), _arm("L", 40, yaw=10, roll=-14, flex=90))
    keys = [(0.0, STANCE(), None), (s(2), coil, "slow"), (s(3.5), punch, "snap"), (s(6), held, None), (s(9), sink, None),
            (s(13), STANCE(), "slow")]
    return Clip("sr_m1_1", s(13), keys, delays=REAL_DELAYS)


# ---- 2 (video 0.83-1.23): the right fist raised high as he drops, then the whole body folds down and the fist is
# hammered into the ground ahead (hit 4.5), the left hand down on the ground; stays low; comes up.
def sr_m1_2():
    raise_ = P(_w(turn=-10, lean=22, crouch=0.75), _arm("R", 166, yaw=-10, roll=-30, flex=60, sh=(-12, 0)), _arm("L", 40, yaw=10, roll=-14, flex=70))
    smash = P(_w(turn=6, lean=70, crouch=1.0, fwd=0.35), _arm("R", 26, yaw=6, roll=-6, flex=4), _arm("L", 30, yaw=4, roll=-30, flex=50)).merged(Pose(Head=J(pitch=10)))
    low = P(_w(turn=4, lean=62, crouch=1.0, fwd=0.33), _arm("R", 22, yaw=6, roll=-8, flex=14), _arm("L", 26, yaw=4, roll=-30, flex=54)).merged(Pose(Head=J(pitch=10)))
    keys = [(0.0, STANCE(), None), (s(2.5), raise_, "slow"), (s(4.5), smash, "snap"), (s(8), low, None), (s(13), STANCE(), "slow")]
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
