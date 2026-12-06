"""Ability 2 - Explosive Sky Grab (v0.8): the player's and the target's clips.

Player: sky_uppercut (explosive rising uppercut), sky_pursuit (blast-propelled flight up to the target),
sky_grab_spin (catch the foot + 3 s spin on itself), sky_throw (brake, wind, fling, release).
Target: sky_launched (thrown straight up, arched back, arms open, legs up), sky_grabbed (hanging by the right
foot, swung round: the body flies outward more and more, arms and free leg flail), then blast_flying for the
throw and Epic Fight's knockdown for the landing and getting up.

The grab is a real link: the Java side puts the target's entity origin exactly on the player's right hand,
using HAND_TABLE (the hand position at every tick of sky_grab_spin + sky_throw, computed here with the same
FK the clips use), and sky_grabbed keeps the target's right ankle exactly on its own origin.
"""
import math
import numpy as np
from author import Pose, J, Clip
from anims_m1 import G, _look, CHARGE, SOFT_DELAYS, DELAYS

# ------------------------------------------------------------------ timing (shared with the Java side)
CATCH = 0.30      # catch: reach, grip, tug (ticks 0-5)
SPIN = 3.00       # the spin (ticks 6-65)
RELEASE = 0.20    # release inside sky_throw (tick 4)
TURNS_DEG = 2100  # total Root yaw of the spin: accelerating, ends 60 deg short of a full turn (hand on the right)


def spin_angle(t):
    """Root yaw (deg, + = turning left / counter-clockwise from above) t seconds into the spin."""
    a = (TURNS_DEG - 360 * SPIN) / SPIN ** 2
    return 360 * t + a * t * t


# ------------------------------------------------------------------ player
def sky_uppercut():
    """0-0.15 the body drops low, right fist down by the hip, right shoulder back; 0.15-0.40 deeper load, weight on
    the bent legs, the fist trembles with fire; 0.40-0.50 the body explodes upward onto the toes and the right fist
    drives straight up past the face (impact tick 10); the arm stays up, then the body comes down."""
    crouch = G(Root=J(yaw=-28, pitch=-12, pos=(0.02, 0.02, -0.20)), Torso=J(pitch=-6, yaw=-8), Chest=J(pitch=-6, yaw=-10),
               Head=_look(-28, -8, -10, -24),
               Shoulder_R=J(pitch=-6, yaw=-14), Arm_R=J(pitch=-8, yaw=-4, roll=-14), Hand_R=J(flex=118),
               Arm_L=J(pitch=58, yaw=-24, roll=6), Hand_L=J(flex=60),
               Thigh_R=J(pitch=46, yaw=12, roll=-8), Leg_R=J(flex=84), Thigh_L=J(pitch=60, yaw=-6, roll=8), Leg_L=J(flex=86))
    load = crouch.merged(Pose(Root=J(yaw=-34, pitch=-14, roll=-3, pos=(0.03, 0.02, -0.26)), Arm_R=J(pitch=-14, yaw=-6, roll=-16),
                              Thigh_R=J(pitch=54, yaw=12, roll=-8), Leg_R=J(flex=96), Thigh_L=J(pitch=66, yaw=-6, roll=8), Leg_L=J(flex=96)))
    tremble = load.merged(Pose(Root=J(yaw=-35, pitch=-14, roll=-4, pos=(0.032, 0.02, -0.265)), Arm_R=J(pitch=-16, yaw=-7, roll=-17)))
    up = G(Root=J(yaw=22, pitch=8, roll=2, pos=(0.0, 0.06, 0.10)), Torso=J(pitch=6, yaw=6), Chest=J(pitch=8, yaw=8),
           Head=J(pitch=-30, yaw=-10),
           Shoulder_R=J(pitch=16, yaw=18), Arm_R=J(pitch=168, yaw=-18, roll=-6), Hand_R=J(flex=14),
           Arm_L=J(pitch=-30, roll=24), Hand_L=J(flex=40),
           Thigh_R=J(pitch=-14, roll=-4), Leg_R=J(flex=8), Thigh_L=J(pitch=10, roll=4), Leg_L=J(flex=20))
    hold = up.merged(Pose(Root=J(yaw=20, pitch=7, pos=(0.0, 0.05, 0.08)), Arm_R=J(pitch=164, yaw=-16, roll=-6), Hand_R=J(flex=18)))
    keys = [(0.00, G(), None), (0.15, crouch, "slow"), (0.32, load, None), (0.40, tremble, None),
            (0.49, up, "snap"),                         # impact, tick 10
            (0.78, hold, None),
            (1.00, G(Root=J(yaw=8, pos=(0.0, 0.02, -0.04)), Arm_R=J(pitch=70, yaw=-10, roll=-14), Hand_R=J(flex=50),
                     Thigh_L=J(pitch=20), Leg_L=J(flex=30)), None),
            (1.25, G(), None)]
    return Clip("sky_uppercut", 1.25, keys, delays=DELAYS)


