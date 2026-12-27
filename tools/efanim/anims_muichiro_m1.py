"""0.173: Muichiro's four M1s with the katana, after the user's "Video Project 30.mp4" (30 frames a second: 1.5 frames a tick), and whoever they land on (combat/AkazaM1.java: M_...):
  mu_m1_1  out of the scabbard at his left hip, over his head and down across him to the left, into the ground (5; frames 3-13);
  mu_m1_2  the user's own in place of the kick of the video: level, from left to right, never touching the ground (4);
  mu_m1_3  level at the height of the head from right to left (3), down from the right into the ground (6), up along the ground from behind him, over his head (11; frames 26-50);
  mu_m1_4  low, a knee up, a leap, and one great turn of the blade: over, down, along the ground and back behind him, the arm held high (7; frames 52-96).
Each begins where the chain leaves the one before; left alone, he puts the katana back into its scabbard at the end of each.
Written as Igris' (anims_igris_m1.Cut): the way of the sword; hip = [(tick, how much it is in the scabbard, how far out of it along itself, blocks)].
The way of the blade goes to skins/muichiro_blade.json too (tools/muichirom1.py --write): the game lays the trails and the cuts in the ground along it."""
import json, math, os
import numpy as np
from author import Pose, J, Clip, local_matrices
from anims_igris_m1 import Cut, body, V, edge, s
from anims_m1 import RELAXED
from anims_gojo import reel

GRIP = 2.4 / 16  # from the guard to the middle of the right fist
IDLE = RELAXED().merged(Pose(Arm_R=J(pitch=6, yaw=0, roll=-6), Hand_R=J(flex=14, yaw=0), Arm_L=J(pitch=6, yaw=0, roll=6), Hand_L=J(flex=14, yaw=0)))
R_ = lambda *a: np.array(a, float)
HIP = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/bgblades/skins/muichiro_cloth.json")))["hip"]


class Blade(Cut):
    BEHIND = 3.7 / 16

    def __init__(self, name, length, keys, sword, hip=((0, 0, 0),)):
        super().__init__(name, length, keys, sword); self.hip = [(s(t), k, o) for t, k, o in hip]

    def place(self, rig, g, mid, fist, m, t):
        T = [h[0] for h in self.hip]; k, out = (np.interp(t, T, [h[i] for h in self.hip]) for i in (1, 2)); k = k * k * (3 - 2 * k)
        if k <= 0: return fist, m
        H = np.array(HIP).reshape(3, 4); C = np.array([[1, 0, 0], [0, 0, -1], [0, 1, 0]], float)  # (the game's space -> the space of the clips)
        root = g["Root"] @ rig.bind_inv["Root"]; b = root[:3, :3] @ C @ H[:, :3]  # its own x, y (edge down: -y), z (towards the hilt)
        at = root[:3, :3] @ (C @ H[:, 3] / 16) + root[:3, 3] + b[:, 2] * (GRIP + out) - mid
        d, z = -b[:, 2], b[:, 1]; n = np.column_stack([np.cross(d, z), d, z])
        from rig import _quat_from_mat, _mat_from_quat
        p, q = _quat_from_mat(m), _quat_from_mat(n); q = -q if p @ q < 0 else q; r = p * (1 - k) + q * k
        return fist * (1 - k) + at * k, _mat_from_quat(r / np.linalg.norm(r))

    def way(self, rig, t):
        """Fist and point of the blade at tick t, feet at the origin: to his right, up, ahead (blocks)."""
        g = rig.fk(local_matrices(rig, self.pose_at(s(t)))); h = g["Hand_R"] @ rig.bind_inv["Hand_R"]; f = (h @ np.array([4.95 / 16, 0, 12.55 / 16, 1]))[:3]
        d = (g["Tool_R"] @ rig.bind_inv["Tool_R"])[:3, :3] @ np.array([0, 1, 0]); p = f + d * (30 / 16 + GRIP)
        return [round(float(x), 4) for v in (f, p) for x in (v[0], v[2], v[1])]


