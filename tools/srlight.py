"""0.122: Seiran's blue, a little lighter: the same numbers as in shaders/include/sr_light.glsl and SeiranFx.v (change them together).
The generators of his textures (srcombogen.save, srs4gen) pass their colours through here before saving.
"""
import numpy as np

# the dark behind the moves: it stays as dark as it was
DARK = {"sr_night.png", "sr_nightfloor.png", "sr_nova_fog.png", "sr_nova_floor.png"}


def lighter(rgb, name=""):
    """rgb: 0..255, any shape ending in 3."""
    rgb = np.asarray(rgb, float)
    if name in DARK:
        return rgb
    d = np.maximum(rgb[..., 2:3] - rgb[..., :2].max(-1, keepdims=True), 0)
    return np.clip(rgb + d * np.array([0.18, 0.34, 0.20]), 0, 255)
