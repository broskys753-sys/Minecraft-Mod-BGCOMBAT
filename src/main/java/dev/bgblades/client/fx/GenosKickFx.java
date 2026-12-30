package dev.bgblades.client.fx;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.bgblades.BGBlades;
import dev.bgblades.client.animation.AnimationSystem;
import dev.bgblades.combat.CombatAction;
import dev.bgblades.combat.GenosKickSystem.Frame;
import dev.bgblades.registry.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import static dev.bgblades.combat.GenosKickSystem.*;

/**
 * 0.243: the second of Genos' ultimate as it is seen, after the user's video (tick = frame / 1.5): the explosion that throws him, the blow far off, the picture black, white, red; the kick in slow motion
 * (18.7-30.7) with its lightning, the fire behind the two of them standing almost still, splinters hanging in the air; faster again; low over the ground (GRIP), the flash and the way up (BLAST),
 * the fall, the ground on fire, the great arch of light and the slabs (SLAM). The film: only for the one who does it, and only if he has somebody; from its hit on the user's sound (0.244: the other one from tick 0 till then).
 * 0.244, nobody there: his second video (tick = frame / 1.5 - 10.5): stretched out through the air, fire growing before him; at TURN he goes round, leg first, in a great star of flames; it goes out, he stands.
 * The two of them move themselves on their own clients along the server's Frame (combat/GenosKickSystem).
 */
@Mod.EventBusSubscriber(modid = BGBlades.MOD_ID, value = Dist.CLIENT)
public final class GenosKickFx {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    /** The slow motion as it is shown; how long the ground stays broken after the end; slabs, blocks, splinters. */
    private static final float SLOW = 18.7f, QUICK = 30.7f;
    private static final int STAYS = 50, STRUCK = 9, SEEN = 12, UNSEEN = 33, SLABS = 17, BLOCKS = 26, BITS = 18;

    private static final class Run {
        final int owner;
        int target = -1, t;
        boolean over;
        /** null till he sets off. */
        Frame f;
        /** The film is running for him; which side of the line it is on from GRIP on. */
        boolean film;
        int side = -1;
        BlockState block;
        /** Where he was when he met somebody on his way (null: he had him from the start). */
        Vec3 ground, from;
        /** The player here is the one who is hit, and sees the film of it just now. */
        boolean seen;

        Run(int owner) {
            this.owner = owner;
        }

        boolean has() {
            return f != null && f.caught();
        }

        int down() {
            return f.down();
        }

        int last() {
            return f == null ? GO + 40 : has() ? LEN : down() + STAND;
        }
    }

    private static final Map<Integer, Run> ALL = new HashMap<>();

    private GenosKickFx() {}

    static boolean busy(int id) {
        Run c = ALL.get(id);
        return c != null && !c.over;
    }

    /** The player here sees the film of a kick that hits them (0.245). */
    static boolean seen() {
        for (Run c : ALL.values()) if (c.seen) return true;
        return false;
    }

    // ================================================================== from the server (AkazaFx)
    static void start(ClientLevel level, int owner) {
        if (!(level.getEntity(owner) instanceof LivingEntity)) return;
        ALL.put(owner, new Run(owner));
        SrFilmSound.start(ModSounds.GENOS_KICK_OFF.get(), owner, -1);
    }

    static void go(ClientLevel level, int owner, int target, Frame f) {
        if (!(level.getEntity(owner) instanceof LivingEntity a)) return;
        Run c = ALL.computeIfAbsent(owner, Run::new);
        boolean flying = c.f != null && !c.has();
        if (flying && f.caught()) {
            c.from = a.position();
            AnimationSystem.playFrom(a, CombatAction.GENOS_U2, GO);
        }
        c.target = target;
        c.f = f;
        c.t = GO;
        if (c.has()) {
            SrFilmSound.with(owner, target);
            film(c, a);
        }
        if (flying) return; // (what threw him is far behind)
        SrFilmSound.mute = true;
        try {
            off(level, level.random, c, own(a));
        } finally {
            SrFilmSound.mute = false;
        }
    }

    static void end(ClientLevel level, int owner) {
        Run c = ALL.get(owner);
        if (c == null || c.over) return;
        c.over = true;
        unshare(c);
        if (c.f != null && c.t >= c.last() - 5) { // (the last of the sound is heard)
            SrFilmSound.leave(owner);
            return;
        }
        GenosFilm.stop(owner);
        c.film = false;
        SrFilmSound.end(owner);
        if (level.getEntity(owner) instanceof LivingEntity a && (AnimationSystem.current(a) == CombatAction.GENOS_U2 || AnimationSystem.current(a) == CombatAction.GENOS_U2_MISS || AnimationSystem.current(a) == CombatAction.GENOS_U2_DOWN)) AnimationSystem.stopAction(a);
    }

    static void unred(ClientLevel level) {
        for (Run c : ALL.values()) if (c.has() && c.t < SLAM + 6 && level.getEntity(c.target) instanceof LivingEntity v) v.hurtTime = 0;
    }

    /** How far the fire of his ultimate draws back from his arms: the kick has to be seen. */
    static float calm(LivingEntity e, float partial) {
        Run c = ALL.isEmpty() ? null : ALL.get(e.getId());
        return c == null || c.over || !c.has() ? 0 : curve(c.t + partial, HIT - 1, 0, HIT + 1, 0.8f, BLAST, 0.8f, BLAST + 3, 0.3f, SLAM, 0.3f, SLAM + 12, 0);
    }

