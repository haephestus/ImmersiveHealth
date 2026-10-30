package com.haephestus.immersiveHealth.content;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/**
 * The item tags this mod ships and reads.
 *
 * <p>Currently only the four fibre-category tags under
 * {@code data/immersivehealth/tags/items/}. Vanilla 1.20.1 ships no food-category tag — its only
 * food-adjacent {@code ItemTags} entries are mob-diet tags ({@code FOX_FOOD}, {@code PIGLIN_FOOD},
 * {@code SNIFFER_FOOD}), which say what a mob will eat, not what a food contains — so food-category
 * membership has to be this mod's own data. A pack can extend any of these for its own foods, the
 * same overridability the nutrition datapack already has.
 *
 * <p>{@link #FIBRE_LEGUME} ships empty, so it matches nothing today. It is declared so the tag has
 * a name in code the moment a pack populates it, but it carries no fibre figure, so
 * {@code NutritionValues.estimateFiber} deliberately does not consult it — see that method.
 */
public final class ModTags {

    /** Foods that should read as vegetable-class fibre. */
    public static final TagKey<Item> FIBRE_VEGETABLE = itemTag("fibre_vegetable");

    /** Foods that should read as fruit-class fibre. */
    public static final TagKey<Item> FIBRE_FRUIT = itemTag("fibre_fruit");

    /** Foods that should read as grain-class fibre. */
    public static final TagKey<Item> FIBRE_GRAIN = itemTag("fibre_grain");

    /** Foods that should read as legume-class fibre. Ships empty; no figure, so not yet read. */
    public static final TagKey<Item> FIBRE_LEGUME = itemTag("fibre_legume");

    private ModTags() {
    }

    private static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, new ResourceLocation(ImmersiveHealthIds.MOD_ID, path));
    }
}
