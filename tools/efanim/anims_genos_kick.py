"""0.243: the second of Genos' ultimate (the user's video): Ticks = combat/GenosKickSystem = frame / 1.5; poses = genos_ik.py -> genos_poses.py (l_*).

  - ge_u2: coiled, off (GO), across on his side with the right leg first, in its head (HIT), held there in slow motion till FAST; both legs round its neck (GRIP), up with it (BLAST), over backwards
    in the air (DROP), it goes into the ground under him (SLAM); on his feet.
  - ge_u2_victim: whoever he does it to, from HIT on (its 0 = HIT). ge_u2_miss, ge_u2_down: nobody there (0.244): a long way across; down on his feet.

    python anims_genos_kick.py <biped.json>  ->  where he has to be against the one he has, tick by tick (GenosKickSystem.ON)"""
import math
import numpy as np
from author import Pose, J, Clip
from anims_akaza import s
from anims_akaza_combo import reel
from anims_gojo import IDLE, QUICK, _down
from anims_genos_m1 import _p

GO, HIT, FAST, GRIP, BLAST, TOP, DROP, SLAM, LEN = 7, 10, 31, 37, 42, 48, 56, 63, 107
GETUP, STANDS = 118, 131
TURN, STAND, EARLY = 19, 15, 4
# how far the two have turned over (degrees), by tick
# (along the arc they turn as it turns: up, then backwards; the rest of it on the way straight down)
OVER = [(BLAST, 0), (TOP, 40), (DROP - 1, 84), (DROP + 2, 128), (DROP + 5, 206), (SLAM - .6, 250), (SLAM, 270)]


def over(t):
    return float(np.interp(t, [q[0] for q in OVER], [q[1] for q in OVER]))


class _Aloft(Clip):
    """Between 'off' and 'down' the hips stay where the pose has them: no floor there."""
    off, down, blend = 0, 0, 1.2

    def bind_ground(self, rig):
        super().bind_ground(rig)
        ts, corr = self._ground
        a, b = s(self.off), s(self.down)
        g = s(self.blend)
        on = lambda t: 1 - min(1, (t - a) / g) if a < t < a + g else 0 if a < t < b - g else 1 - (b - t) / g if a < t < b else 1
        self._ground = (ts, [k * on(t) for t, k in zip(ts, corr)])


def _aloft(name, length, off, down, keys):
    c = _Aloft(name, s(length), [(s(t), _p(p) if isinstance(p, str) else p, e) for t, p, e in keys], delays=QUICK)
    c.off, c.down = off, down
    return c


def turned(p, by):
    return p.merged(Pose(Root=dict(p["Root"], pitch=p["Root"].get("pitch", 0.0) + by)))


def ge_u2():
    grip = _p("l_grip")
    k = [(0, IDLE(), None), (4.5, "l_low", None), (GO - .5, "l_low", None), (GO + 1.4, "l_fly", "snap"), (HIT - .6, "l_fly", None), (HIT + .4, "l_hit", "snap"), (FAST - 1, "l_push", "linear"), (FAST + 2.4, "l_push", None), (GRIP, grip, None), (BLAST - 1, grip, None)]
    k += [(t, turned(grip, over(t)), "linear") for t in (BLAST, TOP, 52, DROP - 1, DROP + 2, DROP + 5, SLAM - .6)]
    k += [(SLAM + .3, turned(_p("l_land"), 360), "snap"), (74, turned(_p("l_land"), 360), None), (82, turned(_p("l_stand"), 360), None), (98, turned(_p("l_stand"), 360), None), (LEN, turned(IDLE(), 360), "slow")]
    return _aloft("ge_u2", LEN, GO, SLAM + .3, k)


def ge_u2_miss():
    """0.244: begins at GO (AnimationSystem). Stretched out, head first; round TURN he draws his knees up and goes over, the leg first; so till his feet come down (GenosKickSystem stops it there).
    Never still, never from one pose to the next at once (the user: "a scatti")."""
    return _aloft("ge_u2_miss", 60, GO, 59, [(0, IDLE(), None), (4.5, "l_low", None), (GO - .5, "l_low", None), (GO + 3.5, "l_dive", None), (TURN - 4.5, turned(_p("l_dive"), 7), None), (TURN - .5, "f_tuck", None), (TURN + 3.5, "l_fly", None),
                                          (28, turned(_p("l_push"), -5), None), (34, turned(_p("l_push"), 4), None), (41, "l_push", None), (60, "l_push", None)])


def ge_u2_down():
    """Begins EARLY ticks before he is down: out of whatever pose he has (BGAnimations.flow); his feet slide, he comes to a stop over them, he stands."""
    c = _aloft("ge_u2_down", STAND + EARLY, -9, 5, [(0, "l_push", None), (5, "w_land", None), (9, turned(_p("w_land"), 3), None), (STAND + EARLY, IDLE(), None)])
    c.blend = 4
    return c


