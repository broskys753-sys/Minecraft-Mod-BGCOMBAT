"""The blade demon (v0.1 of Battlegrounds Blades): the transformation and the M1 slashes with the forearm blades.

bl_transform (30 ticks): hunched over in pain, arms crossed, trembling - tick 11 the arms are flung out and down
  (the blades burst out of the forearms) - tick 17 the head is thrown back (the horns tear out of the forehead) -
  tick 19 the burst - settles into the stance.
bl_retract (12 ticks): the arms pulled in to the chest, the blades sink back in, relaxed again.

M1 (impact on the first active tick of CombatConfig.m1Startup = 4/4/5/8, airKickStartup = 8):
  m1_1 right forearm sweep across the front (right to left), m1_2 the left one (mirror),
  m1_3 both blades down in an X from high up, m1_4 arms crossed then flung wide open with a lunge (finisher),
  air_m1_1..3 the same in the air, m1_4_air_kick both blades chopped down from overhead.
"""
from author import Pose, J, Clip
from anims_m1 import G, RELAXED, DELAYS, SOFT_DELAYS


def s(t):
    return t / 20.0


# =========================================================================== transformation
def _hunch(k=1.0, shake=0.0):
    """Folded over in pain, the forearms crossed against the chest, fists clenched, head down."""
    return G(Root=J(pitch=-18 * k, roll=1.5 * shake, pos=(0, 0, -0.14 * k)), Torso=J(pitch=-10 * k), Chest=J(pitch=-10 * k, roll=-1.5 * shake),
             Head=J(pitch=-22 * k + 3 * shake),
             Shoulder_R=J(pitch=8 * k, yaw=-6), Shoulder_L=J(pitch=8 * k, yaw=6),
             Arm_R=J(pitch=62 * k, yaw=-58 * k, roll=-8), Hand_R=J(flex=118 * k + 10),
             Arm_L=J(pitch=58 * k, yaw=58 * k, roll=8), Hand_L=J(flex=118 * k + 10),
             Thigh_R=J(pitch=30 * k, yaw=10, roll=-10), Leg_R=J(flex=50 * k + 12), Thigh_L=J(pitch=30 * k, yaw=-10, roll=10), Leg_L=J(flex=50 * k + 12))


def _flung(k=1.0):
    """The arms flung out and down to the sides, palms open: the blades have just come out."""
    return G(Root=J(pitch=4 * k, pos=(0, 0, -0.10)), Torso=J(pitch=2), Chest=J(pitch=8 * k), Head=J(pitch=-6),
             Shoulder_R=J(yaw=-12 * k), Shoulder_L=J(yaw=12 * k),
             Arm_R=J(pitch=-4, yaw=14, roll=-62 * k), Hand_R=J(flex=6), Arm_L=J(pitch=-4, yaw=-14, roll=62 * k), Hand_L=J(flex=6),
             Thigh_R=J(pitch=20, yaw=12, roll=-16), Leg_R=J(flex=38), Thigh_L=J(pitch=20, yaw=-12, roll=16), Leg_L=J(flex=38))


def _roar():
    """Head thrown back (the horns), chest out, arms still wide and low."""
    return _flung(1.0).merged(Pose(Root=J(pitch=8, pos=(0, 0, -0.08)), Chest=J(pitch=14), Head=J(pitch=34),
                                   Arm_R=J(pitch=-14, roll=-54), Arm_L=J(pitch=-14, roll=54)))


def STANCE():
    """The blade demon's stance: low, forearms raised in front like guards, the blades pointing forward-down."""
    return G(Root=J(yaw=-10, pos=(0, 0, -0.10)), Torso=J(pitch=-6), Chest=J(pitch=-6, yaw=-4), Head=J(pitch=10, yaw=12),
             Arm_R=J(pitch=46, yaw=-10, roll=-20), Hand_R=J(flex=74),
             Arm_L=J(pitch=58, yaw=14, roll=16), Hand_L=J(flex=66),
             Thigh_R=J(pitch=22, yaw=14, roll=-12), Leg_R=J(flex=40), Thigh_L=J(pitch=30, yaw=-14, roll=12), Leg_L=J(flex=44))


