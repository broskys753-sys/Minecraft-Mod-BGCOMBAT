"""The M1 combo (v0.4), copied from the reference video (Roblox Battlegrounds, explosion user):

    m1_1          quick left hook, short step in                                impact 0.15 s (tick 3)   0.50 s
    m1_2          right counter hook, the legs step forward                     impact 0.15 s (tick 3)   0.55 s
    m1_3          right hook + left knee in one input                           impacts tick 3 and 8      0.80 s
    m1_4          charge (right fist drawn back), lunge, long right straight    impact 0.45 s (tick 9)   1.10 s
                  -> the big explosion
    m1_4_air_kick jump + 4th: arms spread, front flip, heel drop, crouch landing impact 0.40 s (tick 8)   1.05 s
    block_*       forearms crossed in an X in front of the face

Every clip starts and ends in the RELAXED stance (arms hanging, no boxing guard), symmetric left/right, so the
clips blend into each other and into Epic Fight's idle. DELAYS put the hips first and the fist last: impact keys
sit ~0.03 s before the active tick so the fist arrives exactly on it. FX_POINTS (printed by fx_points()) are the
fist / knee / heel positions at each impact, used by the Java explosion effects.
"""
from author import Pose, J, Clip

DELAYS = {
    "Root": 0.0, "Thigh_R": 0.0, "Thigh_L": 0.0, "Leg_R": 0.006, "Leg_L": 0.006,
    "Torso": 0.008, "Chest": 0.016, "Head": 0.024,
    "Shoulder_R": 0.02, "Shoulder_L": 0.02, "Arm_R": 0.026, "Arm_L": 0.026,
    "Hand_R": 0.032, "Hand_L": 0.032, "Tool_R": 0.036, "Tool_L": 0.036,
}
KICK_DELAYS = dict(DELAYS, Leg_R=0.012, Leg_L=0.008, Arm_R=0.03, Arm_L=0.03, Hand_R=0.036, Hand_L=0.036)


# =========================================================================== guard
def RELAXED():
    """Relaxed, symmetric stance: feet a little apart, knees soft, arms hanging at the sides (no guard)."""
    return Pose(
        Root=J(pos=(0, 0, -0.025)),
        Thigh_R=J(pitch=6, yaw=6, roll=-5), Leg_R=J(flex=12),
        Thigh_L=J(pitch=6, yaw=-6, roll=5), Leg_L=J(flex=12),
        Torso=J(pitch=-3), Chest=J(pitch=-2), Head=J(pitch=5),
        Shoulder_R=J(pitch=0), Shoulder_L=J(pitch=0),
        Arm_R=J(pitch=4, yaw=0, roll=-6), Hand_R=J(flex=12), Tool_R=J(pitch=0),
        Arm_L=J(pitch=4, yaw=0, roll=6), Hand_L=J(flex=12), Tool_L=J(pitch=0),
    )


def G(**over):
    return RELAXED().merged(Pose(**over))


def _look(root_yaw, torso_yaw, chest_yaw, spine_pitch=0.0, k=0.85):
    """Head that keeps looking at the target: cancels most of the spine rotation."""
    return J(pitch=-spine_pitch * 0.9 + 4, yaw=-(root_yaw + torso_yaw + chest_yaw) * k)


# =========================================================================== right punch pieces
def R_LOAD(depth=1.0):
    """Wind-up for a right punch: hips and chest coil back to the right, weight sinks onto the right leg,
    the right elbow draws back. depth scales the coil (the 2nd punch of the double has a shorter one)."""
    ry, ty, cy = -10 * depth, -5 * depth, -8 * depth
    return G(
        Root=J(yaw=ry, roll=-2 * depth, pos=(0.012 * depth, -0.01, -0.075)),
        Torso=J(pitch=-5, yaw=ty), Chest=J(pitch=-4, yaw=cy, roll=-2 * depth),
        Head=_look(ry, ty, cy, -9),
        Shoulder_R=J(pitch=0, yaw=-8 * depth), Shoulder_L=J(pitch=5, yaw=4 * depth),
        Arm_R=J(pitch=38, yaw=-10, roll=-16), Hand_R=J(flex=122),
        Arm_L=J(pitch=16, yaw=4, roll=8), Hand_L=J(flex=30),
        Thigh_R=J(pitch=12, yaw=6, roll=-7), Leg_R=J(flex=30),
        Thigh_L=J(pitch=8, yaw=-8, roll=7), Leg_L=J(flex=22),
    )


def R_IMPACT(reach=1.0):
    """Right punch at full extension: hips +32, waist +13, chest +20 (65 deg of turn), right shoulder forward,
    weight moved onto the left leg, right heel pivoted (right thigh turned in), left arm swung back."""
    ry, ty, cy = 32 * reach, 13 * reach, 20 * reach
    return G(
        Root=J(yaw=ry, roll=2, pos=(-0.01, 0.06 * reach, -0.07)),
        Torso=J(pitch=-7, yaw=ty, roll=2), Chest=J(pitch=-7, yaw=cy, roll=3),
        Head=_look(ry, ty, cy, -14),
        Shoulder_R=J(pitch=9, yaw=16), Shoulder_L=J(pitch=-3, yaw=-8),
        Arm_R=J(pitch=92, yaw=-60, roll=-4), Hand_R=J(flex=3), Tool_R=J(pitch=2),
        Arm_L=J(pitch=-20, yaw=2, roll=12), Hand_L=J(flex=38), Tool_L=J(pitch=0),
        Thigh_R=J(pitch=4, yaw=-16, roll=-6), Leg_R=J(flex=24),
        Thigh_L=J(pitch=16, yaw=-30, roll=6), Leg_L=J(flex=26),
    )


def R_FOLLOW(reach=1.0):
    """A hair after impact: the arm starts to come back, the hips keep a little of the turn."""
    p = R_IMPACT(reach)
    return p.merged(Pose(
        Root=J(yaw=28 * reach, roll=1.5, pos=(-0.008, 0.055 * reach, -0.07)),
        Arm_R=J(pitch=88, yaw=-54, roll=-6), Hand_R=J(flex=24),
    ))


def L_LOAD(depth=1.0):
    return R_LOAD(depth).mirrored()


def L_IMPACT(reach=1.0):
    return R_IMPACT(reach).mirrored()


def L_FOLLOW(reach=1.0):
    return R_FOLLOW(reach).mirrored()


SOFT_DELAYS = {"Root": 0.0, "Torso": 0.01, "Chest": 0.02, "Head": 0.03, "Arm_R": 0.025, "Arm_L": 0.025, "Hand_R": 0.03, "Hand_L": 0.03}

# =========================================================================== M1 1 - quick left hook (v0.4.4)
def m1_1():
    # short and fast: the torso twists to the left side (load), a small step in, then the hips and chest snap
    # round to the right and the left arm hooks forward and inward; short range, quick return
    load = L_HOOK_LOAD(0.7).merged(Pose(Root=J(yaw=14, roll=3, pos=(0.02, 0.02, -0.07))))
    imp = L_HOOK_IMPACT(0.6).merged(Pose(Root=J(yaw=-30, pitch=-8, roll=-9, pos=(0.03, 0.10, -0.08)),
                                         Shoulder_L=J(pitch=10, yaw=-18),
                                         Arm_L=J(pitch=90, yaw=-4, roll=22), Hand_L=J(flex=12), Tool_L=J(pitch=2)))  # arm reaching out, elbow just soft
    follow = imp.merged(Pose(Root=J(yaw=-26, pitch=-7, roll=-8, pos=(0.03, 0.10, -0.08)),
                             Arm_L=J(pitch=88, yaw=-12, roll=20), Hand_L=J(flex=20)))
    keys = [
        (0.00, G(), None),
        (0.05, load, "slow"),
        (0.12, imp, "slow"),                          # tick 3
        (0.19, follow, None),
        (0.33, G(Root=J(yaw=-8, roll=-3, pos=(0.01, 0.06, -0.05)), Chest=J(yaw=-4),
                 Arm_L=J(pitch=30, yaw=10, roll=16), Hand_L=J(flex=56),
                 Thigh_L=J(pitch=2, yaw=4, roll=8), Leg_L=J(flex=18)), None),
        (0.50, G(), None),
    ]
    return Clip("m1_1", 0.50, keys, delays=DELAYS)