D = lambda *a: V(*a)
e = lambda n, a: edge(V(*n), V(*a))

# where each leaves him
END1 = body(14, 36, 26, side=-6, look=-26, front=(66, 62), back=(-40, 22), left=(-24, 10, 40, 50), arm=(50, 30, 10, 50), pos=(0, .10, 0))
S_END1 = (R_(-.14, .40, -.42), D(-.52, -.80, .10), D(-.8, .5, -.2))
END2 = body(-30, 10, -44, side=3, look=62, front=(-34, 26), back=(56, 58), left=(84, 8, 14, 12), arm=(10, -50, -60, 40), pos=(0, .04, 0))
S_END2 = (R_(.40, -.42, .02), D(.30, -.92, .10), D(.92, .30, 0))
END3 = body(30, 2, 26, look=-44, front=(38, 34), back=(-28, 20), left=(140, 0, 0, 50), arm=(140, 0, 0, 50), pos=(0, .03, 0))
S_END3 = (R_(-.02, .30, .42), D(.02, -.42, .90), D(0, .90, .42))


def _away(t, end, sword, last=IDLE):
    """From tick t on, if nothing follows: the katana comes round to the scabbard, slides in, the hand lets go: (keys, sword, hip, length)."""
    near = body(-14, 24, 64, side=-4, look=-40, front=(22, 26), back=(-14, 22), left=(16, -10, 10, 50), arm=(60, 60, 0, 90), pos=(0, 0, 0))
    keys = [(t, end, None), (t + 4, near, None), (t + 9, near, None), (t + 14, last, None)]
    sw = [(t, *sword, 0), (t + 2.5, R_(.10, .52, -.20), D(-.3, .7, .5), D(-.3, .5, -.8), 0), (t + 5, R_(-.30, .50, -.42), D(-.1, -.95, -.28), D(0, -.28, .95), 0), (t + 14, R_(-.30, .50, -.42), D(-.1, -.95, -.28), D(0, -.28, .95), 0)]
    return keys, sw, [(t + 2, 0, .55), (t + 5, 1, .55), (t + 9, 1, 0), (t + 14, 1, 0)], t + 14


def _loose(c, t):
    """After tick t the right arm leaves the hilt and hangs again (the katana stays in its scabbard)."""
    c.free = s(t); return c


class Kata(Blade):
    free = 1e9

    def bind_ground(self, rig):
        super().bind_ground(rig)
        for i, p in enumerate(self.frames):  # the hand lets go: over to the pose as it is written
            k = (i / 60 - self.free) / s(5)
            if k <= 0: continue
            k = min(1, k); k = k * k * (3 - 2 * k); q = super(Cut, self).pose_at(i / 60)
            for j in ("Arm_R", "Hand_R"):
                for c in set(p[j]) | set(q.get(j, {})):
                    if c != "pos": p[j][c] = p[j].get(c, 0) * (1 - k) + q.get(j, {}).get(c, 0) * k
            p["Tool_R"] = J(pitch=p["Tool_R"]["pitch"] * (1 - k), yaw=p["Tool_R"]["yaw"] * (1 - k), roll=p["Tool_R"]["roll"] * (1 - k))


def _clip(name, keys, sword, t, end, last, hip=()):
    k, sw, h, n = _away(t, end, last); return _loose(Kata(name, n, keys + k, sword + sw, list(hip) + h), t + 9)


