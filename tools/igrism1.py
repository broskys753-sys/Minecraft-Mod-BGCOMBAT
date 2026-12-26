"""Igris' M1s without the game: python tools/igrism1.py <biped.json> out.png clip yaw,pitch,zoom,height tick tick ...   (clip = 1..4; as tools/igrispose.py)"""
import sys
import igrispose as ip, seiranpreview as sp, anims_igris_m1 as m1, author as A
import numpy as np
from PIL import Image, ImageDraw
c = getattr(m1, "ig_m1_" + sys.argv[3])(); c.bind_ground(ip.rig); ip.CLIPS["x"] = c
print(c.name, "hands off the sword by (blocks): right %.3f left %.3f" % tuple(c.miss))
v = [float(x) for x in sys.argv[4].split(",")]; ims = []
for t in map(float, sys.argv[5:]):
    D = ip.joints("x", t / 20 / c.length); sp.quads = lambda pose: ip.quads(D); im = sp.render(v[0], v[1], None, v[2], v[3], 440, 380)
    p, lo, near = ip.tip("x", t / 20 / c.length); ImageDraw.Draw(im).text((6, 4), "t%g  tip z%.1f low%.1f" % (t, p[1], lo), fill=(255, 255, 255)); ims.append(im)
w = 4; o = Image.new("RGB", (440 * min(w, len(ims)), 380 * ((len(ims) + w - 1) // w)))
for i, m in enumerate(ims): o.paste(m, (440 * (i % w), 380 * (i // w)))
o.save(sys.argv[2])
