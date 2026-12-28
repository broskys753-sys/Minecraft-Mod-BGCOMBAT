"""Gojo, the second character (original).

  - gojo_block_start / gojo_block_hold / gojo_block_impact: the right arm up in the middle before the chest, the forearm
    upright, the right hand pointing up; the left arm hanging loose.
  - gojo_dash: the forward dash (dashForwardDurationTicks = 14): the back a little bent forward, the right leg a little
    behind, the left arm out in front and a little down, the right arm out to the right; held while he runs.
  - gojo_dash_punch: at the end of the dash (or on reaching a target) a straight right into the opponent (dashSlashStartup
    4, active 3, recovery 9 = 16 ticks), then back to idle.
  0.84:
  - gojo_transform (0.87, 30 ticks): the right leg lifted and set down behind him, the right arm up before him and drawn back,
    into the wide low stance of the user's picture (12), held half a second (22), back.
  - gojo_m1_4_air / gojo_m1_v5 (0.87): the fourth M1 off the ground and whoever it lands on.
  - gojo_m1_1..4: right hook (3), left hook (3), right uppercut (4), the turning kick of the user's video (7: right knee
    up, down on that foot, the left leg swung round through the target); gojo_m1_v1..4 whoever they land on.
    Ticks = combat/AkazaM1.java; each opens where the one before leaves him. The poses: gojo_ik.py -> gojo_poses.py.
  0.85: ability 1 (Z), ticks = combat/GojoComboSystem.java:
  - gojo_s1: the right fist in the stomach (6), a hop back (12-18); then "Mossa1.mp4" (30 frames a second, tick = 26 +
    (frame - 2) / 1.5): nineteen blows (33...114), the fist held back (119), the last one (125), he looks after it, up again.
  - gojo_s1_miss: only the first punch, at nobody;  gojo_s1_victim: bent over with the right hand on the stomach, beaten
    about, thrown to its right, on its back, up again;  gojo_s1_dead: it stays down.
"""
import math
import author as A
from author import Pose, J, Clip
from anims_m1 import RELAXED
from anims_pose import _arm, _legs, REAL_DELAYS
from anims_akaza import s, FAST_DELAYS
from anims_akaza_combo import reel
from gojo_poses import POSES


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


def gojo_block_start():
    keys = [(0.00, RELAXED(), None), (0.12, _guard(-0.15), "snap"), (0.20, _guard(), None)]
    return Clip("gojo_block_start", 0.20, keys, delays=REAL_DELAYS)


def gojo_block_hold():
    a, b = _guard(), _guard(0.1)
    return Clip("gojo_block_hold", 1.2, [(0.00, a, None), (0.6, b, None), (1.2, a, None)], loop=True)


def gojo_block_impact():
    keys = [(0.00, _guard(), None), (0.06, _guard(1.0), "snap"), (0.18, _guard(0.6), None), (0.35, _guard(), None)]
    return Clip("gojo_block_impact", 0.35, keys, delays=REAL_DELAYS)


def _glide(k=0.0):
    """The dash: bent a little forward, the right leg a little behind, the left arm out in front and a little down,
    the right arm out to the right, its elbow bent forward (0.85); k = a small sway while he runs."""
    return _pose(_arm("L", 66 + 3 * k, yaw=4, roll=-6, flex=22), _arm("R", 20, yaw=-6, roll=-74 - 3 * k, flex=52),
                 Root=J(pitch=-20 - 2 * k, pos=(0, 0.02, -0.12)), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=22),
                 Thigh_L=J(pitch=34 + 3 * k, yaw=-4, roll=6), Leg_L=J(flex=48),
                 Thigh_R=J(pitch=-26 - 3 * k, yaw=4, roll=-6), Leg_R=J(flex=36))


def gojo_dash():
    launch = _glide().merged(Pose(Root=J(pitch=-26, pos=(0, -0.02, -0.18)), Leg_L=J(flex=66)))
    keys = [(0.00, RELAXED(), None), (s(1.2), launch, "snap"), (s(3), _glide(), None)]
    t, k = 3, 1
    while t + 3 <= 13:
        t += 3
        keys.append((s(t), _glide(k), None))
        k = -k
    keys += [(s(14), _glide(), None), (s(20), RELAXED(), "slow")]
    return Clip("gojo_dash", s(20), keys, delays=REAL_DELAYS)


