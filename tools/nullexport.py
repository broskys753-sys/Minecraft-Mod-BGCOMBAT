"""0.125: puts the model saved from Blockbench (tools/null_blockbench.bbmodel) into the mod: python tools/nullexport.py

Writes skins/null.bbmodel (the older layout of the file, which FighterSkin.java reads and Blockbench opens too), null_skin.png and null_parts.png.
"""
import base64, json, os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../src/main/resources/assets/bgblades/")
m = json.load(open(os.path.join(HERE, "null_blockbench.bbmodel"), encoding="utf8"))
tex = [t["name"] for t in m["textures"]]
assert tex == ["null_skin.png", "null_parts.png"], tex
S = 1024
textures = []
for i, t in enumerate(m["textures"]):
    d = t["source"].split(",", 1)[1]
    open(OUT + "textures/entity/" + t["name"], "wb").write(base64.b64decode(d))
    textures.append({"name": t["name"], "id": str(i), "width": (256, S)[i], "height": (256, S)[i], "uv_width": S, "uv_height": S, "visible": True, "render_mode": "default", "uuid": t["uuid"], "source": t["source"]})
r = lambda v: [round(float(q), 3) for q in v]
elements = []
for e in m["elements"]:
    assert not e.get("inflate"), e["name"] + " is inflated: the mod does not read that"
    faces = {s: {"uv": r(f["uv"]), "texture": f.get("texture")} for s, f in e["faces"].items()}
    elements.append({"name": e["name"], "box_uv": False, "rescale": False, "locked": False, "from": r(e["from"]), "to": r(e["to"]), "autouv": 0, "color": 0,
                     "origin": r(e["origin"]), "rotation": r(e.get("rotation", (0, 0, 0))), "faces": faces, "type": "cube", "uuid": e["uuid"]})
known = {g["uuid"]: g for g in m.get("groups", [])}  # (Blockbench 5 keeps the names of the groups apart)
outliner = []
for g in m["outliner"]:
    q = {**known.get(g["uuid"], {}), **g}
    outliner.append({"name": q["name"], "origin": q["origin"], "uuid": q["uuid"], "export": True, "isOpen": False, "children": q["children"]})
json.dump({"meta": {"format_version": "4.10", "model_format": "free", "box_uv": False}, "name": "null", "resolution": {"width": S, "height": S}, "elements": elements, "outliner": outliner, "textures": textures},
          open(OUT + "skins/null.bbmodel", "w", newline="\n"), separators=(",", ":"))
print(len(elements), "cubes", {g["name"]: len(g["children"]) for g in outliner})
