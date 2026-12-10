"""Ability 2 - sky skewer (key X, the blade demon). Replaces the tendrils.

sky_kick    : 16 ticks: sunk low and wound round (t3-5), then the right leg driven straight up in a rising kick, the
              body up on the other leg (the foot at the top at t7, the hit), held a moment, down to the stance
sky_leap    : 12 ticks: thrown up through the air at it - the body long and diagonal, the right arm and its blade
              driven ahead, the left arm back, the legs trailing
sky_skewer  : loop: up in the air with it on the right blade - the right arm out level ahead, the blade through the
              body, the left arm back, the knees drawn up
sky_ready   : 14 ticks (hanging at the top): down into position under it - sunk low, wound up, the right blade drawn
              back low, the left arm out ahead, the head up at it; coiled tighter at the end, ready to spring
sky_spin    : loop, 4 ticks a turn: the same, the whole body turning head over heels round the side (X) axis through
              the hips - a forward somersault, very fast (the body on the blade goes round with it)
sky_whirled : loop, 4 ticks a turn (the one on the blade): slumped over the blade, limbs hanging, turning over and over
              backwards round its hips - in step with the spin of the one holding it
sky_throw   : 14 ticks: the arm swung down and forward, flinging the body off the blade at the ground; then falling
sky_land    : 10 ticks: down on the ground in a crouch, up to the stance
sky_tumble  : loop, 8 ticks a turn (the one kicked up): tumbling head over heels, the limbs flung out
"""
from author import Pose, J, Clip
from anims_bl import STANCE, BODY, ARMS, at, SLASH_DELAYS, s
from anims_m1 import SOFT_DELAYS


def _legs(rt, rf, lt, lf, rroll=-4, lroll=4):
    return Pose(Thigh_R=J(pitch=rt, roll=rroll), Leg_R=J(flex=rf), Thigh_L=J(pitch=lt, roll=lroll), Leg_L=J(flex=lf))


def _crouch(turn):
    p = at(BODY(turn=turn, lean=18, crouch=0.36, step=0.3),
           ARMS(Shoulder_R=J(pitch=4, yaw=-6), Arm_R=J(pitch=20, yaw=-30, roll=-30), Hand_R=J(flex=60),
                Shoulder_L=J(pitch=4, yaw=6), Arm_L=J(pitch=40, yaw=20, roll=20), Hand_L=J(flex=70)))
    return p.merged(Pose(Head=J(pitch=10, yaw=-turn * 0.5)))


def _kick(up=145.0, lean=-24.0):
    """Up on the left leg, the right leg straight up, the arms out for balance."""
    p = at(BODY(turn=-6, lean=lean, crouch=0.04, step=0.0),
           ARMS(Shoulder_R=J(pitch=-6, yaw=-10), Arm_R=J(pitch=40, yaw=-70, roll=-20), Hand_R=J(flex=20),
                Shoulder_L=J(pitch=-6, yaw=10), Arm_L=J(pitch=50, yaw=60, roll=20), Hand_L=J(flex=24)))
    return p.merged(_legs(up, 0, -10, 6)).merged(Pose(Head=J(pitch=24, yaw=0)))


def sky_kick():
    keys = [(0.0, STANCE(), None), (s(3), _crouch(30), "slow"), (s(5), _crouch(40).merged(_legs(30, 70, 10, 50)), None),
            (s(7), _kick(), "snap"), (s(10), _kick(140, -20), None), (s(16), STANCE(), "slow")]
    return Clip("sky_kick", s(16), keys, delays=SLASH_DELAYS)


def _thrust(lean=30.0):
    """The body long, the right arm and blade driven ahead, the left back, legs trailing."""
    p = at(BODY(turn=-10, lean=lean, crouch=0.0, step=0.0),
           ARMS(Shoulder_R=J(pitch=-10, yaw=-4), Arm_R=J(pitch=96, yaw=4, roll=-4), Hand_R=J(flex=0),
                Shoulder_L=J(pitch=4, yaw=6), Arm_L=J(pitch=-40, yaw=20, roll=30), Hand_L=J(flex=30)))
    return p.merged(_legs(-24, 40, 10, 20)).merged(Pose(Head=J(pitch=lean * 0.7, yaw=6)))


