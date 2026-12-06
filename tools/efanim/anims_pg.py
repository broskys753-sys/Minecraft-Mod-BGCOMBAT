"""Ability 2 - Explosive Pursuit & Grab (v0.10): the player's and the target's clips.

Activation 1: pg_pose1 (arms spread and pulled BACK behind the torso) -> pg_propel (explosion behind: shot ~8
blocks forward) -> pg_blast (brake, hands crossed in front, both arms thrust forward: the big explosion).
Activation 2: pg_pursuit (crouch, explosion behind, catapulted at the target) -> pg_grab_spin (the hand closes on
the foot, then 3 s of spin while advancing) -> pg_throw (brake, wind, fling: released at tick 4, recovery).
Target: pg_blasted (blown away, then hanging stunned in the air), pg_grabbed (hanging by the right foot, swung
round; authored in the holder's model frame, its right ankle always on its own origin = the holder's hand),
pg_thrown (the flight).
"""
import math
import numpy as np
from author import Pose, J, Clip
from anims_m1 import G, _look, SOFT_DELAYS, DELAYS

CATCH = 0.30      # catch: reach, grip, tug (ticks 0-5)
SPIN = 3.00       # the spin (ticks 6-65)
RELEASE = 0.20    # release inside pg_throw (tick 4)
TURNS_DEG = 3180  # Root yaw of the spin: fast from the start and accelerating, 9 turns less 60 deg
BLAST_IMPACT = 0.45  # pg_blast: the explosion (tick 9)


SPIN_START = 600.0  # deg/s right after the catch (then it keeps accelerating, ~1640 deg/s at the end)


def spin_angle(t):
    a = (TURNS_DEG - SPIN_START * SPIN) / SPIN ** 2
    return SPIN_START * t + a * t * t


# ------------------------------------------------------------------ activation 1
def _pose1(k=1.0, t=0.0):
    """Arms spread to the sides, elbows a little bent, pulled BACK behind the torso (not a cross): the chest is
    thrown open, the torso leans forward, feet apart and knees bent - ready for the explosion behind."""
    return G(Root=J(pitch=-12 * k, pos=(0.0, -0.02 * k, -0.10 * k)), Torso=J(pitch=-6 * k), Chest=J(pitch=4 * k + t * 0.5), Head=J(pitch=-14 * k),
             Shoulder_R=J(pitch=-14 * k, yaw=-12 * k), Shoulder_L=J(pitch=-14 * k, yaw=12 * k),
             Arm_R=J(pitch=-44 * k + t, yaw=10 * k, roll=-62 * k), Hand_R=J(flex=36 * k + 10),
             Arm_L=J(pitch=-44 * k - t, yaw=-10 * k, roll=62 * k), Hand_L=J(flex=36 * k + 10),
             Thigh_R=J(pitch=34 * k, yaw=8 * k, roll=-12 * k), Leg_R=J(flex=48 * k), Thigh_L=J(pitch=14 * k, yaw=-8 * k, roll=12 * k), Leg_L=J(flex=40 * k))


def pg_pose1():
    """0.6 s: the player stops, opens the arms and draws them back behind the body; a short tense hold."""
    keys = [(0.00, G(), None), (0.25, _pose1(0.85), "slow"), (0.40, _pose1(1.0, 2.0), None), (0.50, _pose1(1.0, -2.5), None),
            (0.60, _pose1(1.0, 3.0), None)]
    return Clip("pg_pose1", 0.60, keys, delays=SOFT_DELAYS)


def _propel(k):
    return G(Root=J(pitch=-36 - 3 * k, pos=(0.0, 0.0, -0.10)), Torso=J(pitch=-6), Chest=J(pitch=-2), Head=J(pitch=-28),
             Shoulder_R=J(pitch=-10, yaw=-8), Shoulder_L=J(pitch=-10, yaw=8),
             Arm_R=J(pitch=-62 - 4 * k, yaw=6, roll=-44), Hand_R=J(flex=30), Arm_L=J(pitch=-60 + 4 * k, yaw=-6, roll=44), Hand_L=J(flex=30),
             Thigh_R=J(pitch=56 - 6 * k, roll=-6), Leg_R=J(flex=70), Thigh_L=J(pitch=-34 + 6 * k, roll=6), Leg_L=J(flex=30))


