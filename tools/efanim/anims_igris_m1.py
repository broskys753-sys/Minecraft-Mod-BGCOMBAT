"""0.147: Igris' four M1s with the greatsword, and whoever each of them lands on (combat/AkazaM1.java: I_...; ticks of 1/20 s):
  ig_m1_1  down from his right shoulder to his left hip, the weight coming onto the right leg (5);
  ig_m1_2  out of where that one ended, level, from left to right (4);
  ig_m1_3  (0.149) up over his right shoulder and down across him to the lower left, deeper than the first (5);
  ig_m1_4  both hands on the handle, down in front of him (9), the point in the ground.
Each clip begins in the pose in which the chain leaves the one before (HOLDS).

A cut is written as the way of the SWORD: where the fist is (from the middle of the shoulders, blocks: right, ahead, up), where the blade points and which way
its great hook looks. The arms are worked out from it on every frame (the left one too while it holds the handle), so the two hands never leave the sword."""
import math
import numpy as np
from author import Pose, J, Clip, local_matrices
from anims_igris import _turn, igris_idle
from anims_gojo import reel, _pose, _arm

s = lambda t: t / 20.0
GRIP_R, GRIP_L = (np.array([k * 4.95 / 16, 0, 12.55 / 16, 1]) for k in (1, -1))
LEFT = 4.6 / 16   # how far behind the right fist the left one holds
MID = np.array([0, 0, 1.40, 1])
V = lambda *a: np.array(a, float) / np.linalg.norm(a)


def edge(n, d, k=1):
    """Which way the hook looks: with the motion (k = 1) or behind it (-1), the blade turning about n."""
    v = np.cross(n, d); return k * v / np.linalg.norm(v)


def _quat(m):
    from rig import _quat_from_mat
    return _quat_from_mat(m)


