"""Ability 2 - Tendrils: the arms thrust out and the filaments shot (cast; they leave the forearms at t5), held out
taut (hold, loop), the swing over the head and the slam - the arms follow the body going over on its half circle while
the player turns round (slam, 16 ticks to the impact) - and the arms back (retract); the target pierced (loop).
Conventions (see anims_bl): Arm pitch 90 = straight forward, 180 = straight up; Root pitch + = leaning back.
"""
import math
from author import Pose, J, Clip
from anims_m1 import G, SOFT_DELAYS
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s


def _out(pitch=90.0, lean=0.0, crouch=0.14, step=0.18, flex=0, spread=0.0, tremble=0.0):
    """Both arms straight out the same way (pitch), the forearms open, hands apart by 'spread' degrees."""
    return at(BODY(turn=0, lean=lean, crouch=crouch, step=step),
              ARMS(Shoulder_R=J(pitch=-6 + tremble, yaw=4), Arm_R=J(pitch=pitch + tremble, yaw=-spread, roll=-4), Hand_R=J(flex=flex),
                   Shoulder_L=J(pitch=-6 - tremble, yaw=-4), Arm_L=J(pitch=pitch - tremble, yaw=spread, roll=4), Hand_L=J(flex=flex)))


def tendril_cast():
    """10 ticks: the fists pulled in to the chest (t3), the arms shot straight forward (t5), held there."""
    load = at(BODY(turn=0, lean=-4, crouch=0.18, step=-0.04),
              ARMS(Shoulder_R=J(pitch=-14, yaw=-10), Arm_R=J(pitch=40, yaw=34, roll=-30), Hand_R=J(flex=120),
                   Shoulder_L=J(pitch=-14, yaw=10), Arm_L=J(pitch=40, yaw=-34, roll=30), Hand_L=J(flex=120)))
    keys = [(0.0, STANCE(), None), (s(3), load, "slow"), (s(5), _out(lean=12, step=0.26, spread=4), "snap"),
            (s(10), _out(lean=8, step=0.22, spread=2), None)]
    return Clip("tendril_cast", s(10), keys, delays=SLASH_DELAYS)


def tendril_hold():
    """Arms held out, taut, shaking with the pull (10-tick loop)."""
    keys = [(0.0, _out(lean=-2, tremble=0), None), (s(2.5), _out(lean=-3, tremble=1.6), None),
            (s(5), _out(lean=-2, tremble=0), None), (s(7.5), _out(lean=-3, tremble=-1.6), None), (s(10), _out(lean=-2), None)]
    return Clip("tendril_hold", s(10), keys, loop=True, delays=SOFT_DELAYS)


def _ease(u):
    return u * u * (1.7 - 0.7 * u)


def _over(u):
    """Where the body is seen from the turning player at this point of the swing: the arms' pitch."""
    th = math.pi * _ease(u)
    return 90.0 + math.degrees(math.atan2(math.sin(th), math.cos(th) ** 2 + 1e-3))


def tendril_slam():
    """24 ticks: the arms follow the body up over the head (the player turning round meanwhile) and bring it down
    hard in front at t16; then the follow-through, crouched, arms down."""
    keys = [(0.0, _out(lean=-2), None)]
    for t, lean, crouch in ((4, -8, 0.12), (8, -16, 0.08), (11, -14, 0.08), (13, -4, 0.12), (15, 14, 0.2)):
        keys.append((s(t), _out(pitch=min(178.0, _over(t / 16.0)), lean=lean, crouch=crouch, step=0.1), None))
    keys += [(s(16), _out(pitch=74, lean=22, crouch=0.26, step=0.26, spread=6), "snap"),
             (s(18), _out(pitch=62, lean=26, crouch=0.28, step=0.26, spread=8, flex=20), None),
             (s(24), _out(pitch=62, lean=18, crouch=0.24, step=0.2, spread=6, flex=30), None)]
    return Clip("tendril_slam", s(24), keys, delays=SLASH_DELAYS)


def tendril_retract():
    """10 ticks: the arms drawn back in (the filaments pulled back into them), back to the stance."""
    keys = [(0.0, _out(pitch=70, lean=14, crouch=0.2), None), (s(4), _out(pitch=50, lean=4, crouch=0.16, flex=60), None),
            (s(10), STANCE(), "slow")]
    return Clip("tendril_retract", s(10), keys, delays=SLASH_DELAYS)


def _pierced(k):
    """Run through the chest: the back arched, head thrown back, hands clutching at the filaments, legs limp, a spasm."""
    return G(Root=J(pitch=-10 - 3 * k), Torso=J(pitch=-8 - 2 * k), Chest=J(pitch=-14 - 3 * k, yaw=3 * k), Head=J(pitch=-26 - 4 * k, roll=4 * k),
             Shoulder_R=J(pitch=6, yaw=10), Arm_R=J(pitch=58 + 6 * k, yaw=30, roll=-10), Hand_R=J(flex=70 + 10 * k),
             Shoulder_L=J(pitch=6, yaw=-10), Arm_L=J(pitch=58 - 6 * k, yaw=-30, roll=10), Hand_L=J(flex=70 - 10 * k),
             Thigh_R=J(pitch=14 + 6 * k, roll=-4), Leg_R=J(flex=24), Thigh_L=J(pitch=10 - 6 * k, roll=4), Leg_L=J(flex=30))


