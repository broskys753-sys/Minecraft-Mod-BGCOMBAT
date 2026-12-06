"""Ability 3 - Explosive Descent (v0.14): a cinematic ultimate copied from the reference video, with explosions
instead of the purple energy. One press, the target in front within range:

  0-26    charging: fists clenched at the sides, the aura of embers building, head bowed then raised
  26      the roar: arms thrown out, a shockwave; the target is torn off the ground and pulled up into the sky
  28-44   a sphere of rock rises round the player
  44-52   the player springs up onto the top of the sphere (real movement)
  56      the target falls into his hand: caught by the collar
  66      a left blast at point-blank range: the sphere bursts, the target is blown away through the rock
  66-82   he drops back down and lands
  82-108  standing, watching the target tumble and get up
  108-122 a sprint at the target
  122-145 the right fist drawn back, charging (fire spiralling into it)
  145     the punch lands in its face - the screen cuts to the cutscene (150-196), the fist still buried there
  196-206 the final push: the whole body behind the fist
  206     the blast: the target is shot away along the ground
  206-240 follow-through, back to the stance

Player clip dd_combo (240 ticks, one clock with the server and the camera). Target clips: dd_v_air (pulled
up, hanging, caught by the collar: ticks 26-66) and dd_v_face (the face punch, ticks 145-206).
"""
import math
from author import Pose, J, Clip
from anims_m1 import G, SOFT_DELAYS, DELAYS

FPS = 20
T_ROAR, T_RISE, T_CATCH, T_BURST, T_LAND = 26, 44, 56, 66, 78
T_RUSH, T_ARRIVE, T_PUNCH, T_CUT0, T_CUT1, T_FINAL, T_END = 108, 122, 145, 150, 196, 206, 240


def s(t):
    return t / FPS


# =========================================================================== player
def _charge(k, h=0.0):
    """Braced, fists clenched a little out from the hips, head bowed (h raises it), shoulders tense."""
    return G(Root=J(pitch=-4 * k, pos=(0, 0, -0.10 * k)), Torso=J(pitch=-4 * k), Chest=J(pitch=-6 * k + 4 * h),
             Head=J(pitch=-12 * k * (1 - h) + 6 * h),
             Shoulder_R=J(pitch=6 * k, yaw=-4), Shoulder_L=J(pitch=6 * k, yaw=4),
             Arm_R=J(pitch=10, yaw=-6, roll=-26 * k), Hand_R=J(flex=40 + 50 * k), Arm_L=J(pitch=10, yaw=6, roll=26 * k), Hand_L=J(flex=40 + 50 * k),
             Thigh_R=J(pitch=16 * k, yaw=10, roll=-12 * k), Leg_R=J(flex=30 * k + 10), Thigh_L=J(pitch=16 * k, yaw=-10, roll=12 * k), Leg_L=J(flex=30 * k + 10))


def _roar():
    """Arms thrown out and back, chest out, head back."""
    return G(Root=J(pitch=6, pos=(0, 0, -0.12)), Torso=J(pitch=6), Chest=J(pitch=10), Head=J(pitch=26),
             Shoulder_R=J(yaw=-14), Shoulder_L=J(yaw=14),
             Arm_R=J(pitch=-14, yaw=20, roll=-70), Hand_R=J(flex=20), Arm_L=J(pitch=-14, yaw=-20, roll=70), Hand_L=J(flex=20),
             Thigh_R=J(pitch=18, yaw=12, roll=-16), Leg_R=J(flex=36), Thigh_L=J(pitch=18, yaw=-12, roll=16), Leg_L=J(flex=36))


def _summon(w=0.0):
    """Both hands raised, palms up: the rock rises with them (w sways)."""
    return G(Root=J(pitch=2, pos=(0, 0, -0.14)), Torso=J(pitch=2), Chest=J(pitch=4), Head=J(pitch=10),
             Arm_R=J(pitch=60 + 6 * w, yaw=-10, roll=-40), Hand_R=J(flex=50), Arm_L=J(pitch=60 - 6 * w, yaw=10, roll=40), Hand_L=J(flex=50),
             Thigh_R=J(pitch=22, yaw=12, roll=-16), Leg_R=J(flex=44), Thigh_L=J(pitch=22, yaw=-12, roll=16), Leg_L=J(flex=44))


