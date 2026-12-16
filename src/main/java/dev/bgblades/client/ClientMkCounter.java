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
 * long red blade of it, KamaRenderer); the counter - the flash of the blow caught, the back flip (a red wheel, dust),
 * the crossed kama glinting, the dash, the scissor cut and its hit-lag (sparks hanging still), the long red streak
 * of the dash on past it, the quick red cuts running through it, the dust of its push back.
 */
public final class ClientMkCounter {
    private static final class State {
        final long start;
        long counterAt = -1;
        int target = -1;
        float yaw;
        /** Where it stood, where he started the dash. */
        Vec3 held, from, dashFrom;
        /** The final: it was cut in two at the waist (no cuts after, no push). */
        boolean fin;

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

    /** Held still, the view locked: the stance and the counter up to the end of his dash (then he is free to move). */
    public static boolean isLocked(Entity e) {
        State st = e == null ? null : STATES.get(e.getId());
        if (st == null) return false;
        return st.counterAt < 0 || ticks - st.counterAt <= MkCounterSystem.C_PAST + (st.fin ? MkCounterSystem.FIN_LAG : 0);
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
            return ct < MkCounterSystem.C_PAST + 2 ? 1.8f : Math.max(1f, 1.8f - (ct - MkCounterSystem.C_PAST - 2) * 0.08f);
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
        if (m.phase() == MkCounterSystem.COUNTER || m.phase() == MkCounterSystem.COUNTER_FIN) {
            State st = STATES.get(m.ownerId());
            Entity t = level.getEntity(m.target());
            if (st == null || !(owner instanceof LivingEntity a)) return;
            st.counterAt = ticks;
            st.fin = m.phase() == MkCounterSystem.COUNTER_FIN;
            st.target = m.target();
            Vec3 d = t != null ? t.position().subtract(a.position()).multiply(1, 0, 1) : Vec3.directionFromRotation(0, a.getYRot());
            if (d.lengthSqr() < 1e-4) d = Vec3.directionFromRotation(0, a.getYRot());
            d = d.normalize();
            st.yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            st.held = t != null ? t.position() : a.position().add(d.scale(1.6));
            st.from = a.position();
            caught(level, a);
            screenFlash(a);
            return;
        }
        if (m.phase() == MkCounterSystem.FINAL) {
            State st = STATES.get(m.ownerId());
            if (st != null) st.fin = true;
            if (owner instanceof LivingEntity a && level.getEntity(m.target()) instanceof LivingEntity t) waistCut(level, a, t, st, mc);
            return;
        }
        STATES.remove(m.ownerId());
    }

