"""0.223: Genos' M1s (original; the user's description): his thrusters throw every blow. Ticks = combat/AkazaM1 (G_*); poses = genos_ik.py -> genos_poses.py.

  - ge_m1_1 (3): the right drawn back, a straight right, the whole side behind it.
  - ge_m1_2 (3): the left, very fast, half a step through, the right arm going back meanwhile.
  - ge_m1_3 (8): the right loaded far behind him, held there while the thrusters light (3.5-6), then he is thrown forward behind it.
  - ge_m1_4 (9): once round to the left, a little off the ground, the right leg thrown out through the target (it leaves at 10).
  - ge_m1_v1..4: whoever they land on, from the blow on. Each clip opens where the one before leaves him at its chain tick."""
from author import Pose, J, Clip
from anims_m1 import RELAXED
from anims_akaza import s
from anims_akaza_combo import reel
from anims_gojo import IDLE, QUICK
from genos_poses import POSES


def _p(name, turns=0, **root):
    p = RELAXED().merged(Pose(**POSES[name]))
    r = dict(p["Root"], **root)
    r["yaw"] = r.get("yaw", 0.0) + 360 * turns
    return p.merged(Pose(Root=r))


def _clip(name, length, keys):
    return Clip(name, s(length), [(s(t), _p(p) if isinstance(p, str) else p, e) for t, p, e in keys], delays=QUICK)


def ge_m1_1():
    return _clip("ge_m1_1", 13, [(0, IDLE(), None), (1.5, "a_load", None), (3, "a_hit", "snap"), (4.6, "a_end", None), (7, "b_load", None), (13, IDLE(), "slow")])


def ge_m1_2():
    return _clip("ge_m1_2", 13, [(0, "b_load", None), (1.4, "b_load", None), (3, "b_hit", "snap"), (4.4, "b_end", None), (7, "c_wind", None), (13, IDLE(), "slow")])


def ge_m1_3():
    return _clip("ge_m1_3", 20, [(0, "c_wind", None), (3.2, "c_hold", None), (6.2, "c_hold", None), (8, "c_hit", "snap"), (10, "c_end", None), (12.5, "d_go", None), (20, IDLE(), "slow")])


def ge_m1_4():
    return _clip("ge_m1_4", 26, [(0, "d_go", None), (2.6, _p("d_back"), None), (5.0, _p("d_side", 1, lift=.10), None), (7.0, _p("d_knee", 1, lift=.17), None), (9, _p("d_hit", 1, lift=.10), "snap"),
                                 (10.4, _p("d_hit", 1, lift=.07), None), (12.4, _p("d_thru", 1, lift=.02), None), (15.5, _p("d_down", 1), None), (20, _p("d_rise", 1), None), (26, IDLE(360), None)])


# ---- the targets
def _victim(name, length, keys):
    guard = reel(0, knees=0.35, arms=(52, 14, 100), step=14)
    return Clip(name, s(length), [(s(t), p, e) for t, p, e in keys] + [(s(length), guard, "slow")], delays=QUICK)


def ge_m1_v1():
    """Straight in the face: the head snapped back, the chest after it."""
    return _victim("ge_m1_v1", 17, [(0, reel(-4, head=-4, knees=.35, arms=(46, 18, 84), step=12), None), (.7, reel(24, turn=-12, head=52, look=-10, knees=.25, arms=(18, 40, 60), step=14), "snap"),
                                    (3, reel(28, turn=-16, head=40, look=-12, knees=.35, arms=(6, 50, 44), step=18), None), (8, reel(-8, turn=-6, head=-4, knees=.5, arms=(36, 26, 76), step=14), None)])


def ge_m1_v2():
    """The left: off its balance, half a turn, a leg lost behind, the arms thrown out to stay up."""
    return _victim("ge_m1_v2", 19, [(0, reel(4, head=6, knees=.35, arms=(34, 28, 70), step=12), None), (.7, reel(14, turn=34, side=-16, head=16, look=40, knees=.35, arms=(24, 40, 40), step=-10), "snap"),
                                    (3.4, reel(20, turn=44, side=-26, head=10, look=34, knees=.6, arms=(50, 74, 24), arms_l=(-20, 60, 30), step=-26), None),
                                    (6.6, reel(-6, turn=24, side=16, head=-2, look=14, knees=.65, arms=(20, 66, 30), arms_l=(30, 74, 24), step=-18), None), (11, reel(-12, turn=8, side=4, head=-6, knees=.5, arms=(40, 26, 70), step=10), None)])


