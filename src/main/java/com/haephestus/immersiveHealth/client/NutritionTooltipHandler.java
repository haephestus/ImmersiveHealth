package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.nutrition.NutritionValues;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Appends a food's nutrient content to its tooltip.
 *
 * <p><b>Shows only what is known.</b> Per D-026 an unmodelled nutrient is NaN, not zero. A line
 * is drawn for every modelled nutrient and omitted entirely for the rest — no "0.00 mg", because
 * a grey zero reads as a measured absence when it is actually an unresearched food. Where the
 * player has asked to see gaps, unmodelled nutrients get an explicit grey "not analysed" instead
 * of staying invisible, which is the difference between "we know it's zero" and "we don't know".
 *
 * <p>Registered on the Forge bus, client-only. A tooltip is presentation, so this deliberately
 * does not sit next to the authoritative nutrition state.
 */
@Mod.EventBusSubscriber(modid = com.haephestus.immersiveHealth.ImmersiveHealth.MOD_ID,
        value = net.minecraftforge.api.distmarker.Dist.CLIENT)
public final class NutritionTooltipHandler {

    private NutritionTooltipHandler() {}

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        if (!IHConfig.SHOW_NUTRITION_TOOLTIPS.get()) return;

        ItemStack stack = event.getItemStack();
        NutritionValues.Values values = NutritionValues.lookup(stack.getItem());

        // Nothing at all is known about this item: say nothing. Drawing an empty block of grey
        // "not analysed" lines on every stone block in the world is noise, and a player who
        // opened a tooltip on a block wants to know it is not food, not read four apologies.
        if (!values.knowsAnything()) return;
        final boolean showUnanalysed = IHConfig.TOOLTIP_SHOW_UNANALYSED.get();

        List<Component> tooltip = event.getToolTip();
        if (values.derived()) {
            // A recipe-derived row (D-075) is a sum of parts, not a measurement: mark it as
            // such in the same grey as the not-analysed lines, so a derived stew cannot
            // present itself with the authority of a hand-researched one.
            tooltip.add(Component.translatable("nutrient.tooltip.derived")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.add(Component.translatable("nutrient.tooltip.header")
                .withStyle(ChatFormatting.DARK_GRAY));

        if (IHConfig.TOOLTIP_SHOW_MACROS.get()) {
            addIf(tooltip, macro("protein", values.protein(), NutrientPalette.PROTEIN, showUnanalysed));
            addIf(tooltip, macro("carbohydrate", values.carbohydrate(), NutrientPalette.CARBOHYDRATE, showUnanalysed));
            addIf(tooltip, macro("fat", values.fat(), NutrientPalette.FAT, showUnanalysed));
            addIf(tooltip, fibre(values, showUnanalysed));
        }
        if (IHConfig.TOOLTIP_SHOW_MICROS.get()) {
            addIf(tooltip, micro("iron", values.modelsIron(), values.iron(), NutrientPalette.IRON, showUnanalysed));
            addIf(tooltip, micro("folate", values.modelsFolate(), values.folate(), NutrientPalette.FOLATE, showUnanalysed));
            addIf(tooltip, micro("b12", values.modelsB12(), values.b12(), NutrientPalette.B12, showUnanalysed));
            addIf(tooltip, micro("thiamin", values.modelsThiamin(), values.thiamin(), NutrientPalette.THIAMIN, showUnanalysed));
            addIf(tooltip, micro("vitamin_c", values.modelsVitaminC(), values.vitaminC(), NutrientPalette.VITAMIN_C, showUnanalysed));
            addIf(tooltip, micro("vitamin_a", values.modelsVitaminA(), values.vitaminA(), NutrientPalette.VITAMIN_A, showUnanalysed));
            addIf(tooltip, micro("vitamin_d", values.modelsVitaminD(), values.vitaminD(), NutrientPalette.VITAMIN_D, showUnanalysed));
            addIf(tooltip, micro("vitamin_e", values.modelsVitaminE(), values.vitaminE(), NutrientPalette.VITAMIN_E, showUnanalysed));
            addIf(tooltip, micro("magnesium", values.modelsMagnesium(), values.magnesium(), NutrientPalette.MAGNESIUM, showUnanalysed));
            addIf(tooltip, micro("potassium", values.modelsPotassium(), values.potassium(), NutrientPalette.POTASSIUM, showUnanalysed));
            addIf(tooltip, micro("calcium", values.modelsCalcium(), values.calcium(), NutrientPalette.CALCIUM, showUnanalysed));
            addIf(tooltip, micro("phosphorus", values.modelsPhosphorus(), values.phosphorus(), NutrientPalette.PHOSPHORUS, showUnanalysed));
            addIf(tooltip, micro("zinc", values.modelsZinc(), values.zinc(), NutrientPalette.ZINC, showUnanalysed));
            addIf(tooltip, micro("iodine", values.modelsIodine(), values.iodine(), NutrientPalette.IODINE, showUnanalysed));
        }
    }

    private static Component macro(String name, double value, int colour, boolean showUnanalysed) {
        if (Double.isNaN(value)) return showUnanalysed ? notAnalysed(name) : null;
        // One decimal in grams: the difference between 12g and 13g of protein is below the
        // noise of a serving, and two decimals implies a precision the table does not have.
        return line("nutrient." + name, String.format("%.1f g", value), colour);
    }

    private static Component micro(String name, boolean modelled, double value, int colour,
                                  boolean showUnanalysed) {
        if (!modelled) return showUnanalysed ? notAnalysed(name) : null;
        // Three decimals in milligrams: folate runs to 0.0002 mg, so a fixed two places would
        // print every folate-rich food as 0.00.
        return line("nutrient." + name, String.format("%.3f mg", value), colour);
    }

    /**
     * The dietary-fibre line, which carries one state the others do not: a figure may be
     * <em>estimated</em> from the food's category rather than measured (D-032). A category average
     * is a guess, so — per D-026 — it is prefixed with ≈ and drawn in the same grey as an
     * unmodelled nutrient; crediting it silently into the intake average while rendering it like a
     * measurement is the exact failure the mark exists to prevent.
     */
    private static Component fibre(NutritionValues.Values values, boolean showUnanalysed) {
        if (!values.modelsFiber()) return showUnanalysed ? notAnalysed("fiber") : null;
        String grams = String.format("%.1f g", values.fiberGrams());
        if (values.fiberEstimated()) return line("nutrient.fiber", "≈" + grams, NutrientPalette.NOT_MODELLED);
        return line("nutrient.fiber", grams, NutrientPalette.FIBRE);
    }

    /** Omission is the default; a null line must not reach the tooltip as a blank entry. */
    private static void addIf(List<Component> tooltip, Component line) {
        if (line != null) tooltip.add(line);
    }

    private static Component line(String key, String amount, int colour) {
        return Component.translatable(key + ".amount", amount)
                .withStyle(style -> style.withColor(colour));
    }

    private static Component notAnalysed(String name) {
        return Component.translatable("nutrient." + name + ".not_analysed")
                .withStyle(ChatFormatting.DARK_GRAY);
    }

    /** True when at least one nutrient of any kind has data. */
    public static boolean isFood(Item item) {
        return NutritionValues.lookup(item).knowsAnything();
    }
}