# =========================================================================== hooks
def L_HOOK_LOAD(k=1.0):
    """Left hook wind-up: hips turn away (right shoulder forward), left elbow opens wide and high."""
    return G(
        Root=J(yaw=18 * k, roll=4 * k, pos=(0.02 * k, 0.0, -0.07)),
        Torso=J(pitch=-6, yaw=8 * k), Chest=J(pitch=-5, yaw=10 * k, roll=3 * k), Head=_look(18 * k, 8 * k, 10 * k, -11),
        Shoulder_L=J(pitch=4, yaw=8 * k), Shoulder_R=J(yaw=-4 * k),
        Arm_L=J(pitch=58, yaw=34, roll=58), Hand_L=J(flex=96),
        Arm_R=J(pitch=10, yaw=0, roll=-10), Hand_R=J(flex=40),
        Thigh_R=J(pitch=8, yaw=6, roll=-5), Leg_R=J(flex=18),
        Thigh_L=J(pitch=10, yaw=-4, roll=6), Leg_L=J(flex=28),
    )


def L_HOOK_IMPACT(k=1.0):
    """Left hook landed, lunging: the body leans in sideways (to its right) and forward, the hips and chest have
    turned ~70 deg, the left arm sweeps across horizontally with the elbow bent, the left leg trails behind."""
    ry, ty, cy = -34 * k, -14 * k, -20 * k
    return G(
        Root=J(yaw=ry, pitch=-12 * k, roll=-18 * k, pos=(0.04 * k, 0.14 * k, -0.11 * k)),
        Torso=J(pitch=-8 * k, yaw=ty, roll=-5 * k), Chest=J(pitch=-6 * k, yaw=cy, roll=-4 * k),
        Head=J(pitch=24 * k, yaw=-(ry + ty + cy) * 0.8, roll=16 * k),
        Shoulder_L=J(pitch=8, yaw=-16), Shoulder_R=J(pitch=-4, yaw=8),
        Arm_L=J(pitch=86, yaw=-6, roll=34), Hand_L=J(flex=78), Tool_L=J(pitch=4),
        Arm_R=J(pitch=-14, yaw=-4, roll=-16), Hand_R=J(flex=46),
        Thigh_R=J(pitch=34 * k, yaw=20 * k, roll=-4), Leg_R=J(flex=44 * k),
        Thigh_L=J(pitch=-26 * k, yaw=10 * k, roll=14 * k), Leg_L=J(flex=8),
    )


def R_HOOK_LOAD(k=1.0):
    return L_HOOK_LOAD(k).mirrored()


def R_HOOK_IMPACT(k=1.0):
    return L_HOOK_IMPACT(k).mirrored()


# =========================================================================== M1 2 - right counter hook (v0.4.4)
def m1_2():
    # straight out of the left hook: the torso counter-rotates to the right side and the right arm hooks in,
    # the legs step to keep the balance and carry the body a little forward
    load = R_HOOK_LOAD(0.8).merged(Pose(Root=J(yaw=-16, roll=-3, pos=(-0.02, 0.04, -0.08))))
    imp = R_HOOK_IMPACT(0.75).merged(Pose(Root=J(yaw=32, pitch=-9, roll=12, pos=(-0.04, 0.16, -0.09)),
                                           Shoulder_R=J(pitch=10, yaw=18),
                                           Arm_R=J(pitch=90, yaw=4, roll=-22), Hand_R=J(flex=12), Tool_R=J(pitch=2),
                                           Thigh_L=J(pitch=38, yaw=-18, roll=6), Leg_L=J(flex=50),
                                           Thigh_R=J(pitch=-18, yaw=-10, roll=-12), Leg_R=J(flex=14)))
    hold = imp.merged(Pose(Root=J(yaw=28, pitch=-8, roll=11, pos=(-0.04, 0.17, -0.09)),
                           Arm_R=J(pitch=88, yaw=12, roll=-20), Hand_R=J(flex=20)))
    keys = [
        (0.00, G(), None),
        (0.06, load, "slow"),
        (0.13, imp, "slow"),                          # tick 3
        (0.24, hold, None),
        (0.38, G(Root=J(yaw=8, roll=3, pos=(-0.01, 0.10, -0.05)), Chest=J(yaw=4),
                 Arm_R=J(pitch=30, yaw=-10, roll=-16), Hand_R=J(flex=56),
                 Thigh_R=J(pitch=4, yaw=-4, roll=-8), Leg_R=J(flex=18), Thigh_L=J(pitch=16, yaw=-6, roll=6), Leg_L=J(flex=24)), None),
        (0.55, G(), None),
    ]
    return Clip("m1_2", 0.55, keys, delays=DELAYS)


# =========================================================================== M1 3 - right hook + left knee
def KNEE(k=1.0):
    """Left knee driven up and forward, hips pushed in, body upright/slightly back, arms spread for balance."""
    return G(
        Root=J(yaw=-10 * k, pitch=6 * k, roll=6 * k, pos=(0.0, 0.10 * k, -0.02)),
        Torso=J(pitch=-6 * k, yaw=-4 * k), Chest=J(pitch=-8 * k, yaw=-2 * k), Head=J(pitch=12, yaw=14 * k),
        Shoulder_R=J(pitch=6, yaw=6), Shoulder_L=J(pitch=6, yaw=-6),
        Arm_R=J(pitch=46, yaw=-14, roll=-48), Hand_R=J(flex=54),
        Arm_L=J(pitch=40, yaw=14, roll=50), Hand_L=J(flex=60),
        Thigh_L=J(pitch=98 * k, yaw=-8, roll=6), Leg_L=J(flex=118 * k),
        Thigh_R=J(pitch=-6, yaw=4, roll=-4), Leg_R=J(flex=14),
    )


def m1_3():
    hook = R_HOOK_IMPACT(0.75)
    keys = [
        (0.00, G(), None),
        (0.06, R_HOOK_LOAD(0.8), "slow"),
        (0.12, hook, "slow"),                         # hook, tick 3
        (0.22, hook.merged(Pose(Root=J(yaw=18, pitch=-6, roll=8, pos=(-0.02, 0.10, -0.08)),
                                Arm_R=J(pitch=70, yaw=10, roll=-30), Hand_R=J(flex=80),
                                Thigh_L=J(pitch=10, yaw=-4, roll=8), Leg_L=J(flex=40))), None),
        (0.30, G(Root=J(yaw=-4, pitch=-6, pos=(0.0, 0.10, -0.09)), Torso=J(pitch=-8), Chest=J(pitch=-6),
                 Arm_R=J(pitch=40, yaw=-14, roll=-40), Hand_R=J(flex=60),
                 Arm_L=J(pitch=34, yaw=14, roll=40), Hand_L=J(flex=60),
                 Thigh_L=J(pitch=40, roll=6), Leg_L=J(flex=90), Thigh_R=J(pitch=12, roll=-4), Leg_R=J(flex=34)), "slow"),
        (0.375, KNEE(), "slow"),                      # knee, tick 8
        (0.48, KNEE(0.85), None),
        (0.62, G(Root=J(yaw=-4, pos=(0, 0.08, -0.05)),
                 Arm_R=J(pitch=10, roll=-14), Hand_R=J(flex=30), Arm_L=J(pitch=10, roll=14), Hand_L=J(flex=30),
                 Thigh_L=J(pitch=24, roll=6), Leg_L=J(flex=40)), None),
        (0.80, G(), None),
    ]
    return Clip("m1_3", 0.80, keys, delays=DELAYS)