def mu_m1_1():
    draw = body(-20, 24, 64, side=-4, look=-34, front=(34, 40), back=(-22, 26), left=(10, -20, 10, 60), arm=(60, 60, 0, 90), pos=(0, .02, 0))
    out = body(-8, 6, 6, look=0, front=(44, 46), back=(-26, 22), left=(20, -10, 20, 60), arm=(120, 10, 0, 60), pos=(0, .02, 0))
    load = body(-10, 4, -8, side=4, look=14, front=(56, 46), back=(-32, 20), left=(90, -20, 10, 70), arm=(150, 0, 0, 50), pos=(0, .04, 0))
    hit = body(6, 34, 10, side=-5, look=-10, front=(66, 60), back=(-40, 20), left=(0, 10, 34, 50), arm=(80, 10, 0, 20), pos=(0, .10, 0))
    n = (.90, .12, .35)
    S = [(0, R_(-.30, .50, -.42), D(-.1, -.95, -.28), D(0, -.28, .95), 0), (1.2, R_(-.30, .50, -.42), D(-.1, -.95, -.28), D(0, -.28, .95), 0), (2.2, R_(.10, .56, .02), D(-.55, -.60, -.30), D(-.3, -.3, .9), 0),
         (3.2, R_(.22, .30, .46), D(.16, -.95, .22), D(.1, .22, .95), 0), (4.0, R_(.20, .30, .46), D(.14, -.50, .84), D(0, .84, .5), 0), (4.5, R_(.16, .44, .22), D(.06, .62, .78), D(0, .78, -.62), 0), (4.9, R_(.10, .52, -.04), D(-.06, .97, -.12), D(-.1, -.2, -1), 0),
         (5.3, R_(.0, .48, -.28), D(-.28, .50, -.82), D(-.5, -.7, -.3), 0), (5.8, R_(-.10, .42, -.42), D(-.60, -.30, -.70), D(-.6, -.4, .6), 0), (6.6, *S_END1, 0)]
    return _clip("mu_m1_1", [(0, IDLE, None), (.6, draw, None), (1.7, draw, None), (2.6, out, None), (4.0, load, None), (5, hit, None), (6.2, END1, None)], S, 11, END1, S_END1, [(0, 1, 0), (.7, 1, 0), (1.6, 1, .7), (2.2, 0, .8)])


def mu_m1_2():
    load = body(24, 26, 38, side=-4, look=-50, front=(54, 58), back=(-36, 26), left=(-10, 10, 30, 60), arm=(50, 40, 10, 60), pos=(0, .08, 0))
    hit = body(-6, 18, -4, look=6, front=(20, 40), back=(10, 44), left=(40, 10, 40, 50), arm=(80, 10, -10, 20), pos=(0, .08, 0))
    n = V(0, 0, -1); h = lambda a: edge(n, V(*a))
    S = [(0, *S_END1, 0), (1.6, R_(-.24, .34, -.14), D(-.62, -.78, 0), D(-.78, .62, 0), 0), (2.3, R_(-.24, .34, -.12), D(-.70, -.70, 0), D(-.7, .7, 0), 0), (3.2, R_(-.10, .48, -.12), D(-.86, .50, -.02), D(.5, .86, 0), 0),
         (4.0, R_(.16, .54, -.12), D(.0, 1, -.02), D(1, 0, 0), 0), (4.6, R_(.42, .34, -.10), D(.80, .60, 0), D(.6, -.8, 0), 0), (5.2, R_(.52, -.02, -.06), D(.96, -.26, .02), D(-.26, -.96, 0), 0), (6.2, *S_END2[:2], D(-.92, -.30, 0), 0)]
    # (the edge leads all the way: at the end it looks back to his left)
    end = (S_END2[0], S_END2[1], D(-.92, -.30, 0))
    return _clip("mu_m1_2", [(0, END1, None), (1.6, load, None), (2.3, load, None), (4, hit, None), (6.2, END2, None)], S, 10, END2, end)


