package dev.bgblades.client.render;

import dev.bgblades.BGBlades;
import dev.bgblades.entity.VfxEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** geo/&lt;name&gt;.geo.json, animations/&lt;name&gt;.animation.json, textures/entity/&lt;name&gt;.png (made in Blockbench). */
public class VfxGeoModel extends GeoModel<VfxEntity> {
    @Override
    public ResourceLocation getModelResource(VfxEntity animatable) {
        return new ResourceLocation(BGBlades.MOD_ID, "geo/" + animatable.vfxName() + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(VfxEntity animatable) {
        return new ResourceLocation(BGBlades.MOD_ID, "textures/entity/" + animatable.vfxName() + ".png");
    }

    @Override
    public ResourceLocation getAnimationResource(VfxEntity animatable) {
        return new ResourceLocation(BGBlades.MOD_ID, "animations/" + animatable.vfxName() + ".animation.json");
    }
}
