"""0.223: Genos' M1 poses: which way each limb points (see gojo_ik.py, whose solver this uses).

    python genos_ik.py <path to epicfight biped.json> [prefix,prefix]  ->  writes genos_poses.py (read by anims_genos_m1.py)

x = right, y = forward, z = up; body yaw + = to the left. The last blow turns once to the left: its poses are written within half a turn, anims_genos_m1 adds the rest."""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
import rig as R  # noqa: E402
from author import Pose  # noqa: E402
from gojo_ik import B, O, LIMBS, solve, straight  # noqa: E402

GUARD_L, GUARD_R = ((-.34, .62, -.70), (.30, .52, .80)), ((.34, .62, -.70), (-.30, .52, .80))
BACK_R, BACK_L = ((.22, -.38, -.90), (.10, -.62, -.78)), ((-.22, -.38, -.90), (-.10, -.62, -.78))
FRONT_L, FRONT_R = ((-.22, .62, -.75), (-.10, -.14, -.98)), ((.22, .62, -.75), (.10, -.14, -.98))
POSES = {
    # ---- 1: the straight right: the elbow behind him, the plates open; the whole side behind the fist
    "a_load": (B(yaw=-26, lean=8, down=.13, fwd=-.03, twist=-16, look=34), ((.46, -.82, -.34), (-.10, .97, .20)), GUARD_L, BACK_R, FRONT_L),
    "a_hit": (B(yaw=32, lean=13, down=.16, fwd=.14, twist=20, look=-44), ((-.10, .99, .04), (-.10, .99, .03)), ((-.56, -.42, -.71), (.10, .72, .68)), ((.20, -.52, -.83), (.10, -.72, -.68)), FRONT_L),
    "a_end": (B(yaw=37, lean=15, down=.17, fwd=.16, twist=23, look=-50), ((-.16, .98, .02), (-.16, .98, .00)), ((-.56, -.50, -.66), (.10, .70, .70)), ((.20, -.54, -.82), (.10, -.74, -.66)), FRONT_L),
    # ---- 2: the left: the right arm goes back as the left comes, half a step through
    "b_load": (B(yaw=30, lean=11, down=.17, fwd=.10, twist=18, look=-42), ((.20, .52, -.83), (-.20, .78, .60)), ((-.46, -.84, -.28), (.08, .97, .22)), ((.22, -.10, -.97), (.12, -.62, -.77)), ((-.22, .50, -.84), (-.10, -.26, -.96))),
    "b_hit": (B(yaw=-34, lean=16, down=.16, fwd=.22, twist=-22, look=48), ((.52, -.70, -.49), (.00, .72, .69)), ((.10, .99, .03), (.10, .99, .02)), FRONT_R, ((-.20, -.54, -.82), (-.10, -.76, -.64))),
    "b_end": (B(yaw=-40, lean=17, down=.17, fwd=.24, twist=-25, look=54), ((.54, -.78, -.32), (.02, .74, .67)), ((.17, .98, .00), (.17, .98, -.02)), FRONT_R, ((-.20, -.56, -.80), (-.10, -.78, -.62))),
    # ---- 3: the right loaded: far behind him, low, everything wound up; then he is thrown forward behind it
    "c_wind": (B(yaw=-42, lean=14, down=.22, fwd=.04, twist=-24, look=58), ((.50, -.86, -.12), (-.14, .84, .52)), ((-.02, .90, -.44), (.30, .80, .52)), ((.32, -.30, -.90), (.14, -.60, -.79)), ((-.28, .64, -.72), (-.14, -.16, -.98))),
    "c_hold": (B(yaw=-54, lean=18, down=.32, fwd=-.06, twist=-30, look=74), ((.46, -.88, .08), (-.24, .78, .58)), ((.06, .97, -.24), (.22, .92, .32)), ((.40, -.22, -.89), (.18, -.72, -.67)), ((-.32, .78, -.54), (-.16, -.22, -.96))),
    "c_hit": (B(yaw=44, lean=24, down=.27, fwd=.30, twist=26, look=-60), ((-.10, .99, .06), (-.10, .99, .05)), ((-.56, -.72, -.40), (-.20, -.50, -.84)), ((.22, -.70, -.68), (.10, -.86, -.50)), ((-.22, .84, -.50), (-.10, -.18, -.98))),
    "c_end": (B(yaw=52, lean=26, down=.29, fwd=.34, twist=30, look=-68), ((-.20, .98, .02), (-.20, .98, .00)), ((-.56, -.78, -.28), (-.22, -.60, -.77)), ((.22, -.72, -.66), (.10, -.88, -.47)), ((-.22, .86, -.46), (-.10, -.16, -.98))),
    # ---- 4: on round to the left, the back turned, the right knee up, the leg thrown out through the target
    "d_go": (B(yaw=80, lean=15, down=.20, fwd=.16, twist=26, look=-34), ((-.52, .80, -.30), (-.80, .40, .45)), ((-.40, -.70, -.60), (.10, -.80, .60)), ((.20, -.36, -.91), (.12, -.50, -.86)), ((-.16, .46, -.87), (-.08, -.20, -.98))),
    "d_back": (B(yaw=168, lean=12, down=.24, fwd=.04, twist=22, look=36), ((-.62, -.38, -.68), (.40, -.62, .67)), ((.52, -.52, -.68), (-.46, -.60, .65)), ((-.26, .22, -.94), (-.12, .56, -.82)), ((.22, -.34, -.91), (.08, .30, -.95))),
    "d_side": (B(yaw=-104, lean=4, down=.10, twist=26, look=70), ((-.16, -.90, -.40), (.66, -.50, .56)), ((.34, .76, -.56), (.44, .50, .74)), ((.46, -.52, -.72), (-.16, -.60, -.78)), ((.06, .12, -.99), (.04, -.04, -1))),
    "d_knee": (O(12, yaw=-22, lean=2, down=.03, twist=10, look=26), ((.72, -.58, -.38), (.60, .20, -.77)), ((-.30, .80, -.52), (.42, .56, .71)), ((.74, .60, -.10), (.10, -.86, -.50)), ((-.02, .06, -1), (.00, -.06, -1))),
    "d_hit": (O(26, yaw=66, lean=0, down=.02, twist=-8, head=6, look=-54), ((.34, -.78, -.52), (.40, -.62, -.68)), ((-.86, -.10, -.50), (-.30, .60, .74)), ((.04, .96, .26), (-.02, .97, .22)), ((-.04, -.10, -.99), (.00, -.10, -1))),
    "d_thru": (O(20, yaw=112, lean=0, down=.05, twist=4, head=4, look=-60), ((.40, -.50, -.77), (.10, -.70, -.70)), ((-.70, -.56, -.44), (-.60, .10, .79)), ((-.60, .80, -.02), (-.66, .72, -.22)), ((-.04, -.12, -.99), (.00, -.10, -1))),
    "d_down": (B(yaw=84, lean=12, down=.22, fwd=.10, twist=10, look=-70), ((.30, .40, -.86), (-.40, .60, .69)), ((-.70, -.30, -.65), (-.20, .40, .89)), ((-.10, .66, -.74), (-.10, -.06, -.99)), ((-.10, -.40, -.91), (-.04, -.60, -.80))),
    "d_rise": (B(yaw=44, lean=8, down=.13, fwd=.04, twist=6, look=-38), ((.36, .20, -.91), (-.20, .66, .72)), ((-.46, .10, -.88), (.10, .66, .74)), ((.12, .36, -.92), (.04, -.16, -.99)), ((-.18, -.18, -.97), (-.08, -.40, -.91))),
    # ---- 0.224: the first ability: low, both arms a little behind him, the elbows' nozzles to the rear; off the ground's edge, laid forward; straights left and right, laid far forward,
    # the whole trunk thrown from one side to the other (0.225, the user's video: the left ones low, the right ones higher)
    # (each leaves the other arm drawn back for the next); the right loaded with everything he has; through with it
    "z_low": (B(yaw=-6, lean=30, down=.40, fwd=-.06, twist=-4, look=8), ((.36, -.74, -.57), (.02, .30, -.95)), ((-.36, -.74, -.57), (-.02, .30, -.95)), ((.42, .34, -.84), (.14, -.90, -.42)), ((-.34, .92, -.24), (-.12, -.30, -.95))),
    "z_deep": (B(yaw=-10, lean=40, down=.50, fwd=-.12, twist=-6, look=12), ((.38, -.88, -.28), (.04, .10, -.99)), ((-.38, -.88, -.28), (-.04, .10, -.99)), ((.46, .56, -.69), (.14, -.94, -.31)), ((-.36, .93, -.04), (-.14, -.36, -.92))),
    "z_dash": (B(yaw=8, lean=58, down=.30, fwd=.10, twist=8, head=-6, look=-10), ((.34, -.93, .14), (.10, -.60, -.79)), ((-.42, -.90, .10), (.06, .40, .91)), ((.20, -.78, -.59), (.10, -.95, -.30)), ((-.20, .82, -.54), (-.10, -.50, -.86))),
    "z_l1": (B(yaw=-42, lean=54, down=.42, fwd=.16, twist=-26, look=58), ((.50, -.84, .10), (-.02, .80, .55)), ((.10, .99, .06), (.10, .99, .06)), ((.24, .76, -.60), (.10, -.30, -.95)), ((-.22, -.78, -.58), (-.10, -.92, -.38))),
    "z_r1": (B(yaw=38, lean=42, down=.32, fwd=.18, twist=26, look=-54), ((-.10, .99, -.02), (-.10, .99, -.02)), ((-.52, -.84, .04), (.04, .78, .60)), ((.24, .66, -.71), (.10, -.26, -.96)), ((-.20, -.70, -.68), (-.10, -.88, -.46))),
    "z_l2": (B(yaw=-46, lean=58, down=.48, fwd=.16, twist=-28, look=62), ((.48, -.86, .16), (-.04, .82, .55)), ((.12, .98, .16), (.12, .98, .16)), ((.26, .80, -.54), (.10, -.34, -.93)), ((-.22, -.82, -.53), (-.10, -.94, -.33))),
    "z_r2": (B(yaw=42, lean=36, down=.28, fwd=.20, twist=28, look=-58), ((-.12, .98, .12), (-.12, .98, .12)), ((-.50, -.86, .08), (.04, .80, .58)), ((.24, .62, -.75), (.10, -.24, -.97)), ((-.20, -.66, -.72), (-.10, -.86, -.50))),
    "z_l3": (B(yaw=-40, lean=46, down=.38, fwd=.20, twist=-28, look=56), ((.50, -.86, .04), (-.06, .80, .60)), ((.10, .99, .08), (.10, .99, .08)), ((.26, .56, -.79), (.12, -.40, -.91)), ((-.20, -.60, -.77), (-.10, -.82, -.56))),
    "z_wind": (B(yaw=-52, lean=18, down=.36, fwd=-.04, twist=-28, look=70), ((.46, -.88, .04), (-.24, .78, .58)), ((.06, .97, -.24), (.22, .92, .32)), ((.40, -.20, -.89), (.18, -.72, -.67)), ((-.32, .80, -.51), (-.16, -.24, -.96))),
    "z_hold": (B(yaw=-64, lean=24, down=.50, fwd=-.12, twist=-32, look=84), ((.42, -.90, .14), (-.28, .76, .58)), ((.12, .97, -.20), (.26, .94, .22)), ((.52, .30, -.80), (.20, -.92, -.34)), ((-.36, .92, -.16), (-.16, -.36, -.92))),
    "z_fin": (B(yaw=50, lean=30, down=.32, fwd=.42, twist=28, look=-68), ((-.10, .99, .08), (-.10, .99, .08)), ((-.54, -.80, -.26), (-.24, -.70, -.67)), ((.22, -.78, -.58), (.10, -.92, -.38)), ((-.22, .90, -.38), (-.10, -.16, -.98))),
    "z_thru": (B(yaw=60, lean=34, down=.36, fwd=.50, twist=32, look=-78), ((-.24, .97, -.04), (-.24, .97, -.04)), ((-.54, -.84, -.06), (-.26, -.80, -.54)), ((.22, -.82, -.53), (.10, -.94, -.33)), ((-.22, .92, -.32), (-.10, -.14, -.98))),
    "z_rest": (B(yaw=30, lean=20, down=.26, fwd=.28, twist=14, look=-34), ((.16, .52, -.84), (-.10, .74, -.66)), ((-.50, -.30, -.81), (-.10, .40, -.91)), ((.22, -.52, -.82), (.10, -.76, -.64)), ((-.22, .70, -.68), (-.10, -.16, -.98))),
}


