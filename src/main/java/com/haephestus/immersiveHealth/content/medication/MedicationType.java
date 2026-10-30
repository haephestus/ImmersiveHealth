package com.haephestus.immersiveHealth.content.medication;

import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;

/**
 * Every medication (active substance) in the mod.
 * <p>
 * Naming mirrors real-world INN / common names. Colours are ARGB ints used for
 * runtime tinting of the geo models (bottle, oral, inject, einject, powder, tubes).
 * Categories group medications for UI filtering and recipe logic.
 */
public enum MedicationType {

    // =========================================================================
    // ANTIBIOTICS / ANTI-INFECTIVES
    // =========================================================================
    BROAD_SPECTRUM_ANTIBIOTIC("Broad-Spectrum Antibiotic", 0xFF00CC66, Category.ANTIBIOTIC),
    RIBAVIRIN("Ribavirin", 0xFF00AA88, Category.ANTIVIRAL),
    LAMIVUDINE("Lamivudine", 0xFF0088AA, Category.ANTIVIRAL),
    FESTER_BLOCKER("Fester Blocker", 0xFF8800CC, Category.ANTIVIRAL),
    ZOMBICIDE_ANTISERUM("Zombicide Antiserum", 0xFFB98336, Category.VACCINE),
    METRONIDAZOLE("Metronidazole", 0xFFF4A7B9, Category.ANTIPARASITIC),

    // =========================================================================
    // ANALGESICS / PAIN / FEVER
    // =========================================================================
    IBUPROFEN("Ibuprofen", 0xFFCC3333, Category.ANALGESIC),
    PARACETAMOL("Paracetamol / Acetaminophen", 0xFFDD5555, Category.ANALGESIC),
    ASPIRIN("Aspirin", 0xFFEE7777, Category.ANALGESIC),
    NAPROXEN("Naproxen", 0xFFBB4444, Category.ANALGESIC),
    MORPHINE("Morphine", 0xFF880000, Category.OPIOID),
    CODEINE("Codeine", 0xFF993333, Category.OPIOID),
    TRAMADOL("Tramadol", 0xFFAA5555, Category.OPIOID),

    // =========================================================================
    // ANTITUSSIVES / COLD SYMPTOMS
    // =========================================================================
    DEXTROMETHORPHAN("Dextromethorphan", 0xFFCC8800, Category.ANTITUSSIVE),
    GUAIFENESIN("Guaifenesin", 0xFF88CC44, Category.MUCOLYTIC),
    PSEUDOEPHEDRINE("Pseudoephedrine", 0xFF8888CC, Category.DECONGESTANT),

    // =========================================================================
    // ADRENERGIC / EMERGENCY
    // =========================================================================
    ADRENALINE("Adrenaline / Epinephrine", 0xFFEEEE00, Category.EMERGENCY),
    NOREPINEPHRINE("Norepinephrine", 0xFFDDDD00, Category.EMERGENCY),
    ATROPINE("Atropine", 0xFFCCCC00, Category.EMERGENCY),

    // =========================================================================
    // SEDATIVES / ANXIOLYTICS / SLEEP
    // =========================================================================
    DIAZEPAM("Diazepam", 0xFF8844CC, Category.SEDATIVE),
    LORAZEPAM("Lorazepam", 0xFF9955DD, Category.SEDATIVE),
    MIDAZOLAM("Midazolam", 0xFFAA66EE, Category.SEDATIVE),
    ZOLPIDEM("Zolpidem", 0xFFBB77FF, Category.SEDATIVE),
    NEROUS_SEDATIVE("Nerous Sedative", 0xFF8800CC, Category.SEDATIVE),
    PNEROUS_SEDATIVE("Pnerous Sedative", 0xFF6600AA, Category.SEDATIVE),

    // =========================================================================
    // CNS MODULATORS / NEURO
    // =========================================================================
    MAO_B_INHIBITOR("MAO-B Inhibitor", 0xFFCC44CC, Category.CNS_MODULATOR),
    TARGET_AGENT("Target Agent", 0xFF4466FF, Category.CNS_MODULATOR),
    LEVODOPA("Levodopa", 0xFF8888FF, Category.CNS_MODULATOR),
    CARBIDOPA("Carbidopa", 0xFF9999FF, Category.CNS_MODULATOR),

