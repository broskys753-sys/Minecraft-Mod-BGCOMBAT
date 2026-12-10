"""Ability 4 - blade flurry (key G, the blade demon). Replaces the garden of blades.

fl_shoot  : 10 ticks: both arms thrust out ahead, open - the filaments shot out of the forearms (t3), held out
fl_pull   : 8 ticks: both arms yanked back to the chest, the body rocking back - hauling it in - then forward, blades up
fl_combo  : 30 ticks: six cuts, fast, each wound up and struck: right down across (t3), left down across (t7), right
            sweeping flat (t11), left sweeping flat (t15), a full turn on the spot with both blades out (t17-21),
            both blades crossed high and torn down and apart (t25); back to the guard
fl_finish : 16 ticks: sunk low, both blades low behind (t3), then both torn up together in one rising cut as he
            springs up (t6, the hit), held high, down to the stance
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s
from anims_m1 import SOFT_DELAYS


def _legs(rt, rf, lt, lf, rroll=-4, lroll=4):
    return Pose(Thigh_R=J(pitch=rt, roll=rroll), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, roll=lroll), Leg_L=J(flex=lf))


def _body(turn=0.0, lean=10.0, crouch=0.18, step=0.25):
    return BODY(turn=turn, lean=lean, crouch=crouch, step=step)


def _p(turn, lean, ar, hr, al, hl, head=(10, 0), crouch=0.18, legs=None):
    """A pose: body turn/lean, the right arm (pitch, yaw, roll) and elbow, the left arm and elbow."""
    p = at(_body(turn, lean, crouch),
           ARMS(Shoulder_R=J(pitch=0, yaw=-4), Arm_R=J(pitch=ar[0], yaw=ar[1], roll=ar[2]), Hand_R=J(flex=hr),
                Shoulder_L=J(pitch=0, yaw=4), Arm_L=J(pitch=al[0], yaw=al[1], roll=al[2]), Hand_L=J(flex=hl)))
    p = p.merged(Pose(Head=J(pitch=head[0], yaw=head[1])))
    return p.merged(legs) if legs is not None else p


GUARD = lambda: _p(0, 12, (70, -10, -20), 60, (70, 10, 20), 60)


def fl_shoot():
    out = _p(0, 16, (96, 6, -4), 4, (96, -6, 4), 4, head=(4, 0))
    keys = [(0.0, STANCE(), None), (s(2), _p(-8, 4, (60, -20, -10), 90, (60, 20, 10), 90), "slow"),
            (s(3), out, "snap"), (s(10), out, None)]
    return Clip("fl_shoot", s(10), keys, delays=SLASH_DELAYS)


def fl_pull():
    back = _p(0, -12, (40, -30, -30), 120, (40, 30, 30), 120, head=(4, 0))
    keys = [(0.0, _p(0, 16, (96, 6, -4), 4, (96, -6, 4), 4), None), (s(3), back, "snap"), (s(8), GUARD(), "slow")]
    return Clip("fl_pull", s(8), keys, delays=SLASH_DELAYS)


def fl_combo():
    R_UP = _p(-24, 4, (165, -40, -30), 40, (60, 20, 20), 70, head=(14, 20))
    R_DOWN = _p(28, 26, (40, 50, -10), 10, (60, 20, 20), 70, head=(6, -20))
    L_UP = _p(24, 4, (60, -20, -20), 70, (165, 40, 30), 40, head=(14, -20))
    L_DOWN = _p(-28, 26, (60, -20, -20), 70, (40, -50, 10), 10, head=(6, 20))
    R_OUT = _p(-40, 8, (90, -85, -10), 10, (70, 20, 20), 70, head=(8, 30))
    R_ACROSS = _p(40, 14, (90, 70, -10), 10, (70, 20, 20), 70, head=(8, -30))
    L_OUT = _p(40, 8, (70, -20, -20), 70, (90, 85, 10), 10, head=(8, -30))
    L_ACROSS = _p(-40, 14, (70, -20, -20), 70, (90, -70, 10), 10, head=(8, 30))
    SPREAD = lambda yaw: _p(0, 6, (90, -80, -6), 4, (90, 80, 6), 4, head=(6, 0)).merged(Pose(Root=J(yaw=yaw, pos=(0, 0, -0.18))))
    X_HIGH = _p(0, -8, (170, 30, -20), 20, (170, -30, 20), 20, head=(24, 0))
    X_DOWN = _p(0, 30, (30, -60, -10), 6, (30, 60, 10), 6, head=(0, 0), crouch=0.3)
    keys = [(0.0, GUARD(), None),
            (s(1.5), R_UP, "slow"), (s(3), R_DOWN, "snap"),
            (s(5.5), L_UP, "slow"), (s(7), L_DOWN, "snap"),
            (s(9.5), R_OUT, "slow"), (s(11), R_ACROSS, "snap"),
            (s(13.5), L_OUT, "slow"), (s(15), L_ACROSS, "snap"),
            (s(17), SPREAD(0), None), (s(18.3), SPREAD(-120), None), (s(19.6), SPREAD(-240), None), (s(21), SPREAD(-360), None),
            (s(23), X_HIGH, "slow"), (s(25), X_DOWN, "snap"), (s(30), GUARD(), "slow")]
    return Clip("fl_combo", s(30), keys, delays=SLASH_DELAYS)


def fl_finish():
    low = _p(0, 34, (-20, -30, -20), 20, (-20, 30, 20), 20, head=(20, 0), crouch=0.5,
             legs=_legs(60, 90, 40, 80))
    high = _p(0, -14, (175, -16, -10), 6, (175, 16, 10), 6, head=(30, 0), crouch=0.0, legs=_legs(4, 4, 10, 12))
    keys = [(0.0, GUARD(), None), (s(3), low, "slow"), (s(6), high, "snap"), (s(10), high, None), (s(16), STANCE(), "slow")]
    return Clip("fl_finish", s(16), keys, delays=SLASH_DELAYS)


FLURRY = [fl_shoot, fl_pull, fl_combo, fl_finish]