def sky_pursuit():
    """A second explosion under the feet: a deep squat for an instant, then the body shoots up toward the target,
    stretched out and tilted toward it, right arm reaching ahead with the hand open to grab, left arm swept back,
    legs trailing (held: the flight lasts until the catch)."""
    squat = G(Root=J(pitch=-20, pos=(0.0, 0.0, -0.28)), Torso=J(pitch=-8), Chest=J(pitch=-8), Head=J(pitch=-20),
              Arm_R=J(pitch=-30, roll=-20), Hand_R=J(flex=50), Arm_L=J(pitch=-30, roll=20), Hand_L=J(flex=50),
              Thigh_R=J(pitch=80, roll=-10), Leg_R=J(flex=110), Thigh_L=J(pitch=80, roll=10), Leg_L=J(flex=110))

    def FLY(k):
        return G(Root=J(pitch=-24 - 3 * k, yaw=-6, pos=(0.0, 0.0, 0.0)), Torso=J(pitch=-4), Chest=J(pitch=-4 + 2 * k),
                 Head=J(pitch=-34),
                 Shoulder_R=J(pitch=14, yaw=16), Arm_R=J(pitch=150 + 4 * k, yaw=-12, roll=-8), Hand_R=J(flex=6),
                 Arm_L=J(pitch=-50 - 4 * k, roll=26), Hand_L=J(flex=30),
                 Thigh_R=J(pitch=-14 + 4 * k, roll=-6), Leg_R=J(flex=24 + 6 * k), Thigh_L=J(pitch=6 - 4 * k, roll=6), Leg_L=J(flex=44 - 6 * k))
    keys = [(0.00, G(), None), (0.08, squat, "snap"), (0.18, FLY(0), "snap"), (0.45, FLY(1), None), (0.75, FLY(0), None),
            (1.05, FLY(1), None), (1.35, FLY(0), None), (1.60, FLY(1), None)]
    return Clip("sky_pursuit", 1.60, keys, delays=SOFT_DELAYS, grounded=False)


def _spin_pose(k):
    """Spinning on itself in the air like a hammer thrower: the whole body leans obliquely back and a little to the
    side, against the pull of the body it swings (the lean grows with the speed), right arm out in front holding
    the foot (elbow almost straight), left arm out to the side for balance, legs spread and bent. The head stays
    straight, in line with the body (no looking around). k (0..1) = how fast."""
    return G(Root=J(pitch=SPIN_LEAN(k), roll=SPIN_ROLL(k)), Torso=J(pitch=3 + 3 * k), Chest=J(pitch=3 + 3 * k),
             Head=J(pitch=0, yaw=0, roll=0),
             Shoulder_R=J(pitch=8, yaw=14), Arm_R=J(pitch=SPIN_ARM(k), yaw=-14, roll=-6), Hand_R=J(flex=12),
             Arm_L=J(pitch=24 + 10 * k, yaw=10, roll=62 + 12 * k), Hand_L=J(flex=24),
             Thigh_R=J(pitch=30 + 6 * k, yaw=6, roll=-14 - 4 * k), Leg_R=J(flex=44), Thigh_L=J(pitch=4 + 6 * k, yaw=-6, roll=16 + 4 * k), Leg_L=J(flex=54))


def SPIN_LEAN(k):
    """Root pitch while spinning: leaning back obliquely, 18 deg at the start, 36 at full speed."""
    return 18 + 18 * k