class Cut(Clip):
    """sword = [(tick, fist, way, hook, how much the left hand holds)]"""
    BEHIND = LEFT  # (anims_muichiro_m1.py: another sword)
    def __init__(self, name, length, keys, sword):
        super().__init__(name, s(length), [(s(t), p, e) for t, p, e in keys])
        self.settles = False
        self.T = [s(k[0]) for k in sword]; q = []; self.sword = []
        for _, f, d, h, w in sword:
            d = V(*d); z = -np.array(h, float); z = z - d * (z @ d); z /= np.linalg.norm(z)
            a = _quat(np.column_stack([np.cross(d, z), d, z]))
            if q and a @ q[-1] < 0: a = -a
            q.append(a); self.sword.append(np.concatenate([f, a, [w]]))
        self.sword = np.array(self.sword)

    def at(self, t):
        T, Y = self.T, self.sword; t = min(max(t, T[0]), T[-1]); i = min(max(j for j in range(len(T)) if T[j] <= t), len(T) - 2); h = T[i + 1] - T[i]; u = (t - T[i]) / h

        def m(j):  # (no overshoot where the way turns back; a fast stretch beside a slow one does not drag it along)
            if j in (0, len(T) - 1): return 0 * Y[0]
            a, b = (Y[j] - Y[j - 1]) / (T[j] - T[j - 1]), (Y[j + 1] - Y[j]) / (T[j + 1] - T[j])
            return np.where(a * b > 0, 2 * a * b / np.where(a + b == 0, 1, a + b), 0)
        y = (2 * u ** 3 - 3 * u * u + 1) * Y[i] + (u ** 3 - 2 * u * u + u) * h * m(i) + (3 * u * u - 2 * u ** 3) * Y[i + 1] + (u ** 3 - u * u) * h * m(i + 1)
        from rig import _mat_from_quat
        return y[:3], _mat_from_quat(y[3:7]), min(1, max(0, y[7]))

    def _reach(self, rig, p, side, goal, start):
        """The arm that brings that fist to goal: near the arm written in the pose."""
        A, H, g = "Arm_" + side, "Hand_" + side, GRIP_R if side == "R" else GRIP_L
        want = np.array([p[A].get(c, 0.0) for c in ("pitch", "yaw", "roll")] + [p[H].get("flex", 0.0)])
        chain = ["Root", "Torso", "Chest", "Shoulder_" + side, A, H]

        def miss(x):
            q = Pose(**{j: dict(p.get(j, {})) for j in chain}); q[A].update(pitch=x[0], yaw=x[1], roll=x[2]); q[H]["flex"] = x[3]
            L = local_matrices(rig, q); m = np.eye(4)
            for j in chain: m = m @ L[j]
            return np.concatenate([((m @ rig.bind_inv[H] @ g)[:3] - goal) * 40, (x - want) * .006])
        x = want.copy() if start is None else start.copy(); lam = 1e-3; r = miss(x)
        for _ in range(40):
            D = np.column_stack([(miss(x + .5 * np.eye(4)[i]) - r) / .5 for i in range(4)])
            step = np.linalg.solve(D.T @ D + lam * np.eye(4), -D.T @ r); y = x + np.clip(step, -25, 25); y[3] = np.clip(y[3], 0, 140); r2 = miss(y)
            if r2 @ r2 < r @ r: x, r, lam = y, r2, lam * .4
            else: lam *= 6
            if np.abs(step).max() < .02: break
        return x, float(np.linalg.norm(r[:3]) / 40)

    def place(self, rig, g, mid, fist, m, t):
        """Where the sword really is (Muichiro's comes out of its scabbard)."""
        return fist, m

    def bind_ground(self, rig):
        super().bind_ground(rig)
        self.frames, self.miss = [], [0, 0]; last = {"R": None, "L": None}; tool = None
        for i in range(int(round(self.length * 60)) + 1):
            p = super().pose_at(i / 60); fist, m, w = self.at(i / 60)
            g = rig.fk(local_matrices(rig, p)); mid = (g["Chest"] @ rig.bind_inv["Chest"] @ MID)[:3]; fist, m = self.place(rig, g, mid, fist, m, i / 60)
            for side, goal, k in (("R", mid + fist, 1), ("L", mid + fist - m[:, 1] * self.BEHIND, w)):
                if k <= 0: last[side] = None; continue
                x, off = self._reach(rig, p, side, goal, last[side]); last[side] = x
                if k > .99: self.miss[side == "L"] = max(self.miss[side == "L"], off)
                A, H = p["Arm_" + side], p["Hand_" + side]
                for c, v in zip(("pitch", "yaw", "roll"), x): A[c] = A.get(c, 0) * (1 - k) + v * k
                H["flex"] = H.get("flex", 0) * (1 - k) + x[3] * k; H["yaw"] = H.get("yaw", 0) * (1 - k)
            b = np.eye(3)
            for j in ("Root", "Torso", "Chest", "Shoulder_R", "Arm_R", "Hand_R"): b = b @ _turn(p, j)
            r = b.T @ m; d = math.degrees
            p["Tool_R"] = J(pitch=d(math.asin(max(-1, min(1, r[2, 1])))), yaw=d(math.atan2(-r[0, 1], r[1, 1])), roll=d(math.atan2(-r[2, 0], r[2, 2])))
            self.frames.append(p)

    def pose_at(self, t):
        return self.frames[min(len(self.frames) - 1, max(0, int(round(t * 60))))] if getattr(self, "frames", None) else super().pose_at(t)


# ---------------------------------------------------------------- the body
def body(yaw, lean, turn, side=0, look=None, front=(30, 40), back=(-18, 22), left=(20, 10, 30, 60), arm=(40, 0, -20, 40), pos=(0, 0, 0), spine=0.0):
    """yaw = the hips (+ = to his left), turn = the chest beyond them, lean = forward; front / back = right / left leg (thigh, knee); left, arm = the arms (pitch, yaw, roll, elbow)."""
    if look is None: look = -(yaw + turn) * .8
    return Pose(Root=J(yaw=yaw, pitch=-lean * .25, roll=side * .4, pos=pos), Torso=J(pitch=-lean * .4, yaw=turn * .4, roll=side * .3), Chest=J(pitch=-lean * .35, yaw=turn * .6, roll=side * .3), Head=J(pitch=lean * .8 - 3, yaw=look),
                Shoulder_R=J(), Shoulder_L=J(), Arm_R=J(pitch=arm[0], yaw=arm[1], roll=arm[2]), Hand_R=J(flex=arm[3], yaw=0), Arm_L=J(pitch=left[0], yaw=left[1], roll=left[2]), Hand_L=J(flex=left[3], yaw=0),
                Thigh_R=J(pitch=front[0], yaw=-6 - yaw * .5, roll=-5), Leg_R=J(flex=front[1]), Thigh_L=J(pitch=back[0], yaw=10 - yaw * .4, roll=7), Leg_L=J(flex=back[1]))


IDLE = igris_idle().keys[0][1]
IDLE = IDLE.merged(Pose(Hand_R=J(yaw=0, flex=18)))
R_ = lambda *a: np.array(a, float)
I_DIR = (math.sin(math.radians(39)) * .948, math.cos(math.radians(39)) * .948, -.319)
I_KEY = lambda t: (t, R_(.60, .04, -.50), I_DIR, (0, -.1, -1), 0)

