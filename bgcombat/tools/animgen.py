#!/usr/bin/env python3
"""
BGCombat animation generator.

Writes every player animation as a GeckoLib/Bedrock ".json" (format_version 1.8.0) into
src/main/resources/assets/bgcombat/player_animation/, ready for PlayerAnimator and openable in Blockbench.

Why generated: the poses are defined here as KEY POSES (anticipation -> impact -> follow-through -> recovery)
with an easing per segment, then SAMPLED ON EVERY TICK (0.05 s) as linear keyframes. This guarantees smooth
motion even though PlayerAnimator's GeckoLib loader does not support Molang and only partially supports
GeckoLib easing names. The impact pose of each attack sits exactly on the attack's first active tick
(AttackDefinition / config defaults: startup 3,3,4,5 ticks).

Workflow with Blockbench:
  1. Open the PlayerAnimator player model in Blockbench (bones: head, torso, right_arm, left_arm,
     right_leg, left_leg, plus "body" = whole player). IMPORTANT: Blockbench player templates often call the
     chest bone "body": PlayerAnimator calls it "torso" and uses "body" for the whole player.
  2. File > Import animation > choose one of the generated files, tweak, then
     Animation > Export (GeckoLib / Bedrock format) back into player_animation/.
  3. Run tools/validate_animations.py before building.

Conventions (Blockbench / Bedrock, degrees, pixels). If a motion appears mirrored in game, flip the matching
constant below and regenerate - every animation follows.
"""
import json
import math
import os

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "bgcombat", "player_animation")
TPS = 20

# ---------------------------------------------------------------- sign conventions
ARM_FWD = -1.0      # rotation X sign that raises an arm/leg FORWARD (zombie arms = [-90, 0, 0])
LEAN_FWD = 1.0      # torso rotation X sign that leans the chest FORWARD
TWIST_R = 1.0       # torso rotation Y sign that brings the RIGHT shoulder forward
R_OUT = -1.0        # right arm/leg rotation Z sign that moves it OUTWARD (away from the body)
L_OUT = 1.0         # left arm/leg rotation Z sign that moves it OUTWARD
R_IN_Y = 1.0        # right arm rotation Y sign that turns it INWARD (across the chest)
L_IN_Y = -1.0       # left arm rotation Y sign that turns it INWARD
FWD_POS = 1.0       # position Z sign for FORWARD
HEAD_TILT_R = 1.0   # head rotation Z sign that tilts the head to its right

BONES = ["body", "torso", "head", "right_arm", "left_arm", "right_leg", "left_leg"]


# ---------------------------------------------------------------- easing
def ease(kind, t):
    t = max(0.0, min(1.0, t))
    if kind == "linear":
        return t
    if kind == "in":        # slow start (wind-up)
        return t * t * t
    if kind == "out":       # fast start, soft end (impacts)
        return 1 - (1 - t) ** 3
    if kind == "inout":     # recoveries / returns
        return 4 * t * t * t if t < 0.5 else 1 - (-2 * t + 2) ** 3 / 2
    if kind == "sine":
        return -(math.cos(math.pi * t) - 1) / 2
    if kind == "back":      # slight overshoot (snappy reactions)
        c1, c3 = 1.70158, 2.70158
        return 1 + c3 * (t - 1) ** 3 + c1 * (t - 1) ** 2
    raise ValueError(kind)


# ---------------------------------------------------------------- pose helpers
def P(**bones):
    """Pose: bone -> {"r": (x,y,z), "p": (x,y,z)}; missing channels = 0."""
    pose = {}
    for name, ch in bones.items():
        pose[name] = {"r": tuple(ch.get("r", (0, 0, 0))), "p": tuple(ch.get("p", (0, 0, 0)))}
    return pose


def arm_r(fwd=0.0, inward=0.0, out=0.0, push=0.0, up=0.0):
    return {"r": (ARM_FWD * fwd, R_IN_Y * inward, R_OUT * out), "p": (0, up, FWD_POS * push)}


def arm_l(fwd=0.0, inward=0.0, out=0.0, push=0.0, up=0.0):
    return {"r": (ARM_FWD * fwd, L_IN_Y * inward, L_OUT * out), "p": (0, up, FWD_POS * push)}


