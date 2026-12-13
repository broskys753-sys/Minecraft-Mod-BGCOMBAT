"""Ability 3 - the dark leap (key C, the blade demon). Replaces the impale rush.

leap_crouch : 5 ticks: sunk deep, leaning in, both arms swung down and back - the blades behind him
leap_air    : 24 ticks (the whole jump, LeapSystem.AIR_TICKS): the spring (t0-2), arms swept up; rising arched back
              with both forearms raised over the head, the blades pointing back - charging the blow (t4-16); at the
              top the arms go highest, the knees draw up (t16-22); the legs reach down for the ground (t24)
leap_slam   : 16 ticks: both blades driven down into the ground in front of him (t1), crouched over them on one knee,
              shuddering; pulled out and up into the stance
"""
from author import Pose, J, Clip
from anims_bl import STANCE, s
from anims_m1 import RELAXED, SOFT_DELAYS

CROUCH, AIR, SLAM = 5, 24, 16


def _crouch(k=1.0):
    return RELAXED().merged(Pose(
        Root=J(pitch=-20 * k, pos=(0, 0, -0.34 * k)), Torso=J(pitch=-14 * k), Chest=J(pitch=-12 * k), Head=J(pitch=30 * k),
        Shoulder_R=J(pitch=6, yaw=-4), Arm_R=J(pitch=-46 * k, yaw=-10, roll=-14), Hand_R=J(flex=20),
        Shoulder_L=J(pitch=6, yaw=4), Arm_L=J(pitch=-46 * k, yaw=10, roll=14), Hand_L=J(flex=20),
        Thigh_R=J(pitch=78 * k, yaw=8, roll=-8), Leg_R=J(flex=112 * k), Thigh_L=J(pitch=70 * k, yaw=-8, roll=8), Leg_L=J(flex=106 * k)))


def leap_crouch():
    keys = [(0.0, STANCE(), None), (s(3), _crouch(1.0), "slow"), (s(CROUCH), _crouch(1.05), None)]
    return Clip("leap_crouch", s(CROUCH), keys, delays=SOFT_DELAYS)


