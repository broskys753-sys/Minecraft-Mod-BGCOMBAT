#!/usr/bin/env python3
"""
Generates the non-animation assets of BGCombat:
  * GeckoLib VFX models + animations (geo/, animations/) — openable in Blockbench (GeckoLib plugin)
  * VFX entity textures, particle textures + particle definitions, mod icon
  * sounds.json, lang files, damage type data

Re-run after editing; everything is written under src/main/resources.
Requires Pillow (pip install pillow).
"""
import json
import math
import os

from PIL import Image, ImageDraw, ImageFilter

RES = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources")
ASSETS = os.path.join(RES, "assets", "bgcombat")
DATA = os.path.join(RES, "data")


def wjson(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)
        f.write("\n")


# =============================================================== GeckoLib VFX
def geo(name, bones, tw=16, th=16, bounds=6):
    return {
        "format_version": "1.12.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.bgcombat.{name}",
                "texture_width": tw, "texture_height": th,
                "visible_bounds_width": bounds, "visible_bounds_height": bounds,
                "visible_bounds_offset": [0, 0.5, 0],
            },
            "bones": bones,
        }],
    }


def cube(origin, size, rot=None, pivot=None):
    c = {"origin": origin, "size": size, "uv": [0, 0]}
    if rot is not None:
        c["rotation"] = rot
        c["pivot"] = pivot or [0, 0, 0]
    return c


def anim(name, length, bones):
    return {"format_version": "1.8.0",
            "animations": {f"animation.bgcombat.{name}": {"animation_length": length, "bones": bones}},
            "geckolib_format_version": 2}


def k(v, easing=None):
    d = {"vector": v}
    if easing:
        d["easing"] = easing
    return d


def make_vfx():
    # --- shockwave: two flat rings of 16 segments that expand and flatten (finisher / downslam / guard break)
    def ring(radius, y, thick, seg=16):
        cubes = []
        length = 2 * math.pi * radius / seg + 0.6
        for i in range(seg):
            a = 360.0 / seg * i
            cubes.append(cube([-length / 2, y, radius - 0.5], [length, thick, 1.0], rot=[0, a, 0], pivot=[0, y, 0]))
        return cubes

    shock_bones = [
        {"name": "root", "pivot": [0, 0, 0]},
        {"name": "ring", "parent": "root", "pivot": [0, 0, 0], "cubes": ring(6, 0, 0.6)},
        {"name": "ring2", "parent": "root", "pivot": [0, 0, 0], "cubes": ring(4, 0.2, 0.4)},
    ]
    wjson(os.path.join(ASSETS, "geo", "shockwave.geo.json"), geo("shockwave", shock_bones, bounds=10))
    wjson(os.path.join(ASSETS, "animations", "shockwave.animation.json"), anim("shockwave", 0.8, {
        "ring": {"scale": {"0.0": k([0.3, 1, 0.3]), "0.5": k([2.6, 0.6, 2.6], "easeOutCubic"), "0.8": k([3.2, 0.0, 3.2], "easeInQuad")}},
        "ring2": {"scale": {"0.0": k([0.1, 1, 0.1]), "0.1": k([0.1, 1, 0.1]), "0.6": k([2.4, 0.5, 2.4], "easeOutCubic"),
                            "0.8": k([2.8, 0.0, 2.8], "easeInQuad")},
                  "rotation": {"0.0": k([0, 0, 0]), "0.8": k([0, 45, 0])}},
    }))

    # --- block flash: a vertical hexagonal shield of 6 panels that pops and fades
    panels = []
    for i in range(6):
        a = 60.0 * i
        panels.append(cube([-2.3, 0, -0.25], [4.6, 4.0, 0.5], rot=[0, 0, a], pivot=[0, 0, 0]))
    flash_bones = [
        {"name": "root", "pivot": [0, 0, 0]},
        {"name": "shield", "parent": "root", "pivot": [0, 0, 0], "cubes": panels},
    ]
    wjson(os.path.join(ASSETS, "geo", "block_flash.geo.json"), geo("block_flash", flash_bones))
    wjson(os.path.join(ASSETS, "animations", "block_flash.animation.json"), anim("block_flash", 0.4, {
        "shield": {"scale": {"0.0": k([0.4, 0.4, 1]), "0.1": k([1.25, 1.25, 1], "easeOutBack"),
                             "0.2": k([1.0, 1.0, 1], "easeInOutSine"), "0.4": k([0.0, 0.0, 1], "easeInQuad")},
                   "rotation": {"0.0": k([0, 0, 0]), "0.4": k([0, 0, 30])}},
    }))

    # --- dash streak: long thin lines along Z that stretch out and thin to nothing
    lines = []
    for (x, y) in [(-5, 4), (5, 6), (-3, 12), (4, 15), (0, 20), (-6, 18), (6, 10)]:
        lines.append(cube([x - 0.25, y - 8, -8], [0.5, 0.5, 16]))
    streak_bones = [
        {"name": "root", "pivot": [0, 0, 0]},
        {"name": "lines", "parent": "root", "pivot": [0, 0, 0], "cubes": lines},
    ]
    wjson(os.path.join(ASSETS, "geo", "dash_streak.geo.json"), geo("dash_streak", streak_bones, bounds=8))
    wjson(os.path.join(ASSETS, "animations", "dash_streak.animation.json"), anim("dash_streak", 0.4, {
        "lines": {"scale": {"0.0": k([1, 1, 0.2]), "0.15": k([1, 1, 2.0], "easeOutCubic"), "0.4": k([0, 0, 2.6], "easeInQuad")}},
    }))

    # textures (uniform tint, alpha < 255 so the translucent emissive layer shows them as glowing energy)
    tex = os.path.join(ASSETS, "textures", "entity")
    os.makedirs(tex, exist_ok=True)
    for name, rgba in [("shockwave", (235, 245, 255, 190)), ("block_flash", (120, 200, 255, 170)),
                       ("dash_streak", (240, 248, 255, 160))]:
        Image.new("RGBA", (16, 16), rgba).save(os.path.join(tex, name + ".png"))


