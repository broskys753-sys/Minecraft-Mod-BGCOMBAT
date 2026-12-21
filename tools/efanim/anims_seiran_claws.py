"""0.74: the first ability of Seiran's ultimate (Z while it runs), after the user's second film for it (30 frames a second,
tick = (frame - 4) / 1.5). Ticks = combat/SrPunishSystem.java; the film itself (cuts, light, ink) is client/fx/SrPunishFx.java.
  0-4 gathered; 4-16 off the ground, spinning over to the target; 17 the right claw down through it, 24 the left one across;
  28-37 crouched on it, tearing; 38-41 the leap back; 53 the dash, 56 he has it by the chest; 61 the claw from under, 66 bent
  over it; 76 the high kick, the foot held against its jaw till 108; 125 he straightens up before the camera, 141 the light in
  his right hand, 157 the burst and the stance; 176 in close: 183, 191, 197, 203, 207 its fists turned aside; 214 the right in
  its face, 221 and 228 the belly; 234-266 the claws of the dark; 272 the one that throws it; 283 both palms on its chest,
  290 let go; 296-306 the arms wheeling round; 310 the palms again, 323 the blow, held to 367; 369 the last of it.
sr_u1_victim is the target's, the whole move in one clip, on its back from LAND to GETUP."""
from author import Pose, J, Clip
from anims_m1 import G
from anims_pose import _arm, _w, P
from anims_seiran import STANCE, FAST_DELAYS, BARRAGE_DELAYS, s
from anims_seiran_combo import _lunge, _horse, reel

LEAP, SLASH1, SLASH2, BACKED, DASH, CLAW, KICK, LET = 4, 17, 24, 41, 53, 61, 76, 108
HAND, BURST, CLOSE, FACE, BELLY1, BELLY2 = 141, 157, 182, 214, 221, 228
DARK = (234, 238, 242, 246, 252, 256, 262, 266)
THROW, PALMS, FREE, WHEEL, THRUST, BLOW, BLAST, LAND, LEN = 272, 283, 290, 296, 310, 323, 369, 385, 430
GETUP, VLEN, MISS_LEN = 452, 468, 30


def _turned(p, pitch=0.0, lift=0.0, yaw=0.0, roll=0.0):
    """The same with the whole body turned over and off the ground."""
    r = dict(p["Root"], lift=lift)
    for c, v in (("pitch", pitch), ("yaw", yaw), ("roll", roll)):
        r[c] = r.get(c, 0.0) + v
    return p.merged(Pose(Root=r))


def _low(k=0.0):
    """F8: sunk, the fists drawn back at the hips."""
    return P(_w(turn=-10, lean=24 + 8 * k, crouch=0.8 + 0.1 * k), _arm("R", -34, yaw=0, roll=-34, flex=98), _arm("L", -30, yaw=0, roll=-34, flex=98)).merged(_horse(62, 34, 96)).merged(Pose(Head=J(pitch=14)))


def _claw_down(side, k=0.0):
    """A claw brought down across the ground before him, the other arm thrown back."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    legs = _lunge(84, 96, -38, 18) if side == "R" else Pose(Thigh_R=J(pitch=84, yaw=6, roll=-6), Leg_R=J(flex=96), Thigh_L=J(pitch=-38, yaw=-8, roll=6), Leg_L=J(flex=18))
    return P(_w(turn=(58 + 4 * k) * q, lean=58, crouch=1.02, fwd=0.14), _arm(side, 62 - 6 * k, yaw=42 + 6 * k, roll=-4, flex=10, sh=(16, 22)), _arm(o, -52, yaw=0, roll=-66, flex=24)).merged(legs).merged(
        Pose(Head=J(pitch=24, yaw=-20 * q)))


def _over(side, k=0.0):
    """F48-60: squatting on it, one arm torn up, the other down in it."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=34 * q, lean=62, crouch=1.06), _arm(side, 40, yaw=20, roll=-12, flex=20), _arm(o, 10, yaw=-30, roll=-116 + 6 * k, flex=62)).merged(_horse(96, 46, 124)).merged(Pose(Head=J(pitch=22, yaw=-10 * q)))


def _stride(side, k=1.0, arm=1.0):
    """The low run: 'side' = the leg in front; the body thrown forward."""
    q = 1 if side == "L" else -1
    o = "R" if side == "L" else "L"
    return P(_w(turn=20 * q, lean=56, crouch=0.62, fwd=0.1), _arm(o, 62 * arm, yaw=12, roll=-20, flex=84), _arm(side, -58 * arm, yaw=0, roll=-26, flex=66)).merged(
        Pose(**{"Thigh_" + side: J(pitch=88 * k, yaw=0, roll=4 * q), "Leg_" + side: J(flex=66), "Thigh_" + o: J(pitch=-48 * k, yaw=0, roll=-4 * q), "Leg_" + o: J(flex=30), "Head": J(pitch=34, yaw=-12 * q)}))


