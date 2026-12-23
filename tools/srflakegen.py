"""The twelve signs in the hexagons of Seiran's snow crystal (0.113, client/fx/SrFlakeFx.java, shader sr_flake), after the user's picture: the old
numerals 1..12 set round it like the hours of a clock. Each is stored as the distance to its edge (0.5 = the edge), so the shader can draw it thin or
thick and always sharp: 4 x 3 cells, 1 first. The crystal itself is worked out in the shader.
Run: python tools/srflakegen.py   (needs numpy and pillow, and a Japanese font of Windows)
"""
import numpy as np
from PIL import Image, ImageDraw, ImageFont

OUT = "src/main/resources/assets/bgblades/textures/entity/sr_flake_signs.png"
SIGNS = ["壱", "弐", "参", "肆", "伍", "陸", "漆", "捌", "玖", "拾", "拾壱", "拾弐"]
CELL, BIG, REACH = 128, 256, 20  # the cell, what it is drawn at, how far (in drawn pixels) the distance goes


def sign(text):
    im = Image.new("L", (BIG, BIG), 0)
    font = ImageFont.truetype("C:/Windows/Fonts/YuGothM.ttc", 210)
    n = len(text)
    for i, ch in enumerate(text):
        one = Image.new("L", (300, 300), 0)
        ImageDraw.Draw(one).text((150, 150), ch, font=font, fill=255, anchor="mm")
        one = one.crop(one.getbbox())
        w = 204 if n == 1 else 98
        im.paste(one.resize((w, 204), Image.LANCZOS), (26 if n == 1 else 26 + i * 106, 26))
    return np.asarray(im) > 127


def near(mask):
    """Distance to the nearest pixel of the mask, up to REACH."""
    out = np.full(mask.shape, float(REACH))
    pad = np.pad(mask, REACH)
    for dy in range(-REACH, REACH + 1):
        for dx in range(-REACH, REACH + 1):
            d = np.hypot(dx, dy)
            if d < REACH:
                hit = pad[REACH + dy:REACH + dy + BIG, REACH + dx:REACH + dx + BIG]
                out = np.where(hit, np.minimum(out, d), out)
    return out


if __name__ == "__main__":
    sheet = np.zeros((3 * CELL, 4 * CELL))
    for i, s in enumerate(SIGNS):
        m = sign(s)
        d = 0.5 + (near(~m) - near(m)) / (2 * REACH)
        k = BIG // CELL
        sheet[i // 4 * CELL:(i // 4 + 1) * CELL, i % 4 * CELL:(i % 4 + 1) * CELL] = d.reshape(CELL, k, CELL, k).mean((1, 3))
    g = (np.clip(sheet, 0, 1) * 255).astype(np.uint8)
    Image.merge("RGBA", [Image.fromarray(g)] * 3 + [Image.new("L", (4 * CELL, 3 * CELL), 255)]).save(OUT)