def SPIN_ARM(k):
    """The holding arm compensates the lean: it stays pointed outward (slightly down), away from the body, so the
    swung target keeps clear of the player."""
    return 80 - SPIN_LEAN(k) - 2 * (3 + 3 * k)


def SPIN_ROLL(k):
    return -5 - 5 * k


SPIN_AXIS_TILT = 55.0   # the spin axis leans back this much (deg): the target goes round in a steep, almost vertical circle


def _euler(R, prev=None):
    """Decompose R = rz(yaw) @ rx(pitch) @ ry(roll) (author.char_rot order) into degrees, unwrapped next to prev."""
    pitch = math.degrees(math.asin(max(-1.0, min(1.0, R[2, 1]))))
    yaw = math.degrees(math.atan2(-R[0, 1], R[1, 1]))
    roll = math.degrees(math.atan2(-R[2, 0], R[2, 2]))
    if prev is not None:
        yaw += 360.0 * round((prev[0] - yaw) / 360.0)
        roll += 360.0 * round((prev[2] - roll) / 360.0)
    return yaw, pitch, roll


def spin_root(t):
    """Root rotation t s into the spin: tilt the axis back (ramping in over 0.6 s), turn about it."""
    from author import rx, rz
    ramp = min(1.0, t / 0.6)
    ramp = ramp * ramp * (3 - 2 * ramp)
    return rx(math.radians(SPIN_AXIS_TILT * ramp)) @ rz(math.radians(spin_angle(t)))


def _spin_body(k):
    """The body while it spins on the oblique axis: straight along the axis like a drill, head in line with it,
    the holding arm straight out at right angles to the body, the left arm out for balance, legs together and
    slightly bent, trailing."""
    return G(Torso=J(pitch=2), Chest=J(pitch=2), Head=J(pitch=0, yaw=0, roll=0),
             Shoulder_R=J(pitch=8, yaw=12), Arm_R=J(pitch=86, yaw=-10, roll=-4), Hand_R=J(flex=6),
             Arm_L=J(pitch=30 + 10 * k, yaw=10, roll=70 + 10 * k), Hand_L=J(flex=24),
             Thigh_R=J(pitch=14, roll=-6), Leg_R=J(flex=30 + 6 * k), Thigh_L=J(pitch=4, roll=8), Leg_L=J(flex=40 + 6 * k))


def sky_grab_spin():
    """0-0.12 the right arm stretches to the foot, 0.12-0.18 the hand closes on it, 0.18-0.30 a hard tug brings the
    body into the hanging position; then 3 s of spin on an OBLIQUE axis (leaning back 55 deg): the whole body
    turns like a drill on its own long axis, accelerating (6 turns less 60 deg), the arm straight out at right
    angles: the held target goes round in a steep circle, over the head and below the feet. Keyed every tick
    (20 fps export) so the hand stays exactly on the curve the Java side follows."""
    reach = G(Root=J(pitch=-14, pos=(0, 0, 0)), Torso=J(pitch=-4), Chest=J(pitch=-2), Head=J(pitch=-10),
              Shoulder_R=J(pitch=16, yaw=18), Arm_R=J(pitch=120, yaw=-14, roll=-8), Hand_R=J(flex=2),
              Arm_L=J(pitch=-40, roll=30), Hand_L=J(flex=30),
              Thigh_R=J(pitch=10, roll=-8), Leg_R=J(flex=30), Thigh_L=J(pitch=-10, roll=8), Leg_L=J(flex=40))
    grip = reach.merged(Pose(Arm_R=J(pitch=112, yaw=-14, roll=-8), Hand_R=J(flex=8)))
    tug = _spin_body(0).merged(Pose(Root=J(pitch=0), Arm_R=J(pitch=80, yaw=-12, roll=-6), Hand_R=J(flex=20)))
    keys = [(0.00, G(Root=J(pitch=-20), Arm_R=J(pitch=145, yaw=-12, roll=-8), Hand_R=J(flex=6), Arm_L=J(pitch=-50, roll=26),
                     Thigh_R=J(pitch=-10), Leg_R=J(flex=28), Thigh_L=J(pitch=4), Leg_L=J(flex=40)), None),
            (0.10, reach, None), (0.15, grip, "snap"), (0.20, grip, None), (0.25, tug, None), (CATCH, tug, None)]
    n = int(round(SPIN * 20))
    prev = (0.0, 0.0, 0.0)
    for i in range(1, n + 1):
        t = i / 20.0
        k = min(1.0, t / 2.2)
        y, pch, r = _euler(spin_root(t), prev)
        prev = (y, pch, r)
        keys.append((CATCH + t, _spin_body(k).merged(Pose(Root=J(yaw=y, pitch=pch, roll=r))), None))
    return Clip("sky_grab_spin", CATCH + SPIN, keys, delays={}, grounded=False, fps=20)