    // =========================================================================
    // COLD / FLU / SYMPTOM RELIEF
    // =========================================================================
    COLDRESIST("Coldresist", 0xFF4488FF, Category.COLD_RELIEF),
    REFRESHING_CANDY("Refreshing Candy", 0xFFCC88FF, Category.COLD_RELIEF),
    THROAT_LOZENGE("Throat Lozenge", 0xFF88CCFF, Category.COLD_RELIEF),

    // =========================================================================
    // RADIATION / SPECIAL
    // =========================================================================
    RADIATION_TREATMENT("Radiation Treatment (Prussian Blue)", 0xFFCC8800, Category.RADIATION),
    POTASSIUM_IODIDE("Potassium Iodide", 0xFF88AA00, Category.RADIATION),
    DTPA("DTPA (Chelation)", 0xFF66CC88, Category.RADIATION),

    // =========================================================================
    // VITAMINS (13 essential)
    // =========================================================================
    VITAMIN_A("Vitamin A (Retinol)", 0xFFFFAA00, Category.VITAMIN),
    VITAMIN_B1("Thiamine (B1)", 0xFFFFCC00, Category.VITAMIN),
    VITAMIN_B2("Riboflavin (B2)", 0xFFFFDD00, Category.VITAMIN),
    VITAMIN_B3("Niacin (B3)", 0xFFFFEE00, Category.VITAMIN),
    VITAMIN_B5("Pantothenic Acid (B5)", 0xFFFFAA55, Category.VITAMIN),
    VITAMIN_B6("Pyridoxine (B6)", 0xFFFFBB55, Category.VITAMIN),
    VITAMIN_B7("Biotin (B7)", 0xFFFFCC55, Category.VITAMIN),
    VITAMIN_B9("Folate (B9)", 0xFFFFDD55, Category.VITAMIN),
    VITAMIN_B12("Cobalamin (B12)", 0xFFFFEE55, Category.VITAMIN),
    VITAMIN_C("Vitamin C (Ascorbic Acid)", 0xFF88FF44, Category.VITAMIN),
    VITAMIN_D("Vitamin D3 (Cholecalciferol)", 0xFFCCFF44, Category.VITAMIN),
    VITAMIN_E("Vitamin E (Tocopherol)", 0xFFEEFF44, Category.VITAMIN),
    VITAMIN_K("Vitamin K2 (Menaquinone)", 0xFF88DD44, Category.VITAMIN),

    // =========================================================================
    // MINERALS (essential + trace)
    // =========================================================================
    CALCIUM("Calcium (Carbonate/Citrate)", 0xFFDDDDDD, Category.MINERAL),
    IRON("Iron (Ferrous Sulfate/Gluconate)", 0xFF886644, Category.MINERAL),
    MAGNESIUM("Magnesium (Glycinate/Citrate)", 0xFFBBBBBB, Category.MINERAL),
    ZINC("Zinc (Picolinate/Gluconate)", 0xFF999999, Category.MINERAL),
    POTASSIUM("Potassium (Chloride/Citrate)", 0xFFEEEEEE, Category.MINERAL),
    PHOSPHORUS("Phosphorus", 0xFFCCCCCC, Category.MINERAL),
    COPPER("Copper", 0xFFBB8866, Category.MINERAL),
    SELENIUM("Selenium", 0xFF888888, Category.MINERAL),
    CHROMIUM("Chromium", 0xFF777777, Category.MINERAL),
    MANGANESE("Manganese", 0xFF666666, Category.MINERAL),
    MOLYBDENUM("Molybdenum", 0xFF555555, Category.MINERAL),
    IODINE("Iodine (Potassium Iodide)", 0xFF884488, Category.MINERAL),
    BORON("Boron", 0xFF444444, Category.MINERAL),
    SILICON("Silicon", 0xFF333333, Category.MINERAL),
    VANADIUM("Vanadium", 0xFF222222, Category.MINERAL),

