package dev.bgcombat.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bgcombat.entity.RockDebrisEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.RenderShape;

/** Draws a ground chunk as a small, tilted copy of its block (the block's own model and textures). */
public class RockDebrisRenderer extends EntityRenderer<RockDebrisEntity> {
    public RockDebrisRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(RockDebrisEntity e, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        if (e.state.getRenderShape() != RenderShape.MODEL) return;
        pose.pushPose();
        // smooth height between ticks
        double y = e.flying ? 0.0 : e.heightAt(e.tickCount + partialTick) - e.getY();
        pose.translate(0, y + e.size * 0.5, 0);
        pose.mulPose(Axis.YP.rotationDegrees(e.getYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(e.tiltX));
        pose.mulPose(Axis.ZP.rotationDegrees(e.tiltZ));
        pose.scale(e.size, e.size * 0.8f, e.size);
        pose.translate(-0.5, -0.5, -0.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(e.state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        super.render(e, yaw, partialTick, pose, buffers, light);
    }

    /** The chunk sits half inside the ground block: take the light of the air above it, not of the solid block. */
    @Override
    protected int getBlockLightLevel(RockDebrisEntity e, net.minecraft.core.BlockPos pos) {
        return e.level().getBrightness(net.minecraft.world.level.LightLayer.BLOCK, pos.above());
    }

    @Override
    protected int getSkyLightLevel(RockDebrisEntity e, net.minecraft.core.BlockPos pos) {
        return e.level().getBrightness(net.minecraft.world.level.LightLayer.SKY, pos.above());
    }

    @Override
    public ResourceLocation getTextureLocation(RockDebrisEntity e) {
        return TextureAtlas.LOCATION_BLOCKS;
    }
}