def sky_leap():
    keys = [(0.0, _crouch(10), None), (s(2), _thrust(34), "snap"), (s(12), _thrust(30), None)]
    return Clip("sky_leap", s(12), keys, delays=SLASH_DELAYS, grounded=False)


def _skewer(k=0.0, root_yaw=0.0):
    """In the air, the body on the right blade out level ahead; the knees drawn up."""
    p = at(BODY(turn=-4, lean=6, crouch=0.0, step=0.0),
           ARMS(Shoulder_R=J(pitch=-8, yaw=-6), Arm_R=J(pitch=92 + k, yaw=2, roll=-4), Hand_R=J(flex=2),
                Shoulder_L=J(pitch=2, yaw=6), Arm_L=J(pitch=-30, yaw=30, roll=40), Hand_L=J(flex=40)))
    p = p.merged(_legs(48 + k * 2, 80, 30 - k, 70)).merged(Pose(Head=J(pitch=4, yaw=4)))
    if root_yaw:
        p = p.merged(Pose(Root=J(pitch=-3, yaw=root_yaw)))
    return p


def sky_skewer():
    keys = [(0.0, _skewer(0), None), (s(5), _skewer(3), None), (s(10), _skewer(0), None)]
    return Clip("sky_skewer", s(10), keys, loop=True, grounded=False, delays=SOFT_DELAYS)


def _ready(k):
    """Sunk low under it, wound up: the right blade drawn back low, the left arm ahead, the head up at it."""
    p = at(BODY(turn=24 + 8 * k, lean=22 + 6 * k, crouch=0.40 + 0.06 * k, step=0.32),
           ARMS(Shoulder_R=J(pitch=8, yaw=-8), Arm_R=J(pitch=-34 - 10 * k, yaw=-26, roll=-24), Hand_R=J(flex=10),
                Shoulder_L=J(pitch=-4, yaw=6), Arm_L=J(pitch=70, yaw=34, roll=10), Hand_L=J(flex=20)))
    return p.merged(Pose(Head=J(pitch=34 + 6 * k, yaw=-14)))


def sky_ready():
    keys = [(0.0, STANCE(), None), (s(4), _ready(0), "snap"), (s(10), _ready(0.6), "slow"), (s(14), _ready(1.0), None)]
    return Clip("sky_ready", s(14), keys, delays=SLASH_DELAYS)


SPIN_TICKS = 4


def sky_spin():
    """One forward somersault every SPIN_TICKS round the hips, in quarter keys (each a short, straight step)."""
    keys = [(s(i * SPIN_TICKS / 4), _skewer(0).merged(Pose(Root=J(pitch=-90 * i))), None) for i in range(5)]
    return Clip("sky_spin", s(SPIN_TICKS), keys, loop=True, grounded=False)


def _whirled(i):
    return Pose(Root=J(pitch=90 * i), Torso=J(pitch=16), Chest=J(pitch=14), Head=J(pitch=-30, yaw=8),
                Shoulder_R=J(pitch=4), Arm_R=J(pitch=-6, yaw=-24, roll=-30), Hand_R=J(flex=30),
                Shoulder_L=J(pitch=4), Arm_L=J(pitch=10, yaw=30, roll=34), Hand_L=J(flex=40),
                Thigh_R=J(pitch=26, roll=-8), Leg_R=J(flex=50), Thigh_L=J(pitch=8, roll=8), Leg_L=J(flex=30))


def sky_whirled():
    keys = [(s(i * SPIN_TICKS / 4), _whirled(i), None) for i in range(5)]
    return Clip("sky_whirled", s(SPIN_TICKS), keys, loop=True, grounded=False)


