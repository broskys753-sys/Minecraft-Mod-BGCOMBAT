package dev.bgcombat.entity;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.network.listener.ClientPlayPacketListener;
import net.minecraft.network.packet.Packet;
import net.minecraft.network.packet.s2c.play.EntitySpawnS2CPacket;
import net.minecraft.world.World;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * A short-lived, purely visual GeckoLib entity (shockwave ring, block flash, dash streak).
 * <p>
 * Spawned only in the CLIENT world by EffectsManager with a negative id, never on the server.
 * It does not collide, does not tick physics and removes itself after {@link #lifetime} ticks.
 * The model/animation/texture are chosen by entity type id in VfxGeoModel:
 * {@code geo/<name>.geo.json}, {@code animations/<name>.animation.json}, {@code textures/entity/<name>.png}.
 */
public class VfxEntity extends Entity implements GeoEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final int lifetime;
    /** Scale multiplier set by the spawner (e.g. bigger shockwave for the downslam). */
    public float vfxScale = 1f;

    public VfxEntity(EntityType<?> type, World world, int lifetime) {
        super(type, world);
        this.lifetime = lifetime;
        this.noClip = true;
        this.ignoreCameraFrustum = true;
    }

    @Override
    public void tick() {
        // no physics, no collisions: just age and expire
        this.age++;
        this.prevYaw = this.getYaw();
        this.prevPitch = this.getPitch();
        if (this.age >= lifetime) {
            // setRemoved() notifies the (client) entity manager, which drops the entity from the world
            discard();
        }
    }

    public float lifeProgress(float tickDelta) {
        return Math.min(1f, (age + tickDelta) / (float) lifetime);
    }

    @Override
    public boolean shouldSave() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean canHit() {
        return false;
    }

    @Override
    protected void initDataTracker() {
    }

    @Override
    protected void readCustomDataFromNbt(NbtCompound nbt) {
    }

    @Override
    protected void writeCustomDataToNbt(NbtCompound nbt) {
    }

    @Override
    public Packet<ClientPlayPacketListener> createSpawnPacket() {
        // Never used: VFX entities are client-only. Implemented because it is abstract in 1.20.1.
        return new EntitySpawnS2CPacket(this);
    }

    // ------------------------------------------------------------------ GeckoLib

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        String name = EntityType.getId(getType()).getPath();
        RawAnimation play = RawAnimation.begin().thenPlay("animation.bgcombat." + name);
        controllers.add(new AnimationController<>(this, "main", 0, state -> {
            state.setAnimation(play);
            return PlayState.CONTINUE;
        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