# where each blow ends, and the next begins
END1 = body(16, 28, 20, side=-7, look=-30, front=(62, 64), back=(-36, 24), left=(-20, 10, 34, 46), arm=(50, 30, 10, 50), pos=(0, .10, 0))
S_END1 = (R_(-.08, .42, -.32), (-.90, .02, -.27), edge(V(-.5, -.5, .6), V(-.90, .02, -.27)))
END2 = body(-20, 14, -28, side=6, look=38, front=(40, 46), back=(-34, 34), left=(46, -10, 12, 70), arm=(20, -40, -50, 30), pos=(0, .06, 0))
S_END2 = (R_(.62, .10, -.14), (.90, -.42, -.04), (.42, .90, 0))
END3 = body(24, 34, 26, side=-9, look=-40, front=(72, 78), back=(-38, 34), left=(-34, 14, 40, 40), arm=(50, 34, 10, 50), pos=(0, .13, 0))
S_END3 = (R_(-.12, .40, -.28), (-.93, -.10, -.22), edge(V(-.5, -.5, .6), V(-.93, -.10, -.22)))


def ig_m1_1():
    load = body(-26, -4, -36, side=5, look=48, front=(16, 26), back=(-6, 30), left=(58, 0, 6, 56), arm=(110, -30, -50, 80), pos=(0, -.03, 0))
    hit = body(8, 26, 8, side=-5, look=-14, front=(58, 58), back=(-34, 16), left=(-4, 10, 34, 50), arm=(80, 10, 0, 20), pos=(0, .09, 0))
    n = V(*np.cross(V(.42, -.62, .66), V(.02, .98, .05)))
    d = lambda *a: V(*a)
    S = [I_KEY(0), (1.6, R_(.52, .16, -.04), d(.72, .25, .64), (.5, .5, -.7), 0), (3.1, R_(.46, -.02, .24), d(.42, -.62, .66), edge(n, d(.42, -.62, .66)), 0), (3.7, R_(.44, .02, .24), d(.42, -.48, .77), edge(n, d(.42, -.48, .77)), 0),
         (4.4, R_(.32, .34, .14), d(.26, .55, .72), edge(n, d(.26, .55, .72)), 0), (5, R_(.18, .48, -.08), d(-.02, .98, .05), edge(n, d(-.02, .98, .05)), 0), (5.6, R_(.0, .42, -.26), d(-.60, .76, -.24), edge(n, d(-.60, .76, -.24)), 0),
         (6.6, *S_END1, 0), (10, S_END1[0] + R_(-.01, -.02, -.01), (-.90, -.04, -.27), S_END1[2], 0), (15, R_(.24, .36, -.34), d(-.1, .95, -.28), (0, -.3, -1), 0), I_KEY(22)]
    return Cut("ig_m1_1", 22, [(0, IDLE, None), (3.1, load, None), (3.7, load, None), (5, hit, None), (6.6, END1, None), (10, END1, None), (22, IDLE, None)], S)


def ig_m1_2():
    load = body(24, 24, 28, side=-5, look=-42, front=(56, 62), back=(-34, 28), left=(-26, 10, 30, 50), arm=(50, 34, 10, 60), pos=(0, .08, 0))
    hit = body(0, 20, 0, look=0, front=(52, 56), back=(-34, 28), left=(20, 0, 40, 60), arm=(80, 10, -10, 20), pos=(0, .10, 0))
    n = V(0, 0, -1); e = lambda a: edge(n, V(*a), -1)
    S = [(0, *S_END1, 0), (1.5, R_(-.10, .42, -.24), (-.88, -.42, -.10), e((-.88, -.42, 0)), 0), (2.1, R_(-.10, .42, -.20), (-.95, -.28, -.05), e((-.95, -.28, 0)), 0), (3.1, R_(.02, .42, -.14), (-.68, .73, 0), e((-.68, .73, 0)), 0),
         (4, R_(.24, .50, -.12), (.02, 1, 0), e((.02, 1, 0)), 0), (4.7, R_(.46, .40, -.12), (.62, .78, 0), e((.62, .78, 0)), 0), (5.9, *S_END2, 0), (9, S_END2[0] + R_(.01, -.02, -.02), (.88, -.46, -.08), S_END2[2], 0), (14, R_(.62, .06, -.38), (.86, .42, -.25), (.1, .1, -1), 0), I_KEY(20)]
    return Cut("ig_m1_2", 20, [(0, END1, None), (1.5, load, None), (2.1, load, None), (4, hit, None), (5.9, END2, None), (9, END2, None), (20, IDLE, None)], S)


