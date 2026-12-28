"""0.222: puts Genos, saved from Blockbench (tools/genos_blockbench.bbmodel), into the mod: python tools/genosexport.py

Writes skins/genos.bbmodel (the older layout of the file, which FighterSkin.java reads and Blockbench opens too), genos_skin.png, genos_parts.png,
genos_embers.png (the arms alight: only where it differs) and his icon of the wheel. The model is drawn by tools/genosmodel.js inside Blockbench, or touched up there by hand.
"""
import base64, io, json, os, sys
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, HERE)
OUT = os.path.join(HERE, "../src/main/resources/assets/bgblades/")
m = json.load(open(os.path.join(HERE, "genos_blockbench.bbmodel"), encoding="utf8"))
assert [t["name"] for t in m["textures"]] == ["genos_skin.png", "genos_parts.png", "genos_embers.png"]
pics = [Image.open(io.BytesIO(base64.b64decode(t["source"].split(",", 1)[1]))).convert("RGBA") for t in m["textures"]]
S = pics[1].width; textures = []
for i, (t, p) in enumerate(zip(m["textures"], pics)):
    p.save(OUT + "textures/entity/" + t["name"], optimize=True)
    if i < 2: textures.append({"name": t["name"], "id": str(i), "width": p.width, "height": p.height, "uv_width": S, "uv_height": S, "visible": True, "render_mode": "default", "uuid": t["uuid"], "source": t["source"]})
r = lambda v: [round(float(q), 3) for q in v]
elements = []
for e in m["elements"]:
    assert not e.get("inflate"), e["name"] + " is inflated: the mod does not read that"
    elements.append({"name": e["name"], "box_uv": False, "rescale": False, "locked": False, "from": r(e["from"]), "to": r(e["to"]), "autouv": 0, "color": 0, "origin": r(e["origin"]), "rotation": r(e.get("rotation", (0, 0, 0))),
                     "faces": {s: {"uv": r(f["uv"]), "texture": f.get("texture")} for s, f in e["faces"].items()}, "type": "cube", "uuid": e["uuid"]})
known = {g["uuid"]: g for g in m.get("groups", [])}  # (Blockbench 5 keeps the names of the groups apart)
outliner = []
for g in m["outliner"]:
    q = {**known.get(g["uuid"], {}), **g}
    outliner.append({"name": q["name"], "origin": q["origin"], "uuid": q["uuid"], "export": True, "isOpen": False, "children": q["children"]})
json.dump({"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": "genos", "resolution": {"width": S, "height": S}, "elements": elements, "outliner": outliner, "textures": textures},
          open(OUT + "skins/genos.bbmodel", "w", newline="\n"), separators=(",", ":"))
print(len(elements), "cubes", {g["name"]: len(g["children"]) for g in outliner})
os.environ["BGWHO"] = "genos"
import akazapreview as sp
face = np.array(sp.render(22, -4, "stand", 25, 27.6, 512, 512)).astype(float); y, x = np.mgrid[0:512, 0:512] / 255.5 - 1; bg = (np.abs(face - (45, 25, 45)).max(-1) < 1)[..., None]
halo = np.clip(1.15 - np.hypot(x, y), 0, 1)[..., None] * np.array([225, 96, 16]) + np.array([24, 9, 3])
Image.fromarray(np.clip(np.where(bg, halo, face * 1.12), 0, 255).astype(np.uint8)).convert("RGBA").resize((256, 256), Image.LANCZOS).save(OUT + "textures/gui/character_genos.png")