def mu_m1_3():
    a = body(26, 16, 30, look=-46, front=(48, 50), back=(-34, 26), left=(-30, 20, 60, 30), arm=(70, 20, 0, 30), pos=(0, .06, 0))
    up = body(-6, 2, -10, side=3, look=12, front=(50, 46), back=(-34, 24), left=(60, 0, 20, 70), arm=(150, 0, 0, 50), pos=(0, .04, 0))
    down = body(18, 36, 22, side=-6, look=-28, front=(64, 62), back=(-40, 22), left=(-10, 10, 36, 50), arm=(50, 30, 10, 50), pos=(0, .11, 0))
    low = body(34, 30, 34, side=-4, look=-54, front=(58, 56), back=(-38, 24), left=(20, 0, 20, 50), arm=(40, 30, 10, 40), pos=(0, .09, 0))
    rise = body(26, 14, 14, look=-34, front=(46, 42), back=(-32, 20), left=(90, 0, 10, 30), arm=(90, 0, 0, 30), pos=(0, .05, 0))
    S = [(0, S_END2[0], S_END2[1], D(-.92, -.30, 0), 0), (1.4, R_(.44, -.34, .16), D(.62, -.76, .10), D(-.76, -.62, 0), 0), (2.1, R_(.50, .0, .20), D(.96, .20, .12), D(-.2, .96, 0), 0), (3.0, R_(.22, .50, .12), D(.02, 1, -.06), D(-1, 0, 0), 0), (3.6, R_(-.12, .44, .0), D(-.80, .56, -.10), D(-.56, -.8, 0), 0),
         (4.1, R_(-.06, .38, .16), D(-.55, -.40, .60), D(-.4, .2, .9), 0), (4.8, R_(.20, .28, .46), D(.24, -.60, .76), D(0, .76, .6), 0), (5.4, R_(.18, .42, .22), D(.16, .56, .80), D(0, .8, -.56), 0), (5.9, R_(.06, .50, -.12), D(-.08, .94, -.26), D(-.1, -.26, -.94), 0), (6.4, R_(-.06, .44, -.38), D(-.44, .10, -.86), D(-.4, -.8, .1), 0), (7.0, *S_END1, 0),
         (8.8, R_(-.20, .34, -.40), D(-.36, -.92, .02), D(0, 0, -1), 0), (9.9, R_(-.20, .34, -.42), D(-.30, -.92, -.14), D(0, .14, -1), 1), (10.5, R_(-.14, .38, -.44), D(-.14, -.20, -.96), D(0, 1, -.2), 1), (11.0, R_(-.06, .52, -.24), D(-.02, .84, -.50), D(0, .5, .84), 1), (11.5, R_(-.02, .52, .14), D(.02, .78, .60), D(0, -.6, .78), 1), (12.1, R_(-.02, .40, .38), D(.02, .30, .94), D(0, -.94, .3), 1), (13.4, S_END3[0], D(.02, -.10, 1), D(0, -1, -.1), 1), (15, S_END3[0], S_END3[1], D(0, -.9, -.42), 1)]
    return _clip("mu_m1_3", [(0, END2, None), (1.4, END2.merged(Pose(Head=J(pitch=0, yaw=56))), None), (3, a, None), (3.8, a, None), (4.9, up, None), (5.9, down, None), (8.2, down, None), (9.9, low, None), (11, rise, None), (12.6, END3, None)], S, 17, END3, (S_END3[0], S_END3[1], D(0, -.9, -.42)))


