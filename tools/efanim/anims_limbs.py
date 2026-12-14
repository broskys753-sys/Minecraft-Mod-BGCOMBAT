"""Limbs: the one-arm M1 set, down on the ground without legs, the regeneration and getting up.

One-arm clips are authored for the RIGHT arm left (the left one cut: whatever it does is hidden); the "_l" clips
are their mirrors. Impacts on the same ticks as the normal set (server windows open one tick later):
oa_m1_1 / oa_m1_2 at t4, oa_m1_3 at t5, oa_m1_4 at t11.
Conventions (see anims_bl): Arm_R yaw + = across to the left, - = out to the right; Root pitch + = leaning back;
pos z = up/down.
"""
from author import Pose, J, Clip
from anims_m1 import G, RELAXED, SOFT_DELAYS
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, GUARD_L, s

# the cut left arm: kept close to the body (it is hidden anyway)
NO_L = dict(Shoulder_L=J(), Arm_L=J(pitch=10, yaw=4, roll=10), Hand_L=J(flex=20))


# =========================================================================== one arm, M1 1: low right -> high left
def oa_m1_1():
    load = at(BODY(turn=-34, lean=12, crouch=0.15, shift=0.045, tilt=-4),
              ARMS(Shoulder_R=J(pitch=6, yaw=-12), Arm_R=J(pitch=18, yaw=-32, roll=-22), Hand_R=J(flex=36), **NO_L))
    whip = at(BODY(turn=-4, lean=6, crouch=0.11, step=0.04),
              ARMS(Shoulder_R=J(yaw=0), Arm_R=J(pitch=66, yaw=-4, roll=-16), Hand_R=J(flex=30), **NO_L))
    hit = at(BODY(turn=32, lean=-4, crouch=0.06, shift=-0.03, step=0.09, tilt=4),
             ARMS(Shoulder_R=J(pitch=-8, yaw=14), Arm_R=J(pitch=136, yaw=34, roll=-12), Hand_R=J(flex=10), **NO_L))
    follow = at(BODY(turn=42, lean=-7, crouch=0.06, shift=-0.04, step=0.10, tilt=5),
                ARMS(Shoulder_R=J(pitch=-12, yaw=18), Arm_R=J(pitch=158, yaw=44, roll=-10), Hand_R=J(flex=20), **NO_L))
    settle = at(BODY(turn=24, lean=2, crouch=0.08, step=0.06), ARMS(Arm_R=J(pitch=100, yaw=26, roll=-16), Hand_R=J(flex=50), **NO_L))
    keys = [(0.0, STANCE(), None), (s(2), load, "slow"), (s(3), whip, "snap"), (s(4), hit, "snap"), (s(6), follow, None),
            (s(8), settle, "slow"), (s(12), STANCE(), "slow")]
    return Clip("oa_m1_1", s(12), keys, delays=SLASH_DELAYS)


# =========================================================================== one arm, M1 2: right -> left
def oa_m1_2():
    load = at(BODY(turn=-44, lean=4, crouch=0.10, shift=0.05, tilt=-4),
              ARMS(Shoulder_R=J(pitch=-6, yaw=-16), Arm_R=J(pitch=86, yaw=-74, roll=-34), Hand_R=J(flex=84, yaw=-30), **NO_L))
    whip = at(BODY(turn=-4, lean=8, crouch=0.12, step=0.04),
              ARMS(Shoulder_R=J(yaw=4), Arm_R=J(pitch=90, yaw=-30, roll=-20), Hand_R=J(flex=58, yaw=-20), **NO_L))
    hit = at(BODY(turn=34, lean=10, crouch=0.11, shift=-0.035, step=0.09, tilt=3),
             ARMS(Shoulder_R=J(pitch=4, yaw=16), Arm_R=J(pitch=92, yaw=22, roll=-12), Hand_R=J(flex=10, yaw=-12), **NO_L))
    follow = at(BODY(turn=50, lean=8, crouch=0.13, shift=-0.05, step=0.10, tilt=5),
                ARMS(Shoulder_R=J(pitch=6, yaw=22), Arm_R=J(pitch=84, yaw=48, roll=-16), Hand_R=J(flex=30, yaw=-8), **NO_L))
    settle = at(BODY(turn=30, lean=4, crouch=0.10, step=0.06), ARMS(Arm_R=J(pitch=70, yaw=36, roll=-18), Hand_R=J(flex=52), **NO_L))
    keys = [(0.0, STANCE(), None), (s(2), load, "slow"), (s(3), whip, "snap"), (s(4), hit, "snap"), (s(6), follow, None),
            (s(8), settle, "slow"), (s(12), STANCE(), "slow")]
    return Clip("oa_m1_2", s(12), keys, delays=SLASH_DELAYS)


