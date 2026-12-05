#!/usr/bin/env python3
"""
Procedural textures of the explosion effects (the character's power), written under
assets/bgcombat/textures/particle/ with their particle definitions:

    blast_flash_0..2   white-hot core with a yellow halo and a star of rays (the first frames of every blast)
    blast_fire_0..7    fireball puff cooling over its life: white -> yellow -> orange -> red -> dark ember
    blast_smoke_0..3   dark, soft, billowing smoke
    blast_ember_0..2   tiny glowing sparks
    blast_ring_0..3    soft shock ring (drawn as a flat quad, see BlastRingParticle)

Deterministic (fixed seeds). Requires numpy and Pillow.  Run:  python3 tools/fxgen.py
"""
import json
import os

import numpy as np
from PIL import Image

RES = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "bgcombat")
PDIR = os.path.join(RES, "textures", "particle")
DDIR = os.path.join(RES, "particles")


def value_noise(size, cells, rng):
    g = rng.random((cells + 1, cells + 1))
    xs = np.linspace(0, cells, size, endpoint=False)
    i = xs.astype(int)
    f = xs - i
    f = f * f * (3 - 2 * f)
    a = g[i][:, i]
    b = g[i][:, i + 1]
    c = g[i + 1][:, i]
    d = g[i + 1][:, i + 1]
    fy, fx = f[:, None], f[None, :]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def fbm(size, rng, octaves=4, base=3):
    out = np.zeros((size, size))
    amp, tot = 1.0, 0.0
    for o in range(octaves):
        out += amp * value_noise(size, base * 2 ** o, rng)
        tot += amp
        amp *= 0.5
    return out / tot


def grid(size):
    y, x = np.mgrid[0:size, 0:size]
    c = (size - 1) / 2
    dx, dy = (x - c) / c, (y - c) / c
    return dx, dy, np.sqrt(dx * dx + dy * dy), np.arctan2(dy, dx)


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def ramp(temp, stops):
    """temp in [0,1] -> rgb through the given (t, (r,g,b)) stops."""
    ts = [s[0] for s in stops]
    out = np.zeros(temp.shape + (3,))
    for ch in range(3):
        out[..., ch] = np.interp(temp, ts, [s[1][ch] for s in stops])
    return out


FIRE = [(0.00, (0.10, 0.04, 0.03)), (0.18, (0.45, 0.08, 0.03)), (0.40, (0.92, 0.25, 0.04)),
        (0.62, (1.00, 0.55, 0.08)), (0.82, (1.00, 0.86, 0.35)), (1.00, (1.00, 0.99, 0.90))]


def save(rgb, alpha, name):
    a = np.clip(alpha, 0, 1)
    img = np.dstack([np.clip(rgb, 0, 1), a])
    Image.fromarray((img * 255 + 0.5).astype(np.uint8), "RGBA").save(os.path.join(PDIR, name + ".png"))


def definition(name, frames):
    os.makedirs(DDIR, exist_ok=True)
    with open(os.path.join(DDIR, name + ".json"), "w") as f:
        json.dump({"textures": [f"bgcombat:{name}_{i}" for i in range(frames)]}, f, indent=2)
        f.write("\n")


def fire(n=8, size=128):
    rng = np.random.default_rng(7)
    dx, dy, r, ang = grid(size)
    n1, n2 = fbm(size, rng, 5, 3), fbm(size, rng, 4, 5)
    for k in range(n):
        t = k / (n - 1)
        # billowing edge: radius perturbed by noise, growing a little; holes open up as it cools
        edge = 0.80 + 0.12 * t + (n1 - 0.5) * (0.65 + 0.4 * t)
        dens = smooth(0.0, 0.35, edge - r)
        dens *= smooth(0.12 + 0.55 * t * t, 0.45 + 0.4 * t, n2 * 0.7 + (1 - r) * 0.6)
        temp = np.clip(dens * (1.15 - 0.95 * t) + (1 - r) * 0.25 * (1 - t), 0, 1)
        rgb = ramp(temp, FIRE)
        alpha = dens * (1.0 - 0.35 * t)
        save(rgb, alpha, f"blast_fire_{k}")
    definition("blast_fire", n)


