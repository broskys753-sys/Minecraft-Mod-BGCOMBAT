"""0.84: Null's poses written as the user's pictures show them: which way each limb points, not joint angles.

    python null_ik.py <path to epicfight biped.json>      ->  writes null_poses.py (read by anims_null.py)

Each pose = the body (Root yaw / pitch / tilt / crouch, chest, head) and, for every limb, the direction of its upper and of
its lower half in the character's space (x = right, y = forward, z = up; for the kick that is also the video's screen: right,
away from the camera, up). The angles are found one pose after the other, starting from those of the pose before, so that the
limbs never take the long way round."""
import os
import sys
import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import rig as R  # noqa: E402
import author as A  # noqa: E402
from author import Pose, J  # noqa: E402

LIMBS = {"ra": ("Arm_R", "Hand_R", "Tool_R"), "la": ("Arm_L", "Hand_L", "Tool_L"), "rl": ("Thigh_R", "Leg_R", None), "ll": ("Thigh_L", "Leg_L", None)}


def B(yaw=0, lean=0, tilt=0, down=0.05, fwd=0.0, side=0.0, torso=0, chest=0, twist=0, head=0, look=0, lift=0.0):
    """The body: yaw + = to the left; lean + = forward; tilt + = the top to the right; down = crouch; twist = the chest turned further."""
    return dict(Root=J(yaw=yaw, pitch=-lean * 0.5, tilt=tilt, lift=lift, pos=(side, fwd, -down)), Torso=J(pitch=-lean * 0.25 + torso, yaw=twist * 0.4),
                Chest=J(pitch=-lean * 0.25 + chest, yaw=twist * 0.6), Head=J(pitch=lean * 0.6 + head, yaw=look))