def leg_r(fwd=0.0, out=0.0, push=0.0, up=0.0):
    return {"r": (ARM_FWD * fwd, 0, R_OUT * out), "p": (0, up, FWD_POS * push)}


def leg_l(fwd=0.0, out=0.0, push=0.0, up=0.0):
    return {"r": (ARM_FWD * fwd, 0, L_OUT * out), "p": (0, up, FWD_POS * push)}


def torso(lean=0.0, twist=0.0, roll=0.0):
    return {"r": (LEAN_FWD * lean, TWIST_R * twist, roll)}


def head(pitch=0.0, yaw=0.0, tilt=0.0):
    # pitch > 0 = look down
    return {"r": (LEAN_FWD * pitch, yaw, HEAD_TILT_R * tilt)}


def body(drop=0.0, lean=0.0, roll=0.0, push=0.0):
    # whole player: drop > 0 lowers the player (pixels)
    return {"r": (LEAN_FWD * lean, 0, roll), "p": (0, -drop, FWD_POS * push)}


# The combat guard: fists up in front of the face, chest slightly forward.
GUARD = dict(
    torso=torso(lean=6, twist=-6),
    right_arm=arm_r(fwd=58, inward=14, out=6),
    left_arm=arm_l(fwd=66, inward=20, out=4),
)


def guard(**over):
    d = dict(GUARD)
    d.update(over)
    return P(**d)


# ---------------------------------------------------------------- sampler
def sample(keys, length_ticks, bones_used):
    """keys: list of (tick, pose, easing_into_this_key). Returns {bone: {rotation:{t:[..]}, position:{..}}}."""
    keys = sorted(keys, key=lambda k: k[0])
    out = {}
    for bone in bones_used:
        rot, pos = {}, {}
        for tick in range(0, length_ticks + 1):
            # find segment
            prev = keys[0]
            nxt = keys[-1]
            for i in range(len(keys) - 1):
                if keys[i][0] <= tick <= keys[i + 1][0]:
                    prev, nxt = keys[i], keys[i + 1]
                    break
            if tick >= keys[-1][0]:
                prev = nxt = keys[-1]
            span = nxt[0] - prev[0]
            f = 0.0 if span <= 0 else ease(nxt[2], (tick - prev[0]) / span)
            a = prev[1].get(bone, {"r": (0, 0, 0), "p": (0, 0, 0)})
            b = nxt[1].get(bone, {"r": (0, 0, 0), "p": (0, 0, 0)})
            r = [round(a["r"][j] + (b["r"][j] - a["r"][j]) * f, 3) for j in range(3)]
            p = [round(a["p"][j] + (b["p"][j] - a["p"][j]) * f, 3) for j in range(3)]
            t = f"{tick / TPS:.2f}"
            rot[t] = r
            pos[t] = p
        entry = {"rotation": rot}
        if any(any(abs(v) > 1e-6 for v in vec) for vec in pos.values()):
            entry["position"] = pos
        out[bone] = entry
    return out


def write(name, length_ticks, keys, loop=False, bones=None):
    if bones is None:
        used = set()
        for _, pose, _ in keys:
            used.update(pose.keys())
        bones = [b for b in BONES if b in used]
    anim = {
        "format_version": "1.8.0",
        "animations": {
            name: {
                "loop": loop,
                "animation_length": round(length_ticks / TPS, 2),
                "bones": sample(keys, length_ticks, bones),
            }
        },
        "geckolib_format_version": 2,
    }
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, name + ".json"), "w", encoding="utf-8") as f:
        json.dump(anim, f, indent=1)
    return name


# =========================================================================== ANIMATIONS
# Rule of thumb for attacks: tick 0 = guard, anticipation before the impact, IMPACT at the startup tick
# (3/3/4/5), short follow-through hold, recovery back to guard by the end.

def m1_1():
    # Quick right jab.
    keys = [
        (0, guard(), "linear"),
        (1, guard(torso=torso(lean=6, twist=-12), right_arm=arm_r(fwd=48, inward=8, out=8, push=-0.5)), "in"),
        (3, guard(torso=torso(lean=10, twist=24), right_arm=arm_r(fwd=92, inward=6, push=2.5, up=0.5),
                  left_arm=arm_l(fwd=62, inward=26, out=2, push=-0.5)), "out"),
        (5, guard(torso=torso(lean=10, twist=26), right_arm=arm_r(fwd=88, inward=8, push=2.0),
                  left_arm=arm_l(fwd=62, inward=26, out=2)), "linear"),
        (9, guard(), "inout"),
    ]
    return write("m1_1", 9, keys)


