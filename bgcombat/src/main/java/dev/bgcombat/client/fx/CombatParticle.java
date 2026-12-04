package dev.bgcombat.client.fx;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleFactory;
import net.minecraft.client.particle.ParticleTextureSheet;
import net.minecraft.client.particle.SpriteBillboardParticle;
import net.minecraft.client.particle.SpriteProvider;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.DefaultParticleType;
import net.minecraft.util.math.MathHelper;

/**
 * One configurable, fullbright, translucent particle class for all combat particles.
 * Each {@link Style} sets lifetime, size, growth, gravity, drag and color.
 */
public class CombatParticle extends SpriteBillboardParticle {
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
            this.life = life;
            this.size = size;
            this.grow = grow;
            this.gravity = gravity;
            this.drag = drag;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
        }
    }

    private final SpriteProvider sprites;
    private final Style style;
    private final float baseScale;

    protected CombatParticle(ClientWorld world, double x, double y, double z, double vx, double vy, double vz,
                             SpriteProvider sprites, Style style) {
        super(world, x, y, z, vx, vy, vz);
        this.sprites = sprites;
        this.style = style;
        this.velocityX = vx;
        this.velocityY = vy;
        this.velocityZ = vz;
        this.maxAge = style.life + random.nextInt(3);
        this.baseScale = style.size * (0.8f + random.nextFloat() * 0.4f);
        this.scale = baseScale;
        this.gravityStrength = style.gravity;
        this.velocityMultiplier = style.drag;
        this.collidesWithWorld = false;
        this.setColor(style.r, style.g, style.b);
        this.setAlpha(style.a);
        this.setSpriteForAge(sprites);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.dead) this.setSpriteForAge(sprites);
        float t = (float) this.age / (float) this.maxAge;
        this.setAlpha(style.a * (1f - t * t));
    }

    @Override
    public float getSize(float tickDelta) {
        float t = MathHelper.clamp((this.age + tickDelta) / (float) this.maxAge, 0f, 1f);
        return Math.max(0.005f, baseScale * (1f + style.grow * t));
    }

    @Override
    protected int getBrightness(float tint) {
        return 0xF000F0; // fullbright: hits read clearly at night and in caves
    }

    @Override
    public ParticleTextureSheet getType() {
        return ParticleTextureSheet.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Factory implements ParticleFactory<DefaultParticleType> {
        private final SpriteProvider sprites;
        private final Style style;

        public Factory(SpriteProvider sprites, Style style) {
            this.sprites = sprites;
            this.style = style;
        }

        @Override
        public Particle createParticle(DefaultParticleType type, ClientWorld world, double x, double y, double z,
                                       double vx, double vy, double vz) {
            return new CombatParticle(world, x, y, z, vx, vy, vz, sprites, style);
        }
    }
}
