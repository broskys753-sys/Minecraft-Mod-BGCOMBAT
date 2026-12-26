"""0.156: the icons of the character wheel, from the models themselves (as Igris' in igrisskin.py): head and shoulders on a glow of their colour.
Run: python tools/wheelicons.py   (after seiranskin.py / nullexport.py have changed a model; needs numpy and pillow)
  gui/character_seiran, gui/character_null.   Default's is Steve: client/hud/SteveIcon draws it in the game, from the game's own skin (no picture of it in the mod).
"""
import os, subprocess, sys
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../src/main/resources/assets/bgblades/textures/gui/character_%s.png")
#          yaw, pitch, zoom, height;     the glow, the dark round it
LOOKS = dict(seiran=((24, -4, 27, 27.4), (40, 120, 215), (4, 10, 26)), null=((24, -4, 27, 28.4), (40, 150, 215), (3, 8, 20)))


def one(who):
    import seiranpreview as sp
    (yaw, pitch, zoom, cy), glow, dark = LOOKS[who]
    face = np.array(sp.render(yaw, pitch, "stand", zoom, cy, 512, 512)).astype(float)
    y, x = np.mgrid[0:512, 0:512] / 255.5 - 1
    bg = (np.abs(face - (45, 25, 45)).max(-1) < 1)[..., None]
    halo = np.clip(1.15 - np.hypot(x, y), 0, 1)[..., None] * np.array(glow) + np.array(dark)
    face = np.clip(np.where(bg, halo, face * 1.12), 0, 255)
    Image.fromarray(face.astype(np.uint8)).convert("RGBA").resize((256, 256), Image.LANCZOS).save(OUT % who)


if __name__ == "__main__":
    if len(sys.argv) > 1: one(sys.argv[1])
    else:  # (the preview reads one model for each run)
        for who in LOOKS: subprocess.run([sys.executable, os.path.abspath(__file__), who], env=dict(os.environ, BGWHO=who), check=True)
