"""0.67: Seiran's four M1s, after the user's second reference video (30 frames a second: tick = frame / 1.5 from the
start of each), and what they do to whoever they land on. Ticks and distances = combat/SeiranM1.java, the effects =
client/fx/SrM1Fx.java.
  1 (hit 3)  out of a crouch against the target, side on in a horse stance, the right arm shot out level
  2 (3, 6)   dives in almost flat to the ground: the left low into the legs, the right after it, coming forward
  3 (8)      up off one leg, a flip in the air with the right leg thrown over the top, the heel down on the target
  4 (3, 10, 12, 14, 17)  from a low stance the right into the belly, gathered behind crossed arms, three long blows
             from afar, the last straight right, held, while the target is thrown away (0.140: sr_m1_v5)
Every clip opens where the one before is left (they chain), and ends in his stance."""
from author import Pose, J, Clip
from anims_pose import _arm, _w, P
from anims_seiran import STANCE, COMBO_DELAYS, s
from anims_seiran_combo import _at, _lunge, _horse, _air, reel

LEN1, LEN2, LEN3, LEN4 = 14, 12, 15, 31


def _clip(name, length, keys):
    return Clip(name, s(length), [(s(t), p, e) for t, p, e in keys], delays=COMBO_DELAYS)


def _side(arm_r=-92, yaw=72, lean=0, crouch=0.85, look=-66, **over):
    """Side on in a horse stance, his back to the right, the right arm out level at the target, the left fist drawn
    back at the ribs."""
    return P(_w(crouch=crouch), _arm("L", -34, yaw=0, roll=-52, flex=122)).merged(_horse(50, 40, 80)).merged(Pose(
        Root=J(yaw=yaw, pitch=-3, roll=2 + lean), Torso=J(roll=2 + lean * 0.6, yaw=4), Chest=J(yaw=6, roll=2), Head=J(yaw=look, pitch=2),
        Shoulder_R=J(roll=-8), Arm_R=J(roll=arm_r, pitch=4), Hand_R=J(flex=0))).merged(Pose(**over))


def _raised():
    """Drawn back for the dive: the right fist up behind his head, the left forearm across the face."""
    return P(_w(turn=-38, lean=4, crouch=0.5, shift=0.9), _arm("R", 14, yaw=-34, roll=-96, flex=112), _arm("L", 92, yaw=40, roll=-14, flex=108))


def _spring():
    """Risen on one leg, the chest open, both arms flung up round his head, the left knee drawn up."""
    return P(_w(turn=10, lean=-10, crouch=0.12, rise=0.6), _arm("R", 146, yaw=24, roll=-34, flex=104), _arm("L", 128, yaw=20, roll=-40, flex=110)).merged(Pose(
        Thigh_L=J(pitch=66, yaw=-6, roll=8), Leg_L=J(flex=92), Thigh_R=J(pitch=-8, roll=-6), Leg_R=J(flex=10), Head=J(pitch=-4)))


def _low():
    """Landed in front of the target, sunk low, the left hand out in front, the right drawn to the hip."""
    return P(_w(turn=-46, lean=14, crouch=0.95, shift=0.4), _arm("R", -30, yaw=0, roll=-40, flex=104), _arm("L", 70, yaw=10, roll=-30, flex=60)).merged(_horse(58, 30, 86))


def sr_m1_1():
    coil = P(_w(turn=-44, lean=32, crouch=0.72, fwd=0.04, shift=0.6), _arm("R", 66, yaw=58, roll=-20, flex=132), _arm("L", 46, yaw=26, roll=-16, flex=116))
    out = _side()
    held = _side(arm_r=-90, yaw=68, lean=4, crouch=0.88)
    back = P(_w(turn=22, lean=26, crouch=0.72, shift=-0.2), _arm("R", 40, yaw=18, roll=-20, flex=70), _arm("L", 20, yaw=10, roll=-40, flex=112))
    return _clip("sr_m1_1", LEN1, [(0, STANCE(), None), (1.3, coil, "slow"), (3, out, "snap"), (5.4, held, None), (7.2, back, None), (9, _raised(), None),
                                   (10.4, _raised(), None), (LEN1, STANCE(), "slow")])