# =========================================================================== M1 4 - charged lunging straight
def CHARGE(k=1.0):
    """Right fist drawn back by the hip, body coiled away, left arm pointing at the target, knees loaded."""
    return G(
        Root=J(yaw=-26 * k, pitch=-4, roll=-3, pos=(0.02, -0.04, -0.10 * k)),
        Torso=J(pitch=-6, yaw=-8 * k), Chest=J(pitch=-6, yaw=-10 * k, roll=-3), Head=_look(-26 * k, -8 * k, -10 * k, -16),
        Shoulder_R=J(pitch=-4, yaw=-12), Shoulder_L=J(pitch=8, yaw=10),
        Arm_R=J(pitch=-26, yaw=-6, roll=-22), Hand_R=J(flex=118), Tool_R=J(pitch=-6),
        Arm_L=J(pitch=74, yaw=-24, roll=4), Hand_L=J(flex=24),
        Thigh_R=J(pitch=10, yaw=14, roll=-6), Leg_R=J(flex=44 * k),
        Thigh_L=J(pitch=20, yaw=-4, roll=6), Leg_L=J(flex=38 * k),
    )


def LUNGE(k=1.0):
    """Long right straight at the end of a deep lunge: hips +40, chest +20 (more than 70 deg of turn), the body
    leaning into the punch, front (left) knee bent, back (right) leg straight, left arm thrown back."""
    ry, ty, cy = 40 * k, 14 * k, 20 * k
    return G(
        Root=J(yaw=ry, pitch=-16 * k, roll=3, pos=(-0.02, 0.22 * k, -0.16 * k)),
        Torso=J(pitch=-8 * k, yaw=ty, roll=2), Chest=J(pitch=-6 * k, yaw=cy, roll=3),
        Head=_look(ry, ty, cy, -30 * k),
        Shoulder_R=J(pitch=10, yaw=20), Shoulder_L=J(pitch=-6, yaw=-10),
        Arm_R=J(pitch=94, yaw=-78, roll=-4), Hand_R=J(flex=2), Tool_R=J(pitch=2),
        Arm_L=J(pitch=-34, yaw=4, roll=16), Hand_L=J(flex=50),
        Thigh_L=J(pitch=56 * k, yaw=-34 * k, roll=8), Leg_L=J(flex=66 * k),
        Thigh_R=J(pitch=-24 * k, yaw=-26 * k, roll=-6), Leg_R=J(flex=6),
    )


def m1_4():
    c1, c2 = CHARGE(0.85), CHARGE(1.0)
    shake = c2.merged(Pose(Root=J(yaw=-28, pitch=-5, roll=-2, pos=(0.02, -0.045, -0.11)), Arm_R=J(pitch=-30, yaw=-8, roll=-24)))
    keys = [
        (0.00, G(), None),
        (0.12, c1, "snap"),
        (0.24, c2, None),
        (0.32, shake, None),                          # holds the charge (the fist glows here)
        (0.42, LUNGE(), "slow"),                      # impact, tick 9
        (0.62, LUNGE(0.96).merged(Pose(Arm_R=J(pitch=92, yaw=-74, roll=-4), Hand_R=J(flex=8))), None),
        (0.84, G(Root=J(yaw=14, pitch=-6, pos=(0.0, 0.12, -0.08)), Torso=J(pitch=-5, yaw=4), Chest=J(pitch=-4, yaw=6),
                 Arm_R=J(pitch=40, yaw=-20, roll=-12), Hand_R=J(flex=50), Arm_L=J(pitch=-8, roll=10), Hand_L=J(flex=24),
                 Thigh_L=J(pitch=24, yaw=-12, roll=6), Leg_L=J(flex=34), Thigh_R=J(pitch=-6, yaw=-8), Leg_R=J(flex=16)), None),
        (1.10, G(), None),
    ]
    return Clip("m1_4", 1.10, keys, delays=DELAYS)


# =========================================================================== jump + 4th - front flip heel drop
def AIRPOSE(pitch, pz=0.0, **over):
    base = Pose(Root=J(pitch=pitch, pos=(0, 0, pz)), Torso=J(pitch=-4), Chest=J(pitch=-4), Head=J(pitch=6))
    return base.merged(Pose(**over))


def m1_4_air_kick():
    T_ARMS = dict(Arm_R=J(pitch=8, yaw=-4, roll=-84), Hand_R=J(flex=16), Arm_L=J(pitch=8, yaw=4, roll=84), Hand_L=J(flex=16))
    TUCK = dict(Thigh_R=J(pitch=96, yaw=6, roll=-6), Leg_R=J(flex=124), Thigh_L=J(pitch=96, yaw=-6, roll=6), Leg_L=J(flex=124),
                Arm_R=J(pitch=60, yaw=-6, roll=-30), Hand_R=J(flex=96), Arm_L=J(pitch=60, yaw=6, roll=30), Hand_L=J(flex=96),
                Torso=J(pitch=-14), Chest=J(pitch=-14), Head=J(pitch=-20))
    keys = [
        (0.00, AIRPOSE(0, 0.0, Thigh_R=J(pitch=24, roll=-6), Leg_R=J(flex=40), Thigh_L=J(pitch=20, roll=6), Leg_L=J(flex=36), **T_ARMS), None),
        (0.08, AIRPOSE(-30, 0.10, Thigh_R=J(pitch=60, roll=-6), Leg_R=J(flex=90), Thigh_L=J(pitch=56, roll=6), Leg_L=J(flex=86), **T_ARMS), "slow"),
        (0.15, AIRPOSE(-120, 0.22, **TUCK), None),
        (0.22, AIRPOSE(-210, 0.26, **TUCK), None),
        # coming out of the flip: the right leg opens straight up above the head, the left stays tucked
        (0.30, AIRPOSE(-292, 0.22, Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=-10),
                       Thigh_R=J(pitch=170, yaw=4, roll=-6), Leg_R=J(flex=6), Thigh_L=J(pitch=70, roll=6), Leg_L=J(flex=110),
                       Arm_R=J(pitch=30, roll=-50), Hand_R=J(flex=40), Arm_L=J(pitch=30, roll=50), Hand_L=J(flex=40)), None),
        # heel drop: the straight leg chops down in front
        (0.375, AIRPOSE(-372, 0.08, Torso=J(pitch=-10), Chest=J(pitch=-8), Head=J(pitch=22),
                        Thigh_R=J(pitch=58, yaw=2, roll=-4), Leg_R=J(flex=2), Thigh_L=J(pitch=50, roll=6), Leg_L=J(flex=80),
                        Arm_R=J(pitch=-20, roll=-40), Hand_R=J(flex=30), Arm_L=J(pitch=-20, roll=40), Hand_L=J(flex=30)), "slow"),  # tick 8
        # crouch landing, arms raised out, head down (as in the video)
        (0.52, AIRPOSE(-380, -0.36, Torso=J(pitch=-14), Chest=J(pitch=-10), Head=J(pitch=-14),
                       Thigh_R=J(pitch=86, yaw=10, roll=-10), Leg_R=J(flex=118), Thigh_L=J(pitch=82, yaw=-10, roll=10), Leg_L=J(flex=116),
                       Arm_R=J(pitch=130, yaw=-10, roll=-34), Hand_R=J(flex=34), Arm_L=J(pitch=130, yaw=10, roll=34), Hand_L=J(flex=34)), "snap"),
        (0.70, AIRPOSE(-376, -0.32, Torso=J(pitch=-12), Chest=J(pitch=-8), Head=J(pitch=-10),
                       Thigh_R=J(pitch=80, yaw=10, roll=-10), Leg_R=J(flex=110), Thigh_L=J(pitch=76, yaw=-10, roll=10), Leg_L=J(flex=108),
                       Arm_R=J(pitch=110, yaw=-10, roll=-38), Hand_R=J(flex=40), Arm_L=J(pitch=110, yaw=10, roll=38), Hand_L=J(flex=40)), None),
        (1.05, RELAXED().merged(Pose(Root=J(pitch=-360, pos=(0, 0, -0.025)))), None),
    ]
    return Clip("m1_4_air_kick", 1.05, keys, delays=KICK_DELAYS, grounded=False)


