"""The dark wings' texture (original, procedural): wings.png 64x64.
  u 0.00-0.45  the membrane: black leather, faint violet sheen, dark red-violet veins branching from the bones
  u 0.47-0.49  plain white (rims, tinted by the vertex colour)
  u 0.52-0.98  the bones: glossy black, a thin highlight down the middle
"""
import math, os, random
import numpy as np
from PIL import Image
from kamagen import noise

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "bgblades", "textures", "entity")
rng = random.Random(11)

W = H = 64
U, V = np.meshgrid(np.arange(W) / W, np.arange(H) / H)
n = noise(W, H, 5, 4)
mem = np.stack([0.05 + 0.05 * n, 0.03 + 0.03 * n, 0.07 + 0.07 * n], -1)
# wrinkles
wr = 0.5 + 0.5 * np.sin((V * 7 + n * 2.5) * 2 * math.pi)
mem *= (0.8 + 0.25 * wr[..., None])
# veins: branching wavy lines along u (from the bone edge at u=0 out)
for i in range(9):
    v0 = rng.random(); amp = 0.04 + rng.random() * 0.05; f = 1.5 + rng.random() * 2
    line = np.abs(V - (v0 + amp * np.sin(U * f * 2 * math.pi + i) + 0.15 * U * (rng.random() - 0.5)))
    k = (np.clip(1 - line / (0.016 * (1.2 - U)), 0, 1) * np.clip(1.2 - U * 1.6, 0, 1))[..., None]
    mem = mem * (1 - k) + np.array([0.18, 0.02, 0.10]) * k
bone_across = np.abs(((U - 0.52) / 0.46 * 4) % 1 - 0.5) * 2
bone = np.stack([0.02 + 0 * U] * 3, -1)
gl = np.clip(1 - bone_across / 0.2, 0, 1)[..., None]
bone = bone + gl * np.array([0.26, 0.24, 0.3])
col = np.where((U < 0.46)[..., None], mem, bone)
col[:, 30:32] = 1.0
img = np.ones((H, W, 4)); img[..., :3] = np.clip(col, 0, 1)
Image.fromarray((img * 255).astype(np.uint8), "RGBA").save(os.path.join(OUT, "wings.png"))
print("ok")
