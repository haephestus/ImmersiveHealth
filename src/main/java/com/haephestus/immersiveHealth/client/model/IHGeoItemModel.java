package com.haephestus.immersiveHealth.client.model;

import com.haephestus.immersiveHealth.client.item.IHGeoItem;
import com.haephestus.immersiveHealth.client.item.IHGeoBlockGeoItem;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;
import net.minecraft.world.item.Item;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.core.animatable.GeoAnimatable;

/**
 * A {@link GeoModel} for the 22 standalone geo items (syringes, bottles, instruments)
 * and the 7 GeckoLib blocks' item forms. Generic over the item type so the same model
 * class works for both {@link IHGeoItem} and {@link IHGeoBlockGeoItem}.
 *
 * <p><b>Why these blocks need an item renderer at all.</b> Their textures are Blockbench
 * sprite sheets — one machine face laid out in the top-left of the image, with most of the
 * canvas empty (measured: {@code extractor.png} is 128x128 and ~21% occupied). A
 * {@code cube_all} icon assumes a 6-face net spanning the whole image, so on these
 * textures it samples mostly-empty regions and misaligns the rest. That is not a shading
 * bug; it renders as scrambled, fragmented geometry in the creative tab and in hand.
 *
 * <p>Upstream solves this with a {@code *DisplayItem} class per block. This is the
 * equivalent without the per-block Java proliferation: the geo/texture/animation names are
 * constructor arguments, so all items share one model class and one item class.
 *
 * <p><b>Why the lookups are overridden.</b> The assets are flat
 * ({@code geo/<name>.geo.json}, {@code textures/block/<name>.png} or
 * {@code textures/item/<name>.png}) while {@link GeoModel}'s
 * defaults build {@code <type>/<subtype>/...} paths that do not exist. A wrong path throws
 * {@code GeckoLibException} on the first frame an item is drawn.
 *
 * <p><b>Note the type parameter.</b> {@code GeoModel<T>} in GeckoLib 4.4.9 requires
 * {@code T extends GeoAnimatable}. Both {@link IHGeoItem} and {@link IHGeoBlockGeoItem}
 * satisfy {@code T extends Item & GeoAnimatable}, so this class is parameterised by the
 * concrete item type at each construction site.
 */
public class IHGeoItemModel<T extends Item & GeoAnimatable> extends GeoModel<T> {

    private final String geo;
    private final String texture;
    private final String animation;
    private final String textureFolder;

    /**
     * @param geo       geo model base name, matching {@code geo/<geo>.geo.json}
     * @param texture   texture base name, matching {@code textures/block/<texture>.png} for
     *                  block items or {@code textures/item/<texture>.png} for the 22
     *                  standalone geo items
     * @param animation animation file base name, matching
     *                  {@code animations/<animation>.animation.json}. May be {@code null}
     *                  for shapes that ship no animation file — most of the syringe and
     *                  bottle variants do not. GeckoLib only loads the animation resource
     *                  when a controller actually plays something, and none register a
     *                  controller in that case, so returning the geo name is safe and
     *                  avoids a null {@code ResourceLocation}.
     */
    public IHGeoItemModel(String geo, String texture, String animation) {
        this(geo, texture, animation, "block");
    }

    /**
     * @param textureFolder {@code block} for the 7 blocks (textures live under
     *                      {@code textures/block/}), {@code item} for the 22 standalone
     *                      syringes/bottles (under {@code textures/item/}). Guessing here is
     *                      not an option: GeckoLib throws
     *                      {@code GeckoLibException} on a missing texture rather than
     *                      falling back to the missing-texture sprite.
     */
    public IHGeoItemModel(String geo, String texture, String animation, String textureFolder) {
        this.geo = geo;
        this.texture = texture;
        this.animation = animation;
        this.textureFolder = textureFolder;
    }

    @Override
    public ResourceLocation getModelResource(T item) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, "geo/" + geo + ".geo.json");
    }

    @Override
    public ResourceLocation getTextureResource(T item) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, "textures/" + textureFolder + "/" + texture + ".png");
    }

    @Override
    public ResourceLocation getAnimationResource(T item) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, "animations/" + animation + ".animation.json");
    }

    public String geoName() {
        return geo;
    }

    public String textureName() {
        return texture;
    }

    public String animationName() {
        return animation;
    }
}