# =========================================================================== block: forearms crossed in an X
def XBLOCK(push=0.0):
    return G(
        Root=J(pos=(0, -0.02 - push * 0.05, -0.05 - push * 0.03)),
        Torso=J(pitch=-4 + push * 8), Chest=J(pitch=-4 + push * 6), Head=J(pitch=10 - push * 4),
        Shoulder_R=J(pitch=8, yaw=10), Shoulder_L=J(pitch=8, yaw=-10),
        Arm_R=J(pitch=100 - push * 8, yaw=10, roll=70), Hand_R=J(flex=100), Tool_R=J(pitch=-6),
        Arm_L=J(pitch=110 - push * 8, yaw=-10, roll=-70), Hand_L=J(flex=100), Tool_L=J(pitch=-6),
        Thigh_R=J(pitch=8, yaw=6, roll=-6), Leg_R=J(flex=18 + push * 12),
        Thigh_L=J(pitch=8, yaw=-6, roll=6), Leg_L=J(flex=18 + push * 12),
    )


def block_start():
    keys = [(0.00, G(), None), (0.10, XBLOCK(-0.15), "snap"), (0.18, XBLOCK(), None)]
    return Clip("block_start", 0.18, keys, delays=SOFT_DELAYS)


def block_hold():
    a, b = XBLOCK(), XBLOCK(0.08)
    keys = [(0.00, a, None), (0.6, b, None), (1.2, a, None)]
    return Clip("block_hold", 1.2, keys, loop=True)


def block_impact():
    keys = [(0.00, XBLOCK(), None), (0.06, XBLOCK(1.0), "snap"), (0.18, XBLOCK(0.6), None), (0.35, XBLOCK(), None)]
    return Clip("block_impact", 0.35, keys, delays=SOFT_DELAYS)


M1 = [m1_1, m1_2, m1_3, m1_4, m1_4_air_kick]  # v0.4.4

# impact time (s) and the joint whose tip is the striking point, per clip (FX positions for Java)
IMPACTS = {"m1_1": [(0.20, "Tool_R")], "m1_2": [(0.20, "Tool_L")], "m1_3": [(0.25, "Leg_L")],
           "m1_4": [(0.45, "Tool_R")], "m1_4_air_kick": [(0.40, "Leg_R")]}


# =========================================================================== dashes (copied from the 2nd reference video)
def _dive(side):
    """Side dodge (v0.4.3, written to the spec): side = +1 right / -1 left. Authored for the RIGHT (positive root
    roll tilts to the character's right), mirrored for the left. The character keeps facing forward (no root yaw):
    the whole body moves sideways.
      0.00-0.05  preparation: centre of mass down, knees bend, weight onto the push leg (left), slight lean right
      0.05-0.11  push: the left leg extends and drives the body right, the right leg reaches out bent
      0.11-0.32  the low dodge (synchronised with the 6 ticks of movement): body low and leaning right, the
                 right leg takes the weight, the left leg trails stretched, arms away from the body for balance
      0.32-0.58  recovery: the trailing leg comes back under, the torso straightens, the arms come down"""
    def P(roll, pz, px, tl, tr, ar, al, head_roll=None, torso=0.0, chest=0.0, pitch=-6):
        return G(Root=J(roll=roll, pitch=pitch, pos=(px, 0.0, pz)),
                 Torso=J(pitch=-6, roll=torso), Chest=J(pitch=-4, roll=chest),
                 Head=J(pitch=8 + (-pitch) * 0.5, roll=-(roll + torso + chest) * 0.85 if head_roll is None else head_roll),
                 Thigh_L=tl[0], Leg_L=tl[1], Thigh_R=tr[0], Leg_R=tr[1],
                 Arm_R=ar[0], Hand_R=ar[1], Arm_L=al[0], Hand_L=al[1])

    prep = P(7, -0.13, -0.035,
             (J(pitch=30, yaw=-6, roll=8), J(flex=64)), (J(pitch=20, yaw=6, roll=-8), J(flex=44)),
             (J(pitch=14, yaw=-4, roll=-22), J(flex=40)), (J(pitch=18, yaw=4, roll=20), J(flex=44)), torso=3)
    push = P(22, -0.17, 0.05,
             (J(pitch=4, yaw=-4, roll=40), J(flex=6)), (J(pitch=32, yaw=8, roll=-24), J(flex=74)),
             (J(pitch=10, yaw=-6, roll=-42), J(flex=30)), (J(pitch=26, yaw=6, roll=56), J(flex=24)), torso=6, chest=4)
    low = P(27, -0.24, 0.06,
            (J(pitch=-2, yaw=-4, roll=46), J(flex=4)), (J(pitch=46, yaw=10, roll=-20), J(flex=98)),
            (J(pitch=16, yaw=-6, roll=-48), J(flex=26)), (J(pitch=30, yaw=6, roll=62), J(flex=22)), torso=6, chest=5, pitch=-8)
    low2 = P(24, -0.23, 0.05,
             (J(pitch=2, yaw=-4, roll=40), J(flex=10)), (J(pitch=44, yaw=10, roll=-18), J(flex=96)),
             (J(pitch=14, yaw=-6, roll=-44), J(flex=28)), (J(pitch=28, yaw=6, roll=58), J(flex=24)), torso=5, chest=4, pitch=-8)
    gather = P(12, -0.17, 0.02,
               (J(pitch=22, yaw=-6, roll=18), J(flex=52)), (J(pitch=34, yaw=8, roll=-14), J(flex=80)),
               (J(pitch=12, yaw=-4, roll=-30), J(flex=34)), (J(pitch=16, yaw=4, roll=36), J(flex=36)), torso=3, chest=2)
    settle = P(3, -0.07, 0.0,
               (J(pitch=10, yaw=-6, roll=8), J(flex=22)), (J(pitch=12, yaw=6, roll=-8), J(flex=26)),
               (J(pitch=6, roll=-12), J(flex=18)), (J(pitch=6, roll=12), J(flex=18)), pitch=-3)
    keys = [(0.00, G(), None), (0.05, prep, "snap"), (0.11, push, "snap"), (0.21, low, None), (0.31, low2, None),
            (0.42, gather, None), (0.50, settle, None), (0.60, G(), None)]
    if side < 0:
        keys = [(t, p.mirrored(), sh) for t, p, sh in keys]
    return Clip("dash_right" if side > 0 else "dash_left", 0.60, keys, delays=SOFT_DELAYS)


def dash_right():
    return _dive(+1)


def dash_left():
    return _dive(-1)


