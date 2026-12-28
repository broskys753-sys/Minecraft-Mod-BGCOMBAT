"""0.227: Genos' second ability (original; the user's five phases). Ticks = combat/GenosGrabSystem; poses = genos_ik.py -> genos_poses.py (x_*, v_*).

  - ge_s2 (0...): the right up from below (P1), the left across from his left to his right (P2), the right loaded, out (SHOT); with nobody there he comes out of it again.
  - ge_s2_pull (its 0 = SHOT): the arm goes off without him (client/fx/GenosGrabFx draws it, his own is hidden till MEET): braced; low as the thrusters light (LIGHT);
    off (OFF), slantwise up; the arm back on (MEET), it is held up, down with it (SLAM).
  - ge_s2_hit: whoever the three land on; ge_s2_held: by the throat, both hands on the arm, treading the air, till it lies on its back; up again.

    python anims_genos_grab.py <biped.json>  ->  where the throat has to be against the fist (GenosGrabSystem.HOLD)"""
from author import Pose, J, Clip
from anims_akaza import s
from anims_akaza_combo import reel
from anims_gojo import IDLE, QUICK, _down
from anims_genos_m1 import _p, _clip

P1, P2, SHOT, LEN1 = 6, 13, 27, 46
LIGHT, OFF, MEET, DIVE, SLAM, LEN2 = 12, 17, 24, 32, 38, 58  # (0.228: across in 7 ticks, not 13: the user's wish)
UP_AT, STANDS = 60, 82


def ge_s2():
    return _clip("ge_s2", LEN1, [(0, IDLE(), None), (3.4, "x_low", None), (4.4, "x_low", None), (P1, "x_up", "snap"), (7.6, "x_up2", None), (10.4, "x_lwind", None), (11.2, "x_lwind", None), (P2, "x_lhit", "snap"), (14.4, "x_lend", None),
                                 (19, "x_hold", None), (SHOT - 1.8, "x_hold", None), (SHOT, "x_grab", "snap"), (SHOT + 3, "x_grab", None), (LEN1 - 8, "x_rest", None), (LEN1, IDLE(), "slow")])


def ge_s2_pull():
    return _clip("ge_s2_pull", LEN2, [(0, "x_grab", None), (1.4, "x_grab", None), (5, "x_brace", None), (LIGHT - 2, "x_brace", None), (LIGHT + 2, "x_crouch", None), (OFF - .6, "x_crouch", None), (OFF + 1.6, "x_fly", "snap"), (MEET - 2.6, "x_fly", None),
                                      (MEET - .4, "x_meet", None), (MEET + 1.4, "x_meet", None), (MEET + 5.4, "x_lift", None), (DIVE, "x_lift", None), (DIVE + 2.4, "x_dive", None), (SLAM - .8, "x_dive", None), (SLAM, "x_slam", "snap"), (SLAM + 7, "x_slam", None),
                                      (SLAM + 13, "x_rest", None), (LEN2, IDLE(), "slow")])


def ge_s2_hit():
    """Its tick 0 = P1."""
    b, n = P2 - P1, SHOT - P1
    k = [(0, reel(-4, head=-4, knees=.35, arms=(46, 18, 84), step=12), None), (.6, reel(26, turn=6, head=58, knees=.2, arms=(6, 44, 40), step=8, lift=.05), "snap"), (3, reel(30, turn=8, head=46, knees=.25, arms=(-4, 52, 34), step=14), None), (b, reel(8, turn=4, head=20, knees=.35, arms=(14, 44, 40), step=14), None),
         # (across, from his left to his right: its head goes round to its left)
         (b + .6, reel(6, turn=40, side=-20, head=8, look=46, knees=.4, arms=(24, 40, 40), step=-10), "snap"), (b + 3.4, reel(12, turn=46, side=-26, head=6, look=40, knees=.6, arms=(50, 74, 24), arms_l=(-20, 60, 30), step=-26), None),
         (b + 7, reel(-8, turn=20, side=10, head=-10, look=12, knees=.65, arms=(20, 60, 30), arms_l=(26, 66, 26), step=-14), None), (n - 1, reel(-6, turn=4, side=-4, head=-8, knees=.6, arms=(18, 34, 40), step=10), None), (n + 12, reel(0, knees=.35, arms=(52, 14, 100), step=14), "slow")]
    return Clip("ge_s2_hit", s(n + 12), [(s(t), p, e) for t, p, e in k], delays=QUICK)