def ig_m1_3():
    load = body(-32, -10, -40, side=7, look=56, front=(26, 34), back=(-10, 36), left=(66, 0, 4, 50), arm=(120, -30, -50, 80), pos=(0, -.02, 0))
    hit = body(12, 30, 12, side=-7, look=-20, front=(68, 70), back=(-36, 22), left=(-14, 12, 36, 46), arm=(80, 10, 0, 20), pos=(0, .12, 0))
    n = V(*np.cross(V(.46, -.60, .66), V(.02, .98, .02))); d = lambda *a: V(*a); e = lambda a: edge(n, V(*a))
    S = [(0, *S_END2, 0), (1.4, R_(.62, .10, .06), d(.86, -.18, .48), (.4, .7, -.5), 0), (2.8, R_(.50, -.04, .30), d(.46, -.60, .66), e((.46, -.60, .66)), 0), (3.5, R_(.48, .0, .30), d(.45, -.46, .77), e((.45, -.46, .77)), 0),
         (4.3, R_(.34, .34, .16), d(.28, .55, .72), e((.28, .55, .72)), 0), (5, R_(.18, .50, -.10), d(-.02, .98, .02), e((-.02, .98, .02)), 0), (5.6, R_(-.02, .44, -.24), d(-.62, .75, -.20), e((-.62, .75, -.20)), 0),
         (6.6, *S_END3, 0), (10, S_END3[0] + R_(-.01, -.02, -.01), (-.92, -.15, -.22), S_END3[2], 0), (16, R_(.24, .36, -.34), d(-.1, .95, -.28), (0, -.3, -1), 0), I_KEY(22)]
    return Cut("ig_m1_3", 22, [(0, END2, None), (2.8, load, None), (3.5, load, None), (5, hit, None), (6.6, END3, None), (10, END3, None), (22, IDLE, None)], S)


def ig_m1_4():
    load = body(-6, -24, -6, look=10, front=(44, 44), back=(-22, 16), left=(150, 0, 10, 60), arm=(150, 0, -10, 60), pos=(0, -.04, 0))
    hit = body(2, 38, 0, look=0, front=(66, 66), back=(-38, 26), left=(70, -20, 0, 30), arm=(70, 14, 0, 30), pos=(0, .14, 0))
    down = body(2, 50, 0, look=0, front=(82, 92), back=(-36, 50), left=(60, -20, 0, 30), arm=(60, 14, 0, 30), pos=(0, .16, 0))
    rest = body(0, 44, 0, look=0, front=(78, 86), back=(-34, 46), left=(60, -20, 0, 30), arm=(60, 14, 0, 30), pos=(0, .15, 0))
    S = [(0, *S_END3, 0), (1.8, R_(-.06, .44, -.02), (-.70, .30, .62), (.2, -.8, .5), 0), (3.6, R_(.04, .36, .34), (-.16, -.30, .94), (0, .94, .30), 1), (5.6, R_(.06, .27, .46), (0, -.80, .60), (0, .60, .80), 1), (6.6, R_(.06, .27, .47), (0, -.74, .67), (0, .67, .74), 1),
         (7.6, R_(.06, .34, .36), (0, -.05, 1), (0, 1, 0), 1), (8.4, R_(.06, .47, .10), (0, .80, .60), (0, .6, -.8), 1), (9, R_(.06, .48, -.16), (0, .99, .02), (0, 0, -1), 1), (9.7, R_(.06, .42, -.30), (0, .96, -.26), (0, -.26, -.96), 1),
         (16, R_(.06, .42, -.30), (0, .96, -.25), (0, -.25, -.96), 1), (20, R_(.12, .44, -.30), (.05, .98, -.18), (0, -.2, -1), 1), (24, R_(.38, .32, -.36), (.35, .90, -.22), (0, -.2, -1), 0), I_KEY(31)]
    return Cut("ig_m1_4", 31, [(0, END3, None), (5.6, load, None), (6.6, load, None), (9, hit, "slow"), (10, down, None), (16, rest, None), (21, rest, None), (31, IDLE, None)], S)


# ---------------------------------------------------------------- whoever they land on
def _hit(name, length, keys):
    return Clip(name, s(length), [(s(t), p, e) for t, p, e in keys] + [(s(length), reel(0, knees=.35, arms=(52, 14, 100), step=14), "slow")])


