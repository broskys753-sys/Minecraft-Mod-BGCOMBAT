package dev.bgblades.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.bgblades.BGBlades;
import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.combat.ForestSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Ability 4 - garden of blades, on the client: the ring of black cracks running out over the ground from where the
 * blades went in, the garden itself - blades like his standing out of the ground all round (bursting up as the ring
 * passes under them), a cluster of big ones through every body caught, holding it up - and the rip: every blade
 * shattering into black shards, the bodies the rip kills torn in two.
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class ClientForest {
    private static final DustParticleOptions INK = new DustParticleOptions(new Vector3f(0.02f, 0.02f, 0.025f), 0.9f);

    private static final class Spike {
        final Vec3 foot, axis, across;
        final float size;
        final long born;

        Spike(Vec3 foot, Vec3 axis, Vec3 across, float size, long born) {
            this.foot = foot;
            this.axis = axis;
            this.across = across;
            this.size = size;
            this.born = born;
        }
    }

    private static final class Garden {
        int phase = ForestSystem.PLUNGE;
        Vec3 centre;
        long spreadAt = -1, since;
        final List<Spike> spikes = new ArrayList<>();
        final Set<Integer> caught = new HashSet<>();
    }

    private static final Map<Integer, Garden> GARDENS = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientForest() {}

    public static boolean isBusy(Entity e) {
        return e != null && GARDENS.containsKey(e.getId());
    }

    /** Up on the blades of a garden: it does not move. */
    public static boolean isHeld(Entity e) {
        if (e == null) return false;
        for (Garden g : GARDENS.values()) if (g.caught.contains(e.getId())) return true;
        return false;
    }

    public static int spikeCount() {
        int n = 0;
        for (Garden g : GARDENS.values()) n += g.spikes.size();
        return n;
    }

    public static void resetCooldown() {
        readyAt = 0;
    }

    public static int cooldownLeft() {
        return (int) Math.max(0, readyAt - ticks);
    }

    public static float cooldownFraction() {
        return Mth.clamp(cooldownLeft() / (float) Math.max(1, cooldownTotal), 0f, 1f);
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent s, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, s, SoundSource.PLAYERS, vol, pitch, false);
    }

    private static BlockState under(ClientLevel level, Vec3 p) {
        return level.getBlockState(BlockPos.containing(p.x, p.y - 0.1, p.z));
    }

    /** The ground's top under p (from a little above), or p. */
    private static Vec3 ground(ClientLevel level, Vec3 p) {
        BlockPos.MutableBlockPos b = new BlockPos.MutableBlockPos();
        for (int dy = 2; dy >= -5; dy--) {
            b.set(Mth.floor(p.x), Mth.floor(p.y) + dy, Mth.floor(p.z));
            var shape = level.getBlockState(b).getCollisionShape(level, b);
            if (!shape.isEmpty()) return new Vec3(p.x, b.getY() + shape.max(net.minecraft.core.Direction.Axis.Y), p.z);
        }
        return p;
    }

    // ================================================================== messages
    public static void onMessage(NetworkManager.ForestMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == ForestSystem.PLUNGE) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == ForestSystem.END) {
            GARDENS.remove(m.ownerId());
            return;
        }
        Garden g = GARDENS.computeIfAbsent(m.ownerId(), k -> new Garden());
        Entity target = m.targetId() >= 0 ? level.getEntity(m.targetId()) : null;
        Vec3 at = new Vec3(m.x(), m.y(), m.z());
        RandomSource rnd = level.random;
        switch (m.phase()) {
            case ForestSystem.PLUNGE -> {
                g.phase = m.phase();
                g.since = ticks;
                if (owner != null) sound(level, owner.position(), SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.6f);
            }
            case ForestSystem.SPREAD -> {
                g.phase = m.phase();
                g.since = ticks;
                g.centre = at;
                g.spreadAt = ticks;
                plant(level, g, m.ownerId());
                // the blades go in: the ground breaks under them
                EffectsManager.groundFractureAt(level, at, 2.6);
                BladeFx.add(level, ModParticles.WIND_RING.get(), at.add(0, 0.1, 0), new Vec3(0, 2.6, 0));
                for (int i = 0; i < 14; i++)
                    BladeFx.add(level, ModParticles.DUST_PUFF.get(), at.add(BladeFx.sphere(rnd, 0.9)).add(0, 0.1, 0),
                            BladeFx.sphere(rnd, 0.07).add(0, 0.04, 0));
                sound(level, at, SoundEvents.ANVIL_LAND, 0.9f, 0.5f);
                sound(level, at, SoundEvents.GENERIC_EXPLODE, 0.6f, 1.4f);
                sound(level, at, SoundEvents.TRIDENT_HIT_GROUND, 1.2f, 0.6f);
                EffectsManager.shake(at, 0.6f, 7);
            }
            case ForestSystem.IMPALE -> {
                if (target instanceof LivingEntity t) {
                    g.caught.add(t.getId());
                    cluster(level, g, t, at);
                    Vec3 chest = at.add(0, CombatConfig.get().forestLift + t.getBbHeight() * 0.55, 0);
                    BladeFx.add(level, ModParticles.BLADE_FLASH.get(), chest, Vec3.ZERO);
                    BladeFx.spray(level, chest, new Vec3(0, 1, 0), 22, 0.45);
                    BladeFx.spray(level, chest, BladeFx.sphere(rnd, 1).add(0, 0.4, 0).normalize(), 10, 0.3);
                    EffectsManager.groundFractureAt(level, at, 1.1);
                    BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, under(level, at));
                    for (int i = 0; i < 16; i++)
                        level.addParticle(dirt, at.x + rnd.nextGaussian() * 0.3, at.y + 0.1, at.z + rnd.nextGaussian() * 0.3,
                                rnd.nextGaussian() * 0.15, 0.3 + rnd.nextDouble() * 0.3, rnd.nextGaussian() * 0.15);
                    sound(level, chest, SoundEvents.TRIDENT_HIT, 1.1f, 0.6f);
                    sound(level, chest, SoundEvents.SLIME_SQUISH, 1.0f, 0.6f);
                    EffectsManager.shake(chest, 0.4f, 5);
                    if (t == mc.player) BloodScreen.splash(0.9f);
                }
            }
            case ForestSystem.RIP -> {
                g.phase = m.phase();
                g.since = ticks;
                shatter(level, g);
                g.caught.clear();
                Vec3 c = g.centre != null ? g.centre : owner != null ? owner.position() : at;
                sound(level, c, SoundEvents.GLASS_BREAK, 1.2f, 0.5f);
                sound(level, c, SoundEvents.ANVIL_BREAK, 0.7f, 1.4f);
                sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.2f, 0.5f);
                EffectsManager.shake(c, 0.5f, 6);
            }
            case ForestSystem.SPLIT -> {
                if (target instanceof LivingEntity t) {
                    // torn in two by the blades going: the halves fall apart sideways (across from him)
                    Vec3 from = g.centre != null ? g.centre : owner != null ? owner.position() : t.position();
                    Vec3 d = t.position().subtract(from);
                    d = new Vec3(d.x, 0, d.z);
                    d = d.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : d.normalize();
                    Vec3 side = new Vec3(-d.z, 0, d.x);
                    dev.bgblades.client.fx.TornHalves.spawnSplit(level, t, side.add(d.scale(0.3)), side.scale(-1).add(d.scale(0.3)));
                    ClientImpale.markTorn(t.getId());
                    for (int i = 0; i <= 6; i++) {
                        Vec3 p = t.position().add(0, t.getBbHeight() * (0.1 + 0.9 * i / 6.0), 0);
                        BladeFx.spray(level, p, side.add(0, 0.3, 0).normalize(), 5, 0.3);
                        BladeFx.spray(level, p, side.scale(-1).add(0, 0.3, 0).normalize(), 5, 0.3);
                    }
                    dev.bgblades.client.fx.BloodStains.pool(level, ground(level, t.position()).add(0, 0.05, 0), 1.6);
                    sound(level, t.position(), SoundEvents.SLIME_SQUISH, 1.2f, 0.5f);
                    if (t == mc.player) BloodScreen.splash(1.0f);
                }
            }
            default -> { }
        }
    }

    /** The garden: blades all round, out to the radius, each bursting up when the ring reaches it. */
    private static void plant(ClientLevel level, Garden g, int seed) {
        CombatConfig cfg = CombatConfig.get();
        RandomSource r = RandomSource.create(seed * 7919L + ticks);
        int n = 24;
        for (int i = 0; i < n; i++) {
            double ang = (i + r.nextDouble() * 0.8) / n * Math.PI * 2;
            double d = 1.4 + Math.sqrt(r.nextDouble()) * (cfg.forestRadius - 1.4);
            Vec3 out = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 foot = ground(level, g.centre.add(out.scale(d)));
            if (Math.abs(foot.y - g.centre.y) > 3) continue;
            // leaning out from him a little, some more
            double tilt = Math.toRadians(10 + r.nextDouble() * 30);
            Vec3 axis = out.scale(Math.sin(tilt)).add(0, Math.cos(tilt), 0).add(BladeFx.sphere(r, 0.12)).normalize();
            Vec3 across = new Vec3(-out.z, 0, out.x).add(BladeFx.sphere(r, 0.4));
            float size = (float) (0.6 + r.nextDouble() * 0.9);
            long born = g.spreadAt + Math.round(d / cfg.forestRadius * cfg.forestSpreadTicks);
            g.spikes.add(new Spike(foot.subtract(axis.scale(0.15 * size)), axis, across, size, born));
        }
    }

    /** Through a body: one big blade straight up through it, two more crossing through it at a slant. */
    private static void cluster(ClientLevel level, Garden g, LivingEntity t, Vec3 foot) {
        CombatConfig cfg = CombatConfig.get();
        RandomSource r = RandomSource.create(t.getId() * 31L + 5);
        double reach = cfg.forestLift + t.getBbHeight() * 0.85;
        float big = (float) (reach / 1.18);
        Vec3 axis = new Vec3(0, 1, 0).add(BladeFx.sphere(r, 0.08)).normalize();
        g.spikes.add(new Spike(foot.subtract(axis.scale(0.1)), axis, BladeFx.sphere(r, 1).add(0.01, 0, 0), big, ticks));
        for (int i = 0; i < 2; i++) {
            double ang = r.nextDouble() * Math.PI * 2;
            Vec3 out = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            // its foot off to one side, slanting in through the body
            Vec3 f2 = ground(level, foot.add(out.scale(0.7 + r.nextDouble() * 0.3)));
            Vec3 aim = foot.add(0, cfg.forestLift + t.getBbHeight() * 0.5, 0).subtract(f2).normalize();
            g.spikes.add(new Spike(f2.subtract(aim.scale(0.1)), aim, new Vec3(-out.z, 0, out.x), big * 0.85f, ticks + 1 + i));
        }
    }

    /** The rip: every blade of the garden breaks into black shards and is gone. */
    private static void shatter(ClientLevel level, Garden g) {
        RandomSource rnd = level.random;
        for (Spike s : g.spikes) {
            if (ticks < s.born) continue;
            double len = 1.18 * s.size;
            for (int i = 0; i <= 4; i++) {
                Vec3 p = s.foot.add(s.axis.scale(len * (0.1 + 0.9 * i / 4.0)));
                BladeFx.add(level, ModParticles.DARK_SHARD.get(), p, BladeFx.sphere(rnd, 0.25).add(0, 0.12, 0));
                level.addParticle(INK, p.x, p.y, p.z, rnd.nextGaussian() * 0.05, 0.05, rnd.nextGaussian() * 0.05);
            }
            Vec3 tip = s.foot.add(s.axis.scale(len));
            if (rnd.nextInt(3) == 0) BladeFx.add(level, ModParticles.BLADE_FLASH.get(), tip, Vec3.ZERO);
            BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, under(level, s.foot.add(s.axis.scale(0.2))));
            for (int i = 0; i < 4; i++)
                level.addParticle(dirt, s.foot.x, s.foot.y + 0.2, s.foot.z, rnd.nextGaussian() * 0.1, 0.2, rnd.nextGaussian() * 0.1);
        }
        g.spikes.clear();
    }

    // ================================================================== tick
    public static void tick(Minecraft mc) {
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }
        ticks++;
        CombatConfig cfg = CombatConfig.get();
        RandomSource rnd = level.random;
        Iterator<Map.Entry<Integer, Garden>> it = GARDENS.entrySet().iterator();
        while (it.hasNext()) {
            Garden g = it.next().getValue();
            if (ticks - g.since > 20L * 6) {
                it.remove();
                continue;
            }
            if (g.centre == null || g.spreadAt < 0) continue;
            long age = ticks - g.spreadAt;
            // the ring of cracks running out
            if (age <= cfg.forestSpreadTicks + 1 && g.phase == ForestSystem.SPREAD) {
                double r = cfg.forestRadius * Math.min(1.0, age / (double) cfg.forestSpreadTicks);
                int n = (int) Math.max(8, r * 7);
                BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, under(level, g.centre));
                for (int i = 0; i < n; i++) {
                    double ang = rnd.nextDouble() * Math.PI * 2;
                    Vec3 p = ground(level, g.centre.add(Math.cos(ang) * r, 0, Math.sin(ang) * r)).add(0, 0.05, 0);
                    level.addParticle(INK, p.x, p.y, p.z, 0, 0.02, 0);
                    if (i % 3 == 0) level.addParticle(dirt, p.x, p.y, p.z, 0, 0.15, 0);
                }
                if (age == cfg.forestSpreadTicks / 2) {
                    for (int i = 0; i < 3; i++) {
                        double ang = rnd.nextDouble() * Math.PI * 2;
                        EffectsManager.groundFractureAt(level, ground(level, g.centre.add(Math.cos(ang) * r, 0, Math.sin(ang) * r)), 1.2);
                    }
                }
            }
            // a black haze low over the garden while it stands
            if (g.phase == ForestSystem.SPREAD && age > cfg.forestSpreadTicks) {
                for (int i = 0; i < 3; i++) {
                    double ang = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * cfg.forestRadius;
                    Vec3 p = g.centre.add(Math.cos(ang) * d, 0.1 + rnd.nextDouble() * 0.4, Math.sin(ang) * d);
                    level.addParticle(INK, p.x, p.y, p.z, 0, 0.01, 0);
                }
            }
            // the ones held up bleed down the blades
            for (int id : g.caught) {
                Entity e = level.getEntity(id);
                if (e != null && ticks % 3 == 0) BladeFx.bleed(level, e.position().add(0, e.getBbHeight() * 0.5, 0), 1);
            }
            // each blade bursts up with a spurt of earth
            for (Spike s : g.spikes) {
                if (s.born == ticks) {
                    BlockParticleOption dirt = new BlockParticleOption(ParticleTypes.BLOCK, under(level, s.foot.add(s.axis.scale(0.2))));
                    for (int i = 0; i < 6; i++)
                        level.addParticle(dirt, s.foot.x, s.foot.y + 0.2, s.foot.z, rnd.nextGaussian() * 0.12, 0.25, rnd.nextGaussian() * 0.12);
                    if (rnd.nextInt(3) == 0) sound(level, s.foot, SoundEvents.TRIDENT_HIT_GROUND, 0.5f, 0.8f + rnd.nextFloat() * 0.4f);
                }
            }
        }
    }

    // ================================================================== render
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || GARDENS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float partial = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack ps = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        for (Garden g : GARDENS.values()) {
            for (Spike s : g.spikes) {
                float age = ticks - s.born + partial;
                if (age <= 0f) continue;
                // out of the ground in 2-3 ticks, a little past full, back to it
                float k = Mth.clamp(age / 2.5f, 0f, 1f);
                float ext = age < 2.5f ? k * k * (3f - 2f * k) * 1.08f : 1f + 0.08f * Math.max(0f, 1f - (age - 2.5f) / 3f);
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(s.foot.add(s.axis.scale(0.6 * s.size))));
                BladeRenderer.spike(ps, buffers, s.foot.subtract(cam), s.axis, s.across, s.size, ext, light);
            }
        }
        buffers.endBatch();
    }

    public static void clear() {
        GARDENS.clear();
    }
}