    /**
     * The final: the scissor cut takes it in two at the waist - the top half flies up into the air spinning, the legs
     * topple slowly forward and a pool of blood wells out of them (TornHalves.spawnWaistCut).
     */
    private static void waistCut(ClientLevel level, LivingEntity a, LivingEntity t, State st, Minecraft mc) {
        RandomSource r = level.random;
        Vec3 waist = t.position().add(0, t.getBbHeight() * 0.42, 0);
        float yr = (st != null ? st.yaw : a.getYRot()) * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yr), 0, Mth.cos(yr)), rt = new Vec3(-f.z, 0, f.x);
        SlashFx.redFlash(waist, rt, 4.6, 0.2, 8f);
        SlashFx.redFlash(waist, f, 5.0, 0.08, 14f);
        SlashFx.ring(waist, UP, 0.3, 2.4, 0.18, 6f, true);
        if (dev.bgblades.combat.LimbSystem.hasLimbs(t)) {
            Vec3 vel = f.scale(0.1).add(rt.scale((r.nextDouble() - 0.5) * 0.06)).add(0, 0.62 + r.nextDouble() * 0.08, 0);
            dev.bgblades.client.fx.TornHalves.spawnWaistCut(level, t, vel, 30);
            ClientImpale.markTorn(t.getId());
        }
        for (int i = 0; i < 5; i++) BladeFx.spray(level, waist, UP.add(BladeFx.sphere(r, 0.5)).normalize(), 12, 0.4);
        BladeFx.spray(level, waist, rt, 14, 0.4);
        BladeFx.spray(level, waist, rt.scale(-1), 14, 0.4);
        sound(level, waist, SoundEvents.TRIDENT_HIT, 1.0f, 0.7f);
        sound(level, waist, SoundEvents.SLIME_SQUISH, 1.0f, 0.5f);
        sound(level, waist, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.8f);
        EffectsManager.shake(waist, 1.4f, 10);
        if (t == mc.player) BloodScreen.splash(1.0f);
    }

    /** Turned red a moment (the hurt overlay, set only while he is drawn: ClientMkCounter.Render). */
    public static boolean tinted(Entity e) {
        State st = STATES.get(e.getId());
        if (st == null) return false;
        if (st.counterAt >= 0) return ticks - st.counterAt <= MkCounterSystem.C_PAST;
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
            if (a == mc.player && isLocked(a)) {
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
        Vec3 tc = te != null ? te.position().add(0, te.getBbHeight() * 0.5, 0) : st.held.add(0, 1.0, 0);
        Vec3 neck = te != null ? te.position().add(0, te.getBbHeight() * 0.8, 0) : tc.add(0, 0.5, 0);
        Vec3 feet = a.position();
        float yr = st.yaw * Mth.DEG_TO_RAD;
        Vec3 f = new Vec3(-Mth.sin(yr), 0, Mth.cos(yr)), rt = new Vec3(-f.z, 0, f.x);
        // the final's hit-lag: sparks hanging still on the cut; everything after it comes FIN_LAG later
        if (st.fin && ct > MkCounterSystem.C_HIT) {
            if (ct <= MkCounterSystem.C_HIT + MkCounterSystem.FIN_LAG) {
                for (int i = 0; i < 2; i++) BladeFx.add(level, ModParticles.MK_GLINT.get(), neck.add(rt.scale((r.nextDouble() - 0.5) * 1.6)), Vec3.ZERO);
                return;
            }
            ct -= MkCounterSystem.FIN_LAG;
        }
        if (ct == MkCounterSystem.C_FLIP0 || ct == MkCounterSystem.C_FLIP1) {
            // off the ground / down again: dust
            for (int i = 0; i < 6; i++) BladeFx.add(level, ModParticles.DUST_PUFF.get(), feet.add(BladeFx.sphere(r, 0.4).multiply(1, 0, 1)).add(0, 0.1, 0),
                    BladeFx.sphere(r, 0.06).multiply(1, 0, 1).add(0, 0.02, 0));
            sound(level, feet, ct == MkCounterSystem.C_FLIP0 ? SoundEvents.PLAYER_ATTACK_SWEEP : SoundEvents.ARMOR_EQUIP_NETHERITE, 0.9f, 1.4f);
        }
        if (ct > MkCounterSystem.C_FLIP0 && ct < MkCounterSystem.C_FLIP1) {
            // the flip: a red wheel turning backward round him, black shards and red mist shed
            Vec3 c = feet.add(0, 1.2, 0);
            SlashFx.arcStyled(c, f, UP, 1.1, 0, (ct - 2) * 1.0, 1.6, 0.12, 4f, ct % 2 == 0 ? SlashFx.DARK : 0);
            for (int i = 0; i < 3; i++) BladeFx.add(level, i == 0 ? ModParticles.DARK_SHARD.get() : ModParticles.MK_MIST.get(),
                    c.add(BladeFx.sphere(r, 0.5)), f.scale(0.05));
        }
        if (ct >= MkCounterSystem.C_FLIP1 && ct < MkCounterSystem.C_DASH0) {
            // the crossed kama: glints at the points, red mist rising
            for (boolean right : new boolean[] {true, false}) {
                Vec3 tip = KamaRenderer.tip(a, right);
                if (tip != null) BladeFx.add(level, ModParticles.MK_GLINT.get(), tip, Vec3.ZERO);
            }
            BladeFx.add(level, ModParticles.MK_MIST.get(), feet.add(BladeFx.sphere(r, 0.4).multiply(1, 0, 1)).add(0, 0.3 + r.nextDouble(), 0), new Vec3(0, 0.05, 0));
            if (ct == MkCounterSystem.C_SET) sound(level, feet, SoundEvents.TRIDENT_RIPTIDE_1, 0.8f, 1.3f);
        }
        if (ct == MkCounterSystem.C_DASH0) {
            st.dashFrom = feet;
            sound(level, feet, SoundEvents.TRIDENT_RIPTIDE_2, 1.0f, 1.5f);
            sound(level, feet, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
        }
        if ((ct >= MkCounterSystem.C_DASH0 && ct <= MkCounterSystem.C_HIT) || (ct > MkCounterSystem.C_GO && ct <= MkCounterSystem.C_PAST)) {
            // the dash: an afterimage of red and black left along the way
            Vec3 c = feet.add(0, 0.9, 0);
            for (int i = 0; i < 6; i++) {
                Vec3 p = c.subtract(f.scale(r.nextDouble() * 1.8)).add(BladeFx.sphere(r, 0.35));
                BladeFx.add(level, i % 2 == 0 ? ModParticles.DARK_SHARD.get() : ModParticles.MK_MIST.get(), p, f.scale(-0.05));
            }
            BladeFx.add(level, ModParticles.DUST_PUFF.get(), feet.add(0, 0.1, 0), f.scale(-0.1).add(0, 0.03, 0));
        }
        if (ct == MkCounterSystem.C_HIT) {
            // the scissor cut: two level crescents sweeping open from the middle through its neck, a white ring, sparks
            SlashFx.arcStyled(neck, f, rt, 1.8, 0.1, 0.0, 1.7, 0.3, 9f, SlashFx.FLAT);
            SlashFx.arcStyled(neck, f, rt, 1.8, 0.1, 0.0, -1.7, 0.3, 9f, SlashFx.FLAT);
            SlashFx.arcStyled(neck.add(0, -0.1, 0), f, rt, 1.5, 0.1, 0.0, 1.5, 0.12, 8f, SlashFx.FLAT | SlashFx.DARK);
            SlashFx.arcStyled(neck.add(0, -0.1, 0), f, rt, 1.5, 0.1, 0.0, -1.5, 0.12, 8f, SlashFx.FLAT | SlashFx.DARK);
            SlashFx.redFlash(neck, rt, 4.2, 0.14, 6f);
            SlashFx.ring(neck, f, 0.3, 2.2, 0.16, 5f, true);
            for (int i = 0; i < 18; i++) BladeFx.add(level, ModParticles.MK_GLINT.get(), neck, BladeFx.sphere(r, 0.5));
            BladeFx.spray(level, neck, rt, 8, 0.35);
            BladeFx.spray(level, neck, rt.scale(-1), 8, 0.35);
            sound(level, neck, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.6f);
            sound(level, neck, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 1.1f);
            EffectsManager.shake(neck, 1.2f, 5);
            if (te == mc.player) BloodScreen.splash(0.5f);
        }
        if (ct > MkCounterSystem.C_HIT && ct <= MkCounterSystem.C_GO) {
            // the hit-lag: sparks hanging still on the cut
            BladeFx.add(level, ModParticles.MK_GLINT.get(), neck.add(rt.scale((r.nextDouble() - 0.5) * 1.4)), Vec3.ZERO);
        }
        if (ct == MkCounterSystem.C_PAST && st.dashFrom != null) {
            // the long red streak of the whole dash, through it and on past it
            Vec3 a0 = st.dashFrom.add(0, 1.0, 0).subtract(f.scale(0.8)), a1 = feet.add(0, 1.0, 0).add(f.scale(1.2));
            Vec3 mid = a0.add(a1).scale(0.5);
            double len = a1.subtract(a0).length();
            SlashFx.redFlash(mid, f, len, 0.16, 12f);
            SlashFx.redFlash(mid.add(0, 0.05, 0), f, len * 1.1, 0.04, 26f);
            SlashFx.darkFlash(mid.add(0, -0.08, 0), f, len * 0.9, 0.06, 10f);
            sound(level, feet, SoundEvents.TRIDENT_HIT_GROUND, 1.0f, 0.7f);
        }
        if (ct > MkCounterSystem.C_SEQ0 && ct <= MkCounterSystem.C_SEQ1 && !st.fin) {
            // the quick cuts running through it, one after another
            boolean last = ct == MkCounterSystem.C_SEQ1;
            for (int i = 0; i < (last ? 4 : 1 + (ct % 2)); i++) {
                Vec3 d = BladeFx.sphere(r, 1.0);
                if (d.lengthSqr() < 1e-3) continue;
                d = d.normalize();
                Vec3 c = tc.add(BladeFx.sphere(r, 0.3));
                SlashFx.redFlash(c, d, last ? 4.0 : 2.8, last ? 0.12 : 0.08, 5f);
                Vec3 n = d.cross(UP).lengthSqr() > 1e-3 ? d.cross(UP).normalize() : rt;
                SlashFx.arcStyled(c, d, n, 0.8 + r.nextDouble() * 0.5, 0.1, -1.2, 2.4, 0.18, 6f, i % 2 == 0 ? 0 : SlashFx.DARK);
                BladeFx.spray(level, c, d, 5, 0.3);
            }
            for (int i = 0; i < 3; i++) BladeFx.add(level, ModParticles.DARK_SHARD.get(), tc, BladeFx.sphere(r, 0.35));
            sound(level, tc, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 1.2f + r.nextFloat() * 0.4f);
            sound(level, tc, SoundEvents.PLAYER_ATTACK_CRIT, 0.7f, 1.3f);
            if (last) {
                SlashFx.ring(tc, f, 0.4, 2.6, 0.2, 5f, true);
                for (int i = 0; i < 12; i++) BladeFx.add(level, ModParticles.MK_MIST.get(), tc, BladeFx.sphere(r, 0.25));
                sound(level, tc, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.8f);
                EffectsManager.shake(tc, 1.0f, 6);
            }
            if (te == mc.player) BloodScreen.splash(last ? 0.8f : 0.3f);
        }
        if (ct >= MkCounterSystem.C_PUSH0 && ct <= MkCounterSystem.C_PUSH1 && te != null && !st.fin) {
            // pushed back on its feet: dust off its feet, red mist trailing
            BladeFx.add(level, ModParticles.DUST_PUFF.get(), te.position().add(0, 0.1, 0), f.scale(-0.08).add(0, 0.03, 0));
            BladeFx.add(level, ModParticles.MK_MIST.get(), tc.add(BladeFx.sphere(r, 0.3)), Vec3.ZERO);
            if (ct == MkCounterSystem.C_PUSH0) sound(level, tc, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
        }
    }
}