def ig_m1_v1():
    """Struck on its left shoulder: driven down and to its right, a knee giving way."""
    return _hit("ig_m1_v1", 18, [(0, reel(-4, head=0, knees=.4, arms=(44, 20, 70), step=12), None), (.7, reel(-34, turn=-24, side=30, head=-20, look=-26, knees=.8, arms=(26, 40, 30), step=18), "snap"),
                                 (3, reel(-40, turn=-30, side=34, head=-24, look=-20, knees=.95, arms=(18, 44, 24), step=20), None), (8, reel(-24, turn=-20, side=16, head=-6, look=-8, knees=.7, arms=(32, 30, 60), step=18), None)])


def ig_m1_v2():
    """Struck in its right side: folded over the blade and carried to its left."""
    return _hit("ig_m1_v2", 18, [(0, reel(-24, turn=-20, side=14, head=-6, knees=.6, arms=(32, 30, 60), step=16), None), (.7, reel(-30, turn=38, side=-32, head=-10, look=30, knees=.55, arms=(56, 40, 16), step=18), "snap"),
                                 (3, reel(-22, turn=48, side=-36, head=-4, look=34, knees=.6, arms=(44, 50, 20), step=22), None), (8, reel(-14, turn=24, side=-14, head=0, look=12, knees=.5, arms=(36, 34, 66), step=16), None)])


def ig_m1_v3():
    """Struck through its left shoulder with the whole weight of it: folded down to its right, then reeling back step after step."""
    a = dict(arms=(24, 50, 40)); b = lambda p, r, l: p.merged(Pose(Thigh_R=J(pitch=r[0], roll=-6), Leg_R=J(flex=r[1]), Thigh_L=J(pitch=l[0], roll=6), Leg_L=J(flex=l[1])))
    return _hit("ig_m1_v3", 22, [(0, reel(-14, turn=10, head=-4, knees=.5, arms=(40, 26, 60), step=12), None), (.7, reel(-40, turn=-32, side=36, head=-26, look=-26, knees=.9, arms=(16, 46, 24), step=20), "snap"), (2.4, reel(-44, turn=-36, side=38, head=-26, look=-22, knees=1.0, arms=(12, 52, 20), step=22), None),
                                 (4.6, b(reel(-22, turn=-24, side=20, head=-6, knees=.5, **a), (34, 34), (-30, 34)), None), (7, b(reel(-6, turn=-12, side=8, head=2, knees=.45, **a), (-28, 40), (30, 24)), None), (10, b(reel(-12, turn=-4, head=-2, knees=.5, arms=(30, 34, 50)), (28, 40), (-18, 46)), None), (15, reel(-14, head=-4, knees=.5, arms=(36, 26, 70), step=16), None)])


def ig_m1_v4():
    """Beaten into the ground: folded, flat, thrown up once by the force of it, still; up again."""
    from anims_akaza_compass import _flat

    def flat(**o):
        p = _flat(**o); return p.merged(Pose(Root=dict(p["Root"], py=-.85)))
    kneel = _pose(_arm("R", 78, roll=-14, flex=16), _arm("L", 70, roll=-18, flex=22), Root=J(pitch=-72, pos=(0, -.6, -.2)), Torso=J(pitch=-2), Chest=J(pitch=6), Head=J(pitch=6), Thigh_R=J(pitch=62, roll=-8), Leg_R=J(flex=80), Thigh_L=J(pitch=74, roll=8), Leg_L=J(flex=84))
    k = [(0, reel(-14, head=-10, knees=.6, arms=(44, 30, 60), step=12), None), (.8, reel(-92, side=6, head=-46, knees=1.0, arms=(24, 56, 20), step=18), "snap"), (1.8, flat(arms=78, legs=8, spread=30), "snap"), (4.0, flat(lift=.30, head=26, arms=56, legs=-30, spread=54), None),
         (6.4, flat(arms=100, legs=4, spread=36), None), (7.6, flat(lift=.05, head=10, arms=92, legs=-8, spread=36), None), (8.8, flat(arms=98, spread=34), None), (32, flat(arms=98, spread=34), None), (37, kneel, "slow"), (42, reel(-50, head=-8, knees=.95, arms=(44, 16, 30), step=30), "slow"),
         (48, reel(0, knees=.3, arms=(40, 14, 84), step=12), "slow")]
    return Clip("ig_m1_v4", s(48), [(s(t), p, e) for t, p, e in k])


M1S = [ig_m1_1, ig_m1_2, ig_m1_3, ig_m1_4, ig_m1_v1, ig_m1_v2, ig_m1_v3, ig_m1_v4]
