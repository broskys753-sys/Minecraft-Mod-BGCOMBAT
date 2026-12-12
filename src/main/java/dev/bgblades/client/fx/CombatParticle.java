package dev.bgblades.client.fx;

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
        // blood (the dust puff texture tinted): drops fall, the mist hangs a moment; the crimson flash
        BLOOD_DROP(40, 0.06f, -0.3f, 1.0f, 0.96f, 0.52f, 0.02f, 0.03f, 1.0f, false, 0f),
        BLOOD_MIST(16, 0.26f, 1.7f, 0.01f, 0.85f, 0.42f, 0.01f, 0.03f, 0.65f, false, 0.03f),
        BLADE_FLASH(5, 1.10f, 0.7f, 0.00f, 0.50f, 1.00f, 0.22f, 0.20f, 0.85f, true, 0.04f),
        EMBER(9, 0.07f, -0.6f, 0.10f, 0.86f, 0.62f, 0.03f, 0.05f, 1.0f, true, 0.1f),
        // the black flash of a cut (in place of the crimson one)
        DARK_FLASH(6, 0.95f, 0.8f, 0.00f, 0.50f, 0.00f, 0.00f, 0.01f, 0.85f, false, 0.05f),
        DARK_SHARD(12, 0.10f, -0.4f, 0.25f, 0.88f, 0.03f, 0.03f, 0.04f, 0.95f, false, 0.2f),
        // Malakor's poison, pure black: drops that fall off the kama, a black mist, black sparkles on the points
        POISON_DROP(30, 0.05f, -0.3f, 0.9f, 0.96f, 0.00f, 0.00f, 0.00f, 1.0f, false, 0f),
        POISON_MIST(18, 0.24f, 1.6f, -0.004f, 0.86f, 0.00f, 0.00f, 0.00f, 0.7f, false, 0.03f),
        POISON_GLINT(7, 0.08f, -0.5f, 0.00f, 0.70f, 0.00f, 0.00f, 0.00f, 1.0f, false, 0.2f),
        // the red aura of the demon kama: glowing wisps rising off them
        // Malakor's teleport: thick smoke in the red of his kama's aura, gone in about 0.3 s
        MK_SMOKE(6, 0.42f, 0.7f, -0.006f, 0.84f, 0.80f, 0.05f, 0.04f, 0.85f, true, 0.05f),
        // Malakor's cuts, in the red of his kama's aura (glowing): drops flung off, a red mist, sparkles on the points
        MK_DROP(30, 0.05f, -0.3f, 0.9f, 0.96f, 0.90f, 0.06f, 0.04f, 1.0f, true, 0f),
        MK_MIST(18, 0.24f, 1.6f, -0.004f, 0.86f, 0.85f, 0.06f, 0.05f, 0.55f, true, 0.03f),
        MK_GLINT(7, 0.08f, -0.5f, 0.00f, 0.70f, 1.00f, 0.25f, 0.20f, 1.0f, true, 0.2f),
        // the dark wings: the black cloud trail (lingers, swells), violet sparks off the wings
        WING_CLOUD(32, 0.45f, 2.2f, -0.002f, 0.9f, 0.00f, 0.00f, 0.00f, 0.62f, false, 0.02f),
        VOID_SPARK(10, 0.07f, -0.4f, 0.004f, 0.86f, 0.30f, 0.38f, 1.00f, 1.0f, true, 0.25f),
        // black crow feathers drifting down, turning
        CROW_FEATHER(60, 0.14f, 0f, 0.0035f, 0.93f, 1.00f, 1.00f, 1.00f, 1.0f, false, 0.07f),
        // small black flames licking off the Blades wings: black tongues with a very dark violet rim, rising and shrinking
        BLACK_FLAME(8, 0.085f, -0.5f, -0.025f, 0.85f, 1.00f, 1.00f, 1.00f, 0.95f, true, 0f),
        DEMON_AURA(11, 0.11f, 0.5f, -0.012f, 0.88f, 1.00f, 0.10f, 0.07f, 0.9f, true, 0f),
        // the shadow ability: black smoke puffs (the rush trail, the aura, the copies)
        SHADOW_TRAIL(16, 0.30f, 1.4f, -0.006f, 0.86f, 0.03f, 0.02f, 0.04f, 0.85f, false, 0.04f),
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
        if (style == Style.BLOOD_DROP || style == Style.BLOOD_MIST) {
            // a little variation in the red of the blood
            float shade = 0.75f + random.nextFloat() * 0.4f;
            this.setColor(style.r * shade, style.g, style.b);
            this.hasPhysics = style == Style.BLOOD_DROP;
        }
        if (style == Style.POISON_DROP || style == Style.MK_DROP) this.hasPhysics = true;
        if (style == Style.DEMON_AURA || style == Style.BLACK_FLAME) this.roll = this.oRoll = 0f; // flame tongues stand upright
    }

    @Override
    public void tick() {
        double mx = this.xd, mz = this.zd;
        super.tick();
        if (style == Style.BLOOD_DROP && !this.removed) {
            if (this.onGround) {
                // the drop hit the ground: it leaves a stain there for a few seconds
                BloodStains.drop(this.level, this.x, this.y, this.z);
                this.remove();
                return;
            }
            // flying sideways into a wall (the move zeroed that motion): a stain on the wall
            boolean hitX = Math.abs(mx) > 0.01 && this.xd == 0.0, hitZ = Math.abs(mz) > 0.01 && this.zd == 0.0;
            if (hitX || hitZ) {
                net.minecraft.core.Direction face;
                net.minecraft.world.phys.Vec3 at;
                if (hitX) {
                    face = mx > 0 ? net.minecraft.core.Direction.WEST : net.minecraft.core.Direction.EAST;
                    at = new net.minecraft.world.phys.Vec3(this.x + Math.signum(mx) * 0.1, this.y + 0.1, this.z);
                } else {
                    face = mz > 0 ? net.minecraft.core.Direction.NORTH : net.minecraft.core.Direction.SOUTH;
                    at = new net.minecraft.world.phys.Vec3(this.x, this.y + 0.1, this.z + Math.signum(mz) * 0.1);
                }
                BloodStains.dropOnWall(this.level, at, face, new net.minecraft.world.phys.Vec3(mx, this.yd, mz));
                this.remove();
                return;
            }
        }
        if (!this.removed) this.setSpriteFromAge(sprites);
        this.oRoll = this.roll;
        this.roll += spinSpeed;
        float t = (float) this.age / (float) this.lifetime;
        if (style == Style.POISON_DROP && this.onGround) {
            this.remove();
            return;
        }
        if (style == Style.BLOOD_DROP || style == Style.POISON_DROP) {
            this.setAlpha(style.a * (t < 0.7f ? 1f : (1f - t) / 0.3f));
        } else if (style == Style.DUST) {
            this.setAlpha(style.a * Math.min(1f, t * 8f) * (1f - t) * (1f - t)); // puffs up, then fades slowly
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
