"""Null, the second character (original).

  - null_block_start / null_block_hold / null_block_impact: the right arm up in the middle before the chest, the forearm
    upright, the right hand pointing up; the left arm hanging loose.
  - null_dash: the forward dash (dashForwardDurationTicks = 14): the back a little bent forward, the right leg a little
    behind, the left arm out in front and a little down, the right arm out to the right; held while he runs.
  - null_dash_punch: at the end of the dash (or on reaching a target) a straight right into the opponent (dashSlashStartup
    4, active 3, recovery 9 = 16 ticks), then back to idle.
  0.84:
  - null_transform (0.87, 30 ticks): the right leg lifted and set down behind him, the right arm up before him and drawn back,
    into the wide low stance of the user's picture (12), held half a second (22), back.
  - null_m1_4_air / null_m1_v5 (0.87): the fourth M1 off the ground and whoever it lands on.
  - null_m1_1..4: right hook (3), left hook (3), right uppercut (4), the turning kick of the user's video (7: right knee
    up, down on that foot, the left leg swung round through the target); null_m1_v1..4 whoever they land on.
    Ticks = combat/SeiranM1.java; each opens where the one before leaves him. The poses: null_ik.py -> null_poses.py.
  0.85: ability 1 (Z), ticks = combat/NullComboSystem.java:
  - null_s1: the right fist in the stomach (6), a hop back (12-18); then "Mossa1.mp4" (30 frames a second, tick = 26 +
    (frame - 2) / 1.5): nineteen blows (33...114), the fist held back (119), the last one (125), he looks after it, up again.
  - null_s1_miss: only the first punch, at nobody;  null_s1_victim: bent over with the right hand on the stomach, beaten
    about, thrown to its right, on its back, up again;  null_s1_dead: it stays down.
"""
import math
import author as A
from author import Pose, J, Clip
from anims_m1 import RELAXED
from anims_pose import _arm, _legs, REAL_DELAYS
from anims_seiran import s, FAST_DELAYS
from anims_seiran_combo import reel
from null_poses import POSES


def _pose(*parts, **over):
    d = {}
    for p in parts:
        d.update(p)
    d.update(over)
    return RELAXED().merged(Pose(**d))


def _guard(push=0.0):
    """0.86: the parry: the forearm upright in the middle, away from the face, the hand up; push = the blow taken."""
    a, b = POSES["b_hold"], POSES["b_hit"]
    mix = {j: {k: (tuple(x + (y - x) * push for x, y in zip(v, b[j][k])) if isinstance(v, (tuple, list)) else v + (b[j][k] - v) * push) for k, v in d.items()} for j, d in a.items()}
    return RELAXED().merged(Pose(**mix))


def null_block_start():
    keys = [(0.00, RELAXED(), None), (0.12, _guard(-0.15), "snap"), (0.20, _guard(), None)]
    return Clip("null_block_start", 0.20, keys, delays=REAL_DELAYS)


def null_block_hold():
    a, b = _guard(), _guard(0.1)
    return Clip("null_block_hold", 1.2, [(0.00, a, None), (0.6, b, None), (1.2, a, None)], loop=True)


def null_block_impact():
    keys = [(0.00, _guard(), None), (0.06, _guard(1.0), "snap"), (0.18, _guard(0.6), None), (0.35, _guard(), None)]
    return Clip("null_block_impact", 0.35, keys, delays=REAL_DELAYS)


def _glide(k=0.0):
    """The dash: bent a little forward, the right leg a little behind, the left arm out in front and a little down,
    the right arm out to the right, its elbow bent forward (0.85); k = a small sway while he runs."""
    return _pose(_arm("L", 66 + 3 * k, yaw=4, roll=-6, flex=22), _arm("R", 20, yaw=-6, roll=-74 - 3 * k, flex=52),
                 Root=J(pitch=-20 - 2 * k, pos=(0, 0.02, -0.12)), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=22),
                 Thigh_L=J(pitch=34 + 3 * k, yaw=-4, roll=6), Leg_L=J(flex=48),
                 Thigh_R=J(pitch=-26 - 3 * k, yaw=4, roll=-6), Leg_R=J(flex=36))


def null_dash():
    launch = _glide().merged(Pose(Root=J(pitch=-26, pos=(0, -0.02, -0.18)), Leg_L=J(flex=66)))
    keys = [(0.00, RELAXED(), None), (s(1.2), launch, "snap"), (s(3), _glide(), None)]
    t, k = 3, 1
    while t + 3 <= 13:
        t += 3
        keys.append((s(t), _glide(k), None))
        k = -k
    keys += [(s(14), _glide(), None), (s(20), RELAXED(), "slow")]
    return Clip("null_dash", s(20), keys, delays=REAL_DELAYS)


def null_dash_punch():
    """From the dash pose: the right fist drawn back by the hip, a straight right driven forward at 4, held, back to idle."""
    draw = _pose(_arm("R", -20, yaw=0, roll=-30, flex=112), _arm("L", 62, yaw=10, roll=-8, flex=40), _legs(True, 0.45),
                 Root=J(yaw=-14, pitch=-10, pos=(0, 0.0, -0.18)), Torso=J(yaw=-8, pitch=-4), Chest=J(yaw=-12, pitch=-2), Head=J(yaw=14, pitch=8))
    hit = _pose(_arm("R", 88, yaw=8, roll=-2, flex=0, sh=(10, 12)), _arm("L", -8, yaw=0, roll=-28, flex=110),
                Root=J(yaw=26, pitch=-12, pos=(0, 0.22, -0.18)), Torso=J(yaw=12, pitch=-4), Chest=J(yaw=16, pitch=-3), Head=J(yaw=-28, pitch=6),
                Thigh_L=J(pitch=52, yaw=-8, roll=8), Leg_L=J(flex=66), Thigh_R=J(pitch=-28, yaw=8, roll=-6), Leg_R=J(flex=12))
    keys = [(0.0, _glide(), None), (s(2.5), draw, None), (s(4), hit, "snap"), (s(8), hit, None), (s(16), IDLE(), "slow")]
    return Clip("null_dash_punch", s(16), keys, delays=FAST_DELAYS)


