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
from anims_m1 import G


def s(t):
    return t / 20.0


# =========================================================================== transformation
def STANCE():
    """The blade demon's stance: low, forearms raised in front like guards, the blades pointing forward-down."""
    return G(Root=J(yaw=-10, pos=(0, 0, -0.10)), Torso=J(pitch=-6), Chest=J(pitch=-6, yaw=-4), Head=J(pitch=10, yaw=12),
             Arm_R=J(pitch=46, yaw=-10, roll=-20), Hand_R=J(flex=74),
             Arm_L=J(pitch=58, yaw=14, roll=16), Hand_L=J(flex=66),
             Thigh_R=J(pitch=22, yaw=14, roll=-12), Leg_R=J(flex=40), Thigh_L=J(pitch=30, yaw=-14, roll=12), Leg_L=J(flex=44))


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


GUARD_L = dict(Shoulder_L=J(), Arm_L=J(pitch=56, yaw=-10, roll=16), Hand_L=J(flex=74))


# =========================================================================== M1 1: right blade slash (impact t4)
# =========================================================================== M1 2: left blade slash (impact t4)
# =========================================================================== M1 3: cross slash (impacts t5 and t8)
# =========================================================================== M1 4: execution slash (impact t11)
# =========================================================================== dash slash (impact t3)
# =========================================================================== aerial