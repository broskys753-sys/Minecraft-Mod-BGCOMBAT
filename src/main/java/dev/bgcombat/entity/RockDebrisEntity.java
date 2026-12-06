package dev.bgcombat.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A chunk of ground thrown up by the Explosive Punch: a small, tilted copy of the ground block lying at the side
 * of the blast path. Purely visual, spawned only in the client level (negative id): it pops out of the ground,
 * rests there for a few seconds, then sinks back. Nothing in the world is changed.
 */
public class RockDebrisEntity extends Entity {
    public BlockState state = Blocks.STONE.defaultBlockState();
    public float size = 0.4f;
    /** Fixed tilt of the chunk (degrees). */
    public float tiltX, tiltZ;
    /** Ticks before it starts to sink, ticks to sink. */
    public int restTicks = 70;
    public static final int SINK_TICKS = 20;
    /** Resting height (feet of the chunk) and height it rises from. */
    public double restY, fromY;
    /** Ticks to rise (3 = out of the ground in a blink; more for the Explosive Descent's sphere). */
    public int riseTicks = 3;
    /** From this age on (if >= 0) it flies off with this velocity and gravity, then vanishes. */
    public int flyAt = -1;
    public double vx, vy, vz;
    public boolean flying;

    public RockDebrisEntity(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
        this.noCulling = true;
    }

    /** Height offset at a given age: rises out of the ground in 3 ticks (with a little overshoot), then sinks. */
    public double heightAt(float age) {
        if (flying) return getY();
        if (age < riseTicks) {
            float k = age / riseTicks;
            return fromY + (restY - fromY) * k + Math.sin(k * Math.PI) * size * 0.35;
        }
        if (age < restTicks) return restY;
        float k = Math.min(1f, (age - restTicks) / SINK_TICKS);
        return restY - k * size * 1.1;
    }

    @Override
    public void tick() {
        this.tickCount++;
        this.xo = getX();
        this.zo = getZ();
        this.yo = getY();
        if (flyAt >= 0 && tickCount >= flyAt) {
            flying = true;
            setPos(getX() + vx, getY() + vy, getZ() + vz);
            vy -= 0.06;
            vx *= 0.97;
            vz *= 0.97;
            tiltX += 17f;
            tiltZ += 11f;
            if (tickCount >= flyAt + 30) discard();
            return;
        }
        setPos(getX(), heightAt(tickCount), getZ());
        if (tickCount >= restTicks + SINK_TICKS) discard();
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
}