def ge_m1_v3():
    """The loaded right in the chest: folded round the fist, blown back on its heels, down to a crouch."""
    return _victim("ge_m1_v3", 24, [(0, reel(-4, head=0, knees=.35, arms=(40, 20, 70), step=12), None), (.6, reel(-52, turn=-16, head=-14, knees=.4, arms=(66, 26, 20), step=8), "snap"),
                                    (1.8, reel(-60, turn=-18, head=-20, knees=.45, arms=(76, 26, 14), step=8, lift=.05), None), (4.5, reel(16, turn=-12, head=30, knees=.3, arms=(40, 66, 22), step=16, lift=.05), None),
                                    (7.5, reel(-34, turn=-6, head=-10, knees=.85, arms=(14, 50, 34), step=22), None), (15, reel(-30, turn=-4, head=-16, knees=.8, arms=(20, 34, 50), step=20), None)])


def ge_m1_v4():
    """The shin in its left side: bent round it, then thrown off turning, onto its back."""
    fold = reel(-34, turn=-30, side=34, head=-10, look=-34, knees=.4, arms=(50, 50, 24), arms_l=(30, 70, 40), step=10)
    held = reel(-38, turn=-38, side=42, head=-14, look=-40, knees=.45, arms=(56, 60, 16), arms_l=(34, 84, 34), step=12, lift=.04)
    out = reel(-30, turn=-40, side=30, head=-20, look=-30, knees=.3, arms=(70, 60, 14), step=6).merged(Pose(Thigh_R=J(pitch=58, roll=-12), Leg_R=J(flex=26), Thigh_L=J(pitch=40, roll=16), Leg_L=J(flex=40)))
    out = out.merged(Pose(Root=J(pitch=18, yaw=-60, roll=12, lift=.10)))
    air = out.merged(Pose(Root=J(pitch=52, yaw=-30, roll=4, lift=.14)))
    back = reel(10, head=10, knees=.2, arms=(110, 44, 20), step=4).merged(Pose(Root=J(pitch=74, lift=.10), Thigh_R=J(pitch=36, roll=-10), Leg_R=J(flex=38), Thigh_L=J(pitch=20, roll=12), Leg_L=J(flex=54)))
    return Clip("ge_m1_v4", s(24), [(0, reel(-6, knees=.4, arms=(44, 20, 70), step=12), None), (s(.6), fold, "snap"), (s(1.3), held, None), (s(2.4), out, "snap"), (s(4), air, None), (s(6.5), back, None), (s(24), back, None)], delays=QUICK)


# ============================================================================ 0.224: the first ability (combat/GenosRushSystem: the same ticks)
S1_DASH, S1_BLOWS, S1_FIN, S1_LEN = 8, (12, 15, 18, 21, 24, 27, 30), 42, 62
S1_POSES = ("z_l1", "z_r1", "z_l2", "z_r2", "z_l1", "z_r2", "z_l3")
S1_FLIGHT = 40


def ge_s1():
    """Low, the arms behind him (the thrusters light at 4); off at 8; the flurry, left and right in turn (the other arms round him: client/fx/GenosRushFx); the right wound up low while every thruster of that arm gathers; up under the chin (0.226)."""
    k = [(0, IDLE(), None), (3.4, "z_low", None), (6.6, "z_deep", None), (S1_DASH, "z_deep", None), (9.6, "z_dash", "snap"), (10.7, "z_dash", None)]
    k += [(t, p, "snap") for t, p in zip(S1_BLOWS, S1_POSES)]
    # (a blow stays out for an instant before the other arm goes)
    k += [(t + .8, p, None) for t, p in zip(S1_BLOWS, S1_POSES)]
    k += [(34, "u_wind", None), (37, "u_hold", None), (40.2, "u_hold", None), (S1_FIN, "u_hit", "snap"), (43.6, "u_high", None), (49, "u_high", None), (55, "z_rest", None), (S1_LEN, IDLE(), "slow")]
    return _clip("ge_s1", S1_LEN, sorted(k, key=lambda q: q[0]))