def bl_transform():
    keys = [(0.0, RELAXED(), None), (s(5), _hunch(1.0), "slow")]
    for i, tk in enumerate(range(6, 10)):
        keys.append((s(tk), _hunch(1.0 + 0.05 * (i % 2), 1 if i % 2 else -1), None))
    keys += [(s(10), _hunch(1.1), None),
             (s(11), _flung(1.0), "snap"),
             (s(14), _flung(0.95), None),
             (s(16), _flung(1.0).merged(Pose(Head=J(pitch=-14))), None),
             (s(17), _roar(), "snap"),
             (s(21), _roar(), None),
             (s(26), STANCE(), "slow"),
             (s(30), STANCE(), None)]
    return Clip("bl_transform", s(30), keys, delays=SOFT_DELAYS)


def _sheathe(k=1.0, shake=0.0):
    """Forearms raised in front of the face, fists clenched and turned in, the body tense: pulling the blades in."""
    return G(Root=J(pitch=-6 * k, roll=1.2 * shake, pos=(0, 0, -0.08 * k)), Torso=J(pitch=-4 * k), Chest=J(pitch=-6 * k, roll=-1.2 * shake),
             Head=J(pitch=-14 * k + 2 * shake),
             Shoulder_R=J(pitch=6 * k, yaw=4), Shoulder_L=J(pitch=6 * k, yaw=-4),
             Arm_R=J(pitch=64 * k, yaw=26 * k, roll=-10), Hand_R=J(flex=128 * k),
             Arm_L=J(pitch=64 * k, yaw=-26 * k, roll=10), Hand_L=J(flex=128 * k),
             Thigh_R=J(pitch=18 * k, yaw=10, roll=-10), Leg_R=J(flex=30 * k + 12), Thigh_L=J(pitch=18 * k, yaw=-10, roll=10), Leg_L=J(flex=30 * k + 12))


def _bow(shake=0.0):
    """Head bowed, shaking it: the horns sinking back in."""
    return _sheathe(0.7).merged(Pose(Head=J(pitch=-30, yaw=8 * shake, roll=6 * shake), Chest=J(pitch=-10),
                                     Arm_R=J(pitch=30, yaw=10, roll=-14), Hand_R=J(flex=60), Arm_L=J(pitch=30, yaw=-10, roll=14), Hand_L=J(flex=60)))


def bl_retract():
    """26 ticks: arms up in front of the face (t4) - the blades slide back into the forearms, trembling (t5-14) -
    the head bows and shakes, the horns sink back (t13-20) - a breath out, relaxed (t26)."""
    keys = [(0.0, STANCE(), None), (s(4), _sheathe(1.0), "slow")]
    for i, tk in enumerate(range(6, 14, 2)):
        keys.append((s(tk), _sheathe(1.0 + 0.04 * (i % 2), 1 if i % 2 else -1), None))
    keys += [(s(14), _sheathe(0.9), None),
             (s(16), _bow(1), None), (s(18), _bow(-1), None), (s(20), _bow(0.5), None),
             (s(23), G(Chest=J(pitch=4), Head=J(pitch=8), Root=J(pos=(0, 0, -0.02))), "slow"),
             (s(26), RELAXED(), "slow")]
    return Clip("bl_retract", s(26), keys, delays=SOFT_DELAYS)


# =========================================================================== M1 building blocks
# Overlapping action for the slashes: the hips lead, the chest follows, the shoulder, the arm and finally the
# forearm (the blade) arrive last - the whip that makes a cut look heavy instead of an arm waved on its own.
SLASH_DELAYS = {
    "Root": 0.0, "Thigh_R": 0.0, "Thigh_L": 0.0, "Leg_R": 0.005, "Leg_L": 0.005,
    "Torso": 0.010, "Chest": 0.020, "Head": 0.028,
    "Shoulder_R": 0.024, "Shoulder_L": 0.024, "Arm_R": 0.030, "Arm_L": 0.030,
    "Hand_R": 0.038, "Hand_L": 0.038, "Tool_R": 0.040, "Tool_L": 0.040,
}