def sr_m1_2():
    dive = P(_w(turn=-30, lean=66, crouch=0.95, fwd=0.10), _arm("R", -16, yaw=-20, roll=-84, flex=86), _arm("L", 30, yaw=20, roll=-12, flex=104)).merged(_lunge(88, 98, -46, 10))
    left = P(_w(turn=-44, lean=72, crouch=1.05, fwd=0.26, shift=-0.2), _arm("L", 104, yaw=-30, roll=-8, flex=4, sh=(16, 10)), _arm("R", -48, yaw=-10, roll=-70, flex=50)).merged(_lunge(94, 100, -54, 4)).merged(Pose(Head=J(yaw=30, pitch=44)))
    draw = P(_w(turn=-10, lean=74, crouch=1.05, fwd=0.26), _arm("L", 70, yaw=24, roll=-10, flex=70), _arm("R", 0, yaw=-10, roll=-56, flex=118)).merged(_lunge(94, 100, -54, 6)).merged(Pose(Head=J(pitch=44)))
    right = P(_w(turn=48, lean=70, crouch=1.08, fwd=0.36), _arm("R", 102, yaw=-34, roll=-4, flex=2, sh=(16, 10)), _arm("L", -40, yaw=-8, roll=-60, flex=60)).merged(_lunge(94, 100, -56, 4)).merged(Pose(Head=J(yaw=-30, pitch=44)))
    sweep = P(_w(turn=58, lean=52, crouch=0.95, fwd=0.28), _arm("R", 110, yaw=36, roll=-10, flex=34, sh=(16, 20)), _arm("L", -30, yaw=-8, roll=-66, flex=60)).merged(_lunge(84, 96, -46, 14))
    return _clip("sr_m1_2", LEN2, [(0, _raised(), None), (1.4, dive, "slow"), (3, left, "snap"), (4.5, draw, None), (6, right, "snap"), (7.1, sweep, None),
                                   (9, _spring(), None), (LEN2, STANCE(), "slow")])


def sr_m1_3():
    knee = _air(6, 0.35, pitch=-4, Torso=J(pitch=-6), Head=J(pitch=-4), Arm_R=J(pitch=-30, roll=-50), Hand_R=J(flex=60), Arm_L=J(pitch=96, yaw=-30, roll=10), Hand_L=J(flex=70),
                Thigh_R=J(pitch=86, roll=-6), Leg_R=J(flex=96), Thigh_L=J(pitch=-6, roll=6), Leg_L=J(flex=22))
    tuck = _air(-34, 1.0, pitch=10, Torso=J(pitch=4, yaw=-10), Chest=J(yaw=-14), Head=J(yaw=34, pitch=-4), Arm_R=J(pitch=10, yaw=0, roll=-78), Hand_R=J(flex=30), Arm_L=J(pitch=84, yaw=-6, roll=10),
                Hand_L=J(flex=24), Thigh_R=J(pitch=78, roll=-14), Leg_R=J(flex=104), Thigh_L=J(pitch=88, roll=12), Leg_L=J(flex=110))
    # the chest goes over forward, the left shin folded under him, the right leg thrown up behind
    over = _air(0, 1.42, pitch=-62, Torso=J(pitch=-16), Chest=J(pitch=-10), Head=J(pitch=30), Arm_R=J(pitch=-10, roll=-96), Hand_R=J(flex=46), Arm_L=J(pitch=36, roll=30), Hand_L=J(flex=40),
                Thigh_R=J(pitch=-48, roll=-10), Leg_R=J(flex=66), Thigh_L=J(pitch=84, roll=6), Leg_L=J(flex=112))
    up = _air(0, 1.50, pitch=-118, Torso=J(pitch=-14), Chest=J(pitch=-8), Head=J(pitch=26), Arm_R=J(pitch=20, roll=-92), Hand_R=J(flex=50), Arm_L=J(pitch=46, roll=40), Hand_L=J(flex=40),
              Thigh_R=J(pitch=-52, roll=-8), Leg_R=J(flex=6), Thigh_L=J(pitch=96, roll=6), Leg_L=J(flex=116))
    top = _air(0, 1.22, pitch=-206, Torso=J(pitch=-12), Chest=J(pitch=-6), Head=J(pitch=20), Arm_R=J(pitch=30, roll=-88), Hand_R=J(flex=40), Arm_L=J(pitch=50, roll=56), Hand_L=J(flex=36),
               Thigh_R=J(pitch=-26, roll=-6), Leg_R=J(flex=0), Thigh_L=J(pitch=98, roll=6), Leg_L=J(flex=112))
    chop = _air(0, 0.30, pitch=-334, Torso=J(pitch=-14), Chest=J(pitch=-12), Head=J(pitch=10), Arm_R=J(pitch=-24, roll=-64), Hand_R=J(flex=84), Arm_L=J(pitch=20, roll=62), Hand_L=J(flex=40),
                Thigh_R=J(pitch=86, roll=-4), Leg_R=J(flex=0), Thigh_L=J(pitch=-4, roll=8), Leg_L=J(flex=42))
    # hunched over on the leg that came down, the other trailing, the left hand hanging
    land = _at(P(_w(turn=34, lean=42, crouch=0.42, fwd=0.02), _arm("R", -40, yaw=-6, roll=-52, flex=104), _arm("L", 44, yaw=10, roll=-8, flex=10)).merged(Pose(
        Thigh_R=J(pitch=50, roll=-4), Leg_R=J(flex=44), Thigh_L=J(pitch=-34, roll=8), Leg_L=J(flex=58))), 0, pitch=-360 - 20, lift=0.0)
    low = _at(_low(), 0, pitch=-360 + _low()["Root"]["pitch"], lift=0.0)
    end = STANCE()
    return _clip("sr_m1_3", LEN3, [(0, _spring(), None), (1.8, knee, None), (3.4, tuck, None), (4.8, over, None), (5.9, up, None), (6.9, top, None), (8, chop, "snap"),
                                   (9.3, land, None), (10.8, land, None), (12.2, low, None), (LEN3, _at(end, 0, pitch=-360 + end["Root"]["pitch"], lift=0.0), "slow")])