def mu_m1_4():
    """0.177 (the user's request): a slanting cut, from high on his left down to low on his right."""
    low = body(-26, 26, -30, look=46, front=(-20, 66), back=(70, 78), left=(60, -20, 10, 60), arm=(30, -20, -20, 90), pos=(0, -.02, 0))
    knee = body(10, -6, 10, look=-16, front=(84, 84), back=(-8, 14), left=(120, -10, 0, 90), arm=(140, 10, 0, 90), pos=(0, .0, 0))
    leap = body(16, 6, 24, side=6, look=-32, front=(62, 40), back=(-46, 20), left=(130, 0, 0, 80), arm=(150, 0, 0, 70), pos=(0, .10, .10))
    hit = body(2, 34, 2, side=-4, look=-2, front=(80, 88), back=(-34, 52), left=(40, -10, 30, 70), arm=(70, 0, 0, 20), pos=(0, .12, 0))
    after = body(-34, 32, -40, look=62, front=(-26, 78), back=(80, 98), left=(50, -20, 10, 80), arm=(-10, -40, -40, 10), pos=(0, .04, 0))
    high = body(-40, 18, -38, side=8, look=70, front=(-58, 22), back=(80, 86), left=(40, -30, 10, 70), arm=(130, -70, -40, 6), pos=(0, .0, 0))
    b = (0, -.9, -.42)
    S = [(0, S_END3[0], S_END3[1], D(*b), 1), (1.6, R_(.26, .10, -.02), D(.55, -.10, .80), D(0, -1, 0), 1), (2.6, R_(.28, .10, -.36), D(.16, .96, -.10), D(0, -.1, -1), 1), (3.8, R_(.14, .28, .16), D(.40, -.60, .60), D(.1, .7, .7), 1), (5.2, R_(-.14, .22, .46), D(-.35, -.90, .25), D(-.1, .27, .95), 1), (6.0, R_(-.20, .30, .44), D(-.62, -.48, .62), D(-.34, .87, .34), 1),
         (6.5, R_(-.10, .43, .28), D(-.66, .36, .66), D(.25, .93, -.25), 1), (6.8, R_(.04, .51, .08), D(-.25, .93, .25), D(.66, .36, -.66), .4), (7.1, R_(.22, .48, -.14), D(.35, .87, -.35), D(.62, -.5, -.62), 0), (7.5, R_(.42, .24, -.34), D(.70, .15, -.70), D(.1, -.98, -.1), 0),
         (8.0, R_(.54, -.20, -.32), D(.62, -.55, -.56), D(-.4, -.82, .36), 0), (8.6, R_(.52, -.38, -.20), D(.36, -.73, -.58), D(-.2, -.65, .7), 0),
         (10.2, R_(.50, -.40, -.18), D(.16, -.70, -.68), D(0, -.7, .7), 0), (12.2, R_(.50, -.40, .16), D(.20, -.98, .16), D(0, .16, .98), 0), (14, R_(.36, -.32, .54), D(.20, -.80, .56), D(0, .56, .8), 0)]
    end = (R_(.36, -.32, .56), D(.20, -.78, .60), D(0, .6, .78))
    return _clip("mu_m1_4", [(0, END3, None), (2.6, low, None), (4.0, knee, None), (5.6, leap, None), (7, hit, None), (8.2, after, None), (10.2, after, None), (14, high, None)], S + [(16, *end, 0)], 24, high, end)


# ---------------------------------------------------------------- whoever they land on
def _hit(name, length, keys, last=None):
    return Clip(name, s(length), [(s(t), p, q) for t, p, q in keys] + [(s(length), last or reel(0, knees=.35, arms=(52, 14, 100), step=14), "slow")])


def mu_m1_v1():
    """Cut from the shoulder down: bent over low, a knee giving way."""
    return _hit("mu_m1_v1", 18, [(0, reel(-4, head=0, knees=.4, arms=(44, 20, 70), step=12), None), (.7, reel(-40, turn=-22, side=22, head=-24, look=-20, knees=.85, arms=(22, 42, 30), step=22), "snap"),
                                 (3, reel(-46, turn=-28, side=26, head=-26, look=-16, knees=1.0, arms=(14, 48, 24), step=26), None), (9, reel(-34, turn=-18, side=12, head=-10, look=-8, knees=.8, arms=(28, 34, 50), step=22), None)])


def mu_m1_v2():
    """Cut across from its right side: folded over the blade and turned to its left."""
    return _hit("mu_m1_v2", 18, [(0, reel(-34, turn=-18, side=12, head=-8, knees=.7, arms=(30, 32, 50), step=18), None), (.7, reel(-32, turn=36, side=-30, head=-12, look=28, knees=.6, arms=(54, 42, 16), step=20), "snap"),
                                 (3, reel(-26, turn=46, side=-34, head=-6, look=32, knees=.7, arms=(42, 52, 20), step=24), None), (9, reel(-30, turn=22, side=-12, head=-8, look=10, knees=.8, arms=(40, 30, 60), step=20), None)])


