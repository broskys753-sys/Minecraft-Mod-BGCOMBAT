package dev.bgblades.combat;

import dev.bgblades.network.NetworkManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 0.131: Gojo's ultimate, THE HONORED ONE (called up by SrUltimateSystem, whose bar, whose 75 seconds and whose protection it shares; it does not
 * heal him any more). The film on the client: client/fx/GojoHonoredFx. He looks up (0); rays of light fall on him (LIGHT); he lies back on the
 * air and rises (RISE), seen from the side (FLOAT) and from above (SPREAD), up to TALL blocks; his eyes (EYES), thrown open (WIDE); a column
 * of energy comes down on him (COLUMN; the camera goes away from it from MOVE on and comes to rest just before FINAL, 0.65 seconds before FADE), closes up again (FADE) in the white (WHITE); the user's video "HonoredOneAnimation" (VIDEO, 30
 * frames a second, tick = VIDEO + frame / 1.5), the fire of his right eye at its end (FIRE); back to his own view (BACK...HOME), straight
 * down to the ground (DROP...DOWN), up (UP). Clips: gojo_ult for the others, gojo_ult_self for himself (tools/efanim/anims_gojo.py: the same ticks).
 */
public final class GojoHonoredSystem {
    public static final int LIGHT = 28, RISE = 58, FLOAT = 104, SPREAD = 126, EYES = 158, WIDE = 178, COLUMN = 180, MOVE = 184, FINAL = 243, FADE = 247, WHITE = 253, VIDEO = 263,
            CUT = 300, CUT_END = 319, FIRE = 372, BACK = 388, HOME = 406, DROP = 408, DOWN = 413, UP = 423, RUN = 427, LEN = 437;
    /** Blocks he rises, if there is room; the column's radius. */
    public static final double TALL = 15, RADIUS = 8;

    private GojoHonoredSystem() {}

    /** tick, height (of TALL), blocks a tick there. */
    private static final double[][] WAY = {{RISE, 0, 0}, {RISE + 34, 0.75, 0.06}, {FLOAT, 2.0, 0.17}, {SPREAD, 9.6, 0.38}, {EYES, TALL, 0}};

    /** How high he is over the ground at a tick (parts of one too); top = how high he can go here. Server and client. */
    public static double height(double t, double top) {
        if (t <= RISE || t >= DOWN) return 0;
        if (t >= DROP) return top * (1 - Math.pow((t - DROP) / (DOWN - DROP), 1.4));
        if (t >= EYES) return top;
        int i = 0;
        while (t > WAY[i + 1][0]) i++;
        double[] a = WAY[i], b = WAY[i + 1];
        double d = b[0] - a[0], u = (t - a[0]) / d, u2 = u * u, u3 = u2 * u;
        double h = (2 * u3 - 3 * u2 + 1) * a[1] + (u3 - 2 * u2 + u) * d * a[2] + (3 * u2 - 2 * u3) * b[1] + (u3 - u2) * d * b[2];
        return Mth.clamp(h, 0, TALL) * top / TALL;
    }

    /** How high there is room for him over 'at' (lying on the air he is longer than he is wide). */
    static double room(LivingEntity e, Vec3 at) {
        AABB b = e.getBoundingBox().move(at.subtract(e.position())).inflate(0.3, 0, 0.3).deflate(1e-3);
        for (double d = 0.5; d <= TALL; d += 0.25) if (!e.level().noCollision(e, b.move(0, d, 0))) return Math.max(0, d - 0.35);
        return TALL;
    }

    static void start(ServerPlayer p, Vec3 at, double top) {
        NetworkManager.sendAction(p, CombatAction.GOJO_ULT, -1);
        NetworkManager.sendHonored(p, at, p.getYRot(), (float) top);
    }

    /** One tick of it: his own client carries him, the server only if he is not where he should be. */
    static void tick(ServerPlayer p, Vec3 at, double top, int t) {
        Vec3 to = at.add(0, height(t, top), 0);
        p.fallDistance = 0;
        p.setDeltaMovement(Vec3.ZERO);
        // (falling he goes several blocks a tick: his client may be a little ahead or behind)
        boolean fall = t >= DROP - 1 && t < DOWN + 4;
        if (!fall && p.position().distanceToSqr(to) > 9) p.connection.teleport(to.x, to.y, to.z, p.getYRot(), p.getXRot());
    }

}