def sky_throw():
    """The spin brakes hard with the held body on the right (Root yaw -60, = where the spin ended), the arm is
    drawn back across, then the whole body whips round to the front and the arm flings out forward and up:
    the foot is let go at 0.20 s (tick 4); follow-through, then the body falls, arms up."""
    y, pch, r = _euler(spin_root(SPIN))
    y -= 360.0 * round(y / 360.0)
    brake = _spin_body(1).merged(Pose(Root=J(yaw=y, pitch=pch, roll=r)))
    wind = _spin_body(1).merged(Pose(Root=J(yaw=-40, pitch=22, roll=-6), Torso=J(yaw=-10), Chest=J(yaw=-14),
                                     Arm_R=J(pitch=40, yaw=-40, roll=-14), Hand_R=J(flex=34)))
    fling = G(Root=J(yaw=14, pitch=-10, roll=2), Torso=J(pitch=-4, yaw=8), Chest=J(pitch=-4, yaw=12), Head=J(pitch=-6),
              Shoulder_R=J(pitch=18, yaw=26), Arm_R=J(pitch=118, yaw=-40, roll=-4), Hand_R=J(flex=0),
              Arm_L=J(pitch=-30, roll=40), Hand_L=J(flex=30),
              Thigh_R=J(pitch=-20, roll=-8), Leg_R=J(flex=20), Thigh_L=J(pitch=30, roll=8), Leg_L=J(flex=50))
    follow = fling.merged(Pose(Root=J(yaw=36, pitch=-8, roll=4), Arm_R=J(pitch=96, yaw=-50, roll=-4), Hand_R=J(flex=10)))
    fall = G(Root=J(pitch=4), Arm_R=J(pitch=40, roll=-40), Hand_R=J(flex=30), Arm_L=J(pitch=40, roll=40), Hand_L=J(flex=30),
             Thigh_R=J(pitch=20), Leg_R=J(flex=40), Thigh_L=J(pitch=-4), Leg_L=J(flex=30), Head=J(pitch=16))
    keys = [(0.00, brake, None), (0.10, wind, None), (RELEASE, fling, "snap"), (0.38, follow, None), (0.80, fall, None)]
    return Clip("sky_throw", 0.80, keys, delays={}, grounded=False, fps=20)


# ------------------------------------------------------------------ target
def sky_launched():
    """Thrown straight up by the uppercut: the chin snaps up, the body arches back, the arms fly open, the legs
    come up; then it turns slowly backward in the air (held)."""
    jolt = Pose(Root=J(pitch=26, pos=(0, -0.06, 0.0)), Torso=J(pitch=10), Chest=J(pitch=12), Head=J(pitch=-40),
                Arm_R=J(pitch=40, yaw=-10, roll=-70), Hand_R=J(flex=30), Arm_L=J(pitch=40, yaw=10, roll=70), Hand_L=J(flex=30),
                Thigh_R=J(pitch=40, roll=-8), Leg_R=J(flex=50), Thigh_L=J(pitch=56, roll=8), Leg_L=J(flex=60))

    def UP(k):
        return Pose(Root=J(pitch=44 + 18 * k, roll=4 * k), Torso=J(pitch=10), Chest=J(pitch=12), Head=J(pitch=-24),
                    Arm_R=J(pitch=60 + 10 * k, yaw=-10, roll=-80), Hand_R=J(flex=20), Arm_L=J(pitch=70 - 10 * k, yaw=10, roll=80), Hand_L=J(flex=24),
                    Thigh_R=J(pitch=50 + 8 * k, roll=-10), Leg_R=J(flex=64), Thigh_L=J(pitch=66 - 8 * k, roll=10), Leg_L=J(flex=50))
    keys = [(0.00, Pose(), None), (0.05, jolt, "snap"), (0.20, UP(0), None), (0.55, UP(1), None), (0.85, UP(0.4), None),
            (1.20, UP(1), None), (1.55, UP(0.3), None), (1.90, UP(1), None), (2.25, UP(0.4), None), (2.60, UP(1), None)]
    return Clip("sky_launched", 2.60, keys, delays=SOFT_DELAYS, grounded=False)


