package dev.bgcombat.client.fx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * A shock ring of the explosions: a flat quad (not facing the camera) that expands fast and fades.
 * The "velocity" of the particle is not a motion: its direction is the normal of the ring (up = ring on the
 * ground, the punch direction = ring around the fist) and its length is the final radius in blocks.
 */
public class BlastRingParticle extends TextureSheetParticle {
    private final SpriteSet sprites;
    private final Vector3f normal;
    private final float radius;

    protected BlastRingParticle(ClientLevel level, double x, double y, double z, double nx, double ny, double nz, SpriteSet sprites) {
        super(level, x, y, z);
        this.sprites = sprites;
        Vec3 n = new Vec3(nx, ny, nz);
        double len = n.length();
        this.radius = (float) Math.max(0.2, len);
        Vec3 dir = len < 1e-4 ? new Vec3(0, 1, 0) : n.scale(1.0 / len);
        this.normal = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z);
        this.xd = this.yd = this.zd = 0;
        this.gravity = 0;
        this.hasPhysics = false;
        this.lifetime = 7 + (int) (radius * 2.5f);
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void tick() {
        this.xo = x; this.yo = y; this.zo = z;
        if (this.age++ >= this.lifetime) {
            this.remove();
            return;
        }
        this.setSpriteFromAge(sprites);
    }

    @Override
    public void render(VertexConsumer buffer, Camera camera, float partialTicks) {
        float t = Mth.clamp((age + partialTicks) / (float) lifetime, 0f, 1f);
        float ease = 1f - (1f - t) * (1f - t) * (1f - t);
        float r = radius * (0.15f + 0.85f * ease);
        float alpha = (1f - t) * (1f - t) * 0.95f;
        Vec3 cam = camera.getPosition();
        float px = (float) (Mth.lerp(partialTicks, xo, x) - cam.x);
        float py = (float) (Mth.lerp(partialTicks, yo, y) - cam.y);
        float pz = (float) (Mth.lerp(partialTicks, zo, z) - cam.z);
        // two axes spanning the ring plane
        Vector3f helper = Math.abs(normal.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f u = new Vector3f(normal).cross(helper).normalize().mul(r);
        Vector3f v = new Vector3f(normal).cross(u).normalize().mul(r);
        float u0 = getU0(), u1 = getU1(), v0 = getV0(), v1 = getV1();
        int light = 0xF000F0;
        // both faces
        quad(buffer, px, py, pz, u, v, u0, u1, v0, v1, alpha, light, false);
        quad(buffer, px, py, pz, u, v, u0, u1, v0, v1, alpha, light, true);
    }

    private void quad(VertexConsumer b, float px, float py, float pz, Vector3f u, Vector3f v,
                      float u0, float u1, float v0, float v1, float a, int light, boolean flip) {
        float[][] c = {{-1, -1}, {-1, 1}, {1, 1}, {1, -1}};
        float[][] uv = {{u1, v1}, {u1, v0}, {u0, v0}, {u0, v1}};
        for (int k = 0; k < 4; k++) {
            int i = flip ? 3 - k : k;
            float x = px + u.x * c[i][0] + v.x * c[i][1];
            float y = py + u.y * c[i][0] + v.y * c[i][1];
            float z = pz + u.z * c[i][0] + v.z * c[i][1];
            b.vertex(x, y, z).uv(uv[i][0], uv[i][1]).color(1f, 1f, 1f, a).uv2(light).endVertex();
        }
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<SimpleParticleType> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(SimpleParticleType type, ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
            return new BlastRingParticle(level, x, y, z, vx, vy, vz, sprites);
        }
    }
}
