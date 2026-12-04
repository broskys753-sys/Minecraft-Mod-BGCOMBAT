#!/usr/bin/env python3
"""Checks the Epic Fight animation files: every CombatAction has its clip + layer data, all 20 BIPED joints
are present, matrices are 4x4, times are increasing. Exit code 1 on errors."""
import json
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
DIR = os.path.join(ROOT, "src", "main", "resources", "assets", "bgcombat", "animmodels", "animations", "combat")
ACTIONS = os.path.join(ROOT, "src", "main", "java", "dev", "bgcombat", "combat", "CombatAction.java")
JOINTS = {"Root", "Thigh_R", "Leg_R", "Knee_R", "Thigh_L", "Leg_L", "Knee_L", "Torso", "Chest", "Head",
          "Shoulder_R", "Arm_R", "Hand_R", "Tool_R", "Elbow_R", "Shoulder_L", "Arm_L", "Hand_L", "Tool_L", "Elbow_L"}
MASKS = {"none", "upper_joints", "root_upper_joints", "arms", "left_arms", "right_arms", "left_arms_body", "right_arms_body"}

errors = []
names = re.findall(r'[A-Z0-9_]+\("([a-z0-9_]+)"\)', open(ACTIONS, encoding="utf-8").read())
for n in names:
    f = os.path.join(DIR, n + ".json")
    d = os.path.join(DIR, "data", n + ".json")
    if not os.path.exists(f):
        errors.append(f"missing animation {n}.json")
        continue
    if not os.path.exists(d):
        errors.append(f"missing layer data data/{n}.json")
    a = json.load(open(f))
    got = {j["name"] for j in a["animation"]}
    if got != JOINTS:
        errors.append(f"{n}: joints differ from the Epic Fight biped: {sorted(got ^ JOINTS)}")
    for j in a["animation"]:
        t = j["time"]
        if len(t) != len(j["transform"]) or any(t[i] >= t[i + 1] for i in range(len(t) - 1)):
            errors.append(f"{n}/{j['name']}: bad time/transform arrays")
        if any(len(m) != 16 for m in j["transform"]):
            errors.append(f"{n}/{j['name']}: matrices must have 16 values")
    if os.path.exists(d):
        data = json.load(open(d))
        for m in data.get("masks", []):
            if m["type"] not in MASKS:
                errors.append(f"{n}: unknown joint mask {m['type']}")
if errors:
    print("\n".join(errors))
    sys.exit(1)
print(f"OK: {len(names)} animations, all with layer data and the 20 Epic Fight biped joints")
