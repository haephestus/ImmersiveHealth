package com.haephestus.immersiveHealth.client.screens;

import com.haephestus.immersiveHealth.sim.BloodPanel;
import com.haephestus.immersiveHealth.sim.disease.Syndrome;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Everything the Blood Test screen decides to draw, ported 1:1 from Health &amp; Disease 1.4.2's
 * {@code ScanScreen} and the ~40 {@code *Procedure} classes it calls.
 *
 * <p><b>The original does not display measured numbers.</b> Each of the 12 readout cells shows ONE
 * fixed 5x8 digit sprite chosen by a state test ("normal" digit, or a "low"/"high"/abnormal digit).
 * So "NEUT 3" means "neutrophils normal", and "NEUT 5" means "septicemia or tetanus". Nothing is
 * counted. That is why {@code Biomarkers.asDisplayOrder()} cannot reproduce it: the digits are
 * constants per state, not values.
 *
 * <p>Inputs are the original's own: the blood-sample ItemStack in slot 0 and the double-valued
 * NBT keys on it ("Septicemia", "Cancer", ...). If this port stores disease state somewhere else,
 * replace {@link #flag(String)} and nothing else needs to change.
 *
 * <p>Cell index = row * 2 + column. Rows: NEUT/LYMP, DSPR/LIQU, CBC/CER, BAFO/HORM, IGG/IGD,
 * FOMA/PARA.
 */
public final class ScanReading {

    /**
     * The vitamin rows the HORM "Vitamin" LED aggregates. Named explicitly so a mineral row
     * can never light a vitamin LED — see the note at the read.
     */
    private static final java.util.Set<String> VITAMIN_READ_KEYS = java.util.Set.of(
            "panel.immersivehealth.micro.folate",
            "panel.immersivehealth.micro.b12",
            "panel.immersivehealth.micro.thiamin",
            "panel.immersivehealth.micro.vitamin_c",
            "panel.immersivehealth.micro.vitamin_a",
            "panel.immersivehealth.micro.vitamin_d",
            "panel.immersivehealth.micro.vitamin_e");

    /**
     * The mineral rows the "Inorganicsalt" LED aggregates — iron plus the six that graduated in
     * D-042. Same keyed-read discipline as {@link #VITAMIN_READ_KEYS}, in the other direction:
     * a future vitamin row can never light the mineral LED.
     */
    private static final java.util.Set<String> MINERAL_READ_KEYS = java.util.Set.of(
            "panel.immersivehealth.micro.iron",
            "panel.immersivehealth.micro.magnesium",
            "panel.immersivehealth.micro.potassium",
            "panel.immersivehealth.micro.calcium",
            "panel.immersivehealth.micro.phosphorus",
            "panel.immersivehealth.micro.zinc",
            "panel.immersivehealth.micro.iodine");

    private final CompoundTag tag;
    /** Original {@code getAmount(slot 0) == 1}: gates every "normal" digit. */
    private final boolean present;
    /** Original {@code TestProcedure}: slot 0 holds the blood-samples item. */
    public final boolean isBloodSample;

    public ScanReading() {
        this(null);
    }

    public ScanReading(BloodPanel panel) {
        this.present = panel != null;
        this.isBloodSample = panel != null;
        this.tag = new CompoundTag();
        if (panel != null) {
            // Map macronutrients
            if (panel.macronutrients().size() >= 3) {
                var p = panel.macronutrients().get(0);
                var c = panel.macronutrients().get(1);
                var f = panel.macronutrients().get(2);
                if (p.deficiency() > 0.5) tag.putDouble("Protein", 10.0);
                else if (p.deficiency() > 0.0) tag.putDouble("Protein", 1.0);

                if (c.deficiency() > 0.5) tag.putDouble("Saccharides", 10.0);
                else if (c.deficiency() > 0.0) tag.putDouble("Saccharides", 1.0);

                if (f.deficiency() > 0.5) tag.putDouble("Fatsandoil", 10.0);
                else if (f.deficiency() > 0.0) tag.putDouble("Fatsandoil", 1.0);
            }

            // Map micronutrients.
            //
            // Read by translation key, not by list index. The micronutrient list grows as
            // nutrients graduate (D-039), and this read used to be positional: index 0 was iron
            // and indices 1-3 the three vitamins, so appending vitamin C would have moved the
            // "Vitamin" LED onto whatever unknown thing landed at index 4. Keyed reads are stable
            // under growth, and two explicit key sets split the LEDs: vitamin rows feed "Vitamin",
            // mineral rows feed "Inorganicsalt" — a row can never light the wrong LED.
            double maxMinDef = panel.micronutrients().stream()
                    .filter(r -> MINERAL_READ_KEYS.contains(r.translationKey()))
                    .mapToDouble(BloodPanel.Row::deficiency)
                    .max().orElse(0.0);
            if (maxMinDef > 0.5) tag.putDouble("Inorganicsalt", 10.0);
            else if (maxMinDef > 0.0) tag.putDouble("Inorganicsalt", 1.0);

            double maxVitDef = panel.micronutrients().stream()
                    .filter(r -> VITAMIN_READ_KEYS.contains(r.translationKey()))
                    .mapToDouble(BloodPanel.Row::deficiency)
                    .max().orElse(0.0);
            if (maxVitDef > 0.5) tag.putDouble("Vitamin", 10.0);
            else if (maxVitDef > 0.0) tag.putDouble("Vitamin", 1.0);

            if (panel.starving()) {
                tag.putDouble("Moisturecontent", 10.0);
            }

            // Disease flags come from the body's own syndromes, frozen onto the sample. The old
            // atrophy -> Benigntumor and terminal -> respiratory placeholders are gone: they
            // asserted diagnoses (a tumour, a chest infection) the model never made, which is the
            // plausible lie the examination table must not tell. A starving body still reads
            // through Moisturecontent and the macro/micro rows.
            //
            // Sepsis and a dislocated joint are single-state flags in the original readout (any
            // positive value lights them), so they map to 1.0. Respiratory illness is graded
            // 1/2/3 across severity because the original's level2()/level3() gauge and IGG cell
            // key off those exact thresholds.
            if (syndromeSeverity(panel, Syndromes.SEPSIS) > 0) {
                tag.putDouble("Septicemia", 1.0);
            }

            double respiratory = syndromeSeverity(panel, Syndromes.RESPIRATORY);
            if (respiratory >= 2.0 / 3.0) {
                tag.putDouble("Infectionoftheupperrespiratorytract", 3.0);
            } else if (respiratory >= 1.0 / 3.0) {
                tag.putDouble("Infectionoftheupperrespiratorytract", 2.0);
            } else if (respiratory > 0) {
                tag.putDouble("Infectionoftheupperrespiratorytract", 1.0);
            }

            if (syndromeSeverity(panel, Syndromes.MUSCULOSKELETAL) > 0) {
                tag.putDouble("Bonedislocation", 1.0);
            }
        }
    }

    /** The aggregated severity of a syndrome on this panel, or 0 when it is not presenting. */
    private static double syndromeSeverity(BloodPanel panel, Syndrome syndrome) {
        Double severity = panel.syndromes().get(syndrome.id());
        return severity == null ? 0.0 : severity;
    }

    public ScanReading(ItemStack sample, Item bloodSampleItem) {
        this.present = sample != null && sample.getCount() == 1;
        this.isBloodSample = sample != null && sample.getItem() == bloodSampleItem;
        this.tag = sample != null && sample.hasTag() ? sample.getTag() : new CompoundTag();
    }

    public ScanReading(CompoundTag tag, boolean isBloodSample) {
        this.present = isBloodSample;
        this.isBloodSample = isBloodSample;
        this.tag = tag != null ? tag : new CompoundTag();
    }

    private double flag(String key) {
        return tag.getDouble(key); // 0.0 when absent, same as the original's getOrCreateTag
    }

    // ---- digits: sprite index 0-9 per cell; an array because the original can overlap two ----

    /** Digits to draw in each of the 12 cells (usually one, sometimes none, rarely two). */
    public int[][] digits() {
        double sept = flag("Septicemia"), tet = flag("Tetanus"), benign = flag("Benigntumor"),
                cancer = flag("Cancer"), inorg = flag("Inorganicsalt"), moist = flag("Moisturecontent"),
                sacch = flag("Saccharides"), protein = flag("Protein"), vit = flag("Vitamin"),
                fats = flag("Fatsandoil"), aids = flag("AIDS"), foreign = flag("Foreignbodyinfection"),
                resp = flag("Infectionoftheupperrespiratorytract"), ender = flag("Enderosion");

        int[][] d = new int[12][];

        // NEUT / LYMP
        d[0] = pick(present && sept == 0 && tet == 0, 3, sept == 1 || tet == 1, 5);
        d[1] = pick(present && resp == 0 && aids == 0, 3, resp > 0 || aids > 0, 6);

        // DSPR (low 2 / high 7 can both fire and overlap in the original) / LIQU
        d[2] = pick(present && sept == 0 && moist != 10 && sacch != 1 && sacch != 10
                        && inorg != 1 && inorg != 10 && moist != 1, 5,
                sept > 0 || moist == 10 || sacch == 1 || inorg == 1, 2,
                moist == 1 || sacch == 10 || inorg == 10, 7);
        d[3] = pick(present && moist != 1 && moist != 10 && fats != 1 && fats != 10, 5,
                moist == 1 || fats == 10, 3);

        // CBC / CER
        d[4] = pick(present && benign == 0, 0, benign > 0, 1);
        d[5] = pick(present && cancer == 0, 0, cancer > 0, 2);

        // BAFO / HORM
        d[6] = pick(present && benign == 0 && inorg != 1 && cancer == 0 && inorg != 10 && tet == 0, 9,
                benign > 0 || inorg == 1 || cancer > 0 || inorg == 10 || tet > 0, 6);
        d[7] = pick(present && aids == 0 && protein != 1 && protein != 10 && vit != 1 && vit != 10, 5,
                aids > 0 || protein == 1 || vit == 1, 4,
                protein == 10 || vit == 10, 8);

        // IGG / IGD. The original's IGD tests use an EMPTY NBT key (a MCreator placeholder), so IGD
        // is always "4" when a sample is present and its abnormal state can never trigger.
        d[8] = pick(present && resp == 0 && aids == 0 && foreign == 0, 2,
                resp > 0 || aids > 0 || foreign > 0, 5);
        d[9] = pick(present, 4);

        // FOMA / PARA. Original quirk: PARA "normal" has no sample-present check, so its 0 shows
        // even with an empty slot. Kept as-is.
        d[10] = pick(present && foreign == 0, 0, foreign > 0, 1);
        d[11] = pick(ender == 0, 0, ender > 0, 2);
        return d;
    }

    /** Varargs of (condition, digit) pairs; returns the digits whose condition holds. */
    private static int[] pick(Object... pairs) {
        int n = 0;
        for (int i = 0; i < pairs.length; i += 2) if ((Boolean) pairs[i]) n++;
        int[] out = new int[n];
        int k = 0;
        for (int i = 0; i < pairs.length; i += 2) if ((Boolean) pairs[i]) out[k++] = (Integer) pairs[i + 1];
        return out;
    }

    // ---- red vials: one per row, lit when either cell in that row is abnormal ----

    /** R1..R6. Vial n is red when the row's abnormal states fire. */
    public boolean vialRed(int row) {
        double sept = flag("Septicemia"), tet = flag("Tetanus"), benign = flag("Benigntumor"),
                cancer = flag("Cancer"), inorg = flag("Inorganicsalt"), moist = flag("Moisturecontent"),
                sacch = flag("Saccharides"), protein = flag("Protein"), vit = flag("Vitamin"),
                fats = flag("Fatsandoil"), aids = flag("AIDS"), foreign = flag("Foreignbodyinfection"),
                resp = flag("Infectionoftheupperrespiratorytract"), ender = flag("Enderosion");
        return switch (row) {
            case 0 -> sept == 1 || tet == 1 || resp > 0 || aids > 0;
            case 1 -> sept > 0 || moist == 10 || sacch == 1 || inorg == 1          // DSPR low
                    || moist == 1 || sacch == 10 || inorg == 10                    // DSPR high
                    || moist == 1 || fats == 10;                                   // LIQU
            case 2 -> benign > 0 || cancer > 0;
            case 3 -> benign > 0 || inorg == 1 || cancer > 0 || inorg == 10 || tet > 0   // BAFO
                    || aids > 0 || protein == 1 || vit == 1 || protein == 10 || vit == 10; // HORM
            case 4 -> resp > 0 || aids > 0 || foreign > 0;                         // IGG (IGD never fires)
            case 5 -> foreign > 0 || ender == 1;                                   // FOMA || PARA(==1)
            default -> false;
        };
    }

    // ---- body overlays ----

    public boolean lungs()   { return flag("Infectionoftheupperrespiratorytract") > 0; }
    public boolean rightArm(){ return flag("Septicemia") > 0 || flag("Tetanus") > 0; } // infectblood.png
    public boolean brain()   { return flag("Parkinson") > 0; }
    public boolean tumor()   { return flag("Benigntumor") > 0 || flag("Cancer") > 0; }
    public boolean leg()     { return flag("Bonedislocation") > 0; }                   // dalleg.png

    // ---- severity ticks on the left gauge (level2.png at three heights) ----

    /** Level 1 tick (lowest): any disease present. */
    public boolean level1() {
        return flag("Benigntumor") > 0 || flag("Foreignbodyinfection") > 0 || flag("AIDS") > 0
                || flag("Bonedislocation") > 0 || flag("Cancer") > 0 || flag("Enderosion") > 0
                || flag("Infectionoftheupperrespiratorytract") > 0;
    }
    public boolean level2() {
        return flag("Benigntumor") == 2 || flag("Foreignbodyinfection") == 2
                || flag("Infectionoftheupperrespiratorytract") > 1;
    }
    public boolean level3() { return flag("Infectionoftheupperrespiratorytract") > 2; }
}