# =========================================================================== one arm, M1 3: lunging thrust
def oa_m1_3():
    load = at(BODY(turn=-32, lean=10, crouch=0.15, shift=0.04, tilt=-3),
              ARMS(Shoulder_R=J(pitch=-10, yaw=-18), Arm_R=J(pitch=34, yaw=-22, roll=-28), Hand_R=J(flex=118), **NO_L))
    whip = at(BODY(turn=0, lean=14, crouch=0.15, step=0.12),
              ARMS(Shoulder_R=J(yaw=4), Arm_R=J(pitch=70, yaw=-6, roll=-14), Hand_R=J(flex=70), **NO_L))
    hit = at(BODY(turn=30, lean=20, crouch=0.17, shift=-0.03, step=0.30, tilt=2),
             ARMS(Shoulder_R=J(pitch=12, yaw=22), Arm_R=J(pitch=94, yaw=6, roll=-6), Hand_R=J(flex=0), **NO_L))
    hold = at(BODY(turn=32, lean=21, crouch=0.17, shift=-0.035, step=0.32, tilt=2),
              ARMS(Shoulder_R=J(pitch=12, yaw=24), Arm_R=J(pitch=96, yaw=4, roll=-6), Hand_R=J(flex=2), **NO_L))
    back = at(BODY(turn=12, lean=8, crouch=0.12, step=0.16), ARMS(Arm_R=J(pitch=60, yaw=0, roll=-16), Hand_R=J(flex=70), **NO_L))
    keys = [(0.0, STANCE(), None), (s(3), load, "slow"), (s(4), whip, "snap"), (s(5), hit, "snap"), (s(8), hold, None),
            (s(11), back, "slow"), (s(16), STANCE(), "slow")]
    return Clip("oa_m1_3", s(16), keys, delays=SLASH_DELAYS)


# =========================================================================== one arm, M1 4: push kick
def oa_m1_4():
    chamber = at(BODY(turn=-10, lean=-10, crouch=0.04),
                 ARMS(Arm_R=J(pitch=50, yaw=-30, roll=-30), Hand_R=J(flex=80), **NO_L)).merged(
        Pose(Thigh_R=J(pitch=96, yaw=4, roll=-6), Leg_R=J(flex=118), Thigh_L=J(pitch=8, roll=6), Leg_L=J(flex=24)))
    deep = chamber.merged(Pose(Thigh_R=J(pitch=104, yaw=4, roll=-6), Leg_R=J(flex=124), Root=J(pitch=12, pos=(0, -0.04, -0.07))))
    whip = at(BODY(turn=4, lean=-16, crouch=0.03, step=0.06),
              ARMS(Arm_R=J(pitch=30, yaw=-50, roll=-40), Hand_R=J(flex=60), **NO_L)).merged(
        Pose(Thigh_R=J(pitch=98, roll=-4), Leg_R=J(flex=60), Thigh_L=J(pitch=4, roll=6), Leg_L=J(flex=16)))
    hit = at(BODY(turn=10, lean=-22, crouch=0.02, step=0.24),
             ARMS(Arm_R=J(pitch=10, yaw=-60, roll=-50), Hand_R=J(flex=40), **NO_L)).merged(
        Pose(Thigh_R=J(pitch=96, roll=-4), Leg_R=J(flex=2), Thigh_L=J(pitch=-6, roll=6), Leg_L=J(flex=10)))
    hold = hit.merged(Pose(Thigh_R=J(pitch=90, roll=-4), Leg_R=J(flex=6)))
    down = at(BODY(turn=4, lean=4, crouch=0.10, step=0.20), ARMS(Arm_R=J(pitch=40, yaw=-10, roll=-20), Hand_R=J(flex=80), **NO_L))
    keys = [(0.0, STANCE(), None), (s(5), chamber, "slow"), (s(9), deep, "slow"), (s(10), whip, "snap"), (s(11), hit, "snap"),
            (s(15), hold, None), (s(19), down, "slow"), (s(28), STANCE(), "slow")]
    return Clip("oa_m1_4", s(28), keys, delays=SLASH_DELAYS)