def _flip(direction):
    """direction = -1 front flip (forward dash), +1 back flip (back dash). Root pitch: + leans back."""
    d = direction
    TUCK = dict(Thigh_R=J(pitch=104, yaw=6, roll=-6), Leg_R=J(flex=126), Thigh_L=J(pitch=104, yaw=-6, roll=6), Leg_L=J(flex=126),
                Torso=J(pitch=-14), Chest=J(pitch=-12), Head=J(pitch=-16))
    if d < 0:   # front flip: arms hug the knees
        arms = dict(Arm_R=J(pitch=70, yaw=-8, roll=-20), Hand_R=J(flex=100), Arm_L=J(pitch=70, yaw=8, roll=20), Hand_L=J(flex=100))
    else:       # back flip: arms thrown overhead, the hands pass close to the ground like a handspring
        arms = dict(Arm_R=J(pitch=168, yaw=-6, roll=-14), Hand_R=J(flex=16), Arm_L=J(pitch=168, yaw=6, roll=14), Hand_L=J(flex=16))
    crouch_arms = dict(Arm_R=J(pitch=-36, roll=-16), Hand_R=J(flex=40), Arm_L=J(pitch=-36, roll=16), Hand_L=J(flex=40)) if d < 0 else \
        dict(Arm_R=J(pitch=-20, roll=-14), Hand_R=J(flex=30), Arm_L=J(pitch=-20, roll=14), Hand_L=J(flex=30))
    CROUCH = dict(Thigh_R=J(pitch=56, yaw=8, roll=-8), Leg_R=J(flex=104), Thigh_L=J(pitch=56, yaw=-8, roll=8), Leg_L=J(flex=104),
                  Torso=J(pitch=-12), Chest=J(pitch=-8), Head=J(pitch=16))
    land_arms = dict(Arm_R=J(pitch=34, yaw=-6, roll=-34), Hand_R=J(flex=40), Arm_L=J(pitch=34, yaw=6, roll=34), Hand_L=J(flex=40))
    keys = [
        (0.00, RELAXED(), None),
        (0.04, AIRPOSE(8 * -d * -1 if d > 0 else -14, -0.16, **CROUCH, **crouch_arms), "snap"),
        (0.10, AIRPOSE(80 * d, 0.36, **TUCK, **arms), "snap"),
        (0.17, AIRPOSE(170 * d, 0.66, **TUCK, **arms), None),
        (0.24, AIRPOSE(260 * d, 0.56, **TUCK, **arms), None),
        (0.31, AIRPOSE(330 * d, 0.20, Thigh_R=J(pitch=56, roll=-6), Leg_R=J(flex=80), Thigh_L=J(pitch=56, roll=6), Leg_L=J(flex=80),
                       Torso=J(pitch=-8), Chest=J(pitch=-6), Head=J(pitch=0), **land_arms), None),
        (0.38, AIRPOSE(360 * d - 16, -0.27, **CROUCH, **land_arms), "snap"),
        (0.50, RELAXED().merged(Pose(Root=J(pitch=360 * d, pos=(0, 0, -0.025)))), None),
    ]
    return Clip("dash_forward" if d < 0 else "dash_back", 0.50, keys, delays=SOFT_DELAYS, grounded=False)


def dash_forward():
    """Forward dash (v0.4.2): explosive start, then a long low sprint leaning forward with the arms swept back
    (the movement lasts dashForwardDurationTicks = 0.8 s, 8 blocks, steered by the camera), then a skid brake."""
    LEAN = dict(Root=J(pitch=-36), Torso=J(pitch=-10), Chest=J(pitch=-6), Head=J(pitch=42),
                Shoulder_R=J(pitch=-6), Shoulder_L=J(pitch=-6),
                Arm_R=J(pitch=-72, yaw=4, roll=-14), Hand_R=J(flex=10), Arm_L=J(pitch=-72, yaw=-4, roll=14), Hand_L=J(flex=10))

    def STRIDE(right_front, z=-0.10):
        f, b = ("R", "L") if right_front else ("L", "R")
        p = Pose(**LEAN).merged(Pose(**{
            "Thigh_" + f: J(pitch=66, roll=-4 if f == "R" else 4), "Leg_" + f: J(flex=100),
            "Thigh_" + b: J(pitch=-6, roll=-4 if b == "R" else 4), "Leg_" + b: J(flex=70)}))
        p["Root"] = dict(p["Root"], px=0.0, py=0.0, pz=z, roll=(3 if right_front else -3))
        return p
    launch = G(Root=J(pitch=-22, pos=(0, -0.02, -0.18)), Torso=J(pitch=-10), Chest=J(pitch=-6), Head=J(pitch=28),
               Thigh_R=J(pitch=58, roll=-6), Leg_R=J(flex=104), Thigh_L=J(pitch=10, roll=6), Leg_L=J(flex=40),
               Arm_R=J(pitch=-50, roll=-18), Hand_R=J(flex=20), Arm_L=J(pitch=-50, roll=18), Hand_L=J(flex=20))
    brake = G(Root=J(pitch=8, yaw=34, roll=-6, pos=(0, 0.06, -0.22)), Torso=J(pitch=-4, yaw=6), Chest=J(pitch=-2, yaw=6),
              Head=J(pitch=4, yaw=-40),
              Thigh_L=J(pitch=46, yaw=-20, roll=10), Leg_L=J(flex=12), Thigh_R=J(pitch=30, yaw=10, roll=-8), Leg_R=J(flex=96),
              Arm_R=J(pitch=40, yaw=-10, roll=-40), Hand_R=J(flex=40), Arm_L=J(pitch=50, yaw=10, roll=46), Hand_L=J(flex=40))
    keys = [(0.00, G(), None), (0.05, launch, "snap"), (0.12, STRIDE(False, -0.06), "snap")]
    t, right = 0.12, True
    while t + 0.12 <= 0.78:
        t += 0.12
        keys.append((t, STRIDE(right, -0.06 if right else -0.10), None))
        right = not right
    keys += [(0.86, brake, "snap"), (0.95, brake.merged(Pose(Root=J(pitch=4, yaw=20, roll=-3, pos=(0, 0.04, -0.12)))), None),
             (1.10, G(), None)]
    return Clip("dash_forward", 1.10, keys, delays=SOFT_DELAYS)


def dash_back():
    return _flip(+1)


DASHES = [dash_forward, dash_back, dash_right, dash_left]


# =========================================================================== TEST combo (4th reference video, v0.5.0-test)
def m1_1_v5():
    """Right hook with a strong side lean: the body tilts to its right while the right arm cocks wide, then the
    weight swings across and the right arm hooks in, extended."""
    load = G(Root=J(yaw=-22, roll=16, pos=(-0.03, 0.0, -0.08)), Torso=J(pitch=-6, yaw=-6, roll=6), Chest=J(pitch=-4, yaw=-8, roll=4),
             Head=J(pitch=10, yaw=30, roll=-20),
             Shoulder_R=J(pitch=0, yaw=-10), Arm_R=J(pitch=34, yaw=-20, roll=-56), Hand_R=J(flex=88),
             Arm_L=J(pitch=50, yaw=16, roll=20), Hand_L=J(flex=110),
             Thigh_R=J(pitch=14, yaw=8, roll=-8), Leg_R=J(flex=40), Thigh_L=J(pitch=10, yaw=-6, roll=10), Leg_L=J(flex=24))
    imp = R_HOOK_IMPACT(0.8).merged(Pose(Root=J(yaw=34, pitch=-9, roll=-8, pos=(0.0, 0.14, -0.09)),
                                          Shoulder_R=J(pitch=10, yaw=18),
                                          Arm_R=J(pitch=90, yaw=-16, roll=-22), Hand_R=J(flex=12), Tool_R=J(pitch=2),
                                          Arm_L=J(pitch=-14, yaw=4, roll=16), Hand_L=J(flex=46)))
    follow = imp.merged(Pose(Root=J(yaw=30, pitch=-8, roll=-6, pos=(0.0, 0.14, -0.09)),
                             Arm_R=J(pitch=88, yaw=-8, roll=-20), Hand_R=J(flex=22)))
    keys = [(0.00, G(), None), (0.07, load, "slow"), (0.17, imp, "slow"), (0.27, follow, None),
            (0.40, G(Root=J(yaw=8, pos=(0, 0.08, -0.05)), Arm_R=J(pitch=30, yaw=-10, roll=-16), Hand_R=J(flex=56)), None),
            (0.55, G(), None)]
    return Clip("m1_1", 0.55, keys, delays=DELAYS)