def smoke(n=4, size=96):
    rng = np.random.default_rng(11)
    dx, dy, r, ang = grid(size)
    for k in range(n):
        nz = fbm(size, rng, 5, 3)
        edge = 0.88 + (nz - 0.5) * 0.8
        dens = smooth(0.0, 0.5, edge - r) * (0.65 + 0.5 * nz)
        shade = 0.20 + 0.20 * nz + 0.08 * (-dy)  # lighter on top
        rgb = np.dstack([shade * 1.02, shade * 0.98, shade * 0.95])
        save(rgb, dens, f"blast_smoke_{k}")
    definition("blast_smoke", n)


def flash(n=3, size=128):
    dx, dy, r, ang = grid(size)
    for k in range(n):
        t = k / max(1, n - 1)
        core = np.exp(-(r / (0.22 + 0.12 * t)) ** 2)
        halo = np.exp(-(r / (0.55 + 0.15 * t)) ** 2) * 0.75
        rays = (np.abs(np.cos(ang * 4 + k * 0.4)) ** 24) * np.exp(-(r / 0.95) ** 2) * (1 - t * 0.6)
        lum = np.clip(core + halo * 0.6 + rays * 0.8, 0, 1)
        temp = np.clip(core * 1.0 + halo * 0.75 + rays * 0.6, 0, 1)
        rgb = ramp(0.45 + 0.55 * temp, FIRE)
        save(rgb, lum * (1 - 0.25 * t), f"blast_flash_{k}")
    definition("blast_flash", n)


def ember(n=3, size=16):
    dx, dy, r, ang = grid(size)
    for k in range(n):
        s = 0.55 - 0.15 * k
        core = np.exp(-(r / (s * 0.45)) ** 2)
        halo = np.exp(-(r / s) ** 2)
        rgb = ramp(np.clip(0.55 + core * 0.45, 0, 1), FIRE)
        save(rgb, np.clip(halo, 0, 1), f"blast_ember_{k}")
    definition("blast_ember", n)


def ring(n=4, size=128):
    rng = np.random.default_rng(3)
    dx, dy, r, ang = grid(size)
    nz = fbm(size, rng, 3, 4)
    for k in range(n):
        t = k / (n - 1)
        width = 0.10 + 0.08 * t
        band = np.exp(-((r - 0.82) / width) ** 2)
        inner = smooth(0.85, 0.2, r) * 0.18 * (1 - t)
        a = np.clip((band * (0.75 + 0.5 * nz) + inner) * (1 - 0.3 * t), 0, 1)
        temp = np.clip(band * (1.0 - 0.5 * t) + 0.35, 0, 1)
        save(ramp(temp, FIRE), a, f"blast_ring_{k}")
    definition("blast_ring", n)


def dust(n=4, size=64):
    """Light ground dust of the side dashes (tinted at runtime with the colour of the ground)."""
    rng = np.random.default_rng(21)
    dx, dy, r, ang = grid(size)
    for k in range(n):
        nz = fbm(size, rng, 5, 3)
        edge = 0.85 + (nz - 0.5) * 0.9
        dens = smooth(0.0, 0.55, edge - r) * (0.55 + 0.55 * nz)
        shade = 0.80 + 0.20 * nz + 0.05 * (-dy)
        rgb = np.dstack([shade, shade * 0.98, shade * 0.95])
        save(rgb, dens * 0.85, f"dust_puff_{k}")
    definition("dust_puff", n)


def wind_ring(n=4, size=128):
    """White / pale blue air ring of the dashes."""
    rng = np.random.default_rng(5)
    dx, dy, r, ang = grid(size)
    nz = fbm(size, rng, 3, 5)
    for k in range(n):
        t = k / (n - 1)
        band = np.exp(-((r - 0.80) / (0.09 + 0.07 * t)) ** 2)
        a = np.clip(band * (0.6 + 0.6 * nz) * (1 - 0.35 * t), 0, 1)
        rgb = np.dstack([np.full_like(r, 0.92), np.full_like(r, 0.96), np.full_like(r, 1.0)])
        save(rgb, a, f"wind_ring_{k}")
    definition("wind_ring", n)


if __name__ == "__main__":
    os.makedirs(PDIR, exist_ok=True)
    fire()
    smoke()
    flash()
    ember()
    ring()
    wind_ring()
    dust()
    # the big variants share the textures (bigger, longer-lived particles: CombatParticle.Style)
    for big, src, n in (("big_flash", "blast_flash", 3), ("big_fire", "blast_fire", 8)):
        with open(os.path.join(DDIR, big + ".json"), "w") as f:
            json.dump({"textures": [f"bgcombat:{src}_{i}" for i in range(n)]}, f, indent=2)
            f.write("\n")
    print("explosion textures written to", os.path.normpath(PDIR))
