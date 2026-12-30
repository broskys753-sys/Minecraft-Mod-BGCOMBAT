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
S1_DASH, S1_BLOWS, S1_FIN, S1_LEN = 10, tuple(range(14, 39, 3)), 52, 74  # (0.230: slower)
S1_POSES = ("e_l1", "e_r1", "e_l2", "e_r2", "e_l1", "e_r1", "e_l2", "e_r2", "e_l1")
S1_FLIGHT = 10


def ge_s1():
    """Low, the arms behind him (the thrusters light at 4); off at 8; the flurry, left and right in turn (the other arms round him: client/fx/GenosRushFx); the right wound up while every thruster of that arm gathers; straight through (nobody there: the rest of it; else ge_s1_blaze takes over at S1_FIN)."""
    k = [(0, IDLE(), None), (4.4, "z_low", None), (8.4, "z_deep", None), (S1_DASH, "z_deep", None), (11.7, "z_dash", "snap"), (12.7, "z_dash", None)]
    # (0.246: one arm drives the other back: no blow stands still, both pass each other close by his ribs)
    for i, (t, p) in enumerate(zip(S1_BLOWS, S1_POSES)):
        if i: k.append((t - 1.3, "e_m" if i % 2 else "e_n", "linear"))
        k += [(t, p, "snap"), (t + .5, p, None)]
    k += [(43, "e_wind", None), (46.6, "e_hold", None), (50.2, "e_hold", None), (S1_FIN, "e_fin", "snap"), (54.7, "e_thru", None), (60, "e_thru", None), (66, "z_rest", None), (S1_LEN, IDLE(), "slow")]
    return _clip("ge_s1", S1_LEN, sorted(k, key=lambda q: q[0]))


# ---- 0.229: what follows the last punch by itself (combat/GenosBlazeSystem: the same ticks, 0 = the punch lands)
# (0.232: nothing in between any more: no way round it, no kick; ticks: he gathers till PUSH)
S2_PUSH, S2_STOP, S2_FIRE, S2_LAST, S2_DOWN, S2_LEN = 26, 33, 40, 50, 57, 76


def mix(a, b, u):
    """Between two poses (joint by joint: they have to be near each other)."""
    out = {}
    for j in set(a) | set(b):
        p, q = a.get(j, {}), b.get(j, {})
        out[j] = {c: (1 - u) * p.get(c, 0.0) + u * q.get(c, 0.0) for c in set(p) | set(q)}
    return Pose(**out)


def ge_s1_blaze():
    """Through with the punch; low, both arms behind him, lower and lower while they gather; off after it; stopped short, both hands together, the flame; the arms down, smoking."""
    k = [(0, "e_fin", None), (2.8, "e_thru", None), (6, "e_thru", None), (12, "z_low", None), (S2_PUSH - 7, "z_low", None), (S2_PUSH - 1.6, "z_deep", None), (S2_PUSH, "z_deep", None), (S2_PUSH + 1.6, "z_dash", "snap"), (S2_STOP - 1.2, "z_dash", None),
         (S2_STOP + 1.2, "q_brake", None), (S2_FIRE - 2.4, "q_join", None), (S2_FIRE - .5, "q_join", None)]
    # (one blast: thrown back by it, the hands up a little, down again)
    k += [(S2_FIRE + .7, "q_blast", "snap"), (S2_FIRE + 2.6, "q_brake", None), (S2_FIRE + 5, "q_blast", None), (S2_LAST, "q_blast", None), (S2_LAST + 8, "q_after", None), (S2_LAST + 14, "q_after", None), (S2_LEN, IDLE(), "slow")]
    return _clip("ge_s1_blaze", S2_LEN, k)


def _back():
    """On its back, still in the air a hand's breadth."""
    return reel(10, head=10, knees=.2, arms=(110, 44, 20), step=4).merged(Pose(Root=J(pitch=74, lift=.10), Thigh_R=J(pitch=36, roll=-10), Leg_R=J(flex=38), Thigh_L=J(pitch=20, roll=12), Leg_L=J(flex=54)))


def _hit(thrown):
    """Folded round the punch and gone, down on its feet, sliding; swaying there, doubled up. thrown = till this tick."""
    k = [(0, reel(-16, turn=0, side=-4, head=-24, knees=.85, arms=(10, 24, 26), step=16), None), (.6, reel(-62, turn=-10, head=-24, knees=.35, arms=(84, 24, 12), step=6, lift=.08), "snap"),
         (2, reel(-58, turn=-14, head=-30, knees=.1, arms=(92, 26, 8), step=4).merged(Pose(Thigh_R=J(pitch=70, roll=-10), Leg_R=J(flex=16), Thigh_L=J(pitch=58, roll=12), Leg_L=J(flex=24), Root=J(pitch=10, lift=.10))), None),
         (7, reel(-20, turn=-8, head=-10, knees=.8, arms=(40, 60, 24), step=22), None), (11, reel(-40, turn=-4, head=-20, knees=.95, arms=(16, 44, 34), step=22), None),
         (16, reel(-26, turn=8, side=8, head=-12, look=10, knees=.8, arms=(16, 30, 40), step=20), None), (21, reel(-32, turn=-8, side=-8, head=-18, look=-10, knees=.85, arms=(12, 28, 44), step=18), None), (28, reel(-24, turn=8, side=8, head=-12, look=8, knees=.8, arms=(14, 28, 42), step=20), None)]
    return [q for q in k if q[0] <= thrown]