def m1_2():
    # Left straight with a small hook angle and a weight shift.
    keys = [
        (0, guard(), "linear"),
        (1, guard(torso=torso(lean=6, twist=10), left_arm=arm_l(fwd=52, inward=10, out=10, push=-0.5),
                  right_leg=leg_r(fwd=-4), left_leg=leg_l(fwd=4)), "in"),
        (3, guard(torso=torso(lean=12, twist=-28, roll=-3), left_arm=arm_l(fwd=90, inward=16, push=2.5, up=0.5),
                  right_arm=arm_r(fwd=60, inward=24, out=2, push=-0.5),
                  right_leg=leg_r(fwd=-8), left_leg=leg_l(fwd=10)), "out"),
        (5, guard(torso=torso(lean=12, twist=-30, roll=-3), left_arm=arm_l(fwd=86, inward=18, push=2.0),
                  right_arm=arm_r(fwd=60, inward=24, out=2),
                  right_leg=leg_r(fwd=-8), left_leg=leg_l(fwd=10)), "linear"),
        (9, guard(), "inout"),
    ]
    return write("m1_2", 9, keys)


def m1_3():
    # Heavy right hook: big chamber, wide torso rotation, weight onto the front leg.
    keys = [
        (0, guard(), "linear"),
        (2, guard(torso=torso(lean=4, twist=-34, roll=4), right_arm=arm_r(fwd=40, inward=-10, out=34, push=-1.5),
                  left_arm=arm_l(fwd=72, inward=24), right_leg=leg_r(fwd=-10), left_leg=leg_l(fwd=6),
                  body=body(drop=0.8)), "in"),
        (4, guard(torso=torso(lean=14, twist=46, roll=-4), right_arm=arm_r(fwd=94, inward=34, out=4, push=2.5, up=1),
                  left_arm=arm_l(fwd=56, inward=30, out=4, push=-1), right_leg=leg_r(fwd=6), left_leg=leg_l(fwd=-12),
                  body=body(drop=0.4, push=0.5)), "out"),
        (7, guard(torso=torso(lean=14, twist=50, roll=-4), right_arm=arm_r(fwd=88, inward=40, out=4, push=2.0),
                  left_arm=arm_l(fwd=56, inward=30, out=4), right_leg=leg_r(fwd=6), left_leg=leg_l(fwd=-12),
                  body=body(drop=0.4, push=0.5)), "linear"),
        (12, guard(), "inout"),
    ]
    return write("m1_3", 12, keys)


def m1_4():
    # Finisher: chambered front kick (completely different from the punches).
    keys = [
        (0, guard(), "linear"),
        (3, guard(torso=torso(lean=-4, twist=-10), right_leg=leg_r(fwd=62, push=1, up=1),
                  left_leg=leg_l(fwd=-6), right_arm=arm_r(fwd=40, out=22), left_arm=arm_l(fwd=70, inward=24),
                  body=body(drop=0.6)), "in"),
        (5, guard(torso=torso(lean=-16, twist=8), right_leg=leg_r(fwd=96, push=3, up=2),
                  left_leg=leg_l(fwd=-10), right_arm=arm_r(fwd=20, out=40, push=-1), left_arm=arm_l(fwd=48, out=26),
                  body=body(drop=0.2, push=1)), "out"),
        (9, guard(torso=torso(lean=-14, twist=8), right_leg=leg_r(fwd=90, push=2.5, up=2),
                  left_leg=leg_l(fwd=-10), right_arm=arm_r(fwd=22, out=38), left_arm=arm_l(fwd=50, out=24),
                  body=body(drop=0.2, push=1)), "linear"),
        (12, guard(torso=torso(lean=4), right_leg=leg_r(fwd=20), left_leg=leg_l(fwd=-4), body=body(drop=1.0)), "inout"),
        (16, guard(), "inout"),
    ]
    return write("m1_4", 16, keys)