# =============================================================== particles
def make_particles():
    pdir = os.path.join(ASSETS, "textures", "particle")
    os.makedirs(pdir, exist_ok=True)
    defs = {}

    def save(img, name):
        img.save(os.path.join(pdir, name + ".png"))

    def soft_circle(size, radius, blur):
        img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        c = size / 2
        d.ellipse([c - radius, c - radius, c + radius, c + radius], fill=(255, 255, 255, 255))
        return img.filter(ImageFilter.GaussianBlur(blur)) if blur else img

    # impact_spark: 4-point star shrinking over 3 frames
    names = []
    for i, r in enumerate([7, 5, 3]):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        c = 8
        d.polygon([(c, c - r), (c + 1, c - 1), (c + r, c), (c + 1, c + 1), (c, c + r), (c - 1, c + 1), (c - r, c), (c - 1, c - 1)],
                  fill=(255, 255, 255, 255))
        n = f"impact_spark_{i}"
        save(img, n)
        names.append(n)
    defs["impact_spark"] = names

    # impact_puff: soft ring/circle growing over 4 frames
    names = []
    for i in range(4):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        d = ImageDraw.Draw(img)
        r = 3 + i * 1.5
        w = max(1, 3 - i)
        d.ellipse([8 - r, 8 - r, 8 + r, 8 + r], outline=(255, 255, 255, 255 - i * 40), width=w)
        img = img.filter(ImageFilter.GaussianBlur(0.4))
        n = f"impact_puff_{i}"
        save(img, n)
        names.append(n)
    defs["impact_puff"] = names

    # dash_trail: soft blobs
    names = []
    for i, (r, b) in enumerate([(5, 1.2), (4, 1.6)]):
        n = f"dash_trail_{i}"
        save(soft_circle(16, r, b), n)
        names.append(n)
    defs["dash_trail"] = names

    # block_spark: diamonds
    names = []
    for i, r in enumerate([6, 4, 2]):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        ImageDraw.Draw(img).polygon([(8, 8 - r), (8 + r * 0.6, 8), (8, 8 + r), (8 - r * 0.6, 8)], fill=(255, 255, 255, 255))
        n = f"block_spark_{i}"
        save(img, n)
        names.append(n)
    defs["block_spark"] = names

    # swing_streak: short motion lines
    names = []
    for i, ln in enumerate([12, 8]):
        img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
        ImageDraw.Draw(img).line([(8 - ln / 2, 8), (8 + ln / 2, 8)], fill=(255, 255, 255, 255), width=2)
        img = img.filter(ImageFilter.GaussianBlur(0.5))
        n = f"swing_streak_{i}"
        save(img, n)
        names.append(n)
    defs["swing_streak"] = names

    for p, tex in defs.items():
        wjson(os.path.join(ASSETS, "particles", p + ".json"), {"textures": [f"bgcombat:{t}" for t in tex]})