def pg_propel():
    """The explosion behind shoves the body forward: it pitches into the push, the arms are swept back by it,
    the front knee comes up and the back leg trails (held for the ~8 blocks)."""
    keys = [(0.00, _pose1(1.0), None), (0.06, _propel(0), "snap"), (0.25, _propel(1), None), (0.45, _propel(0), None), (0.70, _propel(1), None)]
    return Clip("pg_propel", 0.70, keys, delays=SOFT_DELAYS)


def pg_blast():
    """Out of the rush: the body brakes and straightens, feet planted wide (0.15); both arms come in front of the
    chest and cross, wrists over each other, the torso turning into them (0.32); then both arms are thrust
    straight forward together, palms out, the whole body behind them - the explosion (tick 9); hold; recover."""
    brake = G(Root=J(pitch=8, pos=(0.0, -0.10, -0.16)), Torso=J(pitch=2), Chest=J(pitch=4), Head=J(pitch=-6),
              Arm_R=J(pitch=10, roll=-30), Hand_R=J(flex=50), Arm_L=J(pitch=10, roll=30), Hand_L=J(flex=50),
              Thigh_R=J(pitch=-12, yaw=8, roll=-16), Leg_R=J(flex=20), Thigh_L=J(pitch=46, yaw=-8, roll=14), Leg_L=J(flex=66))
    cross = G(Root=J(yaw=10, pitch=-4, pos=(0.0, 0.0, -0.18)), Torso=J(pitch=-4, yaw=4), Chest=J(pitch=-6, yaw=6), Head=J(pitch=4),
              Shoulder_R=J(pitch=10, yaw=18), Shoulder_L=J(pitch=10, yaw=-18),
              Arm_R=J(pitch=78, yaw=44, roll=-6), Hand_R=J(flex=88), Arm_L=J(pitch=82, yaw=-40, roll=6), Hand_L=J(flex=84),
              Thigh_R=J(pitch=36, yaw=8, roll=-14), Leg_R=J(flex=60), Thigh_L=J(pitch=26, yaw=-8, roll=14), Leg_L=J(flex=56))
    thrust = G(Root=J(pitch=-12, pos=(0.0, 0.10, -0.14)), Torso=J(pitch=-6), Chest=J(pitch=-4), Head=J(pitch=-4),
               Shoulder_R=J(pitch=16, yaw=22), Shoulder_L=J(pitch=16, yaw=-22),
               Arm_R=J(pitch=90, yaw=-6, roll=-2), Hand_R=J(flex=0), Arm_L=J(pitch=90, yaw=6, roll=2), Hand_L=J(flex=0),
               Thigh_R=J(pitch=50, yaw=8, roll=-10), Leg_R=J(flex=70), Thigh_L=J(pitch=-24, yaw=-6, roll=10), Leg_L=J(flex=14))
    hold = thrust.merged(Pose(Root=J(pitch=-10, pos=(0.0, 0.08, -0.13)), Arm_R=J(pitch=88, yaw=-6), Arm_L=J(pitch=88, yaw=6)))
    keys = [(0.00, _propel(0), None), (0.15, brake, "slow"), (0.32, cross, None), (BLAST_IMPACT, thrust, "snap"),
            (0.70, hold, None), (1.00, G(Root=J(pos=(0, 0, -0.04)), Arm_R=J(pitch=30, roll=-10), Arm_L=J(pitch=30, roll=10)), None),
            (1.20, G(), None)]
    return Clip("pg_blast", 1.20, keys, delays=DELAYS)