# name -> (body, right arm, left arm, right leg, left leg): each limb = (upper direction, lower direction)
G_R, G_L = ((.45, .55, -.7), (-.45, .55, .75)), ((-.45, .55, -.7), (.45, .55, .75))
POSES = {
    "t_pose": (B(yaw=-24, lean=16, tilt=9, down=.30, twist=-8, head=2, look=26), ((.78, .10, -.62), (-.50, .62, .62)), ((-.42, .82, -.34), (-.22, .97, .10)),
               ((.66, .52, -.55), (-.25, -.42, -.87)), ((-.62, .42, -.66), (-.42, .10, -.90))),
    "t_sway": (B(yaw=-25, lean=18, tilt=9, down=.32, twist=-8, head=2, look=27), ((.78, .08, -.64), (-.50, .60, .64)), ((-.42, .82, -.36), (-.22, .97, .08)),
               ((.66, .54, -.53), (-.25, -.44, -.86)), ((-.62, .44, -.65), (-.42, .10, -.90))),
    # ---- 1: right hook
    "h1_load": (B(yaw=-30, lean=14, down=.12, twist=-14, look=36), ((.80, -.52, -.20), (.30, .72, .55)), G_L, ((.30, .20, -.93), (.18, -.30, -.94)), ((-.25, .50, -.83), (-.15, -.10, -.98))),
    "h1_hit": (B(yaw=34, lean=20, down=.14, fwd=.14, twist=16, look=-40), ((.42, .90, .08), (-.86, .50, .06)), ((-.62, -.10, -.76), (.35, .60, .72)), ((.22, -.36, -.90), (.10, -.55, -.83)), ((-.22, .62, -.75), (-.10, -.12, -.98))),
    "h1_end": (B(yaw=44, lean=20, down=.14, fwd=.14, twist=20, look=-48), ((-.05, .98, .05), (-.97, .15, -.08)), ((-.66, -.24, -.72), (.25, .60, .76)), ((.20, -.38, -.90), (.10, -.55, -.83)), ((-.22, .62, -.75), (-.10, -.12, -.98))),
    # ---- 2: left hook (h2_load = where 1 leaves him)
    "h2_load": (B(yaw=36, lean=14, down=.13, fwd=.06, twist=14, look=-40), ((.25, .70, -.67), (-.50, .40, .77)), ((-.80, -.52, -.20), (-.25, .74, .55)), ((.24, .05, -.97), (.12, -.45, -.88)), ((-.25, .50, -.83), (-.12, -.20, -.97))),
    "h2_hit": (B(yaw=-34, lean=20, down=.14, fwd=.14, twist=-16, look=40), ((.62, -.10, -.76), (-.35, .60, .72)), ((-.42, .90, .08), (.86, .50, .06)), ((.22, .62, -.75), (.10, -.12, -.98)), ((-.22, -.36, -.90), (-.10, -.55, -.83))),
    "h2_end": (B(yaw=-44, lean=20, down=.14, fwd=.14, twist=-20, look=48), ((.66, -.24, -.72), (-.25, .60, .76)), ((.05, .98, .05), (.97, .15, -.08)), ((.22, .62, -.75), (.10, -.12, -.98)), ((-.20, -.38, -.90), (-.10, -.55, -.83))),
    # ---- 3: right uppercut (u_load = where 2 leaves him)
    "u_load": (B(yaw=-36, lean=24, down=.22, fwd=.04, twist=-16, look=42), ((.40, -.45, -.80), (.20, .80, -.45)), ((-.30, .70, -.65), (.40, .45, .80)), ((.38, .40, -.83), (.16, -.40, -.90)), ((-.32, .52, -.79), (-.16, -.30, -.94))),
    "u_dip": (B(yaw=-42, lean=30, down=.32, fwd=.06, twist=-20, look=50), ((.38, -.56, -.74), (.20, .72, -.62)), ((-.30, .74, -.60), (.40, .40, .82)), ((.42, .58, -.70), (.18, -.52, -.84)), ((-.36, .66, -.66), (-.18, -.42, -.89))),
    "u_hit": (B(yaw=30, lean=-12, down=0, fwd=.16, twist=22, head=-14, look=-34), ((.10, .84, .52), (-.12, .28, .95)), ((-.62, -.34, -.70), (.10, .74, .66)), ((.16, -.34, -.93), (.08, -.30, -.95)), ((-.14, .30, -.94), (-.06, -.20, -.98))),
    "u_top": (B(yaw=38, lean=-16, down=0, fwd=.16, twist=26, head=-18, look=-40), ((.02, .55, .84), (-.18, .04, .98)), ((-.62, -.40, -.68), (.10, .74, .66)), ((.16, -.30, -.94), (.08, -.24, -.97)), ((-.14, .26, -.96), (-.06, -.20, -.98))),
    # ---- 4: the turning kick of the video (tick = (frame - 1.5) / 1.5); k_go = where 3 leaves him, already turning
    "k_go": (B(yaw=-50, lean=12, down=.12, fwd=.06, twist=-24, look=30), ((.80, .10, -.35), (.60, .60, .40)), ((-.10, .80, -.55), (.60, .55, .55)), ((.30, .10, -.95), (.10, -.30, -.95)), ((-.15, .40, -.90), (-.05, -.10, -.99))),
    "k_face": (B(yaw=-168, lean=8, tilt=4, down=.10, twist=-10, look=-34), ((-.95, -.05, .02), (-.98, -.05, .12)), ((.80, -.20, -.56), (-.55, -.62, .20)), ((-.18, -.10, -.97), (-.10, .25, -.96)), ((.12, -.05, -.99), (.10, .40, -.91))),
    "k_knee": (B(yaw=-208, lean=-4, tilt=12, down=.03, twist=-8, look=-50), ((-.90, .10, .10), (-.72, -.15, .66)), ((.55, -.45, -.70), (-.50, -.45, .74)), ((-.80, -.22, -.50), (-.22, -.05, -.97)), ((.02, 0, -1), (.02, .10, -.99))),
    "k_high": (B(yaw=-248, lean=-8, tilt=16, down=0, twist=-6, look=-70, lift=.06), ((-.62, .55, .42), (-.52, .10, .85)), ((.35, -.82, -.30), (-.60, -.62, .45)), ((-.92, .02, .12), (-.42, .02, -.90)), ((-.08, .04, -.99), (-.12, -.05, -.99))),
    "k_step": (B(yaw=-288, lean=4, tilt=12, down=.08, side=-.12, twist=-6, look=40, lift=.03), ((-.10, .95, -.05), (.35, .75, .55)), ((-.62, -.70, .15), (-.72, -.25, .64)), ((-.46, .22, -.86), (-.20, .05, -.98)), ((-.05, -.38, -.92), (-.52, -.20, -.83))),
    "k_wind": (B(yaw=-322, lean=2, tilt=14, down=.05, side=-.10, twist=-10, look=30), ((.70, .60, -.10), (.02, .90, .30)), ((-.95, -.15, .10), (-.80, .10, .50)), ((-.10, .02, -.99), (-.22, -.05, -.97)), ((-.90, -.25, .22), (-.92, .05, -.30))),
    "k_swing": (B(yaw=-352, lean=2, tilt=15, down=.04, side=-.10, twist=-12, look=12), ((.82, .42, -.12), (.05, .85, .10)), ((-.96, -.18, .0), (-.92, -.10, -.16)), ((-.12, -.08, -.99), (-.22, -.10, -.97)), ((-.76, .60, .02), (-.58, .80, -.02))),
    "k_hit": (B(yaw=-388, lean=-8, tilt=15, down=.05, side=-.10, twist=-14, head=14, look=26), ((.88, .30, -.16), (.10, .78, .20)), ((-.92, -.30, -.12), (-.90, -.18, -.30)), ((-.12, -.18, -.97), (-.24, -.16, -.95)), ((.02, .98, -.02), (.14, .98, .06))),
    "k_held": (B(yaw=-393, lean=-9, tilt=16, down=.05, side=-.10, twist=-15, head=14, look=30), ((.88, .28, -.18), (.10, .78, .20)), ((-.91, -.30, -.18), (-.88, -.18, -.38)), ((-.12, -.18, -.97), (-.24, -.16, -.95)), ((.10, .98, .0), (.22, .96, .08))),
    "k_thru": (B(yaw=-414, lean=-6, tilt=4, down=.03, side=-.08, twist=-8, head=8, look=48), ((.78, .40, -.40), (-.30, .72, .55)), ((-.78, -.10, -.58), (-.80, .0, -.60)), ((-.10, -.10, -.99), (-.12, -.12, -.98)), ((.72, .66, .12), (.88, .44, .12))),
    "k_fall": (B(yaw=-416, lean=-2, tilt=0, down=.04, side=-.06, twist=-4, head=6, look=50), ((.74, .42, -.48), (-.42, .60, .66)), ((-.70, -.10, -.70), (-.62, .10, -.78)), ((-.06, -.08, -.99), (-.06, -.14, -.99)), ((.74, .56, -.32), (.60, .38, -.70))),
    "k_down": (B(yaw=-396, lean=10, tilt=2, down=.09, twist=4, look=30), ((.40, .62, -.66), (.10, .92, -.30)), ((-.74, -.16, -.64), (-.52, .10, -.84)), ((.06, -.05, -.99), (.02, -.35, -.93)), ((.10, .50, -.86), (.02, -.10, -.99))),
    "k_low": (B(yaw=-382, lean=22, tilt=0, down=.17, fwd=.04, look=18), ((.55, .46, -.70), (.55, .72, -.42)), ((-.78, -.14, -.60), (-.70, .06, -.70)), ((.26, .08, -.96), (.12, -.50, -.86)), ((-.20, .55, -.81), (-.10, -.12, -.98))),
    "k_rise": (B(yaw=-370, lean=12, tilt=0, down=.07, look=8), ((.42, .12, -.90), (.22, .48, -.85)), ((-.44, .02, -.90), (-.22, .42, -.88)), ((.18, .08, -.98), (.12, -.25, -.96)), ((-.18, .26, -.95), (-.10, -.10, -.99))),
}