def _far(side, lean=20, lift=0.0):
    """A long blow from a deep lunge, the other elbow drawn high like an archer's."""
    other = "L" if side == "R" else "R"
    turn = 46 if side == "R" else -46
    return P(_w(turn=turn, lean=lean, crouch=0.78, fwd=0.30), _arm(side, 90 + lift, yaw=-50, roll=-4, flex=0, sh=(10, 8)), _arm(other, 24, yaw=-34, roll=-82, flex=128)).merged(_lunge(72, 84, -46, 8))


def sr_m1_4():
    sink = P(_w(turn=-52, lean=34, crouch=1.0, fwd=0.10, shift=0.4), _arm("R", -62, yaw=-14, roll=-46, flex=40), _arm("L", 74, yaw=40, roll=-10, flex=112)).merged(_horse(66, 30, 94))
    belly = P(_w(turn=46, lean=40, crouch=0.92, fwd=0.30), _arm("R", 84, yaw=-26, roll=-10, flex=24, sh=(14, 12)), _arm("L", -40, yaw=-12, roll=-74, flex=40)).merged(_lunge(82, 94, -46, 10))
    # he stays under it, the left arm flung up behind him, the right forearm back in front of his face
    under = P(_w(turn=34, lean=46, crouch=0.95, fwd=0.26), _arm("R", 92, yaw=44, roll=-14, flex=124), _arm("L", -34, yaw=-30, roll=-108, flex=26)).merged(_lunge(84, 96, -48, 8))
    gather = P(_w(turn=8, lean=44, crouch=0.95, fwd=0.20), _arm("R", 112, yaw=52, roll=-14, flex=118), _arm("L", 108, yaw=50, roll=-12, flex=122)).merged(_lunge(82, 94, -46, 10)).merged(Pose(Head=J(pitch=2)))
    between = P(_w(turn=-8, lean=20, crouch=0.8, fwd=0.24), _arm("R", 34, yaw=-24, roll=-64, flex=124), _arm("L", 50, yaw=-10, roll=-50, flex=112)).merged(_lunge(72, 84, -44, 10))
    load = P(_w(turn=-58, lean=16, crouch=0.85, fwd=0.14, shift=0.6), _arm("R", 4, yaw=-30, roll=-84, flex=128), _arm("L", 88, yaw=20, roll=-10, flex=40)).merged(_lunge(58, 72, -34, 24))
    last = P(_w(turn=56, lean=16, crouch=0.72, fwd=0.34, shift=-0.6), _arm("R", 92, yaw=-60, roll=-2, flex=0, sh=(10, 8)), _arm("L", 14, yaw=-26, roll=-58, flex=126)).merged(_lunge(70, 82, -46, 4))
    held = P(_w(turn=54, lean=20, crouch=0.78, fwd=0.34, shift=-0.6), _arm("R", 92, yaw=-58, roll=-2, flex=0, sh=(10, 8)), _arm("L", 10, yaw=-24, roll=-56, flex=124)).merged(_lunge(74, 86, -50, 4))
    return _clip("sr_m1_4", LEN4, [(0, _low(), None), (1.5, sink, "slow"), (3, belly, "snap"), (4.4, under, None), (6.6, under, None), (8.9, gather, None),
                                   (10, _far("L", 24), "snap"), (11, between, None), (12, _far("R", 20, 4), "snap"), (13, between, None), (14, _far("L", 20, -4), "snap"),
                                   (15.8, load, None), (17, last, "snap"), (20, held, None), (26, held, None), (LEN4, STANCE(), "slow")])


