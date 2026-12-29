"""0.232: Genos' first ability, the key of his second pressed after the blast (original; the user's video for the turns and the throw). Ticks = combat/GenosHurl; poses = genos_ik.py (r_*, h_*).

  - ge_s1_hurl (his): the right drawn back, thrown out: the arm leaves without him (SHOT; client/fx/GenosHurlFx draws it, his own is hidden till MEET); low; off after it (OFF), flat over the ground; the arm on again (MEET),
    it is held up; wound up (WIND); TURNS times round to the left, faster and faster, low (SPIN-HURL); let go, on round after it.
  - ge_s1_hurled (the one it is done to; its feet towards him): on its back; by the throat from GRIP on, dragged on; held up; swung round with him, laid flat by the speed; gone: over backwards, on its back.
    Its throat is in his fist at every moment: where its hips have to be for that is worked out from his clip and kept in genos_hurl_table.py:

    python anims_genos_hurl.py <biped.json>   (again whenever one of the two clips changes)"""
from author import Pose, J, Clip
from anims_akaza import s
from anims_akaza_combo import reel
from anims_gojo import IDLE, QUICK
from anims_genos_m1 import _p, _clip, _back, mix

SHOT, GRIP, OFF, MEET, WIND, SPIN, HURL, DOWN, LEN, STANDS = 7, 12, 19, 25, 33, 36, 64, 80, 96, 121
TURNS = 4
# how far in front of him it stands from MEET to HURL (centre to centre; GenosHurl.HOLD)
HOLD = 1.15
FROM, TO = -34, 12


def turned(t):
    """How far round he is (degrees), from the wind-up to the throw: faster and faster."""
    u = min(1.0, max(0.0, (t - SPIN) / (HURL - SPIN)))
    return FROM + (360 * TURNS + TO - FROM) * (.45 * u + .55 * u ** 2.2) if t > SPIN else FROM


def fast(t):
    """How fast, 0..1."""
    return min(1.0, max(0.0, (t - SPIN) / 9))


def ge_s1_hurl():
    n = TURNS
    k = [(0, _p("z_low"), None), (4, _p("x_hold"), None), (SHOT - 1.4, _p("x_hold"), None), (SHOT, _p("x_grab"), "snap"), (SHOT + 1.6, _p("x_grab"), None), (SHOT + 5, _p("x_brace"), None), (OFF - 4, _p("x_crouch"), None), (OFF - .4, _p("x_crouch"), None),
         (OFF + 1.2, _p("z_dash"), "snap"), (MEET - 1.4, _p("z_dash"), None), (MEET + .4, _p("r_hold"), "snap"), (MEET + 4, _p("r_hold"), None), (WIND, _p("r_hold"), None), (SPIN, _p("r_wind"), None)]
    a, b = _p("r_wind"), _p("r_spin")
    a["Root"] = dict(a["Root"], yaw=0.0)
    t = SPIN + .25
    while t < HURL + .01:
        q = mix(a, b, min(1.0, (t - SPIN) / 5))
        k.append((t, q.merged(Pose(Root=dict(q["Root"], yaw=turned(t)))), "linear"))
        t += .25
    k += [(HURL + 1.4, _p("r_let", n), None), (HURL + 4, _p("r_let", n, yaw=52), None), (HURL + 14, _p("z_rest", n), None), (LEN, IDLE(360 * n), "slow")]
    return _clip("ge_s1_hurl", LEN, k)


def held(t):
    """Its body, but for where it hangs."""
    i = int(t / 3.4)
    u = t / 3.4 - i
    p = mix(_p("v_o" + "12"[i % 2]), _p("v_o" + "12"[(i + 1) % 2]), u * u * (3 - 2 * u))
    return mix(p, _p("h_flat"), fast(t) ** 1.3) if t > SPIN else p