def sky_throw():
    down = at(BODY(turn=6, lean=40, crouch=0.0, step=0.0),
              ARMS(Shoulder_R=J(pitch=-4, yaw=-2), Arm_R=J(pitch=24, yaw=-6, roll=-10), Hand_R=J(flex=6),
                   Shoulder_L=J(pitch=0, yaw=6), Arm_L=J(pitch=-20, yaw=30, roll=40), Hand_L=J(flex=40)))
    fall = at(BODY(turn=0, lean=8, crouch=0.0, step=0.0),
              ARMS(Shoulder_R=J(pitch=-10), Arm_R=J(pitch=60, yaw=-50, roll=-30), Hand_R=J(flex=20),
                   Shoulder_L=J(pitch=-10), Arm_L=J(pitch=60, yaw=50, roll=30), Hand_L=J(flex=20)))
    keys = [(0.0, _skewer(0, root_yaw=0.01), None), (s(2), _skewer(-30).merged(Pose(Root=J(pitch=-14))), "slow"),
            (s(4), down.merged(_legs(-20, 30, 20, 40)), "snap"), (s(8), down.merged(_legs(10, 40, 30, 50)), None),
            (s(14), fall.merged(_legs(30, 50, 20, 40)), "slow")]
    return Clip("sky_throw", s(14), keys, delays=SLASH_DELAYS, grounded=False)


def sky_land():
    keys = [(0.0, _crouch(0).merged(_legs(60, 100, 40, 90)), None), (s(3), _crouch(0), None), (s(10), STANCE(), "slow")]
    return Clip("sky_land", s(10), keys, delays=SOFT_DELAYS)


def _tumble(k):
    """Head over heels: the root pitched round by k quarter turns, the limbs flung out."""
    return Pose(Root=J(pitch=-90 * k, pos=(0, 0.9, 0)), Torso=J(pitch=-10), Chest=J(pitch=-8), Head=J(pitch=-20),
                Shoulder_R=J(pitch=-10), Arm_R=J(pitch=120, yaw=-50, roll=-40), Hand_R=J(flex=30),
                Shoulder_L=J(pitch=-10), Arm_L=J(pitch=120, yaw=50, roll=40), Hand_L=J(flex=30),
                Thigh_R=J(pitch=40, roll=-10), Leg_R=J(flex=60), Thigh_L=J(pitch=20, roll=10), Leg_L=J(flex=40))


def sky_tumble():
    keys = [(s(i * 2), _tumble(i), None) for i in range(5)]
    return Clip("sky_tumble", s(8), keys, loop=True, grounded=False)


# ---------------------------------------------------------------- the final (the slam would kill)
def _hauling(k=0.0):
    """Hanging in the air, both arms raised high over the head, fists clenched, hauling the filaments up."""
    p = at(BODY(turn=0, lean=-6 - 4 * k, crouch=0.0, step=0.0),
           ARMS(Shoulder_R=J(pitch=-14, yaw=-6), Arm_R=J(pitch=168 - 18 * k, yaw=-16, roll=-10), Hand_R=J(flex=40 + 30 * k),
                Shoulder_L=J(pitch=-14, yaw=6), Arm_L=J(pitch=168 - 18 * k, yaw=16, roll=10), Hand_L=J(flex=40 + 30 * k)))
    return p.merged(_legs(14, 24, 6, 18)).merged(Pose(Head=J(pitch=-34)))


def sky_f_pull():
    """10 ticks: the arms thrown up over the head - hauling it up by the filaments - and held up, pulling."""
    keys = [(0.0, _hauling(0), None), (s(3), _hauling(1), "snap"), (s(6), _hauling(0.3), None), (s(10), _hauling(0.7), "slow")]
    return Clip("sky_f_pull", s(10), keys, grounded=False, delays=SOFT_DELAYS)


def _tucked(k=1.0):
    """The knees drawn up to the chest, coiled to strike down; the arms still up, holding it by the filaments."""
    p = _hauling(0.6).merged(Pose(Torso=J(pitch=10 * k), Chest=J(pitch=8 * k), Head=J(pitch=-44)))
    return p.merged(_legs(40 + 75 * k, 40 + 85 * k, 38 + 74 * k, 42 + 82 * k, rroll=-10, lroll=10))