def BODY(turn=0.0, lean=0.0, crouch=0.0, shift=0.0, step=0.0, tilt=0.0, weight=None):
    """The whole body for a cut, in one call.
    turn  : degrees the shoulders face left (+) / right (-) of the target; shared by hips, waist and chest
    lean  : forward lean of the spine (degrees, + = forward)
    crouch: how low the hips sink (blocks)
    shift : weight across, + = over the right foot, - = over the left
    step  : hips driven forward (blocks)
    tilt  : side bend of the chest (+ = top to the right)
    The head keeps looking at the target (cancels most of the turn and of the lean), the knees bend with the
    crouch, more on the leg that carries the weight; the feet pivot with the hips.
    """
    r = shift if weight is None else weight
    root_yaw, torso_yaw, chest_yaw = turn * 0.45, turn * 0.22, turn * 0.33
    kr = 1.0 + max(0.0, r) * 6.0   # loaded leg bends more
    kl = 1.0 + max(0.0, -r) * 6.0
    base_knee = 30 + crouch * 210
    return Pose(
        Root=J(pitch=-lean * 0.45, yaw=root_yaw, roll=-shift * 60, pos=(shift, step, -0.06 - crouch)),
        Torso=J(pitch=-lean * 0.25, yaw=torso_yaw, roll=tilt * 0.4),
        Chest=J(pitch=-lean * 0.30, yaw=chest_yaw, roll=tilt * 0.6),
        Head=J(pitch=lean * 0.85 + 6, yaw=-turn * 0.82, roll=-tilt * 0.5),
        # the hips turn over the planted feet: the legs counter-rotate
        Thigh_R=J(pitch=16 + crouch * 90 * kr, yaw=12 - root_yaw * 0.7, roll=-10 + shift * 40), Leg_R=J(flex=base_knee * kr),
        Thigh_L=J(pitch=24 + crouch * 90 * kl, yaw=-12 - root_yaw * 0.7, roll=10 + shift * 40), Leg_L=J(flex=(base_knee + 6) * kl),
    )


def ARMS(**joints):
    return Pose(**joints)


def at(body, arms):
    return STANCE().merged(body).merged(arms)


# a free arm held as a guard in front of the chest, the blade along the forearm pointing forward-down
GUARD_R = dict(Shoulder_R=J(), Arm_R=J(pitch=50, yaw=6, roll=-18), Hand_R=J(flex=80))
GUARD_L = dict(Shoulder_L=J(), Arm_L=J(pitch=56, yaw=-10, roll=16), Hand_L=J(flex=74))


# =========================================================================== M1 1: right blade slash (impact t4)
# an oblique cut: the right blade raised high on the right, the chest wound right, weight on the right foot -> it
# comes down diagonally across the body to low on the left, hips first, blade last -> follow-through low left,
# weight onto the left foot -> back to the stance.
def r_slash_load(k=1.0):
    return at(BODY(turn=-30 * k, lean=-4, crouch=0.08, shift=0.035, tilt=-5),
              ARMS(Shoulder_R=J(pitch=-12, yaw=-12 * k), Arm_R=J(pitch=160, yaw=-30 * k, roll=-30), Hand_R=J(flex=52),
                   Shoulder_L=J(yaw=6), Arm_L=J(pitch=50, yaw=-10, roll=14), Hand_L=J(flex=92)))


def r_slash_whip(k=1.0):
    """Halfway: the hips already turning, the elbow coming down first, the blade still high behind it."""
    return at(BODY(turn=0, lean=6, crouch=0.11, shift=0.0, step=0.04),
              ARMS(Shoulder_R=J(pitch=-4, yaw=0), Arm_R=J(pitch=126, yaw=-6 * k, roll=-22), Hand_R=J(flex=44),
                   Arm_L=J(pitch=34, yaw=-4, roll=18), Hand_L=J(flex=86)))


def r_slash_hit(k=1.0):
    """Impact: the blade driven down across the front towards the left hip; the left arm pulled back."""
    return at(BODY(turn=30 * k, lean=14, crouch=0.13, shift=-0.035, step=0.09, tilt=5),
              ARMS(Shoulder_R=J(pitch=10, yaw=14 * k), Arm_R=J(pitch=62, yaw=36 * k, roll=-10), Hand_R=J(flex=10),
                   Shoulder_L=J(yaw=-8), Arm_L=J(pitch=-16, yaw=14, roll=32), Hand_L=J(flex=56)))