def _lies(**o):
    return _down(**o)


def ge_s2_held():
    """Its tick 0 = SHOT."""
    def v(name, **root):
        return _p(name, 0, **root)
    k = [(0, reel(-6, turn=4, side=-4, head=-8, knees=.6, arms=(18, 34, 40), step=10), None), (1.0, reel(18, head=36, knees=.3, arms=(30, 40, 40), step=8), "snap")]
    # the legs: a step every 3.4 ticks, all the way
    t, i = 3.4, 0
    while t < DIVE - .5:
        k.append((t, v(("v_o" if t < OFF + 1 else "v_b" if t < MEET + 1 else "v_o") + "12"[i % 2]), None))
        t, i = t + 3.4, i + 1
    last = v("v_o" + "12"[i % 2])
    k += [(DIVE + 2.4, last.merged(Pose(Root=dict(last["Root"], pitch=42))), None), (SLAM - .4, last.merged(Pose(Root=dict(last["Root"], pitch=74))), None),
          (SLAM + .3, _lies(), "snap"), (UP_AT, _lies(), None), (UP_AT + 9, reel(-46, head=-10, knees=1.25, arms=(40, 20, 40), step=22), None), (STANDS, reel(0, knees=.35, arms=(52, 14, 100), step=14), "slow")]
    return Clip("ge_s2_held", s(STANDS), [(s(q), p, e) for q, p, e in k], delays=QUICK)


GRAB = [ge_s2, ge_s2_pull, ge_s2_hit, ge_s2_held]


def main():
    import sys
    import numpy as np
    import rig as R
    import author as A
    K = 0.94  # (how large Epic Fight draws a player)

    def at(clip, tick, joint, point):
        """A point at rest (pixels: x right, y up, z ahead) -> blocks: right, ahead, up, as its clip has it."""
        rg = R.Rig(sys.argv[1])
        clip.bind_ground(rg)
        g = rg.fk(A.local_matrices(rg, clip.pose_at(tick / 20)))
        p = np.array([point[0] / 16, point[2] / 16, point[1] / 16, 1.0])
        return (g[joint] @ rg.bind_inv[joint] @ p)[:3] * K
    a, h, one = ge_s2_pull(), ge_s2_held(), ge_s2()
    print("fist at SHOT", at(one, SHOT, "Hand_R", (6, 11.9, 0)).round(2), "P1", at(one, P1, "Hand_R", (6, 11.9, 0)).round(2), "P2", at(one, P2, "Hand_L", (-6, 11.9, 0)).round(2))
    for t in [0, 1, 2, 3, 5, 8, 12, 17, 18, 20, 22, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 37.5, 38, 39, 44]:
        f, n, sh = at(a, t, "Hand_R", (6, 11.4, 0)), at(h, t, "Chest", (0, 23.4, 2.2)), at(a, t, "Arm_R", (6, 22, 0))
        hr, hl = at(h, t, "Hand_R", (6, 12, 0)), at(h, t, "Hand_L", (-6, 12, 0))
        # (it faces him: its ahead is his back)
        print(t, "fist", f.round(2), "shoulder", sh.round(2), "throat", n.round(2), "| ahead %.2f up %.2f right %.2f" % (f[1] + n[1], f[2] - n[2], f[0] + n[0]), "its hands", hr.round(2), hl.round(2))


if __name__ == "__main__":
    main()