def _bent(k=0.0):
    """F100-110: bent over it, the right arm flung up behind him."""
    return P(_w(turn=56 - 8 * k, lean=66 - 10 * k, crouch=0.82), _arm("R", -66 + 10 * k, yaw=-14, roll=-70, flex=12), _arm("L", 58, yaw=26, roll=-10, flex=40)).merged(_lunge(74, 88, -34, 24)).merged(Pose(Head=J(pitch=30, yaw=-24)))


def _kick(k=0.0):
    """F118-135: side on, the body thrown back, the right leg straight out and up, the foot at its jaw."""
    return G(Root=J(yaw=74, pitch=0, roll=-10 - k, pos=(0, 0.04, 0)), Torso=J(roll=-26), Chest=J(roll=-20), Head=J(yaw=-64, roll=24, pitch=4), Arm_R=J(pitch=-6, roll=-50), Hand_R=J(flex=48), Arm_L=J(pitch=56, yaw=-30, roll=20), Hand_L=J(flex=96),
             Thigh_R=J(pitch=8, roll=-138 - 2 * k), Leg_R=J(flex=2 + 2 * k), Thigh_L=J(pitch=4, roll=8), Leg_L=J(flex=16))


def _wide(k=0.0):
    """F244-264: the stance in the burst: very wide and low, the left palm out low before him, the right behind his head."""
    return P(_w(turn=-46 - 2 * k, lean=20 + 2 * k, crouch=0.92), _arm("L", 74 + 3 * k, yaw=14, roll=-18, flex=16, sh=(6, 10)), _arm("R", 16, yaw=-34, roll=-100, flex=70)).merged(_lunge(74, 74, -48, 10)).merged(
        Pose(Head=J(pitch=8, yaw=34)))


def _guard(side, k=0.0):
    """Its fist turned aside: that forearm up before him, the other across his belly."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=24 * q, lean=2, crouch=0.46, fwd=0.04), _arm(side, 96, yaw=30, roll=-16, flex=104 - 10 * k), _arm(o, 48, yaw=34, roll=-18, flex=70)).merged(_horse(44, 26, 66)).merged(Pose(Head=J(pitch=2, yaw=-18 * q)))


def _push(side, k=0.0):
    """F293, F311: an open hand straight into its chest."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=44 * q, lean=12, crouch=0.5, fwd=0.08), _arm(side, 92, yaw=8, roll=-6, flex=2 + 10 * k, sh=(8, 18)), _arm(o, -14, yaw=0, roll=-46, flex=88)).merged(_lunge(52, 60, -30, 12)).merged(Pose(Head=J(pitch=4, yaw=-34 * q)))