    private static float soft(float u) {
        u = Mth.clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    private static float curve(float t, float... k) {
        if (t <= k[0]) return k[1];
        for (int i = 2; i < k.length; i += 2) if (t <= k[i]) return Mth.lerp((t - k[i - 2]) / (k[i] - k[i - 2]), k[i - 1], k[i + 1]);
        return k[k.length - 1];
    }

    private static float dice(int i, int n) {
        double x = Math.sin(i * 127.1 + n * 311.7) * 43758.5453;
        return (float) (x - Math.floor(x));
    }

    /** These are the eyes in the middle of it. */
    private static boolean own(LivingEntity a) {
        Minecraft mc = Minecraft.getInstance();
        return a == mc.player && mc.getCameraEntity() == a && mc.options.getCameraType().isFirstPerson();
    }

    // ================================================================== the film
    private static void film(Run c, LivingEntity a) {
        if (!GenosFilm.mine(a)) return;
        c.film = true;
        // (its face is seen from his left; from GRIP on the side with more room)
        boolean close = GenosFilm.room(near(c, SLOW), near(c, 28)) > 0.55;
        c.side = GenosFilm.room(low(c, -1, 39), low(c, -1, 48)) >= GenosFilm.room(low(c, 1, 39), low(c, 1, 48)) - 0.05 ? -1 : 1;
        // (its clock is a tick ahead of the two of them as they are drawn)
        GenosFilm.start(a, LEN - 14 - GO,
                new GenosFilm.Cut(0, 2.5f, t -> behind(c, t + GO - 1)),
                new GenosFilm.Cut(12.4f - GO, 0, t -> close ? near(c, t + GO - 1) : over(c, t + GO - 1)),
                new GenosFilm.Cut(QUICK + 1.6f - GO, 4.6f, t -> over(c, t + GO - 1)),
                new GenosFilm.Cut(38.3f - GO, 0, t -> low(c, c.side, t + GO - 1)));
    }

    /** 0.245 (the user: whoever is hit has to see it too): the kick in slow motion, from the black flash before it till time goes on; then his own eyes again, under the flashes. */
    private static void share(Run c, LivingEntity v, int t) {
        if (t == SEEN && GenosFilm.mine(v)) {
            c.seen = true;
            boolean close = GenosFilm.room(near(c, SLOW), near(c, 28)) > 0.55;
            // (the time of the move, not the film's own)
            GenosFilm.start(v, LEN, new GenosFilm.Cut(0, 0, s -> {
                float now = c.t - 1 + s - (float) Math.floor(s);
                return close ? near(c, now) : over(c, now);
            }));
        }
        if (c.seen && t == UNSEEN) unshare(c);
    }

    private static void unshare(Run c) {
        if (c.seen) GenosFilm.stop(c.target);
        c.seen = false;
    }

    /** Frames 0-16: from behind him, above. */
    private static Vec3[] behind(Run c, float t) {
        return new Vec3[]{c.f.at(-6.2, 3.9, 0.0), c.f.at(c.f.d() * 0.55, 0.9 + c.f.dy() * 0.6, 0)};
    }

    /** Frames 28-45: low before its face, his leg coming in from the right; it slides along and closes in. */
    private static Vec3[] near(Run c, float t) {
        Vec3 its = c.f.its(Math.max(t, HIT)), w = c.f.fwd(), r = new Vec3(-w.z, 0, w.x);
        float u = Mth.clamp((t - SLOW) / (QUICK - SLOW), 0, 1);
        double tall = 1.30 + c.f.tall() * 0.8;
        return new Vec3[]{its.add(w.scale(-1.15 + 0.45 * u)).add(r.scale(-(2.75 - 0.55 * u) - c.f.wide())).add(0, tall - 0.40 + 0.12 * u, 0), its.add(w.scale(-0.72 + 0.16 * u)).add(0, tall + 0.10, 0)};
    }

    /** Frames 48-55: over him, down on the two of them. */
    private static Vec3[] over(Run c, float t) {
        Vec3 his = c.f.his(t), its = c.f.its(t), w = c.f.fwd(), r = new Vec3(-w.z, 0, w.x);
        return new Vec3[]{his.add(w.scale(-2.5)).add(r.scale(-0.5)).add(0, 2.3, 0), its.add(0, 1.1, 0)};
    }

    /** Frames 56-83: close over the ground, beside them; nearer; they go up and it looks after them, then follows; from frame 84 it comes down with them and goes round behind the place where they come down, never letting them out of sight; there it stays. */
    private static Vec3[] low(Run c, int side, float t) {
        Vec3 w = c.f.fwd(), r = new Vec3(-w.z, 0, w.x), from = c.f.its(GRIP), at = c.f.its(SLAM), pair = c.f.its(t).add(0, 0.95, 0).add(w.scale(-0.35));
        float in = soft((t - 37) / 5), out = soft((t - BLAST) / 5), by = soft((t - 51) / 5), go = soft((t - DROP - 0.5f) / 7);
        double y = c.f.y() + c.f.dy() + 0.42, u = 1 - Math.exp(-0.16 * Math.max(0, t - SLAM));
        Vec3 cam = new Vec3(from.x, y, from.z).add(r.scale(side * (5.6 - 1.7 * in + 6.6 * out))).add(w.scale(0.3 - 5.0 * out)).add(0, 1.2 * out, 0);
        // (up to them, beside them: how he throws himself back with it has to be seen)
        cam = cam.lerp(c.f.its(t).add(r.scale(side * 6.2)).add(w.scale(0.4)).add(0, 0.2, 0), by);
        Vec3 end = at.add(w.scale(-7.4 - 1.6 * u)).add(r.scale(side * 3.6)).add(0, 5.0 + 0.9 * u, 0);
        Vec3 look = pair.add(w.scale(0.5 * (1 - out))).lerp(at.add(0, 0.8, 0), soft((t - SLAM + 1) / 4));
        return new Vec3[]{cam.lerp(end, go), look};
    }

    // ================================================================== tick
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused() || ALL.isEmpty()) return;
        if (mc.level == null) {
            ALL.clear();
            return;
        }
        for (Iterator<Run> it = ALL.values().iterator(); it.hasNext(); ) {
            Run c = it.next();
            int t = ++c.t;
            LivingEntity a = mc.level.getEntity(c.owner) instanceof LivingEntity l && l.isAlive() ? l : null;
            if (a == null && !c.over) {
                c.over = true;
                unshare(c);
                SrFilmSound.end(c.owner);
                GenosFilm.stop(c.owner);
            }
            if (t > c.last() + (c.has() ? STAYS : 6) || c.over && c.ground == null) {
                it.remove();
                continue;
            }
            LivingEntity v = c.has() && mc.level.getEntity(c.target) instanceof LivingEntity le ? le : null;
            if (!c.over && a != null) place(mc, c, a, v, t);
            if (!c.over && v != null && v == mc.player) share(c, v, t);
            if (!c.over && a != null && c.has() && t == STRUCK) SrFilmSound.swap(ModSounds.GENOS_KICK.get(), c.owner, c.target);
            SrFilmSound.mute = c.f == null || c.has() || c.down() > GO + FLIES - 3;
            try {
                if (!c.over && a != null) play(mc, mc.level, c, a, v, t);
                else if (c.ground != null) after(mc.level, mc.level.random, c, t);
            } finally {
                SrFilmSound.mute = false;
            }
            if (c.f != null && !c.has() && t == c.down() && !SrFilmSound.mute && c.down() <= GO + FLIES - 3) SrFilmSound.end(c.owner); // (something stopped him early)
        }
    }

    private static void place(Minecraft mc, Run c, LivingEntity a, LivingEntity v, int t) {
        if (c.f == null) {
            if (a == mc.player) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
            return;
        }
        int last = c.has() ? SLAM + 20 : c.down();
        if (t <= last) {
            Vec3 to = c.f.his(t);
            if (c.from != null && t < HIT) to = c.from.lerp(c.f.his(HIT), (t - GO) / (double) (HIT - GO));
            a.setPos(to.x, to.y, to.z);
            a.setDeltaMovement(Vec3.ZERO);
            a.fallDistance = 0;
            if (a == mc.player) a.setOnGround(t >= (c.has() ? SLAM : c.down()));
            else face(a, c.f.yaw());
        } else if (a == mc.player && t < c.last() - 4) a.setDeltaMovement(0, Math.min(0, a.getDeltaMovement().y), 0);
        if (a == mc.player) tell(mc);
        if (v == null || t < HIT || !v.isAlive() && t < SLAM) return;
        Vec3 to = c.f.its(t);
        if (v == mc.player) {
            if (t <= SLAM) {
                if (t == SLAM || mc.level.noCollision(v, v.getBoundingBox().move(to.subtract(v.position())).deflate(1e-3))) v.setPos(to.x, to.y, to.z);
                v.setDeltaMovement(Vec3.ZERO);
                v.setOnGround(t >= SLAM);
                v.fallDistance = 0;
                tell(mc);
            }
        } else if (t <= SLAM + 6) { // (a few ticks more: what the server last said of it is behind)
            v.hurtTime = 0;
            v.setPos(to.x, to.y, to.z);
            face(v, c.f.yaw() + 180);
        }
    }

    private static void face(LivingEntity e, float yaw) {
        yaw = Mth.wrapDegrees(yaw);
        e.setYRot(yaw);
        e.setYBodyRot(yaw);
        e.setYHeadRot(yaw);
        e.yRotO = e.yBodyRotO = e.yHeadRotO = yaw;
    }

    /** While the camera is not the player the game does not send where he is. */
    private static void tell(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (mc.getCameraEntity() != p) p.connection.send(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.PosRot(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot(), p.onGround()));
    }

    private static long lastFrame;

    /** He is turned the way it goes till he is on his feet again. */
    @SubscribeEvent
    public static void onRenderTick(TickEvent.RenderTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        long now = System.nanoTime();
        float dt = Mth.clamp((now - lastFrame) / 1e9f, 0f, 0.1f);
        lastFrame = now;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.isPaused() || ALL.isEmpty()) return;
        Run c = ALL.get(mc.player.getId());
        if (c == null || c.over || c.f == null || c.t > (c.has() ? SLAM + 20 : c.down())) return;
        float by = Mth.wrapDegrees(c.f.yaw() - mc.player.getYRot()) * (1f - (float) Math.exp(-22f * dt));
        mc.player.setYRot(mc.player.getYRot() + by);
        mc.player.yRotO += by;
    }

    // ================================================================== what is seen
    private static void play(Minecraft mc, ClientLevel level, Run c, LivingEntity a, LivingEntity v, int t) {
        RandomSource r = level.random;
        GenosFx.keep(a);
        boolean own = own(a) || c.f != null && in(c), me = a == mc.player;
        Vec3 o = a.position();
        if (c.f == null) {
            // coiled: it gathers under him
            Vec3 f = AkazaFx.fwd(a), p = o.add(0, 0.5, 0).subtract(f.scale(0.4));
            for (int i = 0; i < 3 && !own; i++) {
                Vec3 from = GojoFx.sph(r, 1).normalize().scale(1.0 + 0.7 * r.nextDouble());
                GenosFx.bit(GenosFire.SPARK, p.add(from.x, Math.abs(from.y) * 0.7, from.z), 0.20f, 0.08f, r.nextFloat(), 5, 1).wide(0.05f).vel(from.scale(-0.18), 0, 0);
            }
            if (!own) GenosFx.bit(GenosFire.GLOW, p, 0.8f + 0.25f * t, 0.6f, 0, 2.5f, 0.35f + 0.06f * t);
            if (t % 2 == 0) GenosFx.dust(level, r, o, f.scale(-1), 4);
            return;
        }
        Vec3 w = c.f.fwd(), rt = new Vec3(-w.z, 0, w.x);
        if (t > GO && t <= HIT && !own && c.from == null) wake(r, o.add(0, 0.7, 0), w, me && !c.has() ? 2 : 9);
        if (!c.has()) {
            if (t > GO && t < c.down()) flight(mc, level, r, c, w, rt, t, own, me);
            else if (t >= c.down() && t < c.down() + 9) down(level, r, c, o, w, own, t - c.down());
            return;
        }
        Vec3 its = c.f.its(t), pair = its.add(0, 1.0, 0).subtract(w.scale(0.3));
        if (t == HIT) hit(level, r, c, w, own);
        if (t > HIT && t < FAST && me) EffectsManager.rumble(t < 14 ? 0.5f : 0.10f);
        if (t == FAST) let(level, r, c, w, rt, own);
        if (t >= FAST && t < GRIP && me) EffectsManager.rumble(0.35f);
        if (t == GRIP) {
            // frames 56-62: a great thin ring standing beside them, what is left of the fire flying past
            Vec3 g = GenosBlazeFx.ground(level, its.add(0, 0.5, 0), its.y);
            GenosFx.bit(GenosFire.GUST, pair.add(w.scale(2.6)).add(0, 0.9, 0), 3.4f, 5.6f, 0, 11, 1).dir(w.add(0, 0.35, 0).add(rt.scale(0.35)));
            for (int i = 0; i < 26; i++) GenosFx.bit(GenosFire.SPARK, pair.add(GojoFx.sph(r, 1.6)), 0.42f, 0.16f, r.nextFloat(), 12 + r.nextInt(8), 1).wide(0.11f).vel(w.scale(0.18 + 0.25 * r.nextDouble()).add(GojoFx.sph(r, 0.16)).add(0, 0.12, 0), 0.05f, 0.006f);
            GenosFx.dust(level, r, g, w, 16);
        }
        if (t == BLAST) blast(level, r, c, w, own);
        if (t > BLAST && t < TOP) {
            // the air it leaves behind them; embers
            if (!own) GenosFx.bit(GenosFire.GUST, pair.add(0, -0.4, 0), 0.7f, 2.8f, 0, 9, 0.8f).dir(its.subtract(c.f.its(t - 1)));
            GenosFx.sparks(r, pair.add(0, -0.8, 0), UP.scale(-1), 5, 0.25, 0.8, 0.13f);
        }
        if (t >= TOP && t < DROP && t % 2 == 0) GenosFx.steam(r, pair.add(GojoFx.sph(r, 0.6)), GojoFx.sph(r, 0.03), 0.5f, 0, 14, 0.28f);
        if (t == DROP) {
            GenosFx.bit(GenosFire.GUST, pair, 1.0f, 5.2f, 0, 10, 1).dir(UP);
            if (!own) GenosFx.blast(r, pair, UP, 1.5f);
        }
        if (t > DROP && t < SLAM && !own) {
            GenosFx.bit(GenosFire.GUST, pair, 1.4f, 3.4f, 0, 8, 0.75f).dir(UP);
            for (int i = 0; i < 5; i++) GenosFx.bit(GenosFire.SPARK, pair.add(GojoFx.sph(r, 0.7)), 0.8f, 0.4f, r.nextFloat(), 6, 1).wide(0.09f).vel(UP.scale(0.45), 0.05f, 0);
        }
        if (t == SLAM - 1) {
            // frame 94: the ground is on fire before they are down
            c.ground = GenosBlazeFx.ground(level, c.f.its(SLAM).add(0, 0.6, 0), c.f.its(SLAM).y);
            c.block = AkazaFx.groundAt(level, c.ground);
            if (!own) GenosFx.bit(GenosFire.FLOOR, c.ground.add(0, 0.07, 0), 15f, 18f, 0, 62, 1).dir(UP);
        }
        if (t == SLAM) slam(level, r, c, w, rt, own || v == mc.player && mc.options.getCameraType().isFirstPerson());
        if (t > SLAM) after(level, r, c, t);
        if (t > SLAM && t < SLAM + 11) EffectsManager.rumble((me ? 0.55f : 0.35f * (float) Math.max(0, 1 - mc.gameRenderer.getMainCamera().getPosition().distanceTo(c.ground) / 40)) * (1 - (t - SLAM) / 11f));
    }

    /** The fire he flies out of. */
    private static void wake(RandomSource r, Vec3 p, Vec3 w, int n) {
        for (int i = 0; i < n; i++) GenosFx.bit(GenosFire.BLOOM, p.subtract(w.scale(0.5 + 2.6 * r.nextDouble())).add(GojoFx.sph(r, 0.5)), 0.7f, 1.7f + r.nextFloat(), r.nextFloat(), 9 + r.nextInt(6), 1).vel(w.scale(0.12), 0.1f, -0.002f);
        for (int i = 0; i < 6; i++) GenosFx.bit(GenosFire.SPARK, p.add(GojoFx.sph(r, 0.6)), 0.6f, 0.2f, r.nextFloat(), 9, 1).wide(0.08f).vel(w.scale(-0.2).add(GojoFx.sph(r, 0.15)), 0.05f, 0.01f);
        GenosFx.bit(GenosFire.GUST, p, 0.9f, 3.2f, 0, 8, 0.7f).dir(w);
    }

    /** Frames 11-14: a dome of fire where he stood, black smoke to both sides, two fans of light above it. */
    private static void off(ClientLevel level, RandomSource r, Run c, boolean own) {
        Vec3 w = c.f.fwd(), rt = new Vec3(-w.z, 0, w.x), o = c.f.at(own ? -1.5 : -0.2, 0, 0), p = o.add(0, 0.5, 0);
        // (nobody there: no film, the player's own camera is close behind)
        float k = own ? 0.5f : c.has() ? 1 : 0.6f;
        for (int i = 0; i < 46 * k; i++) {
            double g = r.nextDouble() * Math.PI * 2, q = 0.10 + 0.42 * r.nextDouble();
            GenosFx.bit(GenosFire.BLOOM, p, 2.6f * k, (3.0f + 2.4f * r.nextFloat()) * k, r.nextFloat() * 0.8f, 10 + r.nextInt(8), 1).vel(new Vec3(Math.cos(g) * q, 0.05 + 0.40 * r.nextDouble() * (1.05 - q), Math.sin(g) * q), 0.16f, -0.002f);
        }
        for (int s = -1; s < 2; s += 2) {
            for (int i = 0; i < 7; i++) GenosFx.bit(GenosFire.SOOT, o.add(rt.scale(s * (2.2 + 1.8 * r.nextDouble()))).add(0, 0.6 + 1.2 * r.nextDouble(), 0), 1.8f, 3.8f, r.nextFloat(), 20 + r.nextInt(8), 0.85f).vel(rt.scale(s * 0.13).add(0, 0.03, 0), 0.08f, 0);
            for (int i = 0; i < 4; i++) GenosFx.bit(GenosFire.SHAFT, o.add(rt.scale(s * 0.8)), 6f, 9f, 0.4f * i, 7, 0.75f).dir(UP.add(rt.scale(s * (0.45 + 0.14 * i))).add(w.scale(0.2))).wide(0.7f);
        }
        GenosFx.bit(GenosFire.GLOW, p, 13f * k, 8f * k, 0, 7, own ? 0.5f : 1);
        for (int i = 0; i < 3; i++) GenosFx.bit(GenosFire.DOME, p, 1.5f, 8.5f + 2.5f * i, 0.8f * i, 8, 0.8f);
        GenosFx.bit(GenosFire.ARC, o.add(0, 0.09, 0), 2f, 10f, 0, 14, 1).dir(UP);
        GenosFx.bit(GenosFire.ARC, o.add(0, 0.13, 0), 1f, 5.5f, 1, 16, 1).dir(UP);
        GenosFx.sparks(r, p, UP.scale(0.7).subtract(w.scale(0.3)), 50, 0.6, 0.9, 0.22f);
        Vec3 g = GenosBlazeFx.ground(level, c.f.at(0, 0.2, 0), c.f.y());
        GenosShotFx.scar(level, g, UP, 3.2, 2);
        GojoFx.stones(level, g, 50, 0.4);
        GenosFx.dust(level, r, g, w.scale(-1), 26);
        GenosFx.shimmer(p, 30);
        EffectsManager.groundFractureDark(level, g, 3.2, false);
        EffectsManager.shakeOnly(p, 1.5f, 10);
        Distortion.add(p, UP, 1f, 8f, GojoFx.real(), 11, 1f);
        if (!c.has()) {
            GojoFx.sound(level, o, SoundEvents.GENERIC_EXPLODE, 1.2f, 0.8f);
        }
    }

    /** Where the foot is on its head. */
    private static Vec3 head(Run c, float t) {
        return c.f.its(t).add(0, 1.42 + c.f.tall() * 0.8, 0).subtract(c.f.fwd().scale(0.22 + c.f.wide()));
    }

    /** Frames 15-16: a star of splinters of light, thin rings round it one in the other. */
    private static void hit(ClientLevel level, RandomSource r, Run c, Vec3 w, boolean own) {
        Vec3 p = head(c, HIT);
        float k = own ? 0.4f : 1;
        for (int i = 0; i < 34; i++) {
            Vec3 way = GojoFx.sph(r, 1).normalize();
            if (own && way.dot(w) < 0.1) continue;
            float len = (1.6f + 3.0f * r.nextFloat() * r.nextFloat()) * k;
            GenosFx.bit(GenosFire.TONGUE, p.add(way.scale(0.3)), len * 0.5f, len, 0.3f * r.nextFloat(), 6 + r.nextInt(3), 1).dir(way).wide(0.10f + 0.06f * r.nextFloat()).vel(way.scale(0.25), 0.15f, 0);
        }
        for (int i = 0; i < 4; i++) GenosFx.bit(GenosFire.HALO, p, 1.5f, (3.4f + 1.6f * i) * (own ? 0.7f : 1), 0.25f * i, 6.5f, 0.85f).dir(w);
        GenosFx.bit(GenosFire.GLOW, p, 7f * k, 4f * k, 0, 6, own ? 0.5f : 1);
        GenosFx.bit(GenosFire.STAR, p, 6f * k, 3f * k, 0, 6, 1);
        GenosFx.sparks(r, p, w, 46, 0.6, 1.0, 0.20f);
        Distortion.add(p, w, 0.5f, 7f, GojoFx.real(), 10, 1f);
        EffectsManager.shakeOnly(p, 1.8f, 10);
    }

    /** Frame 46: time goes on: everything that stood still flies. */
    private static void let(ClientLevel level, RandomSource r, Run c, Vec3 w, Vec3 rt, boolean own) {
        Vec3 p = head(c, FAST);
        GenosFx.bit(GenosFire.GUST, p, 0.8f, 6.0f, 0, 9, 1).dir(w);
        GenosFx.bit(GenosFire.GUST, p, 0.5f, 4.0f, 1.5f, 9, 0.8f).dir(w.add(0, 0.3, 0));
        for (int i = 0; i < (own ? 8 : 22); i++) GenosFx.bit(GenosFire.BLOOM, p.add(w.scale(0.9)).add(GojoFx.sph(r, 0.5)), 0.6f, 1.5f + r.nextFloat(), r.nextFloat(), 9 + r.nextInt(6), 1).vel(w.scale(0.25 + 0.4 * r.nextDouble()).add(GojoFx.sph(r, 0.22)), 0.08f, 0);
        GenosFx.sparks(r, p, w, 40, 0.7, 0.8, 0.20f);
        GenosFx.dust(level, r, GenosBlazeFx.ground(level, c.f.its(FAST), c.f.its(FAST).y), w, 18);
        EffectsManager.shakeOnly(p, 1.2f, 7);
        Distortion.add(p, w, 0.4f, 6f, GojoFx.real(), 9, 1f);
    }

    /** Frames 63-72: it goes off under them: the ground glows in its cracks, wind winds round the place. */
    private static void blast(ClientLevel level, RandomSource r, Run c, Vec3 w, boolean own) {
        Vec3 its = c.f.its(BLAST), g = GenosBlazeFx.ground(level, its.add(0, 0.5, 0), its.y), p = g.add(0, 0.4, 0);
        for (int i = 0; i < (own ? 10 : 24); i++) {
            double q = r.nextDouble() * Math.PI * 2, fast = 0.12 + 0.35 * r.nextDouble();
            GenosFx.bit(GenosFire.BLOOM, p, 0.7f, 1.4f + 1.3f * r.nextFloat(), r.nextFloat() * 0.6f, 7 + r.nextInt(6), 1).vel(new Vec3(Math.cos(q) * fast, 0.04 + 0.12 * r.nextDouble(), Math.sin(q) * fast), 0.16f, 0);
        }
        for (int i = 0; i < 4; i++) GenosFx.bit(GenosFire.SWIRL, g.add(0, 0.10 + 0.55 * i, 0), 3.0f - 0.3f * i, 7.5f - 1.4f * i, 0.8f * i, 26 - 3 * i, 1 - 0.12f * i).dir(UP);
        GenosFx.bit(GenosFire.GUST, g.add(0, 0.15, 0), 1.5f, 9.5f, 0, 14, 1).dir(UP);
        GenosFx.bit(GenosFire.GUST, p.add(w.scale(3.2)).add(0, 1.0, 0), 1.8f, 3.6f, 3, 13, 0.9f).dir(w.add(0, 0.25, 0));
        GenosFx.bit(GenosFire.GLOW, p, own ? 4f : 11f, own ? 3f : 6f, 0, 6, own ? 0.5f : 1);
        GenosFx.bit(GenosFire.SEAMS, g.add(0, 0.06, 0), 5.2f, 6.0f, 0, 78, 1).dir(UP);
        GenosFx.bit(GenosFire.GLOW, g.add(0, 0.09, 0), 6f, 5f, 0, 60, 0.6f).dir(UP);
        GenosFx.sparks(r, p, UP, 60, 0.5, 0.8, 0.18f);
        for (int i = 0; i < 34; i++) GenosFx.bit(GenosFire.SPARK, g.add((r.nextDouble() - 0.5) * 5, 0.2 + r.nextDouble(), (r.nextDouble() - 0.5) * 5), 0.16f, 0.07f, 3 + 6 * r.nextFloat(), 24 + r.nextInt(18), 1).wide(0.06f).vel(new Vec3((r.nextDouble() - 0.5) * 0.10, 0.10 + 0.16 * r.nextDouble(), (r.nextDouble() - 0.5) * 0.10), 0.02f, 0.001f);
        GenosShotFx.scar(level, g, UP, 2.6, 2);
        GojoFx.stones(level, g, 46, 0.42);
        GenosFx.dust(level, r, g, UP.scale(0.4), 24);
        EffectsManager.groundFractureDark(level, g, 1.8, false);
        EffectsManager.shakeOnly(p, 1.7f, 10);
        Distortion.add(p, UP, 0.8f, 8f, GojoFx.real(), 12, 1f);
    }

    /** Frames 94-105: the column, two rays aslant, the great arch, lines of light shot out, everything on fire. own = seen by eyes in the middle of it: ahead of them, or there is only white. */
    private static void slam(ClientLevel level, RandomSource r, Run c, Vec3 w, Vec3 rt, boolean own) {
        Vec3 g = c.ground, p = g.add(0, 0.5, 0);
        Vec3 far = own ? g.add(Minecraft.getInstance().player.getLookAngle().multiply(1, 0, 1).normalize().scale(6)) : g;
        float k = own ? 0.5f : 1;
        GenosFx.bit(GenosFire.SHAFT, far, 17f, 19f, 0, 12, 1).dir(UP).wide(own ? 1.6f : 3.6f);
        for (int s = -1; s < 2; s += 2) GenosFx.bit(GenosFire.SHAFT, far, 9f, 11f, 0, 8, 1).dir(UP.add(rt.scale(0.95 * s))).wide(1.5f * k);
        GenosFx.bit(GenosFire.GLOW, own ? far : p, 20f * k * k, 12f * k * k, 0, 8, own ? 0.6f : 1);
        GenosFx.bit(GenosFire.ARCH, g, 9f, 14.5f, 0, 11, 1).dir(own ? Minecraft.getInstance().player.getLookAngle().multiply(1, 0, 1) : w);
        GenosFx.bit(GenosFire.ARCH, g.add(0, 2.2, 0), 8f, 12.5f, 0.3f, 9, 0.55f).dir(UP.add(w.scale(-0.42)));
        GenosFx.bit(GenosFire.ARC, g.add(0, 0.10, 0), 2f, 15f, 0, 17, 0.95f).dir(UP);
        GenosFx.bit(GenosFire.ARC, g.add(0, 0.14, 0), 1f, 9f, 1.5f, 20, 0.95f).dir(UP);
        GenosFx.bit(GenosFire.GUST, g.add(0, 0.5, 0), 3f, 18f, 1, 16, 0.8f).dir(UP);
        GenosFx.bit(GenosFire.CRACK, g.add(0, 0.05, 0), 8f, 10f, 0, 150, 1).dir(UP);
        GenosFx.bit(GenosFire.GLOW, g.add(0, 0.12, 0), 12f, 10f, 0, 60, 0.8f).dir(UP);
        for (int i = 0; i < 66; i++) {
            if (own && i % 2 == 0) continue;
            double q = r.nextDouble() * Math.PI * 2, fast = 0.10 + 0.70 * Math.sqrt(r.nextDouble());
            Vec3 b = own ? p.add(Math.cos(q) * 2.6, -0.3, Math.sin(q) * 2.6) : p;
            GenosFx.bit(GenosFire.BLOOM, b, 0.8f, (1.6f + 2.0f * r.nextFloat()) * (own ? 0.6f : 1), r.nextFloat() * 2f, 13 + r.nextInt(13), 1).vel(new Vec3(Math.cos(q) * fast, 0.03 + 0.42 * r.nextDouble() * (1.1 - fast), Math.sin(q) * fast), 0.24f, -0.001f);
        }
        // thin lines, amber and blue, a long way out
        for (int i = 0; i < 18; i++) {
            double q = i * Math.PI / 9 + 0.3 * r.nextDouble();
            Vec3 out = new Vec3(Math.cos(q), 0.12 + 0.75 * r.nextDouble(), Math.sin(q));
            GenosFx.bit(i % 3 == 0 ? GenosFire.BOLT : GenosFire.AMBER, g.add(out.scale(1.2)).add(0, 0.2, 0), 5f, 8f + 5f * r.nextFloat(), 1.5f + 4 * r.nextFloat(), 6 + r.nextInt(5), 1).dir(out).wide(0.55f);
        }
        GenosFx.sparks(r, p, UP, 90, 0.8, 0.9, 0.24f);
        for (int i = 0; i < 18; i++) {
            double q = i * Math.PI / 9;
            Vec3 out = new Vec3(Math.cos(q), 0, Math.sin(q));
            GenosFx.smoke(r, g.add(out.scale(1.8)).add(0, 0.4, 0), out.scale(0.26).add(0, 0.05, 0), 1.8f, 5 + r.nextFloat() * 5, 38, 0.5f);
            if (i % 3 == 0) GojoFx.stones(level, GenosBlazeFx.ground(level, g.add(out.scale(2.2)).add(0, 1, 0), g.y), 24, 0.5);
        }
        GojoFx.stones(level, g, 80, 0.6);
        GenosShotFx.scar(level, g, UP, 5.0, 2);
        GenosFx.shimmer(p, 50);
        Distortion.add(p, UP, 1.0f, 13f, GojoFx.real(), 15, 1f);
        EffectsManager.groundFractureDark(level, g, 5, false);
        EffectsManager.shakeOnly(p, 2.4f, 18);
    }

    /** Frames 105-160: flames all round that go out one by one, dark red smoke, embers. */
    private static void after(ClientLevel level, RandomSource r, Run c, int t) {
        float many = curve(t, SLAM, 1, SLAM + 14, 1, LEN - 10, 0.35f, LEN + STAYS - 24, 0);
        if (c.ground == null || many <= 0) return;
        for (int i = 0; i < 5; i++) if (r.nextFloat() < many) {
            double q = r.nextDouble() * Math.PI * 2, d = 2.4 + 5.4 * Math.sqrt(r.nextDouble());
            Vec3 at = GenosBlazeFx.ground(level, c.ground.add(Math.cos(q) * d, 0.8, Math.sin(q) * d), -1e6);
            if (at.y < -1e5) continue;
            Vec3 out = new Vec3(Math.cos(q), 0, Math.sin(q));
            if (i < 3) GenosFx.bit(GenosFire.TONGUE, at, 0.7f, 1.3f + 1.5f * r.nextFloat() * many, 0, 10 + r.nextInt(8), 0.55f + 0.35f * many).dir(UP.add(out.scale(0.5 * r.nextDouble() - 0.1))).wide(0.36f);
            else GenosFx.bit(GenosFire.SPARK, at.add(0, 0.2, 0), 0.18f, 0.08f, r.nextFloat(), 18 + r.nextInt(14), 1).wide(0.06f).vel(new Vec3((r.nextDouble() - 0.5) * 0.06, 0.06 + 0.10 * r.nextDouble(), (r.nextDouble() - 0.5) * 0.06), 0, 0);
        }
        if (t % 4 == 0 && many > 0.2f) GenosFx.bit(GenosFire.SOOT, c.ground.add(GojoFx.sph(r, 3).multiply(1, 0, 1)).add(0, 0.8, 0), 1.4f, 3.4f, 0, 34, 0.35f * many).vel(UP.scale(0.05), 0, 0);
    }

    /** 0.244: frames 28-67 of the second video: the fire before him, bigger and bigger, its flames torn back along him; from TURN on a star of flames all round him that flies with him. */
    private static void flight(Minecraft mc, ClientLevel level, RandomSource r, Run c, Vec3 w, Vec3 rt, int t, boolean own, boolean me) {
        Vec3 now = c.f.his(t), go = now.subtract(c.f.his(t - 1)), p = now.add(0, 0.85, 0), g = GenosBlazeFx.ground(level, now.add(0, 0.4, 0), now.y - 1);
        boolean star = t >= TURN;
        float big = star ? 1 : Mth.clamp((t - GO) / 9f, 0.15f, 1), last = curve(t, c.down() - 6, 1, c.down(), 0.3f);
        if (me) EffectsManager.rumble(star ? 0.12f * last : 0.06f);
        if (t == TURN) {
            GenosFx.bit(GenosFire.GUST, p, 1.2f, own ? 5 : 7.5f, 0, 9, own ? 0.4f : 1).dir(w);
            GenosFx.bit(GenosFire.HALO, p, 1.5f, 6f, 0, 7, own ? 0.3f : 0.8f).dir(w);
            if (!own) GenosFx.bit(GenosFire.GLOW, p, 9f, 5f, 0, 6, 0.8f).vel(go.scale(0.8), 0, 0);
            GenosFx.sparks(r, p, w, own ? 14 : 50, 0.8, 0.9, 0.20f);
            EffectsManager.shakeOnly(p, 0.7f, 8);
            Distortion.add(p, w, 0.6f, 7f, GojoFx.real(), 10, 1f);
        }
        if (own) { // (his own eyes: it streams past them, never across them)
            for (int i = 0; i < (star ? 7 : 3); i++) {
                double q = r.nextDouble() * Math.PI * 2;
                Vec3 out = rt.scale(Math.cos(q)).add(0, Math.sin(q) * 0.8, 0);
                GenosFx.bit(GenosFire.TONGUE, now.add(0, 1.6, 0).add(w.scale(3.4 + 1.6 * r.nextDouble())).add(out.scale(2.0 + 0.8 * r.nextDouble())), 0.8f, (1.2f + 1.6f * r.nextFloat()) * big, 0, 5, 0.75f * last).dir(out.add(w.scale(-0.7))).wide(0.30f).vel(go.scale(0.75), 0, 0);
            }
        } else if (!star) {
            Vec3 at = p.add(w.scale(1.35));
            for (int i = 0; i < 3; i++) GenosFx.bit(GenosFire.BLOOM, at.add(w.scale(0.5 * r.nextDouble())).add(GojoFx.sph(r, 0.35)), 0.35f + 0.5f * big, 0.7f + 1.25f * big, 0, 5 + r.nextInt(3), 0.9f).vel(go.scale(0.82), 0, 0);
            for (int i = 0; i < 5; i++) {
                Vec3 out = GojoFx.sph(r, 1).normalize();
                GenosFx.bit(GenosFire.TONGUE, at.add(out.scale(0.35)), 0.5f + 0.6f * big, (0.9f + 1.7f * r.nextFloat()) * (0.5f + 0.7f * big), 0, 5 + r.nextInt(2), 0.9f).dir(out.add(w.scale(-0.55)).add(0, 0.25, 0)).wide(0.30f).vel(go.scale(0.70), 0, 0);
            }
            // (orange streaks past him, back)
            for (int i = 0; i < 2; i++) GenosFx.bit(GenosFire.TONGUE, p.add(rt.scale((r.nextDouble() - 0.5) * 2.4)).add(0, 0.9 * r.nextDouble() - 0.5, 0), 1.0f, 2.4f + 1.8f * r.nextFloat(), 0.5f, 7, 0.45f * big).dir(w.scale(-1).add(GojoFx.sph(r, 0.35))).wide(0.20f).vel(go.scale(0.45), 0, 0);
        } else {
            for (int i = 0; i < 11; i++) {
                Vec3 out = GojoFx.sph(r, 1).normalize();
                float len = (1.7f + 2.6f * r.nextFloat() * r.nextFloat()) * last;
                GenosFx.bit(GenosFire.TONGUE, p.add(w.scale(0.55)).add(out.scale(0.5)), len * 0.6f, len, 0.8f * r.nextFloat(), 4 + r.nextInt(3), 1).dir(out.add(w.scale(-0.25))).wide(0.22f + 0.14f * r.nextFloat()).vel(go.scale(0.86), 0, 0);
            }
            // great torn ones, back along the ground and up behind him
            for (int i = 0; i < 3; i++) {
                double s = (r.nextBoolean() ? 1 : -1) * (0.35 + 0.8 * r.nextDouble()), h = i == 0 ? 0.55 + 0.5 * r.nextDouble() : -0.08 + 0.16 * r.nextDouble();
                GenosFx.bit(GenosFire.TONGUE, p.add(0, i == 0 ? 0.3 : -0.35, 0), 2.6f, (me ? 2.4f + 1.2f * r.nextFloat() : 3.8f + 2.8f * r.nextFloat()) * last, r.nextFloat(), 8 + r.nextInt(3), 0.85f).dir(w.scale(-1).add(rt.scale(s)).add(0, h, 0)).wide(0.18f).vel(go.scale(me ? 0.88 : 0.72), 0, 0);
            }
        }
        // thin upright lines of light he leaves behind; sparks
        if (star && t % 2 == 0) GenosFx.bit(GenosFire.SHAFT, g.add(rt.scale((r.nextBoolean() ? 1 : -1) * (1.6 + 2.2 * r.nextDouble()))).add(w.scale(own ? 6 : 1)), 4.5f, 6.5f, 0, 9, 0.45f).dir(UP.add(GojoFx.sph(r, 0.16))).wide(0.16f);
        GenosFx.sparks(r, p.add(w.scale(own ? 3 : 0.8)), w.scale(-1), star ? 6 : 2, 0.35, 0.9, 0.15f);
        if (star && t % 2 == 1) GenosFx.steam(r, g.add(0, 0.5, 0), GojoFx.sph(r, 0.03), 0.9f, 4, 26, 0.32f);
        if (t % 3 == 0) GenosFx.dust(level, r, g, w.scale(-1), 5);
    }

    /** ... and frames 68-80: the last of the fire goes on without him, thin smoke; he stands. */
    private static void down(ClientLevel level, RandomSource r, Run c, Vec3 o, Vec3 w, boolean own, int n) {
        Vec3 p = o.add(0, 0.9, 0);
        if (n < 6 && !own) for (int i = 0; i < 4 - n / 2; i++) GenosFx.bit(GenosFire.TONGUE, p.add(w.scale(0.9)).add(GojoFx.sph(r, 0.5)), 0.6f, 1.6f - 0.18f * n, 0, 7, 0.7f - 0.09f * n).dir(UP.add(w.scale(0.7 * r.nextDouble())).add(GojoFx.sph(r, 0.5))).wide(0.34f).vel(w.scale(0.14), 0.1f, 0);
        if (n % 2 == 0) GenosFx.steam(r, p.add(GojoFx.sph(r, 0.6)), UP.scale(0.04), 0.7f, 0, 22, 0.35f);
        if (n > 0) return;
        Vec3 g = GenosBlazeFx.ground(level, o.add(0, 0.3, 0), o.y);
        GenosFx.bit(GenosFire.ARC, g.add(0, 0.09, 0), 1f, 5f, 0, 12, 0.7f).dir(UP);
        GenosFx.dust(level, r, g, w, 20);
        GojoFx.stones(level, g, 24, 0.3);
        EffectsManager.shakeOnly(g, 0.4f, 7);
        if (c.down() <= GO + FLIES - 3) GojoFx.sound(level, g, SoundEvents.GENERIC_EXPLODE, 0.7f, 1.1f);
    }

    /** What burns round him while he flies: behind him for whoever looks, so that he is seen in it. */
    private static void burning(Run c, float t, Vec3 cam) {
        float on = curve(t, GO + 0.8f, 0, GO + 2.5f, 1, c.down() - 6, 1, c.down() + 1, 0);
        if (on <= 0.01f || in(c)) return;
        Vec3 w = c.f.fwd(), p = c.f.his(t).add(0, 0.9, 0), away = p.subtract(cam).normalize();
        float star = soft((t - TURN + 0.6f) / 1.8f), big = Mth.clamp((t - GO) / 10, 0.2f, 1);
        Vec3 heart = p.add(w.scale(Mth.lerp(star, 1.4f, 0.4f))).add(away.scale(Mth.lerp(star, 0.2f, 0.9f)));
        GenosFire.facing(GenosFire.GLOW, heart, Mth.lerp(star, 2.4f * big, 5.4f), 0, 0.3f, 0, 0.75f * on);
        GenosFire.facing(GenosFire.GLOW, heart, Mth.lerp(star, 1.2f * big, 2.8f), 0, 0.3f, 0, 0.85f * on);
        GenosFire.facing(GenosFire.STAR, heart, Mth.lerp(star, 0.01f, 4.6f), 0.4f, 0.6f, 0.2f, 0.55f * star * on);
        // (each of them is born, grows and goes out in its own time: the fire never changes all at once)
        for (int i = 0; i < 6; i++) {
            float u = t / 6 + i / 6f;
            int n = (int) u;
            u -= n;
            float live = soft(u / 0.25f) * soft((1 - u) / 0.35f) * on;
            Vec3 at = heart.add((dice(i, n) - 0.5) * 0.9, (dice(i, n + 9) - 0.5) * 0.8, (dice(i, n + 5) - 0.5) * 0.9).subtract(w.scale(0.5 * u));
            GenosFire.facing(GenosFire.BLOOM, at, Mth.lerp(star, 1.0f + 1.2f * big, 2.6f) * (0.65f + 0.45f * u), dice(i, n + 3) * 6.28f, dice(i, n + 7), 0.26f * u, 0.95f * live);
        }
        if (star <= 0.05f) return;
        Vec3 across = new Vec3(-away.z, 0, away.x).normalize(), up = across.cross(away).normalize();
        for (int i = 0; i < 26; i++) {
            float u = t / 5.5f + i * 0.618f;
            int n = (int) u;
            u -= n;
            double q = (i + 0.8 * dice(i, n + 21)) / 26 * Math.PI * 2;
            Vec3 out = across.scale(Math.cos(q)).add(up.scale(Math.sin(q)));
            float far = dice(i, n + 33), len = (1.8f + 1.2f * far + 3.4f * far * far * far) * star * (0.35f + 0.65f * (1 - (1 - u) * (1 - u))) * (0.4f + 0.6f * on);
            GenosFire.along(GenosFire.TONGUE, heart.add(out.scale(0.25 + 0.5 * u)), out.scale(len).subtract(w.scale(0.8 * u)), Math.min(0.62f, len * 0.19f), dice(i, n + 41), 0.24f * u, 0.95f * on * soft(u / 0.18f) * soft((1 - u) / 0.4f), false);
        }
    }

    // ================================================================== drawing: light (inside GenosFire's batch)
    /** What stands still, or almost: drawn again for the instant of each frame. */
    /** For the test run (BGCOMBAT_AUTOTEST_TRACE=true): every frame of it in numbers: how evenly he moves. */
    private static final boolean MEASURED = "true".equals(System.getenv("BGCOMBAT_AUTOTEST_TRACE"));

    private static void trace(Run c, float t, float partial, Vec3 cam) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || c.owner != mc.player.getId() || c.f == null || c.has()) return;
        Vec3 base = mc.player.getPosition(partial), o = c.f.at(0, 0, 0), q = base.subtract(o), e = cam.subtract(base);
        StringBuilder all = new StringBuilder();
        for (int limb : new int[]{0, 1, 2, 5, 7}) {
            Vec3 h = AkazaFx.limb(mc.player, limb, partial);
            h = h == null ? Vec3.ZERO : h.subtract(base);
            all.append(String.format(java.util.Locale.ROOT, " %.4f %.4f %.4f", h.x, h.y, h.z));
        }
        dev.bgblades.BGBlades.LOGGER.info(String.format(java.util.Locale.ROOT, "TRACE %.3f %d %.4f %.4f %.4f %.4f %.4f %.4f %.3f%s", t, System.nanoTime() / 1000, q.x, q.y, q.z, e.x, e.y, e.z, EffectsManager.rumbling(), all));
    }

    static void draw(float time, float partial, Vec3 cam) {
        for (Run c : ALL.values()) {
            float t = c.t - 1 + partial;
            if (MEASURED) trace(c, t, partial, cam);
            if (!c.over && c.f != null && !c.has()) burning(c, t, cam);
            if (c.over || !c.has()) continue;
            if (t > SLOW - 5 && t < FAST + 2) still(c, t, cam);
            if (t > BLAST + 0.4f && t < TOP + 5 && !in(c)) {
                // frames 64-75: a streak of fire from the ground along the arc behind them, thinner and thinner
                float thin = curve(t, BLAST + 0.4f, 1, BLAST + 2, 0.8f, TOP, 0.35f, TOP + 5, 0);
                int n = 14;
                Vec3 from = c.f.its(BLAST);
                for (int i = 1; i <= n; i++) {
                    float at = Mth.lerp(i / (float) n, BLAST, t);
                    Vec3 to = c.f.its(at).add(0, 0.9 * i / n, 0), way = to.subtract(from);
                    if (way.lengthSqr() > 1e-4) GenosFire.along(GenosFire.BAND, from.subtract(way.scale(0.06)), way.scale(1.12), 1.1f * thin * (1.15f - 0.45f * i / n), 0.3f, 1, 1, false);
                    from = to;
                }
            }
        }
    }

    /** Seen by the very eyes of one of the two. */
    private static boolean in(Run c) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && !c.film && (mc.player.getId() == c.owner || mc.player.getId() == c.target) && mc.getCameraEntity() == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    private static void still(Run c, float t, Vec3 cam) {
        Vec3 w = c.f.fwd(), p = head(c, t), away = p.subtract(cam).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) return;
        away = away.normalize();
        Vec3 across = new Vec3(-away.z, 0, away.x);
        // (whichever way they are looked at: to the right = towards him)
        double him = Math.signum(across.dot(w)) * -1;
        if (him == 0) him = 1;
        boolean first = in(c);
        float on = curve(t, SLOW - 5, 0, SLOW - 4, 1, FAST, 1, FAST + 2, 0), u = Mth.clamp((t - SLOW) / (QUICK - SLOW), 0, 1), quick = Math.max(0, t - QUICK);
        if (!first) {
            // the fire behind the two of them, hardly moving
            Vec3 q = p.add(away.scale(3.0));
            GenosFire.facing(GenosFire.GLOW, q.add(across.scale(him * 0.4)), 9.5f, 0, 0.2f, 0, 0.75f * on);
            for (int i = 0; i < 13; i++) {
                double x = him * (-1.7 + 0.42 * i + 0.4 * dice(i, 1)), y = -0.9 + 2.5 * dice(i, 2) + 0.35 * u * dice(i, 3);
                GenosFire.facing(GenosFire.BLOOM, q.add(across.scale(x * (1 + 0.08 * u + 0.3 * quick))).add(away.scale(1.2 * dice(i, 4))).add(0, y, 0), (1.9f + 1.5f * dice(i, 5)) * (1 + 0.14f * u + 0.3f * quick), dice(i, 6) * 6.28f + 0.05f * u, dice(i, 7), 0.10f + 0.20f * dice(i, 8) + 0.16f * u + 0.10f * quick, on);
            }
            // rays out of it past the one that is hit
            Vec3 from = p.add(away.scale(1.6)).add(across.scale(him * 0.5));
            for (int i = 0; i < 15; i++) {
                double g = -0.75 + 1.75 * (i + dice(i, 11)) / 15;
                Vec3 way = across.scale(-him * Math.cos(g)).add(0, Math.sin(g), 0).add(away.scale(0.25 * dice(i, 12)));
                float len = (2.4f + 3.6f * dice(i, 13)) * (1 + 0.10f * u);
                GenosFire.along(GenosFire.BAND, from.add(way.scale(0.7 + 0.5 * dice(i, 14))), way.scale(len), 0.05f + 0.13f * dice(i, 15), dice(i, 16), 1, on * (0.35f + 0.45f * dice(i, 17)), false);
            }
        }
        // the light of the blow on them
        Vec3 before = p.subtract(away.scale(0.34));
        GenosFire.facing(GenosFire.GLOW, before, first ? 1.2f : 1.5f, 0, 0.4f, 0, 0.38f * on);
        // lightning: thick at first, at the end a hair; it jumps now and then, as slow as all the rest
        float thick = curve(t, SLOW - 5, 0.10f, SLOW + 1.5f, 0.060f, SLOW + 5, 0.030f, QUICK - 2, 0.010f, QUICK, 0.004f);
        int beat = (int) (t / 2.6f);
        for (int i = 0; i < 7; i++) {
            if (i > 6 - 3 * u) continue;
            int seed = i * 17 + beat * 5 + i % 2;
            Vec3 at = before.add(across.scale(him * (-0.55 + 0.38 * i * dice(seed, 21) + 0.25 * i / 6.0))).add(0, 0.55 - 1.0 * dice(seed, 22), 0).subtract(away.scale(0.12 * dice(seed, 23)));
            float k = i % 2, side = dice(seed, 24) > 0.5f ? 1 : -1;
            for (int j = 0; j < 4; j++) {
                double g = side * (j % 2 == 0 ? 1.0 : -1.05) + 0.5 * dice(seed + j, 25) - 0.2;
                Vec3 way = across.scale(him * Math.cos(g)).add(0, Math.sin(g), 0).scale(0.22 + 0.42 * dice(seed + j, 26));
                Vec3 lap = way.normalize().scale(thick * 0.35);
                GenosFire.along(GenosFire.BAND, at.subtract(lap), way.add(lap.scale(2)), thick * 2.0f * (1 - 0.15f * j), 0.5f, k, on, false);
                at = at.add(way);
            }
        }
        // frames 34-42: a glint at its neck
        float glint = curve(t, 21.5f, 0, 23, 1, 25, 0.8f, 29, 0);
        if (glint > 0.01f && !first) GenosFire.facing(GenosFire.GLINT, p.add(0, -0.30, 0).subtract(away.scale(0.55)), 0.95f * (0.7f + 0.3f * glint), 0, 0.1f, 0, glint);
    }

    // ================================================================== drawing: what is solid
    /** The splinters that hang there in slow motion; the slabs and blocks of the ground. */
    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ALL.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        PoseStack ps = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        for (Run c : ALL.values()) {
            float t = c.t - 1 + event.getPartialTick();
            if (!c.has()) continue;
            if (!c.over && t > HIT && t < FAST + 7) {
                BlockState b = AkazaFx.groundAt(mc.level, new Vec3(c.f.x(), c.f.y(), c.f.z()));
                Vec3 p = head(c, HIT + 4);
                float age = 1.6f * (1 - (float) Math.exp(-(t - HIT) * 0.9)) + 0.035f * (t - HIT) + 0.9f * Math.max(0, t - QUICK);
                if (b != null && !b.isAir()) for (int i = 0; i < BITS; i++) {
                    double g = dice(i, 41) * Math.PI * 2, y = 1.5 * dice(i, 42) - 0.75;
                    Vec3 at = p.add(Math.cos(g) * (0.35 + 0.55 * age * (0.4 + dice(i, 43))), y * (0.4 + 0.6 * age), Math.sin(g) * (0.35 + 0.55 * age * (0.4 + dice(i, 44))));
                    if (at.distanceToSqr(cam) < 0.5) continue;
                    float size = 0.045f + 0.075f * dice(i, 45);
                    GenosFurnaceFx.block(mc, ps, buffers, b, at, cam, i + age * 0.5, i * 37 + age * 40 * (dice(i, 46) - 0.5f), i * 61, size, size * 0.8f, size * 1.3f, LevelRenderer.getLightColor(mc.level, BlockPos.containing(at)));
                }
            }
            if (c.ground == null || c.block == null || c.block.isAir() || GojoVoidFx.onWater(c.ground)) continue;
            float gone = soft((t - LEN - STAYS + 16) / 13);
            for (int i = 0; i < SLABS; i++) {
                boolean outer = i >= 7;
                float up = curve(t, SLAM - 0.2f, 0, SLAM + 1.6f, 1.25f, SLAM + 4, 1) * (1 - gone);
                if (up <= 0) continue;
                double g = (outer ? (i - 7) / 10.0 : i / 7.0) * Math.PI * 2 + 0.35 * dice(i, 2), d = outer ? 6.0 + 1.9 * dice(i, 3) : 3.1 + 0.9 * dice(i, 3);
                float size = outer ? 1 : 0.72f;
                Vec3 p = c.ground.add(Math.cos(g) * d, 0, Math.sin(g) * d), on = GenosBlazeFx.ground(mc.level, p.add(0, 1, 0), -1e6);
                if (on.y < c.ground.y - 2.5 || p.distanceToSqr(cam) < 9) continue;
                float wide = (1.5f + 0.8f * dice(i, 4)) * size, tilt = (9 + 17 * dice(i, 5)) * up;
                p = new Vec3(p.x, on.y - 0.40 + 0.40 * up + 0.24 * wide * Math.sin(Math.toRadians(tilt)), p.z);
                GenosFurnaceFx.block(mc, ps, buffers, c.block, p, cam, -g, tilt, 24 * dice(i, 6) - 12, wide, 0.34f, wide * (1.25f + 0.4f * dice(i, 7)), LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.x, on.y + 0.7, p.z)));
            }
            for (int i = 0; i < BLOCKS; i++) {
                float age = t - SLAM - 1.5f * dice(i, 11);
                if (age <= 0 || gone >= 1) continue;
                double g = dice(i, 12) * Math.PI * 2, fast = 0.14 + 0.26 * dice(i, 13), rise = 0.30 + 0.42 * dice(i, 14), land = 2 * rise / 0.075;
                float size = (0.16f + 0.42f * dice(i, 15) * dice(i, 16)) * (1 - gone), flew = Math.min(age, (float) land);
                double d = 1.2 + fast * flew;
                Vec3 p = c.ground.add(Math.cos(g) * d, 0, Math.sin(g) * d);
                double floor = age >= land * 0.6 ? GenosBlazeFx.ground(mc.level, p.add(0, 1, 0), c.ground.y).y : c.ground.y;
                p = new Vec3(p.x, Math.max(floor + size * 0.4, c.ground.y + size * 0.4 + rise * flew - 0.0375 * flew * flew), p.z);
                if (p.distanceToSqr(cam) < 4) continue;
                GenosFurnaceFx.block(mc, ps, buffers, c.block, p, cam, i, i * 31 + flew * 22 * (dice(i, 17) - 0.5f), i * 57 + flew * 9, size, size, size, t < SLAM + 8 ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(mc.level, BlockPos.containing(p.add(0, 0.3, 0))));
            }
        }
        buffers.endBatch();
        RenderSystem.setShaderColor(1, 1, 1, 1);
    }

    // ================================================================== the picture itself (only in the film)
    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        Run c = mc.player == null || ALL.isEmpty() ? null : ALL.get(mc.player.getId());
        if (c == null && mc.player != null) for (Run k : ALL.values()) if (k.seen && k.target == mc.player.getId()) c = k; // (0.245)
        if (c == null || !c.film && !c.seen || c.over || !GenosFilm.active()) return;
        float t = c.t - 1 + event.getPartialTick();
        GuiGraphics g = event.getGuiGraphics();
        if (t < 11.4f) fill(g, 0xFF8A1A, 0.42f * curve(t, GO, 0, GO + 0.8f, 1, 9.4f, 0.75f, 10.2f, 0));
        else if (t < 12.7f) fill(g, 0x000000, 1);
        else if (t < 14) fill(g, 0xFFFFFF, 1);
        else if (t < 16) {
            // frames 21-23: so close that there is only lightning over red
            fill(g, 0xA82A06, 0.86f);
            int n = (int) ((t - 14) / 0.667f);
            for (int i = 0; i < 6; i++) zig(g, n * 11 + i * 3, i % 3 == 1, 0.020f + 0.040f * dice(n * 11 + i, 31));
        } else if (t < 16.7f) fill(g, 0x000000, 1);
        else if (t < 18) fill(g, 0x520B03, 1);
        else if (t < SLOW) fill(g, 0x8A8480, 1);
        else if (t < QUICK) {
            fill(g, 0xFFFFFF, 0.55f * (1 - soft((t - SLOW) / 1.4f)));
            fill(g, 0x8A62C8, 0.09f);
        } else if (t < 37.3f) {
            // frames 46-55: everything rushes past: white, red; then orange and black
            int n = (int) (t / 0.667f);
            float last = soft((t - 35.4f) / 0.8f), k = curve(t, QUICK, 0, 32, 1, 37.3f, 1);
            fill(g, 0x3A0A02, 0.38f * last);
            rays(g, n * 7, 12, 0.36f, 0xFFFFFF, 0.30f * k * (1 - last));
            rays(g, n * 7 + 3, 9, 0.40f, 0xD8261A, 0.26f * k);
            rays(g, n * 7 + 5, 16, 0.42f, 0xFF7A10, curve(t, 34, 0, 35.5f, 0.75f, 37, 0.95f));
            rays(g, n * 7 + 6, 13, 0.46f, 0x0A0302, 0.85f * last);
        } else if (t < 40) rays(g, 5, 11, 0.40f, 0xC02014, 0.42f * (1 - (t - 37.3f) / 2.7f));
        else if (t > BLAST - 0.3f && t < BLAST + 2.2f) fill(g, 0xFFF36A, curve(t, BLAST - 0.3f, 0, BLAST, 0.72f, BLAST + 0.7f, 0.62f, BLAST + 2.2f, 0));
        else if (t > SLAM - 0.2f && t < SLAM + 4) fill(g, 0xFFF2CC, curve(t, SLAM - 0.2f, 0, SLAM + 0.3f, 0.55f, SLAM + 1.2f, 0.30f, SLAM + 4, 0));
    }

    private static void fill(GuiGraphics g, int rgb, float a) {
        int al = (int) (255 * Mth.clamp(a, 0, 1));
        if (al > 3) g.fill(0, 0, g.guiWidth(), g.guiHeight(), al << 24 | rgb);
    }

    private static BufferBuilder begin() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        return b;
    }

    private static void done(BufferBuilder b) {
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
    }

    private static void point(BufferBuilder b, Matrix4f m, double x, double y, int rgb, float a) {
        b.vertex(m, (float) x, (float) y, 0).color((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, Mth.clamp(a, 0, 1)).endVertex();
    }

    /** Wedges from the edge of the picture inwards, their points 'free' (of its height) from the middle. */
    private static void rays(GuiGraphics g, int seed, int n, float free, int rgb, float a) {
        if (a <= 0.01f) return;
        g.flush();
        int w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = begin();
        for (int i = 0; i < n; i++) {
            double q = (i + 0.9 * dice(seed + i, 51)) / n * Math.PI * 2, wide = 0.03 + 0.10 * dice(seed + i, 52), in = h * (free + 0.35 * dice(seed + i, 53)), out = w;
            point(b, m, w / 2.0 + Math.cos(q) * in, h / 2.0 + Math.sin(q) * in, rgb, a * 0.6f);
            point(b, m, w / 2.0 + Math.cos(q - wide) * out, h / 2.0 + Math.sin(q - wide) * out, rgb, a);
            point(b, m, w / 2.0 + Math.cos(q + wide) * out, h / 2.0 + Math.sin(q + wide) * out, rgb, a);
        }
        done(b);
    }

    /** One flash across the picture, straight pieces with sharp corners: yellow or white. */
    private static void zig(GuiGraphics g, int seed, boolean white, float wide) {
        g.flush();
        int w = g.guiWidth(), h = g.guiHeight();
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = begin();
        double[] x = new double[6], y = new double[6];
        for (int i = 0; i < 6; i++) {
            x[i] = w * (-0.15 + 0.26 * i + 0.12 * (dice(seed + i, 61) - 0.5));
            y[i] = h * (dice(seed, 62) + (i % 2 == 0 ? -0.34 : 0.34) * (0.3 + dice(seed + i, 63)));
        }
        for (int pass = 0; pass < 2; pass++) {
            double half = h * wide * (pass == 0 ? 1.9 : 1) / 2;
            int rgb = pass == 0 ? white ? 0x9FD8FF : 0xFF8A00 : white ? 0xFFFFFF : 0xFFE92E;
            for (int i = 0; i < 5; i++) {
                double dx = x[i + 1] - x[i], dy = y[i + 1] - y[i], l = Math.hypot(dx, dy), nx = -dy / l * half, ny = dx / l * half, ex = dx / l * half * 0.6, ey = dy / l * half * 0.6;
                double[][] q = {{x[i] - ex + nx, y[i] - ey + ny}, {x[i] - ex - nx, y[i] - ey - ny}, {x[i + 1] + ex - nx, y[i + 1] + ey - ny}, {x[i + 1] + ex + nx, y[i + 1] + ey + ny}};
                for (int j : new int[]{0, 1, 2, 0, 2, 3}) point(b, m, q[j][0], q[j][1], rgb, pass == 0 ? 0.45f : 1);
            }
        }
        done(b);
    }

    /** For the test run's log. */
    public static String debug(LivingEntity e) {
        Run c = ALL.get(e.getId());
        return c == null ? "none" : String.format(java.util.Locale.ROOT, "t=%d over=%b has=%b film=%b side=%d%s fire=%d%s", c.t, c.over, c.has(), c.film, c.side,
                c.f == null ? "" : String.format(java.util.Locale.ROOT, " d=%.1f push=%.1f rise=%.1f on=%.1f floor=%.2f own=%.2f", c.f.d(), c.f.push(), c.f.rise(), c.f.on(), c.f.floor(), c.f.own()), GenosFire.count(), GenosFilm.debug());
    }
}