def body(table):
    lies = _back()
    k = [(0, lies, None), (GRIP - .4, lies, None), (GRIP + .8, mix(lies, held(GRIP), .25), None), (GRIP + 2.6, mix(lies, held(GRIP + 2), .8), None)]
    t = 16.0
    while t < MEET - 2.1:
        k.append((t, held(t), None))
        t += 1.7
    for t, x, y, z, yaw in table:
        p = held(t)
        k.append((t, p.merged(Pose(Root=dict(p["Root"], yaw=p["Root"].get("yaw", 0) + yaw, px=p["Root"].get("px", 0) + x, py=p["Root"].get("py", 0) + y, lift=z))), "linear"))
    n = 360 * TURNS
    gone = reel(-30, turn=0, head=24, knees=.1, arms=(120, 44, 14), step=6).merged(Pose(Thigh_R=J(pitch=40, roll=-14), Leg_R=J(flex=20), Thigh_L=J(pitch=24, roll=16), Leg_L=J(flex=36)))
    fly = lambda t, pitch, yaw, roll, lift, e=None: (t, gone.merged(Pose(Root=J(pitch=pitch, yaw=n + yaw, roll=roll, lift=lift))), e)
    k += [fly(HURL + 2.4, -20, 10, 6, .55), fly(HURL + 6, 34, -14, -8, .30), fly(DOWN - 4, 62, 8, 5, .16), (DOWN, lies.merged(Pose(Root=dict(lies["Root"], yaw=n))), None), (DOWN + 60, lies.merged(Pose(Root=dict(lies["Root"], yaw=n))), None)]
    return Clip("ge_s1_hurled", s(DOWN + 60), [(s(t), p, e) for t, p, e in k], delays=QUICK)


def ge_s1_hurled():
    from genos_hurl_table import HELD
    return body(HELD)


HURLS = [ge_s1_hurl, ge_s1_hurled]
K = 0.94  # (how large Epic Fight draws a player)
FIST, THROAT = ("Hand_R", (6, 11.4, 0)), ("Chest", (0, 23.4, 2.2))


def main():
    import os
    import sys
    import numpy as np
    import rig as R
    import author as A
    rg = R.Rig(sys.argv[1])

    def at(clip, tick, joint, point):
        g = rg.fk(A.local_matrices(rg, clip.pose_at(tick / 20)))
        return (g[joint] @ rg.bind_inv[joint] @ np.array([point[0] / 16, point[2] / 16, point[1] / 16, 1.0]))[:3]
    his = ge_s1_hurl()
    his.bind_ground(rg)
    times = [MEET - 2 + i * .25 for i in range(int((HURL - MEET + 2) * 4) + 1)]
    # which way his fist points, + = to his left, running on
    way, last = [], 0.0
    for t in times:
        f = at(his, max(t, MEET + .4), *FIST)
        a = float(np.degrees(np.arctan2(-f[0], f[1])))
        while a < last - 180:
            a += 360
        while a > last + 180:
            a -= 360
        way.append(a)
        last = a
    first = body([(t, 0.0, 0.0, 1e-6, a) for t, a in zip(times, way)])
    first.bind_ground(rg)
    table = []
    for t, a in zip(times, way):
        f, h = at(his, max(t, MEET + .4), *FIST), at(first, t, *THROAT)
        w = min(1.0, max(0.0, (t - MEET + 2) / 2))
        want = np.array([-f[0], HOLD / K - f[1], f[2]])  # (it faces him)
        d = (want - h) * w
        table.append((round(t, 3), round(float(d[0]), 4), round(float(d[1]), 4), round(max(1e-3, float(d[2])), 4), round(a * w, 2)))
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "genos_hurl_table.py"), "w", newline="\n") as o:
        o.write('"""Written by anims_genos_hurl.py: do not edit. {tick, hips to the side, ahead, up, turned by}"""\nHELD = [\n' + "".join("    %r,\n" % (q,) for q in table) + "]\n")
    it = body(table)
    it.bind_ground(rg)
    worst = 0.0
    for t in [x / 3 for x in range(3 * MEET, 3 * HURL + 1)]:
        f, h = at(his, max(t, MEET + .4), *FIST), at(it, t, *THROAT)
        worst = max(worst, float(np.linalg.norm(np.array([-f[0], HOLD / K - f[1], f[2]]) - h)) * K)
    print("throat and fist apart at worst: %.3f blocks" % worst)
    for t in (0, 3, SHOT, MEET, MEET + 1, WIND, SPIN, 40, 48, 56, 60, HURL, HURL + 2):
        print(t, "fist", (at(his, t, *FIST) * K).round(2), "shoulder", (at(his, t, "Arm_R", (6, 22, 0)) * K).round(2), "elbow L", (at(his, t, "Hand_L", (-6, 16, -2)) * K).round(2))
    for t in (5, GRIP, GRIP + 1, 14, 15, 16, 17, OFF, 21, 23, 24, MEET):
        h = at(it, t, *THROAT) * K
        print("THROAT", t, "towards him %.2f up %.2f side %.2f" % (h[1], h[2], h[0]))


if __name__ == "__main__":
    main()