def r_slash_follow(k=1.0):
    """Follow-through: the cut carries on low to the left, the body folding a little over it."""
    return at(BODY(turn=40 * k, lean=16, crouch=0.14, shift=-0.05, step=0.10, tilt=6),
              ARMS(Shoulder_R=J(pitch=12, yaw=18 * k), Arm_R=J(pitch=40, yaw=54 * k, roll=-10), Hand_R=J(flex=22),
                   Shoulder_L=J(yaw=-10), Arm_L=J(pitch=-20, yaw=12, roll=36), Hand_L=J(flex=52)))


def r_slash_settle(k=1.0):
    return at(BODY(turn=24 * k, lean=6, crouch=0.10, shift=-0.03, step=0.06),
              ARMS(Shoulder_R=J(yaw=8), Arm_R=J(pitch=52, yaw=30 * k, roll=-16), Hand_R=J(flex=50), **GUARD_L))


def m1_1():
    keys = [(0.0, STANCE(), None),
            (s(2), r_slash_load(), "slow"),
            (s(3), r_slash_whip(), "snap"),
            (s(4), r_slash_hit(), "snap"),
            (s(6), r_slash_follow(), None),
            (s(8), r_slash_settle(), "slow"),
            (s(12), STANCE(), "slow")]
    return Clip("m1_1", s(12), keys, delays=SLASH_DELAYS)


# =========================================================================== M1 2: left blade slash (impact t4)
# the mirror of the first, a little bigger and harder: the weight swaps to the other foot, the chest turns clearly
# left on the load and right on the cut.
def m1_2():
    k = 1.12
    keys = [(0.0, STANCE(), None),
            (s(2), r_slash_load(k).mirrored(), "slow"),
            (s(3), r_slash_whip(k).mirrored(), "snap"),
            (s(4), r_slash_hit(k).mirrored(), "snap"),
            (s(6), r_slash_follow(k).mirrored(), None),
            (s(8), r_slash_settle(k).mirrored(), "slow"),
            (s(12), STANCE(), "slow")]
    return Clip("m1_2", s(12), keys, delays=SLASH_DELAYS)


# =========================================================================== M1 3: cross slash (impacts t5 and t8)
# both arms back and up, the chest wound up -> the right blade cuts down diagonally (high right -> low left) ->
# the left one, already raised, cuts down the other way (high left -> low right): the two cuts cross in an X in
# front of the body; the chest turns with each.
def x_load():
    return at(BODY(turn=-24, lean=-6, crouch=0.07, shift=0.03, tilt=-6),
              ARMS(Shoulder_R=J(pitch=-12, yaw=-10), Arm_R=J(pitch=164, yaw=-34, roll=-28), Hand_R=J(flex=52, yaw=-20),
                   Shoulder_L=J(pitch=-6, yaw=10), Arm_L=J(pitch=118, yaw=56, roll=26), Hand_L=J(flex=88)))


def x_cut1():
    """First cut lands: the right blade driven down across the body to the left hip; left arm rising high."""
    return at(BODY(turn=26, lean=14, crouch=0.13, shift=-0.03, step=0.07, tilt=6),
              ARMS(Shoulder_R=J(pitch=10, yaw=14), Arm_R=J(pitch=50, yaw=44, roll=-8), Hand_R=J(flex=12, yaw=-10),
                   Shoulder_L=J(pitch=-10, yaw=4), Arm_L=J(pitch=148, yaw=40, roll=24), Hand_L=J(flex=58)))


def x_cut1_follow():
    return at(BODY(turn=32, lean=14, crouch=0.14, shift=-0.035, step=0.08, tilt=6),
              ARMS(Shoulder_R=J(pitch=10, yaw=16), Arm_R=J(pitch=34, yaw=58, roll=-8), Hand_R=J(flex=22),
                   Shoulder_L=J(pitch=-14, yaw=0), Arm_L=J(pitch=166, yaw=30, roll=22), Hand_L=J(flex=50, yaw=20)))


def x_cut2():
    """Second cut lands: the left blade down across to the right hip, crossing the first; right arm pulled back."""
    return at(BODY(turn=-28, lean=16, crouch=0.15, shift=0.035, step=0.12, tilt=-6),
              ARMS(Shoulder_L=J(pitch=10, yaw=-14), Arm_L=J(pitch=40, yaw=-44, roll=8), Hand_L=J(flex=12, yaw=10),
                   Shoulder_R=J(yaw=-10), Arm_R=J(pitch=14, yaw=-30, roll=-30), Hand_R=J(flex=64)))