def _aloft(k, near=0.0):
    """High up, on its back, arched, the arms and legs trailing below it (near = drawn that much towards him: the kick must land in its side)."""
    return reel(26 + 4 * k, turn=-6 + 10 * k, side=6 * k, head=40 - 8 * k, knees=.2, arms=(-14 + 10 * k, 62, 26), arms_l=(6, 70, 20), step=4).merged(
        Pose(Root=J(pitch=38 + 8 * k - 20 * near, yaw=-8 + 6 * k, lift=.12, pos=(0, near, 0)), Thigh_R=J(pitch=8 + 6 * k, roll=-12), Leg_R=J(flex=44), Thigh_L=J(pitch=-6, roll=14), Leg_L=J(flex=58 - 10 * k)))


# ---- 0.226: the same key again (combat/GenosRiseSystem: the same ticks)
S2_OFF, S2_HIT, S2_LAND, S2_LEN = 10, 19, 33, 42


def ge_s1_more():
    """Down, all the thrusters gathering; off at 10, straight up after it; twice round to the left, the right leg through it at 19; down on his feet at 33."""
    return _clip("ge_s1_more", S2_LEN, [(0, "z_low", None), (4, "z_deep", None), (S2_OFF - 1, "z_deep", None), (S2_OFF + 1.2, "w_fly", "snap"), (13, "w_fly", None), (14.2, "w_back", None), (15.0, _p("w_side", 1), None), (16.2, _p("w_back", 1), None),
                                        (17.1, _p("w_side", 2), None), (18.0, _p("w_knee", 2), None), (S2_HIT, _p("w_hit", 2), "snap"), (23, _p("w_hit", 2), None), (25.2, _p("w_thru", 2), None), (28.5, _p("w_fall", 2), None), (31.5, _p("w_fall", 2), None),
                                        (S2_LAND + .4, _p("w_land", 2), "snap"), (36, _p("w_land", 2), None), (S2_LEN, IDLE(720), "slow")])


def ge_s1_struck():
    """Hanging there on its back; the shin in its side (19): bent round it, thrown down turning."""
    n = S2_HIT
    near = lambda p, y: p.merged(Pose(Root=dict(p["Root"], py=y)))
    fold = reel(-34, turn=-30, side=38, head=-10, look=-34, knees=.4, arms=(50, 50, 24), arms_l=(30, 70, 40), step=10)
    held = reel(-38, turn=-38, side=46, head=-14, look=-40, knees=.45, arms=(56, 60, 16), arms_l=(34, 84, 34), step=12)
    out = reel(-20, turn=-40, side=30, head=-10, look=-30, knees=.3, arms=(100, 60, 14), step=6).merged(Pose(Root=J(pitch=30, yaw=-80, roll=16, lift=.10), Thigh_R=J(pitch=58, roll=-12), Leg_R=J(flex=26), Thigh_L=J(pitch=40, roll=16), Leg_L=J(flex=40)))
    back = reel(10, head=10, knees=.2, arms=(110, 44, 20), step=4).merged(Pose(Root=J(pitch=74, lift=.10), Thigh_R=J(pitch=36, roll=-10), Leg_R=J(flex=38), Thigh_L=J(pitch=20, roll=12), Leg_L=J(flex=54)))
    k = [(0, _aloft(0), None), (9, _aloft(1, .2), None), (n - .6, _aloft(.4, .55), None), (n + .6, near(fold, .42), "snap"), (n + 1.6, near(held, .36), None), (n + 3, out, "snap"), (n + 6, back, None), (n + 40, back, None)]
    return Clip("ge_s1_struck", s(n + 40), [(s(t), p, e) for t, p, e in k], delays=QUICK)