def m1_2_v5():
    """Arms open wide, then a left hook with the torso twisting through, arm extended."""
    spread = G(Root=J(yaw=16, roll=-4, pos=(0.02, 0.02, -0.07)), Torso=J(pitch=-5, yaw=6), Chest=J(pitch=-4, yaw=8),
               Head=J(pitch=8, yaw=-24),
               Arm_L=J(pitch=40, yaw=30, roll=70), Hand_L=J(flex=80), Arm_R=J(pitch=34, yaw=-24, roll=-66), Hand_R=J(flex=60),
               Thigh_L=J(pitch=12, yaw=-6, roll=8), Leg_L=J(flex=30), Thigh_R=J(pitch=8, yaw=6, roll=-6), Leg_R=J(flex=22))
    imp = L_HOOK_IMPACT(0.65).merged(Pose(Root=J(yaw=-32, pitch=-8, roll=-8, pos=(0.03, 0.12, -0.08)),
                                           Shoulder_L=J(pitch=10, yaw=-18),
                                           Arm_L=J(pitch=90, yaw=12, roll=22), Hand_L=J(flex=12), Tool_L=J(pitch=2),
                                           Arm_R=J(pitch=-12, yaw=-4, roll=-20), Hand_R=J(flex=44)))
    follow = imp.merged(Pose(Root=J(yaw=-28, pitch=-7, roll=-7, pos=(0.03, 0.12, -0.08)),
                             Arm_L=J(pitch=88, yaw=4, roll=20), Hand_L=J(flex=22)))
    keys = [(0.00, G(), None), (0.07, spread, "snap"), (0.17, imp, "slow"), (0.26, follow, None),
            (0.38, G(Root=J(yaw=-8, pos=(0.01, 0.06, -0.05)), Arm_L=J(pitch=30, yaw=10, roll=16), Hand_L=J(flex=56)), None),
            (0.50, G(), None)]
    return Clip("m1_2", 0.50, keys, delays=DELAYS)


def m1_3_v5():
    """Arms crossed on the chest (coil), then they fling open as the hips turn and the left leg whips round in a
    roundhouse kick, the body leaning back to the right for balance."""
    coil = G(Root=J(yaw=16, pitch=-6, pos=(0.0, -0.02, -0.12)), Torso=J(pitch=-10, yaw=4), Chest=J(pitch=-8, yaw=4),
             Head=J(pitch=16, yaw=-18),
             Arm_R=J(pitch=74, yaw=10, roll=70), Hand_R=J(flex=104), Arm_L=J(pitch=84, yaw=-10, roll=-70), Hand_L=J(flex=104),
             Thigh_R=J(pitch=20, yaw=8, roll=-8), Leg_R=J(flex=46), Thigh_L=J(pitch=18, yaw=-8, roll=8), Leg_L=J(flex=44))
    open_ = G(Root=J(yaw=-18, roll=8, pos=(0.03, 0.0, -0.08)), Torso=J(pitch=-2, yaw=-6, roll=3), Chest=J(pitch=0, yaw=-8),
              Head=J(pitch=8, yaw=24),
              Arm_R=J(pitch=36, yaw=-10, roll=-82), Hand_R=J(flex=24), Arm_L=J(pitch=30, yaw=10, roll=76), Hand_L=J(flex=24),
              Thigh_L=J(pitch=62, yaw=10, roll=16), Leg_L=J(flex=96), Thigh_R=J(pitch=6, yaw=10, roll=-4), Leg_R=J(flex=26))
    kick = G(Root=J(yaw=-46, pitch=10, roll=16, pos=(0.05, 0.02, -0.06)), Torso=J(pitch=4, yaw=-4, roll=4), Chest=J(pitch=2, yaw=-6, roll=2),
             Head=J(pitch=0, yaw=44, roll=-14),
             Arm_R=J(pitch=40, yaw=-14, roll=-94), Hand_R=J(flex=18), Arm_L=J(pitch=12, yaw=8, roll=60), Hand_L=J(flex=30),
             Thigh_L=J(pitch=82, yaw=40, roll=26), Leg_L=J(flex=6), Thigh_R=J(pitch=-4, yaw=20, roll=-6), Leg_R=J(flex=20))
    hold = kick.merged(Pose(Root=J(yaw=-42, pitch=9, roll=14, pos=(0.05, 0.02, -0.06)), Thigh_L=J(pitch=76, yaw=36, roll=24), Leg_L=J(flex=24)))
    down = G(Root=J(yaw=-16, roll=4, pos=(0.02, 0.06, -0.10)), Torso=J(pitch=-4), Chest=J(pitch=-2), Head=J(pitch=8, yaw=14),
             Arm_R=J(pitch=20, roll=-40), Hand_R=J(flex=30), Arm_L=J(pitch=16, roll=30), Hand_L=J(flex=30),
             Thigh_L=J(pitch=30, yaw=6, roll=8), Leg_L=J(flex=60), Thigh_R=J(pitch=10, yaw=8, roll=-6), Leg_R=J(flex=36))
    keys = [(0.00, G(), None), (0.09, coil, "snap"), (0.16, open_, "snap"), (0.225, kick, "slow"), (0.32, hold, None),
            (0.42, down, None), (0.55, G(), None)]
    return Clip("m1_3", 0.55, keys, delays=KICK_DELAYS)


# v0.5.0-test: the first three M1 come from the 4th reference video (the v0.4.4 ones stay above, unused)
M1 = [m1_1_v5, m1_2_v5, m1_3_v5, m1_4, m1_4_air_kick]


# =========================================================================== ABILITY 1 - Explosive Punch (v0.6)
def ability_explosive_punch():
    """Mega right punch. 0-0.15 preparation (right arm back, elbow bent, right shoulder back, torso and hips turn
    right, stable legs); 0.15-0.40 charge (arm further back, more rotation, body leaning a little toward the
    punch, weight on the back leg; it trembles with the effort); 0.40-0.50 the punch (the whole body uncoils the
    other way, the right shoulder drives forward, weight forward, arm fully extended: impact at tick 10 = 0.5 s);
    the arm stays out, then recovery to 1.35 s."""
    prep = CHARGE(0.7).merged(Pose(Arm_R=J(pitch=-10, yaw=-6, roll=-20), Hand_R=J(flex=110),
                                   Arm_L=J(pitch=40, yaw=-14, roll=8), Hand_L=J(flex=40)))
    charge = CHARGE(1.35).merged(Pose(
        Root=J(yaw=-36, pitch=-8, roll=-4, pos=(0.03, -0.06, -0.14)),
        Torso=J(pitch=-7, yaw=-12), Chest=J(pitch=-6, yaw=-14, roll=-3), Head=_look(-36, -12, -14, -21),
        Shoulder_R=J(pitch=-8, yaw=-18), Arm_R=J(pitch=-40, yaw=-8, roll=-26), Hand_R=J(flex=124),
        Arm_L=J(pitch=78, yaw=-28, roll=4), Hand_L=J(flex=18),
        Thigh_R=J(pitch=4, yaw=16, roll=-8), Leg_R=J(flex=58), Thigh_L=J(pitch=30, yaw=-6, roll=6), Leg_L=J(flex=40)))
    tremble = charge.merged(Pose(Root=J(yaw=-38, pitch=-8, roll=-5, pos=(0.035, -0.065, -0.145)),
                                 Arm_R=J(pitch=-43, yaw=-9, roll=-27)))
    punch = LUNGE(1.12).merged(Pose(Shoulder_R=J(pitch=12, yaw=24), Arm_R=J(pitch=93, yaw=-80, roll=-4), Hand_R=J(flex=0),
                                    Tool_R=J(pitch=0)))
    hold = LUNGE(1.08).merged(Pose(Shoulder_R=J(pitch=11, yaw=22), Arm_R=J(pitch=92, yaw=-77, roll=-4), Hand_R=J(flex=4)))
    keys = [
        (0.00, G(), None),
        (0.15, prep, "slow"),
        (0.30, charge, None),
        (0.38, tremble, None),
        (0.47, punch, "snap"),                        # impact, tick 10
        (0.75, hold, None),                           # the arm stays out for a moment
        (1.00, G(Root=J(yaw=16, pitch=-6, pos=(0.0, 0.14, -0.08)), Torso=J(pitch=-5, yaw=4), Chest=J(pitch=-4, yaw=8),
                 Arm_R=J(pitch=44, yaw=-24, roll=-12), Hand_R=J(flex=40), Arm_L=J(pitch=-8, roll=10), Hand_L=J(flex=24),
                 Thigh_L=J(pitch=26, yaw=-14, roll=6), Leg_L=J(flex=36), Thigh_R=J(pitch=-8, yaw=-10), Leg_R=J(flex=18)), None),
        (1.35, G(), None),
    ]
    return Clip("ability_explosive_punch", 1.35, keys, delays=DELAYS)


