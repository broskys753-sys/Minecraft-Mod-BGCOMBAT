"""Reads an Epic Fight animation and prints joint angles in our character-space convention (reference only)."""
import math, sys
import numpy as np
import rig as R
import author as A


def euler_from(Rm):
    # R = Rz(yaw) Rx(pitch) Ry(roll)
    pitch = math.asin(max(-1, min(1, Rm[2, 1])))
    yaw = math.atan2(-Rm[0, 1], Rm[1, 1])
    roll = math.atan2(-Rm[2, 0], Rm[2, 2])
    return [round(math.degrees(x), 1) for x in (pitch, yaw, roll)]


def angles(rig, local):
    out = {}
    for j in rig.joints:
        rest = rig.rest[j][:3, :3]
        B = rig.bind[j][:3, :3]
        M = local[j][:3, :3]
        X = np.linalg.inv(rest) @ M  # local delta
        flex = 0.0
        if j in A.HINGES:
            # decompose: X = (B^T R B) Rx(s*flex); assume R ~ identity for hinges
            ang = math.degrees(math.atan2(X[2, 1], X[1, 1]))
            flex = ang * A.HINGES[j]
            X = X @ A.rx(-math.radians(A.HINGES[j] * flex))
        Rc = B @ X @ B.T
        out[j] = euler_from(Rc) + ([round(flex, 1)] if j in A.HINGES else [])
    out["RootPos"] = list(np.round(local["Root"][:3, 3] - rig.rest["Root"][:3, 3], 3))
    return out


if __name__ == "__main__":
    rig = R.Rig("/home/claude/ef_ref/biped.json")
    anim = R.load_ef_anim(sys.argv[1])
    T = max(v[0][-1] for v in anim.values())
    for t in np.linspace(0, T, int(sys.argv[2]) if len(sys.argv) > 2 else 5):
        a = angles(rig, R.sample_anim(rig, anim, t))
        print(f"t={t:.2f}")
        for j in ["RootPos", "Root", "Torso", "Chest", "Head", "Shoulder_R", "Arm_R", "Hand_R", "Tool_R", "Shoulder_L", "Arm_L", "Hand_L", "Thigh_R", "Leg_R", "Thigh_L", "Leg_L"]:
            print(f"   {j:10s} {a[j]}")
