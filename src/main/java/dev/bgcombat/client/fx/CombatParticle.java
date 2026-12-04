package dev.bgcombat.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;

/** One configurable fullbright translucent particle class for all combat particles. */
public class CombatParticle extends TextureSheetParticle {
    public enum Style {
        //            life  size   grow   gravity drag   r     g     b     a
        IMPACT_SPARK(6, 0.08f, -0.6f, 0.35f, 0.80f, 1.00f, 0.92f, 0.55f, 1.0f),
        IMPACT_PUFF(7, 0.30f, 2.2f, 0.00f, 0.60f, 1.00f, 1.00f, 1.00f, 0.75f),
        DASH_TRAIL(10, 0.22f, 0.8f, -0.02f, 0.85f, 0.85f, 0.93f, 1.00f, 0.55f),
        BLOCK_SPARK(7, 0.07f, -0.5f, 0.30f, 0.82f, 0.55f, 0.85f, 1.00f, 1.0f),
        SWING_STREAK(4, 0.12f, 0.6f, 0.00f, 0.70f, 1.00f, 1.00f, 1.00f, 0.7f);

        final int life;
        final float size, grow, gravity, drag, r, g, b, a;

        Style(int life, float size, float grow, float gravity, float drag, float r, float g, float b, float a) {
            this.life = life; this.size = size; this.grow = grow; this.gravity = gravity; this.drag = drag;
            this.r = r; this.g = g; this.b = b; this.a = a;
        }
    }

    private final SpriteSet sprites;
    private final Style style;
    private final float baseSize;

    protected CombatParticle(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, SpriteSet sprites, Style style) {
        super(level, x, y, z, vx, vy, vz);
        this.sprites = sprites;
        this.style = style;
        this.xd = vx;
        this.yd = vy;
        this.zd = vz;
        this.lifetime = style.life + random.nextInt(3);
        this.baseSize = style.size * (0.8f + random.nextFloat() * 0.4f);
        this.quadSize = baseSize;
        this.gravity = style.gravity;
        this.friction = style.drag;
        this.hasPhysics = false;
        this.setColor(style.r, style.g, style.b);
        this.setAlpha(style.a);
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) this.setSpriteFromAge(sprites);
        float t = (float) this.age / (float) this.lifetime;
        this.setAlpha(style.a * (1f - t * t));
    }

    @Override
    public float getQuadSize(float partialTick) {
        float t = Mth.clamp((this.age + partialTick) / (float) this.lifetime, 0f, 1f);
        return Math.max(0.005f, baseSize * (1f + style.grow * t));
    }

    @Override
    protected int getLightColor(float partialTick) {
        return 0xF000F0;
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;
        private final Style style;

        public Provider(SpriteSet sprites, Style style) {
            this.sprites = sprites;
            this.style = style;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new CombatParticle(level, x, y, z, vx, vy, vz, sprites, style);
        }
    }
}