def _out():
    """Torn off its feet."""
    return reel(-40, turn=-8, head=20, knees=.1, arms=(120, 40, 14), step=6).merged(Pose(Thigh_R=J(pitch=64, roll=-14), Leg_R=J(flex=20), Thigh_L=J(pitch=50, roll=16), Leg_L=J(flex=30), Root=J(pitch=26, lift=.16)))


def ge_s1_blazed():
    """The punch (_hit); the head up as he comes, the arms before its face as the hands open; the flame: torn off its feet, on its back."""
    k = _hit(99) + [(S2_STOP - .5, reel(-28, turn=0, head=-10, knees=.9, arms=(16, 34, 44), step=20), None), (S2_FIRE - 1, reel(12, turn=0, head=10, knees=.6, arms=(74, 10, 84), step=18), None), (S2_FIRE + .4, reel(14, turn=0, head=12, knees=.6, arms=(78, 8, 88), step=18), None)]
    out = _out()
    k += [(S2_FIRE + 1.8, out, "snap"), (S2_FIRE + 6, out.merged(Pose(Root=J(pitch=46, yaw=-16, roll=8, lift=.18))), None), (S2_DOWN - 6, out.merged(Pose(Root=J(pitch=60, yaw=10, roll=-6, lift=.16))), None), (S2_DOWN, _back(), None), (S2_DOWN + 60, _back(), None)]
    return Clip("ge_s1_blazed", s(S2_DOWN + 60), [(s(t), p, e) for t, p, e in k], delays=QUICK)


def ge_s1_victim():
    """From the first blow on (its tick 0 = 12): the head and the chest thrown to and fro, never up again in between; sagging as he winds up (from the last one on: ge_s1_blazed)."""
    # (0.225, the user's video: up on its feet, laid back, the arms flung out, shaken by a blow a tick: back and forth between the big ones)
    def g(i, u):
        s = 1 if i % 2 == 0 else -1  # (0.246: nine of them, three ticks apart)
        return reel((18, 12, 24, 14, 20, 12, 26, 16, 22)[i] * u, turn=22 * s * u, side=-9 * s * u, head=(30, 18, 38, 20, 32, 18, 42, 24, 36)[i] * u, look=22 * s * u, knees=.40 + .015 * i, arms=(26, 46 + 10 * u, 34), arms_l=(14, 50 + 12 * u, 38), step=14)
    k = [(0, reel(-4, head=-4, knees=.35, arms=(46, 18, 84), step=12), None)]
    for i in range(len(S1_BLOWS)):
        k += [(3 * i + .6, g(i, 1), "snap"), (3 * i + 2.4, g(i, .40), None)]
    n = S1_FIN - S1_BLOWS[0]
    k += [(n - 8, reel(-14, turn=16, side=10, head=-20, look=10, knees=.75, arms=(12, 30, 30), step=16), None), (n - 4, reel(-20, turn=4, side=-8, head=-30, knees=.9, arms=(8, 24, 26), step=16), None), (n, reel(-16, turn=0, side=-4, head=-24, knees=.85, arms=(10, 24, 26), step=16), None)]
    k.append((n + S1_FLIGHT, k[-1][1], None))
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


# ============================================================================ 0.230: the fourth ability (combat/GenosDropSystem: the same ticks)
S4_OFF, S4_TOP, S4_DIVE, S4_SLAM, S4_LEN = 8, 20, 36, 43, 68


def ge_s4():
    """Down low; shot up, the arms along him; 0.231: once round himself to the left on the way, leaning back the way he drifts; hanging there, the right knee drawn up, looking down at it; down on it, the right leg out ahead of him; on the ground, deep; up."""
    return _clip("ge_s4", S4_LEN, [(0, IDLE(), None), (4, "z_low", None), (7, "k_low", None), (S4_OFF, "k_low", None), (S4_OFF + 1.4, _p("k_rise", .06), "snap"), (S4_OFF + 5.5, _p("k_spin", .50), None), (S4_TOP - 1.6, _p("k_spin", .90), None), (S4_TOP + 2, _p("k_top", 1), None), (S4_DIVE - 2.4, _p("k_top", 1), None), (S4_DIVE - .4, _p("k_load", 1), None),
                                   (S4_DIVE + 1.4, _p("k_dive", 1), "snap"), (S4_SLAM - .2, _p("k_dive", 1), None), (S4_SLAM + .9, _p("k_land", 1), "snap"), (S4_SLAM + 12, _p("k_land", 1), None), (S4_LEN, IDLE(360), "slow")])