def m1_4_uppercut():
    # Finisher with jump held: low crouch, rising uppercut that ends with the arm overhead.
    keys = [
        (0, guard(), "linear"),
        (3, guard(torso=torso(lean=22, twist=-20), right_arm=arm_r(fwd=-10, out=18, push=-1),
                  left_arm=arm_l(fwd=74, inward=26), right_leg=leg_r(fwd=-14), left_leg=leg_l(fwd=18),
                  body=body(drop=3.0)), "in"),
        (5, guard(torso=torso(lean=-12, twist=26), right_arm=arm_r(fwd=150, inward=12, up=2),
                  left_arm=arm_l(fwd=40, out=20), right_leg=leg_r(fwd=4), left_leg=leg_l(fwd=-6),
                  body=body(drop=-1.0)), "out"),
        (9, guard(torso=torso(lean=-14, twist=28), right_arm=arm_r(fwd=160, inward=10, up=2),
                  left_arm=arm_l(fwd=36, out=22), body=body(drop=-1.0)), "linear"),
        (16, guard(), "inout"),
    ]
    return write("m1_4_uppercut", 16, keys)


AIR_TUCK = dict(right_leg=leg_r(fwd=38, out=4), left_leg=leg_l(fwd=18, out=4))


def air(**over):
    d = dict(GUARD)
    d.update(AIR_TUCK)
    d.update(over)
    return P(**d)


def air_m1_1():
    keys = [
        (0, air(), "linear"),
        (1, air(torso=torso(lean=4, twist=-18), right_arm=arm_r(fwd=46, inward=-6, out=24, push=-1)), "in"),
        (3, air(torso=torso(lean=12, twist=30), right_arm=arm_r(fwd=88, inward=30, push=2.5),
                left_arm=arm_l(fwd=58, inward=26, push=-0.5), right_leg=leg_r(fwd=22), left_leg=leg_l(fwd=40)), "out"),
        (5, air(torso=torso(lean=12, twist=32), right_arm=arm_r(fwd=84, inward=34, push=2),
                right_leg=leg_r(fwd=22), left_leg=leg_l(fwd=40)), "linear"),
        (9, air(), "inout"),
    ]
    return write("air_m1_1", 9, keys)


def air_m1_2():
    keys = [
        (0, air(), "linear"),
        (1, air(torso=torso(lean=4, twist=18), left_arm=arm_l(fwd=48, inward=-6, out=24, push=-1)), "in"),
        (3, air(torso=torso(lean=12, twist=-32, roll=-4), left_arm=arm_l(fwd=90, inward=30, push=2.5),
                right_arm=arm_r(fwd=58, inward=26, push=-0.5), right_leg=leg_r(fwd=44), left_leg=leg_l(fwd=16)), "out"),
        (5, air(torso=torso(lean=12, twist=-34, roll=-4), left_arm=arm_l(fwd=86, inward=34, push=2),
                right_leg=leg_r(fwd=44), left_leg=leg_l(fwd=16)), "linear"),
        (9, air(), "inout"),
    ]
    return write("air_m1_2", 9, keys)


def air_m1_3():
    # Aerial knee + elbow: the right knee drives up while the right elbow comes across.
    keys = [
        (0, air(), "linear"),
        (2, air(torso=torso(lean=-6, twist=-24), right_leg=leg_r(fwd=10), right_arm=arm_r(fwd=30, out=30)), "in"),
        (4, air(torso=torso(lean=18, twist=36, roll=-6), right_leg=leg_r(fwd=86, push=1.5, up=1.5),
                left_leg=leg_l(fwd=4), right_arm=arm_r(fwd=96, inward=46, push=1.5),
                left_arm=arm_l(fwd=46, out=24)), "out"),
        (7, air(torso=torso(lean=18, twist=38, roll=-6), right_leg=leg_r(fwd=80, push=1.2, up=1.2),
                left_leg=leg_l(fwd=4), right_arm=arm_r(fwd=92, inward=48, push=1.2),
                left_arm=arm_l(fwd=46, out=24)), "linear"),
        (12, air(), "inout"),
    ]
    return write("air_m1_3", 12, keys)