def ge_s1_victim():
    """From the first blow on (its tick 0 = 12): the head and the chest thrown to and fro, never up again in between; sagging as he winds up; lifted off its feet by the last one, up and over on its back (0.226)."""
    # (0.225, the user's video: up on its feet, laid back, the arms flung out, shaken by a blow a tick: back and forth between the big ones)
    def g(i, u):
        s = 1 if i % 2 == 0 else -1
        return reel((20, 12, 24, 14, 18, 26, 16)[i] * u, turn=22 * s * u, side=-9 * s * u, head=(34, 16, 40, 20, 30, 44, 24)[i] * u, look=22 * s * u, knees=.40 + .02 * i, arms=(26, 46 + 10 * u, 34), arms_l=(14, 50 + 12 * u, 38), step=14)
    k = [(0, reel(-4, head=-4, knees=.35, arms=(46, 18, 84), step=12), None)]
    for i in range(len(S1_BLOWS)):
        k += [(3 * i + .6, g(i, 1), "snap"), (3 * i + 1.3, g(i, .45), None), (3 * i + 1.9, g(i, .85), None), (3 * i + 2.5, g(i, .35), None)]
    n = S1_FIN - S1_BLOWS[0]
    k += [(n - 8, reel(-14, turn=16, side=10, head=-20, look=10, knees=.75, arms=(12, 30, 30), step=16), None), (n - 4, reel(-20, turn=4, side=-8, head=-30, knees=.9, arms=(8, 24, 26), step=16), None), (n, reel(-16, turn=0, side=-4, head=-24, knees=.85, arms=(10, 24, 26), step=16), None)]
    fold = reel(30, turn=-8, head=56, knees=.15, arms=(10, 40, 30), step=8, lift=.05)
    out = reel(36, turn=-12, head=60, knees=.1, arms=(-10, 54, 22), step=4).merged(Pose(Thigh_R=J(pitch=-12, roll=-10), Leg_R=J(flex=30), Thigh_L=J(pitch=-4, roll=12), Leg_L=J(flex=46)))
    air = _aloft(0)
    back = reel(10, head=10, knees=.2, arms=(110, 44, 20), step=4).merged(Pose(Root=J(pitch=74, lift=.10), Thigh_R=J(pitch=36, roll=-10), Leg_R=J(flex=38), Thigh_L=J(pitch=20, roll=12), Leg_L=J(flex=54)))
    k += [(n + .6, fold, "snap"), (n + 2.5, out, None), (n + 8, air, None), (n + 14, _aloft(1), None), (n + 21, back, None), (n + S1_FLIGHT, back, None)]
    return Clip("ge_s1_victim", s(n + S1_FLIGHT), [(s(t), p, e) for t, p, e in k], delays=QUICK)


def ge_s1_dead():
    from anims_gojo import _down
    return Clip("ge_s1_dead", s(40), [(0.0, _down(), None), (s(40), _down(), None)])


# ============================================================================ 0.228: the end of his forward dash; the third ability (combat/GenosShotSystem: the same ticks)
def ge_dash_punch():
    """Out of the run (what he runs in is Akaza's dash): the elbow far back, its thrusters light (2), the right driven through (4)."""
    return _clip("ge_dash_punch", 16, [(0, "z_l1", None), (2.4, "z_l1", None), (4, "z_fin", "snap"), (6, "z_thru", None), (9, "z_thru", None), (16, IDLE(), "slow")])


S3_READY, S3_HOLD, S3_AFTER = 24, 40, 24


def ge_s3_charge():
    """The arm out (6), the hand opens on the way (FighterSkin, GenosShotFx.open); the fire gathers in the palm (longer than needed: ge_s3_hold takes over at S3_READY)."""
    return _clip("ge_s3_charge", 40, [(0, IDLE(), None), (2.6, "s_pull", None), (6.4, "s_aim", None), (40, "s_aim", None)])


def ge_s3_hold():
    a = _p("s_aim")
    heavy = a.merged(Pose(Root=dict(a["Root"], pitch=a["Root"].get("pitch", 0) - 1.6, z=a["Root"].get("z", 0))))
    return Clip("ge_s3_hold", s(S3_HOLD), [(0, a, None), (s(S3_HOLD / 2), heavy, None), (s(S3_HOLD), a, None)], loop=True)


def ge_s3():
    """It leaves at 2: the arm thrown up, the whole of him pushed back."""
    return _clip("ge_s3", S3_AFTER, [(0, "s_aim", None), (1.6, "s_aim", None), (3.2, "s_kick", "snap"), (7, "s_kick", None), (14, "s_rest", None), (S3_AFTER, IDLE(), "slow")])


M1S = [ge_dash_punch, ge_s3_charge, ge_s3_hold, ge_s3, ge_m1_1, ge_m1_2, ge_m1_3, ge_m1_4, ge_m1_v1, ge_m1_v2, ge_m1_v3, ge_m1_v4, ge_s1, ge_s1_victim, ge_s1_dead, ge_s1_more, ge_s1_struck]
