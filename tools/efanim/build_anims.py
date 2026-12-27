#!/usr/bin/env python3
"""
Builds every BGBlades player animation for Epic Fight and (optionally) the preview GIFs.

    python3 tools/efanim/build_anims.py <path to epicfight biped.json> [--previews <dir>]

The biped armature (assets/epicfight/animmodels/entity/biped.json) is Epic Fight's asset: extract it from
the Epic Fight jar you have installed. It is only READ to compute the joint matrices; it is never copied.

Writes:
  src/main/resources/assets/bgblades/animmodels/animations/combat/<name>.json       joint transforms
  src/main/resources/assets/bgblades/animmodels/animations/combat/data/<name>.json  layer / priority / masks
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import rig as R  # noqa: E402
import author as A  # noqa: E402
import anims  # noqa: E402

OUT = os.path.join(HERE, "..", "..", "src", "main", "resources", "assets", "bgblades", "animmodels", "animations", "combat")

# Epic Fight layer settings per animation (read by Epic Fight's AnimationSubFileReader)
UPPER_WHEN_MOVING = {"layer": "COMPOSITE_LAYER", "priority": "HIGHEST", "masks": [
    {"livingmotion": "ALL", "type": "none"},
    {"livingmotion": "WALK", "type": "root_upper_joints"},
    {"livingmotion": "RUN", "type": "root_upper_joints"},
]}
FULL_BODY = {"layer": "COMPOSITE_LAYER", "priority": "HIGHEST", "masks": [{"livingmotion": "ALL", "type": "none"}]}
STANCE = {"layer": "COMPOSITE_LAYER", "priority": "MIDDLE", "masks": [{"livingmotion": "ALL", "type": "upper_joints"}]}
BLOCK = {"layer": "COMPOSITE_LAYER", "priority": "HIGHEST", "masks": [
    {"livingmotion": "ALL", "type": "none"},
    {"livingmotion": "WALK", "type": "upper_joints"},
    {"livingmotion": "RUN", "type": "upper_joints"},
]}


def layer_for(name):
    if name == "combat_stance":
        return STANCE
    if name.startswith("block") or name.startswith("mk_block") or name.startswith("gojo_block") or name.startswith("mu_block"):  # the parry: the legs keep walking when moving
        return BLOCK
    if name in ("m1_1", "m1_2", "m1_3"):  # punches: legs keep walking when moving
        return UPPER_WHEN_MOVING
    return FULL_BODY


def main():
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(1)
    rig = R.Rig(sys.argv[1])
    previews = sys.argv[sys.argv.index("--previews") + 1] if "--previews" in sys.argv else None
    os.makedirs(os.path.join(OUT, "data"), exist_ok=True)
    for fn in anims.ALL + anims.LOCOMOTION:
        clip = fn()
        clip.bind_ground(rig)
        A.export_ef(rig, clip, os.path.join(OUT, clip.name + ".json"))
        if not clip.name.startswith(("bg_", "igris_")):  # locomotion = base layer living motions, no layer data
            with open(os.path.join(OUT, "data", clip.name + ".json"), "w") as f:
                json.dump(layer_for(clip.name), f, indent=2)
        if previews:
            import preview
            os.makedirs(previews, exist_ok=True)
            preview.gif(rig, clip, os.path.join(previews, clip.name + ".gif"), repeat=2 if clip.loop else 1)
        print("built", clip.name)


if __name__ == "__main__":
    main()
