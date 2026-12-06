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
        //            life  size   grow   gravity drag   r     g     b     a     glow  spin
        IMPACT_SPARK(6, 0.08f, -0.6f, 0.35f, 0.80f, 1.00f, 0.92f, 0.55f, 1.0f, true, 0f),
        IMPACT_PUFF(7, 0.30f, 2.2f, 0.00f, 0.60f, 1.00f, 1.00f, 1.00f, 0.75f, true, 0f),
        DASH_TRAIL(10, 0.22f, 0.8f, -0.02f, 0.85f, 0.85f, 0.93f, 1.00f, 0.55f, true, 0f),
        BLOCK_SPARK(7, 0.07f, -0.5f, 0.30f, 0.82f, 0.55f, 0.85f, 1.00f, 1.0f, true, 0f),
        SWING_STREAK(4, 0.12f, 0.6f, 0.00f, 0.70f, 1.00f, 1.00f, 1.00f, 0.7f, true, 0f),
        // explosions (colours baked in the textures, see tools/fxgen.py)
        BLAST_FLASH(4, 0.95f, 0.9f, 0.00f, 0.50f, 1f, 1f, 1f, 1.0f, true, 0.05f),
        BIG_FLASH(6, 1.90f, 0.7f, 0.00f, 0.50f, 1f, 1f, 1f, 1.0f, true, 0.03f),
        BLAST_FIRE(11, 0.40f, 1.5f, -0.03f, 0.78f, 1f, 1f, 1f, 0.95f, true, 0.12f),
        BIG_FIRE(18, 0.60f, 1.8f, -0.03f, 0.80f, 1f, 1f, 1f, 0.95f, true, 0.08f),
        BLAST_SMOKE(30, 0.42f, 2.6f, -0.012f, 0.90f, 1f, 1f, 1f, 0.75f, false, 0.04f),
        BLAST_EMBER(16, 0.07f, -0.5f, 0.60f, 0.94f, 1f, 1f, 1f, 1.0f, true, 0f),
        // the white-blue energy of the Fire Combo's final explosion (flash/spark textures tinted)
        ENERGY_FLASH(9, 2.30f, 0.6f, 0.00f, 0.50f, 0.62f, 0.84f, 1.00f, 0.9f, true, 0.03f),
        ENERGY_SPARK(14, 0.13f, -0.4f, 0.00f, 0.90f, 0.62f, 0.86f, 1.00f, 1.0f, true, 0f),
        // ground dust of the dashes: lit by the world (not glowing), tinted with the ground colour by DustFx
        DUST(26, 0.30f, 2.2f, -0.004f, 0.84f, 1f, 1f, 1f, 0.70f, false, 0.03f);

        final int life;
        final float size, grow, gravity, drag, r, g, b, a, spin;
        final boolean glow;

        Style(int life, float size, float grow, float gravity, float drag, float r, float g, float b, float a, boolean glow, float spin) {
            this.life = life; this.size = size; this.grow = grow; this.gravity = gravity; this.drag = drag;
            this.r = r; this.g = g; this.b = b; this.a = a; this.glow = glow; this.spin = spin;
        }
    }

    private final float spinSpeed;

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
        this.roll = this.oRoll = random.nextFloat() * Mth.TWO_PI;
        this.spinSpeed = style.spin * (random.nextBoolean() ? 1f : -1f) * (0.5f + random.nextFloat());
        if (style == Style.BLAST_SMOKE) {
            // a little variation in the darkness of the smoke
            float shade = 0.75f + random.nextFloat() * 0.35f;
            this.setColor(shade, shade, shade);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.removed) this.setSpriteFromAge(sprites);
        this.oRoll = this.roll;
        this.roll += spinSpeed;
        float t = (float) this.age / (float) this.lifetime;
        if (style == Style.BLAST_EMBER) {
            this.setAlpha(style.a * (1f - t) * (0.7f + 0.3f * random.nextFloat())); // flicker
        } else if (style == Style.DUST) {
            this.setAlpha(style.a * Math.min(1f, t * 8f) * (1f - t) * (1f - t)); // puffs up, then fades slowly
        } else if (style == Style.BLAST_SMOKE) {
            this.setAlpha(style.a * Math.min(1f, t * 6f) * (1f - t)); // fades in behind the fire, then out
        } else {
            this.setAlpha(style.a * (1f - t * t));
        }
    }

    @Override
    public float getQuadSize(float partialTick) {
        float t = Mth.clamp((this.age + partialTick) / (float) this.lifetime, 0f, 1f);
        return Math.max(0.005f, baseSize * (1f + style.grow * t));
    }

    @Override
    protected int getLightColor(float partialTick) {
        return style.glow ? 0xF000F0 : super.getLightColor(partialTick);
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