# ============================================================================ 0.233: his second, pressed in the air (combat/GenosFlySystem: the same ticks)
FLY_UP, FLY_FIRE, FLY_LET = 10, 9, 18


def ge_fly_off():
    """Off, straight up; laid forward more and more (ge_fly takes over at UP + 2; longer than needed)."""
    return _clip("ge_fly_off", 24, [(0, "k_low", None), (1.6, _p("k_rise", 0), "snap"), (6, _p("k_rise", 0), None), (FLY_UP + 2, "f_fly", None), (24, "f_fly", None)])


def ge_fly():
    return Clip("ge_fly", s(40), [(0, _p("f_fly"), None), (s(20), _p("f_fly2"), None), (s(40), _p("f_fly"), None)], loop=True)


def ge_fly_idle():
    """0.246: nothing asked of him: he hangs there, rising and sinking a little, now this knee higher, now that."""
    a, b = (lambda up: _p("f_idle", lift=up)), (lambda up: _p("f_idle2", lift=up))
    return Clip("ge_fly_idle", s(56), [(0, a(0), None), (s(14), mix(a(.05), b(.05), .5), None), (s(28), b(0), None), (s(42), mix(a(-.05), b(-.05), .5), None), (s(56), a(0), None)], loop=True)


def ge_fly_dart():
    """0.246: as fast as he can: flat out, shaken a little by the thrusters."""
    return Clip("ge_fly_dart", s(20), [(0, _p("f_dart", lift=.55), None), (s(5), _p("f_dart2", lift=.57), None), (s(10), _p("f_dart", lift=.56), None), (s(15), mix(_p("f_dart", lift=.54), _p("f_dart2", lift=.54), .7), None), (s(20), _p("f_dart", lift=.55), None)], loop=True)


class _Over(Clip):
    """Over backwards in the air: meanwhile the hips stay as high as they were (else the head would be stood on a floor that is not there)."""
    def bind_ground(self, rig):
        super().bind_ground(rig)
        ts, corr = self._ground
        a, b, c = s(FLY_FIRE + 1), s(FLY_FIRE + 12), s(FLY_FIRE + 16)
        held = min(zip(ts, corr), key=lambda q: abs(q[0] - a))[1]
        self._ground = (ts, [k if t <= a or t >= c else held + (k - held) * max(0.0, (t - b) / (c - b)) for t, k in zip(ts, corr)])


def ge_fly_blast():
    """Upright in the air, both hands together, the blast; the recoil throws him back and once over backwards; down, the feet first, till he is on the ground (ge_fly_land)."""
    f = FLY_FIRE
    over = lambda name, by: _p(name, pitch=_p(name)["Root"].get("pitch", 0.0) + by)
    c = _clip("ge_fly_blast", 240, [(0, "f_fly", None), (3.6, "f_draw", None), (f - 1.8, "f_aim", None), (f - .3, "f_aim", None), (f + .9, "f_kick", "snap"), (f + 2.6, over("f_kick", 28), None), (f + 5, over("f_tuck", 105), "linear"), (f + 9, over("f_tuck", 232), "linear"), (f + 11.6, over("f_tuck", 308), "linear"), (f + 16, over("f_fall", 360), None), (240, over("f_fall", 360), None)])
    c.__class__ = _Over
    return c


def ge_fly_land():
    return _clip("ge_fly_land", 18, [(0, "f_fall", None), (1.6, "z_low", "snap"), (6, "z_low", None), (18, IDLE(), "slow")])


# ============================================================================ 0.234: the ultimate called up (combat/GenosUltSystem: the same ticks; tick = frame of the user's video / 1.5)
ULT_RAISE, ULT_SWING, ULT_HANDS, ULT_RISE, ULT_UP, ULT_SLAM, ULT_LEN = 27, 39, 47, 112, 120, 148, 172


def _alike(name, good, **root):
    """Both arms as the one on this side ("L", "R"), the other one in a mirror (the solver does not find every pose equally well on both sides)."""
    p = _p(name, **root); m = p.mirrored(); arms = ("Shoulder", "Arm", "Hand", "Elbow", "Tool")
    return p.merged(Pose(**{j: v for j, v in m.items() if j.startswith(arms) and not j.endswith("_" + good)}))


