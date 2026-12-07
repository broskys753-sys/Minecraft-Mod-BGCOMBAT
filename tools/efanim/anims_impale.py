"""Ability 1 - Impale: the thrust (blade in at t5; the server checks at t6), holding the target up on the right blade,
the throw to the right (release at t5), and the target hanging on the blade (loop).
Conventions (see anims_bl): Arm_R yaw + = across to the left, - = out to the right; Root pitch + = leaning back.
"""
from author import Pose, J, Clip
from anims_m1 import G, SOFT_DELAYS
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, GUARD_L, s


def _thrust():
    """The blade driven straight in: right arm out level, a long step, the chest turned into it."""
    return at(BODY(turn=26, lean=16, crouch=0.15, shift=-0.03, step=0.28, tilt=2),
              ARMS(Shoulder_R=J(pitch=10, yaw=20), Arm_R=J(pitch=96, yaw=6, roll=-6), Hand_R=J(flex=0),
                   Shoulder_L=J(yaw=-8), Arm_L=J(pitch=-20, yaw=16, roll=34), Hand_L=J(flex=50)))


def impale_stab():
    load = at(BODY(turn=-30, lean=10, crouch=0.15, shift=0.04, tilt=-3),
              ARMS(Shoulder_R=J(pitch=-10, yaw=-18), Arm_R=J(pitch=14, yaw=-24, roll=-26), Hand_R=J(flex=112),
                   **GUARD_L))
    whip = at(BODY(turn=0, lean=14, crouch=0.15, step=0.12),
              ARMS(Shoulder_R=J(yaw=4), Arm_R=J(pitch=66, yaw=-6, roll=-14), Hand_R=J(flex=64), **GUARD_L))
    keys = [(0.0, STANCE(), None), (s(3), load, "slow"), (s(4), whip, "snap"), (s(5), _thrust(), "snap"),
            (s(9), _thrust(), None), (s(16), STANCE(), "slow")]
    return Clip("impale_stab", s(16), keys, delays=SLASH_DELAYS)


def _lifted(tremble=0.0):
    """The target up on the blade: arm raised, the body leaning back against the weight, legs braced, left arm out."""
    return at(BODY(turn=18, lean=-8, crouch=0.12, shift=-0.02, step=0.24, tilt=-2 + tremble),
              ARMS(Shoulder_R=J(pitch=-8 + tremble, yaw=16), Arm_R=J(pitch=104 + tremble * 1.5, yaw=4, roll=-8), Hand_R=J(flex=2),
                   Shoulder_L=J(yaw=-6), Arm_L=J(pitch=34, yaw=34, roll=44), Hand_L=J(flex=40))).merged(
        Pose(Thigh_R=J(pitch=-6, roll=-14), Leg_R=J(flex=20), Thigh_L=J(pitch=36, roll=12), Leg_L=J(flex=40)))


def impale_hold():
    """45 ticks: lifting it (t0-6), then holding it up, the arm shaking with the strain."""
    keys = [(0.0, _thrust(), None), (s(6), _lifted(), "slow")]
    for i, t in enumerate(range(10, 44, 4)):
        keys.append((s(t), _lifted(1.5 if i % 2 else -1.5), None))
    keys.append((s(45), _lifted(), None))
    return Clip("impale_hold", s(45), keys, delays=SOFT_DELAYS)


def impale_throw():
    """16 ticks: a short draw back to the left, then the arm flung out to the right - the body leaves the blade at t5."""
    draw = at(BODY(turn=26, lean=-6, crouch=0.12, step=0.24),
              ARMS(Shoulder_R=J(pitch=-6, yaw=18), Arm_R=J(pitch=108, yaw=24, roll=-8), Hand_R=J(flex=10), **GUARD_L))
    fling = at(BODY(turn=-46, lean=6, crouch=0.13, shift=0.05, step=0.22, tilt=-6),
               ARMS(Shoulder_R=J(pitch=2, yaw=-16), Arm_R=J(pitch=90, yaw=-70, roll=-20), Hand_R=J(flex=8), **GUARD_L))
    follow = at(BODY(turn=-56, lean=6, crouch=0.13, shift=0.05, step=0.20, tilt=-6),
                ARMS(Shoulder_R=J(pitch=4, yaw=-20), Arm_R=J(pitch=80, yaw=-92, roll=-24), Hand_R=J(flex=20), **GUARD_L))
    keys = [(0.0, _lifted(), None), (s(3), draw, "slow"), (s(5), fling, "snap"), (s(8), follow, None), (s(16), STANCE(), "slow")]
    return Clip("impale_throw", s(16), keys, delays=SLASH_DELAYS)


