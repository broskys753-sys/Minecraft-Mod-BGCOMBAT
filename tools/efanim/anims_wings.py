"""Ability 4 - the dark wings (key G, the blade demon). Replaces the blade flurry.

wings_sprout : 16 ticks: hunched, arms tensed down and out, shoulders heaving (the wings tear out of his back, t10),
               chest thrown up, head back
wings_pose   : 6 ticks: knees bent, arms a little out, leaning in, looking up - ready to beat
wings_launch : 10 ticks: the beat: straight up, legs together, arms down along the sides, head up
wings_hover  : loop 16: upright in the air, legs hanging bent, arms loose, bobbing with the beats
wings_fly_*  : loops 16: forward (body laid out ahead, arms back), back (leaning back, legs ahead), left / right
               (banked into the turn)
wings_dive   : loop 8: head first, arms stretched ahead, legs together straight behind
wings_land   : 16 ticks: the impact: down on one knee, the right fist driven into the ground, head down; up into
               the stance

Timings shared with WingsSystem (server) and ClientWings: SPROUT, POSE, LAUNCH, LAND ticks.
"""
from author import Pose, J, Clip
from anims_bl import STANCE, s
from anims_m1 import RELAXED, SOFT_DELAYS

SPROUT, POSE, LAUNCH, LAND = 16, 6, 10, 16


def _hunch(k=1.0, heave=0.0):
    return RELAXED().merged(Pose(
        Root=J(pitch=-10 * k, pos=(0, 0, -0.08 * k)), Torso=J(pitch=-14 * k + heave), Chest=J(pitch=-16 * k + heave * 2), Head=J(pitch=18 * k),
        Shoulder_R=J(pitch=8 * k, yaw=-8 * k), Arm_R=J(pitch=16 * k, yaw=-26 * k, roll=-30 * k), Hand_R=J(flex=40 * k),
        Shoulder_L=J(pitch=8 * k, yaw=8 * k), Arm_L=J(pitch=16 * k, yaw=26 * k, roll=30 * k), Hand_L=J(flex=40 * k),
        Thigh_R=J(pitch=18 * k, roll=-8), Leg_R=J(flex=30 * k), Thigh_L=J(pitch=18 * k, roll=8), Leg_L=J(flex=30 * k)))


def _burst():
    """The wings out: chest thrown up and open, head back, arms flung down and out."""
    return RELAXED().merged(Pose(
        Root=J(pitch=4, pos=(0, 0, -0.04)), Torso=J(pitch=10), Chest=J(pitch=14), Head=J(pitch=-26),
        Shoulder_R=J(pitch=-10, yaw=-10), Arm_R=J(pitch=-14, yaw=-40, roll=-36), Hand_R=J(flex=14),
        Shoulder_L=J(pitch=-10, yaw=10), Arm_L=J(pitch=-14, yaw=40, roll=36), Hand_L=J(flex=14),
        Thigh_R=J(pitch=8, roll=-8), Leg_R=J(flex=14), Thigh_L=J(pitch=8, roll=8), Leg_L=J(flex=14)))


def wings_sprout():
    keys = [(0.0, STANCE(), None), (s(4), _hunch(1.0), "slow"), (s(6), _hunch(1.05, 3), None), (s(8), _hunch(1.1, -3), None),
            (s(10), _burst(), "snap"), (s(13), _burst().merged(Pose(Head=J(pitch=-20))), None), (s(SPROUT), _pose(0.6), None)]
    return Clip("wings_sprout", s(SPROUT), keys, delays=SOFT_DELAYS)


