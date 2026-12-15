package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.combat.MkCounterSystem;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Malakor's ability 4 - the counter, on the client (the clock of {@link MkCounterSystem}): the flare as he takes the
 * stance (red burst, black shards, a dark swirl at his feet), the stance held with the right kama's aura flaring (a
 * long red blade of it, KamaRenderer); the counter - the flash of the blow caught, the red burst on the one lifted,
 * the ring of cuts as he spins beneath it, the cuts in the air, the blast with black feathers and smoke, the cloud of
 * cuts it hangs in, the throw.
 */
public final class ClientMkCounter {
    private static final class State {
        final long start;
        long counterAt = -1;
        int target = -1;
        float yaw;
        Vec3 held;

        State(long start, float yaw) {
            this.start = start;
            this.yaw = yaw;
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private ClientMkCounter() {}

    public static boolean isBusy(Entity e) {
        return e != null && STATES.containsKey(e.getId());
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

    public static void clear() {
        STATES.clear();
    }

    /** How much the kama's aura flares (1 = as always): up in the stance, the right one most. */
    public static float auraBoost(Entity e, boolean right, float partial) {
        State st = STATES.get(e.getId());
        if (st == null) return 1f;
        float t = ticks - st.start + partial;
        if (st.counterAt >= 0) {
            float ct = ticks - st.counterAt + partial;
            return ct < MkCounterSystem.C_THROW ? 1.8f : Math.max(1f, 1.8f - (ct - MkCounterSystem.C_THROW) * 0.08f);
        }
        float k;
        if (t < 3) k = t / 3f;
        else if (t < MkCounterSystem.WIN1) k = 1f;
        else k = Math.max(0f, 1f - (t - MkCounterSystem.WIN1) / 6f);
        return 1f + k * (right ? 1.9f : 0.9f);
    }

    public static void onMessage(NetworkManager.MkCounterMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == MkCounterSystem.START) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == MkCounterSystem.START) {
            if (owner instanceof LivingEntity a) {
                STATES.put(m.ownerId(), new State(ticks, a.getYRot()));
                flare(level, a);
                screenFlash(a);
            }
            return;
        }
        if (m.phase() == MkCounterSystem.COUNTER) {
            State st = STATES.get(m.ownerId());
            Entity t = level.getEntity(m.target());
            if (st == null || !(owner instanceof LivingEntity a)) return;
            st.counterAt = ticks;
            st.target = m.target();
            Vec3 d = t != null ? t.position().subtract(a.position()).multiply(1, 0, 1) : Vec3.directionFromRotation(0, a.getYRot());
            if (d.lengthSqr() < 1e-4) d = Vec3.directionFromRotation(0, a.getYRot());
            d = d.normalize();
            st.yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            st.held = a.position().add(d.scale(1.6));
            caught(level, a);
            screenFlash(a);
            return;
        }
        STATES.remove(m.ownerId());
    }

    private static final int C_YANK = MkCounterSystem.C_YANK;

    /** Turned red a moment (the hurt overlay, set only while he is drawn: ClientMkCounter.Render). */
    public static boolean tinted(Entity e) {
        State st = STATES.get(e.getId());
        if (st == null) return false;
        if (st.counterAt >= 0) return ticks - st.counterAt <= MkCounterSystem.C_BLAST + 1;
        long t = ticks - st.start;
        return t >= 8 && t <= 14;
    }

    /** The screen flashes red for whoever is near when he takes the stance or catches a blow. */
    private static long flashAt = -100;

