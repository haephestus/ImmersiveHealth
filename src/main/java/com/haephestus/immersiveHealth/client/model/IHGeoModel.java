package com.haephestus.immersiveHealth.client.model;

import com.haephestus.immersiveHealth.content.IHGeoBlockEntity;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedBlockGeoModel;

/**
 * Resolves geo, texture and animation files for one of the 7 ported Health &amp; Disease
 * blocks, using the flat directory layout those assets ship in.
 *
 * <p><b>Why this exists rather than plain {@code DefaultedBlockGeoModel}.</b>
 * {@code DefaultedGeoModel} builds its paths from {@link #subtype()}, producing
 * {@code geo/block/<name>.geo.json}, {@code textures/block/<name>.png} and
 * {@code animations/block/<name>.animation.json}. The texture half happens to match
 * what we ship, but the geo and animation halves do not: Health &amp; Disease stores
 * them flat as {@code geo/<name>.geo.json} and {@code animations/<name>.animation.json}.
 * Left unoverridden, a model asks for {@code geo/block/powder.geo.json}, finds nothing,
 * and GeckoLib throws {@code GeckoLibException: Unable to find model} on the first frame
 * that block is on screen — a hard crash, not a missing texture.
 *
 * <p>Overriding the three lookups is preferable to moving the asset tree. Relocating the
 * geo files would break the one-to-one correspondence with the upstream jar that D-021
 * depends on, making provenance harder to audit later.
 *
 * <p><b>Why geo and texture are separate strings.</b> They are not always equal and
 * neither is derivable from the block's registry name — the anti-collision box is geo
 * {@code collisionbox} with texture {@code antibox}. See {@code ModBlocks} for the full
 * table; the values were read out of the upstream jar's {@code *DisplayModel} classes.
 */
public class IHGeoModel extends DefaultedBlockGeoModel<IHGeoBlockEntity> {

    private final String geo;
    private final String texture;

    public IHGeoModel(String geo, String texture) {
        // The superclass constructor formats the paths it is given, but every one
        // of the three lookups below is overridden, so this argument is never read.
        super(new ResourceLocation(ImmersiveHealthIds.MOD_ID, geo));
        this.geo = geo;
        this.texture = texture;
    }

    @Override
    public ResourceLocation getModelResource(IHGeoBlockEntity animatable) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, "geo/" + geo + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(IHGeoBlockEntity animatable) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, "textures/block/" + texture + ".png");
    }

    /**
     * The animation file is named after the geo file, which is the same thing as the block
     * name for six of the seven — the exception being the grinder, whose geo is
     * {@code powder}. So this resolves to a file that exists for every one of the seven.
     */
    @Override
    public ResourceLocation getAnimationResource(IHGeoBlockEntity animatable) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, "animations/" + geo + ".animation.json");
    }
}