# ============================================================================ the target: from the first hit of each
def _victim(name, length, keys):
    guard = reel(0, knees=0.35, arms=(52, 14, 100), step=14)
    return _clip(name, length, [(t, p, e) for t, p, e in keys] + [(length, guard, "slow")])


def sr_m1_v1():
    """Doubled up on the fist, then straightened out, the head thrown back and the arms wide."""
    return _victim("sr_m1_v1", 17, [
        (0, reel(-40, head=-10, knees=0.4, arms=(40, 20, 50), step=10), None),
        (0.6, reel(-84, head=-18, knees=0.5, arms=(74, 20, 16), step=10), "snap"), (3, reel(-70, head=-10, knees=0.5, arms=(66, 34, 20), step=10), None),
        (4.8, reel(34, head=52, knees=0.25, arms=(-6, 66, 28), step=14), None), (7.5, reel(40, head=56, knees=0.28, arms=(-10, 78, 18), step=14), None),
        (11, reel(24, head=30, knees=0.35, arms=(10, 50, 40), step=14), None)])


def sr_m1_v2():
    """The legs struck from under it, then thrown back, still on its feet; it folds forward over them."""
    return _victim("sr_m1_v2", 18, [
        (0, reel(30, head=40, knees=0.3, arms=(-4, 66, 26), step=12), None),
        (0.7, reel(-34, turn=10, head=24, knees=0.75, arms=(30, 76, 16), step=-18), "snap"), (2.2, reel(-40, turn=8, head=20, knees=0.6, arms=(44, 70, 20), step=-10), None),
        (3.2, reel(-30, turn=-14, side=-10, head=10, knees=0.5, arms=(60, 60, 14), step=26), "snap"), (4.6, reel(28, turn=-12, head=-8, knees=0.2, arms=(30, 70, 20), step=26), None),
        (6.4, reel(30, turn=-8, head=-6, knees=0.25, arms=(24, 62, 26), step=20), None), (8.6, reel(-56, head=-4, knees=0.65, arms=(50, 30, 50), step=10), None),
        (11, reel(-66, head=6, knees=0.6, arms=(44, 26, 76), step=12), None), (13.5, reel(-54, head=2, knees=0.55, arms=(44, 26, 80), step=14), None)])


def sr_m1_v3():
    """The heel comes down on it: bent double, staggering."""
    return _victim("sr_m1_v3", 18, [
        (0, reel(-50, head=0, knees=0.5, arms=(40, 26, 70), step=12), None),
        (0.6, reel(-104, head=-34, knees=0.85, arms=(60, 34, 20), step=10), "snap"), (2.2, reel(-112, head=-22, knees=0.6, arms=(40, 20, 30), step=22), None),
        (5, reel(-108, head=-10, knees=0.5, arms=(34, 16, 34), step=26), None), (8, reel(-100, head=-4, knees=0.5, arms=(36, 18, 40), step=20), None),
        (12, reel(-60, head=4, knees=0.5, arms=(44, 18, 70), step=14), None)])