def _pose(k=1.0):
    """Knees bent, arms a little out to the sides, leaning in, chin up."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-8 * k, pos=(0, 0, -0.22 * k)), Torso=J(pitch=-8 * k), Chest=J(pitch=-6 * k), Head=J(pitch=-10 * k),
        Shoulder_R=J(yaw=-6), Arm_R=J(pitch=10, yaw=-34 * k, roll=-34 * k), Hand_R=J(flex=24),
        Shoulder_L=J(yaw=6), Arm_L=J(pitch=10, yaw=34 * k, roll=34 * k), Hand_L=J(flex=24),
        Thigh_R=J(pitch=50 * k, yaw=10, roll=-10), Leg_R=J(flex=84 * k), Thigh_L=J(pitch=50 * k, yaw=-10, roll=10), Leg_L=J(flex=84 * k)))


def wings_pose():
    keys = [(0.0, _pose(0.6), None), (s(3), _pose(1.0), "slow"), (s(POSE), _pose(1.05), None)]
    return Clip("wings_pose", s(POSE), keys, delays=SOFT_DELAYS)


def _soar(k=1.0):
    """Shooting up: straight, legs together, arms down along the sides, head up."""
    return RELAXED().merged(Pose(
        Root=J(pitch=4 * k, pos=(0, 0, 0)), Torso=J(pitch=6 * k), Chest=J(pitch=6 * k), Head=J(pitch=-22 * k),
        Arm_R=J(pitch=-12 * k, yaw=-8, roll=-12 * k), Hand_R=J(flex=8), Arm_L=J(pitch=-12 * k, yaw=8, roll=12 * k), Hand_L=J(flex=8),
        Thigh_R=J(pitch=-4, roll=-2), Leg_R=J(flex=10), Thigh_L=J(pitch=-2, roll=2), Leg_L=J(flex=14)))


def wings_launch():
    keys = [(0.0, _pose(1.05), None), (s(2), _soar(1.0), "snap"), (s(6), _soar(0.9), None), (s(LAUNCH), _hover(0), None)]
    return Clip("wings_launch", s(LAUNCH), keys, delays=SOFT_DELAYS, grounded=False)


def _hover(b=0.0):
    """Upright in the air: legs hanging, a little bent, arms loose and a bit out; b -1..1 bobs with the beat."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-4, pos=(0, 0, 0.03 * b)), Torso=J(pitch=-4), Chest=J(pitch=-4 + 2 * b), Head=J(pitch=6),
        Shoulder_R=J(pitch=-2 * b), Arm_R=J(pitch=18 + 4 * b, yaw=-18, roll=-22 - 4 * b), Hand_R=J(flex=34),
        Shoulder_L=J(pitch=-2 * b), Arm_L=J(pitch=18 + 4 * b, yaw=18, roll=22 + 4 * b), Hand_L=J(flex=34),
        Thigh_R=J(pitch=16 - 4 * b, roll=-4), Leg_R=J(flex=34 + 6 * b), Thigh_L=J(pitch=6 + 4 * b, roll=4), Leg_L=J(flex=24 - 4 * b)))


def _loop(name, f, n=16):
    keys = [(s(0), f(0), None), (s(n * 0.25), f(1), None), (s(n * 0.5), f(0), None), (s(n * 0.75), f(-1), None), (s(n), f(0), None)]
    return Clip(name, s(n), keys, loop=True, delays=SOFT_DELAYS, grounded=False)


def wings_hover():
    return _loop("wings_hover", _hover)