def _mirror(clip, name):
    keys = [(t, p.mirrored(), e) for (t, p, e) in clip.keys]
    return Clip(name, clip.length, keys, delays=clip.delays, grounded=clip.grounded)


def oa_m1_1_l(): return _mirror(oa_m1_1(), "oa_m1_1_l")
def oa_m1_2_l(): return _mirror(oa_m1_2(), "oa_m1_2_l")
def oa_m1_3_l(): return _mirror(oa_m1_3(), "oa_m1_3_l")
def oa_m1_4_l(): return _mirror(oa_m1_4(), "oa_m1_4_l")


# =========================================================================== down on the ground (no legs)
def LYING(breath=0.0, head=0.0, reach=0.0):
    """On the back on the ground, head lifted, arms clawing at the ground; the leg stumps are hidden."""
    return G(Root=J(pitch=84, pos=(0, 0.0, -0.60)), Torso=J(pitch=-4 + 2 * breath), Chest=J(pitch=-6 + 3 * breath),
             Head=J(pitch=-34 + head * 6, yaw=head * 20),
             Shoulder_R=J(), Shoulder_L=J(),
             Arm_R=J(pitch=40 + 30 * reach, yaw=-10, roll=-40), Hand_R=J(flex=30 + 20 * reach),
             Arm_L=J(pitch=40 - 30 * reach, yaw=10, roll=40), Hand_L=J(flex=30 - 10 * reach),
             Thigh_R=J(pitch=20), Leg_R=J(flex=10), Thigh_L=J(pitch=20), Leg_L=J(flex=10))


def downed_fall():
    buckle = G(Root=J(pitch=-6, pos=(0, 0.0, -0.30)), Chest=J(pitch=-10), Head=J(pitch=10),
               Arm_R=J(pitch=60, roll=-30), Hand_R=J(flex=40), Arm_L=J(pitch=60, roll=30), Hand_L=J(flex=40),
               Thigh_R=J(pitch=40), Leg_R=J(flex=60), Thigh_L=J(pitch=40), Leg_L=J(flex=60))
    tip = G(Root=J(pitch=50, pos=(0, -0.05, -0.50)), Chest=J(pitch=8), Head=J(pitch=-20),
            Arm_R=J(pitch=100, yaw=-20, roll=-50), Hand_R=J(flex=20), Arm_L=J(pitch=100, yaw=20, roll=50), Hand_L=J(flex=20))
    slam = LYING(0, 0, 0).merged(Pose(Root=J(pitch=90, pos=(0, -0.05, -0.64)), Head=J(pitch=-10)))
    keys = [(0.0, STANCE(), None), (s(4), buckle, "slow"), (s(8), tip, None), (s(10), slam, "snap"), (s(14), LYING(), "slow")]
    return Clip("downed_fall", s(14), keys, delays=SOFT_DELAYS, grounded=False)


def downed_fall_slow():
    """downed_fall three times slower: the fall in the slow motion of Malakor's reaping final (~2 s)."""
    c = downed_fall()
    keys = [(t * 3, p, sh) for (t, p, sh) in c.keys]
    return Clip("downed_fall_slow", c.length * 3, keys, delays=SOFT_DELAYS, grounded=False)


def downed():
    """Lying there, bleeding: breathing hard, head rolling, one arm then the other clawing the ground (loop)."""
    keys = [(0.0, LYING(0, 0, 0), None), (s(10), LYING(1, 0.6, 0.8), None), (s(20), LYING(0, -0.3, 0), None),
            (s(30), LYING(1, -0.7, -0.8), None), (s(40), LYING(0, 0, 0), None)]
    return Clip("downed", s(40), keys, loop=True, delays=SOFT_DELAYS, grounded=False)