def sr_m1_v4():
    """Lifted off its feet by the one in the belly, rocked by the long ones, doubled up and blown away by the last:
    it slides back bent over, is thrown upright, staggers and finds its feet."""
    return _victim("sr_m1_v4", 34, [
        (0, reel(-90, head=-6, knees=0.5, arms=(50, 24, 30), step=10), None),
        (0.6, reel(-108, head=-16, knees=0.4, arms=(84, 20, 10), step=6, lift=0.10), "snap"), (2.2, reel(-112, head=-8, knees=0.3, arms=(90, 26, 14), step=10, lift=0.34), None),
        (4, reel(-64, head=10, knees=0.35, arms=(70, 34, 20), step=14, lift=0.26), None), (6, reel(30, head=30, knees=0.4, arms=(30, 40, 40), step=20, lift=0.04), None),
        (7, reel(44, turn=20, side=14, head=34, look=20, knees=0.3, arms=(20, 60, 24), step=20), "snap"), (8, reel(16, turn=8, head=14, knees=0.4, arms=(30, 50, 40), step=20), None),
        (9, reel(46, turn=-22, side=-16, head=38, look=-24, knees=0.3, arms=(10, 66, 24), step=20), "snap"), (10, reel(14, turn=-8, head=12, knees=0.4, arms=(30, 50, 40), step=20), None),
        (11, reel(48, turn=18, side=12, head=40, look=18, knees=0.3, arms=(8, 70, 20), step=20), "snap"), (12.6, reel(-20, head=0, knees=0.45, arms=(40, 56, 30), step=18), None),
        (14, reel(-70, head=-16, knees=0.5, arms=(80, 30, 10), step=14), None),
        (14.7, reel(-106, head=-20, knees=0.6, arms=(92, 26, 8), step=16, lift=0.12), "snap"), (17, reel(-104, head=-8, knees=0.7, arms=(70, 30, 20), step=22, lift=0.04), None),
        (19.4, reel(-30, head=20, knees=0.55, arms=(60, 36, 30), step=22), None), (21.6, reel(50, head=56, knees=0.4, arms=(16, 34, 50), step=20), None),
        (25, reel(40, head=44, knees=0.35, arms=(14, 30, 60), step=-16), None), (29, reel(8, head=6, knees=0.4, arms=(40, 22, 84), step=18), None)])


def sr_m1_v5():
    """0.140: the last straight right of the fourth: doubled up on the fist, then off backwards through the air, flat on
    its back, arms and legs trailing; the fall is Epic Fight's / KNOCKDOWN_FALL where it lands."""
    fold = reel(-96, head=-18, knees=0.55, arms=(92, 26, 8), step=14, lift=0.06)
    out = reel(-58, turn=6, head=-26, knees=0.3, arms=(96, 18, 6), step=4).merged(Pose(
        Thigh_R=J(pitch=70, roll=-8), Leg_R=J(flex=14), Thigh_L=J(pitch=58, roll=8), Leg_L=J(flex=26)))
    air = out.merged(Pose(Root=dict(out["Root"], pitch=30, lift=0.14)))
    back = reel(14, head=16, knees=0.2, arms=(104, 48, 16), step=4).merged(Pose(
        Root=J(pitch=74, lift=0.10), Thigh_R=J(pitch=26, roll=-10), Leg_R=J(flex=44), Thigh_L=J(pitch=38, roll=10), Leg_L=J(flex=30)))
    return _clip("sr_m1_v5", 24, [(0, reel(-40, head=0, knees=0.45, arms=(60, 30, 20), step=14), None), (0.6, fold, "snap"), (1.2, fold, None),
                                  (2.4, out, "snap"), (3.8, air, None), (6.2, back, None), (24, back, None)])


M1S = [sr_m1_1, sr_m1_2, sr_m1_3, sr_m1_4, sr_m1_v1, sr_m1_v2, sr_m1_v3, sr_m1_v4, sr_m1_v5]