# ============================================================================ 0.84: the transformation, the M1s
# (under a tick between the hips and the fists: the blows are fast)
QUICK = {"Root": 0.0, "Torso": 0.006, "Chest": 0.012, "Head": 0.008, "Shoulder_R": 0.014, "Shoulder_L": 0.014,
         "Arm_R": 0.018, "Arm_L": 0.018, "Hand_R": 0.022, "Hand_L": 0.022}
LEN1, LEN2, LEN3, LEN4 = 10, 10, 12, 27


def IDLE(yaw=0.0):
    """The pose his idle (bg_idle) starts from; yaw = turns already made."""
    import anims
    p = anims.bg_idle().keys[0][1]
    return p.merged(Pose(Root=dict(p["Root"], yaw=p["Root"].get("yaw", 0.0) + yaw)))


def _p(name):
    return RELAXED().merged(Pose(**POSES[name]))


def _keys(name, length, keys, delays=QUICK):
    return Clip(name, s(length), [(s(t), _p(p) if isinstance(p, str) else p, e) for t, p, e in keys], delays=delays)


def null_transform():
    return _keys("null_transform", 30, [(0, IDLE(), None), (3.2, "t_lift", "snap"), (4.4, "t_lift", None), (6.2, "t_front", "snap"), (7.6, "t_front", None), (9.6, "t_over", "snap"), (12.4, "t_pose", None), (17, "t_sway", None), (22, "t_pose", None),
                                        (30, IDLE(), None)])


def null_m1_1():
    return _keys("null_m1_1", LEN1, [(0, IDLE(), None), (1.4, "h1_load", None), (3, "h1_hit", "snap"), (4.4, "h1_end", None), (7, "h2_load", None), (LEN1, IDLE(), "slow")])


def null_m1_2():
    return _keys("null_m1_2", LEN2, [(0, "h2_load", None), (1.2, "h2_load", None), (3, "h2_hit", "snap"), (4.4, "h2_end", None), (7, "u_load", None), (LEN2, IDLE(), "slow")])


def null_m1_3():
    return _keys("null_m1_3", LEN3, [(0, "u_load", None), (1.8, "u_dip", None), (4, "u_hit", "snap"), (5.6, "u_top", None), (8, "k_go", None), (LEN3, IDLE(), "slow")])


def null_m1_4():
    """The kick, at the speed of the video (tick = (frame - 1.5) / 1.5): struck at 7, held to 10, through, down, up straight."""
    return _keys("null_m1_4", LEN4, [
        (0, "k_go", None), (1.5, "k_face", None), (2.7, "k_knee", None), (3.7, "k_high", None), (4.7, "k_step", None), (5.5, "k_wind", None), (6.2, "k_swing", None),
        (7, "k_hit", "snap"), (10, "k_held", None), (12, "k_thru", None), (14, "k_fall", None), (16, "k_down", None), (18.5, "k_low", None), (23, "k_rise", None), (LEN4, IDLE(-360), None)])


class _Air(Clip):
    """In the air between the two ticks the hips stay where they are: the floor counts only before and after."""
    def bind_ground(self, rig):
        super().bind_ground(rig)
        ts, corr = self._ground
        a, b = s(1), s(11)
        off = lambda t: 0.0 if a <= t <= b else min(1.0, (a - t) / s(1) if t < a else (t - b) / s(2.5))
        self._ground = (ts, [c * off(t) for t, c in zip(ts, corr)])


def null_m1_4_air():
    """0.87: the fourth M1 off the ground: once round forwards, curled up, the right leg thrown open out of the turn and its heel
    brought down on the target (8); down on his feet after it (13), up again."""
    def curl(turn, k=1.0, leg=None, arms=54):
        p = _pose(_arm("R", arms, yaw=14, roll=-12, flex=96), _arm("L", arms, yaw=14, roll=-12, flex=96), Root=J(pitch=-turn), Torso=J(pitch=-16 * k), Chest=J(pitch=-14 * k), Head=J(pitch=-22 * k),
                  Thigh_R=J(pitch=112 * k, roll=-5), Leg_R=J(flex=122 * k), Thigh_L=J(pitch=108 * k, roll=5), Leg_L=J(flex=118 * k))
        return p if leg is None else p.merged(Pose(Thigh_R=J(pitch=leg[0], roll=-3), Leg_R=J(flex=leg[1])))

    def over(name):
        p = _p(name)
        return p.merged(Pose(Root=dict(p["Root"], pitch=p["Root"].get("pitch", 0.0) - 360)))

    k = [(0, "k_go", None), (1.2, curl(38, 0.7), None), (2.4, curl(105), None), (3.6, curl(180), None), (4.8, curl(250, 0.95), None), (6.2, curl(306, 0.6, (84, 8), 20), None),
         (8, over("f_hit"), "snap"), (9.2, over("f_hit"), None), (11, over("f_thru"), None), (13.5, over("f_land"), None), (17, over("f_land"), None),
         (26, IDLE().merged(Pose(Root=dict(IDLE()["Root"], pitch=IDLE()["Root"].get("pitch", 0.0) - 360))), "slow")]
    return _Air("null_m1_4_air", s(26), [(s(t), _p(p) if isinstance(p, str) else p, e) for t, p, e in k], delays=QUICK)


# ---- the targets: from the blow on
def _victim(name, length, keys):
    guard = reel(0, knees=0.35, arms=(52, 14, 100), step=14)
    return Clip(name, s(length), [(s(t), p, e) for t, p, e in keys] + [(s(length), guard, "slow")], delays=QUICK)