def ge_ult():
    """Bent over, lightning round him, deeper; both arms up; driven into the ground; pressing there, shaken; up, half a block over it, the palms down, the thrusters on his shoulders lit; both feet stamped down; up."""
    up = dict(lift=.5)
    k = [(0, IDLE(), None), (4, "y_bow", None), (12, "y_bow2", None), (20, "y_bow", None), (25.5, "y_sink", None), (ULT_RAISE, "y_sink", None), (ULT_RAISE + 3.5, "y_up", "snap"), (ULT_SWING - 1, "y_up", None),
         (ULT_SWING + 4.2, "y_swing", None), (ULT_HANDS, _p("y_deep", lift=-.10), "snap")]  # (into the ground: it has melted)
    k += [(t, _p("y_deep2" if i % 2 == 0 else "y_deep", lift=-.12), None) for i, t in enumerate(range(ULT_HANDS + 6, ULT_RISE - 3, 7))]
    k += [(ULT_RISE - 1, _p("y_deep2", lift=-.12), None), (ULT_UP, _alike("y_hang", "L", **up), None), (ULT_UP + 7, _alike("y_hang2", "L", lift=.55), None), (ULT_UP + 14, _alike("y_hang", "L", **up), None), (ULT_UP + 20, _alike("y_hang2", "L", lift=.55), None),
          (ULT_SLAM - 2.4, _p("y_knees", lift=.72), None), (ULT_SLAM - 1.7, _p("y_knees", lift=.72), None), (ULT_SLAM, _alike("y_stamp", "R", lift=0), "snap"), (ULT_SLAM + 9, _alike("y_stamp", "R"), None), (ULT_SLAM + 17, _alike("y_stand", "R"), None), (ULT_LEN, IDLE(), "slow")]
    return _clip("ge_ult", ULT_LEN, k)


def ge_u3():
    """0.240: the cannon of his ultimate (combat/GenosCannonSystem): still; his side turned to it, the arm out (9.3); the blades, the light (he leans into it); the beam (21), the second surge (51), pushing against it; the arm down, up again."""
    keys = [(0, IDLE(), None), (6.7, IDLE(), None), (8.2, "n_turn", None), (9.6, "n_aim", "snap"), (15.5, "n_aim", None), (20.2, "n_brace", None), (21.7, "n_kick", "snap"), (26, "n_push", None)]
    keys += [(t, mix(_p("n_push"), _p("n_brace"), .45 if i % 2 else 0), None) for i, t in enumerate((32, 38, 44, 49.5))] + [(51.8, "n_kick", "snap"), (56, "n_push", None)]
    keys += [(t, mix(_p("n_push"), _p("n_brace"), .45 if i % 2 else 0), None) for i, t in enumerate((62, 68, 74, 80))]
    return _clip("ge_u3", U3_LEN, keys + [(88, "n_aim", None), (96, "n_aim", None), (101, "n_down", None), (108, IDLE(), None), (U3_LEN, IDLE(), None)])


def ge_u4():
    """0.242: the fourth of his ultimate (combat/GenosFurnaceSystem): still; both arms flung out to the sides (20), held; together before his breast (28.7): there the furnace unfolds; the ground breaks (85), the fire (92): thrown back, then leaning into it, shaken, till it dies (197-212); down."""
    keys = [(0, IDLE(), None), (17, IDLE(), None), (18.7, mix(IDLE(), _p("j_open"), .5), None), (20, "j_open", "snap"), (26.7, "j_open", None), (28, "j_bend", None), (28.8, "j_join", "snap"), (34, "j_set", None), (56, "j_set", None), (73.4, "j_set", None), (74.4, "j_join", None),
            (80, "j_set", None), (85, "j_set", None), (91.2, "j_join", None), (92.8, "j_kick", "snap"), (98, "j_push", None)]
    keys += [(t, mix(_p("j_push"), _p("j_kick"), .22 if i % 2 == 0 else 0), None) for i, t in enumerate(range(104, 188, 6))] + [(190.6, "j_push", None), (192, "j_kick", "snap"), (197, "j_push", None)]
    return _clip("ge_u4", U4_LEN, keys + [(205, "j_push", None), (212, "j_set", None), (216, "j_set", None), (221, "j_bend", None), (U4_LEN, IDLE(), None)])


U4_LEN = 226  # (GenosFurnaceSystem.LEN)
U3_LEN = 117  # (GenosCannonSystem.LEN)
M1S = [ge_u4, ge_u3, ge_ult, ge_fly_off, ge_fly, ge_fly_idle, ge_fly_dart, ge_fly_blast, ge_fly_land, ge_s4, ge_dash_punch, ge_s3_charge, ge_s3_hold, ge_s3, ge_m1_1, ge_m1_2, ge_m1_3, ge_m1_4, ge_m1_v1, ge_m1_v2, ge_m1_v3, ge_m1_v4, ge_s1, ge_s1_victim, ge_s1_dead, ge_s1_blaze, ge_s1_blazed]