def x_cut2_follow():
    return at(BODY(turn=-36, lean=14, crouch=0.15, shift=0.04, step=0.12, tilt=-6),
              ARMS(Shoulder_L=J(pitch=10, yaw=-16), Arm_L=J(pitch=32, yaw=-60, roll=8), Hand_L=J(flex=24),
                   Shoulder_R=J(yaw=-12), Arm_R=J(pitch=6, yaw=-34, roll=-34), Hand_R=J(flex=70)))


def m1_3():
    keys = [(0.0, STANCE(), None),
            (s(3), x_load(), "slow"),
            (s(4), x_load().merged(Pose(Arm_R=J(pitch=150, yaw=-20, roll=-24))), "snap"),
            (s(5), x_cut1(), "snap"),
            (s(6), x_cut1_follow(), None),
            (s(7), x_cut1_follow().merged(Pose(Arm_L=J(pitch=160, yaw=16, roll=20))), None),
            (s(8), x_cut2(), "snap"),
            (s(10), x_cut2_follow(), None),
            (s(12), x_cut2_follow().merged(BODY(turn=-20, lean=8, crouch=0.10, shift=0.02, step=0.08)), "slow"),
            (s(16), STANCE(), "slow")]
    return Clip("m1_3", s(16), keys, delays=SLASH_DELAYS)


# =========================================================================== M1 4: execution slash (impact t11)
# the combo stops for a beat: the hips drop, the knees bend, both arms go back and the chest winds far to the
# right, coiled -> the hips fire, the whole body spins through and both blades cross down in front in a double
# diagonal X -> held a moment, crossed and low -> back up into the stance slowly.
def exe_dip():
    return at(BODY(turn=-14, lean=6, crouch=0.20, shift=0.0),
              ARMS(Arm_R=J(pitch=30, yaw=-20, roll=-30), Hand_R=J(flex=70), Arm_L=J(pitch=30, yaw=20, roll=30), Hand_L=J(flex=70)))


def exe_coil(k=1.0):
    """Coiled: very low, chest wound far right, both arms back and high behind the shoulders, the blades pointing back."""
    return at(BODY(turn=-62 * k, lean=10, crouch=0.28 * k, shift=0.06, tilt=-8),
              ARMS(Shoulder_R=J(pitch=-14, yaw=-18), Arm_R=J(pitch=128, yaw=-64, roll=-46), Hand_R=J(flex=96, yaw=-30),
                   Shoulder_L=J(pitch=-14, yaw=8), Arm_L=J(pitch=134, yaw=30, roll=40), Hand_L=J(flex=96, yaw=30)))


def exe_whip():
    return at(BODY(turn=-10, lean=16, crouch=0.22, shift=0.0, step=0.10),
              ARMS(Shoulder_R=J(yaw=0), Arm_R=J(pitch=130, yaw=-18, roll=-30), Hand_R=J(flex=50),
                   Shoulder_L=J(yaw=0), Arm_L=J(pitch=130, yaw=18, roll=30), Hand_L=J(flex=50)))


def exe_hit():
    """Impact: spun through, a big step in, both blades crossed down in front - the X."""
    return at(BODY(turn=40, lean=22, crouch=0.18, shift=-0.04, step=0.26, tilt=4),
              ARMS(Shoulder_R=J(pitch=14, yaw=18), Arm_R=J(pitch=62, yaw=46, roll=-6), Hand_R=J(flex=6, yaw=-14),
                   Shoulder_L=J(pitch=14, yaw=-18), Arm_L=J(pitch=56, yaw=-40, roll=6), Hand_L=J(flex=6, yaw=14)))


def exe_follow():
    return at(BODY(turn=54, lean=24, crouch=0.20, shift=-0.05, step=0.30, tilt=5),
              ARMS(Shoulder_R=J(pitch=16, yaw=22), Arm_R=J(pitch=56, yaw=70, roll=-6), Hand_R=J(flex=16),
                   Shoulder_L=J(pitch=16, yaw=-22), Arm_L=J(pitch=52, yaw=-64, roll=6), Hand_L=J(flex=16)))