# ------------------------------------------------------------------ activation 2
def pg_pursuit():
    """Second press: the body dips, legs loaded, torso forward, then an explosion behind catapults it at the
    target: leaning hard toward it, the right arm reaching low and forward for its foot, left arm back (held)."""
    dip = G(Root=J(pitch=-22, pos=(0.0, 0.0, -0.26)), Torso=J(pitch=-8), Chest=J(pitch=-6), Head=J(pitch=-18),
            Arm_R=J(pitch=20, yaw=-10, roll=-14), Hand_R=J(flex=40), Arm_L=J(pitch=-30, roll=16), Hand_L=J(flex=50),
            Thigh_R=J(pitch=70, roll=-8), Leg_R=J(flex=100), Thigh_L=J(pitch=30, roll=8), Leg_L=J(flex=80))

    def FLY(k):
        return G(Root=J(pitch=-34 - 3 * k, pos=(0.0, 0.0, -0.06)), Torso=J(pitch=-4), Chest=J(pitch=-2), Head=J(pitch=-24),
                 Shoulder_R=J(pitch=16, yaw=18), Arm_R=J(pitch=96 + 4 * k, yaw=-12, roll=-6), Hand_R=J(flex=6),
                 Arm_L=J(pitch=-56 - 4 * k, roll=26), Hand_L=J(flex=30),
                 Thigh_R=J(pitch=40 - 4 * k, roll=-6), Leg_R=J(flex=60), Thigh_L=J(pitch=-30 + 4 * k, roll=6), Leg_L=J(flex=36))
    keys = [(0.00, G(), None), (0.10, dip, "snap"), (0.20, FLY(0), "snap"), (0.45, FLY(1), None), (0.75, FLY(0), None), (1.05, FLY(1), None)]
    return Clip("pg_pursuit", 1.05, keys, delays=SOFT_DELAYS)


def SPIN_LEAN(k):
    return 14 + 16 * k


def _spin_body(k, phase):
    """Turning on itself like a hammer thrower while moving forward: leaning back against the pull, the holding
    arm out (compensating the lean), the left arm out for balance, head straight in line with the body, the
    feet stepping round with the turn."""
    step = math.sin(phase)
    return G(Torso=J(pitch=3 + 3 * k), Chest=J(pitch=3 + 3 * k), Head=J(pitch=0, yaw=0, roll=0),
             Shoulder_R=J(pitch=8, yaw=14), Arm_R=J(pitch=80 - SPIN_LEAN(k) - 2 * (3 + 3 * k), yaw=-14, roll=-6), Hand_R=J(flex=10),
             Arm_L=J(pitch=24 + 10 * k, yaw=10, roll=62 + 12 * k), Hand_L=J(flex=24),
             Thigh_R=J(pitch=30 + 16 * step, yaw=6, roll=-12), Leg_R=J(flex=40 + 20 * max(0, step)),
             Thigh_L=J(pitch=30 - 16 * step, yaw=-6, roll=12), Leg_L=J(flex=40 + 20 * max(0, -step)))


def spin_root(t, k):
    from author import rx, rz
    return rz(math.radians(spin_angle(t))) @ rx(math.radians(SPIN_LEAN(k)))


def pg_grab_spin():
    """0-0.12 the right hand stretches down to the foot, 0.15 it closes round it, a hard tug brings the body into
    the swing (0.30); then exactly 3 s of spin on itself, accelerating (keyed every tick, 20 fps)."""
    reach = G(Root=J(pitch=-26, pos=(0, 0, -0.10)), Torso=J(pitch=-8), Chest=J(pitch=-4), Head=J(pitch=-6),
              Shoulder_R=J(pitch=16, yaw=18), Arm_R=J(pitch=86, yaw=-12, roll=-8), Hand_R=J(flex=2),
              Arm_L=J(pitch=-40, roll=30), Hand_L=J(flex=30),
              Thigh_R=J(pitch=40, roll=-8), Leg_R=J(flex=60), Thigh_L=J(pitch=-10, roll=8), Leg_L=J(flex=30))
    grip = reach.merged(Pose(Arm_R=J(pitch=80, yaw=-12, roll=-8), Hand_R=J(flex=14)))
    tug = _spin_body(0, 0).merged(Pose(Root=J(pitch=SPIN_LEAN(0)), Arm_R=J(pitch=64, yaw=-14, roll=-6), Hand_R=J(flex=20)))
    keys = [(0.00, G(Root=J(pitch=-30)), None), (0.10, reach, None), (0.15, grip, "snap"), (0.20, grip, None), (CATCH, tug, None)]
    prev = (0.0, 0.0, 0.0)
    for i in range(1, int(round(SPIN * 20)) + 1):
        t = i / 20.0
        k = min(1.0, t / 2.2)
        y, pch, r = _euler(spin_root(t, k), prev)
        prev = (y, pch, r)
        keys.append((CATCH + t, _spin_body(k, math.radians(spin_angle(t)) * 1.0).merged(Pose(Root=J(yaw=y, pitch=pch, roll=r))), None))
    return Clip("pg_grab_spin", CATCH + SPIN, keys, delays={}, fps=20)


