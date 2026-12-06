package dev.bgblades.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.bgblades.entity.VfxEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Fullbright, translucent VFX rotated to the entity yaw and scaled by vfxScale. */
public class VfxEntityRenderer extends GeoEntityRenderer<VfxEntity> {
    private static final int FULL_BRIGHT = 0xF000F0;

    public VfxEntityRenderer(EntityRendererProvider.Context context) {
        super(context, new VfxGeoModel());
        this.shadowRadius = 0f;
    }

    @Override
    public void render(VfxEntity entity, float entityYaw, float partialTick, PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
        poseStack.scale(entity.vfxScale, entity.vfxScale, entity.vfxScale);
        super.render(entity, 0f, partialTick, poseStack, bufferSource, FULL_BRIGHT);
        poseStack.popPose();
    }

    @Override
    public RenderType getRenderType(VfxEntity animatable, ResourceLocation texture, @Nullable MultiBufferSource bufferSource, float partialTick) {
        return RenderType.entityTranslucentEmissive(texture);
    }
}
