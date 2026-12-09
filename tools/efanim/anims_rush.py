"""Ability 3 - Impale rush (the blade demon, key C): the crouched stance with the forehead blade pointing forward
(rush_stance, 8 ticks), and the head whipped side to side to throw the impaled body off the blade (rush_shake,
12 ticks; the throw comes at t5). The rush itself is the run animation; the impaled body uses IMPALED.
Conventions (anims_bl): Arm pitch 90 = forward; Head yaw + = to the left.
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s


def _ready(k=1.0):
    """Low and leaning forward, the knees bent, both forearms guarding the chest, the head down and forward."""
    return at(BODY(turn=0, lean=16 * k, crouch=0.2 * k, step=0.12 * k),
              ARMS(Shoulder_R=J(pitch=-6, yaw=-4), Arm_R=J(pitch=58, yaw=-12, roll=-20), Hand_R=J(flex=78),
                   Shoulder_L=J(pitch=-6, yaw=4), Arm_L=J(pitch=58, yaw=12, roll=20), Hand_L=J(flex=78)))


def rush_stance():
    """8 ticks: the body drops into the rush stance, the blade on the forehead forward and down."""
    keys = [(0.0, STANCE(), None), (s(4), _ready(0.7), "slow"), (s(8), _ready(1.0), None)]
    return Clip("rush_stance", s(8), keys, delays=SLASH_DELAYS)


def rush_shake():
    """12 ticks: the head whipped left and right to throw the body off the blade; the throw at t5."""
    base = _ready(1.0)
    def head(yaw, pitch=8):
        return base.merged(Pose(Head=J(pitch=pitch, yaw=yaw), Chest=J(pitch=10, yaw=yaw * 0.25)))
    keys = [(0.0, base, None), (s(2), head(38), "snap"), (s(4), head(-42), "snap"), (s(6), head(30), "snap"),
            (s(8), head(-16), None), (s(10), head(0, 0), None), (s(12), base, None)]
    return Clip("rush_shake", s(12), keys, delays=SLASH_DELAYS)


def _run_pose(rt, rf, lt, lf, z, sway):
    """The goring sprint: the trunk thrown far forward, the head down so the forehead blade points straight ahead,
    both arms swept back with the forearm blades trailing behind; the legs in a long, fast stride."""
    return Pose(Root=J(pitch=-16, yaw=sway * 5, pos=(0, 0.06, z - 0.12)),
                Torso=J(pitch=-16, yaw=-sway * 3), Chest=J(pitch=-12, yaw=-sway * 5),
                Head=J(pitch=14, yaw=sway * 2),
                Shoulder_R=J(pitch=-4, yaw=-6), Arm_R=J(pitch=-52 + sway * 6, yaw=-14, roll=-22), Hand_R=J(flex=26),
                Shoulder_L=J(pitch=-4, yaw=6), Arm_L=J(pitch=-52 - sway * 6, yaw=14, roll=22), Hand_L=J(flex=26),
                Thigh_R=J(pitch=rt, roll=-2), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, roll=2), Leg_L=J(flex=lf))


def rush_run():
    """Loop, 6 ticks a stride pair: the goring sprint of the rush (before and after the catch)."""
    half = [(0.0, _run_pose(62, 24, -34, 50, -0.01, 1.0)), (s(1), _run_pose(38, 54, -22, 96, -0.07, 0.6)),
            (s(2), _run_pose(-8, 28, 40, 118, -0.02, -0.2))]
    h = s(3)
    keys = [(t, p, None) for t, p in half]
    keys += [(t + h, p.mirrored(), None) for t, p in half]
    keys.append((2 * h, half[0][1], None))
    return Clip("rush_run", 2 * h, keys, loop=True)


def _skewered(k, jolt=0.0):
    """The body on the forehead blade: bent a little forward over it (not so far that it lies on the runner's head), both hands clutching the blade at the chest, the
    head dropped, the legs dangling and kicking weakly; jolt = a spasm through the trunk."""
    return Pose(Root=J(pitch=-4 - jolt * 4, roll=3 * k, pos=(0, 0, -0.02)),
                Torso=J(pitch=-6 - jolt * 3, yaw=3 * k), Chest=J(pitch=-6 - jolt * 6, yaw=4 * k),
                Head=J(pitch=-30 + jolt * 22, yaw=-8 * k, roll=6 * k),
                Shoulder_R=J(pitch=10, yaw=10), Arm_R=J(pitch=58 + jolt * 10, yaw=30, roll=-8), Hand_R=J(flex=96),
                Shoulder_L=J(pitch=10, yaw=-10), Arm_L=J(pitch=58 + jolt * 10, yaw=-30, roll=8), Hand_L=J(flex=96),
                Thigh_R=J(pitch=34 + 26 * k, roll=-6), Leg_R=J(flex=44 + 20 * max(0, k)),
                Thigh_L=J(pitch=34 - 26 * k, roll=6), Leg_L=J(flex=44 + 20 * max(0, -k)))


def rush_impaled():
    """Loop, 12 ticks: the body carried on the forehead blade - weak scissor kicks, a spasm every half loop."""
    keys = [(0.0, _skewered(1, 1.0), None), (s(2), _skewered(0.4), None), (s(4), _skewered(-0.6), None),
            (s(6), _skewered(-1, 1.0), None), (s(8), _skewered(-0.4), None), (s(10), _skewered(0.6), None),
            (s(12), _skewered(1, 1.0), None)]
    return Clip("rush_impaled", s(12), keys, loop=True, grounded=False)


RUSH = [rush_stance, rush_shake, rush_run, rush_impaled]
