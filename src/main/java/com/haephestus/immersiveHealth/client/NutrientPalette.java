package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;

import java.util.Locale;

/**
 * The one colour vocabulary for nutrients, shared by the item tooltip and the blood panel.
 *
 * <p>Per D-028: macronutrients run warm, micronutrients cool, so the two families are
 * distinguishable without reading the label. Labels are always drawn as well — colour is
 * reinforcement, never the only signal. Keeping one table means the player learns the mapping
 * once and can read a food's tooltip using what the panel already told them.
 *
 * <p>Not a screen, not a renderer: constants and two lookups, so both surfaces can depend on it
 * without depending on each other.
 */
public final class NutrientPalette {

    private NutrientPalette() {}

    // ---- macronutrients: warm ------------------------------------------------------------

    public static final int PROTEIN = 0xFFD2691E;
    public static final int CARBOHYDRATE = 0xFFE0A030;
    public static final int FAT = 0xFFB8860B;

    /**
     * Dietary fibre — a bulk quantity, so it belongs with the macronutrients rather than the
     * trace minerals. Same value the blood panel's dietary-fibre row already draws, so a food's
     * tooltip and the panel agree on what fibre looks like. An <em>estimated</em> figure does not
     * use this colour: it takes {@link #NOT_MODELLED} grey, because a category guess must not
     * render identically to a measurement (D-032).
     */
    public static final int FIBRE = 0xFFA96E4B;

    // ---- micronutrients: cool ------------------------------------------------------------

    public static final int IRON = 0xFF7B4EA3;
    public static final int FOLATE = 0xFF3FA34D;
    public static final int B12 = 0xFF29B6F6;
    public static final int THIAMIN = 0xFF00838F;
    public static final int VITAMIN_C = 0xFFE8A040;
    public static final int VITAMIN_A = 0xFFE0703A;
    public static final int VITAMIN_D = 0xFF5C6BC0;
    public static final int VITAMIN_E = 0xFF9CCC65;
    public static final int MAGNESIUM = 0xFF8FBF7A;
    public static final int POTASSIUM = 0xFFC9A24B;
    public static final int CALCIUM = 0xFFCFCFCF;
    public static final int PHOSPHORUS = 0xFFB99BD6;
    public static final int ZINC = 0xFF7FA8C9;
    public static final int IODINE = 0xFF9C6FB0;

    // ---- states ---------------------------------------------------------------------------

    /**
     * An unmodelled nutrient. Grey, and deliberately not zero-coloured: per D-026 an unmodelled
     * nutrient is unknown, so it must not borrow the vocabulary of a measured absence.
     */
    public static final int NOT_MODELLED = 0xFF9E9E9E;

    /** Ionising radiation reads as an alarm, not as a nutrient, so it leaves the ramp. */
    public static final int RADIATION = 0xFFB00020;

    // ---- lookups --------------------------------------------------------------------------

    /** The colour for a modelled micronutrient. */
    public static int forMicronutrient(Micronutrients.Micronutrient m) {
        switch (m) {
            case IRON:      return IRON;
            case FOLATE:    return FOLATE;
            case B12:       return B12;
            case THIAMIN:   return THIAMIN;
            case VITAMIN_C: return VITAMIN_C;
            case VITAMIN_A: return VITAMIN_A;
            case VITAMIN_D: return VITAMIN_D;
            case VITAMIN_E: return VITAMIN_E;
            case MAGNESIUM:   return MAGNESIUM;
            case POTASSIUM:   return POTASSIUM;
            case CALCIUM:     return CALCIUM;
            case PHOSPHORUS:  return PHOSPHORUS;
            case ZINC:        return ZINC;
            case IODINE:      return IODINE;
            // Sodium has no micronutrient-page colour: it renders on the macro page with the
            // other bulk quantities, so asking the palette for it is a caller bug.
            default:        throw new IllegalArgumentException("no palette colour for " + m);
        }
    }

    /**
     * The colour for a translation key such as {@code nutrient.protein}.
     *
     * <p>Matches on the last dot-segment so callers can pass either the bare name or the full
     * key. An unrecognised key is a modelling gap rather than a crash, so it falls back to
     * {@link #NOT_MODELLED} — the same "we don't know" the value itself would carry.
     */
    public static int forTranslationKey(String key) {
        int dot = key.lastIndexOf('.');
        String name = (dot < 0 ? key : key.substring(dot + 1)).toLowerCase(Locale.ROOT);
        switch (name) {
            case "protein":      return PROTEIN;
            case "carbohydrate": return CARBOHYDRATE;
            case "fat":          return FAT;
            case "fiber":        return FIBRE;
            case "iron":         return IRON;
            case "folate":       return FOLATE;
            case "b12":          return B12;
            case "thiamin":      return THIAMIN;
            case "vitamin_c":    return VITAMIN_C;
            case "vitamin_a":    return VITAMIN_A;
            case "vitamin_d":    return VITAMIN_D;
            case "vitamin_e":    return VITAMIN_E;
            case "magnesium":    return MAGNESIUM;
            case "potassium":    return POTASSIUM;
            case "calcium":      return CALCIUM;
            case "phosphorus":   return PHOSPHORUS;
            case "zinc":         return ZINC;
            case "iodine":       return IODINE;
            default:             return NOT_MODELLED;
        }
    }
}