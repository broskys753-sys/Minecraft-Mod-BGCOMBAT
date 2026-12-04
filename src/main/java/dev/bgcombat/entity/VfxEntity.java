package dev.bgcombat.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraftforge.registries.ForgeRegistries;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.core.object.PlayState;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * Short-lived purely visual GeckoLib entity (shockwave, block flash, dash streak), spawned only in the
 * client level with a negative id. Assets: geo/&lt;name&gt;.geo.json, animations/&lt;name&gt;.animation.json,
 * textures/entity/&lt;name&gt;.png.
 */
public class VfxEntity extends Entity implements GeoEntity {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final int lifetime;
    public float vfxScale = 1f;

    public VfxEntity(EntityType<?> type, Level level, int lifetime) {
        super(type, level);
        this.lifetime = lifetime;
        this.noPhysics = true;
        this.noCulling = true;
    }

    @Override
    public void tick() {
        this.tickCount++;
        this.yRotO = this.getYRot();
        this.xRotO = this.getXRot();
        if (this.tickCount >= lifetime) {
            this.discard();
        }
    }

    public String vfxName() {
        var key = ForgeRegistries.ENTITY_TYPES.getKey(getType());
        return key == null ? "shockwave" : key.getPath();
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    protected void defineSynchedData() {
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return new ClientboundAddEntityPacket(this); // never used: client-only entity
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        RawAnimation play = RawAnimation.begin().thenPlay("animation.bgcombat." + vfxName());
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
