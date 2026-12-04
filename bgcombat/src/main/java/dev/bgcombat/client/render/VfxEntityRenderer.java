package dev.bgcombat.client.render;

import dev.bgcombat.entity.VfxEntity;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import org.jetbrains.annotations.Nullable;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * Renders VFX entities fullbright and translucent, rotated to the entity yaw and scaled by
 * {@link VfxEntity#vfxScale}.
 */
public class VfxEntityRenderer extends GeoEntityRenderer<VfxEntity> {
    private static final int FULL_BRIGHT = 0xF000F0;

    public VfxEntityRenderer(EntityRendererFactory.Context context) {
        super(context, new VfxGeoModel());
        this.shadowRadius = 0f;
    }

    @Override
    public void render(VfxEntity entity, float entityYaw, float partialTick, MatrixStack poseStack,
                       VertexConsumerProvider bufferSource, int packedLight) {
        poseStack.push();
        // The models face +Z (south) like any Blockbench model; turn them to the entity's yaw.
        poseStack.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-entity.getYaw()));
        poseStack.scale(entity.vfxScale, entity.vfxScale, entity.vfxScale);
        super.render(entity, 0f, partialTick, poseStack, bufferSource, FULL_BRIGHT);
        poseStack.pop();
    }

    @Override
    public RenderLayer getRenderType(VfxEntity animatable, Identifier texture,
                                     @Nullable VertexConsumerProvider bufferSource, float partialTick) {
        return RenderLayer.getEntityTranslucentEmissive(texture);
    }
}