def mu_m1_v3():
    """Three blows (at 1.7, 4.3, 9.7 of this clip; 0.176: as his blade gets there): the head thrown to its right, struck upright and arched back, then lifted by the cut from below, reeling away bent backwards."""
    return _hit("mu_m1_v3", 26, [(0, reel(-24, turn=14, head=-6, knees=.7, arms=(40, 26, 60), step=16), None), (.7, reel(-30, turn=-34, side=30, head=-10, look=-30, knees=.7, arms=(40, 44, 30), step=20), "snap"), (4.2, reel(-24, turn=-30, side=24, head=-6, look=-20, knees=.65, arms=(34, 46, 30), step=20), None),
                                 (4.65, reel(10, turn=-20, side=16, head=22, look=-14, knees=.5, arms=(24, 56, 30), step=24), "snap"), (7.4, reel(-14, turn=-16, side=10, head=0, look=-6, knees=.7, arms=(26, 44, 40), step=22), None), (9.6, reel(-20, turn=-10, side=6, head=-8, knees=.8, arms=(30, 36, 50), step=20), None),
                                 (10.05, reel(18, side=-4, head=30, knees=.3, arms=(60, 60, 20), step=20), "snap"), (12, reel(26, turn=6, head=30, knees=.4, arms=(40, 56, 30), step=30), None), (19, reel(16, turn=4, head=16, knees=.4, arms=(34, 40, 50), step=24), None)])


def mu_m1_v4():
    """The great cut: held in it for the moment the video holds, then (0.174, the user's wish) thrown off backwards through the air (AkazaM1.U_FLING, 3 ticks after the blow);
    the fall is Epic Fight's / KNOCKDOWN_FALL where it lands."""
    fold = reel(-32, turn=20, side=-26, head=-26, knees=.8, arms=(28, 56, 16), step=22)
    out = reel(-46, turn=-8, side=4, head=-24, knees=.3, arms=(84, 26, 10), step=6).merged(Pose(Thigh_R=J(pitch=62, roll=-8), Leg_R=J(flex=22), Thigh_L=J(pitch=50, roll=8), Leg_L=J(flex=34)))
    air = out.merged(Pose(Root=dict(out["Root"], pitch=32, lift=.13)))
    back = reel(12, head=14, knees=.2, arms=(100, 52, 20), step=4).merged(Pose(Root=J(pitch=74, lift=.10), Thigh_R=J(pitch=24, roll=-10), Leg_R=J(flex=48), Thigh_L=J(pitch=40, roll=10), Leg_L=J(flex=28)))
    return Clip("mu_m1_v4", s(27), [(s(t), p, e) for t, p, e in [(0, reel(14, head=12, knees=.4, arms=(34, 40, 50), step=22), None), (.7, reel(-26, turn=16, side=-22, head=-24, knees=.75, arms=(30, 54, 16), step=22), "snap"), (3.5, fold, None),
                                    (4.9, out, "snap"), (6.3, air, None), (8.9, back, None), (27, back, None)]])


# ---------------------------------------------------------------- 0.174: the end of the forward dash, the parry
DASH_IN = 22  # when the katana begins to go home after the cut of the dash


