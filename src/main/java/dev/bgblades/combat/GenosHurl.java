package dev.bgblades.combat;

import dev.bgblades.combat.GenosBlazeSystem.Track;
import dev.bgblades.combat.GenosBlazeSystem.Walker;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import static dev.bgblades.combat.GenosBlazeSystem.note;
import static dev.bgblades.combat.GenosBlazeSystem.slowing;

/**
 * 0.232 (the user's wish; the turns and the throw after a video of theirs): Genos' first ability goes on if the key of his second is pressed once its blast is out: the target lies on its back; he throws his
 * right arm (SHOT); it takes the target by the throat (GRIP), pulls it up and drives on with it; one quick dash (OFF) and he is there, the arm on him again (MEET); he turns on the spot, faster and faster,
 * with it in his hand (SPIN), and lets go (HURL): AWAY blocks, on its back (DOWN). Who does what when: GenosBlazeSystem (the same runs, Track.hurl); here: the ticks, the damage, where both of them are.
 * The clips: tools/efanim/anims_genos_hurl.py (the same ticks). Seen: client/fx/GenosHurlFx.
 */
public final class GenosHurl {
    public static final int SHOT = 7, GRIP = 12, OFF = 19, MEET = 25, SPIN = 36, HURL = 64, DOWN = 80, LEN = 96, STANDS = 121;
    /** How far it is thrown; how far in front of him it is from MEET to HURL (centre to centre, a man's width; its clip swings its body round him). */
    public static final double AWAY = 14, HOLD = 1.15;
    /** How far the arm drives on with it (more if it lies near him: at least so far from him); how far he works his way on while he turns. */
    private static final double CARRY = 3, APART = 9, ON = 2.5;
    /** Shares of its damage (genosS1ArmPercent). */
    static final float W_GRIP = 0.2f, W_HURL = 0.4f, W_END = 0.4f;

    private GenosHurl() {}

    /** How far round he is at tick t (degrees, + = to the left): as in the clip (turned). */
    public static float turned(float t) {
        float u = Mth.clamp((t - SPIN) / (HURL - SPIN), 0, 1);
        return -34 + (1440 + 12 + 34) * (0.45f * u + 0.55f * (float) Math.pow(u, 2.2));
    }

    /** old = where the two of them were to be, t0 = the tick of that he has got to. */
    static Track track(LivingEntity a, LivingEntity v, Track old, int t0) {
        double wide = AkazaM1.wide(v), k = 1 - Mth.clamp(v.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        Vec3 o = a.position(), fwd = old.way();
        float yaw = old.hisYaw(0);
        float[] his = new float[(LEN + 1) * 4], its = new float[(LEN + 1) * 4];
        Walker he = new Walker(a, o), it = new Walker(v, v.position());
        // it lies there till the arm has it
        for (int t = 0; t <= OFF; t++) {
            set(he, o.add(old.his(t0 + t).subtract(old.his(t0))));
            note(his, t, he, o, yaw);
        }
        for (int t = 0; t <= GRIP; t++) {
            set(it, v.position());
            note(its, t, it, o, yaw + 180);
        }
        // by the throat, on with it
        Vec3 from = it.pos();
        double far = Math.max(CARRY, APART - from.subtract(he.pos()).dot(fwd));
        for (int t = GRIP + 1; t < MEET; t++) {
            double d = far * slowing(t, GRIP, MEET - 1, 1.6);
            if (!it.stuck) it.go(from.x + fwd.x * d, from.z + fwd.z * d, true);
            it.fall(true);
            note(its, t, it, o, yaw + 180);
        }
        // he is there
        Vec3 here = he.pos();
        double way = it.pos().subtract(here).dot(fwd) - HOLD - wide;
        for (int t = OFF + 1; t <= MEET; t++) {
            double d = way * slowing(t, OFF, MEET, 1.3);
            he.stuck = false;
            he.go(here.x + fwd.x * d, here.z + fwd.z * d, true);
            he.fall(true);
            note(his, t, he, o, yaw);
        }
        // in his hand; round and round, on a little (not into a wall with it)
        from = he.pos();
        he.stuck = false;
        for (int t = MEET; t <= HURL; t++) {
            if (t > SPIN && !he.stuck) {
                Walker next = he.copy();
                double d = ON * (t - SPIN) / (HURL - SPIN);
                next.go(from.x + fwd.x * d, from.z + fwd.z * d, true);
                next.fall(true);
                if (next.stuck || !SrRushSystem.free(v, next.x + fwd.x * (HOLD + wide), next.y + 0.1, next.z + fwd.z * (HOLD + wide))) he.stuck = true;
                else set(he, next.pos());
            }
            if (t > MEET) note(his, t, he, o, yaw);
            set(it, he.pos().add(fwd.scale(HOLD + wide)));
            note(its, t, it, o, yaw + 180);
        }
        for (int t = HURL + 1; t <= LEN; t++) {
            he.fall(true);
            note(his, t, he, o, yaw);
        }
        // gone
        from = it.pos();
        if (!SrRushSystem.free(v, it.x, it.y, it.z)) set(it, SrRushSystem.free(v, it.x, it.y + 1, it.z) ? from.add(0, 1, 0) : he.pos());
        it.vy = 0.60 * k;
        it.stuck = false;
        for (int t = HURL + 1; t <= LEN; t++) {
            if (!it.stuck && t <= DOWN) {
                double d = AWAY * k * slowing(t, HURL, DOWN, 1.35);
                it.go(from.x + fwd.x * d, from.z + fwd.z * d, false);
            }
            it.fall(false);
            note(its, t, it, o, yaw + 180);
        }
        return new Track(his, its, o.x, o.y, o.z, yaw, true);
    }

    private static void set(Walker w, Vec3 p) {
        w.x = p.x;
        w.y = p.y;
        w.z = p.z;
        w.vy = 0;
    }
}