def _hooked():
    """The fist on the left of its face: the head thrown to its right, the body after it."""
    return [(0, reel(6, head=4, knees=0.3, arms=(44, 20, 80), step=12), None),
            (0.6, reel(16, turn=-26, side=16, head=8, look=-46, knees=0.4, arms=(22, 44, 50), step=14), "snap"),
            (3, reel(14, turn=-34, side=18, head=4, look=-38, knees=0.45, arms=(16, 52, 40), step=16), None),
            (7, reel(-8, turn=-18, side=8, head=-2, look=-16, knees=0.45, arms=(34, 34, 70), step=14), None)]


def null_m1_v1():
    return _victim("null_m1_v1", 17, _hooked())


def null_m1_v2():
    return _victim("null_m1_v2", 17, [(t, p.mirrored(), e) for t, p, e in _hooked()])


def null_m1_v3():
    """Under the chin: the head snapped back, up on its toes."""
    return _victim("null_m1_v3", 18, [
        (0, reel(-10, head=-6, knees=0.4, arms=(44, 20, 70), step=12), None),
        (0.6, reel(30, head=58, knees=0.05, arms=(4, 40, 40), step=6, lift=0.10), "snap"), (2.4, reel(40, head=62, knees=0.05, arms=(-8, 58, 26), step=8, lift=0.20), None),
        (5, reel(34, head=44, knees=0.25, arms=(0, 60, 30), step=16, lift=0.0), None), (9, reel(18, head=20, knees=0.4, arms=(20, 44, 50), step=16), None)])


def null_m1_v4():
    """Folded over the shin for the instant the kick stays in it, then off backwards through the air, on its back."""
    fold = reel(-70, turn=-14, side=10, head=-12, knees=0.45, arms=(72, 24, 14), step=10)
    held = reel(-78, turn=-16, side=12, head=-16, knees=0.5, arms=(80, 26, 10), step=10, lift=0.04)
    out = reel(-46, turn=-8, side=4, head=-24, knees=0.3, arms=(84, 22, 10), step=4).merged(Pose(Thigh_R=J(pitch=62, roll=-6), Leg_R=J(flex=20), Thigh_L=J(pitch=54, roll=8), Leg_L=J(flex=30)))
    air = out.merged(Pose(Root=dict(out["Root"], pitch=34, lift=0.12)))
    back = reel(10, head=10, knees=0.2, arms=(110, 40, 20), step=4).merged(Pose(Root=J(pitch=72, lift=0.10), Thigh_R=J(pitch=34, roll=-8), Leg_R=J(flex=36), Thigh_L=J(pitch=22, roll=10), Leg_L=J(flex=50)))
    return Clip("null_m1_v4", s(24), [(0, reel(-10, head=0, knees=0.4, arms=(44, 20, 70), step=12), None), (s(0.6), fold, "snap"), (s(1.2), held, None), (s(2.2), out, "snap"),
                                      (s(3.4), air, None), (s(6), back, None), (s(24), back, None)], delays=QUICK)


