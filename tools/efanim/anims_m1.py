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


# =========================================================================== right punch pieces
SOFT_DELAYS = {"Root": 0.0, "Torso": 0.01, "Chest": 0.02, "Head": 0.03, "Arm_R": 0.025, "Arm_L": 0.025, "Hand_R": 0.03, "Hand_L": 0.03}

# =========================================================================== M1 1 - quick left hook (v0.4.4)
# =========================================================================== hooks
# =========================================================================== M1 2 - right counter hook (v0.4.4)
# =========================================================================== M1 3 - right hook + left knee
# =========================================================================== M1 4 - charged lunging straight
# =========================================================================== jump + 4th - front flip heel drop
def AIRPOSE(pitch, pz=0.0, **over):
    base = Pose(Root=J(pitch=pitch, pos=(0, 0, pz)), Torso=J(pitch=-4), Chest=J(pitch=-4), Head=J(pitch=6))
    return base.merged(Pose(**over))


# =========================================================================== block: forearms crossed in an X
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
# =========================================================================== ABILITY 1 - Explosive Punch (v0.6)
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


# =========================================================================== v0.7: dash punch + stun reactions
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


if __name__ == "__main__":
    import rig as R
    import sys
    for k, v in fx_points(R.Rig(sys.argv[1])).items():
        print(k, v)
