package dev.bgblades.client;

import dev.bgblades.client.fx.BladeFx;
import dev.bgblades.client.fx.BloodScreen;
import dev.bgblades.client.fx.DustFx;
import dev.bgblades.client.fx.EffectsManager;
import dev.bgblades.client.fx.SlashFx;
import dev.bgblades.client.fx.SeveredLimbs;
import dev.bgblades.combat.MkReaperSystem;
import dev.bgblades.config.CombatConfig;
import dev.bgblades.network.NetworkManager;
import dev.bgblades.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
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
import java.util.List;
import java.util.Map;

/**
 * Malakor's ability 3 - the reaping, on the client: the move runs on its own clock from START (the timeline of
 * {@link MkReaperSystem}). His own client keeps his facing fixed, moves him forward during the spin and locks the
 * camera's angle for the whole move (third person, as in ability 1: MkCamLock); every client draws the cuts - the
 * rising cut, the big cut at the end of the turn, the red cut trails off the tips in the spin, the kama driven into the
 * ground - and the kama's own trails (SlashFx).
 */
public final class ClientMkReaper {
    private static final class State {
        final long start;
        float yaw;
        final Vec3 fwd, right;
        /** The final: its victim, when it began, where the victim lies (for the shaking), the head on the point. */
        int victim = -1;
        long finalStart;
        Vec3 victimBase;
        java.util.function.Consumer<Vec3> releaseHead;

        State(long start, float yaw) {
            this.start = start;
            this.yaw = yaw;
            Vec3 f = Vec3.directionFromRotation(0, yaw);
            this.fwd = new Vec3(f.x, 0, f.z).normalize();
            this.right = new Vec3(-fwd.z, 0, fwd.x);
        }
    }

    private static final Map<Integer, State> STATES = new HashMap<>();
    private static long ticks;
    private static long readyAt;
    private static int cooldownTotal = 1;

    private ClientMkReaper() {}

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