def _crouch_jump():
    return G(Root=J(pitch=-20, pos=(0, 0, -0.30)), Torso=J(pitch=-8), Chest=J(pitch=-6), Head=J(pitch=30),
             Arm_R=J(pitch=-40, roll=-20), Hand_R=J(flex=40), Arm_L=J(pitch=-40, roll=20), Hand_L=J(flex=40),
             Thigh_R=J(pitch=70, roll=-10), Leg_R=J(flex=110), Thigh_L=J(pitch=70, roll=10), Leg_L=J(flex=110))


def _tuck():
    return G(Root=J(pitch=-6), Torso=J(pitch=-6), Head=J(pitch=20),
             Arm_R=J(pitch=120, yaw=-10, roll=-20), Hand_R=J(flex=40), Arm_L=J(pitch=40, roll=30), Hand_L=J(flex=70),
             Thigh_R=J(pitch=80, roll=-8), Leg_R=J(flex=110), Thigh_L=J(pitch=60, roll=8), Leg_L=J(flex=100))


def _reach_up():
    """On top of the sphere, the right hand up and forward to take the falling body."""
    return G(Root=J(pitch=4, pos=(0, 0, -0.10)), Torso=J(pitch=2), Chest=J(pitch=4), Head=J(pitch=30),
             Shoulder_R=J(pitch=-6), Arm_R=J(pitch=150, yaw=-10, roll=-10), Hand_R=J(flex=30), Arm_L=J(pitch=30, roll=30), Hand_L=J(flex=90),
             Thigh_R=J(pitch=26, roll=-10), Leg_R=J(flex=40), Thigh_L=J(pitch=10, roll=10), Leg_L=J(flex=20))


def _hold(k=0.0):
    """Holding it up in front by the collar with the right hand, the left fist drawn back (k: coil)."""
    return G(Root=J(yaw=-14 * k, pitch=-2, pos=(0, 0, -0.10)), Torso=J(yaw=-6 * k), Chest=J(pitch=2, yaw=-8 * k), Head=J(pitch=6, yaw=20 * k),
             Shoulder_R=J(pitch=8, yaw=8), Arm_R=J(pitch=104, yaw=-16, roll=-6), Hand_R=J(flex=50),
             Shoulder_L=J(yaw=-10 * k), Arm_L=J(pitch=20 - 30 * k, yaw=10, roll=24), Hand_L=J(flex=120),
             Thigh_R=J(pitch=10, roll=-10), Leg_R=J(flex=20), Thigh_L=J(pitch=30, roll=10), Leg_L=J(flex=40))


def _blast():
    """Point-blank left straight, the right hand letting go."""
    return G(Root=J(yaw=30, pitch=-6, pos=(0, 0.10, -0.08)), Torso=J(pitch=-4, yaw=12), Chest=J(pitch=-6, yaw=16), Head=J(pitch=8, yaw=-30),
             Shoulder_L=J(pitch=10, yaw=-16), Arm_L=J(pitch=92, yaw=60, roll=4), Hand_L=J(flex=4),
             Arm_R=J(pitch=-24, yaw=-4, roll=-20), Hand_R=J(flex=40),
             Thigh_R=J(pitch=34, roll=-8), Leg_R=J(flex=46), Thigh_L=J(pitch=-4, yaw=20, roll=8), Leg_L=J(flex=16))


def _fall():
    return G(Root=J(pitch=2), Torso=J(pitch=-2), Head=J(pitch=-10),
             Arm_R=J(pitch=60, roll=-50), Hand_R=J(flex=30), Arm_L=J(pitch=60, roll=50), Hand_L=J(flex=30),
             Thigh_R=J(pitch=30, roll=-12), Leg_R=J(flex=50), Thigh_L=J(pitch=50, roll=12), Leg_L=J(flex=70))


def _land():
    return G(Root=J(pitch=-24, pos=(0, 0.04, -0.36)), Torso=J(pitch=-8), Chest=J(pitch=-6), Head=J(pitch=28),
             Arm_R=J(pitch=30, roll=-30), Hand_R=J(flex=60), Arm_L=J(pitch=-10, roll=40), Hand_L=J(flex=40),
             Thigh_R=J(pitch=86, yaw=10, roll=-14), Leg_R=J(flex=120), Thigh_L=J(pitch=40, yaw=-10, roll=14), Leg_L=J(flex=100))


def _watch(b=0.0):
    """Standing, fists loose, chin down: menacing calm (b: breathing)."""
    return G(Root=J(pos=(0, 0, -0.04 - 0.01 * b)), Chest=J(pitch=2 * b), Head=J(pitch=-6),
             Arm_R=J(pitch=6, roll=-12), Hand_R=J(flex=60), Arm_L=J(pitch=6, roll=12), Hand_L=J(flex=60),
             Thigh_R=J(pitch=6, yaw=8, roll=-8), Leg_R=J(flex=12), Thigh_L=J(pitch=6, yaw=-8, roll=8), Leg_L=J(flex=12))