def blast_flying():
    """The target of the Explosive Punch: the chest is punched back (hit reaction), then it flies backwards with
    the body arched back, arms and legs trailing toward the attacker; the pose is held through the flight (the
    fall, the time on the ground and the getting up are Epic Fight's knockdown, played on landing)."""
    jolt = Pose(Root=J(pitch=28, pos=(0, -0.10, 0.0)), Torso=J(pitch=12), Chest=J(pitch=14), Head=J(pitch=30),
                Arm_R=J(pitch=70, yaw=-10, roll=-24), Hand_R=J(flex=40), Arm_L=J(pitch=74, yaw=10, roll=24), Hand_L=J(flex=40),
                Thigh_R=J(pitch=30, roll=-6), Leg_R=J(flex=40), Thigh_L=J(pitch=24, roll=6), Leg_L=J(flex=34))

    def FLY(k):
        return Pose(Root=J(pitch=48 + 4 * k, roll=3 * k, pos=(0, -0.12, 0.10)), Torso=J(pitch=10), Chest=J(pitch=10),
                    Head=J(pitch=-14 + 4 * k),
                    Arm_R=J(pitch=96 + 6 * k, yaw=-14, roll=-40), Hand_R=J(flex=24), Arm_L=J(pitch=102 - 6 * k, yaw=14, roll=42), Hand_L=J(flex=28),
                    Thigh_R=J(pitch=46 + 6 * k, roll=-8), Leg_R=J(flex=58), Thigh_L=J(pitch=30 - 4 * k, roll=8), Leg_L=J(flex=34))
    keys = [(0.00, Pose(), None), (0.05, jolt, "snap"), (0.16, FLY(0), None), (0.45, FLY(1), None), (0.75, FLY(0), None),
            (1.00, FLY(1), None)]
    return Clip("blast_flying", 1.00, keys, delays=SOFT_DELAYS, grounded=False)


ABILITIES = [ability_explosive_punch, blast_flying]
IMPACTS["ability_explosive_punch"] = [(0.50, "Tool_R")]


# =========================================================================== v0.7: dash punch + stun reactions
def dash_punch():
    """Forward dash into a target: out of the sprint lean the right fist is drawn back for an instant, then a
    lunging right straight with the whole body behind it (impact tick 3 = 0.15 s, a small explosion), the arm
    stays out, then the body straightens up."""
    lean = G(Root=J(pitch=-26, pos=(0, -0.02, -0.12)), Torso=J(pitch=-8), Chest=J(pitch=-6), Head=J(pitch=30),
             Arm_R=J(pitch=-50, roll=-16), Hand_R=J(flex=60), Arm_L=J(pitch=-40, roll=16), Hand_L=J(flex=40),
             Thigh_R=J(pitch=40, roll=-4), Leg_R=J(flex=70), Thigh_L=J(pitch=0, roll=4), Leg_L=J(flex=40))
    load = CHARGE(0.8).merged(Pose(Root=J(yaw=-22, pitch=-16, roll=-3, pos=(0.02, 0.0, -0.13)), Head=_look(-22, -6, -8, -24),
                                   Arm_R=J(pitch=-30, yaw=-6, roll=-24), Hand_R=J(flex=118)))
    punch = LUNGE(1.05).merged(Pose(Shoulder_R=J(pitch=12, yaw=24), Arm_R=J(pitch=93, yaw=-80, roll=-4), Hand_R=J(flex=0)))
    hold = LUNGE(1.0).merged(Pose(Shoulder_R=J(pitch=11, yaw=22), Arm_R=J(pitch=91, yaw=-76, roll=-4), Hand_R=J(flex=6)))
    keys = [(0.00, lean, None), (0.07, load, "snap"), (0.13, punch, "snap"), (0.32, hold, None),
            (0.52, G(Root=J(yaw=12, pitch=-5, pos=(0.0, 0.10, -0.07)), Arm_R=J(pitch=40, yaw=-20, roll=-12), Hand_R=J(flex=40)), None),
            (0.75, G(), None)]
    return Clip("dash_punch", 0.75, keys, delays=DELAYS)


ABILITIES.append(dash_punch)
IMPACTS["dash_punch"] = [(0.15, "Tool_R")]


def _stun_head(name):
    """Stunned by a hook on the LEFT side of the face (authored for the attacker's right hook, mirrored for the
    left one): the head whips round to the right and up, the torso follows, the body staggers back onto the right
    foot with loose arms; it wobbles, dazed, then finds its balance (0.8 s, the M1 hitstun)."""
    snap = G(Root=J(yaw=-16, pitch=8, roll=10, pos=(0.0, -0.06, -0.07)), Torso=J(pitch=6, yaw=-8, roll=5), Chest=J(pitch=8, yaw=-12, roll=5),
             Head=J(pitch=-14, yaw=-42, roll=22),
             Arm_R=J(pitch=18, yaw=-6, roll=-44), Hand_R=J(flex=40), Arm_L=J(pitch=46, yaw=26, roll=34), Hand_L=J(flex=60),
             Thigh_R=J(pitch=-16, yaw=10, roll=-10), Leg_R=J(flex=34), Thigh_L=J(pitch=22, yaw=-6, roll=8), Leg_L=J(flex=40))
    reel = snap.merged(Pose(Root=J(yaw=-10, pitch=5, roll=6, pos=(0.0, -0.08, -0.08)), Head=J(pitch=-4, yaw=-28, roll=14),
                            Chest=J(pitch=6, yaw=-8, roll=3), Arm_R=J(pitch=10, roll=-30), Arm_L=J(pitch=30, yaw=14, roll=22)))
    wobble = G(Root=J(yaw=-4, pitch=2, roll=-4, pos=(0.0, -0.07, -0.07)), Torso=J(pitch=2, roll=-2), Chest=J(pitch=3, roll=-3),
               Head=J(pitch=10, yaw=-10, roll=-12),
               Arm_R=J(pitch=8, roll=-14), Hand_R=J(flex=30), Arm_L=J(pitch=10, roll=16), Hand_L=J(flex=30),
               Thigh_R=J(pitch=2, yaw=8, roll=-8), Leg_R=J(flex=28), Thigh_L=J(pitch=12, yaw=-6, roll=8), Leg_L=J(flex=30))
    keys = [(0.00, G(), None), (0.06, snap, "snap"), (0.20, reel, None), (0.42, wobble, None),
            (0.60, wobble.merged(Pose(Root=J(yaw=-2, roll=2, pos=(0.0, -0.05, -0.05)), Head=J(pitch=8, yaw=-4, roll=6))), None),
            (0.80, G(), None)]
    return Clip(name, 0.80, keys, delays=SOFT_DELAYS)


def stun_head_r():
    return _stun_head("stun_head_r")