def mu_dash_slash():
    """0.175, after the user's video of The Hinokami Chronicles 2 (60 frames a second; tick = 1.3 + frame / 3): the dash has reached somebody: he throws himself at them, flat in the air,
    the blade over his left shoulder (frames 0-5), one great level turn of it (the blow: 4, frame 8), goes on through (0.176, the user's wish: the video's
    stop of 6 ticks, the two locked together, is not to be), the arm whips up behind him and he stays low in the lunge (7.7-22)."""
    fly = lambda pitch, lift, **k: (lambda b: b.merged(Pose(Root=dict(b["Root"], pitch=pitch, lift=lift))))(body(**k))
    draw = fly(-34, .10, yaw=16, lean=14, turn=60, side=-4, look=-50, front=(30, 50), back=(-20, 40), left=(10, -20, 10, 60), arm=(60, 60, 0, 90))
    dive = fly(-64, .34, yaw=30, lean=0, turn=40, side=0, look=-20, front=(8, 46), back=(-14, 22), left=(130, -20, 0, 70), arm=(130, 40, 0, 70)).merged(Pose(Head=J(pitch=40, yaw=-20)))
    land = fly(-26, .06, yaw=24, lean=16, turn=36, side=-4, look=-44, front=(70, 74), back=(-34, 16), left=(110, -20, 0, 90), arm=(110, 40, 0, 90))
    hit = body(2, 44, 6, side=-2, look=-6, front=(70, 64), back=(-48, 12), left=(40, -10, 20, 80), arm=(80, 10, -10, 20), pos=(0, .14, 0))
    sunk = body(-4, 48, -2, side=0, look=2, front=(74, 70), back=(-50, 12), left=(36, -10, 20, 86), arm=(80, 10, -10, 20), pos=(0, .15, 0))
    end = body(-20, 50, -34, side=2, look=46, front=(76, 78), back=(-52, 12), left=(44, -30, 0, 96), arm=(-40, -50, -50, 6), pos=(0, .08, 0))
    end = end.merged(Pose(Root=dict(end["Root"], pitch=-20)))
    h = R_(-.30, .50, -.42), D(-.1, -.95, -.28), D(0, -.28, .95)
    over = R_(-.30, .30, .30), D(-.50, -.62, .30), D(-.4, .1, .9)
    last = (R_(.46, -.46, .20), D(.30, -.93, .16), D(.93, .30, 0))
    S = [(0, *h, 0), (.7, *h, 0), (1.6, R_(-.24, .44, .10), D(-.80, -.40, .10), D(-.3, .4, .8), .6), (2.4, *over, 1), (3.0, R_(-.28, .36, .22), D(-.80, -.45, .34), D(-.4, .8, .2), 1), (3.5, R_(-.16, .52, .02), D(-.92, .36, .10), D(.36, .92, 0), .6),
         (4.0, R_(.08, .58, -.12), D(-.05, .99, -.04), D(.99, .05, 0), 0), (4.5, R_(.26, .52, -.18), D(.52, .84, -.12), D(.84, -.52, 0), 0), (6.0, R_(.30, .48, -.20), D(.62, .77, -.12), D(.77, -.62, 0), 0), (6.8, R_(.54, .08, -.10), D(.96, -.25, -.02), D(-.25, -.96, 0), 0), (7.7, *last[:2], D(-.93, -.30, 0), 0)]
    return _clip("mu_dash_slash", [(0, draw, None), (.8, draw, None), (1.9, dive, None), (2.5, dive, None), (3.2, land, None), (4.1, hit, None), (6.0, sunk, None), (7.7, end, None), (20, end, None)], S, DASH_IN, end, (last[0], last[1], D(-.93, -.30, 0)), [(0, 1, 0), (.2, 1, 0), (.9, 1, .7), (1.4, 0, .8)])


def mu_dash_v():
    """Whoever he lands on: folded over the blade (its tick 1.6) and at once (0.176: no stop, the user's wish) flung back upright, bent backwards and turned away (frames 30-60), at last doubled up over the wound (76-)."""
    fold = reel(-44, turn=10, head=-30, knees=.55, arms=(70, 30, 30), step=20); flung = reel(24, turn=-46, side=-8, head=22, look=-14, knees=.35, arms=(46, 60, 20), step=34)
    return _hit("mu_dash_v", 30, [(0, reel(-8, head=-4, knees=.4, arms=(44, 24, 60), step=14), None), (.6, fold, "snap"), (2.0, reel(-48, turn=12, head=-32, knees=.6, arms=(64, 32, 30), step=22), None), (3.3, reel(2, turn=-24, side=-4, head=8, knees=.4, arms=(120, 50, 40), step=22), None),
                                  (5.0, flung, None), (11, reel(14, turn=-36, side=-6, head=16, look=-10, knees=.45, arms=(40, 44, 40), step=30), None), (17, reel(-34, turn=-10, head=-14, knees=.8, arms=(40, 30, 80), step=26), None), (22, reel(-36, turn=-8, head=-12, knees=.85, arms=(40, 30, 84), step=26), None)])