def air_m1_4():
    # Downslam: both fists raised overhead, hammered down with the whole body.
    keys = [
        (0, air(), "linear"),
        (3, air(torso=torso(lean=-18), right_arm=arm_r(fwd=168, inward=10, up=1), left_arm=arm_l(fwd=168, inward=10, up=1),
                right_leg=leg_r(fwd=20), left_leg=leg_l(fwd=10), body=body(lean=-6)), "in"),
        (5, air(torso=torso(lean=34), right_arm=arm_r(fwd=46, inward=14, push=2), left_arm=arm_l(fwd=46, inward=14, push=2),
                right_leg=leg_r(fwd=46), left_leg=leg_l(fwd=34), body=body(lean=10)), "out"),
        (10, air(torso=torso(lean=30), right_arm=arm_r(fwd=40, inward=14, push=1.5), left_arm=arm_l(fwd=40, inward=14, push=1.5),
                 right_leg=leg_r(fwd=40), left_leg=leg_l(fwd=30), body=body(lean=8)), "linear"),
        (16, air(), "inout"),
    ]
    return write("air_m1_4", 16, keys)


# ---------------------------------------------------------------- dashes (6-tick dash + 4 ticks of settle)
def dash_forward():
    lunge = P(torso=torso(lean=34, twist=0), body=body(lean=8, drop=0.8),
              right_arm=arm_r(fwd=-38, out=14), left_arm=arm_l(fwd=-34, out=14),
              right_leg=leg_r(fwd=34), left_leg=leg_l(fwd=-36), head=head(pitch=-22))
    keys = [
        (0, guard(), "linear"),
        (2, lunge, "out"),
        (6, P(torso=torso(lean=30), body=body(lean=6, drop=0.6),
              right_arm=arm_r(fwd=-30, out=12), left_arm=arm_l(fwd=-28, out=12),
              right_leg=leg_r(fwd=26), left_leg=leg_l(fwd=-28), head=head(pitch=-20)), "linear"),
        (10, guard(), "inout"),
    ]
    return write("dash_forward", 10, keys)


def dash_back():
    hop = P(torso=torso(lean=-14), body=body(lean=-6, drop=1.2),
            right_arm=arm_r(fwd=74, inward=18, out=4), left_arm=arm_l(fwd=80, inward=22),
            right_leg=leg_r(fwd=-26), left_leg=leg_l(fwd=16), head=head(pitch=10))
    keys = [
        (0, guard(), "linear"),
        (2, hop, "out"),
        (6, P(torso=torso(lean=-10), body=body(lean=-4, drop=1.0),
              right_arm=arm_r(fwd=70, inward=18, out=4), left_arm=arm_l(fwd=76, inward=22),
              right_leg=leg_r(fwd=-20), left_leg=leg_l(fwd=12), head=head(pitch=8)), "linear"),
        (10, guard(), "inout"),
    ]
    return write("dash_back", 10, keys)


def dash_right():
    # Lean into the movement to the right; the left arm counter-balances, guard kept on the right.
    side = P(torso=torso(lean=8, twist=-8, roll=-16), body=body(roll=-10, drop=1.4),
             right_arm=arm_r(fwd=62, inward=20, out=4), left_arm=arm_l(fwd=10, out=46),
             right_leg=leg_r(out=24, fwd=6), left_leg=leg_l(out=4, fwd=-6), head=head(tilt=8))
    keys = [
        (0, guard(), "linear"),
        (2, side, "out"),
        (6, P(torso=torso(lean=8, twist=-6, roll=-12), body=body(roll=-8, drop=1.2),
              right_arm=arm_r(fwd=60, inward=20, out=4), left_arm=arm_l(fwd=16, out=40),
              right_leg=leg_r(out=18, fwd=4), left_leg=leg_l(out=4, fwd=-4), head=head(tilt=6)), "linear"),
        (10, guard(), "inout"),
    ]
    return write("dash_right", 10, keys)


def dash_left():
    # Not a plain mirror: lower, wider stance and the right arm sweeps behind like a spin-out.
    side = P(torso=torso(lean=12, twist=10, roll=18), body=body(roll=12, drop=2.0),
             left_arm=arm_l(fwd=68, inward=24), right_arm=arm_r(fwd=-12, out=52),
             left_leg=leg_l(out=28, fwd=8), right_leg=leg_r(out=6, fwd=-10), head=head(tilt=-10))
    keys = [
        (0, guard(), "linear"),
        (2, side, "out"),
        (6, P(torso=torso(lean=10, twist=8, roll=14), body=body(roll=9, drop=1.6),
              left_arm=arm_l(fwd=66, inward=24), right_arm=arm_r(fwd=-6, out=44),
              left_leg=leg_l(out=22, fwd=6), right_leg=leg_r(out=6, fwd=-8), head=head(tilt=-8)), "linear"),
        (10, guard(), "inout"),
    ]
    return write("dash_left", 10, keys)