    private static void screenFlash(Entity a) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.distanceTo(a) < 18) flashAt = ticks;
    }

    @net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = dev.bgblades.BGBlades.MOD_ID, value = net.minecraftforge.api.distmarker.Dist.CLIENT)
    public static final class Render {
        private static final Map<LivingEntity, Integer> SAVED = new java.util.IdentityHashMap<>();

        @net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGHEST)
        public static void onRender(net.minecraftforge.client.event.RenderLivingEvent.Pre<?, ?> event) {
            LivingEntity e = event.getEntity();
            if (!tinted(e)) return;
            SAVED.putIfAbsent(e, e.hurtTime);
            e.hurtTime = Math.max(e.hurtTime, 6);
        }

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onStage(net.minecraftforge.client.event.RenderLevelStageEvent event) {
            if (event.getStage() != net.minecraftforge.client.event.RenderLevelStageEvent.Stage.AFTER_ENTITIES || SAVED.isEmpty()) return;
            SAVED.forEach((e, h) -> e.hurtTime = h);
            SAVED.clear();
        }

        @net.minecraftforge.eventbus.api.SubscribeEvent
        public static void onGui(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
            float k = 1f - (ticks - flashAt + event.getPartialTick()) / 6f;
            if (k <= 0f) return;
            int alpha = (int) (Mth.clamp(k, 0f, 1f) * 0.45f * 255);
            var g = event.getGuiGraphics();
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), (alpha << 24) | 0xFF2838);
        }
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent ev, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, ev, SoundSource.PLAYERS, vol, pitch, false);
    }

    /** Taking the stance: a red flare, black shards flung out, red cuts round him. */
    private static void flare(ClientLevel level, LivingEntity a) {
        RandomSource r = level.random;
        Vec3 c = a.position().add(0, 1.0, 0);
        for (int i = 0; i < 24; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            if (d.lengthSqr() < 1e-4) continue;
            d = d.normalize();
            BladeFx.add(level, ModParticles.DARK_SHARD.get(), c.add(d.scale(0.4)), d.scale(0.35 + r.nextDouble() * 0.3));
            if (i % 2 == 0) BladeFx.add(level, ModParticles.MK_MIST.get(), c.add(d.scale(0.6)), d.scale(0.12));
            if (i % 3 == 0) BladeFx.add(level, ModParticles.MK_GLINT.get(), c.add(d.scale(0.5)), d.scale(0.2));
        }
        for (int i = 0; i < 6; i++) {
            Vec3 n = BladeFx.sphere(r, 1.0);
            if (n.lengthSqr() > 1e-4) SlashFx.arc(c.add(BladeFx.sphere(r, 0.2)), n, 0.9 + r.nextDouble() * 0.5, 0.1, r.nextDouble() * Math.PI * 2,
                    Math.toRadians(120 + r.nextDouble() * 100), 0.18, 7f);
        }
        sound(level, c, SoundEvents.TRIDENT_RIPTIDE_1, 0.8f, 0.8f);
        sound(level, c, SoundEvents.WARDEN_HEARTBEAT, 1.0f, 1.2f);
        EffectsManager.shake(c, 0.5f, 5);
    }

    /** The blow caught: a flash, a ring of light, red sparks. */
    private static void caught(ClientLevel level, LivingEntity a) {
        RandomSource r = level.random;
        Vec3 c = a.position().add(0, 1.1, 0);
        for (int i = 0; i < 6; i++) {
            Vec3 d = BladeFx.sphere(r, 1.0);
            if (d.lengthSqr() > 1e-4) SlashFx.redFlash(c, d, 2.6, 0.08, 4f);
        }
        SlashFx.ring(c, UP, 0.4, 2.6, 0.18, 5f, true);
        for (int i = 0; i < 20; i++) BladeFx.add(level, ModParticles.MK_GLINT.get(), c, BladeFx.sphere(r, 0.5));
        sound(level, c, SoundEvents.SHIELD_BLOCK, 1.0f, 0.7f);
        sound(level, c, SoundEvents.TRIDENT_HIT, 1.0f, 0.6f);
        sound(level, c, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 0.9f, 1.2f);
        EffectsManager.shake(c, 1.0f, 6);
    }

    public static void tick(Minecraft mc) {
        ticks++;
        ClientLevel level = mc.level;
        if (level == null) {
            STATES.clear();
            return;
        }
        Iterator<Map.Entry<Integer, State>> it = STATES.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, State> en = it.next();
            State st = en.getValue();
            Entity e = level.getEntity(en.getKey());
            int t = (int) (ticks - st.start);
            if (!(e instanceof LivingEntity a) || !a.isAlive() || t > MkCounterSystem.LEN + MkCounterSystem.C_LEN + 40) {
                it.remove();
                continue;
            }
            if (a == mc.player) {
                var p = mc.player;
                if (st.counterAt >= 0) {
                    p.setYRot(st.yaw);
                    p.yRotO = st.yaw;
                    p.setYBodyRot(st.yaw);
                    p.setYHeadRot(st.yaw);
                }
                Vec3 v = p.getDeltaMovement();
                p.setDeltaMovement(0, Math.min(0, v.y), 0);
            }
            if (st.counterAt < 0) stanceFx(level, a, t);
            else counterFx(level, a, st, (int) (ticks - st.counterAt), mc);
        }
    }

    private static void stanceFx(ClientLevel level, LivingEntity a, int t) {
        RandomSource r = level.random;
        Vec3 feet = a.position();
        if (t < 8) {
            // a dark swirl round his feet
            float yr = a.getYRot() * Mth.DEG_TO_RAD;
            Vec3 f = new Vec3(-Mth.sin(yr), 0, Mth.cos(yr)), rt = new Vec3(-f.z, 0, f.x);
            for (int i = 0; i < 2; i++)
                SlashFx.arcStyled(feet.add(0, 0.06, 0), f, rt, 0.9 + t * 0.06, 0, -t * 0.7 + i * Math.PI, 1.8, 0.14, 3f, SlashFx.DARK | SlashFx.FLAT);
        }
        if (t >= 3 && t < MkCounterSystem.WIN1) {
            // the stance: red aura rising off him
            Vec3 p = feet.add(BladeFx.sphere(r, 0.45).multiply(1, 0, 1)).add(0, 0.2 + r.nextDouble() * 1.6, 0);
            BladeFx.add(level, ModParticles.MK_MIST.get(), p, new Vec3(0, 0.04, 0));
            if (t % 3 == 0) {
                Vec3 tip = KamaRenderer.tip(a, true);
                if (tip != null) BladeFx.add(level, ModParticles.MK_GLINT.get(), tip, Vec3.ZERO);
            }
            if (t % 5 == 0) BladeFx.add(level, ModParticles.MK_DROP.get(), p, Vec3.ZERO);
        }
        if (t == MkCounterSystem.WIN1) sound(level, feet, SoundEvents.ARMOR_EQUIP_IRON, 0.6f, 0.9f);
    }

    private static void counterFx(ClientLevel level, LivingEntity a, State st, int ct, Minecraft mc) {
        RandomSource r = level.random;
        Entity te = level.getEntity(st.target);
        Vec3 tc = te != null ? te.position().add(0, te.getBbHeight() * 0.5, 0) : st.held.add(0, 3.5, 0);
        Vec3 feet = a.position();
        float yr = st.yaw * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yr), 0, Mth.cos(yr)), rt = new Vec3(-f.z, 0, f.x);
        if (ct >= 1 && ct <= 6) {
            // thrown up turning: red cuts whirling round him, black shards circling
            Vec3 c = feet.add(0, 1.0 + Math.sin(ct / 6.0 * Math.PI), 0);
            Vec3 n = BladeFx.sphere(r, 1.0);
            if (n.lengthSqr() > 1e-4) SlashFx.arc(c, n, 0.9 + r.nextDouble() * 0.4, 0.1, r.nextDouble() * Math.PI * 2, Math.toRadians(150), 0.18, 6f);
            for (int i = 0; i < 3; i++) {
                double an = ct * 0.9 + i * 2.1;
                BladeFx.add(level, ModParticles.DARK_SHARD.get(), c.add(f.scale(Math.cos(an) * 1.1)).add(rt.scale(Math.sin(an) * 1.1)), UP.scale(0.05));
            }
        }
        if (ct >= C_YANK && ct <= C_YANK + 3) {
            // the red burst on the one yanked up
            for (int i = 0; i < 3; i++) {
                Vec3 n = BladeFx.sphere(r, 1.0);
                if (n.lengthSqr() > 1e-4) SlashFx.arc(tc.add(BladeFx.sphere(r, 0.3)), n, 0.7 + r.nextDouble() * 0.6, 0.1, r.nextDouble() * Math.PI * 2,
                        Math.toRadians(120 + r.nextDouble() * 100), 0.2, 7f);
            }
            for (int i = 0; i < 6; i++) BladeFx.add(level, ModParticles.DARK_SHARD.get(), tc, BladeFx.sphere(r, 0.4));
            BladeFx.add(level, ModParticles.MK_MIST.get(), tc, BladeFx.sphere(r, 0.05));
        }
        if (ct >= 6 && ct <= 11) {
            // the ring of cuts round him as he spins low (counter-clockwise)
            double th = -(ct - 6) * Math.PI * 0.4;
            SlashFx.arcStyled(feet.add(0, 0.25, 0), f, rt, 1.7, 0, th + Math.PI * 0.6, -2.2, 0.12, 4f, SlashFx.FLAT);
            SlashFx.arcStyled(feet.add(0, 0.45, 0), f, rt, 2.1, 0, th, -2.0, 0.05, 4f, SlashFx.FLAT);
            if (ct % 2 == 0) sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1.3f);
        }
        if (ct == C_YANK) sound(level, tc, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
        if (ct == MkCounterSystem.C_H1) {
            // the rising cut: a pillar of red and black from the ground up through it
            Vec3 mid = new Vec3(tc.x, (feet.y + tc.y) * 0.5 + 0.5, tc.z);
            SlashFx.redFlash(mid, UP, tc.y - feet.y + 2.5, 0.2, 7f);
            SlashFx.darkFlash(mid, UP, tc.y - feet.y + 3.5, 0.09, 8f);
            SlashFx.arcFromTo(tc.subtract(f.scale(0.8)), UP.scale(-1).add(f.scale(0.2)), UP.add(f.scale(0.2)), 1.6, 0.1, 0.34, 8f, 1f);
        }
        if (ct == MkCounterSystem.C_H1 || ct == MkCounterSystem.C_H2 || ct == MkCounterSystem.C_H3) {
            boolean big = ct == MkCounterSystem.C_H3;
            Vec3 from = ct == MkCounterSystem.C_H2 ? rt.scale(-0.7).add(UP.scale(0.8)) : rt.scale(0.7).add(UP.scale(0.8));
            Vec3 to = from.scale(-1).add(f.scale(0.3));
            SlashFx.arcFromTo(tc.subtract(f.scale(0.6)), from, to, big ? 2.4 : 1.7, 0.1, big ? 0.44 : 0.3, 9f, 1f);
            SlashFx.redFlash(tc, to.subtract(from), big ? 4.6 : 3.2, 0.09, 5f);
            if (big) {
                // the big one across: an X, and a line of red straight up and down through it
                Vec3 from2 = rt.scale(-0.7).add(UP.scale(0.8));
                SlashFx.arcFromTo(tc.subtract(f.scale(0.6)), from2, from2.scale(-1).add(f.scale(0.3)), 2.4, 0.1, 0.44, 9f, 0.6f);
                SlashFx.redFlash(tc, from2.scale(-1).subtract(from2), 4.6, 0.09, 5f);
                SlashFx.redFlash(tc, UP, 7.0, 0.14, 6f);
                EffectsManager.shake(tc, 0.9f, 6);
            }
            BladeFx.spray(level, tc, to.subtract(from).normalize(), big ? 16 : 10, 0.3);
            sound(level, tc, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, big ? 0.6f : 1.0f);
            sound(level, tc, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.8f);
            if (te == mc.player) BloodScreen.splash(big ? 0.7f : 0.4f);
        }
        if (ct == MkCounterSystem.C_BLAST) {
            // the blast: red cuts all round it, black feathers and smoke flung out
            for (int i = 0; i < 16; i++) {
                Vec3 n = BladeFx.sphere(r, 1.0);
                if (n.lengthSqr() > 1e-4) SlashFx.arc(tc.add(BladeFx.sphere(r, 0.4)), n, 1.0 + r.nextDouble() * 1.2, 0.3, r.nextDouble() * Math.PI * 2,
                        Math.toRadians(140 + r.nextDouble() * 120), 0.22 + r.nextDouble() * 0.15, 10f + r.nextInt(5));
            }
            for (int i = 0; i < 30; i++) {
                Vec3 d = BladeFx.sphere(r, 1.0);
                if (d.lengthSqr() < 1e-4) continue;
                d = d.normalize();
                BladeFx.add(level, ModParticles.CROW_FEATHER.get(), tc.add(d.scale(0.5)), d.scale(0.25 + r.nextDouble() * 0.2));
                if (i % 2 == 0) BladeFx.add(level, ModParticles.DARK_SHARD.get(), tc, d.scale(0.5));
                if (i % 3 == 0) BladeFx.add(level, ModParticles.WING_CLOUD.get(), tc.add(d.scale(0.6)), d.scale(0.08));
                if (i % 3 == 1) BladeFx.add(level, ModParticles.MK_MIST.get(), tc.add(d.scale(0.8)), d.scale(0.15));
            }
            for (int i = 0; i < 4; i++) BladeFx.spray(level, tc, BladeFx.sphere(r, 1.0).normalize(), 10, 0.35);
            sound(level, tc, SoundEvents.GENERIC_EXPLODE, 0.9f, 1.2f);
            sound(level, tc, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.8f);
            EffectsManager.shake(tc, 1.4f, 10);
            if (te == mc.player) BloodScreen.splash(1.0f);
        }
        if (ct > MkCounterSystem.C_BLAST && ct < MkCounterSystem.C_THROW) {
            // it hangs there in a cloud of cuts, feathers drifting off
            for (int i = 0; i < 2; i++) {
                Vec3 n = BladeFx.sphere(r, 1.0);
                if (n.lengthSqr() > 1e-4) SlashFx.arcStyled(tc.add(BladeFx.sphere(r, 0.4)), n.cross(UP).lengthSqr() > 1e-4 ? n.cross(UP).normalize() : rt,
                        n.normalize(), 0.6 + r.nextDouble() * 0.7, 0.1, r.nextDouble() * Math.PI * 2, 2.4, 0.16, 6f, r.nextBoolean() ? SlashFx.DARK : 0);
            }
            if (ct % 2 == 0) BladeFx.add(level, ModParticles.CROW_FEATHER.get(), tc.add(BladeFx.sphere(r, 0.6)), BladeFx.sphere(r, 0.1));
            BladeFx.add(level, ModParticles.WING_CLOUD.get(), tc.add(BladeFx.sphere(r, 0.7)), BladeFx.sphere(r, 0.02));
        }
        if (ct == MkCounterSystem.C_THROW) {
            // thrown away: the smoke stays up there, a thin red line hanging down out of it a while
            for (int i = 0; i < 16; i++) BladeFx.add(level, ModParticles.WING_CLOUD.get(), tc.add(BladeFx.sphere(r, 0.9)), BladeFx.sphere(r, 0.02));
            Vec3 line = new Vec3(tc.x, (feet.y + tc.y) * 0.5 + 0.4, tc.z);
            SlashFx.redFlash(line, UP, tc.y - feet.y + 1.4, 0.035, 45f);
            sound(level, tc, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.6f);
        }
    }
}
