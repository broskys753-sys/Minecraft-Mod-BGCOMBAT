package dev.bgcombat.client.render;

import dev.bgcombat.BGCombat;
import dev.bgcombat.entity.VfxEntity;
import net.minecraft.entity.EntityType;
import net.minecraft.util.Identifier;
import software.bernie.geckolib.model.GeoModel;

/**
 * Resolves the GeckoLib assets of a VFX entity from its type id:
 * <pre>
 *   geo/&lt;name&gt;.geo.json   animations/&lt;name&gt;.animation.json   textures/entity/&lt;name&gt;.png
 * </pre>
 * These files are made in Blockbench with the GeckoLib plugin ("GeckoLib Animated Model" project).
 */
public class VfxGeoModel extends GeoModel<VfxEntity> {
    private static String name(VfxEntity e) {
        return EntityType.getId(e.getType()).getPath();
    }

    @Override
    public Identifier getModelResource(VfxEntity animatable) {
        return new Identifier(BGCombat.MOD_ID, "geo/" + name(animatable) + ".geo.json");
    }

    @Override
    public Identifier getTextureResource(VfxEntity animatable) {
        return new Identifier(BGCombat.MOD_ID, "textures/entity/" + name(animatable) + ".png");
    }

    @Override
    public Identifier getAnimationResource(VfxEntity animatable) {
        return new Identifier(BGCombat.MOD_ID, "animations/" + name(animatable) + ".animation.json");
    }
}