# ---------------------------------------------------------------- block
BLOCK_POSE = dict(
    torso=torso(lean=10),
    right_arm=arm_r(fwd=96, inward=38, out=0, push=1.0, up=1),
    left_arm=arm_l(fwd=104, inward=36, out=0, push=1.2, up=1),
    body=body(drop=0.6),
)


def block_start():
    keys = [
        (0, guard(), "linear"),
        (4, P(**BLOCK_POSE), "out"),
    ]
    return write("block_start", 4, keys)


def block_hold():
    a = P(**BLOCK_POSE)
    b = dict(BLOCK_POSE)
    b["torso"] = torso(lean=12)
    b["body"] = body(drop=0.9)
    b = P(**b)
    keys = [(0, a, "linear"), (12, b, "sine"), (24, a, "sine")]
    return write("block_hold", 24, keys, loop=True)


def block_impact():
    pushed = dict(BLOCK_POSE)
    pushed.update(torso=torso(lean=-6), right_arm=arm_r(fwd=88, inward=34, push=-0.5, up=1.5),
                  left_arm=arm_l(fwd=96, inward=32, push=-0.5, up=1.5), body=body(drop=1.2, push=-0.8))
    keys = [
        (0, P(**BLOCK_POSE), "linear"),
        (2, P(**pushed), "out"),
        (7, P(**BLOCK_POSE), "inout"),
    ]
    return write("block_impact", 7, keys)


def guard_break():
    flung = P(torso=torso(lean=-24, twist=6), head=head(pitch=-24, tilt=6),
              right_arm=arm_r(fwd=124, out=58, push=-1), left_arm=arm_l(fwd=118, out=62, push=-1),
              right_leg=leg_r(fwd=-6), left_leg=leg_l(fwd=14), body=body(push=-1.5))
    slump = P(torso=torso(lean=26), head=head(pitch=22),
              right_arm=arm_r(fwd=8, out=10), left_arm=arm_l(fwd=4, out=12),
              right_leg=leg_r(fwd=-4), left_leg=leg_l(fwd=8), body=body(drop=2.0))
    keys = [
        (0, P(**BLOCK_POSE), "linear"),
        (3, flung, "out"),
        (10, flung, "linear"),
        (18, slump, "inout"),
        (26, slump, "linear"),
        (30, guard(), "inout"),
    ]
    return write("guard_break", 30, keys)


# ---------------------------------------------------------------- reactions
def hit_react_1():
    snap = P(torso=torso(lean=-12, twist=-14), head=head(pitch=-16, yaw=-18, tilt=-6),
             right_arm=arm_r(fwd=30, out=22), left_arm=arm_l(fwd=40, out=14), body=body(push=-0.6))
    keys = [(0, guard(), "linear"), (2, snap, "back"), (8, guard(), "inout")]
    return write("hit_react_1", 8, keys)


def hit_react_2():
    snap = P(torso=torso(lean=-10, twist=16, roll=4), head=head(pitch=-12, yaw=20, tilt=8),
             right_arm=arm_r(fwd=42, out=12), left_arm=arm_l(fwd=26, out=24), body=body(push=-0.6))
    keys = [(0, guard(), "linear"), (2, snap, "back"), (8, guard(), "inout")]
    return write("hit_react_2", 8, keys)


