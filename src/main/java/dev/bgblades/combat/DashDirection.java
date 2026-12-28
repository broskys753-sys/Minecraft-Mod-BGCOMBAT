package dev.bgblades.combat;

import dev.bgblades.config.CombatConfig;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

public enum DashDirection {
    FORWARD(CombatAction.DASH_FORWARD),
    BACK(CombatAction.DASH_BACK),
    RIGHT(CombatAction.DASH_RIGHT),
    LEFT(CombatAction.DASH_LEFT);

    private static final DashDirection[] VALUES = values();

    public final CombatAction action;

    DashDirection(CombatAction action) {
        this.action = action;
    }

    public static DashDirection byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : FORWARD;
    }

    /** Ticks of movement. */
    public int duration(CombatConfig cfg) {
        return this == FORWARD ? cfg.dashForwardDurationTicks : cfg.dashDurationTicks;
    }

    /** Blocks per tick (the last 2 ticks run at 55%: see ClientCombatController.applyMovement). */
    public float speed(CombatConfig cfg) {
        return switch (this) {
            // x1.05: ground friction eats ~5% of the planned distance (measured in game)
            case FORWARD -> (float) (1.05 * cfg.dashForwardDistance / (cfg.dashForwardDurationTicks - 2 + 2 * 0.55));
            case BACK -> cfg.dashSpeedBack;
            case RIGHT, LEFT -> cfg.dashSpeedSide;
        };
    }

    public int cooldown(CombatConfig cfg) {
        return MoveRules.ticks(switch (this) {
            case FORWARD -> cfg.dashCooldownForward;
            case BACK -> cfg.dashCooldownBack;
            case RIGHT, LEFT -> cfg.dashCooldownSide;
        });
    }

    /** Horizontal unit vector of this dash for an entity with yaw {@code yRot} (degrees). */
    public Vec3 vector(float yRot) {
        float rad = yRot * Mth.DEG_TO_RAD;
        // Minecraft: forward = (-sin(yaw), 0, cos(yaw)); right = (-cos(yaw), 0, -sin(yaw))
        double fx = -Mth.sin(rad), fz = Mth.cos(rad);
        double rx = -Mth.cos(rad), rz = -Mth.sin(rad);
        return switch (this) {
            case FORWARD -> new Vec3(fx, 0, fz);
            case BACK -> new Vec3(-fx, 0, -fz);
            case RIGHT -> new Vec3(rx, 0, rz);
            case LEFT -> new Vec3(-rx, 0, -rz);
        };
    }
}