def tendril_stunned():
    """The target on the filaments: arched, twitching (6-tick loop)."""
    keys = [(0.0, _pierced(1), None), (s(1.5), _pierced(-0.4), None), (s(3), _pierced(0.6), None), (s(4.5), _pierced(-1), None),
            (s(6), _pierced(1), None)]
    return Clip("tendril_stunned", s(6), keys, loop=True, delays=SOFT_DELAYS, grounded=False)


def _pulled(lean=-12.0, open_=24.0, flex=118, crouch=0.16, step=-0.06, legs=None):
    """The arms jerked back: elbows driven behind the body, fists by the ribs, the arms a little open."""
    p = at(BODY(turn=0, lean=lean, crouch=crouch, step=step),
           ARMS(Shoulder_R=J(pitch=-16, yaw=-8), Arm_R=J(pitch=-28, yaw=-open_, roll=-22), Hand_R=J(flex=flex),
                Shoulder_L=J(pitch=-16, yaw=8), Arm_L=J(pitch=-28, yaw=open_, roll=22), Hand_L=J(flex=flex)))
    return p.merged(legs) if legs is not None else p


def tendril_yank():
    """7 ticks: from the arms held out, a hard jerk back (t2) pulling the body in, leaning back into it."""
    keys = [(0.0, _out(lean=-2), None), (s(1), _out(pitch=84, lean=2, crouch=0.16), "slow"),
            (s(2.5), _pulled(lean=-14), "snap"), (s(7), _pulled(lean=-10, crouch=0.15), None)]
    return Clip("tendril_yank", s(7), keys, delays=SLASH_DELAYS)


def tendril_kick():
    """40 ticks, slow motion (a quarter of the speed): the right knee drawn up (t0-12), the foot driven straight
    into the body (lands at t16), the leg held out while the arms are flung out to the sides tearing its arms off
    with the filaments, then slowly back to the stance."""
    chamber = Pose(Thigh_R=J(pitch=104, yaw=-4, roll=-4), Leg_R=J(flex=122), Thigh_L=J(pitch=8, roll=4), Leg_L=J(flex=26),
                   Root=J(pitch=10, pos=(0, -0.02, -0.06)))
    strike = Pose(Thigh_R=J(pitch=92, yaw=-2, roll=-2), Leg_R=J(flex=4), Thigh_L=J(pitch=-6, roll=4), Leg_L=J(flex=18),
                  Root=J(pitch=18, pos=(0, -0.02, 0.04)))
    out = lambda spread, pitch: ARMS(Shoulder_R=J(pitch=-4, yaw=-10), Arm_R=J(pitch=pitch, yaw=-spread, roll=-30), Hand_R=J(flex=30),
                                     Shoulder_L=J(pitch=-4, yaw=10), Arm_L=J(pitch=pitch, yaw=spread, roll=30), Hand_L=J(flex=30))
    keys = [(0.0, _pulled(lean=-10, crouch=0.15), None),
            (s(12), _pulled(lean=-12, crouch=0.1, legs=chamber), "slow"),
            (s(16), _pulled(lean=-16, crouch=0.08, open_=30, legs=strike), "snap"),
            (s(22), at(BODY(turn=0, lean=-16, crouch=0.08), out(70, 70)).merged(strike), None),
            (s(30), at(BODY(turn=0, lean=-14, crouch=0.08), out(88, 64)).merged(strike), None),
            (s(40), at(BODY(turn=0, lean=-4, crouch=0.13), out(60, 50)).merged(
                Pose(Thigh_R=J(pitch=40, roll=-6), Leg_R=J(flex=60), Thigh_L=J(pitch=12, roll=6), Leg_L=J(flex=30))), "slow")]
    return Clip("tendril_kick", s(40), keys, delays=SOFT_DELAYS)


def _folded(k):
    """Kicked in the stomach: folded forward round the foot, head down, legs trailing (k 0..1)."""
    return G(Root=J(pitch=-14 * k), Torso=J(pitch=-22 * k), Chest=J(pitch=-20 * k), Head=J(pitch=-12 * k),
             Shoulder_R=J(), Arm_R=J(pitch=30 * k, yaw=10), Hand_R=J(flex=30),
             Shoulder_L=J(), Arm_L=J(pitch=30 * k, yaw=-10), Hand_L=J(flex=30),
             Thigh_R=J(pitch=40 * k + 6, roll=-4), Leg_R=J(flex=20 + 30 * k), Thigh_L=J(pitch=50 * k + 4, roll=4), Leg_L=J(flex=24 + 30 * k))


def tendril_kicked():
    """The target round the kick, in slow motion (24 ticks): folding forward over the foot."""
    keys = [(0.0, _folded(0.15), None), (s(6), _folded(0.8), "snap"), (s(24), _folded(1.0), None)]
    return Clip("tendril_kicked", s(24), keys, delays=SOFT_DELAYS, grounded=False)


TENDRIL = [tendril_cast, tendril_hold, tendril_slam, tendril_retract, tendril_stunned, tendril_yank, tendril_kick, tendril_kicked]