def _sprint(ph):
    s_ = math.sin(ph)
    return G(Root=J(pitch=-26, pos=(0, 0, -0.06 - 0.04 * abs(s_))), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=22),
             Arm_R=J(pitch=10 - 60 * s_, roll=-14), Hand_R=J(flex=90), Arm_L=J(pitch=10 + 60 * s_, roll=14), Hand_L=J(flex=90),
             Thigh_R=J(pitch=34 + 50 * s_, roll=-6), Leg_R=J(flex=40 + 60 * max(0.0, -s_)),
             Thigh_L=J(pitch=34 - 50 * s_, roll=6), Leg_L=J(flex=40 + 60 * max(0.0, s_)))


def _windup(k):
    """Coiled for the big right: the fist drawn back by the ear, the left arm pointing at the target, low."""
    return G(Root=J(yaw=-30 * k, pitch=-6 * k, roll=-3, pos=(0.02, -0.04 * k, -0.20 * k)), Torso=J(pitch=-4, yaw=-12 * k), Chest=J(pitch=-4, yaw=-14 * k),
             Head=J(pitch=10, yaw=50 * k),
             Shoulder_R=J(pitch=-6, yaw=-14 * k), Arm_R=J(pitch=40 + 30 * k, yaw=-30, roll=-60 * k), Hand_R=J(flex=140),
             Shoulder_L=J(pitch=8, yaw=10 * k), Arm_L=J(pitch=80, yaw=30 * k, roll=10), Hand_L=J(flex=20),
             Thigh_R=J(pitch=40 * k, yaw=12, roll=-10), Leg_R=J(flex=60 * k + 10), Thigh_L=J(pitch=40 * k, yaw=-18, roll=10), Leg_L=J(flex=50 * k + 10))


def _punch(push=0.0):
    """The right straight in its face; push: the final lunge (body further in, arm fully out)."""
    return G(Root=J(yaw=34, pitch=-8 - 6 * push, roll=2, pos=(-0.01, 0.14 + 0.16 * push, -0.12 - 0.06 * push)),
             Torso=J(pitch=-6, yaw=14), Chest=J(pitch=-6, yaw=20, roll=3), Head=J(pitch=10, yaw=-50),
             Shoulder_R=J(pitch=10, yaw=18 + 4 * push), Arm_R=J(pitch=100, yaw=-62, roll=-4), Hand_R=J(flex=2),
             Shoulder_L=J(pitch=-4, yaw=-10), Arm_L=J(pitch=-28, yaw=4, roll=16), Hand_L=J(flex=60),
             Thigh_R=J(pitch=-6 - 6 * push, yaw=-16, roll=-6), Leg_R=J(flex=16), Thigh_L=J(pitch=40 + 10 * push, yaw=-30, roll=8), Leg_L=J(flex=50 + 10 * push))


def dd_combo():
    k = []
    add = lambda tick, pose, shape=None: k.append((s(tick), pose, shape))
    add(0, G())
    add(8, _charge(1.0))
    for i, tk in enumerate(range(12, 23, 3)):
        add(tk, _charge(1.0 + 0.04 * (i % 2)))
    add(T_ROAR - 2, _charge(1.0, 0.6))
    add(T_ROAR, _roar(), "snap")
    add(T_ROAR + 4, _roar())
    for i, tk in enumerate(range(31, T_RISE - 2, 3)):
        add(tk, _summon(1 if i % 2 else -1))
    add(T_RISE - 2, _crouch_jump(), "slow")
    add(T_RISE + 2, _tuck(), "snap")
    add(50, _tuck())
    add(T_CATCH - 2, _reach_up())
    add(T_CATCH, _hold(0.0), "snap")
    add(T_CATCH + 6, _hold(1.0))
    add(T_BURST - 1, _hold(1.1))
    add(T_BURST, _blast(), "snap")
    add(T_BURST + 3, _blast())
    add(T_BURST + 7, _fall())
    add(T_LAND - 1, _fall())
    add(T_LAND, _land(), "snap")
    add(T_LAND + 6, _land())
    add(90, _watch(0))
    add(98, _watch(1))
    add(T_RUSH - 2, _watch(0))
    for i, tk in enumerate(range(T_RUSH, T_ARRIVE + 1, 2)):
        add(tk, _sprint(i * math.pi / 2))
    add(T_ARRIVE + 3, _windup(0.6))
    for i, tk in enumerate(range(T_ARRIVE + 6, T_PUNCH - 2, 3)):
        add(tk, _windup(1.0 + 0.04 * (i % 2)))
    add(T_PUNCH - 2, _windup(1.05))
    add(T_PUNCH, _punch(0.0), "snap")
    add(T_FINAL - 4, _punch(0.0))
    add(T_FINAL, _punch(1.0), "snap")
    add(T_FINAL + 8, _punch(0.8))
    add(224, _watch(0).merged(Pose(Root=J(yaw=10))))
    add(T_END, G())
    return Clip("dd_combo", s(T_END), k, delays=SOFT_DELAYS, fps=FPS)