def pg_throw():
    """The spin brakes hard (the held body on the right), the arm is drawn across, then the whole body whips round
    to the front and the arm flings out forward: the foot is let go at 0.20 s (tick 4); follow-through, recovery."""
    y, pch, r = _euler(spin_root(SPIN, 1.0))
    y -= 360.0 * round(y / 360.0)
    brake = _spin_body(1, 0).merged(Pose(Root=J(yaw=y, pitch=pch, roll=r)))
    wind = _spin_body(1, 0).merged(Pose(Root=J(yaw=-40, pitch=16, roll=-4), Torso=J(yaw=-10), Chest=J(yaw=-14),
                                        Arm_R=J(pitch=40, yaw=-40, roll=-14), Hand_R=J(flex=34)))
    fling = G(Root=J(yaw=14, pitch=-10, roll=2), Torso=J(pitch=-4, yaw=8), Chest=J(pitch=-4, yaw=12), Head=J(pitch=-6),
              Shoulder_R=J(pitch=18, yaw=26), Arm_R=J(pitch=100, yaw=-40, roll=-4), Hand_R=J(flex=0),
              Arm_L=J(pitch=-30, roll=40), Hand_L=J(flex=30),
              Thigh_R=J(pitch=-20, roll=-8), Leg_R=J(flex=20), Thigh_L=J(pitch=40, roll=8), Leg_L=J(flex=60))
    follow = fling.merged(Pose(Root=J(yaw=36, pitch=-8, roll=4), Arm_R=J(pitch=86, yaw=-50, roll=-4), Hand_R=J(flex=10)))
    keys = [(0.00, brake, None), (0.10, wind, None), (RELEASE, fling, "snap"), (0.40, follow, None),
            (0.65, G(Root=J(yaw=10, pos=(0, 0, -0.04)), Arm_R=J(pitch=40, roll=-14), Hand_R=J(flex=30)), None), (0.90, G(), None)]
    return Clip("pg_throw", 0.90, keys, delays={}, fps=20)


# ------------------------------------------------------------------ target
def pg_blasted():
    """Hit by the big explosion: thrown back, folded round the chest; then hanging in the air STUNNED, dizzy like
    the dash punch's stun: head lolling in circles, body swaying on soft knees, arms dangling (held ~3 s)."""
    jolt = Pose(Root=J(pitch=-30, pos=(0, -0.10, 0.0)), Torso=J(pitch=-14), Chest=J(pitch=-12), Head=J(pitch=30),
                Arm_R=J(pitch=70, yaw=10, roll=-20), Hand_R=J(flex=30), Arm_L=J(pitch=70, yaw=-10, roll=20), Hand_L=J(flex=30),
                Thigh_R=J(pitch=60, roll=-8), Leg_R=J(flex=50), Thigh_L=J(pitch=70, roll=8), Leg_L=J(flex=60))

    def SWAY(side, k=1.0):
        return G(Root=J(yaw=4 * side, pitch=2, roll=7 * side * k, pos=(0.0, -0.06, -0.06)),
                 Torso=J(pitch=4, roll=-3 * side), Chest=J(pitch=6, roll=-4 * side),
                 Head=J(pitch=16, yaw=10 * side, roll=-16 * side * k),
                 Arm_R=J(pitch=6 - 4 * side, roll=-10 + 6 * side), Hand_R=J(flex=24),
                 Arm_L=J(pitch=6 + 4 * side, roll=10 + 6 * side), Hand_L=J(flex=24),
                 Thigh_R=J(pitch=10, yaw=10, roll=-8 + 4 * side), Leg_R=J(flex=36),
                 Thigh_L=J(pitch=10, yaw=-10, roll=8 + 4 * side), Leg_L=J(flex=36))
    keys = [(0.00, Pose(), None), (0.05, jolt, "snap"), (0.28, jolt.merged(Pose(Root=J(pitch=-18))), None)]
    for i in range(1, 13):
        keys.append((0.28 + i * 0.24, SWAY(1 if i % 2 else -1, 0.8 + 0.2 * (i % 3) / 2), None))
    return Clip("pg_blasted", 0.28 + 12 * 0.24, keys, delays=SOFT_DELAYS, grounded=False)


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


