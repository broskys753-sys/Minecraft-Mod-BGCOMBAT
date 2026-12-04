#!/usr/bin/env python3
"""
Checks every file in assets/bgcombat/player_animation/ against what PlayerAnimator's GeckoLib loader accepts.

Differences between a plain GeckoLib export and what PlayerAnimator needs (all checked here):
  * Bone names must be PlayerAnimator parts: head, torso, body, right_arm/rightArm, left_arm/leftArm,
    right_leg/rightLeg, left_leg/leftLeg (+ right_item/left_item). "body" means the WHOLE player;
    the chest is "torso" (Blockbench templates often call the chest "body": rename it!).
  * No Molang: every keyframe value must be a number, never a string expression.
  * Keyframe times must be inside animation_length.
  * Only rotation / position (scale is not used by this mod).
  * One animation per file, named like the file (the game looks animations up as bgcombat:<name>).
  * Every animation referenced by the code must exist.
Exit code 1 on any error.
"""
import json
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(__file__), "..")
DIR = os.path.join(ROOT, "src", "main", "resources", "assets", "bgcombat", "player_animation")
ACTION_JAVA = os.path.join(ROOT, "src", "main", "java", "dev", "bgcombat", "combat", "CombatAction.java")
STANCES = ["combat_idle", "combat_move", "combat_jump"]

ALLOWED_BONES = {"head", "torso", "body", "right_arm", "rightArm", "left_arm", "leftArm",
                 "right_leg", "rightLeg", "left_leg", "leftLeg", "right_item", "rightItem", "left_item", "leftItem"}
ALLOWED_CHANNELS = {"rotation", "position"}

errors = []


def err(file, msg):
    errors.append(f"{file}: {msg}")


def check_vector(file, where, v):
    if isinstance(v, dict):
        v = v.get("vector", v.get("post"))
    if not isinstance(v, list) or len(v) != 3:
        err(file, f"{where}: expected [x, y, z], got {v!r}")
        return
    for c in v:
        if isinstance(c, str):
            err(file, f"{where}: Molang/string value {c!r} is not supported by PlayerAnimator")
        elif not isinstance(c, (int, float)):
            err(file, f"{where}: non-numeric value {c!r}")


def main():
    files = sorted(f for f in os.listdir(DIR) if f.endswith(".json"))
    names = set()
    for f in files:
        path = os.path.join(DIR, f)
        try:
            data = json.load(open(path, encoding="utf-8"))
        except Exception as e:
            err(f, f"invalid JSON: {e}")
            continue
        anims = data.get("animations")
        if not isinstance(anims, dict) or len(anims) != 1:
            err(f, "must contain exactly one animation")
            continue
        name, anim = next(iter(anims.items()))
        if name != f[:-5]:
            err(f, f"animation is named '{name}', expected '{f[:-5]}'")
        names.add(name)
        length = anim.get("animation_length")
        if not isinstance(length, (int, float)) or length <= 0:
            err(f, "missing/invalid animation_length")
            continue
        if anim.get("loop") not in (True, False, "hold_on_last_frame"):
            err(f, f"unsupported loop value {anim.get('loop')!r}")
        bones = anim.get("bones", {})
        if not bones:
            err(f, "no bones")
        for bone, channels in bones.items():
            if bone not in ALLOWED_BONES:
                err(f, f"unknown bone '{bone}' (PlayerAnimator ignores it)")
            for ch, keys in channels.items():
                if ch not in ALLOWED_CHANNELS:
                    err(f, f"{bone}.{ch}: channel not used")
                    continue
                if isinstance(keys, list):
                    check_vector(f, f"{bone}.{ch}", keys)
                    continue
                for t, v in keys.items():
                    try:
                        tt = float(t)
                    except ValueError:
                        err(f, f"{bone}.{ch}: bad time {t!r}")
                        continue
                    if tt < 0 or tt > length + 1e-6:
                        err(f, f"{bone}.{ch}: key at {t}s outside 0..{length}s")
                    check_vector(f, f"{bone}.{ch}@{t}", v)

    # every animation referenced by the code exists
    src = open(ACTION_JAVA, encoding="utf-8").read()
    referenced = set(re.findall(r'[A-Z0-9_]+\("([a-z0-9_]+)"\)', src)) | set(STANCES)
    for r in sorted(referenced - names):
        err("CombatAction.java", f"animation '{r}' referenced but {r}.json is missing")

    if errors:
        print("\n".join(errors))
        print(f"\n{len(errors)} error(s)")
        sys.exit(1)
    print(f"OK: {len(files)} animations valid, all {len(referenced)} referenced animations present")


if __name__ == "__main__":
    main()