def null_m1_v5():
    """0.87: the heel on its head: folded and driven into the ground face down, a short bounce; it lies there, up again."""
    from anims_seiran_compass import _flat

    def flat(**o):
        p = _flat(**o)
        return p.merged(Pose(Root=dict(p["Root"], py=-0.85)))

    kneel = _pose(_arm("R", 78, roll=-14, flex=16), _arm("L", 78, roll=-14, flex=16), Root=J(pitch=-74, pos=(0, -0.6, -0.2)), Torso=J(pitch=-2), Chest=J(pitch=8), Head=J(pitch=10),
                  Thigh_R=J(pitch=70, roll=-8), Leg_R=J(flex=80), Thigh_L=J(pitch=58, roll=8), Leg_L=J(flex=78))
    k = [(0, reel(-20, head=-30, knees=0.5, arms=(40, 24, 60), step=12), None), (0.8, reel(-100, head=-50, knees=0.9, arms=(30, 44, 20), step=14), "snap"),
         (1.8, flat(arms=92, legs=6), "snap"), (3.6, flat(lift=0.18, head=24, arms=70, legs=-24, spread=46), None), (5.4, flat(arms=118, legs=2), None),
         (6.4, flat(lift=0.03, head=10, arms=110, legs=-6), None), (7.4, flat(arms=114), None), (32, flat(arms=114), None),
         (37, kneel, "slow"), (42, reel(-52, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow"), (48, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")]
    return Clip("null_m1_v5", s(48), [(s(t), p, e) for t, p, e in k], delays=QUICK)


# ============================================================================ 0.85: ability 1
#: what each blow of phase two is: {tick, arm, pose drawn back, pose of the blow, pose after it}
S1_BLOWS = ((33, "R", "z_rload", "z_rwide", "z_rend"), (41, "R", "z_rload", "z_rstr", None), (45, "L", "z_rlow0", "z_rlow", None), (48, "R", "z_rload", "z_rstr", None),
            (51, "L", "z_rlow0", "z_rlow", None), (55, "L", "z_rup", "z_rover", None), (57, "R", None, "z_rlow", None), (61, "L", "z_rlow0", "z_rlow", None),
            (64, "R", "z_rload", "z_rwide", "z_rend"),
            (71, "L", "z_rload", "h1_hit", None), (73, "R", None, "z_rlow", None), (80, "L", "z_rload", "h1_hit", "h1_end"), (84, "R", "z_rload", "h1_hit", None),
            (87, "L", None, "h1_hit", None), (89, "R", None, "h1_hit", "h1_end"), (93, "L", "z_rload", "h1_hit", None),
            (98, "R", "z_rload", "z_rwide", "z_rend"), (105, "L", "z_rload", "z_rwide", "z_rend"), (114, "L", "z_rup", "z_rwide", "z_rend"))
S1_HIT, S1_FIN, S1_LAND, S1_LEN, S1_GETUP, S1_VLEN, S1_MISS = 6, 125, 139, 156, 162, 178, 24


def null_s1():
    k = [(0, IDLE(), None), (3.2, "z_load", None), (4.4, "z_load", None), (S1_HIT, "z_gut", "snap"), (10.5, "z_gut2", None), (14.5, "z_hop", None), (18, "z_guard2", None), (21, "z_guard", None),
         (25.5, "z_guard2", None), (28.5, "z_rush", None)]
    side = lambda n, arm: _p(n) if arm == "R" else _p(n).mirrored()
    last = 28.5
    for i, (t, arm, load, hit, after) in enumerate(S1_BLOWS):
        nxt = S1_BLOWS[i + 1][0] if i + 1 < len(S1_BLOWS) else 119
        if t - last > 7.5:
            k.append((last + (t - last) * 0.45, "z_mid", None))
        if load and t - last > 1.7:
            k.append((max(last + 0.9, t - 1.7), side(load, arm), None))
        k.append((t, side(hit, arm), "snap"))
        last = t
        if after and nxt - t > 4:
            k.append((t + 2.2, side(after, arm), None))
            last = t + 2.2
        elif nxt - t > 5:
            k.append((t + 1.6, side(hit, arm), None))
            last = t + 1.6
        if t == 93:
            # he looks it in the face
            k += [(95, "z_stare", None)]
            last = 95
        if t == 105:
            k += [(110, _p("z_rup").mirrored(), None)]
            last = 111
    k += [(119.5, "z_cock", None), (123.6, "z_cock2", None), (S1_FIN, "z_big", "snap"), (127.5, "z_big2", None), (132, "z_look", None), (144, "z_look", None), (S1_LEN, IDLE(), None)]
    return _keys("null_s1", S1_LEN, k)


def null_s1_miss():
    return _keys("null_s1_miss", S1_MISS, [(0, IDLE(), None), (3.2, "z_load", None), (4.4, "z_load", None), (S1_HIT, "z_gut", "snap"), (9, "z_gut2", None), (S1_MISS, IDLE(), None)])


def _down(**o):
    import anims_seiran_legs
    return anims_seiran_legs._lying(**o)


def null_s1_victim():
    k = []

    def key(t, p, shape=None):
        k.append((s(t), _p(p) if isinstance(p, str) else p, shape))

    key(0, reel(-6, knees=0.35, arms=(48, 16, 90), step=12))
    key(5.6, reel(-6, knees=0.35, arms=(48, 16, 90), step=12))
    # ---- doubled up on the fist, then the hand on the stomach
    key(S1_HIT + 0.4, reel(-84, turn=-6, head=-10, knees=0.5, arms=(66, 20, 40), step=8, lift=0.05), "snap")
    key(8.6, reel(-90, turn=-6, head=-14, knees=0.55, arms=(70, 20, 50), step=8))
    key(12.5, "v_belly2")
    key(17, "v_belly")
    key(22, "v_belly2")
    key(26, "v_belly")
    key(31, "v_rise")

    limp = (46, 16, 12)

    def hook(side, k_=1.0, sag=0.0):
        """The head knocked round: side 1 = by his right fist, -1 = by his left."""
        p = reel(16 - 26 * sag, turn=-34 * k_, side=20 * k_, head=6 - 10 * sag, look=-48 * k_, knees=0.35 + 0.25 * sag, arms=(16, 36, 30), arms_l=limp, step=14)
        return p if side > 0 else p.mirrored()

    def gut(side, k_=1.0):
        p = reel(-46 * k_, turn=16, side=-8, head=-16, look=8, knees=0.5, arms=(40, 20, 30), arms_l=limp, step=12)
        return p if side > 0 else p.mirrored()

    def chin(side):
        p = reel(34, turn=-16, side=6, head=42, look=-16, knees=0.25, arms=(0, 34, 26), arms_l=limp, step=12)
        return p if side > 0 else p.mirrored()

    how = {33: "hook", 41: "chin", 45: "gut", 48: "hook", 51: "gut", 55: "chin", 57: "gut", 61: "gut", 64: "hook", 71: "hook", 73: "gut", 80: "hook", 84: "hook", 87: "hook", 89: "hook", 93: "hook",
           98: "hook", 105: "hook", 114: "hook"}
    big = (33, 64, 98, 105, 114)
    for i, (t, arm, _, _, _) in enumerate(S1_BLOWS):
        sd, w = 1 if arm == "R" else -1, how[t]
        nxt = S1_BLOWS[i + 1][0] if i + 1 < len(S1_BLOWS) else S1_FIN
        b = 1.25 if t in big else 0.9
        key(t + 0.5, hook(sd, b) if w == "hook" else gut(sd) if w == "gut" else chin(sd), "snap")
        if nxt - t > 3.5:
            key(t + 2.6, hook(sd, b * 0.9, 0.4) if w == "hook" else gut(sd, 0.8) if w == "gut" else hook(sd, 0.3, 0.2))
        if nxt - t > 6:
            key(nxt - 1.2, reel(-14, turn=-6 * sd, side=5 * sd, head=-8, look=-6 * sd, knees=0.5, arms=(20, 18, 20), arms_l=limp, step=12))
    # ---- the last one: round and off its feet, sideways through the air, on its back
    key(S1_FIN + 0.5, hook(1, 1.5), "snap")

    def air(yaw, pitch, side, legs):
        return reel(20, head=20, look=-30, knees=0.3, arms=(70, 50, 24), step=10).merged(Pose(Root=J(yaw=yaw, pitch=pitch, roll=side, lift=0.10), Thigh_R=J(pitch=legs, roll=-10), Leg_R=J(flex=34),
                                                                                         Thigh_L=J(pitch=legs * 0.5, roll=14), Leg_L=J(flex=50)))
    key(S1_FIN + 3, air(-30, 24, 26, 30))
    key(S1_FIN + 7, air(-20, 56, 18, 54))
    key(S1_LAND - 1.5, air(-6, 80, 4, 40))
    key(S1_LAND, _down(arms=40, legs=34))
    key(S1_LAND + 2, _down(lift=0.16, pitch=462, arms=60, legs=50))
    key(S1_LAND + 4.4, _down())
    key(S1_GETUP, _down())
    key(S1_GETUP + 5, reel(0).merged(Pose(Root=J(pitch=34, lift=0.0), Torso=J(pitch=-30), Chest=J(pitch=-24), Head=J(pitch=-14), Arm_R=J(pitch=-34, roll=-26), Hand_R=J(flex=14),
                                          Arm_L=J(pitch=-30, roll=30), Hand_L=J(flex=18), Thigh_R=J(pitch=112, roll=-12), Leg_R=J(flex=104), Thigh_L=J(pitch=86, roll=14), Leg_L=J(flex=40))), "slow")
    key(S1_GETUP + 10.5, reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow")
    key(S1_VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return Clip("null_s1_victim", s(S1_VLEN), k, delays=QUICK)


def null_s1_dead():
    return Clip("null_s1_dead", s(40), [(0.0, _down(), None), (s(40), _down(), None)])


# ============================================================================ 0.88: ability 2
S2_H1, S2_H2, S2_ELBOW, S2_PART4, S2_BURST, S2_PART5, S2_PULL, S2_PART6, S2_POSE, S2_PUNCH, S2_HIT, S2_BOOM, S2_KNEEL, S2_LEN, S2_FREE, S2_VLEN, S2_MISS = \
    6, 13, 23, 47, 53, 68, 74, 88, 95, 153, 156, 166, 184, 194, 206, 216, 22


def null_s2():
    """Two hooks, a quarter turn and the elbow; the arm drawn back and lit; the stance of the picture, waiting; the fist."""
    return _keys("null_s2", S2_LEN, [
        (0, IDLE(), None), (3.4, "h1_load", None), (4.3, "h1_load", None), (S2_H1, "h1_hit", "snap"), (7.4, "h1_end", None), (10.6, "h2_load", None), (11.4, "h2_load", None),
        (S2_H2, "h2_hit", "snap"), (14.4, "h2_end", None), (17.2, "x_turn", None), (18, "x_turn", None), (19.8, "x_look", None), (21.6, "x_cock", None), (S2_ELBOW, "x_elbow", "snap"),
        (25.5, "x_elbow2", None), (28.5, "x_elbow2", None), (36, "x_after", None), (45, "x_after", None), (52, "x_draw", None), (60, "x_draw2", None), (S2_PART5 + 4, "x_draw", None),
        (S2_PART6, "x_draw2", None), (S2_POSE, "x_photo", None), (124, "x_photo2", None), (S2_PUNCH, "x_photo2", None), (S2_HIT, "x_punch", "snap"), (S2_BOOM, "x_punch2", None),
        (S2_BOOM + 2.2, "x_recoil", None), (S2_BOOM + 9, "x_recoil", None), (S2_LEN, IDLE(), None)])


def null_s2_miss():
    return _keys("null_s2_miss", S2_MISS, [(0, IDLE(), None), (3.4, "h1_load", None), (4.3, "h1_load", None), (S2_H1, "h1_hit", "snap"), (7.6, "h1_end", None), (S2_MISS, IDLE(), None)])


def null_s2_victim():
    k = []

    def key(t, p, shape=None):
        k.append((s(t), _p(p) if isinstance(p, str) else p, shape))

    guard = reel(-6, knees=0.35, arms=(48, 16, 90), step=12)
    key(0, guard)
    key(S2_H1 - 0.4, guard)
    knock = [p for _, p, _ in _hooked()]
    key(S2_H1 + 0.5, knock[1], "snap")
    key(S2_H1 + 3, knock[2])
    key(S2_H2 - 0.6, reel(-10, turn=-10, side=6, head=-6, look=-10, knees=0.45, arms=(24, 28, 40), step=14))
    key(S2_H2 + 0.5, knock[1].mirrored(), "snap")
    key(S2_H2 + 3, knock[2].mirrored())
    key(S2_ELBOW - 0.8, reel(-12, turn=8, side=-5, head=-8, look=8, knees=0.5, arms=(20, 22, 24), step=12))
    # ---- the elbow: the head thrown back; it skids off on its feet, bent forward to stay on them, and goes down on one knee
    key(S2_ELBOW + 0.5, reel(36, head=52, look=-14, knees=0.25, arms=(10, 52, 30), step=10), "snap")
    key(26, reel(14, head=20, knees=0.5, arms=(40, 48, 30), step=6))
    key(29.5, "y_slide")
    key(35.5, "y_slide")
    key(39.5, "y_drop")
    key(43.5, "y_kneel")
    key(50, "y_kneel2")
    key(58, "y_kneel")
    key(69.5, "y_kneel2")
    # ---- pulled: up off the knee, the chest first
    key(75, "y_lift")
    key(80, "y_bow")
    key(S2_PART6, "y_bow2")
    key(120, "y_bow")
    key(S2_HIT - 1.6, "y_bow2")
    # ---- the fist in its chest: folded over it as long as it stays there, then off
    key(S2_HIT - 0.4, reel(-62, head=-24, knees=0.5, arms=(74, 24, 16), step=6), "snap")
    key(S2_BOOM - 0.2, reel(-68, head=-30, knees=0.55, arms=(80, 26, 12), step=6))
    key(S2_BOOM + 1.2, reel(-64, head=-10, knees=0.4, arms=(96, 30, 10), step=2), "snap")
    key(S2_BOOM + 5, "y_slide")
    key(S2_BOOM + 11, "y_slide")
    key(S2_KNEEL - 3.6, "y_both0")
    key(S2_KNEEL, "y_both")
    key(S2_KNEEL + 10, "y_both2")
    key(S2_FREE - 3, "y_both")
    key(S2_FREE + 3.5, "y_drop")
    key(S2_VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return Clip("null_s2_victim", s(S2_VLEN), k, delays=QUICK)


def null_s2_dead():
    """From its two knees over on its face."""
    from anims_seiran_compass import _flat
    p = _flat(arms=104, legs=2)
    flat = p.merged(Pose(Root=dict(p["Root"], py=-0.85)))
    return Clip("null_s2_dead", s(40), [(0.0, _p("y_both"), None), (s(3), _p("y_both2"), None), (s(10), flat, "snap"), (s(40), flat, None)], delays=QUICK)


# ============================================================================ 0.94: ability 4, the counter, done again (ticks = combat/NullCounterSystem.java)
S4_SET, S4_WINDOW, S4_IDLE, S4_LOCK = 4, 14, 20, 24
S4_ZOOM, S4_TURN, S4_TURNED, S4_KICK, S4_HIT, S4_FLING, S4_LAND, S4_DROP, S4_DOWN, S4_UP, S4_LEN, S4_GETUP, S4_VLEN = 20, 44, 63, 68, 79, 86, 97, 101, 103, 114, 138, 126, 142
S4_SWEEP = 125  # how far to the left the kick takes it; he faces that way from the first tick


class _Sky(Clip):
    """Off the ground between two ticks: the hips stay where they are; the floor counts only before a and after b."""
    def __init__(self, a, b, *args, **kw):
        super().__init__(*args, **kw)
        self.a, self.b = s(a), s(b)

    def bind_ground(self, rig):
        super().bind_ground(rig)
        ts, corr = self._ground
        off = lambda t: 0.0 if self.a <= t <= self.b else min(1.0, (self.a - t) / s(1) if t < self.a else (t - self.b) / s(1))
        self._ground = (ts, [c * off(t) for t, c in zip(ts, corr)])


def null_s4():
    """The stance: the right foot slid back as in the parry (0.96), the forearm up; held half a second; back (nobody came)."""
    return _keys("null_s4", S4_LOCK, [(0, IDLE(), None), (1.6, "g_guard0", None), (S4_SET, "g_guard", "snap"), (9, "g_guard2", None), (S4_WINDOW, "g_guard", None), (S4_IDLE, IDLE(), None), (S4_LOCK, IDLE(), None)])


def _aside(name):
    """A pose written the way he hangs behind it, seen from the way he faces in the end."""
    p = _p(name)
    return p.merged(Pose(Root=A.turned(p["Root"], lambda m: A.rz(math.radians(-S4_SWEEP)) @ m, near=-S4_SWEEP + 50)))


def s4_frame(f):
    """A frame of "Counter-Video2.mp4" (30 a second) as a tick."""
    return S4_KICK + f / 1.5


def null_s4_hit():
    """Behind it, off the ground (two); the stride, wound up, the right leg into it and round to the left with it, let go of (four);
    straight down, on bent knees, his open hands at his sides (five); up again."""
    f = s4_frame
    k = [(0, _aside("g_loom"), None), (S4_ZOOM, _aside("g_loom"), None), (S4_TURN + 2, _aside("g_loom2"), None), (S4_TURN + 8, _aside("g_run"), None),  # (out of the picture)
         (S4_KICK, _aside("g_run"), None), (f(5), _aside("g_run"), None), (f(12), _aside("g_run2"), None), (f(15), _aside("g_wind"), None),
         (S4_HIT, _aside("g_hit"), "snap"), (f(18.6), _aside("g_hit"), None), (f(20.5), _aside("g_carry"), None), (f(23.5), _aside("g_carry2"), None),
         (f(25.3), _aside("g_carry3"), None), (S4_FLING, _aside("g_out"), "snap"), (S4_LAND, _aside("g_out2"), None), (S4_DROP - 1, _aside("g_out2"), None),
         (S4_DROP + 0.6, "g_fall", None), (S4_DOWN, "g_land", "snap"), (S4_DOWN + 3, "g_land2", None), (S4_UP, "g_land2", None), (S4_UP + 13, IDLE(), None), (S4_LEN, IDLE(), None)]
    keys = [(s(t), _p(n) if isinstance(n, str) else n, e) for t, n, e in k]
    return _Sky(-1, S4_DOWN - 1, "null_s4_hit", s(S4_LEN), keys, delays=QUICK)


def null_s4_victim():
    """On its feet, not a sound; its head comes slowly round to the right, the chest with it, till it looks behind it, and so it stays; the leg in its
    back: bent over it, round, away through the air, on its face. It is turned with the leg by the game (Frame.itsYaw)."""
    k = []

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    def stand(look=0.0, head=-5.0, back=-5.0, sway=0.0):
        """look = how far round to the right it looks: a quarter of it the body's own turn."""
        body = 0.30 * look
        p = reel(back, head=head, look=-(look - body), knees=0.12, arms=(12 + sway, 14, 16), step=5)
        return p.merged(Pose(Torso=dict(p["Torso"], yaw=-body * 0.4), Chest=dict(p["Chest"], yaw=-body * 0.6)))

    key(0, stand())
    key(S4_ZOOM, stand(head=-8, back=-8))
    key(S4_TURN + 1, stand(sway=2))
    # (there it stays, without a move, till the leg is in it)
    key(S4_TURNED, stand(look=110, head=0, sway=5))
    key(S4_HIT - 0.3, stand(look=110, head=0, sway=5))

    def bent(back, arms, legs, head=26, lift=0.0, turn=0.0, side=0.0):
        """Bent backwards over the leg, whatever hangs on it left behind."""
        return Pose(Root=J(pitch=back * 0.45, yaw=turn, roll=side, lift=lift), Torso=J(pitch=back * 0.30), Chest=J(pitch=back * 0.25), Head=J(pitch=head, yaw=-14),
                    Arm_R=J(pitch=arms, roll=-34), Hand_R=J(flex=22), Arm_L=J(pitch=arms + 18, roll=30), Hand_L=J(flex=26),
                    Thigh_R=J(pitch=legs, roll=-10), Leg_R=J(flex=38), Thigh_L=J(pitch=legs + 20, roll=10), Leg_L=J(flex=30))
    key(S4_HIT, bent(34, 60, -20), "snap")
    key(s4_frame(18.6), bent(44, 40, -26))
    key(s4_frame(21), bent(40, 74, -10, side=-16))
    key(s4_frame(24), bent(44, 96, 6, side=-24))
    key(S4_FLING, bent(30, 120, 24, side=-10))

    def flung(pitch, arms, legs, lift=0.0, bend=26):
        """Head first, face down, whatever hangs on it trailing."""
        return Pose(Root=J(pitch=pitch, lift=lift), Torso=J(pitch=8), Chest=J(pitch=8), Head=J(pitch=16, yaw=-20), Arm_R=J(pitch=arms, roll=-26), Hand_R=J(flex=24), Arm_L=J(pitch=arms + 14, roll=30), Hand_L=J(flex=30),
                    Thigh_R=J(pitch=legs, roll=-8), Leg_R=J(flex=bend), Thigh_L=J(pitch=legs + 12, roll=10), Leg_L=J(flex=bend + 16))
    key(S4_FLING + 2, flung(-30, 40, 30))
    key(S4_FLING + 6, flung(-66, 10, 0))
    key(S4_LAND - 1, flung(-84, 60, -6, -0.45))
    key(S4_LAND, flung(-88, 130, 0, 0.0, 34))
    key(S4_LAND + 2, flung(-92, 140, 4, 0.10, 44))
    key(S4_LAND + 4.4, flung(-88, 132, 0, 0.0, 10))
    key(S4_GETUP, flung(-88, 132, 0, 0.0, 10))
    key(S4_GETUP + 5, Pose(Root=J(pitch=-62), Torso=J(pitch=-8), Chest=J(pitch=-6), Head=J(pitch=10), Arm_R=J(pitch=66, roll=-12), Hand_R=J(flex=10), Arm_L=J(pitch=66, roll=12), Hand_L=J(flex=10),
                           Thigh_R=J(pitch=96, roll=-8), Leg_R=J(flex=112), Thigh_L=J(pitch=60, roll=8), Leg_L=J(flex=84)), "slow")
    key(S4_GETUP + 10.5, reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow")
    key(S4_VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return _Sky(S4_HIT, S4_LAND - 1, "null_s4_victim", s(S4_VLEN), k, delays=QUICK)


def null_s4_dead():
    down = Pose(Root=J(pitch=-88), Torso=J(pitch=8), Chest=J(pitch=8), Head=J(pitch=16, yaw=-20), Arm_R=J(pitch=132, roll=-26), Hand_R=J(flex=24), Arm_L=J(pitch=146, roll=30), Hand_L=J(flex=30),
                Thigh_R=J(pitch=0, roll=-8), Leg_R=J(flex=10), Thigh_L=J(pitch=12, roll=10), Leg_L=J(flex=26))
    return Clip("null_s4_dead", s(40), [(0.0, down, None), (s(40), down, None)])


# ============================================================================ 0.98: ability 3 (C), ticks = combat/NullShotSystem.java
S3_P1, S3_P2, S3_P3, S3_P4, S3_CROSS, S3_OPEN, S3_UP, S3_AIM, S3_SHOOT, S3_BOOM, S3_LAND, S3_LEN, S3_GETUP, S3_VLEN, S3_MISS = 5, 10, 14, 21, 28, 31, 39.5, 48, 50, 52, 70, 98, 84, 100, 20


S3_WIND = 7  # (0.100: NullShotSystem.WIND)


def null_s3():
    """Left, right, left at the head, a longer left; the right hand on the left shoulder, the arm slowly up till the hand points at the sky (0.99), then down to point ahead; the shot, as from a pistol."""
    left = lambda n: _p(n).mirrored()
    return _keys("null_s3", S3_LEN, [
        (0, "c_dash", None), (2.8, left("c_load"), None), (3.4, left("c_load"), None), (S3_P1, left("c_hit"), "snap"), (6.3, left("c_hit"), None), (8.3, "c_load", None),
        (S3_P2, "c_hit", "snap"), (10.9, "c_hit", None), (12.5, left("c_load"), None), (S3_P3, left("c_hit"), "snap"), (15.4, left("c_hit"), None), (18.6, left("c_big0"), None), (19.4, left("c_big0"), None),
        (S3_P4, left("c_big"), "snap"), (24.2, left("c_big"), None), (S3_CROSS, "c_cross", None), (S3_OPEN, "c_cross", None), (35, "c_ext", None), (S3_UP - 0.6, "c_up", None), (S3_UP + 0.6, "c_up", None), (44, "c_down", None), (S3_AIM, "c_aim", None),
        (S3_SHOOT, "c_aim", None), (S3_SHOOT + 1.4, "c_shot", "snap"), (S3_SHOOT + 4, "c_shot", None), (S3_SHOOT + 10, "c_after", None), (S3_LAND + 6, "c_after", None), (S3_LEN, IDLE(), None)])


def null_s3_dash():
    """0.100: phase 0 (poses of 0.101): down on both knees, the hands ahead, then the dash (from S3_WIND), the left arm drawn back meanwhile, held till it touches somebody or is over."""
    return _keys("null_s3_dash", 40, [(0, IDLE(), None), (3.6, "c_wind", None), (S3_WIND - 0.4, "c_wind", None), (S3_WIND + 1.4, "c_dash0", "snap"), (S3_WIND + 4.2, "c_dash", None), (40, "c_dash", None)])


def null_s3_miss():
    left = lambda n: _p(n).mirrored()
    return _keys("null_s3_miss", S3_MISS, [(0, "c_dash", None), (2.8, left("c_load"), None), (3.4, left("c_load"), None), (S3_P1, left("c_hit"), "snap"), (7.5, left("c_hit"), None), (S3_MISS, IDLE(), None)])


def null_s3_victim():
    k = []

    def key(t, p, shape=None, back=0):
        """back = whole turns still to come before it lies on its back (it goes over backwards once in the air)."""
        p = _p(p) if isinstance(p, str) else p
        k.append((s(t), p.merged(Pose(Root=dict(p["Root"], pitch=p["Root"].get("pitch", 0.0) - 360 * back))), shape))

    limp = (40, 18, 16)

    def face(side, b=1.0, sag=0.0):
        """A straight fist in the face: the head thrown back and round; side 1 = by his right, -1 = by his left."""
        p = reel(24 * b - 26 * sag, turn=-20 * b, side=10 * b, head=34 * b - 26 * sag, look=-28 * b, knees=0.35 + 0.25 * sag, arms=(18, 34, 34), arms_l=limp, step=14)
        return p if side > 0 else p.mirrored()

    guard = reel(-6, knees=0.35, arms=(48, 16, 90), step=12)
    key(0, guard, back=1)
    key(S3_P1 - 0.3, guard, back=1)
    key(S3_P1 + 0.5, face(-1), "snap", 1)
    key(S3_P1 + 3.2, face(-1, 0.5, 0.5), back=1)
    key(S3_P2 + 0.5, face(1), "snap", 1)
    key(S3_P2 + 2.8, face(1, 0.5, 0.4), back=1)
    key(S3_P3 + 0.5, face(-1), "snap", 1)
    key(S3_P3 + 4, face(-1, 0.4, 0.6), back=1)
    # ---- the longer one: pushed off on its heels, then it sways where it stops
    key(S3_P4 + 0.5, face(-1, 1.5), "snap", 1)
    key(S3_P4 + 4, face(-1, 0.9), back=1)
    key(S3_P4 + 8, reel(-30, turn=10, side=-4, head=-14, look=8, knees=0.6, arms=(30, 20, 18), step=16), back=1)
    key(37, reel(-20, turn=-6, side=5, head=-20, look=-8, knees=0.5, arms=(20, 18, 16), step=16), back=1)
    key(44, reel(-12, turn=4, side=-4, head=-4, look=4, knees=0.45, arms=(16, 18, 18), step=16), back=1)
    key(S3_BOOM - 0.4, reel(-6, head=2, knees=0.4, arms=(16, 20, 20), step=14), back=1)

    # ---- the red light in its face: off its feet, over backwards, down on its back
    def air(pitch, arms, legs, bend, lift=0.0):
        return reel(16, head=22, look=-10, knees=0.2, arms=(arms, 44, 24), step=8).merged(
            Pose(Root=J(pitch=pitch, yaw=0, roll=0, lift=lift, pos=(0, 0, 0)), Thigh_R=J(pitch=legs, roll=-10), Leg_R=J(flex=bend), Thigh_L=J(pitch=legs + 16, roll=12), Leg_L=J(flex=bend + 14)))
    key(S3_BOOM + 0.6, reel(46, head=62, knees=0.2, arms=(34, 60, 24), step=8), "snap", 1)
    key(S3_BOOM + 3, air(-310, 74, 34, 30), None)
    key(S3_BOOM + 8, air(-170, 60, 52, 58))
    key(S3_BOOM + 13, air(-20, 64, 48, 46))
    key(S3_LAND - 1, air(74, 60, 34, 30))
    key(S3_LAND, _down(arms=40, legs=34))
    key(S3_LAND + 2, _down(lift=0.16, pitch=462, arms=60, legs=50))
    key(S3_LAND + 4.4, _down())
    key(S3_GETUP, _down())
    key(S3_GETUP + 5, reel(0).merged(Pose(Root=J(pitch=34, lift=0.0), Torso=J(pitch=-30), Chest=J(pitch=-24), Head=J(pitch=-14), Arm_R=J(pitch=-34, roll=-26), Hand_R=J(flex=14),
                                          Arm_L=J(pitch=-30, roll=30), Hand_L=J(flex=18), Thigh_R=J(pitch=112, roll=-12), Leg_R=J(flex=104), Thigh_L=J(pitch=86, roll=14), Leg_L=J(flex=40))), "slow")
    key(S3_GETUP + 10.5, reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow")
    key(S3_VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return _Sky(S3_BOOM + 1, S3_LAND - 1, "null_s3_victim", s(S3_VLEN), k, delays=QUICK)


def null_s3_dead():
    return Clip("null_s3_dead", s(40), [(0.0, _down(), None), (s(40), _down(), None)])


M1S = [null_m1_1, null_m1_2, null_m1_3, null_m1_4, null_m1_4_air, null_m1_v5, null_m1_v1, null_m1_v2, null_m1_v3, null_m1_v4]
NULL = [null_block_start, null_block_hold, null_block_impact, null_dash, null_dash_punch, null_transform] + M1S + [null_s1, null_s1_miss, null_s1_victim, null_s1_dead, null_s2, null_s2_miss, null_s2_victim, null_s2_dead, null_s3_dash, null_s3, null_s3_miss, null_s3_victim, null_s3_dead, null_s4, null_s4_hit, null_s4_victim, null_s4_dead]
