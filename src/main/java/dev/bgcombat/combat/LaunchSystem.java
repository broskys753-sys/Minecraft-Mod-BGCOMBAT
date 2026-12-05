package dev.bgcombat.combat;

import dev.bgcombat.BGCombat;
import dev.bgcombat.combat.state.CombatState;
import dev.bgcombat.config.CombatConfig;
import dev.bgcombat.network.NetworkManager;
import dev.bgcombat.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * The launch of the Explosive Punch (server side). No teleport: every tick the target's horizontal velocity is
 * set along the punch direction and the game's own physics moves it (collisions, gravity). Before each step the
 * blocks that the target's body is about to enter are checked:
 * <ul>
 *   <li>breakable ones (hardness, no block entity, protections and the server's rules respected) are destroyed
 *       exactly where the body hits them, the target slows down and goes on through the hole;</li>
 *   <li>if any of them cannot be broken, the target is slammed against the wall: it stops, takes the slam
 *       damage, and falls.</li>
 * </ul>
 * On landing the usual knockdown takes over (CombatSystem: fallOnLanding).
 */
public final class LaunchSystem {
    private static final boolean DEBUG = Boolean.getBoolean("bgcombat.autotest");
    private static final int MAX_TICKS = 30;

    private LaunchSystem() {}

    /** Starts the launch of target along the attacker's facing direction. */
    public static void launch(LivingEntity attacker, LivingEntity target, CombatState ts, CombatConfig cfg, double kbScale) {
        float yaw = attacker.getYRot() * Mth.DEG_TO_RAD;
        ts.launchDirX = -Mth.sin(yaw);
        ts.launchDirZ = Mth.cos(yaw);
        ts.launchSpeed = cfg.explosivePunchLaunchSpeed * Math.max(0.2, kbScale);
        ts.launchRemaining = cfg.explosivePunchLaunchDistance * Math.max(0.2, kbScale);
        ts.launchTicks = 0;
        ts.launchImpacts = 0;
        ts.launchedBy = attacker.getUUID();
        ts.launchBowled.clear();
        Vec3 v = target.getDeltaMovement();
        target.setDeltaMovement(ts.launchDirX * ts.launchSpeed, Math.max(v.y, cfg.explosivePunchLaunchLift), ts.launchDirZ * ts.launchSpeed);
        target.hurtMarked = true;
        target.setOnGround(false);
    }

    /** Launch along a given horizontal direction (the Sky Grab throw: where the player looks). */
    public static void launchAlong(LivingEntity attacker, LivingEntity target, CombatState ts, Vec3 dir, double speed, double distance, double vy) {
        Vec3 h = new Vec3(dir.x, 0, dir.z);
        h = h.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : h.normalize();
        ts.launchDirX = h.x;
        ts.launchDirZ = h.z;
        ts.launchSpeed = speed;
        ts.launchRemaining = distance;
        ts.launchTicks = 0;
        ts.launchImpacts = 0;
        ts.launchedBy = attacker.getUUID();
        ts.launchBowled.clear();
        target.setDeltaMovement(h.x * speed, vy, h.z * speed);
        target.hurtMarked = true;
        target.setOnGround(false);
    }

    public static boolean isLaunching(CombatState s) {
        return s.launchRemaining > 0;
    }

    /** One tick of flight: wall check, then the velocity for this tick. */
    public static void tick(LivingEntity e, CombatState s, CombatConfig cfg) {
        if (s.launchRemaining <= 0) return;
        if (++s.launchTicks > MAX_TICKS || !e.isAlive()) {
            stop(e, s, 0.4);
            return;
        }
        Vec3 dir = new Vec3(s.launchDirX, 0, s.launchDirZ);
        double step = Math.min(s.launchSpeed, s.launchRemaining + 0.2);
        AABB body = e.getBoundingBox();
        // the space the body sweeps this tick (a little ahead, never the floor it rests on)
        AABB sweep = body.expandTowards(dir.scale(step + 0.05)).deflate(0.0, 0.02, 0.0).move(0, 0.02, 0);
        if (cfg.explosivePunchCollateralDamage > 0) {
            // whoever is in the way is bowled over by the flying body
            LivingEntity attacker = attacker(e, s);
            for (LivingEntity o : e.level().getEntitiesOfClass(LivingEntity.class, sweep.inflate(0.3),
                    o -> o != e && o != attacker && o.isAlive())) {
                if (!s.launchBowled.add(o.getId())) continue;
                LivingEntity by = attacker != null ? attacker : e;
                if (!HitboxSystem.isValidTarget(by, o)) continue;
                CombatSystem.stunHit(by, o, cfg.explosivePunchCollateralDamage, cfg.explosivePunchSplashStunTicks, dir, 0.9, 0.4,
                        CombatAction.STUN_GUT);
            }
        }
        List<BlockPos> hit = solidBlocksIn(e, sweep);
        if (!hit.isEmpty()) {
            boolean broke = cfg.explosivePunchBreaksWalls && s.launchImpacts < cfg.wallBreakMaxImpacts
                    && hit.size() <= cfg.wallBreakMaxBlocksPerImpact && allBreakable(e, s, hit, cfg);
            Vec3 at = centre(hit);
            BlockState shown = e.level().getBlockState(hit.get(0));
            if (broke) {
                LivingEntity attacker = attacker(e, s);
                for (BlockPos p : hit) e.level().destroyBlock(p, cfg.wallBreakDropsItems, attacker);
                s.launchImpacts++;
                s.launchSpeed *= cfg.wallBreakSpeedKept;
                NetworkManager.sendWallImpact(e, at, dir, shown, true, hit.size());
                if (DEBUG) BGCombat.LOGGER.info("[autotest] server wall broken: {} blocks at {} speed now {}", hit.size(), at, s.launchSpeed);
                if (s.launchSpeed < 0.35) {
                    stop(e, s, 0.5);
                    return;
                }
            } else {
                // slammed against a wall that holds: stop, strong impact, then fall down along it
                NetworkManager.sendWallImpact(e, at, dir, shown, false, 0);
                if (cfg.wallSlamDamage > 0) {
                    e.invulnerableTime = 0;
                    LivingEntity attacker = attacker(e, s);
                    e.hurt(attacker != null ? ModDamageTypes.punch(attacker) : e.damageSources().flyIntoWall(), cfg.wallSlamDamage);
                }
                if (DEBUG) BGCombat.LOGGER.info("[autotest] server wall held at {}", at);
                Vec3 v = e.getDeltaMovement();
                e.setDeltaMovement(-dir.x * 0.12, Math.min(v.y, 0.0), -dir.z * 0.12);
                e.hurtMarked = true;
                s.launchRemaining = 0;
                return;
            }
        }
        Vec3 v = e.getDeltaMovement();
        e.setDeltaMovement(dir.x * step, v.y, dir.z * step);
        e.hurtMarked = true;
        s.launchRemaining -= step;
        if (s.launchRemaining <= 0) stop(e, s, 0.45);
    }

    private static void stop(LivingEntity e, CombatState s, double keep) {
        s.launchRemaining = 0;
        Vec3 v = e.getDeltaMovement();
        e.setDeltaMovement(v.x * keep, v.y, v.z * keep);
        e.hurtMarked = true;
    }

    /** Blocks with a collision shape that intersects the box. */
    private static List<BlockPos> solidBlocksIn(LivingEntity e, AABB box) {
        List<BlockPos> out = new ArrayList<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
            for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
                for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
                    m.set(x, y, z);
                    BlockState st = e.level().getBlockState(m);
                    if (st.isAir()) continue;
                    VoxelShape shape = st.getCollisionShape(e.level(), m);
                    if (shape.isEmpty()) continue;
                    boolean touches = false;
                    for (AABB part : shape.toAabbs()) {
                        if (part.move(x, y, z).intersects(box)) {
                            touches = true;
                            break;
                        }
                    }
                    if (touches) out.add(m.immutable());
                }
            }
        }
        return out;
    }

    /** Hardness, block entities, world protection, the attacker's permission and the server's rules. */
    private static boolean allBreakable(LivingEntity e, CombatState s, List<BlockPos> blocks, CombatConfig cfg) {
        if (!(e.level() instanceof ServerLevel level)) return false;
        LivingEntity attacker = attacker(e, s);
        if (!(attacker instanceof ServerPlayer player)) {
            // a non-player attacker follows the mob-griefing rule
            if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return false;
        } else if (!player.mayBuild() || player.isSpectator()) {
            return false;
        }
        for (BlockPos p : blocks) {
            BlockState st = level.getBlockState(p);
            float hardness = st.getDestroySpeed(level, p);
            if (hardness < 0 || hardness > cfg.wallBreakMaxHardness) return false;   // bedrock, obsidian, barriers...
            if (st.hasBlockEntity()) return false;                                   // chests, machines of other mods
            if (st.is(Blocks.BEDROCK) || st.is(Blocks.BARRIER) || st.is(Blocks.END_PORTAL_FRAME)) return false;
            if (attacker instanceof ServerPlayer player) {
                if (!level.mayInteract(player, p)) return false;                     // spawn protection
                BlockEvent.BreakEvent ev = new BlockEvent.BreakEvent(level, p, st, player);
                if (MinecraftForge.EVENT_BUS.post(ev)) return false;                 // claims / protection mods
            }
        }
        return true;
    }

    /**
     * The blast of the Explosive Punch breaks the blocks IN FRONT of the attacker: a corridor 3 wide and 3 high
     * from the feet up, explosivePunchBlastDepth blocks deep. Never anything below the attacker's feet (the floor
     * it stands on and the ground in front stay). Each row of the corridor stops at the first block that cannot
     * be broken (nothing is broken behind obsidian). Same rules as the walls: hardness, block entities,
     * protections / claims, the server's rules.
     */
    public static void blastBlocksInFront(LivingEntity attacker, CombatConfig cfg) {
        if (!cfg.explosivePunchBlastBreaksBlocks || cfg.explosivePunchBlastDepth <= 0) return;
        if (!(attacker.level() instanceof ServerLevel level)) return;
        if (!(attacker instanceof ServerPlayer player)) {
            if (!level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        } else if (!player.mayBuild() || player.isSpectator()) {
            return;
        }
        float yaw = attacker.getYRot() * Mth.DEG_TO_RAD;
        Vec3 dir = new Vec3(-Mth.sin(yaw), 0, Mth.cos(yaw));
        Vec3 right = new Vec3(-dir.z, 0, dir.x);
        int feetY = Mth.floor(attacker.getY() + 0.01);
        java.util.LinkedHashSet<BlockPos> toBreak = new java.util.LinkedHashSet<>();
        for (int h = 0; h < 3; h++) {
            for (int lat = -1; lat <= 1; lat++) {
                java.util.Set<BlockPos> seen = new java.util.HashSet<>();
                for (double d = 0.8; d <= cfg.explosivePunchBlastDepth + 0.5; d += 0.35) {
                    Vec3 p = attacker.position().add(0, h + 0.5, 0).add(right.scale(lat)).add(dir.scale(d));
                    BlockPos pos = BlockPos.containing(p);
                    if (pos.getY() < feetY || !seen.add(pos)) continue; // never below the feet
                    BlockState st = level.getBlockState(pos);
                    if (st.isAir() || st.getCollisionShape(level, pos).isEmpty()) continue;
                    if (!canBreak(level, attacker, pos, st, cfg)) break; // the blast stops here on this row
                    toBreak.add(pos.immutable());
                }
            }
        }
        if (toBreak.isEmpty()) return;
        int n = 0;
        Vec3 sum = Vec3.ZERO;
        BlockState shown = null;
        for (BlockPos p : toBreak) {
            if (n >= cfg.explosivePunchBlastMaxBlocks) break;
            if (shown == null) shown = level.getBlockState(p);
            level.destroyBlock(p, cfg.wallBreakDropsItems, attacker);
            sum = sum.add(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5);
            n++;
        }
        if (n > 0) NetworkManager.sendWallImpact(attacker, sum.scale(1.0 / n), dir, shown, true, n);
        if (DEBUG) BGCombat.LOGGER.info("[autotest] server blast broke {} blocks in front (feet y {})", n, feetY);
    }

    private static boolean canBreak(ServerLevel level, LivingEntity attacker, BlockPos p, BlockState st, CombatConfig cfg) {
        float hardness = st.getDestroySpeed(level, p);
        if (hardness < 0 || hardness > cfg.wallBreakMaxHardness) return false;
        if (st.hasBlockEntity()) return false;
        if (st.is(Blocks.BEDROCK) || st.is(Blocks.BARRIER) || st.is(Blocks.END_PORTAL_FRAME)) return false;
        if (attacker instanceof ServerPlayer player) {
            if (!level.mayInteract(player, p)) return false;
            BlockEvent.BreakEvent ev = new BlockEvent.BreakEvent(level, p, st, player);
            if (MinecraftForge.EVENT_BUS.post(ev)) return false;
        }
        return true;
    }

    private static Vec3 centre(List<BlockPos> blocks) {
        double x = 0, y = 0, z = 0;
        for (BlockPos p : blocks) {
            x += p.getX() + 0.5;
            y += p.getY() + 0.5;
            z += p.getZ() + 0.5;
        }
        int n = blocks.size();
        return new Vec3(x / n, y / n, z / n);
    }

    private static LivingEntity attacker(LivingEntity e, CombatState s) {
        if (s.launchedBy == null || !(e.level() instanceof ServerLevel level)) return null;
        Player p = level.getPlayerByUUID(s.launchedBy);
        if (p != null) return p;
        return level.getEntity(s.launchedBy) instanceof LivingEntity le ? le : null;
    }
}
