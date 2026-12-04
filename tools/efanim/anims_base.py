from author import Pose, J

# Combat guard (right side leads: the first M1 is a right jab, as in the spec).
# Hips bladed ~22 deg, knees soft, chest slightly forward, fists at chin height, elbows in.
def GUARD_UPPER(breath=0.0, sway=0.0):
    return Pose(
        Torso=J(pitch=-4 - breath * 0.6, yaw=-6 + sway, roll=0),
        Chest=J(pitch=-3 - breath, yaw=-4 + sway * 0.5),
        Head=J(pitch=6 + breath * 0.5, yaw=10 - sway * 1.2),
        Shoulder_R=J(pitch=4 + breath * 0.6, roll=0), Shoulder_L=J(pitch=4 + breath * 0.6),
        Arm_R=J(pitch=72 + breath, yaw=-22, roll=-12), Hand_R=J(flex=118),
        Arm_L=J(pitch=60 + breath, yaw=18, roll=18), Hand_L=J(flex=132),
        Tool_R=J(pitch=-10), Tool_L=J(pitch=-12),
    )


def GUARD_LOWER(dip=0.0):
    return Pose(
        Root=J(yaw=20, pos=(0, 0, -0.045 - dip)),
        Thigh_R=J(pitch=16, yaw=-6, roll=-3), Leg_R=J(flex=20 + dip * 120),
        Thigh_L=J(pitch=-8, yaw=-24, roll=4), Leg_L=J(flex=24 + dip * 120),
    )


def GUARD(breath=0.0, sway=0.0, dip=0.0):
    return GUARD_LOWER(dip).merged(GUARD_UPPER(breath, sway))