def m1_4():
    keys = [(0.0, STANCE(), None),
            (s(3), exe_dip(), "slow"),
            (s(7), exe_coil(1.0), "slow"),
            (s(9), exe_coil(1.06), "slow"),   # held, coiled
            (s(10), exe_whip(), "snap"),
            (s(11), exe_hit(), "snap"),
            (s(13), exe_follow(), None),
            (s(17), exe_follow().merged(BODY(turn=48, lean=20, crouch=0.18, shift=-0.04, step=0.28)), None),  # hold
            (s(23), at(BODY(turn=16, lean=6, crouch=0.12, shift=-0.01, step=0.12), ARMS(**GUARD_R, **GUARD_L)), "slow"),
            (s(28), STANCE(), "slow")]
    return Clip("m1_4", s(28), keys, delays=SLASH_DELAYS)


# =========================================================================== dash slash (impact t3)
# the forward dash runs into the target: the body plants low out of the run, the right forearm folded across the
# chest, and the blade rips out and up across the target (low left -> high right), the whole body turning into it.
def dash_slash():
    load = at(BODY(turn=28, lean=20, crouch=0.18, shift=-0.03, step=0.0),
              ARMS(Shoulder_R=J(pitch=6, yaw=14), Arm_R=J(pitch=52, yaw=56, roll=-6), Hand_R=J(flex=112),
                   Arm_L=J(pitch=-30, yaw=20, roll=30), Hand_L=J(flex=40)))
    whip = at(BODY(turn=-2, lean=18, crouch=0.17, step=0.10),
              ARMS(Shoulder_R=J(yaw=0), Arm_R=J(pitch=70, yaw=20, roll=-12), Hand_R=J(flex=70),
                   Arm_L=J(pitch=-10, yaw=10, roll=26), Hand_L=J(flex=60)))
    hit = at(BODY(turn=-40, lean=14, crouch=0.15, shift=0.04, step=0.22, tilt=-4),
             ARMS(Shoulder_R=J(pitch=-4, yaw=-12), Arm_R=J(pitch=104, yaw=-32, roll=-16), Hand_R=J(flex=8),
                  Shoulder_L=J(yaw=8), Arm_L=J(pitch=48, yaw=-30, roll=10), Hand_L=J(flex=96)))
    follow = at(BODY(turn=-48, lean=10, crouch=0.15, shift=0.05, step=0.26, tilt=-6),
                ARMS(Shoulder_R=J(pitch=-8, yaw=-18), Arm_R=J(pitch=122, yaw=-40, roll=-26), Hand_R=J(flex=22),
                     Shoulder_L=J(yaw=10), Arm_L=J(pitch=52, yaw=-34, roll=10), Hand_L=J(flex=96)))
    keys = [(0.0, load, None),
            (s(2), whip, "snap"),
            (s(3), hit, "snap"),
            (s(5), follow, None),
            (s(9), at(BODY(turn=-36, lean=6, crouch=0.12, shift=0.03, step=0.18), ARMS(Arm_R=J(pitch=80, yaw=-56, roll=-20), Hand_R=J(flex=48), **GUARD_L)), "slow"),
            (s(15), STANCE(), "slow")]
    return Clip("dash_slash", s(15), keys, delays=SLASH_DELAYS)


# =========================================================================== aerial
AIR_LEGS = Pose(Thigh_R=J(pitch=46, yaw=-6, roll=-6), Leg_R=J(flex=70), Thigh_L=J(pitch=22, yaw=-10, roll=6), Leg_L=J(flex=86))


def _air(clip, name, length):
    keys = [(t, p.merged(AIR_LEGS), sh) for t, p, sh in clip.keys if t <= length + 1e-6]
    return Clip(name, length, keys, delays=SLASH_DELAYS, grounded=False)


def air_m1_1():
    return _air(m1_1(), "air_m1_1", s(9))


def air_m1_2():
    return _air(m1_2(), "air_m1_2", s(9))


def air_m1_3():
    return _air(m1_3(), "air_m1_3", s(9))


def m1_4_air_kick():
    """Jump + 4th M1: the front flip heel drop of the first character (a kick: no blade, no explosion)."""
    import anims_m1
    return anims_m1.m1_4_air_kick()


BLADES = [bl_transform, bl_retract, m1_1, m1_2, m1_3, m1_4, air_m1_1, air_m1_2, air_m1_3, m1_4_air_kick, dash_slash]