def main():
    rig = R.Rig(sys.argv[1])
    only = tuple(sys.argv[2].split(",")) if len(sys.argv) > 2 else None
    out, last, group = {}, {}, None
    if only:
        from genos_poses import POSES as known
        out = {n: known[n] for n in POSES if n in known}
    for name, (body, ra, la, rl, ll) in POSES.items():
        if only and not name.startswith(only):
            continue
        if name[0] != group:
            group, last = name[0], {k: (20, 0, 0, 30) for k in LIMBS}
        p = Pose(**body)
        for limb, (up, low) in dict(ra=ra, la=la, rl=rl, ll=ll).items():
            x, e = solve(rig, p, limb, up, low, last[limb])
            last[limb] = tuple(x)
            j0, j1, _ = LIMBS[limb]
            p[j0], p[j1] = dict(pitch=round(x[0], 1), yaw=round(x[1], 1), roll=round(x[2], 1)), dict(flex=round(x[3], 1))
            if e > 0.06:
                print("  far from what was asked:", name, limb, round(e, 3))
        straight(p)
        out[name] = p
    with open(os.path.join(HERE, "genos_poses.py"), "w", newline="\n") as f:
        f.write('"""Written by genos_ik.py: do not edit (change the directions there)."""\nPOSES = {\n')
        for n in POSES:
            f.write("    %r: %r,\n" % (n, {j: {c: float(v) for c, v in ch.items()} for j, ch in out[n].items()}))
        f.write("}\n")
    print("written", len(out))


if __name__ == "__main__":
    main()