def gojo_dash_punch():
    """From the dash pose: the right fist drawn back by the hip, a straight right driven forward at 4, held, back to idle."""
    draw = _pose(_arm("R", -20, yaw=0, roll=-30, flex=112), _arm("L", 62, yaw=10, roll=-8, flex=40), _legs(True, 0.45),
                 Root=J(yaw=-14, pitch=-10, pos=(0, 0.0, -0.18)), Torso=J(yaw=-8, pitch=-4), Chest=J(yaw=-12, pitch=-2), Head=J(yaw=14, pitch=8))
    hit = _pose(_arm("R", 88, yaw=8, roll=-2, flex=0, sh=(10, 12)), _arm("L", -8, yaw=0, roll=-28, flex=110),
                Root=J(yaw=26, pitch=-12, pos=(0, 0.22, -0.18)), Torso=J(yaw=12, pitch=-4), Chest=J(yaw=16, pitch=-3), Head=J(yaw=-28, pitch=6),
                Thigh_L=J(pitch=52, yaw=-8, roll=8), Leg_L=J(flex=66), Thigh_R=J(pitch=-28, yaw=8, roll=-6), Leg_R=J(flex=12))
    keys = [(0.0, _glide(), None), (s(2.5), draw, None), (s(4), hit, "snap"), (s(8), hit, None), (s(16), IDLE(), "slow")]
    return Clip("gojo_dash_punch", s(16), keys, delays=FAST_DELAYS)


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


def gojo_transform():
    return _keys("gojo_transform", 30, [(0, IDLE(), None), (3.2, "t_lift", "snap"), (4.4, "t_lift", None), (6.2, "t_front", "snap"), (7.6, "t_front", None), (9.6, "t_over", "snap"), (12.4, "t_pose", None), (17, "t_sway", None), (22, "t_pose", None),
                                        (30, IDLE(), None)])


def gojo_m1_1():
    return _keys("gojo_m1_1", LEN1, [(0, IDLE(), None), (1.4, "h1_load", None), (3, "h1_hit", "snap"), (4.4, "h1_end", None), (7, "h2_load", None), (LEN1, IDLE(), "slow")])


def gojo_m1_2():
    return _keys("gojo_m1_2", LEN2, [(0, "h2_load", None), (1.2, "h2_load", None), (3, "h2_hit", "snap"), (4.4, "h2_end", None), (7, "u_load", None), (LEN2, IDLE(), "slow")])


def gojo_m1_3():
    return _keys("gojo_m1_3", LEN3, [(0, "u_load", None), (1.8, "u_dip", None), (4, "u_hit", "snap"), (5.6, "u_top", None), (8, "k_go", None), (LEN3, IDLE(), "slow")])


