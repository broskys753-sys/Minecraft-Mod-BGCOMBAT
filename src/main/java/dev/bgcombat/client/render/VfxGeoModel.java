package dev.bgcombat.client.render;

import dev.bgcombat.BGCombat;
import dev.bgcombat.entity.VfxEntity;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;

/** geo/&lt;name&gt;.geo.json, animations/&lt;name&gt;.animation.json, textures/entity/&lt;name&gt;.png (made in Blockbench). */
public class VfxGeoModel extends GeoModel<VfxEntity> {
    @Override
    public ResourceLocation getModelResource(VfxEntity animatable) {
        return new ResourceLocation(BGCombat.MOD_ID, "geo/" + animatable.vfxName() + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(VfxEntity animatable) {
        return new ResourceLocation(BGCombat.MOD_ID, "textures/entity/" + animatable.vfxName() + ".png");
    }

    @Override
    public ResourceLocation getAnimationResource(VfxEntity animatable) {
        return new ResourceLocation(BGCombat.MOD_ID, "animations/" + animatable.vfxName() + ".animation.json");
    }
}