# =========================================================================== target
def dd_v_air():
    """Ticks 26-66: torn up into the sky (limbs trailing below), hanging up there, falling, then caught by the
    collar and held up (limp, legs dangling)."""
    def flail(ph, a=1.0):
        s_ = math.sin(ph)
        return Pose(Root=J(pitch=-10 + 6 * s_), Torso=J(pitch=4), Chest=J(pitch=6), Head=J(pitch=-20 + 10 * s_),
                    Arm_R=J(pitch=-30 * a + 40 * s_, roll=-60, yaw=10), Hand_R=J(flex=30), Arm_L=J(pitch=-30 * a - 40 * s_, roll=60, yaw=-10), Hand_L=J(flex=30),
                    Thigh_R=J(pitch=-20 + 30 * s_, roll=-12), Leg_R=J(flex=40), Thigh_L=J(pitch=-10 - 30 * s_, roll=12), Leg_L=J(flex=60))
    held = Pose(Root=J(pitch=-6), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=-30, roll=10),
                Arm_R=J(pitch=10, roll=-20), Hand_R=J(flex=20), Arm_L=J(pitch=14, roll=24), Hand_L=J(flex=30),
                Thigh_R=J(pitch=6, roll=-4), Leg_R=J(flex=16), Thigh_L=J(pitch=14, roll=4), Leg_L=J(flex=30))
    keys = [(0.0, Pose(Root=J(pitch=-14), Head=J(pitch=-20), Arm_R=J(pitch=-40, roll=-30), Arm_L=J(pitch=-40, roll=30),
                       Thigh_R=J(pitch=-20), Leg_R=J(flex=50), Thigh_L=J(pitch=10), Leg_L=J(flex=40)), None)]
    for i, tk in enumerate(range(3, T_CATCH - T_ROAR, 3)):
        keys.append((s(tk), flail(i * 1.3, 1.0 if tk < 20 else 0.4), None))
    keys.append((s(T_CATCH - T_ROAR), held.merged(Pose(Head=J(pitch=10))), "snap"))
    keys.append((s(T_CATCH - T_ROAR + 3), held, None))
    keys.append((s(T_BURST - T_ROAR), held.merged(Pose(Arm_R=J(pitch=20), Thigh_L=J(pitch=20))), None))
    return Clip("dd_v_air", s(T_BURST - T_ROAR), keys, delays={}, grounded=False, fps=FPS)


def dd_v_face():
    """Ticks 145-206: the fist in its face - head snapped back, back arched, arms flung out, knees giving way;
    frozen there with a tremble; the final push bends it further."""
    hit = Pose(Root=J(pitch=16, pos=(0, -0.06, -0.06)), Torso=J(pitch=8), Chest=J(pitch=10), Head=J(pitch=40, roll=8),
               Arm_R=J(pitch=40, roll=-70, yaw=20), Hand_R=J(flex=20), Arm_L=J(pitch=50, roll=66, yaw=-20), Hand_L=J(flex=20),
               Thigh_R=J(pitch=20, roll=-8), Leg_R=J(flex=40), Thigh_L=J(pitch=4, roll=8), Leg_L=J(flex=24))
    keys = [(0.0, Pose(), None), (s(2), hit, "snap")]
    for i, tk in enumerate(range(5, T_FINAL - T_PUNCH - 4, 3)):
        d = 0.6 if i % 2 else -0.6
        keys.append((s(tk), hit.merged(Pose(Head=J(pitch=40 + d * 2, roll=8 + d * 3), Arm_R=J(pitch=40 + d * 4))), None))
    keys.append((s(T_FINAL - T_PUNCH), hit.merged(Pose(Root=J(pitch=30), Head=J(pitch=50), Chest=J(pitch=16))), "snap"))
    return Clip("dd_v_face", s(T_FINAL - T_PUNCH), keys, delays={}, grounded=True, fps=FPS)


DESCENT = [dd_combo, dd_v_air, dd_v_face]