def _fwd(b=0.0):
    """Laid out ahead, flying forward: arms back along the sides, legs trailing."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-62, pos=(0, 0, 0.03 * b)), Torso=J(pitch=-4), Chest=J(pitch=-4 + 2 * b), Head=J(pitch=-40),
        Arm_R=J(pitch=-30 + 4 * b, yaw=-10, roll=-14), Hand_R=J(flex=10), Arm_L=J(pitch=-30 + 4 * b, yaw=10, roll=14), Hand_L=J(flex=10),
        Thigh_R=J(pitch=-6 + 4 * b, roll=-3), Leg_R=J(flex=14), Thigh_L=J(pitch=-2 - 4 * b, roll=3), Leg_L=J(flex=22)))


def wings_fly_fwd():
    return _loop("wings_fly_fwd", _fwd)


def _back(b=0.0):
    """Flying backward: leaning back, legs swung ahead, arms forward to brake."""
    return RELAXED().merged(Pose(
        Root=J(pitch=22, pos=(0, 0, 0.03 * b)), Torso=J(pitch=-8), Chest=J(pitch=-10), Head=J(pitch=16),
        Arm_R=J(pitch=44 + 4 * b, yaw=-20, roll=-16), Hand_R=J(flex=30), Arm_L=J(pitch=44 + 4 * b, yaw=20, roll=16), Hand_L=J(flex=30),
        Thigh_R=J(pitch=40, roll=-4), Leg_R=J(flex=40 + 6 * b), Thigh_L=J(pitch=30, roll=4), Leg_L=J(flex=30 - 6 * b)))


def wings_fly_back():
    return _loop("wings_fly_back", _back)


def _side(sign):
    """Banked into a turn: rolled toward the side he flies to (sign +1 = right), leaning a little forward."""
    def f(b=0.0):
        return _hover(b).merged(Pose(Root=J(pitch=-18, roll=26 * sign, pos=(0, 0, 0.03 * b)), Head=J(roll=-14 * sign, pitch=-4),
                                     Arm_R=J(pitch=10, yaw=-24, roll=-28 - 8 * sign), Arm_L=J(pitch=10, yaw=24, roll=28 - 8 * sign)))
    return f


def wings_fly_left():
    return _loop("wings_fly_left", _side(-1))


def wings_fly_right():
    return _loop("wings_fly_right", _side(1))


def _dive(b=0.0):
    """Head first: arms stretched ahead together, legs straight together behind."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-132 + 2 * b), Torso=J(pitch=-2), Chest=J(pitch=-2), Head=J(pitch=-56),
        Shoulder_R=J(pitch=-12), Arm_R=J(pitch=172, yaw=8, roll=-4 + 3 * b), Hand_R=J(flex=6),
        Shoulder_L=J(pitch=-12), Arm_L=J(pitch=172, yaw=-8, roll=4 - 3 * b), Hand_L=J(flex=6),
        Thigh_R=J(pitch=-4, roll=-1), Leg_R=J(flex=4), Thigh_L=J(pitch=-4, roll=1), Leg_L=J(flex=4)))


def wings_dive():
    return _loop("wings_dive", _dive, 8)


def _kneel(k=1.0):
    """The superhero landing: down on the left knee, the right fist on the ground, head down."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-24 * k, pos=(0, 0.04 * k, -0.52 * k)), Torso=J(pitch=-14 * k), Chest=J(pitch=-12 * k), Head=J(pitch=34 * k),
        Shoulder_R=J(pitch=10 * k), Arm_R=J(pitch=30 * k, yaw=-6, roll=-8), Hand_R=J(flex=6),
        Shoulder_L=J(pitch=0), Arm_L=J(pitch=-10 * k, yaw=34 * k, roll=40 * k), Hand_L=J(flex=30 * k),
        Thigh_R=J(pitch=96 * k, yaw=12, roll=-8), Leg_R=J(flex=104 * k), Thigh_L=J(pitch=10 * k, yaw=-8, roll=6), Leg_L=J(flex=118 * k)))


def wings_land():
    keys = [(0.0, _dive(0), None), (s(1), _kneel(1.1), "snap"), (s(4), _kneel(1.0), None), (s(9), _kneel(0.95), None),
            (s(13), _kneel(0.4), "slow"), (s(LAND), STANCE(), None)]
    return Clip("wings_land", s(LAND), keys, delays=SOFT_DELAYS, grounded=False)


WINGS = [wings_sprout, wings_pose, wings_launch, wings_hover, wings_fly_fwd, wings_fly_back, wings_fly_left, wings_fly_right,
         wings_dive, wings_land]