# the user's third picture (0.174; the two before it were given up by the user): upright, feet wide apart, the right one ahead, both fists on the hilt before the belly, the right one above,
# elbows out, the blade up across him past his left shoulder
def _guard(push=0.0, breath=0.0):
    p = body(-4 - 4 * push, 2 - 12 * push + breath, 4, side=0, look=0, front=(30 - 4 * push, 34 + 14 * push), back=(-12 - 8 * push, 26 + 12 * push), left=(40, 0, 10, 80), arm=(40, 0, 0, 80), pos=(0, -.09 * push, 0))
    return p.merged(Pose(Thigh_R=dict(p["Thigh_R"], roll=-15, yaw=0), Thigh_L=dict(p["Thigh_L"], roll=17, yaw=0)))


def _sword(push=0.0, breath=0.0):
    return R_(-.06, .37 - .11 * push, -.25 + .01 * breath + .05 * push), D(-.52 - .1 * push, .30 - .15 * push, .80), D(-.25, .90, -.35), 1


def mu_block_start():
    """The katana out of its scabbard and up before him in a fifth of a second."""
    h = R_(-.30, .50, -.42), D(-.1, -.95, -.28), D(0, -.28, .95)
    S = [(0, *h, 0), (.4, *h, 0), (1.5, R_(-.10, .54, -.20), D(-.86, .30, -.20), D(.2, .4, -.9), 0), (3.0, *_sword()), (4.6, *_sword())]
    return Blade("mu_block_start", 4.6, [(0, body(4, 10, 50, look=-34, front=(24, 28), back=(-14, 22), left=(40, 0, 10, 70), arm=(60, 60, 0, 90)), None), (1.0, body(6, 8, 34, look=-26, front=(24, 28), back=(-14, 22), left=(80, 0, 10, 80), arm=(80, 40, 0, 90)), None), (3.0, _guard(), None), (4.6, _guard(), None)],
                 S, [(0, 1, 0), (.3, 1, 0), (1.1, 1, .6), (1.7, 0, .8)])


def mu_block_hold():
    c = Blade("mu_block_hold", 24, [(0, _guard(), None), (12, _guard(.05, 1.5), None), (24, _guard(), None)], [(0, *_sword()), (12, *_sword(.05, 1)), (24, *_sword())])
    c.loop = True; return c


def mu_block_impact():
    """A blow taken on the blade: driven back into his arms, the knees give, up again."""
    return Blade("mu_block_impact", 7, [(0, _guard(), None), (1.2, _guard(1), None), (3.4, _guard(.6), None), (7, _guard(), None)], [(0, *_sword()), (1.2, *_sword(1)), (3.4, *_sword(.6)), (7, *_sword())])


M1S = [mu_m1_1, mu_m1_2, mu_m1_3, mu_m1_4, mu_m1_v1, mu_m1_v2, mu_m1_v3, mu_m1_v4, mu_dash_slash, mu_block_start, mu_block_hold, mu_block_impact, mu_dash_v]
#: those with the katana, as client/MuichiroBlade.java has them (CLIPS): how many ticks of their way it needs
WAYS = [(mu_m1_1, 17), (mu_m1_2, 17), (mu_m1_3, 17), (mu_m1_4, 17), (mu_dash_slash, 36), (mu_block_start, 4.6), (mu_block_hold, 24), (mu_block_impact, 7)]
