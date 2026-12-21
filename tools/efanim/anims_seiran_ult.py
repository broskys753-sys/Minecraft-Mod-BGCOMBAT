"""0.72: Seiran's ultimate, called up: the user's reference film (30 frames a second, tick = frame / 1.5). Ticks =
combat/SrUltimateSystem.java; the film itself (cuts, crystal, light) is client/fx/SrUltFx.java.
  0-6 at ease, the right knee drawn up, 8 the foot stamped down (everybody round him is thrown away), still over it till the
  light has gone out; then down into the stance of the film - square to the front, low, the right palm held up beside his
  face, the left fist at the hip - and there till the camera has come all the way to him (404), 412 on guard."""
from author import Pose, J, Clip
from anims_pose import _arm, _w, P
from anims_seiran import STANCE, FAST_DELAYS, s
from anims_seiran_combo import _horse

STOMP, SET, HOLD, LEN = 8, 60, 404, 412


def _ease(k=0.0):
    """Upright, the arms hanging, the knee coming up (k)."""
    return P(_w(turn=-6, lean=-2 - 4 * k, crouch=0.04), _arm("R", 10 - 4 * k, yaw=0, roll=-12, flex=12), _arm("L", 4, yaw=0, roll=-10, flex=16)).merged(
        Pose(Thigh_R=J(pitch=4 + 84 * k, yaw=0, roll=-4), Leg_R=J(flex=8 + 74 * k), Thigh_L=J(pitch=-2 - 6 * k, yaw=0, roll=4), Leg_L=J(flex=6 + 6 * k), Head=J(pitch=-8)))


def _stamp(k=0.0):
    """The right foot driven into the ground before him, the left far behind."""
    return P(_w(turn=-16, lean=20 - 6 * k, crouch=0.62 - 0.1 * k, fwd=-0.2), _arm("R", -18, yaw=0, roll=-34, flex=40), _arm("L", -22, yaw=0, roll=-36, flex=44)).merged(
        Pose(Thigh_R=J(pitch=58 - 6 * k, yaw=0, roll=-2), Leg_R=J(flex=54 - 6 * k), Thigh_L=J(pitch=-42, yaw=6, roll=12), Leg_L=J(flex=4), Head=J(pitch=-14)))


def _palm(k=0.0):
    """The stance of the film; k = how far he has breathed in."""
    return P(_w(turn=6, lean=3 - 2 * k, crouch=0.80 - 0.02 * k), _arm("R", 96 + 1.5 * k, yaw=-8, roll=-22, flex=76, sh=(8, 14)), _arm("L", -22 + 2 * k, yaw=0, roll=-38, flex=84)).merged(_horse(62, 44, 90)).merged(
        Pose(Head=J(pitch=3 - k, yaw=-5)))


def sr_ult():
    k = [(0.0, STANCE(), None), (0.7, _ease(0.05), None), (4.6, _ease(0.55), "slow"), (6.3, _ease(1.0), None), (STOMP, _stamp(), "snap"), (9.6, _stamp(0.2), None), (28, _stamp(1.0), "slow"),
         (SET, _palm(), "slow")]
    t, b = SET, 1
    while t + 34 < HOLD:
        t += 34
        k.append((t, _palm(b), "slow"))
        b = 1 - b
    k += [(HOLD, _palm(0.4), "slow"), (LEN, STANCE(), "slow")]
    return Clip("sr_ult", s(LEN), [(s(t), p, sh) for t, p, sh in k], delays=FAST_DELAYS)


ULT = [sr_ult]
