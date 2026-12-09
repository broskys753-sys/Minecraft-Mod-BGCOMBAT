"""Ability 3 - Impale rush (the blade demon, key C): the crouched stance with the forehead blade pointing forward
(rush_stance, 8 ticks), and the head whipped side to side to throw the impaled body off the blade (rush_shake,
12 ticks; the throw comes at t5). The rush itself is the run animation; the impaled body uses IMPALED.
Conventions (anims_bl): Arm pitch 90 = forward; Head yaw + = to the left.
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s
from anims_m1 import SOFT_DELAYS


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


# ============================================================================ the final (the rush would kill)
# after the throw: the left blade drawn into the forearm (rush_sheathe), the lightning dash to the body (rush_fdash),
# held up by the throat with the left hand (rush_grab, loop), the right blade's rising cut through it from the crotch
# to the head (rush_upcut, through it at t5), the left blade out again (rush_rearm).
GUARD_R = dict(Shoulder_R=J(pitch=-4, yaw=-4), Arm_R=J(pitch=30, yaw=-14, roll=-14), Hand_R=J(flex=84))


def _left(pitch, yaw, flex, shoulder=-6, body=None, right=None, roll=8):
    b = body or BODY(turn=0, lean=6, crouch=0.14, step=0.12)
    r = right or GUARD_R
    return at(b, ARMS(Shoulder_L=J(pitch=shoulder, yaw=4), Arm_L=J(pitch=pitch, yaw=yaw, roll=roll), Hand_L=J(flex=flex), **r))


def rush_sheathe():
    """8 ticks: the left forearm raised in front with the fist clenched, the blade sliding into it (t1-6)."""
    up = _left(78, -28, 124, body=BODY(turn=12, lean=6, crouch=0.15, step=0.06))
    keys = [(0.0, _ready(1.0), None), (s(2), up, "slow"), (s(5), _left(82, -24, 132, body=BODY(turn=14, lean=8, crouch=0.15, step=0.06)), None),
            (s(8), up, None)]
    return Clip("rush_sheathe", s(8), keys, delays=SLASH_DELAYS)


def _lunge():
    """The dash: thrown low and forward, the left hand open and reaching for the throat, the right blade back."""
    return _left(124, -6, 4, shoulder=-20, body=BODY(turn=-14, lean=26, crouch=0.24, step=0.32),
                 right=dict(Shoulder_R=J(pitch=4, yaw=-10), Arm_R=J(pitch=-34, yaw=-18, roll=-16), Hand_R=J(flex=40))).merged(
        Pose(Thigh_R=J(pitch=-30, roll=-6), Leg_R=J(flex=40), Thigh_L=J(pitch=58, roll=6), Leg_L=J(flex=70)))


def rush_fdash():
    """12 ticks: into the lunge in 2 ticks and held while the dash lasts."""
    keys = [(0.0, _left(80, -24, 120, body=BODY(turn=12, lean=6, crouch=0.15, step=0.06)), None), (s(2), _lunge(), "snap"), (s(12), _lunge(), None)]
    return Clip("rush_fdash", s(12), keys, delays=SLASH_DELAYS)


def _hold(k=0.0, right=None, turn=-8.0, lean=4.0, crouch=0.12, flex=12):
    """The left hand up in front at the throat (it is held half a block off the ground), gripping; the right arm
    drawn back by the ribs, blade ready."""
    return _left(116 + k, 2, flex, shoulder=-18, body=BODY(turn=turn, lean=lean + k * 0.5, crouch=crouch, step=0.16),
                 right=right or dict(Shoulder_R=J(pitch=6, yaw=-10), Arm_R=J(pitch=4, yaw=-22, roll=-16), Hand_R=J(flex=114)))


def _aside(p):
    """The head turned to the right and up while it holds the body (a look down its nose): the forehead blade then
    passes beside the held body instead of through its head."""
    return p.merged(Pose(Head=J(pitch=16, yaw=-32, roll=-6)))


def rush_grab():
    """1 s loop: holding it up by the throat, a slow strain."""
    keys = [(0.0, _aside(_hold(0)), None), (s(10), _aside(_hold(2)), None), (s(20), _aside(_hold(0)), None)]
    return Clip("rush_grab", s(20), keys, loop=True, delays=SOFT_DELAYS)


def rush_upcut():
    """18 ticks: the right blade swung down and back by the hip, the body sunk low and wound to the right (t3);
    then the whole body rising and turning into it, the blade sweeping up in front through the held body from the
    crotch to the head (through it at t5) and on high over the head (t8), the left hand opening as it goes through."""
    low = dict(Shoulder_R=J(pitch=8, yaw=-12), Arm_R=J(pitch=-34, yaw=-10, roll=-8), Hand_R=J(flex=16))
    mid = dict(Shoulder_R=J(pitch=-6, yaw=14), Arm_R=J(pitch=96, yaw=16, roll=-6), Hand_R=J(flex=4))
    high = dict(Shoulder_R=J(pitch=-14, yaw=10), Arm_R=J(pitch=166, yaw=12, roll=-4), Hand_R=J(flex=10))
    load = _hold(0, right=low, turn=-26, lean=16, crouch=0.26)
    cut = _hold(0, right=mid, turn=14, lean=4, crouch=0.14, flex=0)
    over = _left(130, 18, 0, shoulder=-20, body=BODY(turn=22, lean=-12, crouch=0.04, step=0.2), right=high)
    settle = _left(40, 20, 30, shoulder=-4, body=BODY(turn=16, lean=-6, crouch=0.08, step=0.16), right=high)
    keys = [(0.0, _aside(_hold(0)), None), (s(3), _aside(load), "slow"), (s(5), _aside(cut), "snap"), (s(8), over, "snap"), (s(12), settle, None),
            (s(18), _left(30, 10, 40, body=BODY(turn=4, lean=4, crouch=0.13, step=0.08)), "slow")]
    return Clip("rush_upcut", s(18), keys, delays=SLASH_DELAYS)


def rush_rearm():
    """16 ticks: the left forearm raised in front, fist clenched, the blade bursting back out of it (t4-10)."""
    up = _left(80, -26, 120, body=BODY(turn=10, lean=4, crouch=0.15, step=0.08))
    keys = [(0.0, _left(30, 10, 40, body=BODY(turn=4, lean=4, crouch=0.13, step=0.08)), None), (s(4), up, "slow"),
            (s(7), _left(84, -22, 128, body=BODY(turn=12, lean=6, crouch=0.15, step=0.08)), "snap"),
            (s(11), up, None), (s(16), STANCE(), None)]
    return Clip("rush_rearm", s(16), keys, delays=SOFT_DELAYS)


RUSH = [rush_stance, rush_shake, rush_run, rush_impaled, rush_sheathe, rush_fdash, rush_grab, rush_upcut, rush_rearm]