def _hanging(k):
    """On the blade: both hands clutching it in front of the chest, the legs kicking in a scissor."""
    return G(Root=J(pitch=-6, roll=2 * k), Torso=J(pitch=-4, yaw=4 * k), Chest=J(pitch=-8, yaw=5 * k), Head=J(pitch=-12, yaw=-6 * k, roll=4 * k),
             Shoulder_R=J(pitch=8, yaw=8), Arm_R=J(pitch=72, yaw=24, roll=-6), Hand_R=J(flex=80),
             Shoulder_L=J(pitch=8, yaw=-8), Arm_L=J(pitch=72, yaw=-24, roll=6), Hand_L=J(flex=80),
             Thigh_R=J(pitch=42 * k, roll=-4), Leg_R=J(flex=30 + 14 * max(0, k)),
             Thigh_L=J(pitch=-42 * k, roll=4), Leg_L=J(flex=30 + 14 * max(0, -k)))


def impaled():
    """The target hanging on the blade: legs kicking fast forward and back, crossed, hands on the blade (8-tick loop)."""
    keys = [(0.0, _hanging(1), None), (s(2), _hanging(0), None), (s(4), _hanging(-1), None), (s(6), _hanging(0), None),
            (s(8), _hanging(1), None)]
    return Clip("impaled", s(8), keys, loop=True, delays=SOFT_DELAYS, grounded=False)


def _both(load=0.0, out=0.0, lean=0.0, flex=0):
    """Both blades in the body in front: 'load' turns the forearms in, 'out' tears them apart outward."""
    yaw = load * 12 - out
    return at(BODY(turn=0, lean=lean, crouch=0.14, step=0.22),
              ARMS(Shoulder_R=J(pitch=-4, yaw=6 - out * 0.15), Arm_R=J(pitch=100 - out * 0.08, yaw=yaw, roll=-6), Hand_R=J(flex=flex),
                   Shoulder_L=J(pitch=-4, yaw=-6 + out * 0.15), Arm_L=J(pitch=100 - out * 0.08, yaw=-yaw, roll=6), Hand_L=J(flex=flex)))


def impale_final():
    """28 ticks, the lethal impale: still lifted, the left blade driven in under the right (in at t4), both pulled in
    (t8), then the arms flung apart outward tearing the body in two (t10), held open, back to the stance."""
    loadl = at(BODY(turn=24, lean=-6, crouch=0.13, step=0.24),
               ARMS(Shoulder_R=J(pitch=-8, yaw=16), Arm_R=J(pitch=104, yaw=4, roll=-8), Hand_R=J(flex=2),
                    Shoulder_L=J(pitch=-12, yaw=14), Arm_L=J(pitch=10, yaw=26, roll=20), Hand_L=J(flex=110)))
    keys = [(0.0, _lifted(), None), (s(2), loadl, "slow"), (s(4), _both(lean=6), "snap"), (s(7), _both(lean=4, flex=4), None),
            (s(9), _both(load=1.0, lean=2, flex=10), "slow"), (s(10), _both(out=78, lean=-6), "snap"),
            (s(14), _both(out=96, lean=-8), None), (s(20), _both(out=90, lean=-4), None), (s(28), STANCE(), "slow")]
    return Clip("impale_final", s(28), keys, delays=SLASH_DELAYS)


IMPALE = [impale_stab, impale_hold, impale_throw, impaled, impale_final]