    // =========================================================================
    // COMPOUND SUPPLEMENTS
    // =========================================================================
    MULTIVITAMIN("Multivitamin (13 Vitamins)", 0xFFFFFFFF, Category.MULTIVITAMIN),
    MULTIMINERAL("Multimineral (Major + Trace)", 0xFFEEEEEE, Category.MULTIMINERAL),
    MULTIVITAMIN_MINERAL("Multivitamin + Mineral (Complete)", 0xFFDDDDDD, Category.MULTIVITAMIN_MINERAL),
    B_COMPLEX("B-Complex (All B Vitamins)", 0xFFFFEE44, Category.MULTIVITAMIN),
    ANTIOXIDANT_COMPLEX("Antioxidant Complex (C, E, Se, Zn)", 0xFF88FF88, Category.MULTIVITAMIN),
    ELECTROLYTE_BALANCE("Electrolyte Balance (Na, K, Mg, Ca)", 0xFF44FFFF, Category.MINERAL),
    BONE_HEALTH("Bone Health (Ca, D3, K2, Mg)", 0xFFCCDDFF, Category.MULTIVITAMIN_MINERAL),
    IMMUNE_SUPPORT("Immune Support (C, D, Zn, Se)", 0xFF88FFCC, Category.MULTIVITAMIN_MINERAL),
    ENERGY_METABOLISM("Energy Metabolism (B-Complex, Fe, Mg)", 0xFFFFAA88, Category.MULTIVITAMIN);

    public enum Category {
        ANTIBIOTIC, ANTIVIRAL, ANALGESIC, ANTITUSSIVE, MUCOLYTIC, DECONGESTANT,
        OPIOID, EMERGENCY, SEDATIVE, CNS_MODULATOR, COLD_RELIEF, RADIATION,
        VITAMIN, MINERAL, MULTIVITAMIN, MULTIMINERAL, MULTIVITAMIN_MINERAL,
        /**
         * A biological prepared from or against a specific pathogen — the {@link
         * TreatmentClass#ANTIDOTE} arm. Deliberately not "ANTIVIRAL": zombification is caused
         * by a virus too, but the serum's identity is the pathogen it was derived from, not
         * the synthetic-stall class an antiviral delivers.
         */
         VACCINE,
         ANTIPARASITIC
    }

    private final String displayName;
    private final int colour;
    private final Category category;

    MedicationType(String name, int colour, Category cat) {
        this.displayName = name;
        this.colour = colour;
        this.category = cat;
    }

    public String getDisplayName() { return displayName; }
    public int getColour() { return colour; }
    public Category getCategory() { return category; }

    /** All medications that are supplements (vitamins/minerals/compounds). */
    public boolean isSupplement() {
        return category == Category.VITAMIN || category == Category.MINERAL
                || category == Category.MULTIVITAMIN || category == Category.MULTIMINERAL
                || category == Category.MULTIVITAMIN_MINERAL;
    }

    /** All medications that are drugs (therapeutic, not nutritional). */
    public boolean isDrug() {
        return !isSupplement();
    }

    /**
     * The {@link TreatmentClass} this substance delivers when a dose is taken.
     *
     * <p>This is the content-side half of the treatment taxonomy: {@code TreatmentClass} says what
     * <em>kind</em> of answer a disease needs, and this says which substance <em>is</em> that
     * answer. It is keyed off {@link Category} rather than declared per-substance because the
     * category already groups substances by what they do, and the two would drift if the mapping
     * were written twice.
     *
     * <p>Several categories map to {@link TreatmentClass#SYMPTOMATIC}: they ease the presentation
     * and do not shorten the illness. That is by design — no {@code Cause} lists {@code SYMPTOMATIC}
     * as a cure, so those substances are honest no-ops against every disease in the registry
     * rather than a wrong cure.
     */
    public TreatmentClass treatmentClass() {
        return switch (category) {
            case ANTIBIOTIC -> TreatmentClass.ANTIBIOTIC;
            case ANTIVIRAL -> TreatmentClass.ANTIVIRAL;
            case VACCINE -> TreatmentClass.ANTIDOTE;
            case ANTIPARASITIC -> TreatmentClass.ANTIPARASITIC;
            case RADIATION -> TreatmentClass.RADIOPROTECTANT;
            case VITAMIN, MINERAL, MULTIVITAMIN, MULTIMINERAL, MULTIVITAMIN_MINERAL ->
                    TreatmentClass.NUTRITIONAL;
            case ANALGESIC, OPIOID, ANTITUSSIVE, MUCOLYTIC, DECONGESTANT,
                 EMERGENCY, SEDATIVE, CNS_MODULATOR, COLD_RELIEF -> TreatmentClass.SYMPTOMATIC;
        };
    }
}