def _euler(R, prev=None):
    """Decompose R = rz(yaw) @ rx(pitch) @ ry(roll) (author.char_rot order) into degrees, unwrapped next to prev."""
    pitch = math.degrees(math.asin(max(-1.0, min(1.0, R[2, 1]))))
    yaw = math.degrees(math.atan2(-R[0, 1], R[1, 1]))
    roll = math.degrees(math.atan2(-R[2, 0], R[2, 2]))
    if prev is not None:
        yaw += 360.0 * round((prev[0] - yaw) / 360.0)
        roll += 360.0 * round((prev[2] - roll) / 360.0)
    return yaw, pitch, roll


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


def _attacker_frames():
    """The holder's (ground-bound) pose at every tick of the grab: pg_grab_spin 0..66 then pg_throw 1..8."""
    a = pg_grab_spin()
    b = pg_throw()
    a.bind_ground(_rig())
    b.bind_ground(_rig())
    out = [a.pose_at(i / 20.0) for i in range(int(round((CATCH + SPIN) * 20)) + 1)]
    out += [b.pose_at(i / 20.0) for i in range(1, 9)]
    return out


def pg_grabbed():
    """Caught by the right foot, then swung round: the body is flung outward along the swing (centrifugal, with
    a little sag - it starts half out, it never drags on the ground), its front toward the holder, the arms
    flailing over the head, the free leg kicking, the held leg straight. Keyed every tick in step with
    pg_grab_spin; the right ankle is always on the entity origin (= the holder's hand)."""
    frames = _attacker_frames()
    keys = [(0.00, pg_blasted().pose_at(1.2), None)]
    prev = None
    for i, ap in enumerate(frames):
        if i < 3:
            continue
        t = i / 20.0
        ts = max(0.0, t - CATCH)
        w = min(0.94, 0.55 + ts / 1.4) if t <= CATCH + SPIN else 0.94
        osc = math.sin(ts * 2 * math.pi * 1.6)
        p, prev = _hang_rot(target_rotation(ap, w), 18 * osc, 30 * math.sin(ts * 9.1), prev)
        keys.append((t, p, "snap" if i == 3 else None))
    return Clip("pg_grabbed", (len(frames) - 1) / 20.0, keys, delays={}, grounded=False, fps=20)


def pg_thrown():
    """Flung away: head first, stretched out and turning slowly, arms and legs trailing (held for the flight)."""
    def FLY(k):
        return Pose(Root=J(pitch=-70 + 10 * k, roll=8 * k, yaw=6 * k), Torso=J(pitch=6), Chest=J(pitch=8), Head=J(pitch=-30 + 6 * k),
                    Arm_R=J(pitch=-20 - 10 * k, yaw=-10, roll=-50), Hand_R=J(flex=30), Arm_L=J(pitch=-26 + 10 * k, yaw=10, roll=56), Hand_L=J(flex=30),
                    Thigh_R=J(pitch=-14 + 10 * k, roll=-10), Leg_R=J(flex=40), Thigh_L=J(pitch=10 - 8 * k, roll=12), Leg_L=J(flex=60))
    keys = [(0.00, pg_grabbed().pose_at(CATCH + SPIN + RELEASE), None), (0.10, FLY(0), "snap")]
    for i in range(1, 8):
        keys.append((0.10 + i * 0.32, FLY(i % 2), None))
    return Clip("pg_thrown", 0.10 + 7 * 0.32, keys, delays=SOFT_DELAYS, grounded=False)


PG = [pg_pose1, pg_propel, pg_blast, pg_pursuit, pg_grab_spin, pg_throw, pg_blasted, pg_grabbed, pg_thrown]


def hand_table():
    """Right hand (char space x right, y forward, z up, rig units) at every tick of pg_grab_spin then pg_throw
    up to RELEASE (ground-bound, as exported)."""
    out = []
    a = pg_grab_spin()
    a.bind_ground(_rig())
    for i in range(int(round((CATCH + SPIN) * 20)) + 1):
        out.append(joint_point(a.pose_at(i / 20.0), *HAND_R))
    b = pg_throw()
    b.bind_ground(_rig())
    for i in range(1, int(round(RELEASE * 20)) + 1):
        out.append(joint_point(b.pose_at(i / 20.0), *HAND_R))
    return out


if __name__ == "__main__":
    vals = []
    for p in hand_table():
        vals += ["%.3ff" % v for v in p]
    print("    static final float[] HAND = {")
    for i in range(0, len(vals), 12):
        print("            " + ", ".join(vals[i:i + 12]) + ",")
    print("    };")
