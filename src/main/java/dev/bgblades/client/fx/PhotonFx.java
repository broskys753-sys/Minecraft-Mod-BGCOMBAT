package dev.bgblades.client.fx;

import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.fx.FXEffect;
import com.lowdragmc.photon.client.gameobject.emitter.data.EmissionSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.RendererSetting;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.TextureMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction3;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.RandomConstant;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Gradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.Curve;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.ECBCurves;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Circle;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Cone;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Dot;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Sphere;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import com.mojang.blaze3d.platform.GlStateManager;
import dev.bgblades.BGBlades;
import dev.bgblades.config.CombatConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.function.Supplier;

/**
 * The mod's effects made with Photon, in code (no .fx files): glowing flashes and sparks with Photon's bloom,
 * shockwave rings, impact bursts (embers, smoke, a ring), blood that falls and splashes on the ground. The shared
 * effect calls ({@link BladeFx}, {@link EffectsManager}) go through here, so every move gets them.
 * <p>
 * Each effect is an FX template built once (a few particle emitters with their curves and gradients) and played at a
 * point, turned and scaled; a failure never stops the game (the old particles are still there).
 */
public final class PhotonFx {
    private static final ResourceLocation GLOW = tex("glow"), SPARK = tex("spark"), RING = tex("ring"), SMOKE = tex("smoke"),
            SHARD = tex("shard"), DROP = tex("drop"),
            INK_BLOT = tex("ink_blot"), INK_SWIRL = tex("ink_swirl"), INK_STROKE = tex("ink_stroke"), INK_SMOKE = tex("ink_smoke"), INK_RING = tex("ink_ring");
    private static boolean broken;

    private PhotonFx() {}