def _fist(side, up, lean=26, crouch=0.7, deep=0.0):
    """A fist with the whole body behind it."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=56 * q, lean=lean, crouch=crouch, fwd=0.16 + deep, shift=-0.7 * q), _arm(side, up, yaw=12, roll=-8, flex=4, sh=(14, 20)), _arm(o, -42, yaw=-4, roll=-48, flex=72)).merged(_lunge(70, 80, -40, 10)).merged(
        Pose(Head=J(pitch=lean * 0.5, yaw=-34 * q)))


def _wind(side, lean=14, crouch=0.6, high=False):
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=-54 * q, lean=lean, crouch=crouch), _arm(side, 60 if high else -30, yaw=-34, roll=-84 if high else -40, flex=116), _arm(o, 78, yaw=24, roll=-14, flex=78)).merged(_lunge(50, 70, -30, 26)).merged(Pose(Head=J(yaw=40 * q)))


def _swing(side, up, lean, crouch):
    """A claw swung flat through it, the arm carried on across him."""
    q = 1 if side == "R" else -1
    o = "L" if side == "R" else "R"
    return P(_w(turn=60 * q, lean=lean, crouch=crouch, fwd=0.14), _arm(side, up, yaw=34, roll=-10, flex=12, sh=(14, 22)), _arm(o, -50, yaw=-10, roll=-76, flex=26)).merged(_lunge(64, 74, -38, 14)).merged(
        Pose(Head=J(pitch=lean * 0.4, yaw=-36 * q)))


def _palms(reach=1.0, k=0.0):
    """F430-445, F492-552: both palms, one over the other, driven out; a long low lunge."""
    return P(_w(turn=8, lean=20 + 10 * reach, crouch=0.92, fwd=0.10 + 0.16 * reach), _arm("R", 92 - k, yaw=10, roll=-2, flex=4 + 40 * (1 - reach), sh=(8, 16)), _arm("L", 70 - k, yaw=12, roll=-2, flex=4 + 40 * (1 - reach), sh=(4, 16))).merged(
        _lunge(92, 88, -50, 4)).merged(Pose(Head=J(pitch=16)))


def _hips(k=0.0):
    """F460: both palms gathered at the hips."""
    return P(_w(turn=-20, lean=8 + 6 * k, crouch=0.72), _arm("R", -24, yaw=14, roll=-28, flex=104), _arm("L", -10, yaw=24, roll=-22, flex=108)).merged(_horse(60, 34, 88)).merged(Pose(Head=J(pitch=0, yaw=14)))


def _tall(a, b):
    """F192-212: upright; b = 0 the left arm across his chest .. 1 both hanging."""
    return P(_w(turn=a, lean=0, crouch=0.14), _arm("R", 10 + 4 * b, yaw=0, roll=-22 - 6 * b, flex=28), _arm("L", 14 + 84 * (1 - b), yaw=40 * (1 - b), roll=-20 - 6 * b, flex=24 + 70 * (1 - b)))


def _keys():
    k = []

    def key(t, pose, shape=None):
        k.append((s(t), pose, shape))

    key(0, STANCE())
    key(2.8, _low())
    key(3.6, _low(1.0))
    # ---- 4: up, twice round in the air, the arms flung out
    tuck = G(Root=J(), Torso=J(pitch=-18), Chest=J(pitch=-14), Head=J(pitch=4), Arm_R=J(pitch=30, roll=-40), Hand_R=J(flex=80), Arm_L=J(pitch=30, roll=40), Hand_L=J(flex=80), Thigh_R=J(pitch=70, roll=-10), Leg_R=J(flex=96),
             Thigh_L=J(pitch=34, roll=10), Leg_L=J(flex=80))
    open_ = G(Root=J(), Torso=J(pitch=-10, yaw=10), Chest=J(pitch=-8, yaw=14), Head=J(pitch=-16), Arm_R=J(pitch=14, roll=-92), Hand_R=J(flex=12), Arm_L=J(pitch=10, roll=86), Hand_L=J(flex=16), Thigh_R=J(pitch=44, roll=-14), Leg_R=J(flex=70),
              Thigh_L=J(pitch=-14, roll=12), Leg_L=J(flex=52))
    key(LEAP + 1.2, _turned(tuck, -20, 1.0, 60), "snap")
    key(8, _turned(open_, -24, 2.3, 270), None)
    key(12, _turned(open_, -30, 2.7, 520), None)
    key(15.4, _turned(open_.merged(Pose(Arm_R=J(pitch=150, yaw=-10, roll=-50), Hand_R=J(flex=40), Arm_L=J(pitch=40, roll=60))), -34, 1.9, 700), None)
    R = lambda p: _turned(p, 0, p["Root"].get("lift", 0.0), 720)      # twice round: so it stays
    # ---- 17, 24: the two claws
    key(SLASH1 + 0.4, R(_claw_down("R")), "snap")
    key(20.4, R(_claw_down("R", 0.8)))
    up = P(_w(turn=38, lean=20, crouch=0.6), _arm("L", 140, yaw=-16, roll=-54, flex=40), _arm("R", 34, yaw=30, roll=-20, flex=60)).merged(_horse(58, 34, 84))
    key(22.8, R(up))
    key(SLASH2 + 0.4, R(_claw_down("L")), "snap")
    key(26.4, R(_claw_down("L", 0.8)))
    # ---- 28-37: on top of it
    for i, t in enumerate((29, 31.2, 33.4, 35.4)):
        key(t, _turned(R(_over("R" if i % 2 == 0 else "L")), 0, 0.30), "snap")
        key(t + 1.2, _turned(R(_over("R" if i % 2 == 0 else "L", 1.0)), 0, 0.30))
    key(37.4, _turned(R(P(_w(lean=10, crouch=0.7), _arm("R", -20, roll=-40, flex=40), _arm("L", -20, roll=-40, flex=40)).merged(_horse(60, 30, 90))), 0, 0.30))
    # ---- 38: back, off both feet
    key(39.4, _turned(R(open_.merged(Pose(Arm_R=J(pitch=70, roll=-50), Arm_L=J(pitch=70, roll=50), Thigh_L=J(pitch=60, roll=14)))), 10, 0.9), "snap")
    land = P(_w(turn=-30, lean=46, crouch=1.04), _arm("R", -34, yaw=0, roll=-70, flex=30), _arm("L", 46, yaw=10, roll=-20, flex=20)).merged(_lunge(96, 112, -40, 24)).merged(Pose(Head=J(pitch=30, yaw=16)))
    key(BACKED, R(land), "snap")
    prowl = P(_w(turn=-24, lean=26, crouch=0.74), _arm("R", -10, yaw=0, roll=-44, flex=70), _arm("L", 36, yaw=10, roll=-34, flex=66)).merged(_lunge(66, 84, -26, 34)).merged(Pose(Head=J(pitch=12, yaw=14)))
    key(45, R(prowl), "slow")
    key(50, R(prowl.merged(Pose(Head=J(pitch=8, yaw=8)))), "slow")
    key(52.4, R(_low(1.0)))
    key(DASH + 1, R(_stride("L")), "snap")
    # ---- 56: he has it under the arms, leans over it
    hold = lambda q: P(_w(turn=12, lean=22 + 24 * q, crouch=0.5 + 0.3 * q, fwd=0.04), _arm("R", 84 - 12 * q, yaw=24, roll=-18, flex=40), _arm("L", 78 - 12 * q, yaw=24, roll=-18, flex=44)).merged(_lunge(50, 60, -24, 20)).merged(Pose(Head=J(pitch=8 + 14 * q)))
    key(56, R(hold(0.0)), "snap")
    key(59.2, R(hold(1.0)), "slow")
    key(60.4, R(P(_w(turn=-52, lean=48, crouch=0.95), _arm("R", -30, yaw=-8, roll=-44, flex=60), _arm("L", 64, yaw=26, roll=-12, flex=70)).merged(_lunge(80, 96, -36, 30))))
    # ---- 61: the claw torn up through it, round behind him
    key(CLAW + 0.6, R(P(_w(turn=50, lean=20, crouch=0.5, fwd=0.12), _arm("R", 150, yaw=24, roll=-18, flex=10, sh=(18, 18)), _arm("L", -30, yaw=0, roll=-50, flex=60)).merged(_lunge(56, 66, -32, 12)).merged(Pose(Head=J(pitch=6, yaw=-30)))), "snap")
    key(64, R(_bent()), None)
    key(68, R(_bent(0.5)), "slow")
    # he turns, the knee drawn up
    key(71.4, R(P(_w(turn=-20, lean=14, crouch=0.5), _arm("R", 40, yaw=20, roll=-30, flex=80), _arm("L", 64, yaw=26, roll=-16, flex=80)).merged(_horse(46, 24, 70))))
    chamber = _kick().merged(Pose(Root=J(yaw=60, roll=2, pos=(0, -0.06, 0)), Torso=J(roll=-12), Chest=J(roll=-8), Thigh_R=J(pitch=60, roll=-66), Leg_R=J(flex=118), Head=J(yaw=-54, roll=12)))
    key(74.4, R(chamber))
    # ---- 76: the foot in its jaw, pressed, shivering
    key(KICK + 0.3, R(_kick()), "snap")
    for i in range(10):
        key(KICK + 3 + 3 * i, R(_kick(1.0 if i % 2 == 0 else 0.2)))
    key(LET - 0.6, R(_kick(0.4)))
    # ---- 108: carried through, down low with his back turned
    key(LET + 0.8, R(_kick().merged(Pose(Root=J(yaw=128, pitch=-10, roll=0), Thigh_R=J(pitch=40, roll=-86), Leg_R=J(flex=10), Torso=J(roll=-8), Chest=J(roll=-4), Head=J(yaw=-60, roll=0)))), "snap")
    crouch = P(_w(turn=0, lean=44, crouch=1.02), _arm("R", 24, yaw=0, roll=-40, flex=40), _arm("L", 30, yaw=0, roll=-40, flex=36)).merged(_horse(88, 34, 116)).merged(Pose(Head=J(pitch=24)))
    key(112, R(crouch), None)
    key(118, R(crouch.merged(Pose(Head=J(pitch=14)))), "slow")
    # ---- 125: upright, an arm drawn across, let fall (F192-212)
    key(124.4, R(_tall(26, 0.0)), None)
    key(128, R(_tall(18, 0.15)), "slow")
    key(133, R(_tall(-4, 0.9)), None)
    key(139.6, R(_tall(0, 1.0).merged(Pose(Head=J(pitch=8)))), "slow")
    # ---- 141: the light in the right hand, lifted beside his head
    glow = lambda q: P(_w(turn=10 + 24 * q, lean=2 - 4 * q, crouch=0.16 + 0.1 * q), _arm("R", 62 + 50 * q, yaw=20 - 20 * q, roll=-34 - 10 * q, flex=98 + 22 * q), _arm("L", 10, yaw=0, roll=-24, flex=24)).merged(Pose(Head=J(pitch=6 - 6 * q, yaw=-8 - 16 * q)))
    key(HAND, R(glow(0.0)), "snap")
    key(146, R(glow(0.15)), "slow")
    key(149.6, R(glow(1.0)), None)
    # F236: the other arm brought across, a step
    key(153.4, R(P(_w(turn=-30, lean=-4, crouch=0.34), _arm("R", 150, yaw=0, roll=-40, flex=96), _arm("L", 92, yaw=44, roll=-10, flex=92)).merged(Pose(Thigh_L=J(pitch=62, roll=6), Leg_L=J(flex=78), Thigh_R=J(pitch=2, roll=-10), Leg_R=J(flex=24)))), None)
    key(BURST, R(_wide()), "snap")
    for i in range(3):
        key(161 + 5 * i, R(_wide(1.0 if i % 2 == 0 else 0.0)), "slow")
    key(174.6, R(_wide(0.6)))
    key(178.4, R(_stride("L", 0.5, 0.5)), None)
    # ---- 183-207: its fists turned aside, a hand in its chest between them
    key(CLOSE, R(_guard("R")), "snap")
    key(186, R(_guard("R", 1.0)))
    key(189, R(_wind("L", 4, 0.46)))
    key(191, R(_push("L")), "snap")
    key(193.6, R(_push("L", 1.0)))
    key(196.4, R(_guard("L")), "snap")
    key(200, R(_guard("L", 1.0)))
    key(202.6, R(_push("R")), "snap")
    key(205, R(_push("R", 1.0)))
    key(207, R(_guard("R")), "snap")
    # ducked under the last of them (F317-320)
    key(209.6, R(P(_w(turn=-40, lean=30, crouch=0.95, shift=1.0), _arm("R", -20, yaw=-16, roll=-60, flex=90), _arm("L", 70, yaw=30, roll=-20, flex=60)).merged(_horse(76, 30, 106)).merged(Pose(Head=J(pitch=-4, yaw=24)))), "snap")
    key(212.6, R(_wind("R", 6, 0.7, True)))
    # ---- 214: the right in its face, all of him turned through
    key(FACE, R(_fist("R", 100, 18, 0.55)), "snap")
    key(216, R(_fist("R", 96, 16, 0.6)))
    key(219, R(P(_w(turn=78, lean=44, crouch=0.9), _arm("R", 40, yaw=50, roll=-10, flex=60), _arm("L", -40, yaw=-20, roll=-70, flex=50)).merged(_horse(70, 30, 98)).merged(Pose(Head=J(pitch=10, yaw=-50)))))
    key(BELLY1, R(_fist("L", 70, 40, 0.95, 0.06)), "snap")
    key(224, R(_fist("L", 72, 42, 0.95, 0.04)))
    key(226.4, R(_wind("R", 30, 0.9)))
    key(BELLY2, R(_fist("R", 72, 40, 0.95, 0.06)), "snap")
    key(231.4, R(_fist("R", 70, 36, 0.9, 0.02)))
    # ---- 234-266: the claws in the dark; between two of them he is seen as he is
    D = DARK
    key(D[0] - 1, R(_wind("R", 2, 0.4, True)))
    key(D[0] + 0.3, R(_swing("R", 112, 10, 0.4)), "snap")
    key(D[1] - 1, R(_wind("L", 30, 0.8)))
    key(D[1] + 0.3, R(_swing("L", 70, 44, 0.9)), "snap")
    key(D[2] - 1, R(_wind("R", -4, 0.4, True)))
    key(D[2] + 0.3, R(_swing("R", 136, 2, 0.3)), "snap")
    key(D[3] - 1.2, R(_wind("L", 10, 0.5, True)))
    key(D[3] + 0.3, R(_swing("L", 96, 24, 0.6)), "snap")
    # F379: up in the air, a knee driven over it
    key(249.6, _turned(R(open_.merged(Pose(Thigh_R=J(pitch=104, roll=-6), Leg_R=J(flex=100), Thigh_L=J(pitch=-20), Arm_R=J(pitch=160, roll=-40), Hand_R=J(flex=30), Arm_L=J(pitch=-20, roll=70)))), 0, 0.75), None)
    key(D[4] + 0.3, _turned(R(_swing("R", 84, 40, 0.5)), 0, 0.10), "snap")
    key(D[5] - 1, R(_wind("L", 10, 0.6, True)))
    key(D[5] + 0.3, R(_swing("L", 104, 14, 0.5)), "snap")
    key(258.6, R(P(_w(turn=-30, lean=-8, crouch=0.2), _arm("R", 172, yaw=0, roll=-20, flex=14), _arm("L", 70, yaw=20, roll=-20, flex=70)).merged(_horse(26, 18, 36))), None)
    key(260.6, R(P(_w(turn=40, lean=62, crouch=0.9), _arm("R", 44, yaw=20, roll=-6, flex=8), _arm("L", -30, yaw=0, roll=-60, flex=40)).merged(_lunge(84, 92, -36, 20))), "snap")
    key(D[6] + 0.3, R(_swing("R", 120, 6, 0.5)), "snap")
    key(D[7] - 1.6, R(_wind("L", 24, 0.8)))
    key(D[7] + 0.3, R(_fist("L", 84, 30, 0.8, 0.04)), "snap")
    key(269, R(_fist("L", 86, 32, 0.82, 0.04)))
    key(THROW - 1, R(_wind("R", 20, 0.8)))
    key(THROW, R(_fist("R", 92, 26, 0.7, 0.10)), "snap")
    key(276, R(_fist("R", 88, 22, 0.75, 0.0)), None)
    # ---- 277-283: after it, low, both hands at the hips; the palms set on its chest
    key(279, R(_stride("R", 0.8, 0.5)), None)
    key(281.4, R(_hips(1.0)))
    key(PALMS, R(_palms(0.55)), "snap")
    key(288.6, R(_palms(0.50, 1.0)), "slow")
    key(FREE, R(_palms(1.0)), "snap")
    key(295, R(_palms(0.96, 1.0)), "slow")
    # ---- 296-306: the arms wheeling (F448-460), gathered at the hips
    key(WHEEL + 1, R(P(_w(turn=20, lean=-4, crouch=0.4), _arm("R", 168, yaw=0, roll=-30, flex=20), _arm("L", 40, yaw=0, roll=-76, flex=20)).merged(_horse(44, 30, 66))), None)
    key(300, R(P(_w(turn=52, lean=-2, crouch=0.42), _arm("R", 60, yaw=40, roll=-40, flex=60), _arm("L", 150, yaw=-10, roll=-50, flex=30)).merged(_horse(46, 30, 68)).merged(Pose(Head=J(yaw=-30)))), None)
    key(304, R(P(_w(turn=-14, lean=0, crouch=0.56), _arm("R", 30, yaw=-10, roll=-70, flex=84), _arm("L", 44, yaw=10, roll=-60, flex=80)).merged(_horse(54, 32, 78))), None)
    key(307.4, R(_hips()), "slow")
    key(THRUST, R(_palms(0.45)), "slow")
    key(321.6, R(_palms(0.40, 1.0)), "slow")
    # ---- 323: driven through, held while everything stands still
    key(BLOW, R(_palms(1.0)), "snap")
    key(340, R(_palms(1.0, 1.0)), "slow")
    key(BLAST - 2, R(_palms(0.98)), "slow")
    key(BLAST, R(_palms(1.0, -4)), "snap")
    key(384, R(_palms(0.94, 1.0)), "slow")
    key(396, R(_tall(-6, 0.95)), "slow")
    key(412, R(_tall(0, 1.0)), "slow")
    key(LEN, R(STANCE()), "slow")
    return k


def sr_u1():
    return Clip("sr_u1", s(LEN), _keys(), delays=FAST_DELAYS)


def sr_u1_miss():
    """30 ticks: gathered, a claw through the empty air."""
    return Clip("sr_u1_miss", s(MISS_LEN), [(0.0, STANCE(), None), (s(4), _low(), None), (s(8), _wind("R", 20, 0.8, True), None), (s(11), _claw_down("R"), "snap"), (s(16), _claw_down("R", 0.8), None), (s(MISS_LEN), STANCE(), "slow")],
                delays=FAST_DELAYS)


def _laid(lift=0.0, pitch=90, arms=8, legs=2):
    return G(Root=J(pitch=pitch, lift=lift), Torso=J(pitch=-2), Chest=J(pitch=-2), Head=J(pitch=-4, yaw=24), Arm_R=J(pitch=arms, roll=-72), Hand_R=J(flex=16), Arm_L=J(pitch=arms + 4, roll=58), Hand_L=J(flex=34),
             Thigh_R=J(pitch=legs, roll=-14), Leg_R=J(flex=4), Thigh_L=J(pitch=legs + 12, roll=16), Leg_L=J(flex=26))


def _flung(pitch, o, lift=0.1):
    return G(Root=J(pitch=pitch, lift=lift), Torso=J(pitch=20 * o), Chest=J(pitch=18 * o), Head=J(pitch=26 * o), Arm_R=J(pitch=-20 + 70 * (1 - o), roll=-70), Hand_R=J(flex=20), Arm_L=J(pitch=-6 + 60 * (1 - o), roll=80),
             Hand_L=J(flex=26), Thigh_R=J(pitch=-14 + 34 * (1 - o), roll=-16), Leg_R=J(flex=34), Thigh_L=J(pitch=10 + 26 * (1 - o), roll=18), Leg_L=J(flex=52))


def _prone(lift=0.0, pitch=-90, arms=150):
    """On its face, turned away from him."""
    return G(Root=J(pitch=pitch, lift=lift, yaw=-180), Torso=J(pitch=2), Chest=J(pitch=4), Head=J(pitch=14, yaw=40), Arm_R=J(pitch=arms, roll=-30), Hand_R=J(flex=30), Arm_L=J(pitch=arms - 40, roll=50), Hand_L=J(flex=40),
             Thigh_R=J(pitch=0, roll=-12), Leg_R=J(flex=6), Thigh_L=J(pitch=10, roll=14), Leg_L=J(flex=20))


def sr_u1_victim():
    k = []

    def key(t, p, shape=None):
        k.append((s(t), p, shape))

    guard = reel(0, knees=0.35, arms=(52, 14, 100), step=14)
    key(0, guard)
    key(LEAP, guard)
    key(LEAP + 1.6, reel(20, head=14, knees=0.4, arms=(90, 30, 100), step=20), "snap")
    key(13, reel(26, head=34, knees=0.3, arms=(70, 34, 80), step=16))
    # ---- 17: beaten flat, 24 again; torn at
    key(SLASH1 + 0.6, _laid(0.0, 86, 30, 20), "snap")
    key(20, _laid(0.10, 82, 50, 34))
    key(22, _laid())
    key(SLASH2 + 0.6, _laid(0.06, 84, 60, 40), "snap")
    key(27, _laid())
    for i, t in enumerate((29.3, 31.5, 33.7, 35.7)):
        key(t, _laid(0.04, 84, 44 + 14 * (i % 2), 24 + 10 * (i % 2)), "snap")
        key(t + 1.4, _laid(0.0, 90, 16, 6))
    key(54.6, _laid())
    # ---- 56: pulled up by the chest, hanging back from his hands
    key(56.8, reel(44, head=40, knees=0.7, arms=(-6, 26, 14), step=10), "snap")
    key(60, reel(52, head=52, knees=0.9, arms=(-14, 30, 10), step=14))
    # ---- 61: the claw: thrown up, the arms over its head, then down on its feet again, its face hanging, turned away
    key(CLAW + 0.6, reel(60, turn=-20, head=58, knees=0.1, arms=(150, 40, 20), arms_l=(60, 70, 20), step=-8, lift=0.35), "snap")
    key(65, _turned(reel(10, head=10, knees=0.5, arms=(120, 46, 30), arms_l=(20, 60, 20), step=14, lift=0.12), 0, 0.12, -70))
    key(69, _turned(reel(-26, head=-24, knees=0.45, arms=(30, 50, 30), step=12), 0, 0.0, -120))
    key(75, _turned(reel(-14, head=-12, knees=0.35, arms=(16, 34, 24), step=14), 0, 0.0, -176))
    # ---- 76: the foot at its jaw: the head over to the side, the body leaning away from it
    jaw = lambda q: _turned(reel(-24 - 2 * q, side=-14, knees=0.3, arms=(26, 40, 20), arms_l=(8, 50, 16), step=18), 0, 0.0, -176).merged(Pose(Head=J(pitch=-14 - 2 * q, yaw=16, roll=-26 - 2 * q)))
    key(KICK + 0.3, jaw(0), "snap")
    for i in range(10):
        key(KICK + 3 + 3 * i, jaw(1.0 if i % 2 == 0 else 0.2))
    key(LET - 0.6, jaw(0.4))
    # ---- 108: off like a shot, face down (F168-176), slides, lies there
    key(LET + 0.9, _prone(0.5, -76, 60), "snap")
    key(111, _prone(0.35, -100, 120))
    key(114, _prone())
    key(115.5, _prone(0.12, -86))
    key(117, _prone())
    key(130, _prone())
    # ---- up on one knee and a hand by 150 (F236-264), round to him again
    knee = G(Root=J(pitch=-26, yaw=0, pos=(0, 0, -0.42)), Torso=J(pitch=-22), Chest=J(pitch=-18), Head=J(pitch=-12), Arm_R=J(pitch=58, roll=-10), Hand_R=J(flex=10), Arm_L=J(pitch=40, roll=20), Hand_L=J(flex=70),
             Thigh_R=J(pitch=-8, roll=-8), Leg_R=J(flex=88), Thigh_L=J(pitch=92, roll=12), Leg_L=J(flex=92))
    key(142, _turned(knee, -20, 0.0, -90), "slow")
    key(150, knee, "slow")
    key(162, knee.merged(Pose(Head=J(pitch=-16), Chest=J(pitch=-22))), "slow")
    key(173, knee, "slow")
    key(178, reel(-24, head=14, knees=0.8, arms=(30, 16, 100), step=26), None)

    # ---- 183-207: its fists
    def hit(side, up=90, lean=-14):
        a, b = (up, 2, 4), (20, 30, 120)
        return reel(lean, turn=(50 if side == "R" else -50), head=8, knees=0.45, arms=(a if side == "R" else b), arms_l=(b if side == "R" else a), step=22)

    back = reel(6, head=8, knees=0.4, arms=(50, 20, 110), step=18)
    key(180.6, reel(0, turn=-46, head=4, knees=0.5, arms=(0, 40, 124), arms_l=(60, 14, 90), step=20))
    key(CLOSE + 0.2, hit("R"), "snap")
    key(186, hit("R", 100, -8))
    key(191.2, reel(26, turn=10, head=18, knees=0.4, arms=(60, 36, 60), step=6), "snap")
    key(194, back)
    key(196.6, hit("L"), "snap")
    key(200, hit("L", 100, -8))
    key(202.8, reel(24, turn=-12, head=16, knees=0.4, arms=(60, 36, 60), step=8), "snap")
    key(205.4, back)
    key(207.2, hit("L", 84), "snap")
    key(209.6, hit("R", 94, -22), "snap")
    key(212.4, hit("R", 88, -24))
    # ---- 214: in the face: the head snapped round, an arm left hanging out towards him (F327-333)
    key(FACE + 0.3, reel(44, turn=-44, side=-16, head=44, look=-40, knees=0.35, arms=(84, 12, 4), arms_l=(0, 60, 20), step=-10), "snap")
    key(219, reel(30, turn=-26, side=-10, head=20, look=-24, knees=0.5, arms=(86, 10, 6), arms_l=(10, 50, 20), step=-4))
    fold = lambda d, t=0: reel(-62 - 4 * d, turn=t, head=-4 + 6 * d, knees=0.5, arms=(60, 40, 20), step=6, lift=0.05)
    key(BELLY1 + 0.3, fold(0, 10), "snap")
    key(225, fold(1, 6))
    key(BELLY2 + 0.3, fold(2, -12), "snap")
    key(231.6, reel(8, head=-4, knees=0.35, arms=(20, 74, 20), step=12), None)
    # ---- 234-266
    bends = ((34, 30), (-58, -18), (52, -24), (-30, 34), (-66, 10), (40, -34), (48, 20), (-64, 0))
    for (b, q), t in zip(bends, DARK):
        key(t + 0.4, reel(b, turn=q, side=q * 0.5, head=34 if b > 0 else -8, look=q * 0.8, knees=0.4, arms=(40 if b > 0 else 70, 56, 26), arms_l=(10 if b > 0 else 50, 60, 22), step=q * 0.4), "snap")
        key(t + 2.2, reel(b * 0.8, turn=q * 0.7, side=q * 0.3, head=20 if b > 0 else -10, look=q * 0.4, knees=0.5, arms=(40, 50, 30), step=q * 0.3))
    key(260.9, reel(-70, head=-14, knees=0.9, arms=(50, 40, 20), step=10), "snap")
    key(270.6, fold(1))
    # ---- 272: thrown: doubled up in the air, the limbs after it (F415-418); 279 on its feet, bowed
    key(THROW + 0.4, reel(-74, head=6, knees=0.1, arms=(96, 26, 8), step=0, lift=0.35).merged(Pose(Thigh_R=J(pitch=70, roll=-10), Leg_R=J(flex=18), Thigh_L=J(pitch=82, roll=10), Leg_L=J(flex=26))), "snap")
    key(276, reel(-70, head=10, knees=0.4, arms=(84, 30, 10), step=10, lift=0.15))
    key(279, reel(-44, head=-10, knees=0.7, arms=(30, 24, 24), step=24))
    key(PALMS + 0.3, reel(-34, head=-16, knees=0.5, arms=(34, 40, 30), step=20), "snap")
    key(288.8, reel(-38, head=-18, knees=0.5, arms=(40, 40, 30), step=20), "slow")
    # ---- 290: let go of, backwards; 300-306 on its feet again, its head hanging
    key(FREE + 0.4, reel(-66, head=8, knees=0.2, arms=(94, 30, 8), step=0, lift=0.25), "snap")
    key(295, reel(-50, head=-6, knees=0.9, arms=(40, 26, 20), step=26))
    key(304, reel(-18, head=-22, knees=0.4, arms=(12, 20, 20), step=14), "slow")
    key(THRUST, reel(-12, head=-18, knees=0.35, arms=(14, 24, 20), step=14))
    key(321.8, reel(-14, head=-20, knees=0.35, arms=(16, 26, 20), step=14))
    # ---- 323: off its feet, laid back on the air, its arms and legs left towards him: hangs there (F492-552)
    hang = lambda q: G(Root=J(pitch=38 + 3 * q, lift=0.10, roll=-4), Torso=J(pitch=-16), Chest=J(pitch=-14), Head=J(pitch=-20 + 4 * q, yaw=8), Arm_R=J(pitch=34 + 3 * q, roll=-16), Hand_R=J(flex=16), Arm_L=J(pitch=48 + 3 * q, roll=18),
                       Hand_L=J(flex=22), Thigh_R=J(pitch=10 + 2 * q, roll=-6), Leg_R=J(flex=12), Thigh_L=J(pitch=22, roll=8), Leg_L=J(flex=24))
    key(BLOW + 0.4, hang(0).merged(Pose(Root=J(pitch=20, lift=0.10, roll=0), Arm_R=J(pitch=90), Arm_L=J(pitch=96), Thigh_R=J(pitch=46), Thigh_L=J(pitch=58))), "snap")
    key(328, hang(0), None)
    key(BLAST - 2, hang(1), "linear")
    # ---- 369: gone
    key(BLAST + 0.4, reel(-84, head=10, knees=0.1, arms=(100, 24, 6), step=0, lift=0.3).merged(Pose(Thigh_R=J(pitch=84, roll=-10), Leg_R=J(flex=10), Thigh_L=J(pitch=74, roll=10), Leg_L=J(flex=20))), "snap")
    key(376, _flung(50, 0.8, 0.2))
    key(LAND - 2, _flung(80, 0.4, 0.2))
    key(LAND, _laid())
    key(LAND + 2, _laid(0.16, 84, 46, 26))
    key(LAND + 4, _laid())
    key(GETUP, _laid())
    key(GETUP + 5, G(Root=J(pitch=34), Torso=J(pitch=-30), Chest=J(pitch=-24), Head=J(pitch=-14), Arm_R=J(pitch=-34, roll=-26), Hand_R=J(flex=14), Arm_L=J(pitch=-30, roll=30), Hand_L=J(flex=18), Thigh_R=J(pitch=112, roll=-12),
                     Leg_R=J(flex=104), Thigh_L=J(pitch=86, roll=14), Leg_L=J(flex=40)), "slow")
    key(GETUP + 10.5, reel(-50, head=-8, knees=0.95, arms=(44, 16, 30), step=34), "slow")
    key(VLEN, reel(0, knees=0.3, arms=(40, 14, 84), step=12), "slow")
    return Clip("sr_u1_victim", s(VLEN), k, delays=BARRAGE_DELAYS)


def sr_u1_dead():
    return Clip("sr_u1_dead", s(40), [(0.0, _laid(), None), (s(40), _laid(), None)])


CLAWS = [sr_u1, sr_u1_miss, sr_u1_victim, sr_u1_dead]