# =============================================================== icon
def make_icon():
    size = 128
    img = Image.new("RGBA", (size, size), (24, 26, 34, 255))
    d = ImageDraw.Draw(img)
    c = size / 2
    pts = []
    for i in range(16):
        r = 54 if i % 2 == 0 else 24
        a = math.pi * 2 * i / 16 - math.pi / 2
        pts.append((c + r * math.cos(a), c + r * math.sin(a)))
    glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(glow).polygon(pts, fill=(255, 190, 60, 255))
    img.alpha_composite(glow.filter(ImageFilter.GaussianBlur(6)))
    d.polygon(pts, fill=(255, 225, 120, 255))
    # fist: rounded block with knuckle lines
    d.rounded_rectangle([40, 44, 88, 84], radius=10, fill=(250, 250, 250, 255), outline=(30, 30, 40, 255), width=3)
    for x in (52, 64, 76):
        d.line([(x, 46), (x, 62)], fill=(30, 30, 40, 255), width=3)
    d.rounded_rectangle([36, 64, 56, 86], radius=6, fill=(250, 250, 250, 255), outline=(30, 30, 40, 255), width=3)
    img.save(os.path.join(ASSETS, "icon.png"))


# =============================================================== sounds
def make_sounds():
    def ev(event, pitch=1.0, volume=1.0):
        return {"name": event, "type": "event", "pitch": pitch, "volume": volume}

    sounds = {
        "swing_light": {"subtitle": "subtitles.bgcombat.swing",
                        "sounds": [ev("minecraft:entity.player.attack.nodamage", 1.35, 0.7)]},
        "swing_heavy": {"subtitle": "subtitles.bgcombat.swing",
                        "sounds": [ev("minecraft:entity.player.attack.sweep", 0.8, 0.6)]},
        "hit_1": {"subtitle": "subtitles.bgcombat.hit", "sounds": [ev("minecraft:entity.player.attack.strong", 1.15)]},
        "hit_2": {"subtitle": "subtitles.bgcombat.hit", "sounds": [ev("minecraft:entity.player.attack.knockback", 1.05)]},
        "hit_3": {"subtitle": "subtitles.bgcombat.hit", "sounds": [ev("minecraft:entity.player.attack.strong", 0.9)]},
        "hit_finisher": {"subtitle": "subtitles.bgcombat.finisher",
                         "sounds": [ev("minecraft:entity.iron_golem.attack", 0.85), ev("minecraft:entity.player.attack.knockback", 0.6)]},
        "dash": {"subtitle": "subtitles.bgcombat.dash", "sounds": [ev("minecraft:entity.player.attack.sweep", 1.8, 0.45)]},
        "block_hit": {"subtitle": "subtitles.bgcombat.block", "sounds": [ev("minecraft:item.shield.block", 1.2, 0.9)]},
        "guard_break": {"subtitle": "subtitles.bgcombat.guard_break", "sounds": [ev("minecraft:item.shield.break", 0.9)]},
        "land_heavy": {"subtitle": "subtitles.bgcombat.land", "sounds": [ev("minecraft:entity.player.big_fall", 0.8)]},
    }
    wjson(os.path.join(ASSETS, "sounds.json"), sounds)