def sky_thrown():
    """Flung away from the spin: released head first, the body stretched out and turning slowly, arms and legs
    trailing back; held for the whole flight (Epic Fight's knockdown plays on landing)."""
    def FLY(k):
        return Pose(Root=J(pitch=-70 + 10 * k, roll=8 * k, yaw=6 * k, pos=(0, 0.0, 0.0)), Torso=J(pitch=6), Chest=J(pitch=8),
                    Head=J(pitch=-30 + 6 * k),
                    Arm_R=J(pitch=-20 - 10 * k, yaw=-10, roll=-50), Hand_R=J(flex=30), Arm_L=J(pitch=-26 + 10 * k, yaw=10, roll=56), Hand_L=J(flex=30),
                    Thigh_R=J(pitch=-14 + 10 * k, roll=-10), Leg_R=J(flex=40), Thigh_L=J(pitch=10 - 8 * k, roll=12), Leg_L=J(flex=60))
    keys = [(0.00, sky_grabbed().pose_at(CATCH + SPIN + RELEASE), None), (0.10, FLY(0), "snap")]
    for i in range(1, 8):
        keys.append((0.10 + i * 0.32, FLY(i % 2), None))
    return Clip("sky_thrown", 0.10 + 7 * 0.32, keys, delays=SOFT_DELAYS, grounded=False)


_RIG = None


def _rig():
    global _RIG
    if _RIG is None:
        import rig as R
        import os
        _RIG = R.Rig(os.environ.get("BIPED_JSON", "/home/claude/ef_ref/biped.json"))
    return _RIG


def joint_point(pose, joint, off=(0, 0, 0)):
    from author import local_matrices
    r = _rig()
    g = r.fk(local_matrices(r, pose))
    rest = r.bind[joint][:3, 3] + np.array(off)
    return (g[joint] @ r.bind_inv[joint] @ np.r_[rest, 1.0])[:3]


ANKLE_R = ("Leg_R", (0, 0, -0.30))
HAND_R = ("Tool_R", (0, 0, -0.04))


def _hang(pitch, roll, arms, legs):
    """Hanging by the right ankle (which is put exactly on the entity origin), body pitched back by `pitch`
    (180 = straight down, 90 = straight out horizontally, away from the facing)."""
    p = Pose(Root=J(pitch=pitch, roll=roll), Torso=J(pitch=-4), Chest=J(pitch=-4), Head=J(pitch=-30),
             Thigh_R=J(pitch=0, roll=4), Leg_R=J(flex=0),
             Thigh_L=J(pitch=legs, roll=14), Leg_L=J(flex=40 + abs(legs) * 0.6),
             Arm_R=J(pitch=150 + arms, yaw=-6, roll=-26 - arms * 0.3), Hand_R=J(flex=20),
             Arm_L=J(pitch=150 - arms, yaw=6, roll=26 + arms * 0.3), Hand_L=J(flex=20))
    a = joint_point(p, *ANKLE_R)
    p["Root"]["px"], p["Root"]["py"], p["Root"]["pz"] = -a[0], -a[1], -a[2]
    return p


def _attacker_frames():
    """The attacker's pose at every tick of the grab: sky_grab_spin 0..66 then sky_throw 1..8."""
    a = sky_grab_spin()
    b = sky_throw()
    out = [a.pose_at(i / 20.0) for i in range(int(round((CATCH + SPIN) * 20)) + 1)]
    out += [b.pose_at(i / 20.0) for i in range(1, 9)]
    return out