    public static void onMessage(NetworkManager.MkReaperMsg m) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Entity owner = level.getEntity(m.ownerId());
        if (owner == mc.player) {
            readyAt = ticks + m.cooldown();
            if (m.phase() == MkReaperSystem.START) cooldownTotal = Math.max(1, m.cooldown());
        }
        if (m.phase() == MkReaperSystem.FINAL) {
            State st = STATES.get(m.ownerId());
            if (st != null) {
                st.victim = m.target();
                st.finalStart = ticks;
                SeveredLimbs.slowFor(level, m.target(), MkReaperSystem.F_SLOW);
                SlashFx.slowMo(level.getGameTime() + MkReaperSystem.F_SLOW, 0.33f);
                Entity v = level.getEntity(m.target());
                if (v != null) {
                    Vec3 at = v.position().add(0, v.getBbHeight() * 0.55, 0);
                    sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 1f, 0.5f);
                    sound(level, at, SoundEvents.WARDEN_HEARTBEAT, 1f, 0.6f);
                    sound(level, at, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1f, 0.8f);
                    for (int i = 0; i < 4; i++) BladeFx.spray(level, at, BladeFx.sphere(level.random, 1.0).add(0, 0.4, 0).normalize(), 10, 0.3);
                }
            }
            return;
        }
        if (m.phase() == MkReaperSystem.START) {
            if (owner == null) return;
            STATES.put(m.ownerId(), new State(ticks, owner.getYRot()));
            // the first cut: the right kama's trail from the swing back until it is up in front
            SlashFx.armWindows(owner, new float[]{5.5f, 11f, -1, -1}, 4f, false, true);
            if (owner == mc.player) MkCamLock.begin(mc);
            return;
        }
        STATES.remove(m.ownerId());
        if (owner == mc.player) MkCamLock.stop(mc);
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
            Entity e = level.getEntity(en.getKey());
            State st = en.getValue();
            int age = (int) (ticks - st.start);
            if (!(e instanceof LivingEntity a) || !a.isAlive() || age > MkReaperSystem.STAB + MkReaperSystem.F_LEN + 30) {
                if (e == mc.player) MkCamLock.stop(mc);
                it.remove();
                continue;
            }
            if (a == mc.player) hold(mc, st, age);
            if (st.victim < 0 || age <= MkReaperSystem.STAB) fx(level, a, st, age, mc);
            if (st.victim >= 0) finalFx(level, a, st, mc);
        }
    }

    /** His own client: the facing held as it was; during the spin he advances. */
    private static void hold(Minecraft mc, State st, int age) {
        var p = mc.player;
        p.setYRot(st.yaw);
        p.yRotO = st.yaw;
        p.setYBodyRot(st.yaw);
        p.yBodyRotO = st.yaw;
        p.setYHeadRot(st.yaw);
        p.yHeadRotO = st.yaw;
        Vec3 v = p.getDeltaMovement();
        if (st.victim >= 0) {
            // the final: walks up to the one lying there, facing its head
            Entity vic = p.level().getEntity(st.victim);
            int ft = (int) (ticks - st.finalStart);
            if (vic instanceof LivingEntity lv) {
                Vec3 head = headOf(lv);
                Vec3 d = head.subtract(p.position()).multiply(1, 0, 1);
                if (ft >= MkReaperSystem.F_PULL && d.lengthSqr() > 0.01) {
                    st.yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
                }
                if (ft >= MkReaperSystem.F_WALK0 && ft < MkReaperSystem.F_WALK1) {
                    Vec3 spot = head.subtract(d.normalize().scale(1.25));
                    Vec3 go = spot.subtract(p.position()).multiply(1, 0, 1);
                    double left = MkReaperSystem.F_WALK1 - ft;
                    Vec3 step = go.scale(1.0 / Math.max(1.0, left));
                    if (step.length() > 0.3) step = step.normalize().scale(0.3);
                    p.setDeltaMovement(step.x, v.y, step.z);
                } else {
                    p.setDeltaMovement(0, Math.min(0, v.y), 0);
                }
            } else {
                p.setDeltaMovement(0, Math.min(0, v.y), 0);
            }
        } else if (age >= MkReaperSystem.JUMP && age < MkReaperSystem.SPIN1) {
            // he goes forward through the jump and the spin alike
            Vec3 f = st.fwd.scale(CombatConfig.get().mkReaperAdvance);
            p.setDeltaMovement(f.x, v.y, f.z);
        } else {
            p.setDeltaMovement(0, Math.min(0, v.y), 0);
        }
        // while the locked camera (a stand) is the camera entity, vanilla stops sending his position to the server:
        // send it ourselves, so the server knows where he has advanced to (the hits, the drag)
        if (mc.getCameraEntity() != p) {
            p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(),
                    st.yaw, p.getXRot(), p.onGround()));
        }
    }

    /** Where the head of a body lying there is (its Head joint), else about. */
    private static Vec3 headOf(LivingEntity v) {
        Vec3 h = ClientFxJoints.joint(v, "Head");
        return h != null ? h : v.position().add(0, 0.3, 0);
    }

    /** The twirl of the right kama in his hand (radians, counter-clockwise), raised before the head: 0 otherwise. */
    public static float twirl(LivingEntity e, float partial) {
        State st = STATES.get(e.getId());
        if (st == null || st.victim < 0) return 0f;
        float ft = ticks - st.finalStart + partial - 1f;
        float a = MkReaperSystem.F_WALK1, b = MkReaperSystem.F_HEAD - 1.5f;
        if (ft <= a || ft >= b) return 0f;
        float u = (ft - a) / (b - a);
        return -(float) (Math.PI * 2 * 2 * (u * u * (3 - 2 * u)));
    }

    private static List<LivingEntity> near(ClientLevel level, LivingEntity a, double r) {
        Vec3 c = a.position();
        return level.getEntitiesOfClass(LivingEntity.class, a.getBoundingBox().inflate(r + 1),
                v -> v != a && v.isAlive() && v.position().subtract(c).multiply(1, 0, 1).length() <= r + v.getBbWidth() * 0.5);
    }

    private static void fx(ClientLevel level, LivingEntity a, State st, int age, Minecraft mc) {
        RandomSource r = level.random;
        CombatConfig cfg = CombatConfig.get();
        Vec3 pos = a.position(), up = new Vec3(0, 1, 0), f = st.fwd, rt = st.right;
        if (age == 3) {
            sound(level, pos, SoundEvents.ARMOR_EQUIP_LEATHER, 0.8f, 0.8f);
            for (int i = 0; i < 4; i++) BladeFx.add(level, ModParticles.DUST_PUFF.get(), pos.add(f.scale(0.5)), BladeFx.sphere(r, 0.05).add(0, 0.02, 0));
        }
        if (age == 6) sound(level, pos, SoundEvents.TRIDENT_RIPTIDE_1, 0.6f, 1.5f);
        if (age == MkReaperSystem.HIT1) {
            // the rising cut in front: low on his right up to high on his left, the tip leading
            Vec3 c = pos.add(0, 1.0, 0).add(f.scale(0.7));
            Vec3 from = rt.scale(0.5).add(up.scale(-0.8)).add(f.scale(0.5)), to = rt.scale(-0.6).add(up.scale(0.85)).add(f.scale(0.5));
            SlashFx.arcFromTo(c, from, to, 1.7, 0.1, 0.36, 9f, 1f);
            SlashFx.arcFromTo(c.add(f.scale(0.15)), from, to, 1.35, 0.1, 0.18, 8f, 0.6f);
            SlashFx.flash(c.add(f.scale(0.6)), to.subtract(from), 3.4, 0.09, 5f);
            sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.75f);
            for (LivingEntity v : near(level, a, cfg.mkReaperReach)) {
                Vec3 d = v.position().subtract(pos).multiply(1, 0, 1);
                if (d.lengthSqr() > 0.04 && d.normalize().dot(f) < 0.15) continue;
                hit(level, a, v, to.subtract(from).normalize(), mc, false);
            }
        }
        if (age == 13) sound(level, pos, SoundEvents.ARMOR_EQUIP_IRON, 0.7f, 1.4f);
        if (age == 23) SlashFx.armWindows(a, new float[]{1f, 7f, 1f, 7f}, 5f, true, true);
        if (age > 13 && age < 26 && age % 3 == 0) sound(level, pos, SoundEvents.PLAYER_ATTACK_SWEEP, 0.35f, 0.7f + age * 0.02f);
        if (age == MkReaperSystem.HIT2) {
            // the big cut with both kama: from high on his right down to low on his left, tips leading down
            Vec3 c = pos.add(0, 1.2, 0).add(f.scale(0.5));
            Vec3 from = rt.scale(0.55).add(up.scale(0.85)).add(f.scale(0.3)), to = rt.scale(-0.75).add(up.scale(-0.7)).add(f.scale(0.4));
            for (int i = 0; i < 4; i++)
                SlashFx.arcFromTo(c.add(f.scale(0.1 * i)), from, to, 2.6 - i * 0.3, 0.15, 0.46 - i * 0.08, 11f, i == 1 ? 0.55f : 1f);
            SlashFx.flash(c.add(f.scale(0.8)), to.subtract(from), 5.0, 0.12, 6f);
            SlashFx.flash(c.add(f.scale(0.5)).add(rt.scale(0.3)), to.subtract(from).add(rt.scale(0.4)), 4.0, 0.08, 5f);
            sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.55f);
            sound(level, c, SoundEvents.TRIDENT_RIPTIDE_2, 0.8f, 1.1f);
            EffectsManager.shake(c, 0.7f, 6);
            for (LivingEntity v : near(level, a, cfg.mkReaperReach)) hit(level, a, v, to.subtract(from).normalize(), mc, true);
        }
        if (age == MkReaperSystem.SPIN0 - 1) SlashFx.armWindows(a, new float[]{0.5f, MkReaperSystem.SPIN1 - MkReaperSystem.SPIN0 + 1.5f, 0.5f, MkReaperSystem.SPIN1 - MkReaperSystem.SPIN0 + 1.5f}, 5f, true, true);
        if (age == MkReaperSystem.JUMP) {
            // the jump
            sound(level, pos, SoundEvents.PLAYER_ATTACK_SWEEP, 0.8f, 0.6f);
            for (int i = 0; i < 8; i++) BladeFx.add(level, ModParticles.DUST_PUFF.get(), pos.add(BladeFx.sphere(r, 0.4).multiply(1, 0, 1)), BladeFx.sphere(r, 0.08).add(0, 0.05, 0));
        }
        if (age >= MkReaperSystem.SPIN0 && age < MkReaperSystem.SPIN1) {
            // the spin in the air, turned over on his side: the red cuts go round in a vertical wheel in front of
            // him (the front going down), a block and a half up
            int k = age - MkReaperSystem.SPIN0;
            double turn = Math.toRadians(MkReaperSystem.SPIN_RATE * k);
            Vec3 c = pos.add(0, 1.5 + 0.4, 0);   // a block and a half up (anims_malakor S3_HOVER)
            for (int i = 0; i < 2; i++) {
                double a0 = -turn + i * Math.PI + r.nextDouble() * 0.4;
                Vec3 x = f.scale(Math.cos(a0 + 2.1)).add(up.scale(Math.sin(a0 + 2.1)));
                Vec3 x2 = f.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
                SlashFx.arcFromTo(c.add(rt.scale(-0.25 + r.nextDouble() * 0.5)), x, x2, 1.35 + r.nextDouble() * 0.35, 0.05, 0.16 + r.nextDouble() * 0.1, 6f,
                        r.nextFloat() < 0.3f ? 0.55f : 1f);
            }
            Vec3 tip = dev.bgblades.client.KamaRenderer.tip(a, true);
            if (tip != null && tip.y < pos.y + 0.2) {
                Vec3 g = new Vec3(tip.x, pos.y + 0.05, tip.z);
                var gst = level.getBlockState(BlockPos.containing(g.x, pos.y - 0.2, g.z));
                if (!gst.isAir()) DustFx.burst(level, g, f.add(0, 0.6, 0).normalize(), gst, 4);
                BladeFx.add(level, ModParticles.DARK_SHARD.get(), g, f.scale(0.2).add(0, 0.2, 0));
            }
            if (k % 4 == 0) {
                for (int i = 0; i < 10; i++) {
                    double an = i * Math.PI * 2 / 10;
                    Vec3 d = f.scale(Math.cos(an)).add(rt.scale(Math.sin(an)));
                    BladeFx.add(level, ModParticles.DUST_PUFF.get(), pos.add(d.scale(0.6)).add(0, 0.05, 0), d.scale(0.14).add(0, 0.02, 0));
                }
            }
            if (k % 3 == 0) BladeFx.add(level, ModParticles.MK_MIST.get(), c.add(BladeFx.sphere(r, 1.6).multiply(1, 0.3, 1)), Vec3.ZERO);
            if (k % 2 == 0) sound(level, c, SoundEvents.PLAYER_ATTACK_SWEEP, 0.6f, 1.1f + r.nextFloat() * 0.4f);
            if (k % cfg.mkReaperSpinHitEvery == 0) {
                for (LivingEntity v : near(level, a, cfg.mkReaperSpinRadius)) {
                    Vec3 d = v.position().subtract(pos).multiply(1, 0, 1);
                    Vec3 tan = new Vec3(-d.z, 0, d.x);
                    hit(level, a, v, tan.lengthSqr() < 1e-4 ? rt : tan.normalize(), mc, false);
                }
            }
        }
        if (age == MkReaperSystem.SPIN1) SlashFx.armWindows(a, new float[]{0.5f, MkReaperSystem.STAB - MkReaperSystem.SPIN1 + 0.5f, -1, -1}, 6f, true, true);
        if (age == MkReaperSystem.STAB) {
            Vec3 at = pos.add(f.scale(1.25)).add(0, 0.05, 0);
            Vec3 c = pos.add(0, 1.4, 0).add(f.scale(0.4));
            Vec3 from = rt.scale(0.5).add(up.scale(0.9)), to = f.scale(0.75).add(up.scale(-0.75));
            SlashFx.arcFromTo(c, from, to, 1.9, 0.0, 0.42, 10f, 1f);
            SlashFx.arcFromTo(c, from, to, 1.6, 0.0, 0.2, 9f, 0.55f);
            SlashFx.flash(at.add(0, 0.9, 0), to.subtract(from), 3.4, 0.1, 5f);
            // the ground breaks round the kama
            BlockPos below = BlockPos.containing(at.x, pos.y - 0.2, at.z);
            var state = level.getBlockState(below);
            if (!state.isAir()) DustFx.burst(level, at, up, state, 26);
            BladeFx.add(level, ModParticles.WIND_RING.get(), at, new Vec3(0, 1.1, 0));
            for (int i = 0; i < 16; i++) BladeFx.add(level, ModParticles.DARK_SHARD.get(), at.add(BladeFx.sphere(r, 0.3)), BladeFx.sphere(r, 0.3).add(0, 0.3, 0));
            for (int i = 0; i < 12; i++) {
                double an = i * Math.PI * 2 / 12;
                Vec3 d = new Vec3(Math.cos(an), 0, Math.sin(an));
                BladeFx.add(level, ModParticles.MK_MIST.get(), at.add(d.scale(0.3)), d.scale(0.2).add(0, 0.04, 0));
            }
            dev.bgblades.client.fx.BloodStains.pool(level, at, 1.2);
            sound(level, at, SoundEvents.TRIDENT_HIT_GROUND, 1.0f, 0.6f);
            sound(level, at, SoundEvents.ANVIL_LAND, 0.5f, 0.6f);
            sound(level, at, SoundEvents.GENERIC_EXPLODE, 0.5f, 1.4f);
            EffectsManager.shake(at, 1.1f, 10);
            for (LivingEntity v : near(level, a, cfg.mkReaperStabRadius)) hit(level, a, v, v.position().subtract(pos).normalize(), mc, true);
        }
        if (age > MkReaperSystem.STAB && age < MkReaperSystem.PULL - 1 && age % 3 == 0) {
            BladeFx.add(level, ModParticles.MK_MIST.get(), pos.add(f.scale(1.25)).add(0, 0.2, 0), new Vec3(0, 0.02, 0));
        }
        if (age == MkReaperSystem.PULL - 1) {
            // pulled out of the ground
            Vec3 at = pos.add(f.scale(1.25)).add(0, 0.05, 0);
            var state = level.getBlockState(BlockPos.containing(at.x, pos.y - 0.2, at.z));
            if (!state.isAir()) DustFx.burst(level, at, up, state, 10);
            for (int i = 0; i < 6; i++) BladeFx.add(level, ModParticles.DARK_SHARD.get(), at, BladeFx.sphere(r, 0.2).add(0, 0.25, 0));
            sound(level, at, SoundEvents.TRIDENT_RETURN, 0.8f, 1.2f);
        }
    }

    /** The final, every tick from the stab: the one lying there shakes, staring at him; the head on the point. */
    private static void finalFx(ClientLevel level, LivingEntity a, State st, Minecraft mc) {
        int ft = (int) (ticks - st.finalStart);
        Entity ve = level.getEntity(st.victim);
        if (!(ve instanceof LivingEntity v)) return;
        RandomSource r = level.random;
        if (ft >= MkReaperSystem.F_SLIDE - 2 && ft < MkReaperSystem.F_RIP && v.isAlive()) {
            // shaking with fear, the eyes on him as he comes
            if (st.victimBase == null || ft == MkReaperSystem.F_SLIDE) st.victimBase = v.position();
            double j = 0.028;
            v.setPos(st.victimBase.x + (r.nextDouble() - 0.5) * j * 2, st.victimBase.y, st.victimBase.z + (r.nextDouble() - 0.5) * j * 2);
            Vec3 d = a.position().subtract(v.position());
            float yaw = (float) (Mth.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
            v.setYHeadRot(yaw);
            v.yHeadRotO = yaw;
            if (ft % 7 == 0) BladeFx.bleed(level, v.position().add(0, 0.2, 0), 2);
        }
        if (ft == MkReaperSystem.F_PULL) sound(level, a.position(), SoundEvents.TRIDENT_RETURN, 0.8f, 1.2f);
        if (ft > MkReaperSystem.F_WALK0 && ft < MkReaperSystem.F_WALK1 && ft % 5 == 0) sound(level, a.position(), SoundEvents.ARMOR_EQUIP_LEATHER, 0.5f, 0.7f);
        if (ft > MkReaperSystem.F_WALK1 && ft < MkReaperSystem.F_HEAD - 1 && ft % 2 == 0) {
            Vec3 tip = dev.bgblades.client.KamaRenderer.tip(a, true);
            if (tip != null) BladeFx.add(level, ModParticles.MK_MIST.get(), tip, Vec3.ZERO);
            sound(level, a.position().add(0, 2, 0), SoundEvents.PLAYER_ATTACK_SWEEP, 0.4f, 1.7f);
        }
        if (ft == MkReaperSystem.F_HEAD) {
            Vec3 h = headOf(v);
            BladeFx.spray(level, h, new Vec3(0, 1, 0), 22, 0.35);
            dev.bgblades.client.fx.BloodStains.pool(level, v.position(), 1.0);
            SlashFx.flash(h.add(0, 0.6, 0), new Vec3(0, -1, 0.2), 2.4, 0.1, 4f);
            sound(level, h, SoundEvents.PLAYER_ATTACK_CRIT, 1.0f, 0.5f);
            sound(level, h, SoundEvents.TRIDENT_HIT, 1.0f, 0.7f);
            sound(level, h, SoundEvents.SLIME_SQUISH, 1.0f, 0.6f);
            EffectsManager.shake(h, 0.8f, 6);
            if (v == mc.player) BloodScreen.splash(1.0f);
        }
        if (ft == MkReaperSystem.F_RIP) {
            // the head comes off on the point
            Vec3 h = headOf(v);
            ClientLimbs.decapitate(v);
            st.releaseHead = SeveredLimbs.impaledHead(level, v, () -> dev.bgblades.client.KamaRenderer.tip(a, true));
            dev.bgblades.client.fx.PhotonFx.blood(h, new Vec3(0, 1, 0), 18, 0.3);
            for (int i = 0; i < 3; i++) BladeFx.spray(level, h, BladeFx.sphere(r, 1.0).add(0, 0.8, 0).normalize(), 12, 0.35);
            sound(level, h, SoundEvents.SLIME_SQUISH, 1.2f, 0.5f);
            sound(level, h, dev.bgblades.registry.ModSounds.HIT_FINISHER.get(), 1.0f, 0.75f);
        }
        if (ft == MkReaperSystem.F_FLING && st.releaseHead != null) {
            // a snap of the arm back: the head flies off the point, behind him
            Vec3 back = st.fwd.scale(-1);
            float yr = st.yaw * Mth.DEG_TO_RAD;
            back = new Vec3(Mth.sin(yr), 0, -Mth.cos(yr));
            st.releaseHead.accept(back.scale(0.55).add(0, 0.42, 0));
            st.releaseHead = null;
            sound(level, a.position().add(0, 2, 0), SoundEvents.PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
        }
    }

    private static void hit(ClientLevel level, LivingEntity a, LivingEntity v, Vec3 dir, Minecraft mc, boolean heavy) {
        Vec3 at = v.position().add(0, v.getBbHeight() * 0.6, 0);
        BladeFx.spray(level, at, dir, heavy ? 14 : 8, heavy ? 0.3 : 0.22);
        SlashFx.mark(a, at, level.random.nextDouble() * 120 - 60, heavy ? 2.2 : 1.5, heavy ? 0.14 : 0.1, heavy);
        sound(level, at, SoundEvents.PLAYER_ATTACK_CRIT, 0.7f, heavy ? 0.8f : 1.2f);
        if (v == mc.player) BloodScreen.splash(heavy ? 0.6f : 0.35f);
    }

    private static void sound(ClientLevel level, Vec3 at, SoundEvent ev, float vol, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, ev, SoundSource.PLAYERS, vol, pitch, false);
    }
}