# =============================================================== lang
def make_lang():
    en = {
        "key.categories.bgcombat": "Battlegrounds Combat",
        "key.bgcombat.dash": "Dash",
        "key.bgcombat.block": "Block",
        "key.bgcombat.toggle_combat": "Toggle Combat Mode",
        "message.bgcombat.combat_on": "Combat mode: ON",
        "message.bgcombat.combat_off": "Combat mode: OFF",
        "entity.bgcombat.shockwave": "Shockwave",
        "entity.bgcombat.block_flash": "Block Flash",
        "entity.bgcombat.dash_streak": "Dash Streak",
        "death.attack.bgcombat.punch": "%1$s was beaten up by %2$s",
        "death.attack.bgcombat.punch.item": "%1$s was beaten up by %2$s using %3$s",
        "death.attack.bgcombat.punch.player": "%1$s was beaten up while fighting %2$s",
        "subtitles.bgcombat.swing": "Punch swings",
        "subtitles.bgcombat.hit": "Punch lands",
        "subtitles.bgcombat.finisher": "Heavy blow lands",
        "subtitles.bgcombat.dash": "Dash",
        "subtitles.bgcombat.block": "Attack blocked",
        "subtitles.bgcombat.guard_break": "Guard broken",
        "subtitles.bgcombat.land": "Heavy landing",
    }
    it = {
        "key.categories.bgcombat": "Battlegrounds Combat",
        "key.bgcombat.dash": "Scatto (dash)",
        "key.bgcombat.block": "Parata",
        "key.bgcombat.toggle_combat": "Attiva/disattiva modalità combattimento",
        "message.bgcombat.combat_on": "Modalità combattimento: ATTIVA",
        "message.bgcombat.combat_off": "Modalità combattimento: DISATTIVATA",
        "entity.bgcombat.shockwave": "Onda d'urto",
        "entity.bgcombat.block_flash": "Lampo di parata",
        "entity.bgcombat.dash_streak": "Scia dello scatto",
        "death.attack.bgcombat.punch": "%1$s è stato pestato da %2$s",
        "death.attack.bgcombat.punch.item": "%1$s è stato pestato da %2$s usando %3$s",
        "death.attack.bgcombat.punch.player": "%1$s è stato pestato combattendo contro %2$s",
        "subtitles.bgcombat.swing": "Pugno a vuoto",
        "subtitles.bgcombat.hit": "Pugno a segno",
        "subtitles.bgcombat.finisher": "Colpo pesante",
        "subtitles.bgcombat.dash": "Scatto",
        "subtitles.bgcombat.block": "Attacco parato",
        "subtitles.bgcombat.guard_break": "Guardia rotta",
        "subtitles.bgcombat.land": "Atterraggio pesante",
    }
    wjson(os.path.join(ASSETS, "lang", "en_us.json"), en)
    wjson(os.path.join(ASSETS, "lang", "it_it.json"), it)


# =============================================================== data
def make_data():
    wjson(os.path.join(DATA, "bgcombat", "damage_type", "punch.json"),
          {"message_id": "bgcombat.punch", "exhaustion": 0.1, "scaling": "when_caused_by_living_non_player"})
    # vanilla must not add its own knockback on top of ours
    wjson(os.path.join(DATA, "minecraft", "tags", "damage_type", "no_knockback.json"),
          {"replace": False, "values": ["bgcombat:punch"]})


if __name__ == "__main__":
    make_vfx()
    make_particles()
    make_icon()
    make_sounds()
    make_lang()
    make_data()
    print("assets generated")