def sky_f_charge():
    keys = [(0.0, _hauling(0.6), None), (s(5), _tucked(1.0), "slow"), (s(8), _tucked(1.08), None)]
    return Clip("sky_f_charge", s(8), keys, grounded=False, delays=SOFT_DELAYS)


def _stomped():
    """Both legs driven straight down together, the toes down; the arms flung up and out by the kick."""
    p = at(BODY(turn=0, lean=-10, crouch=0.0, step=0.0),
           ARMS(Shoulder_R=J(pitch=-10, yaw=-14), Arm_R=J(pitch=150, yaw=-60, roll=-20), Hand_R=J(flex=10),
                Shoulder_L=J(pitch=-10, yaw=14), Arm_L=J(pitch=150, yaw=60, roll=20), Hand_L=J(flex=10)))
    return p.merged(_legs(-6, 0, -4, 0, rroll=-2, lroll=2)).merged(Pose(Head=J(pitch=-40)))


def sky_f_stomp():
    keys = [(0.0, _tucked(1.08), None), (s(2), _stomped(), "snap"), (s(6), _stomped(), None), (s(14), _skewer(0), "slow")]
    return Clip("sky_f_stomp", s(14), keys, grounded=False, delays=SLASH_DELAYS)


def _strung(k=0.0):
    """Hung up on the two filaments (one in the chest, one in the legs), stunned: lying flat on its back in the air,
    face up under his feet - the arms and the head hanging down off it, the legs hanging a little bent."""
    return Pose(Root=J(pitch=90 + 4 * k, roll=3 * k), Torso=J(pitch=-6), Chest=J(pitch=-4),
                Head=J(pitch=44 + 6 * k, yaw=10, roll=8),
                Shoulder_R=J(pitch=-6), Arm_R=J(pitch=-62 - 6 * k, yaw=-24, roll=-20), Hand_R=J(flex=18),
                Shoulder_L=J(pitch=-6), Arm_L=J(pitch=-56 + 6 * k, yaw=26, roll=20), Hand_L=J(flex=26),
                Thigh_R=J(pitch=-8, roll=-6), Leg_R=J(flex=30 + 6 * k), Thigh_L=J(pitch=-14, roll=6), Leg_L=J(flex=40 - 6 * k))


def sky_f_strung():
    keys = [(0.0, _strung(0), None), (s(5), _strung(1), None), (s(10), _strung(0), None)]
    return Clip("sky_f_strung", s(10), keys, loop=True, grounded=False, delays=SOFT_DELAYS)


# the slow motion of the final's film: the same moves, stretched
def sky_f_charge_slow():
    """22 ticks: the knees drawn up slowly to the chest (slow motion), held at the very end, quivering."""
    keys = [(0.0, _hauling(0.6), None), (s(14), _tucked(1.0), "slow"), (s(19), _tucked(1.1), None), (s(22), _tucked(1.12), None)]
    return Clip("sky_f_charge_slow", s(22), keys, grounded=False, delays=SOFT_DELAYS)


def sky_f_stomp_slow():
    """24 ticks: both legs driven down into it in slow motion (t0-8, the feet in it all the way), then - at full speed
    again - held, and back into the air pose."""
    keys = [(0.0, _tucked(1.12), None), (s(3), _tucked(0.6), "slow"), (s(8), _stomped(), "slow"), (s(14), _stomped(), None),
            (s(24), _skewer(0), "slow")]
    return Clip("sky_f_stomp_slow", s(24), keys, grounded=False, delays=SOFT_DELAYS)


def sky_f_strung_slow():
    """loop, 30 ticks: the strung, lying body swaying slowly (slow motion)."""
    keys = [(0.0, _strung(0), None), (s(15), _strung(1), None), (s(30), _strung(0), None)]
    return Clip("sky_f_strung_slow", s(30), keys, loop=True, grounded=False, delays=SOFT_DELAYS)


SKY = [sky_f_charge_slow, sky_f_stomp_slow, sky_f_strung_slow, sky_f_pull, sky_f_charge, sky_f_stomp, sky_f_strung, sky_kick, sky_ready, sky_whirled, sky_leap, sky_skewer, sky_spin, sky_throw, sky_land, sky_tumble]