    private static ResourceLocation tex(String name) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/fx/" + name + ".png");
    }

    public static boolean on() {
        return !broken && CombatConfig.get().photonFx;
    }

    // ================================================================== building blocks
    /** A colour gradient over the life of a particle, evenly spaced, ARGB. */
    /** Seiran's colours, their blue a little lighter (0.122, see SeiranFx.v). */
    private static int[] cold(int... argb) {
        int[] out = new int[argb.length];
        for (int i = 0; i < out.length; i++) {
            int c = argb[i], r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255, d = Math.max(b - Math.max(r, g), 0);
            out[i] = c & 0xFF000000 | Math.min(255, Math.round(r + SeiranFx.LIGHTER_R * d)) << 16
                    | Math.min(255, Math.round(g + SeiranFx.LIGHTER_G * d)) << 8 | Math.min(255, Math.round(b + SeiranFx.LIGHTER_B * d));
        }
        return out;
    }

    private static Gradient gradient(int... argb) {
        Gradient g = new Gradient();
        var gc = g.getGradientColor();
        List<Vec2> a = gc.getAP(), r = gc.getRP(), gr = gc.getGP(), b = gc.getBP();
        a.clear();
        r.clear();
        gr.clear();
        b.clear();
        for (int i = 0; i < argb.length; i++) {
            float t = argb.length == 1 ? 0.5f : i / (argb.length - 1f);
            int c = argb[i];
            a.add(new Vec2(t, (c >>> 24 & 255) / 255f));
            r.add(new Vec2(t, (c >> 16 & 255) / 255f));
            gr.add(new Vec2(t, (c >> 8 & 255) / 255f));
            b.add(new Vec2(t, (c & 255) / 255f));
        }
        return g;
    }

    /** A curve over the life of a particle from 'from' to 'to', eased (out: fast first, slow after). */
    private static Curve curve(float from, float to, boolean easeOut) {
        float lo = Math.min(from, to), hi = Math.max(from, to);
        if (hi - lo < 1e-4f) hi = lo + 1e-4f;
        float y0 = (from - lo) / (hi - lo), y1 = (to - lo) / (hi - lo);
        Curve c = new Curve(lo, hi, lo, hi, from, "t", "v");
        c.setCurves(easeOut ? new ECBCurves(0, y0, 0.15f, y1, 0.5f, y1, 1, y1) : new ECBCurves(0, y0, 0.33f, y0 + (y1 - y0) * 0.33f, 0.66f, y0 + (y1 - y0) * 0.66f, 1, y1));
        return c;
    }

    private static NumberFunction3 size3(float s) {
        return new NumberFunction3(s, s, s);
    }

    private static NumberFunction3 size3(float a, float b) {
        return new NumberFunction3(new RandomConstant(a, b, true), new RandomConstant(a, b, true), new RandomConstant(a, b, true));
    }

    private static NumberFunction3 grow(float from, float to, boolean easeOut) {
        return new NumberFunction3(curve(from, to, easeOut), curve(from, to, easeOut), curve(from, to, easeOut));
    }

    private static NumberFunction range(float a, float b) {
        return new RandomConstant(a, b, true);
    }

    /** An emitter that throws out one burst of n particles and is done. */
    private static ParticleEmitter burst(int n, ResourceLocation texture, boolean additive, boolean bloom) {
        ParticleEmitter e = new ParticleEmitter();
        ParticleConfig c = e.config;
        c.setDuration(4);
        c.setLooping(false);
        c.setSimulationSpace(ParticleConfig.Space.World);
        c.setMaxParticles(Math.max(16, n * 2));
        c.emission.setEmissionRate(NumberFunction.constant(0));
        EmissionSetting.Burst b = new EmissionSetting.Burst();
        b.time = 0;
        b.setCount(NumberFunction.constant(n));
        c.emission.getBursts().add(b);
        c.material.setMaterial(new TextureMaterial(texture));
        if (additive) {
            c.material.getBlendMode().setSrcColorFactor(GlStateManager.SourceFactor.SRC_ALPHA);
            c.material.getBlendMode().setDstColorFactor(GlStateManager.DestFactor.ONE);
        }
        c.renderer.setBloomEffect(bloom);
        // full bright: these are lights, not things lit
        c.lights.setEnable(true);
        return e;
    }

    private static FX fx(ParticleEmitter... emitters) {
        FX fx = new FX();
        for (ParticleEmitter e : emitters) fx.getMainFX().objects().add(e);
        return fx;
    }

    // ================================================================== the black whirl (ink, no light)
    /**
     * The black whirl, on the ground: the dark circle (a wide ring of dense black smoke with thinner dark grey smoke
     * inside), a wall of black smoke rolling out at its rim, dark stone and black flakes thrown out. All alpha-blended
     * black: darkness, not light.
     */
    private static final Lazy VOID_GROUND = new Lazy(() -> {
        ParticleEmitter circle = burst(1, INK_RING, false, false);
        circle.config.setStartLifetime(range(38, 46));
        circle.config.setStartSpeed(NumberFunction.constant(0));
        circle.config.setStartSize(new NumberFunction3(range(10.5f, 12.0f), range(10.5f, 12.0f), NumberFunction.constant(1)));
        circle.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        circle.config.shape.setShape(new Dot());
        circle.config.renderer.setRenderMode(RendererSetting.Particle.Mode.Horizontal);
        circle.config.colorOverLifetime.setEnable(true);
        circle.config.colorOverLifetime.setColor(gradient(0xFF000000, 0xF8000000, 0xD0000000, 0x00000000));
        circle.config.sizeOverLifetime.setEnable(true);
        circle.config.sizeOverLifetime.setSize(grow(0.35f, 1.0f, true));
        circle.config.rotationOverLifetime.setEnable(true);
        circle.config.rotationOverLifetime.setRoll(curve(0, -50, true));

        ParticleEmitter fill = burst(1, INK_BLOT, false, false);
        fill.config.setStartLifetime(NumberFunction.constant(40));
        fill.config.setStartSpeed(NumberFunction.constant(0));
        fill.config.setStartSize(new NumberFunction3(NumberFunction.constant(8.5f), NumberFunction.constant(8.5f), NumberFunction.constant(1)));
        fill.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        fill.config.shape.setShape(new Dot());
        fill.config.renderer.setRenderMode(RendererSetting.Particle.Mode.Horizontal);
        fill.config.colorOverLifetime.setEnable(true);
        fill.config.colorOverLifetime.setColor(gradient(0x46000000, 0x40000000, 0x30000000, 0x00000000));
        fill.config.sizeOverLifetime.setEnable(true);
        fill.config.sizeOverLifetime.setSize(grow(0.3f, 1.0f, true));

        ParticleEmitter wall = burst(30, INK_SMOKE, false, false);
        wall.config.setStartLifetime(range(26, 40));
        wall.config.setStartSpeed(range(0.8f, 2.4f));
        wall.config.setStartSize(size3(1.6f, 2.8f));
        wall.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        Circle wc = new Circle();
        wc.setRadius(4.2f);
        wall.config.shape.setShape(wc);
        wall.config.physics.setEnable(true);
        wall.config.physics.setHasCollision(false);
        wall.config.physics.setFriction(NumberFunction.constant(0.9f));
        wall.config.physics.setGravity(range(-0.18f, -0.04f));
        wall.config.colorOverLifetime.setEnable(true);
        wall.config.colorOverLifetime.setColor(gradient(0xA0000000, 0x80000000, 0x00000000));
        wall.config.sizeOverLifetime.setEnable(true);
        wall.config.sizeOverLifetime.setSize(grow(0.5f, 1.4f, true));

        ParticleEmitter stone = burst(34, SHARD, false, false);
        stone.config.setStartLifetime(range(28, 44));
        stone.config.setStartSpeed(range(6f, 12f));
        stone.config.setStartSize(size3(0.12f, 0.38f));
        stone.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        Sphere ss = new Sphere();
        ss.setRadius(0.8f);
        stone.config.shape.setShape(ss);
        stone.config.physics.setEnable(true);
        stone.config.physics.setHasCollision(true);
        stone.config.physics.setGravity(NumberFunction.constant(1f));
        stone.config.physics.setFriction(NumberFunction.constant(0.96f));
        stone.config.colorOverLifetime.setEnable(true);
        stone.config.colorOverLifetime.setColor(gradient(0xFF303034, 0xFF26262A, 0x0026262A));
        return fx(fill, circle, wall, stone);
    });

    /** The spirals in the middle of the dark circle: black brush lines round him, turning (a layer above the circle). */
    private static final Lazy VOID_SWIRL = new Lazy(() -> {
        ParticleEmitter big = burst(2, INK_SWIRL, false, false);
        big.config.setStartLifetime(range(30, 38));
        big.config.setStartSpeed(NumberFunction.constant(0));
        big.config.setStartSize(new NumberFunction3(range(4.2f, 5.0f), range(4.2f, 5.0f), NumberFunction.constant(1)));
        big.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        big.config.shape.setShape(new Dot());
        big.config.renderer.setRenderMode(RendererSetting.Particle.Mode.Horizontal);
        big.config.colorOverLifetime.setEnable(true);
        big.config.colorOverLifetime.setColor(gradient(0xFF000000, 0xFF000000, 0xE0000000, 0x00000000));
        big.config.sizeOverLifetime.setEnable(true);
        big.config.sizeOverLifetime.setSize(grow(0.5f, 1.0f, true));
        big.config.rotationOverLifetime.setEnable(true);
        big.config.rotationOverLifetime.setRoll(curve(0, -160, true));
        ParticleEmitter small = burst(1, INK_SWIRL, false, false);
        small.config.setStartLifetime(NumberFunction.constant(30));
        small.config.setStartSpeed(NumberFunction.constant(0));
        small.config.setStartSize(new NumberFunction3(NumberFunction.constant(2.4f), NumberFunction.constant(2.4f), NumberFunction.constant(1)));
        small.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        small.config.shape.setShape(new Dot());
        small.config.renderer.setRenderMode(RendererSetting.Particle.Mode.Horizontal);
        small.config.colorOverLifetime.setEnable(true);
        small.config.colorOverLifetime.setColor(gradient(0xFF000000, 0xF0000000, 0x00000000));
        small.config.rotationOverLifetime.setEnable(true);
        small.config.rotationOverLifetime.setRoll(curve(0, -260, true));
        return fx(big, small);
    });

    /** Dark smoke hanging round him in the middle of the circle. */
    private static final Lazy VOID_CORE = new Lazy(() -> {
        ParticleEmitter core = burst(8, INK_SMOKE, false, false);
        core.config.setStartLifetime(range(14, 24));
        core.config.setStartSpeed(range(1f, 3f));
        core.config.setStartSize(size3(1.2f, 2.0f));
        Sphere cs = new Sphere();
        cs.setRadius(0.5f);
        core.config.shape.setShape(cs);
        core.config.physics.setEnable(true);
        core.config.physics.setHasCollision(false);
        core.config.physics.setFriction(NumberFunction.constant(0.85f));
        core.config.colorOverLifetime.setEnable(true);
        core.config.colorOverLifetime.setColor(gradient(0xB0000000, 0x90000000, 0x00000000));
        core.config.sizeOverLifetime.setEnable(true);
        core.config.sizeOverLifetime.setSize(grow(0.5f, 1.3f, true));
        return fx(core);
    });

    /** One black brush stroke lying across the ground at 'at', long axis at angle 'deg' (degrees, in the ground). */
    private static FX stroke(float deg, float len, float wid, int life) {
        ParticleEmitter e = burst(1, INK_STROKE, false, false);
        e.config.setStartLifetime(NumberFunction.constant(life));
        e.config.setStartSpeed(NumberFunction.constant(0));
        e.config.setStartSize(new NumberFunction3(NumberFunction.constant(len), NumberFunction.constant(wid), NumberFunction.constant(1)));
        e.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), NumberFunction.constant(deg)));
        e.config.shape.setShape(new Dot());
        e.config.renderer.setRenderMode(RendererSetting.Particle.Mode.Horizontal);
        e.config.colorOverLifetime.setEnable(true);
        e.config.colorOverLifetime.setColor(gradient(0xFF000000, 0xFA000000, 0xE0000000, 0x00000000));
        e.config.sizeOverLifetime.setEnable(true);
        e.config.sizeOverLifetime.setSize(new NumberFunction3(curve(0.3f, 1.0f, true), NumberFunction.constant(1f), NumberFunction.constant(1f)));
        return fx(e);
    }

    // ================================================================== the effects
    /** A burst of light: a hot core and a wide soft glow, white into crimson, gone in a few ticks. */
    private static final Lazy FLASH = new Lazy(() -> {
        ParticleEmitter core = burst(1, GLOW, true, true);
        core.config.setStartLifetime(NumberFunction.constant(6));
        core.config.setStartSpeed(NumberFunction.constant(0));
        core.config.setStartSize(size3(0.75f));
        core.config.shape.setShape(new Dot());
        core.config.colorOverLifetime.setEnable(true);
        core.config.colorOverLifetime.setColor(gradient(0xFFFFFFFF, 0xFFFF5A4A, 0x00B00010));
        core.config.sizeOverLifetime.setEnable(true);
        core.config.sizeOverLifetime.setSize(grow(0.5f, 1.6f, true));
        ParticleEmitter halo = burst(1, GLOW, true, true);
        halo.config.setStartLifetime(NumberFunction.constant(9));
        halo.config.setStartSpeed(NumberFunction.constant(0));
        halo.config.setStartSize(size3(1.5f));
        halo.config.shape.setShape(new Dot());
        halo.config.colorOverLifetime.setEnable(true);
        halo.config.colorOverLifetime.setColor(gradient(0x90FF2A1A, 0x40A00010, 0x00400000));
        halo.config.sizeOverLifetime.setEnable(true);
        halo.config.sizeOverLifetime.setSize(grow(0.6f, 1.3f, true));
        return fx(core, halo);
    });

    /** A flat ring of light racing out over the ground, with sparks skidding out along it (no smoke). */
    private static final Lazy SHOCKWAVE = new Lazy(() -> {
        ParticleEmitter ring = burst(1, RING, true, true);
        ring.config.setStartLifetime(NumberFunction.constant(9));
        ring.config.setStartSpeed(NumberFunction.constant(0));
        ring.config.setStartSize(size3(2.0f));
        ring.config.shape.setShape(new Dot());
        ring.config.renderer.setRenderMode(RendererSetting.Particle.Mode.Horizontal);
        ring.config.colorOverLifetime.setEnable(true);
        ring.config.colorOverLifetime.setColor(gradient(0xFFFFFFFF, 0xC0FF6050, 0x00801010));
        ring.config.sizeOverLifetime.setEnable(true);
        ring.config.sizeOverLifetime.setSize(grow(0.15f, 1.0f, true));
        ParticleEmitter skid = burst(22, SPARK, true, true);
        skid.config.setStartLifetime(range(6, 11));
        skid.config.setStartSpeed(range(9f, 15f));
        skid.config.setStartSize(size3(0.06f, 0.12f));
        Circle c = new Circle();
        c.setRadius(0.25f);
        skid.config.shape.setShape(c);
        skid.config.physics.setEnable(true);
        skid.config.physics.setHasCollision(false);
        skid.config.physics.setFriction(NumberFunction.constant(0.84f));
        skid.config.colorOverLifetime.setEnable(true);
        skid.config.colorOverLifetime.setColor(gradient(0xFFFFFFFF, 0xFFFF6A50, 0x00A01010));
        return fx(ring, skid);
    });

    /**
     * Something smashed into the ground: a flash on the ground, the shockwave, glowing embers thrown up and falling
     * back, a column of dark smoke and dust rolling out.
     */
    private static final Lazy IMPACT = new Lazy(() -> {
        ParticleEmitter glow = burst(1, GLOW, true, true);
        glow.config.setStartLifetime(NumberFunction.constant(10));
        glow.config.setStartSpeed(NumberFunction.constant(0));
        glow.config.setStartSize(size3(3.4f));
        glow.config.shape.setShape(new Dot());
        glow.config.renderer.setRenderMode(RendererSetting.Particle.Mode.Horizontal);
        glow.config.colorOverLifetime.setEnable(true);
        glow.config.colorOverLifetime.setColor(gradient(0xF0FFF0E0, 0xA0FF3020, 0x00500000));
        glow.config.sizeOverLifetime.setEnable(true);
        glow.config.sizeOverLifetime.setSize(grow(0.6f, 1.3f, true));
        ParticleEmitter ring = burst(1, RING, true, true);
        ring.config.setStartLifetime(NumberFunction.constant(11));
        ring.config.setStartSpeed(NumberFunction.constant(0));
        ring.config.setStartSize(size3(2.4f));
        ring.config.shape.setShape(new Dot());
        ring.config.renderer.setRenderMode(RendererSetting.Particle.Mode.Horizontal);
        ring.config.colorOverLifetime.setEnable(true);
        ring.config.colorOverLifetime.setColor(gradient(0xFFFFFFFF, 0xB0FF5040, 0x00600808));
        ring.config.sizeOverLifetime.setEnable(true);
        ring.config.sizeOverLifetime.setSize(grow(0.1f, 1.0f, true));
        ParticleEmitter embers = burst(34, SPARK, true, true);
        embers.config.setStartLifetime(range(14, 30));
        embers.config.setStartSpeed(range(6f, 16f));
        embers.config.setStartSize(size3(0.08f, 0.18f));
        Cone up = new Cone();
        up.setAngle(55);
        up.setRadius(0.35f);
        embers.config.shape.setShape(up);
        embers.config.physics.setEnable(true);
        embers.config.physics.setGravity(NumberFunction.constant(0.9f));
        embers.config.physics.setFriction(NumberFunction.constant(0.97f));
        embers.config.physics.setHasCollision(true);
        embers.config.colorOverLifetime.setEnable(true);
        embers.config.colorOverLifetime.setColor(gradient(0xFFFFFFFF, 0xFFFF7040, 0xE0D01010, 0x00300000));
        ParticleEmitter debris = burst(16, SHARD, false, false);
        debris.config.setStartLifetime(range(18, 30));
        debris.config.setStartSpeed(range(5f, 11f));
        debris.config.setStartSize(size3(0.08f, 0.17f));
        debris.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        Cone up2 = new Cone();
        up2.setAngle(50);
        up2.setRadius(0.5f);
        debris.config.shape.setShape(up2);
        debris.config.physics.setEnable(true);
        debris.config.physics.setGravity(NumberFunction.constant(1.0f));
        debris.config.physics.setHasCollision(true);
        debris.config.colorOverLifetime.setEnable(true);
        debris.config.colorOverLifetime.setColor(gradient(0xFF3A2C22, 0xFF2A201A, 0x002A201A));
        debris.config.lights.setEnable(false);
        // a thin skin of dust hugging the ground, never higher than the knees
        ParticleEmitter dust = burst(22, SMOKE, false, false);
        dust.config.setStartLifetime(range(10, 16));
        dust.config.setStartSpeed(range(5f, 8f));
        dust.config.setStartSize(size3(0.3f, 0.5f));
        Circle c = new Circle();
        c.setRadius(0.4f);
        dust.config.shape.setShape(c);
        dust.config.physics.setEnable(true);
        dust.config.physics.setHasCollision(false);
        dust.config.physics.setFriction(NumberFunction.constant(0.82f));
        dust.config.colorOverLifetime.setEnable(true);
        dust.config.colorOverLifetime.setColor(gradient(0x60948A80, 0x30686058, 0x00403A36));
        dust.config.sizeOverLifetime.setEnable(true);
        dust.config.sizeOverLifetime.setSize(grow(0.8f, 1.4f, true));
        return fx(glow, ring, embers, debris, dust);
    });

    /** A blade bites: white-hot sparks thrown along the cut, a crimson glint. */
    private static final Lazy SPARKS = new Lazy(() -> {
        ParticleEmitter sparks = burst(22, SPARK, true, true);
        sparks.config.setStartLifetime(range(6, 12));
        sparks.config.setStartSpeed(range(8f, 20f));
        sparks.config.setStartSize(size3(0.08f, 0.16f));
        Cone cone = new Cone();
        cone.setAngle(38);
        cone.setRadius(0.05f);
        sparks.config.shape.setShape(cone);
        sparks.config.physics.setEnable(true);
        sparks.config.physics.setGravity(NumberFunction.constant(0.6f));
        sparks.config.physics.setFriction(NumberFunction.constant(0.9f));
        sparks.config.physics.setHasCollision(false);
        sparks.config.colorOverLifetime.setEnable(true);
        sparks.config.colorOverLifetime.setColor(gradient(0xFFFFFFFF, 0xFFFF9070, 0xFFE01818, 0x00500000));
        sparks.config.sizeOverLifetime.setEnable(true);
        sparks.config.sizeOverLifetime.setSize(grow(1.0f, 0.2f, false));
        ParticleEmitter glint = burst(1, GLOW, true, true);
        glint.config.setStartLifetime(NumberFunction.constant(4));
        glint.config.setStartSpeed(NumberFunction.constant(0));
        glint.config.setStartSize(size3(0.7f));
        glint.config.shape.setShape(new Dot());
        glint.config.colorOverLifetime.setEnable(true);
        glint.config.colorOverLifetime.setColor(gradient(0xFFFFE0D8, 0x90FF2010, 0x00600000));
        return fx(sparks, glint);
    });

    /** Blood: dark drops flung along a direction that fall, and stop on what they hit; a little red mist. */
    private static final Lazy BLOOD = new Lazy(() -> {
        ParticleEmitter drops = burst(14, DROP, false, false);
        drops.config.setStartLifetime(range(24, 40));
        drops.config.setStartSpeed(range(3f, 7f));
        drops.config.setStartSize(size3(0.05f, 0.12f));
        Cone cone = new Cone();
        cone.setAngle(34);
        cone.setRadius(0.08f);
        drops.config.shape.setShape(cone);
        drops.config.physics.setEnable(true);
        drops.config.physics.setGravity(NumberFunction.constant(1.0f));
        drops.config.physics.setFriction(NumberFunction.constant(0.98f));
        drops.config.physics.setHasCollision(true);
        drops.config.physics.setRemovedWhenCollided(true);
        drops.config.colorOverLifetime.setEnable(true);
        drops.config.colorOverLifetime.setColor(gradient(0xFFA00808, 0xFF6A0404, 0xF04A0202));
        ParticleEmitter mist = burst(4, SMOKE, false, false);
        mist.config.setStartLifetime(range(10, 18));
        mist.config.setStartSpeed(range(0.5f, 1.5f));
        mist.config.setStartSize(size3(0.3f, 0.5f));
        Sphere s = new Sphere();
        s.setRadius(0.1f);
        mist.config.shape.setShape(s);
        mist.config.colorOverLifetime.setEnable(true);
        mist.config.colorOverLifetime.setColor(gradient(0x50900808, 0x20600404, 0x00400000));
        mist.config.sizeOverLifetime.setEnable(true);
        mist.config.sizeOverLifetime.setSize(grow(0.6f, 1.0f, true));
        return fx(drops, mist);
    });

    /** Black shards and dark smoke bursting out of a point (the shadow's moves), with a dim crimson glow. */
    private static final Lazy DARK = new Lazy(() -> {
        ParticleEmitter shards = burst(14, SHARD, false, false);
        shards.config.setStartLifetime(range(10, 20));
        shards.config.setStartSpeed(range(4f, 10f));
        shards.config.setStartSize(size3(0.1f, 0.24f));
        shards.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        Sphere s = new Sphere();
        s.setRadius(0.15f);
        shards.config.shape.setShape(s);
        shards.config.physics.setEnable(true);
        shards.config.physics.setGravity(NumberFunction.constant(0.5f));
        shards.config.physics.setFriction(NumberFunction.constant(0.9f));
        shards.config.physics.setHasCollision(false);
        shards.config.colorOverLifetime.setEnable(true);
        shards.config.colorOverLifetime.setColor(gradient(0xFF0A0A0C, 0xF0141418, 0x00141418));
        shards.config.lights.setEnable(false);
        ParticleEmitter motes = burst(12, GLOW, false, false);
        motes.config.setStartLifetime(range(8, 16));
        motes.config.setStartSpeed(range(2f, 6f));
        motes.config.setStartSize(size3(0.12f, 0.22f));
        Sphere s2 = new Sphere();
        s2.setRadius(0.2f);
        motes.config.shape.setShape(s2);
        motes.config.physics.setEnable(true);
        motes.config.physics.setHasCollision(false);
        motes.config.physics.setFriction(NumberFunction.constant(0.88f));
        motes.config.colorOverLifetime.setEnable(true);
        motes.config.colorOverLifetime.setColor(gradient(0xE0100406, 0x90200608, 0x00200608));
        motes.config.sizeOverLifetime.setEnable(true);
        motes.config.sizeOverLifetime.setSize(grow(1.0f, 0.3f, false));
        motes.config.lights.setEnable(false);
        ParticleEmitter glow = burst(1, GLOW, true, true);
        glow.config.setStartLifetime(NumberFunction.constant(7));
        glow.config.setStartSpeed(NumberFunction.constant(0));
        glow.config.setStartSize(size3(1.6f));
        glow.config.shape.setShape(new Dot());
        glow.config.colorOverLifetime.setEnable(true);
        glow.config.colorOverLifetime.setColor(gradient(0x90C01010, 0x40600000, 0x00200000));
        return fx(shards, motes, glow);
    });

    /** The light a blade leaves where it cuts: a thin crescent of white-hot points fading to crimson. */
    private static final Lazy ARC = new Lazy(() -> {
        ParticleEmitter arc = burst(46, SPARK, true, true);
        arc.config.setStartLifetime(range(4, 8));
        arc.config.setStartSpeed(range(0.2f, 1.2f));
        arc.config.setStartSize(size3(0.12f, 0.2f));
        Circle c = new Circle();
        c.setRadius(1.0f);
        c.setRadiusThickness(0f);
        c.setArc(150);
        arc.config.shape.setShape(c);
        arc.config.colorOverLifetime.setEnable(true);
        arc.config.colorOverLifetime.setColor(gradient(0xFFFFFFFF, 0xFFFF7060, 0xC0E01010, 0x00500000));
        arc.config.sizeOverLifetime.setEnable(true);
        arc.config.sizeOverLifetime.setSize(grow(1.0f, 0.1f, false));
        ParticleEmitter edge = burst(18, GLOW, true, true);
        edge.config.setStartLifetime(range(3, 6));
        edge.config.setStartSpeed(NumberFunction.constant(0));
        edge.config.setStartSize(size3(0.25f, 0.35f));
        Circle c2 = new Circle();
        c2.setRadius(1.0f);
        c2.setRadiusThickness(0f);
        c2.setArc(150);
        edge.config.shape.setShape(c2);
        edge.config.colorOverLifetime.setEnable(true);
        edge.config.colorOverLifetime.setColor(gradient(0x90FF4030, 0x40A00808, 0x00400000));
        return fx(arc, edge);
    });

    /** One mote of a dash's wake: a dim crimson glow and a black splinter. */
    private static final Lazy MOTE = new Lazy(() -> {
        ParticleEmitter glow = burst(2, GLOW, true, true);
        glow.config.setStartLifetime(range(6, 10));
        glow.config.setStartSpeed(range(0.2f, 0.8f));
        glow.config.setStartSize(size3(0.18f, 0.3f));
        Sphere s = new Sphere();
        s.setRadius(0.35f);
        glow.config.shape.setShape(s);
        glow.config.colorOverLifetime.setEnable(true);
        glow.config.colorOverLifetime.setColor(gradient(0x90FF3020, 0x40800808, 0x00300000));
        ParticleEmitter shard = burst(2, SHARD, false, false);
        shard.config.setStartLifetime(range(8, 14));
        shard.config.setStartSpeed(range(0.4f, 1.4f));
        shard.config.setStartSize(size3(0.08f, 0.14f));
        shard.config.setStartRotation(new NumberFunction3(NumberFunction.constant(0), NumberFunction.constant(0), range(0, 360)));
        Sphere s2 = new Sphere();
        s2.setRadius(0.4f);
        shard.config.shape.setShape(s2);
        shard.config.colorOverLifetime.setEnable(true);
        shard.config.colorOverLifetime.setColor(gradient(0xF0080808, 0x00080808));
        shard.config.lights.setEnable(false);
        return fx(glow, shard);
    });

    /**
     * Seiran's cold fire: a few tongues of blue flame licking up off a point (white-cyan at the root, deep blue, gone),
     * rising and shrinking, with a soft blue glow under them. Played on his fists while he strikes.
     */
    private static final Lazy COLD_FLAME = new Lazy(() -> {
        ParticleEmitter flame = burst(2, GLOW, true, true);
        flame.config.setStartLifetime(range(6, 11));
        flame.config.setStartSpeed(range(0.2f, 0.6f));
        flame.config.setStartSize(size3(0.08f, 0.14f));
        Sphere s = new Sphere();
        s.setRadius(0.05f);
        flame.config.shape.setShape(s);
        flame.config.physics.setEnable(true);
        flame.config.physics.setHasCollision(false);
        flame.config.physics.setGravity(NumberFunction.constant(-0.35f));
        flame.config.physics.setFriction(NumberFunction.constant(0.86f));
        flame.config.colorOverLifetime.setEnable(true);
        flame.config.colorOverLifetime.setColor(gradient(cold(0xB080E0FF, 0x9040A8FF, 0x601C68E0, 0x300A30A0, 0x00061840)));
        flame.config.sizeOverLifetime.setEnable(true);
        flame.config.sizeOverLifetime.setSize(grow(1.0f, 0.25f, false));
        ParticleEmitter glow = burst(1, GLOW, true, true);
        glow.config.setStartLifetime(range(4, 7));
        glow.config.setStartSpeed(NumberFunction.constant(0));
        glow.config.setStartSize(size3(0.16f, 0.24f));
        glow.config.shape.setShape(new Dot());
        glow.config.colorOverLifetime.setEnable(true);
        glow.config.colorOverLifetime.setColor(gradient(cold(0x302E90F0, 0x181A50C0, 0x00103080)));
        return fx(flame, glow);
    });

    /**
     * 0.60: Seiran's blue fire, the same cold flame as on his fists but bigger: a handful of tongues rising off a
     * point, white-cyan at the root, deep blue, gone, over a soft glow.
     */
    private static final Lazy BLUE_FIRE = new Lazy(() -> {
        ParticleEmitter flame = burst(5, GLOW, true, true);
        flame.config.setStartLifetime(range(9, 17));
        flame.config.setStartSpeed(range(0.3f, 0.9f));
        flame.config.setStartSize(size3(0.16f, 0.3f));
        Sphere s = new Sphere();
        s.setRadius(0.18f);
        flame.config.shape.setShape(s);
        flame.config.physics.setEnable(true);
        flame.config.physics.setHasCollision(false);
        flame.config.physics.setGravity(NumberFunction.constant(-0.55f));
        flame.config.physics.setFriction(NumberFunction.constant(0.86f));
        flame.config.colorOverLifetime.setEnable(true);
        flame.config.colorOverLifetime.setColor(gradient(cold(0xC0A0F0FF, 0xA040A8FF, 0x701C68E0, 0x380A30A0, 0x00061840)));
        flame.config.sizeOverLifetime.setEnable(true);
        flame.config.sizeOverLifetime.setSize(grow(1.0f, 0.2f, false));
        ParticleEmitter glow = burst(1, GLOW, true, true);
        glow.config.setStartLifetime(range(6, 9));
        glow.config.setStartSpeed(NumberFunction.constant(0));
        glow.config.setStartSize(size3(0.45f, 0.6f));
        glow.config.shape.setShape(new Dot());
        glow.config.colorOverLifetime.setEnable(true);
        glow.config.colorOverLifetime.setColor(gradient(cold(0x402E90F0, 0x201A50C0, 0x00103080)));
        return fx(flame, glow);
    });

    /** 0.60: a comet of the barrage landing: a white-cyan flash, a blue halo, a spray of blue and violet sparks. */
    private static final Lazy BLUE_IMPACT = new Lazy(() -> flashImpact(cold(0xFFFFFFFF, 0xFF90E8FF, 0x002050FF),
            cold(0x902E7CFF, 0x401A40C0, 0x00101860), cold(0xFFFFFFFF, 0xFF70D8FF, 0xFF6A50FF, 0x002010A0)));

    /** 0.65: a kama biting deep: the same burst in the red of Malakor's aura. */
    private static final Lazy RED_IMPACT = new Lazy(() -> flashImpact(new int[]{0xFFFFC8B8, 0xFFFF3A28, 0x00A00808},
            new int[]{0x90FF1C14, 0x40A00808, 0x00300000}, new int[]{0xFFFFD8C8, 0xFFFF4430, 0xFFC01010, 0x00400000}));

    /** A flash, its halo and a spray of sparks, in the given colours. */
    private static FX flashImpact(int[] coreColor, int[] haloColor, int[] sparkColor) {
        ParticleEmitter core = burst(1, GLOW, true, true);
        core.config.setStartLifetime(NumberFunction.constant(5));
        core.config.setStartSpeed(NumberFunction.constant(0));
        core.config.setStartSize(size3(0.9f));
        core.config.shape.setShape(new Dot());
        core.config.colorOverLifetime.setEnable(true);
        core.config.colorOverLifetime.setColor(gradient(coreColor));
        core.config.sizeOverLifetime.setEnable(true);
        core.config.sizeOverLifetime.setSize(grow(0.5f, 1.5f, true));
        ParticleEmitter halo = burst(1, GLOW, true, true);
        halo.config.setStartLifetime(NumberFunction.constant(8));
        halo.config.setStartSpeed(NumberFunction.constant(0));
        halo.config.setStartSize(size3(1.8f));
        halo.config.shape.setShape(new Dot());
        halo.config.colorOverLifetime.setEnable(true);
        halo.config.colorOverLifetime.setColor(gradient(haloColor));
        halo.config.sizeOverLifetime.setEnable(true);
        halo.config.sizeOverLifetime.setSize(grow(0.5f, 1.3f, true));
        ParticleEmitter sparks = burst(26, SPARK, true, true);
        sparks.config.setStartLifetime(range(5, 10));
        sparks.config.setStartSpeed(range(10f, 24f));
        sparks.config.setStartSize(size3(0.07f, 0.15f));
        Sphere s = new Sphere();
        s.setRadius(0.1f);
        sparks.config.shape.setShape(s);
        sparks.config.physics.setEnable(true);
        sparks.config.physics.setHasCollision(false);
        sparks.config.physics.setFriction(NumberFunction.constant(0.86f));
        sparks.config.colorOverLifetime.setEnable(true);
        sparks.config.colorOverLifetime.setColor(gradient(sparkColor));
        sparks.config.sizeOverLifetime.setEnable(true);
        sparks.config.sizeOverLifetime.setSize(grow(1.0f, 0.2f, false));
        return fx(core, halo, sparks);
    }

    /** 0.60: a few blue embers shed off a comet's trail, drifting and dying. */
    private static final Lazy BLUE_EMBERS = new Lazy(() -> {
        ParticleEmitter e = burst(3, SPARK, true, true);
        e.config.setStartLifetime(range(6, 12));
        e.config.setStartSpeed(range(0.4f, 1.8f));
        e.config.setStartSize(size3(0.04f, 0.09f));
        Sphere s = new Sphere();
        s.setRadius(0.2f);
        e.config.shape.setShape(s);
        e.config.physics.setEnable(true);
        e.config.physics.setHasCollision(false);
        e.config.physics.setGravity(NumberFunction.constant(-0.1f));
        e.config.physics.setFriction(NumberFunction.constant(0.9f));
        e.config.colorOverLifetime.setEnable(true);
        e.config.colorOverLifetime.setColor(gradient(cold(0xFFE8FAFF, 0xFF60C8FF, 0x802848E0, 0x00101870)));
        return fx(e);
    });

    // ---- 0.69: Seiran's circle: light standing up off the ground
    /** n sheets of light standing on a circle of radius r, w wide, h high, rising a little as they fade. */
    private static ParticleEmitter sheets(int n, float r, float w0, float w1, float h0, float h1, float life0, float life1, int... argb) {
        ParticleEmitter e = burst(n, GLOW, true, false);
        e.config.renderer.setRenderMode(RendererSetting.Particle.Mode.VerticalBillboard);
        e.config.setStartLifetime(range(life0, life1));
        e.config.setStartSpeed(NumberFunction.constant(0));
        e.config.setStartSize(new NumberFunction3(range(w0, w1), range(h0, h1), NumberFunction.constant(1)));
        Circle c = new Circle();
        c.setRadius(r);
        e.config.shape.setShape(c);
        e.config.physics.setEnable(true);
        e.config.physics.setHasCollision(false);
        e.config.physics.setGravity(NumberFunction.constant(-0.12f));
        e.config.colorOverLifetime.setEnable(true);
        e.config.colorOverLifetime.setColor(gradient(cold(argb)));
        return e;
    }

    /** The column round him: white and cyan while it opens, then blue going violet. */
    private static final Lazy COLUMN_HOT = new Lazy(() -> fx(sheets(14, 1.2f, 0.08f, 0.26f, 1.6f, 3.4f, 5, 9, 0x00FFFFFF, 0xB0B0E0FF, 0x704090FF, 0x00203CFF))),
            COLUMN = new Lazy(() -> fx(sheets(6, 1.3f, 0.10f, 0.34f, 1.8f, 3.4f, 7, 12, 0x004090FF, 0x703C88FF, 0x603848FF, 0x003010C0))),
            CURTAIN = new Lazy(() -> fx(sheets(7, 0.9f, 0.08f, 0.32f, 1.0f, 2.8f, 8, 15, 0x003060FF, 0x703C58FF, 0x604C28FF, 0x00380CC0)));

    /** A tall flame standing over him, blue at the root, violet at the tip. */
    private static final Lazy VIOLET_FLAME = new Lazy(() -> {
        ParticleEmitter e = burst(4, GLOW, true, true);
        e.config.setStartLifetime(range(8, 15));
        e.config.setStartSpeed(range(0.2f, 0.8f));
        e.config.setStartSize(size3(0.35f, 0.7f));
        Sphere s = new Sphere();
        s.setRadius(0.3f);
        e.config.shape.setShape(s);
        e.config.physics.setEnable(true);
        e.config.physics.setHasCollision(false);
        e.config.physics.setGravity(NumberFunction.constant(-1.1f));
        e.config.physics.setFriction(NumberFunction.constant(0.93f));
        e.config.colorOverLifetime.setEnable(true);
        e.config.colorOverLifetime.setColor(gradient(cold(0x0040A0FF, 0x703890FF, 0x603C40FF, 0x405020E0, 0x00300890)));
        e.config.sizeOverLifetime.setEnable(true);
        e.config.sizeOverLifetime.setSize(grow(1.0f, 0.25f, false));
        return fx(e);
    });

    /** Sparks of light flung out of the hole, high, falling back slowly. */
    private static final Lazy LIGHT_BURST = new Lazy(() -> {
        ParticleEmitter e = burst(90, SPARK, true, true);
        e.config.setStartLifetime(range(12, 34));
        e.config.setStartSpeed(range(5f, 22f));
        e.config.setStartSize(size3(0.06f, 0.16f));
        Cone s = new Cone();
        s.setAngle(62);
        s.setRadius(0.3f);
        e.config.shape.setShape(s);
        e.config.physics.setEnable(true);
        e.config.physics.setHasCollision(false);
        e.config.physics.setGravity(NumberFunction.constant(0.25f));
        e.config.physics.setFriction(NumberFunction.constant(0.88f));
        e.config.colorOverLifetime.setEnable(true);
        e.config.colorOverLifetime.setColor(gradient(cold(0xFFFFFFFF, 0xFF70D8FF, 0xE03C58FF, 0x905020E0, 0x00200860)));
        ParticleEmitter glow = burst(1, GLOW, true, true);
        glow.config.setStartLifetime(NumberFunction.constant(16));
        glow.config.setStartSpeed(NumberFunction.constant(0));
        glow.config.setStartSize(size3(5f));
        glow.config.shape.setShape(new Dot());
        glow.config.colorOverLifetime.setEnable(true);
        glow.config.colorOverLifetime.setColor(gradient(cold(0x9050A8FF, 0x603050FF, 0x00180860)));
        return fx(e, glow);
    });

    public static void lightColumn(Vec3 feet, boolean hot) {
        play(hot ? COLUMN_HOT : COLUMN, feet.add(0, 0.7, 0), null, 1f);
    }

    /** 'tall' = how high the sheets are; they stand 'radius' blocks round the point. */
    public static void lightCurtain(Vec3 feet, float radius, float tall) {
        if (!on()) return;
        var r = Minecraft.getInstance().level.random;
        // (the scale of an effect is one for the place and the size: the ring is made of smaller ones)
        for (int i = 0; i < 4; i++) {
            double g = Math.PI * 2 * (i + r.nextDouble()) / 4, d = radius * (0.8 + 0.4 * r.nextDouble());
            play(CURTAIN, feet.add(Math.cos(g) * d, 0.6, Math.sin(g) * d), null, tall);
        }
    }

    public static void lightBurst(Vec3 at) {
        play(LIGHT_BURST, at, null, 1f);
    }

    /** 0.60: Seiran's blue fire licking up off a point ('scale' its size). */
    public static void blueFire(Vec3 at, float scale) {
        play(BLUE_FIRE, at, null, scale);
    }

    /** 0.60: a blow of the comet barrage landing at 'at'. */
    public static void blueImpact(Vec3 at, float scale) {
        play(BLUE_IMPACT, at, null, scale);
    }

    /** 0.60: blue embers off a comet's trail. */
    public static void blueEmbers(Vec3 at, float scale) {
        play(BLUE_EMBERS, at, null, scale);
    }

    /** Seiran's cold fire bursting up off a point ('scale' its size). */
    public static void coldFlame(Vec3 at, float scale) {
        play(COLD_FLAME, at, null, scale);
    }

    // ================================================================== playing them
    /**
     * A cut's crescent of light round 'at', 'radius' wide, in the plane whose normal is 'normal', starting from
     * 'start' (a direction in that plane) and sweeping 150 degrees.
     */
    public static void arc(Vec3 at, Vec3 normal, Vec3 start, float radius) {
        if (!on() || normal.lengthSqr() < 1e-6) return;
        Vec3 n = normal.normalize();
        Vec3 x = start.subtract(n.scale(start.dot(n)));
        if (x.lengthSqr() < 1e-6) x = Math.abs(n.y) < 0.9 ? new Vec3(0, 1, 0).cross(n) : new Vec3(1, 0, 0).cross(n);
        x = x.normalize();
        Vec3 z = x.cross(n).normalize();
        org.joml.Matrix3f m = new org.joml.Matrix3f((float) x.x, (float) x.y, (float) x.z, (float) n.x, (float) n.y, (float) n.z,
                (float) z.x, (float) z.y, (float) z.z);
        playRot(ARC, at, new Quaternionf().setFromNormalized(m), radius);
    }

    /** A mote of a dash's wake at 'at'. */
    public static void mote(Vec3 at) {
        play(MOTE, at, null, 1.0f);
    }

    public static void flash(Vec3 at, float scale) {
        play(FLASH, at, null, scale);
    }

    /** A ring along the ground at 'at' (or turned to face along 'normal'), 'radius' blocks wide at its widest. */
    public static void shockwave(Vec3 at, Vec3 normal, double radius) {
        play(SHOCKWAVE, at, normal, (float) Math.max(0.4, radius));
    }

    /** Something smashed into the ground at 'feet', 'radius' the size of the crater. */
    public static void impact(Vec3 feet, double radius) {
        play(IMPACT, feet.add(0, 0.05, 0), null, (float) Math.max(0.6, radius / 2.4));
    }

    /** Sparks thrown along 'dir' from where a blade bites; heavier, bigger. */
    public static void sparks(Vec3 at, Vec3 dir, boolean heavy) {
        play(SPARKS, at, dir, heavy ? 1.5f : 1.0f);
    }

    /** Blood flung along 'dir' ('speed' about the old drops' speed). */
    public static void blood(Vec3 at, Vec3 dir, int n, double speed) {
        float scale = (float) Math.max(0.6, Math.min(2.0, speed / 0.25));
        play(BLOOD, at, dir.add(0, 0.25, 0), scale);
        if (n > 18) play(BLOOD, at, dir.add(0, 0.5, 0), scale * 0.8f);
    }

    /** Black shards and smoke bursting out of a point. */
    public static void dark(Vec3 at, float scale) {
        play(DARK, at, null, scale);
    }

    private static void playRot(Lazy which, Vec3 at, Quaternionf rot, float scale) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        try {
            FX fx = which.get();
            if (fx == null) return;
            PointEffect e = new PointEffect(fx, mc.level, at);
            e.setRotation(rot);
            e.setScale(new Vector3f(scale, scale, scale));
            e.start();
        } catch (Throwable t) {
            broken = true;
            BGBlades.LOGGER.error("[bgblades] Photon effects turned off: {}", t.toString(), t);
        }
    }

    private static void play(Lazy which, Vec3 at, Vec3 dir, float scale) {
        if (!on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        try {
            FX fx = which.get();
            if (fx == null) return;
            PointEffect e = new PointEffect(fx, mc.level, at);
            if (dir != null && dir.lengthSqr() > 1e-6) {
                Vec3 d = dir.normalize();
                e.setRotation(new Quaternionf().rotationTo(0, 1, 0, (float) d.x, (float) d.y, (float) d.z));
            }
            e.setScale(new Vector3f(scale, scale, scale));
            e.start();
        } catch (Throwable t) {
            broken = true;
            BGBlades.LOGGER.error("[bgblades] Photon effects turned off: {}", t.toString(), t);
        }
    }

    /** An effect at a point in the world. */
    private static final class PointEffect extends FXEffect {
        private final Vec3 at;

        PointEffect(FX fx, Level level, Vec3 at) {
            super(fx, level);
            this.at = at;
            this.allowMulti = true;
        }

        @Override
        public void start() {
            this.runtime = fx.createRuntime();
            var root = this.runtime.getRoot();
            root.updatePos(new Vector3f((float) at.x, (float) at.y, (float) at.z).add(offset));
            root.updateRotation(rotation);
            root.updateScale(scale);
            this.runtime.emmit(this);
        }
    }

    /** An effect template built the first time it is played. */
    private static final class Lazy {
        private final Supplier<FX> make;
        private FX fx;

        Lazy(Supplier<FX> make) {
            this.make = make;
        }

        FX get() {
            if (fx == null) fx = make.get();
            return fx;
        }
    }
}