def _spring():
    """Fully stretched off the ground, the arms swung up ahead."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-10), Torso=J(pitch=-2), Chest=J(pitch=0), Head=J(pitch=-6),
        Arm_R=J(pitch=120, yaw=-10, roll=-10), Hand_R=J(flex=20), Arm_L=J(pitch=120, yaw=10, roll=10), Hand_L=J(flex=20),
        Thigh_R=J(pitch=-14, roll=-3), Leg_R=J(flex=12), Thigh_L=J(pitch=-6, roll=3), Leg_L=J(flex=20)))


def _charge(k=1.0, tuck=0.0, shake=0.0):
    """Arched back in the air, both forearms raised over the head, the blades pointing back: charging the blow."""
    return RELAXED().merged(Pose(
        Root=J(pitch=8 * k - 10 * tuck), Torso=J(pitch=10 * k + shake), Chest=J(pitch=12 * k - shake), Head=J(pitch=-14 * k + 8 * tuck),
        Shoulder_R=J(pitch=-14, yaw=-6), Arm_R=J(pitch=172 + 6 * k, yaw=-18, roll=-14 + shake * 2), Hand_R=J(flex=70 + 20 * k),
        Shoulder_L=J(pitch=-14, yaw=6), Arm_L=J(pitch=172 + 6 * k, yaw=18, roll=14 - shake * 2), Hand_L=J(flex=70 + 20 * k),
        Thigh_R=J(pitch=10 + 60 * tuck, roll=-4), Leg_R=J(flex=40 + 60 * tuck), Thigh_L=J(pitch=-4 + 50 * tuck, roll=4), Leg_L=J(flex=60 + 40 * tuck)))


def _reach():
    """Coming down: the arms still high, the legs reaching for the ground."""
    return _charge(0.6, 0.2).merged(Pose(Root=J(pitch=-6), Thigh_R=J(pitch=24, roll=-6), Leg_R=J(flex=30), Thigh_L=J(pitch=18, roll=6), Leg_L=J(flex=26)))


def leap_air():
    keys = [(0.0, _crouch(1.05), None), (s(2), _spring(), "snap"), (s(5), _charge(0.8), None), (s(8), _charge(1.0, 0, 2), None),
            (s(11), _charge(1.0, 0.1, -2), None), (s(14), _charge(1.05, 0.2, 2), None), (s(17), _charge(1.1, 0.45, -2), None),
            (s(20), _charge(1.1, 0.5, 2), None), (s(AIR), _reach(), None)]
    return Clip("leap_air", s(AIR), keys, delays=SOFT_DELAYS, grounded=False)


def _slammed(k=1.0, shake=0.0):
    """Crouched over the two blades driven into the ground ahead, down on the left knee."""
    return RELAXED().merged(Pose(
        Root=J(pitch=-34 * k, pos=(0, 0.06 * k, -0.48 * k)), Torso=J(pitch=-18 * k), Chest=J(pitch=-16 * k + shake), Head=J(pitch=40 * k),
        Shoulder_R=J(pitch=12 * k, yaw=-4), Arm_R=J(pitch=34 * k, yaw=-8, roll=-6 + shake), Hand_R=J(flex=8),
        Shoulder_L=J(pitch=12 * k, yaw=4), Arm_L=J(pitch=34 * k, yaw=8, roll=6 - shake), Hand_L=J(flex=8),
        Thigh_R=J(pitch=96 * k, yaw=10, roll=-8), Leg_R=J(flex=100 * k), Thigh_L=J(pitch=14 * k, yaw=-8, roll=6), Leg_L=J(flex=120 * k)))


def leap_slam():
    keys = [(0.0, _charge(1.1, 0.2), None), (s(1), _slammed(1.08), "snap"), (s(3), _slammed(1.0, 3), None), (s(5), _slammed(1.0, -3), None),
            (s(8), _slammed(0.98), None), (s(12), _slammed(0.5), "slow"), (s(SLAM), STANCE(), None)]
    return Clip("leap_slam", s(SLAM), keys, delays=SOFT_DELAYS, grounded=False)


LEAP = [leap_crouch, leap_air, leap_slam]


# ============================================================================ ability 2 - the black whirl (key X)
SPIN_HIT, SPIN_TICKS, SPIN_WIND = 22, 40, 6   # = CombatConfig spinHitTick / spinTicks, ClientSpin.WIND


def _spin_arms(k=1.0):
    """Both arms flung straight out to the sides, the blades level with them."""
    return Pose(Shoulder_R=J(pitch=0, yaw=-6), Arm_R=J(pitch=88 * k, yaw=-88 * k, roll=-6), Hand_R=J(flex=4),
                Shoulder_L=J(pitch=0, yaw=6), Arm_L=J(pitch=88 * k, yaw=88 * k, roll=6), Hand_L=J(flex=4))


def _spin_body(yaw, crouch=0.2, lean=10):
    return RELAXED().merged(Pose(
        Root=J(yaw=yaw, pitch=-lean, pos=(0, 0, -crouch)), Torso=J(pitch=-4), Chest=J(pitch=-4), Head=J(pitch=6),
        Thigh_R=J(pitch=36, yaw=10, roll=-14), Leg_R=J(flex=58), Thigh_L=J(pitch=30, yaw=-10, roll=14), Leg_L=J(flex=52)))


def _wind():
    """Wound up: crouched, twisted hard to the left, both arms swung across to the left, the blades back."""
    return _spin_body(46, 0.26, 14).merged(Pose(
        Torso=J(yaw=24, pitch=-8), Chest=J(yaw=20, pitch=-6), Head=J(yaw=-40, pitch=10),
        Shoulder_R=J(pitch=8, yaw=14), Arm_R=J(pitch=80, yaw=64, roll=-10), Hand_R=J(flex=30),
        Shoulder_L=J(pitch=-4, yaw=-4), Arm_L=J(pitch=40, yaw=70, roll=30), Hand_L=J(flex=40)))


def _spin_turn(t):
    """Degrees turned at tick t, Root yaw (- = clockwise, to his right), the same curve as ClientSpin.turn: wound a
    little the other way, then faster and faster, three full turns by the blow, then slowing."""
    import math
    wind = 46.0
    if t < SPIN_WIND:
        return wind * t / SPIN_WIND
    total = 3 * 360 + wind
    if t <= SPIN_HIT:
        return wind - total * ((t - SPIN_WIND) / (SPIN_HIT - SPIN_WIND)) ** 1.5
    return wind - total


def blade_spin():
    """SPIN_TICKS ticks, like the reference: he charges (crouched, wound up to the left, blades drawn back, t0-6),
    then starts to turn to the right and turns faster and faster with both blades flung out, low (t6-22: the little
    black circle, then the big one round his feet), three full turns by the blow (t22, all the darkness); he slows,
    holds low and wide a moment and comes back up into the stance."""
    keys = [(0.0, STANCE(), None), (s(3), _wind().merged(Pose(Root=J(yaw=_spin_turn(3), pitch=-14, pos=(0, 0, -0.24)))), "slow"),
            (s(SPIN_WIND), _wind().merged(Pose(Root=J(yaw=_spin_turn(SPIN_WIND), pitch=-16, pos=(0, 0, -0.3)), Chest=J(yaw=24, pitch=-8))), "slow")]
    tk = SPIN_WIND + 0.5
    while tk <= SPIN_HIT + 0.01:
        k = min(1.0, (tk - SPIN_WIND) / 3.0)
        body = _spin_body(_spin_turn(tk), 0.22 + 0.06 * k, 8 + 4 * k)
        arms = _spin_arms(0.7 + 0.3 * k)
        p = body.merged(arms) if k >= 1 else mix(_wind().merged(Pose(Root=J(yaw=_spin_turn(tk), pitch=-16, pos=(0, 0, -0.3)))), body.merged(arms), k)
        keys.append((s(tk), p, None))
        tk += 0.5
    for tk in (SPIN_HIT + 2, SPIN_HIT + 4, SPIN_HIT + 8):
        keys.append((s(tk), _spin_body(_spin_turn(tk), 0.32, 16).merged(_spin_arms(0.95)).merged(Pose(Head=J(pitch=14))), None))
    keys.append((s(SPIN_HIT + 11), _spin_body(_spin_turn(SPIN_HIT + 11), 0.3, 14).merged(_spin_arms(0.9)).merged(Pose(Head=J(pitch=12))), None))
    stance = STANCE().merged(Pose(Root=J(yaw=-1080)))
    keys.append((s(SPIN_TICKS), stance, "slow"))
    return Clip("blade_spin", s(SPIN_TICKS), keys, delays=SOFT_DELAYS)


def mix(a, b, k):
    p = Pose()
    for j in set(a) | set(b):
        ca, cb = a.get(j, {}), b.get(j, {})
        p[j] = {c: ca.get(c, 0.0) * (1 - k) + cb.get(c, 0.0) * k for c in set(ca) | set(cb)}
    return p


LEAP = LEAP + [blade_spin]