def limbs(p, leg_r=(30, 40), leg_l=(10, 50)):
    return p.merged(Pose(Thigh_R=J(pitch=leg_r[0], roll=-9), Leg_R=J(flex=leg_r[1]), Thigh_L=J(pitch=leg_l[0], roll=9), Leg_L=J(flex=leg_l[1])))


def ge_u2_victim():
    """The foot comes in its left cheek: the head goes round to its right; bent, off its feet; then on his legs, over forwards, on its back."""
    n = HIT
    k = [(0, reel(-4, head=-4, knees=.35, arms=(46, 18, 84), step=12), None),
         (.7, limbs(reel(8, turn=-20, side=20, head=8, look=-46, knees=.3, arms=(20, 40, 60), arms_l=(30, 60, 40)), (10, 30), (26, 50)), "snap"),
         (FAST - n, limbs(reel(-22, turn=-32, side=30, head=-4, look=-58, knees=.4, arms=(50, 60, 30), arms_l=(-10, 78, 40)), (-6, 40), (44, 62)), "linear"),
         (FAST + 3 - n, limbs(reel(-34, turn=-20, side=22, head=-14, look=-30, knees=.4, arms=(60, 50, 40), arms_l=(20, 70, 30)), (20, 40), (50, 50)), None)]
    hang = limbs(reel(-26, head=-18, knees=.3, arms=(44, 26, 70), arms_l=(50, 26, 60)), (18, 30), (34, 46))
    kick = [limbs(reel(-26, head=-18, knees=.3, arms=(56, 40, 60), arms_l=(40, 50, 50)), (44, 60), (4, 24)), limbs(reel(-22, head=-12, knees=.3, arms=(30, 60, 40), arms_l=(60, 44, 50)), (4, 30), (46, 66))]
    k += [(GRIP - n, hang, None), (BLAST - 1 - n, hang, None)]
    for i, t in enumerate((BLAST + .5, TOP, 52, DROP - 1, DROP + 2, DROP + 5, SLAM - .6)):
        k.append((t - n, turned(kick[i % 2], -over(t)), "linear"))
    lie = turned(_down(), -360)
    k += [(SLAM + .3 - n, lie, "snap"), (SLAM + 2.2 - n, lie.merged(Pose(Root=dict(lie["Root"], lift=.14))), None), (SLAM + 4.4 - n, lie, None), (GETUP - n, lie, None),
          (GETUP + 7 - n, turned(reel(-46, head=-10, knees=1.25, arms=(40, 20, 40), step=22), -360), None), (STANDS - n, turned(reel(0, knees=.35, arms=(52, 14, 100), step=14), -360), "slow")]
    return _aloft("ge_u2_victim", STANDS - n, 0, SLAM + .3 - n, k)


KICKS = [ge_u2, ge_u2_miss, ge_u2_down, ge_u2_victim]


def main():
    import sys
    import rig as R
    import author as A
    K = 0.94  # (how large Epic Fight draws a player)
    a, v, rg = ge_u2(), ge_u2_victim(), R.Rig(sys.argv[1])
    a.bind_ground(rg)
    v.bind_ground(rg)

    def at(clip, tick, joint, x, y, z):
        """A point at rest (pixels: x right, y up, z ahead) -> blocks: right, ahead, up, as its clip has it."""
        g = rg.fk(A.local_matrices(rg, clip.pose_at(tick / 20)))
        return (g[joint] @ rg.bind_inv[joint] @ np.array([x / 16, z / 16, y / 16, 1.0]))[:3] * K
    face = lambda p: np.array([-p[0], -p[1], p[2]])  # (it faces him)
    out = []
    for t in list(range(HIT, SLAM + 1)):
        # the foot against its left cheek; then the knees either side of its neck
        foot = at(a, t, "Leg_R", 1.9, .2, .4)
        cheek = face(at(v, t - HIT, "Head", -3.2, 27.5, 3.4))
        knees = (at(a, t, "Leg_R", 1.9, 5, 0) + at(a, t, "Leg_L", -1.9, 5, 0)) / 2
        neck = face(at(v, t - HIT, "Chest", 0, 25.6, 0))
        w = min(1, max(0, (t - FAST - 1) / (GRIP - FAST - 1)))
        w = w * w * (3 - 2 * w)
        d = (cheek - foot) * (1 - w) + (neck - knees) * w
        out.append((t, d[1], d[2], d[0]))
        if "-v" in sys.argv:
            print(t, "ahead %.2f up %.2f right %.2f" % (d[1], d[2], d[0]), "foot", foot.round(2), "cheek", cheek.round(2), "neck", neck.round(2), "his hips", at(a, t, "Root", 0, 12, 0).round(2), "its", face(at(v, t - HIT, "Root", 0, 12, 0)).round(2))
    print(", ".join("{%d, %.2f, %.2f, %.2f}" % q for q in out))


if __name__ == "__main__":
    main()