def knockback():
    thrown = P(torso=torso(lean=-34, twist=-6), head=head(pitch=-20),
               right_arm=arm_r(fwd=84, out=44), left_arm=arm_l(fwd=76, out=48),
               right_leg=leg_r(fwd=44), left_leg=leg_l(fwd=30), body=body(lean=-10))
    keys = [
        (0, guard(), "linear"),
        (2, thrown, "back"),
        (12, P(torso=torso(lean=-28), head=head(pitch=-14), right_arm=arm_r(fwd=70, out=50),
               left_arm=arm_l(fwd=64, out=52), right_leg=leg_r(fwd=36), left_leg=leg_l(fwd=24), body=body(lean=-8)), "inout"),
        (16, P(torso=torso(lean=-26), head=head(pitch=-12), right_arm=arm_r(fwd=66, out=50),
               left_arm=arm_l(fwd=60, out=52), right_leg=leg_r(fwd=34), left_leg=leg_l(fwd=22), body=body(lean=-8)), "linear"),
    ]
    return write("knockback", 16, keys)


def knockdown_getup():
    # Landing from a finisher: hard crouch with one hand on the ground, then rising back to guard.
    down = P(torso=torso(lean=44, twist=-8), head=head(pitch=-30),
             right_arm=arm_r(fwd=28, out=16, push=1, up=-1), left_arm=arm_l(fwd=62, inward=20),
             right_leg=leg_r(fwd=58), left_leg=leg_l(fwd=-12, out=8), body=body(drop=7.0))
    keys = [
        (0, down, "linear"),
        (8, down, "linear"),
        (13, P(torso=torso(lean=18), head=head(pitch=-8), right_arm=arm_r(fwd=46, out=12),
               left_arm=arm_l(fwd=60, inward=20), right_leg=leg_r(fwd=24), left_leg=leg_l(fwd=-6), body=body(drop=2.5)), "inout"),
        (16, guard(), "inout"),
    ]
    return write("knockdown_getup", 16, keys)


# ---------------------------------------------------------------- stances (base layer loops)
def combat_idle():
    a = guard()
    b = guard(torso=torso(lean=8, twist=-6), right_arm=arm_r(fwd=61, inward=14, out=6, up=-0.3),
              left_arm=arm_l(fwd=69, inward=20, out=4, up=-0.3), body=body(drop=0.25))
    keys = [(0, a, "linear"), (12, b, "sine"), (24, a, "sine")]
    return write("combat_idle", 24, keys, loop=True)


def combat_move():
    # Arms/torso only: legs keep the vanilla walk cycle (so the stance matches any walking speed).
    a = guard(torso=torso(lean=12, twist=-6), right_arm=arm_r(fwd=54, inward=14, out=8),
              left_arm=arm_l(fwd=64, inward=20, out=6))
    b = guard(torso=torso(lean=13, twist=-3), right_arm=arm_r(fwd=60, inward=14, out=8, up=-0.4),
              left_arm=arm_l(fwd=58, inward=20, out=6, up=0.2))
    c = guard(torso=torso(lean=13, twist=-9), right_arm=arm_r(fwd=50, inward=14, out=8, up=0.2),
              left_arm=arm_l(fwd=68, inward=20, out=6, up=-0.4))
    keys = [(0, a, "linear"), (3, b, "sine"), (6, a, "sine"), (9, c, "sine"), (12, a, "sine")]
    return write("combat_move", 12, keys, loop=True, bones=["torso", "right_arm", "left_arm"])


def combat_jump():
    a = P(torso=torso(lean=4), right_arm=arm_r(fwd=72, inward=12, out=10), left_arm=arm_l(fwd=78, inward=16, out=8),
          right_leg=leg_r(fwd=30, out=3), left_leg=leg_l(fwd=10, out=3))
    b = P(torso=torso(lean=6), right_arm=arm_r(fwd=70, inward=12, out=12), left_arm=arm_l(fwd=76, inward=16, out=10),
          right_leg=leg_r(fwd=34, out=3), left_leg=leg_l(fwd=12, out=3))
    keys = [(0, a, "linear"), (8, b, "sine"), (16, a, "sine")]
    return write("combat_jump", 16, keys, loop=True)


ALL = [m1_1, m1_2, m1_3, m1_4, m1_4_uppercut, air_m1_1, air_m1_2, air_m1_3, air_m1_4,
       dash_forward, dash_back, dash_right, dash_left, block_start, block_hold, block_impact, guard_break,
       hit_react_1, hit_react_2, knockback, knockdown_getup, combat_idle, combat_move, combat_jump]

if __name__ == "__main__":
    names = [fn() for fn in ALL]
    print(f"wrote {len(names)} animations to {os.path.normpath(OUT)}")