# =========================================================================== regeneration
def _tense(k=1.0, shake=0.0):
    """Standing, curled over the wounds, every muscle tense."""
    return at(BODY(lean=20 * k, crouch=0.16 * k, tilt=3 * shake),
              ARMS(Shoulder_R=J(pitch=10 * k, yaw=10), Arm_R=J(pitch=40 * k, yaw=30, roll=-16 + 4 * shake), Hand_R=J(flex=110 * k),
                   Shoulder_L=J(pitch=10 * k, yaw=-10), Arm_L=J(pitch=40 * k, yaw=-30, roll=16 + 4 * shake), Hand_L=J(flex=110 * k))).merged(
        Pose(Head=J(pitch=24 * k + 3 * shake)))


def regen():
    """50 ticks: curled and shaking while the limbs grow (t0-28), arching back as they come out (t28-40), steaming, upright."""
    keys = [(0.0, STANCE(), None), (s(5), _tense(1.0), "slow")]
    for i, t in enumerate(range(8, 28, 3)):
        keys.append((s(t), _tense(1.0 + 0.05 * (i % 2), 1 if i % 2 else -1), None))
    arch = at(BODY(lean=-14, crouch=0.06), ARMS(Arm_R=J(pitch=30, yaw=-30, roll=-50), Hand_R=J(flex=50),
                                                Arm_L=J(pitch=30, yaw=30, roll=50), Hand_L=J(flex=50))).merged(Pose(Head=J(pitch=-26)))
    keys += [(s(32), arch, None), (s(40), arch.merged(Pose(Head=J(pitch=-18))), None), (s(50), STANCE(), "slow")]
    return Clip("regen", s(50), keys, delays=SOFT_DELAYS)


def regen_downed():
    """Lying: arching off the ground, clawing, while the legs grow back (50 ticks)."""
    keys = [(0.0, LYING(), None)]
    for i, t in enumerate(range(5, 46, 5)):
        k = 1 if i % 2 else -1
        keys.append((s(t), LYING(1 if i % 2 else 0, 0.4 * k, 0.9 * k).merged(Pose(Chest=J(pitch=-14 if i % 2 else -4))), None))
    keys.append((s(50), LYING(), None))
    return Clip("regen_downed", s(50), keys, delays=SOFT_DELAYS, grounded=False)


def regen_getup():
    """24 ticks: from the back to sitting, legs under, a crouch, standing."""
    sit = G(Root=J(pitch=10, pos=(0, -0.05, -0.56)), Torso=J(pitch=-6), Chest=J(pitch=-8), Head=J(pitch=6),
            Arm_R=J(pitch=-30, roll=-20), Hand_R=J(flex=20), Arm_L=J(pitch=-30, roll=20), Hand_L=J(flex=20),
            Thigh_R=J(pitch=100, roll=-10), Leg_R=J(flex=120), Thigh_L=J(pitch=100, roll=10), Leg_L=J(flex=120))
    kneel = G(Root=J(pitch=-24, pos=(0, 0.05, -0.42)), Chest=J(pitch=-10), Head=J(pitch=16),
              Arm_R=J(pitch=40, yaw=10, roll=-10), Hand_R=J(flex=60), Arm_L=J(pitch=40, yaw=-10, roll=10), Hand_L=J(flex=60),
              Thigh_R=J(pitch=110, roll=-6), Leg_R=J(flex=140), Thigh_L=J(pitch=80, roll=6), Leg_L=J(flex=120))
    rise = at(BODY(lean=24, crouch=0.24), ARMS(**GUARD_L, Arm_R=J(pitch=40, roll=-14), Hand_R=J(flex=70)))
    keys = [(0.0, LYING(), None), (s(6), sit, "slow"), (s(12), kneel, None), (s(18), rise, "slow"), (s(24), STANCE(), "slow")]
    return Clip("regen_getup", s(24), keys, delays=SOFT_DELAYS, grounded=False)


LIMBS = [downed_fall_slow, oa_m1_1, oa_m1_2, oa_m1_3, oa_m1_4, oa_m1_1_l, oa_m1_2_l, oa_m1_3_l, oa_m1_4_l,
         downed_fall, downed, regen, regen_downed, regen_getup]