def solve(rig, pose, limb, up, low, start):
    j0, j1, tip = LIMBS[limb]
    up, low = np.array(up, float), np.array(low, float)
    up, low = up / np.linalg.norm(up), low / np.linalg.norm(low)
    x0 = np.array(start, float)
    bone = np.array([0, 1, 0, 0.0])  # (the bones run along their own +Y)

    def err(x):
        p = Pose(**pose)
        p[j0] = dict(pitch=x[0], yaw=x[1], roll=x[2])
        p[j1] = dict(flex=x[3])
        g = rig.fk(A.local_matrices(rig, p))
        a = g[j1][:3, 3] - g[j0][:3, 3]
        b = g[tip][:3, 3] - g[j1][:3, 3] if tip else (g[j1] @ bone)[:3]
        a, b = a / np.linalg.norm(a), b / np.linalg.norm(b)
        return np.sum((a - up) ** 2) * 1.5 + np.sum((b - low) ** 2) + 1.5e-6 * np.sum((x - x0) ** 2) + 1e-2 * max(0, -x[3]) + 1e-2 * max(0, x[3] - 150)

    best = None
    for s0 in (x0, x0 + (30, 0, -40, 0), x0 + (-30, 0, 40, 0), x0 + (0, 50, 0, 30), x0 + (0, -50, 0, 30)):
        x, e, step = np.array(s0, float), None, 24.0
        x[3] = min(150, max(0, x[3]))
        e = err(x)
        while step > 0.4:
            moved = False
            for d in np.vstack([np.eye(4), -np.eye(4)]):
                y = x + d * step
                f = err(y)
                if f < e:
                    x, e, moved = y, f, True
            if not moved:
                step *= 0.6
        if best is None or e < best[1]:
            best = (x, e)
    return best


def main():
    rig = R.Rig(sys.argv[1])
    g = rig.fk(rig.rest)
    out, last = {}, {k: (20, 0, 0, 30) for k in LIMBS}
    for name, (body, ra, la, rl, ll) in POSES.items():
        if name in ("t_pose", "h1_load"):
            last = {k: (20, 0, 0, 30) for k in LIMBS}
        p = Pose(**body)
        for limb, (up, low) in dict(ra=ra, la=la, rl=rl, ll=ll).items():
            x, e = solve(rig, p, limb, up, low, last[limb])
            last[limb] = tuple(x)
            j0, j1, _ = LIMBS[limb]
            p[j0], p[j1] = dict(pitch=round(x[0], 1), yaw=round(x[1], 1), roll=round(x[2], 1)), dict(flex=round(x[3], 1))
            if e > 0.06:
                print("  far from what was asked:", name, limb, round(e, 3))
        out[name] = p
    with open(os.path.join(HERE, "null_poses.py"), "w", newline="\n") as f:
        f.write('"""Written by null_ik.py: do not edit (change the directions there)."""\nPOSES = {\n')
        for n, p in out.items():
            f.write("    %r: %r,\n" % (n, {j: {c: float(v) for c, v in ch.items()} for j, ch in p.items()}))
        f.write("}\n")
    print("written", len(out))


if __name__ == "__main__":
    main()