def stun_head_l():
    c = _stun_head("stun_head_l")
    c.keys = [(t, p.mirrored(), e) for t, p, e in c.keys]
    return c


def stun_body():
    """Kicked in the right ribs (roundhouse): the body crumples sideways over the right side, the right arm clutches
    the ribs, the hips are shoved to the left and the right knee buckles; it straightens up slowly."""
    crumple = G(Root=J(yaw=-8, pitch=-6, roll=-10, pos=(0.06, -0.12, -0.10)), Torso=J(pitch=-10, yaw=-4, roll=14), Chest=J(pitch=-10, yaw=-6, roll=14),
                Head=J(pitch=22, yaw=-14, roll=12),
                Arm_R=J(pitch=34, yaw=34, roll=34), Hand_R=J(flex=116), Arm_L=J(pitch=24, yaw=-8, roll=54), Hand_L=J(flex=40),
                Thigh_R=J(pitch=34, yaw=10, roll=-4), Leg_R=J(flex=64), Thigh_L=J(pitch=6, yaw=-14, roll=14), Leg_L=J(flex=22))
    hold = crumple.merged(Pose(Root=J(yaw=-6, pitch=-8, roll=-8, pos=(0.05, -0.14, -0.12)), Torso=J(pitch=-12, roll=12), Chest=J(pitch=-12, roll=12),
                               Head=J(pitch=26, yaw=-10, roll=8)))
    rise = G(Root=J(yaw=-3, pitch=-4, roll=-3, pos=(0.02, -0.06, -0.07)), Torso=J(pitch=-6, roll=5), Chest=J(pitch=-5, roll=5),
             Head=J(pitch=14, yaw=-6), Arm_R=J(pitch=24, yaw=20, roll=16), Hand_R=J(flex=90), Thigh_R=J(pitch=16, roll=-6), Leg_R=J(flex=30))
    keys = [(0.00, G(), None), (0.07, crumple, "snap"), (0.30, hold, None), (0.58, rise, None), (0.85, G(), None)]
    return Clip("stun_body", 0.85, keys, delays=SOFT_DELAYS)


def stun_gut():
    """Punched in the stomach: the body folds forward round the fist, both arms pulled in to the belly, knees bent;
    it stays bent over for a moment, then straightens."""
    fold = G(Root=J(pitch=-22, pos=(0.0, -0.10, -0.14)), Torso=J(pitch=-16), Chest=J(pitch=-14), Head=J(pitch=28),
             Shoulder_R=J(pitch=6), Shoulder_L=J(pitch=6),
             Arm_R=J(pitch=40, yaw=26, roll=26), Hand_R=J(flex=112), Arm_L=J(pitch=40, yaw=-26, roll=-26), Hand_L=J(flex=112),
             Thigh_R=J(pitch=30, yaw=6, roll=-6), Leg_R=J(flex=52), Thigh_L=J(pitch=26, yaw=-6, roll=6), Leg_L=J(flex=48))
    hold = fold.merged(Pose(Root=J(pitch=-26, pos=(0.0, -0.12, -0.16)), Torso=J(pitch=-18), Head=J(pitch=30)))
    keys = [(0.00, G(), None), (0.06, fold, "snap"), (0.32, hold, None),
            (0.58, G(Root=J(pitch=-8, pos=(0, -0.05, -0.08)), Torso=J(pitch=-8), Arm_R=J(pitch=24, yaw=14, roll=10), Hand_R=J(flex=70),
                     Arm_L=J(pitch=24, yaw=-14, roll=-10), Hand_L=J(flex=70)), None),
            (0.80, G(), None)]
    return Clip("stun_gut", 0.80, keys, delays=SOFT_DELAYS)


def stun_dazed():
    """Long stun of the dash punch (1.5 s): the head snaps back from the punch, the body staggers back two steps,
    then it sways dizzily on soft knees, arms dangling, the head lolling in circles; at the end it shakes it off."""
    snap = G(Root=J(pitch=14, pos=(0.0, -0.06, -0.06)), Torso=J(pitch=8), Chest=J(pitch=10), Head=J(pitch=-26, roll=6),
             Arm_R=J(pitch=30, yaw=-14, roll=-40), Hand_R=J(flex=40), Arm_L=J(pitch=34, yaw=14, roll=40), Hand_L=J(flex=40),
             Thigh_R=J(pitch=-18, roll=-6), Leg_R=J(flex=30), Thigh_L=J(pitch=24, roll=6), Leg_L=J(flex=42))
    step = snap.merged(Pose(Root=J(pitch=8, roll=-4, pos=(0.0, -0.08, -0.08)), Head=J(pitch=-12, roll=-4),
                            Thigh_R=J(pitch=20, roll=-6), Leg_R=J(flex=44), Thigh_L=J(pitch=-14, roll=6), Leg_L=J(flex=26)))

    def SWAY(side, k=1.0):
        return G(Root=J(yaw=4 * side, pitch=2, roll=7 * side * k, pos=(0.0, -0.10, -0.10)),
                 Torso=J(pitch=4, roll=-3 * side), Chest=J(pitch=6, roll=-4 * side),
                 Head=J(pitch=16, yaw=10 * side, roll=-16 * side * k),
                 Arm_R=J(pitch=6 - 4 * side, roll=-10 + 6 * side), Hand_R=J(flex=24),
                 Arm_L=J(pitch=6 + 4 * side, roll=10 + 6 * side), Hand_L=J(flex=24),
                 Thigh_R=J(pitch=10, yaw=10, roll=-8 + 4 * side), Leg_R=J(flex=36),
                 Thigh_L=J(pitch=10, yaw=-10, roll=8 + 4 * side), Leg_L=J(flex=36))
    shake = G(Root=J(pitch=-2, pos=(0.0, -0.04, -0.05)), Head=J(pitch=6, yaw=20), Arm_R=J(pitch=10, roll=-12), Arm_L=J(pitch=10, roll=12))
    keys = [(0.00, G(), None), (0.06, snap, "snap"), (0.22, step, None), (0.42, SWAY(1)), (0.66, SWAY(-1)), (0.90, SWAY(1, 0.8)),
            (1.12, SWAY(-1, 0.7)), (1.28, shake, None), (1.36, shake.merged(Pose(Head=J(pitch=6, yaw=-20))), None), (1.55, G(), None)]
    keys = [k if len(k) == 3 else (k[0], k[1], None) for k in keys]
    return Clip("stun_dazed", 1.55, keys, delays=SOFT_DELAYS)


STUNS = [stun_head_r, stun_head_l, stun_body, stun_gut, stun_dazed]


def fx_points(rig):
    """Striking point (right, forward, up) in rig units at each impact, for the Java FX table."""
    import numpy as np
    from author import local_matrices
    tips = {"Tool_R": ("Tool_R", (0, 0, -0.08)), "Tool_L": ("Tool_L", (0, 0, -0.08)),
            "Leg_L": ("Leg_L", (0, 0, -0.37)), "Leg_R": ("Leg_R", (0, 0, -0.37))}
    out = {}
    for fn in M1 + ABILITIES:
        clip = fn()
        if clip.name not in IMPACTS:
            continue
        clip.bind_ground(rig)
        pts = []
        for t, tip in IMPACTS[clip.name]:
            joint, off = tips[tip]
            g = rig.fk(local_matrices(rig, clip.pose_at(t)))
            rest = rig.bind[joint][:3, 3] + np.array(off)
            p = (g[joint] @ rig.bind_inv[joint] @ np.r_[rest, 1.0])[:3]
            pts.append((t, tuple(round(float(v), 2) for v in p)))
        out[clip.name] = pts
    return out


if __name__ == "__main__":
    import rig as R
    import sys
    for k, v in fx_points(R.Rig(sys.argv[1])).items():
        print(k, v)