def _hang_rot(R, arms, legs, prev):
    """Hanging by the right ankle (exactly on the entity origin) with the body oriented by R (char space of the
    attacker's model = the target's, the target entity taking the attacker's model yaw)."""
    y, pch, r = _euler(R, prev)
    p = Pose(Root=J(yaw=y, pitch=pch, roll=r), Torso=J(pitch=-4), Chest=J(pitch=-4), Head=J(pitch=-30),
             Thigh_R=J(pitch=0, roll=4), Leg_R=J(flex=0),
             Thigh_L=J(pitch=legs, roll=14), Leg_L=J(flex=40 + abs(legs) * 0.6),
             Arm_R=J(pitch=150 + arms, yaw=-6, roll=-26 - arms * 0.3), Hand_R=J(flex=20),
             Arm_L=J(pitch=150 - arms, yaw=6, roll=26 + arms * 0.3), Hand_L=J(flex=20))
    a = joint_point(p, *ANKLE_R)
    p["Root"]["px"], p["Root"]["py"], p["Root"]["pz"] = -a[0], -a[1], -a[2]
    return p, (y, pch, r)


def target_rotation(att_pose, w):
    """Where the swung body points: outward from the spin axis through the hand (centrifugal) blended with
    straight down (gravity) by w; its front faces the axis."""
    from author import char_rot
    hand = joint_point(att_pose, *HAND_R)
    root = joint_point(att_pose, "Root")
    ch = att_pose.get("Root", {})
    axis = char_rot(ch.get("pitch", 0.0), ch.get("yaw", 0.0), ch.get("roll", 0.0)) @ np.array([0, 0, 1.0])
    v = hand - root
    radial = v - axis * float(v @ axis)
    if np.linalg.norm(radial) < 1e-3:
        radial = np.array([v[0], v[1], 0.0])
    radial = radial / np.linalg.norm(radial)
    up = w * radial + (1 - w) * np.array([0, 0, -1.0])
    up = up / np.linalg.norm(up)
    front = -radial - up * float(-radial @ up)
    if np.linalg.norm(front) < 1e-3:
        front = np.array([-v[0], -v[1], 0.0]) - up * float(np.array([-v[0], -v[1], 0.0]) @ up)
    front = front / np.linalg.norm(front)
    right = np.cross(front, up)
    return np.column_stack([right, front, up])


def sky_grabbed():
    """Caught by the right foot, then swung round the player's oblique axis: the body is flung outward along the
    swing more and more (centrifugal, plus a little sag), its front toward the axis, the arms flailing out over
    the head, the free leg kicking, the held leg straight. Keyed every tick in step with sky_grab_spin; the
    right ankle is always on the entity origin (= the player's hand)."""
    frames = _attacker_frames()
    keys = [(0.00, sky_launched().pose_at(0.55).merged(Pose()), None)]
    prev = None
    for i, ap in enumerate(frames):
        if i < 3:
            continue
        t = i / 20.0
        ts = max(0.0, t - CATCH)
        w = min(0.92, 0.15 + ts / 1.6) if t <= CATCH + SPIN else 0.92
        osc = math.sin(ts * 2 * math.pi * 1.6)
        p, prev = _hang_rot(target_rotation(ap, w), 18 * osc, 30 * math.sin(ts * 9.1), prev)
        keys.append((t, p, "snap" if i == 3 else None))
    return Clip("sky_grabbed", (len(frames) - 1) / 20.0, keys, delays={}, grounded=False, fps=20)


SKY = [sky_uppercut, sky_pursuit, sky_grab_spin, sky_throw, sky_launched, sky_grabbed, sky_thrown]


def hand_table():
    """Right hand position (char space x=right, y=forward, z=up, rig units) at every tick of sky_grab_spin
    (0..CATCH+SPIN) followed by sky_throw up to RELEASE."""
    out = []
    a = sky_grab_spin()
    a.bind_ground(_rig())
    n = int(round((CATCH + SPIN) * 20))
    for i in range(n + 1):
        out.append(joint_point(a.pose_at(i / 20.0), *HAND_R))
    b = sky_throw()
    b.bind_ground(_rig())
    for i in range(1, int(round(RELEASE * 20)) + 1):
        out.append(joint_point(b.pose_at(i / 20.0), *HAND_R))
    return out


if __name__ == "__main__":
    # Java table for the server (rig units, x right, y forward, z up)
    vals = []
    for p in hand_table():
        vals += ["%.3ff" % v for v in p]
    print("    static final float[] HAND = {")
    for i in range(0, len(vals), 12):
        print("            " + ", ".join(vals[i:i + 12]) + ",")
    print("    };")