def gojo_m1_4():
    """The kick, at the speed of the video (tick = (frame - 1.5) / 1.5): struck at 7, held to 10, through, down, up straight."""
    return _keys("gojo_m1_4", LEN4, [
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


def gojo_m1_4_air():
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
    return _Air("gojo_m1_4_air", s(26), [(s(t), _p(p) if isinstance(p, str) else p, e) for t, p, e in k], delays=QUICK)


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


def gojo_m1_v1():
    return _victim("gojo_m1_v1", 17, _hooked())


def gojo_m1_v2():
    return _victim("gojo_m1_v2", 17, [(t, p.mirrored(), e) for t, p, e in _hooked()])


def gojo_m1_v3():
    """Under the chin: the head snapped back, up on its toes."""
    return _victim("gojo_m1_v3", 18, [
        (0, reel(-10, head=-6, knees=0.4, arms=(44, 20, 70), step=12), None),
        (0.6, reel(30, head=58, knees=0.05, arms=(4, 40, 40), step=6, lift=0.10), "snap"), (2.4, reel(40, head=62, knees=0.05, arms=(-8, 58, 26), step=8, lift=0.20), None),
        (5, reel(34, head=44, knees=0.25, arms=(0, 60, 30), step=16, lift=0.0), None), (9, reel(18, head=20, knees=0.4, arms=(20, 44, 50), step=16), None)])


def gojo_m1_v4():
    """Folded over the shin for the instant the kick stays in it, then off backwards through the air, on its back."""
    fold = reel(-70, turn=-14, side=10, head=-12, knees=0.45, arms=(72, 24, 14), step=10)
    held = reel(-78, turn=-16, side=12, head=-16, knees=0.5, arms=(80, 26, 10), step=10, lift=0.04)
    out = reel(-46, turn=-8, side=4, head=-24, knees=0.3, arms=(84, 22, 10), step=4).merged(Pose(Thigh_R=J(pitch=62, roll=-6), Leg_R=J(flex=20), Thigh_L=J(pitch=54, roll=8), Leg_L=J(flex=30)))
    air = out.merged(Pose(Root=dict(out["Root"], pitch=34, lift=0.12)))
    back = reel(10, head=10, knees=0.2, arms=(110, 40, 20), step=4).merged(Pose(Root=J(pitch=72, lift=0.10), Thigh_R=J(pitch=34, roll=-8), Leg_R=J(flex=36), Thigh_L=J(pitch=22, roll=10), Leg_L=J(flex=50)))
    return Clip("gojo_m1_v4", s(24), [(0, reel(-10, head=0, knees=0.4, arms=(44, 20, 70), step=12), None), (s(0.6), fold, "snap"), (s(1.2), held, None), (s(2.2), out, "snap"),
                                      (s(3.4), air, None), (s(6), back, None), (s(24), back, None)], delays=QUICK)


def gojo_m1_v5():
    """0.87: the heel on its head: folded and driven into the ground face down, a short bounce; it lies there, up again."""
    from anims_akaza_compass import _flat

    def flat(**o):
        p = _flat(**o)
        return p.merged(Pose(Root=dict(p["Root"], py=-0.85)))

    kneel = _pose(_arm("R", 78, roll=-14, flex=16), _arm("L", 78, roll=-14, flex=16), Root=J(pitch=-74, pos=(0, -0.6, -0.2)), Torso=J(pitch=-2), Chest=J(pitch=8), Head=J(pitch=10),
                  Thigh_R=J(pitch=70, roll=-8), Leg_R=J(flex=80), Thigh_L=J(pitch=58, roll=8), Leg_L=J(flex=78))
    k = [(0, reel(-20, head=-30, knees=0.5, arms=(40, 24, 60), step=12), None), (0.8, reel(-100, head=-50, knees=0.9, arms=(30, 44, 20), step=14), "snap"),
         (1.8, flat(arms=92, legs=6), "snap"), (3.6, flat(lift=0.18, head=24, arms=70, legs=-24, spread=46), None), (5.4, flat(arms=118, legs=2), None),
         (6.4, flat(lift=0.03, head=10, arms=110, legs=-6), None), (7.4, flat(arms=114), None), (32, flat(arms=114), None),
         (37, kneel, "slow"), (42, reel(-52, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow"), (48, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")]
    return Clip("gojo_m1_v5", s(48), [(s(t), p, e) for t, p, e in k], delays=QUICK)


# ============================================================================ 0.85: ability 1
#: what each blow of phase two is: {tick, arm, pose drawn back, pose of the blow, pose after it}
S1_BLOWS = ((33, "R", "z_rload", "z_rwide", "z_rend"), (41, "R", "z_rload", "z_rstr", None), (45, "L", "z_rlow0", "z_rlow", None), (48, "R", "z_rload", "z_rstr", None),
            (51, "L", "z_rlow0", "z_rlow", None), (55, "L", "z_rup", "z_rover", None), (57, "R", None, "z_rlow", None), (61, "L", "z_rlow0", "z_rlow", None),
            (64, "R", "z_rload", "z_rwide", "z_rend"),
            (71, "L", "z_rload", "h1_hit", None), (73, "R", None, "z_rlow", None), (80, "L", "z_rload", "h1_hit", "h1_end"), (84, "R", "z_rload", "h1_hit", None),
            (87, "L", None, "h1_hit", None), (89, "R", None, "h1_hit", "h1_end"), (93, "L", "z_rload", "h1_hit", None),
            (98, "R", "z_rload", "z_rwide", "z_rend"), (105, "L", "z_rload", "z_rwide", "z_rend"), (114, "L", "z_rup", "z_rwide", "z_rend"))
S1_HIT, S1_FIN, S1_LAND, S1_LEN, S1_GETUP, S1_VLEN, S1_MISS = 6, 125, 139, 156, 162, 178, 24
#: 0.199 (the user's wish): the blows 1.1 times as fast: all of the above is written at the pace of the video, S1_NOW = the ticks of
#: GojoComboSystem.BLOWS at which they really fall; what comes after them (the fist held back, the last blow...) is 7 ticks sooner.
S1_NOW = (33, 40, 44, 47, 49, 53, 55, 59, 61, 68, 70, 76, 80, 82, 84, 88, 92, 99, 107)


def _quick(t):
    was = [b[0] for b in S1_BLOWS]
    if t <= was[0]:
        return t
    if t >= was[-1]:
        return t - (was[-1] - S1_NOW[-1])
    i = max(n for n, b in enumerate(was) if b <= t)
    return S1_NOW[i] + (S1_NOW[i + 1] - S1_NOW[i]) * (t - was[i]) / (was[i + 1] - was[i])


def gojo_s1():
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
    return _keys("gojo_s1", _quick(S1_LEN), [(_quick(t), p, e) for t, p, e in k])


def gojo_s1_miss():
    return _keys("gojo_s1_miss", S1_MISS, [(0, IDLE(), None), (3.2, "z_load", None), (4.4, "z_load", None), (S1_HIT, "z_gut", "snap"), (9, "z_gut2", None), (S1_MISS, IDLE(), None)])


def _down(**o):
    import anims_akaza_legs
    return anims_akaza_legs._lying(**o)


def gojo_s1_victim():
    k = []

    def key(t, p, shape=None):
        k.append((s(_quick(t)), _p(p) if isinstance(p, str) else p, shape))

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
    return Clip("gojo_s1_victim", s(_quick(S1_VLEN)), k, delays=QUICK)


def gojo_s1_dead():
    return Clip("gojo_s1_dead", s(40), [(0.0, _down(), None), (s(40), _down(), None)])


# ============================================================================ 0.88: ability 2
S2_H1, S2_H2, S2_ELBOW, S2_PART4, S2_BURST, S2_PART5, S2_PULL, S2_PART6, S2_POSE, S2_PUNCH, S2_HIT, S2_BOOM, S2_KNEEL, S2_LEN, S2_FREE, S2_VLEN, S2_MISS = \
    6, 13, 23, 47, 53, 68, 74, 84, 89, 130, 133, 143, 161, 171, 183, 193, 22


def gojo_s2():
    """Two hooks, a quarter turn and the elbow; the arm drawn back and lit; the stance of the picture, waiting; the fist."""
    return _keys("gojo_s2", S2_LEN, [
        (0, IDLE(), None), (3.4, "h1_load", None), (4.3, "h1_load", None), (S2_H1, "h1_hit", "snap"), (7.4, "h1_end", None), (10.6, "h2_load", None), (11.4, "h2_load", None),
        (S2_H2, "h2_hit", "snap"), (14.4, "h2_end", None), (17.2, "x_turn", None), (18, "x_turn", None), (19.8, "x_look", None), (21.6, "x_cock", None), (S2_ELBOW, "x_elbow", "snap"),
        (25.5, "x_elbow2", None), (28.5, "x_elbow2", None), (36, "x_after", None), (45, "x_after", None), (52, "x_draw", None), (60, "x_draw2", None), (S2_PART5 + 4, "x_draw", None),
        (S2_PART6, "x_draw2", None), (S2_POSE, "x_photo", None), (109.71, "x_photo2", None), (S2_PUNCH, "x_photo2", None), (S2_HIT, "x_punch", "snap"), (S2_BOOM, "x_punch2", None),
        (S2_BOOM + 2.2, "x_recoil", None), (S2_BOOM + 9, "x_recoil", None), (S2_LEN, IDLE(), None)])


def gojo_s2_miss():
    return _keys("gojo_s2_miss", S2_MISS, [(0, IDLE(), None), (3.4, "h1_load", None), (4.3, "h1_load", None), (S2_H1, "h1_hit", "snap"), (7.6, "h1_end", None), (S2_MISS, IDLE(), None)])


def gojo_s2_victim():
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
    key(74.71, "y_lift")
    key(78.29, "y_bow")
    key(S2_PART6, "y_bow2")
    key(106.86, "y_bow")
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
    return Clip("gojo_s2_victim", s(S2_VLEN), k, delays=QUICK)


def gojo_s2_dead():
    """From its two knees over on its face."""
    from anims_akaza_compass import _flat
    p = _flat(arms=104, legs=2)
    flat = p.merged(Pose(Root=dict(p["Root"], py=-0.85)))
    return Clip("gojo_s2_dead", s(40), [(0.0, _p("y_both"), None), (s(3), _p("y_both2"), None), (s(10), flat, "snap"), (s(40), flat, None)], delays=QUICK)


# ============================================================================ 0.136: the red variant of ability 2, ticks from its cut (combat/GojoRedSystem.java)
R_SLOW, R_BALL, R_FILM, R_SHOT, R_HIT, R_KNEEL, R_DOWN, R_UP, R_LEN, R_FREE = 8, 22, 32, 83, 88, 106, 108, 117, 138, 158
R_VLEN = R_FREE + 10


def _hung(name, turn=180.0, lift=None):
    """A pose of his turned over about the way he faces, off the ground."""
    p = _p(name)
    return p.merged(Pose(Root=dict(A.turned(p["Root"], lambda m: A.ry(math.radians(turn)) @ m), lift=R_LIFT if lift is None else lift)))


R_LIFT = 0.96  # (his head half a block off the ground)


def gojo_s2_red():
    """Head down half a block off the ground, the right hand before his face; the red; over on his feet as he sinks, down as at the end of ability 4."""
    fall = lambda k: _p("g_fall").merged(Pose(Root=dict(_p("g_fall")["Root"], roll=180.0 * k, lift=R_LIFT * k)))
    k = [(0, _hung("r_hang"), None), (16, _hung("r_hang2"), None), (R_FILM - 1.6, _hung("r_hang"), None), (R_FILM - 0.8, _hung("r_face0"), None),
         (R_FILM + 21, _hung("r_face1"), None), (R_SHOT - 1, _hung("r_face2"), None), (R_SHOT + 0.6, _hung("r_hang"), None), (R_SHOT + 3.4, _hung("r_draw"), None),
         (R_HIT - 0.3, _hung("r_push"), "snap"), (R_HIT + 1.2, _hung("r_push"), None), (R_HIT + 3.4, _hung("r_shot"), "snap"), (R_HIT + 6, _hung("r_shot"), None),
         (R_HIT + 13, fall(0.42), None), (R_DOWN - 1.5, "g_fall", None), (R_DOWN + 0.4, "g_land", "snap"), (R_DOWN + 3.5, "g_land2", None), (R_UP, "g_land2", None), (R_UP + 13, IDLE(), None), (R_LEN, IDLE(), None)]
    return _Sky(-1, R_DOWN - 1, "gojo_s2_red", s(R_LEN), [(s(t), _p(p) if isinstance(p, str) else p, e) for t, p, e in k], delays=QUICK)


def gojo_s2_red_victim():
    """Still sliding from the blast, slower and slower; its back to him all through; struck from behind it bends back, then the end of ability 2."""
    p = lambda n: _p(n)
    k = [(0, p("y_slide"), None), (R_SLOW, p("y_slide"), None), (R_BALL, p("y_both0"), None), (R_SHOT, p("y_both0"), None), (R_HIT - 0.5, p("y_both0"), None),
         (R_HIT + 0.4, p("y_bow2"), "snap"), (R_HIT + 3, p("y_bow"), None), (R_HIT + 8, p("y_slide"), None), (R_HIT + 11, p("y_slide"), None),
         (R_KNEEL - 3.6, p("y_both0"), None), (R_KNEEL, p("y_both"), None), (R_KNEEL + 10, p("y_both2"), None), (R_FREE - 3, p("y_both"), None), (R_FREE + 3.5, p("y_drop"), None),
         (R_VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")]
    return Clip("gojo_s2_red_victim", s(R_VLEN), [(s(t), q, e) for t, q, e in k], delays=QUICK)


# ============================================================================ 0.94: ability 4, the counter, done again (ticks = combat/GojoCounterSystem.java)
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


def gojo_s4():
    """The stance: the right foot slid back as in the parry (0.96), the forearm up; held half a second; back (nobody came)."""
    return _keys("gojo_s4", S4_LOCK, [(0, IDLE(), None), (1.6, "g_guard0", None), (S4_SET, "g_guard", "snap"), (9, "g_guard2", None), (S4_WINDOW, "g_guard", None), (S4_IDLE, IDLE(), None), (S4_LOCK, IDLE(), None)])


def _aside(name):
    """A pose written the way he hangs behind it, seen from the way he faces in the end."""
    p = _p(name)
    return p.merged(Pose(Root=A.turned(p["Root"], lambda m: A.rz(math.radians(-S4_SWEEP)) @ m, near=-S4_SWEEP + 50)))


def s4_frame(f):
    """A frame of "Counter-Video2.mp4" (30 a second) as a tick."""
    return S4_KICK + f / 1.5


def gojo_s4_hit():
    """Behind it, off the ground (two); the stride, wound up, the right leg into it and round to the left with it, let go of (four);
    straight down, on bent knees, his open hands at his sides (five); up again."""
    f = s4_frame
    k = [(0, _aside("g_loom"), None), (S4_ZOOM, _aside("g_loom"), None), (S4_TURN + 2, _aside("g_loom2"), None), (S4_TURN + 8, _aside("g_run"), None),  # (out of the picture)
         (S4_KICK, _aside("g_run"), None), (f(5), _aside("g_run"), None), (f(12), _aside("g_run2"), None), (f(15), _aside("g_wind"), None),
         (S4_HIT, _aside("g_hit"), "snap"), (f(18.6), _aside("g_hit"), None), (f(20.5), _aside("g_carry"), None), (f(23.5), _aside("g_carry2"), None),
         (f(25.3), _aside("g_carry3"), None), (S4_FLING, _aside("g_out"), "snap"), (S4_LAND, _aside("g_out2"), None), (S4_DROP - 1, _aside("g_out2"), None),
         (S4_DROP + 0.6, "g_fall", None), (S4_DOWN, "g_land", "snap"), (S4_DOWN + 3, "g_land2", None), (S4_UP, "g_land2", None), (S4_UP + 13, IDLE(), None), (S4_LEN, IDLE(), None)]
    keys = [(s(t), _p(n) if isinstance(n, str) else n, e) for t, n, e in k]
    return _Sky(-1, S4_DOWN - 1, "gojo_s4_hit", s(S4_LEN), keys, delays=QUICK)


def gojo_s4_victim():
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
    return _Sky(S4_HIT, S4_LAND - 1, "gojo_s4_victim", s(S4_VLEN), k, delays=QUICK)


def gojo_s4_dead():
    down = Pose(Root=J(pitch=-88), Torso=J(pitch=8), Chest=J(pitch=8), Head=J(pitch=16, yaw=-20), Arm_R=J(pitch=132, roll=-26), Hand_R=J(flex=24), Arm_L=J(pitch=146, roll=30), Hand_L=J(flex=30),
                Thigh_R=J(pitch=0, roll=-8), Leg_R=J(flex=10), Thigh_L=J(pitch=12, roll=10), Leg_L=J(flex=26))
    return Clip("gojo_s4_dead", s(40), [(0.0, down, None), (s(40), down, None)])


# ============================================================================ 0.126: ability 3 (C), ticks = combat/GojoShotSystem.java
S3_READY, S3_LEAVE, S3_AFTER = 12, 2, 24


def gojo_s3_charge():
    """The hand before the chest, then the arm straight out, side on, the sphere growing on it (held longer than needed: gojo_s3_hold takes over at S3_READY)."""
    return _keys("gojo_s3_charge", 40, [(0, IDLE(), None), (4.2, "q_gather", None), (5.2, "q_gather", None), (S3_READY - 1.5, "q_aim", None), (40, "q_aim", None)])


# 0.163: the one of the ultimate: the ticks of its film (GojoShotSystem: FRAME, DRAW, AIM)
U3_FRAME, U3_OUT, U3_AIM = 7, 29, 50


def gojo_u3_face():
    """The hand comes up before the chin and stays there, the sphere off it (out of however he stood: the transition of BGAnimations; longer than needed: gojo_u3_draw takes over)."""
    return _keys("gojo_u3_face", 40, [(0, "p_face", None), (U3_OUT - U3_FRAME, "p_face2", None), (40, "p_face2", None)])


def gojo_u3_draw():
    """From there evenly out into the pose of the third ability, there as the camera is back (gojo_s3_hold takes over)."""
    return _keys("gojo_u3_draw", 40, [(0, "p_face2", None), (U3_AIM - U3_OUT - 1, "q_aim", None), (40, "q_aim", None)])


def gojo_s3_hold():
    """As long as the key is down: he breathes, the arm gives a little under what it holds."""
    return Clip("gojo_s3_hold", s(40), [(0.0, _p("q_aim"), None), (s(20), _p("q_aim2"), None), (s(40), _p("q_aim"), None)], loop=True)


def gojo_s3():
    """Let go: a short thrust, the arm thrown up by the shot, back."""
    return _keys("gojo_s3", S3_AFTER, [(0, "q_aim", None), (S3_LEAVE - 0.4, "q_push", "snap"), (S3_LEAVE + 2.0, "q_shot", "snap"), (S3_LEAVE + 6, "q_shot", None), (S3_LEAVE + 13, "q_rest", None), (S3_AFTER, IDLE(), None)])


M1S = [gojo_m1_1, gojo_m1_2, gojo_m1_3, gojo_m1_4, gojo_m1_4_air, gojo_m1_v5, gojo_m1_v1, gojo_m1_v2, gojo_m1_v3, gojo_m1_v4]
# ============================================================================ 0.131: the ultimate, ticks = combat/GojoHonoredSystem.java
U_LIGHT, U_RISE, U_FLOAT, U_SPREAD, U_EYES, U_COLUMN, U_FADE, U_VIDEO, U_BACK, U_DROP, U_DOWN, U_UP, U_LEN = 28, 58, 104, 126, 158, 180, 228, 244, 369, 389, 394, 404, 418


def _honored(name, own):
    """own = as he sees himself (spread out from above while the others still see him lying there); the clip runs a tick behind the film."""
    v = lambda frame: U_VIDEO + frame / 1.5  # (frames of "HonoredOneAnimation", 30 a second)
    k = [(0, IDLE(), None), (3, IDLE(), None), (18, "w_look", None), (U_RISE, "w_look2", None), (U_RISE + 13, "w_go", None), (U_RISE + 29, "w_half", None), (U_RISE + 44, "w_lie", None)]
    lie = lambda a, b: [(t, "w_lie", None) for t in range(a, b, 14)]  # (arms and legs still: the user's wish)
    if own:
        k += [(U_FLOAT + 10, "w_lie", None), (U_SPREAD - 1.6, "w_lie", None), (U_SPREAD - 1.2, "w_wide", None), (U_SPREAD + 15, "w_wide2", None), (U_EYES, "w_wide", None), (U_COLUMN - 1.6, "w_wide", None), (U_COLUMN - 1.2, "w_lie", None)]
        k += lie(U_COLUMN + 13, U_FADE)
    else:
        k += lie(U_FLOAT + 10, U_FADE)
    k += [(U_VIDEO - 4.4, "w_lie", None), (U_VIDEO - 4, "w_h0", None), (v(3), "w_h0", None), (v(26), "w_h1", None), (v(54), "w_h1", None), (v(66), "w_h2", None), (v(84), "w_h2", None), (v(110), "w_h3", None), (v(164), "w_h2", None),
          (U_BACK + 8, "w_h3", None), (U_DROP, "w_h3", None), (U_DROP + 2, "g_fall", None), (U_DOWN - 0.6, "g_fall", None), (U_DOWN + 0.6, "g_land", "snap"), (U_DOWN + 4, "g_land2", None), (U_LEN - 1, IDLE(), None), (U_LEN, IDLE(), None)]
    keys = [(s(t), _p(p) if isinstance(p, str) else p, e) for t, p, e in k]
    return _Sky(U_RISE - 1, U_DOWN - 1, name, s(U_LEN), keys, delays=QUICK)


def gojo_ult():
    return _honored("gojo_ult", False)


def gojo_ult_self():
    return _honored("gojo_ult_self", True)


# ============================================================================ 0.146: his ultimate's Z, the domain, ticks = combat/GojoVoidSystem.java
D_BLACK, D_VOICE, D_FILM, D_BOW, D_WHITE, D_OPEN, D_LEN = 98, 112, 159, 343, 370, 384, 390


def gojo_u1():
    """The hand up beside the head and held; a little lower, slowly (three); so it stays; both arms down while the film shows the other one (0.153: at the cut itself the old pose was still seen for a moment), the head bows (five) by ten degrees; idle behind the white."""
    k = [(0, IDLE(), None), (3.5, "d_go", None), (8.5, "d_sign", "snap")]
    k += [(t, "d_sign2" if i % 2 == 0 else "d_sign", None) for i, t in enumerate(range(26, D_BLACK, 18))]
    k += [(D_VOICE, "d_sign", None), (D_VOICE + 24, "d_low", None), (D_FILM + 45, "d_low", None), (D_FILM + 60, "d_down", None), (D_BOW + 4, "d_down", None), (D_BOW + 20, "d_bow", None),
          (D_WHITE + 6, "d_bow", None), (D_OPEN - 4, IDLE(), None), (D_LEN, IDLE(), None)]
    return _keys("gojo_u1", D_LEN, k)


def gojo_u1_strip():
    """0.151: himself in the strip (client/fx/GojoVoidFx draws him with it, side on): the head hanging; the face comes round to the camera while the hand goes up; still from 28 on."""
    return _keys("gojo_u1_strip", 40, [(0, "s_down", None), (8.5, "s_down2", None), (13, "s_lift", None), (18, "s_sign2", None), (24, "s_sign", None), (28, "s_sign", None), (40, "s_sign", None)])


def gojo_u1_bowed():
    """In the void: idle, the head hanging by thirty degrees (torso and chest with it)."""
    p = lambda b: RELAXED().merged(Pose(Root=J(pos=(0, 0, -0.025 - 0.004 * b)), Torso=J(pitch=-2 - b), Chest=J(pitch=-2 - b), Head=J(pitch=-26 + 2 * b)))
    return Clip("gojo_u1_bowed", s(60), [(0.0, p(0), None), (s(30), p(1), None), (s(60), p(0), None)], loop=True)


def gojo_u1_wake():
    """0.154: it has broken: the same pose, held: the game itself leads it over into each one's own idle (BGAnimations.wake; GojoVoidSystem.WAKE = this and the two ticks of its transition)."""
    p = gojo_u1_bowed().keys[0][1]
    return Clip("gojo_u1_wake", s(38), [(0.0, p, None), (s(38), p, None)])


# ---- 0.188: the second ability of his ultimate, the blue (combat/GojoBlueSystem.java): the video from BLUE_FROM on, two times as fast as it is
# (tick = BLUE_FROM + 10 * second), then without a stop into the pose of the user's picture; the sphere leaves the hand at BLUE_LEAVE
BLUE_FROM, BLUE_LEAVE, BLUE_AFTER = 4, 40, 16


def gojo_u2():
    v = lambda sec: BLUE_FROM + 10 * sec
    k = [(0, IDLE(), None), (v(0), "i_00", None), (v(.33), "i_03", None), (v(.5), "i_05", None), (v(.7), "i_07", None), (v(.9), "i_09", None), (v(1.12), "i_11", None), (v(1.32), "i_13", None),
         (v(1.5), "i_15", None), (v(1.7), "i_17", None), (v(2.05), "i_20", None), (v(2.5), "i_26", None), (BLUE_LEAVE - 5, "i_draw", None), (BLUE_LEAVE, "i_out", None), (BLUE_LEAVE + 6, "i_hold", None), (56, "i_hold", None)]
    return _keys("gojo_u2", 56, k)


def gojo_u2_hold():
    return Clip("gojo_u2_hold", s(44), [(0.0, _p("i_hold"), None), (s(22), _p("i_hold2"), None), (s(44), _p("i_hold"), None)], loop=True)


def gojo_u2_end():
    """The hand still out while the sphere shrinks (it is torn back as it bursts: BGAnimations.flow brings him here from wherever he was)."""
    return _keys("gojo_u2_end", BLUE_AFTER, [(0, "i_hold", None), (4, "i_shut", None), (7, "i_shut", None), (BLUE_AFTER, IDLE(), None)])


def gojo_u2_victim():
    c = Clip("gojo_u2_victim", s(36), [(0.0, _p("i_v"), None), (s(18), _p("i_v2"), None), (s(36), _p("i_v"), None)], loop=True)
    c.grounded = False
    return c


# ---- 0.190: the last ability of his ultimate, the purple sphere (combat/GojoPurpleSystem.java): the hands joined at once; while the two spheres come
# together the left arm goes out and the right hand is laid on it (there at PURPLE_MEET); held; the blow back as it leaves
PURPLE_MOVE, PURPLE_MEET, PURPLE_FULL, PURPLE_AFTER = 3, 19, 39, 18
LEGS_DOWN, LEGS_LEN = 34, 90


class _Paced(Clip):
    """0.194: between PURPLE_MOVE and PURPLE_MEET his arms keep the pace of the two spheres (GojoPurpleSystem.nearing): the keys there say how much of the way is done, not when."""
    def value(self, joint, ch, t):
        a, b = s(PURPLE_MOVE), s(PURPLE_MEET)
        if a < t < b:
            u = (t - a) / (b - a)
            t = a + (b - a) * u * (0.15 + 0.85 * u * u)
        return super().value(joint, ch, t)


def gojo_u4():
    k = [(0, "n_join", None), (PURPLE_MOVE - 1, "n_join", None), (PURPLE_MOVE + 3, "n_rise", None), (PURPLE_MOVE + 7, "n_up", None), (PURPLE_MOVE + 11.5, "n_fall", None), (PURPLE_MEET, "n_aim", None), (PURPLE_MEET + 2, "n_aim2", None), (PURPLE_MEET + 9, "n_aim", None), (PURPLE_FULL - 2, "n_aim", None),
         (PURPLE_FULL, "n_aim2", None), (PURPLE_FULL + 12, "n_aim", None)]
    return _Paced("gojo_u4", s(PURPLE_FULL + 12), [(s(t), _p(p), e) for t, p, e in k], delays={})


def gojo_u4_hold():
    return Clip("gojo_u4_hold", s(40), [(0.0, _p("n_aim"), None), (s(20), _p("n_aim2"), None), (s(40), _p("n_aim"), None)], loop=True)


def gojo_u4_end():
    return _keys("gojo_u4_end", PURPLE_AFTER, [(0, "n_aim2", None), (2.5, "n_back", None), (7, "n_back", None), (PURPLE_AFTER, IDLE(), None)])


def _legs(over, bend=0.0, slack=0.0):
    """Only the legs of whoever it was: tipped over backwards about the heels by 'over' degrees; bend = the knees giving way."""
    a = math.radians(over)
    return RELAXED().merged(Pose(Root=J(pitch=over, pos=(0, -0.74 * math.sin(a), 0.74 * (math.cos(a) - 1) + 0.12 * math.sin(a) - 0.04 * bend)), Torso=J(), Chest=J(), Head=J(),
                                 Thigh_R=J(pitch=16 * bend - 3 * slack, roll=-3 - 5 * slack), Leg_R=J(flex=34 * bend + 3), Thigh_L=J(pitch=11 * bend + 3 * slack, roll=3 + 8 * slack), Leg_L=J(flex=26 * bend + 3)))


def gojo_u4_stand():
    """The sphere is still over them: they stand."""
    return Clip("gojo_u4_stand", s(40), [(0.0, _legs(0), None), (s(20), _legs(0.8), None), (s(40), _legs(0), None)], loop=True)


def gojo_u4_legs():
    """Slowly over backwards (on the ground at LEGS_DOWN), a little up again, still."""
    k = [(0, _legs(0), None), (6, _legs(2, .25), None), (12, _legs(7, .45), None), (18, _legs(18, .5), None), (24, _legs(37, .42), None), (29, _legs(60, .28), None), (LEGS_DOWN, _legs(90, .05), None), (LEGS_DOWN + 3, _legs(86, .16, .4), None),
         (LEGS_DOWN + 7, _legs(90, .02, 1), None), (LEGS_LEN, _legs(90, .02, 1), None)]
    c = _keys("gojo_u4_legs", LEGS_LEN, k)
    c.grounded = False
    return c


def gojo_u4_dead():
    c = _keys("gojo_u4_dead", 60, [(0, _legs(90, .02, 1), None), (60, _legs(90, .02, 1), None)])
    c.grounded = False
    return c


GOJO = [gojo_u4, gojo_u4_hold, gojo_u4_end, gojo_u4_stand, gojo_u4_legs, gojo_u4_dead, gojo_u2_victim, gojo_u2, gojo_u2_hold, gojo_u2_end, gojo_u3_face, gojo_u3_draw, gojo_u1, gojo_u1_strip, gojo_u1_bowed, gojo_u1_wake, gojo_block_start, gojo_block_hold, gojo_block_impact, gojo_dash, gojo_dash_punch, gojo_transform] + M1S + [gojo_s1, gojo_s1_miss, gojo_s1_victim, gojo_s1_dead, gojo_s2, gojo_s2_miss, gojo_s2_victim, gojo_s2_dead, gojo_s2_red, gojo_s2_red_victim, gojo_s3_charge, gojo_s3_hold, gojo_s3, gojo_s4, gojo_s4_hit, gojo_s4_victim, gojo_s4_dead, gojo_ult, gojo_ult_self]
