package com.haephestus.immersiveHealth.content.medication;

/**
 * Physical presentation forms for medications.
 * <p>
 * Each Form maps to a specific geo model (bottle, oral, inject, einject, powder, tubes)
 * and defines the interaction semantics (swallow, inject, drink, apply, etc.).
 */
public enum Form {
    // Solid oral forms - use powder geo (small, compact)
    TABLET("tablet", "Tablet", "powder"),
    CAPSULE("capsule", "Capsule", "powder"),

    // Liquid forms for injection - use inject/einject geo
    INJECTION("injection", "Injection", "inject"),
    HIGH_DOSE_INJECTION("high_dose_injection", "High-Dose Injection", "einject"),

    // Oral liquids - use oral geo
    ORAL_LIQUID("oral_liquid", "Oral Liquid", "oral"),

    // Topical/semi-solid - use tubes geo
    TUBE("tube", "Tube", "bottle"),

    // Bottles (can hold pills, powder, or liquid) - use bottle geo
    BOTTLE("bottle", "Bottle", "bottle"),
    TUB("tub", "Tub", "bottle"), // reuse bottle geo for tubs

    // Loose powder - use powder geo (refill/storage)
    POWDER("powder", "Powder", "powder"),

    // Pre-filled syringes - use inject geo
    SYRINGE("syringe", "Syringe", "inject");

    private final String id;
    private final String label;
    private final String geoName; // which geo model (bottle, oral, inject, einject, powder, tubes)

    Form(String id, String label, String geoName) {
        this.id = id;
        this.label = label;
        this.geoName = geoName;
    }

    public String getId() { return id; }
    public String getLabel() { return label; }

    public enum UseFlow {
        ORAL,
        INJECTION,
        TOPICAL
    }
    public String getGeoName() { return geoName; }

    public UseFlow useFlow() {
        switch (this) {
            case TABLET:
            case CAPSULE:
            case POWDER:
            case ORAL_LIQUID:
                return UseFlow.ORAL;
            case INJECTION:
            case HIGH_DOSE_INJECTION:
            case SYRINGE:
                return UseFlow.INJECTION;
            case TUBE:
            case TUB:
            case BOTTLE:
                return UseFlow.ORAL;
            default:
                return UseFlow.ORAL;
        }
    }

    /** Common forms for supplements (tablets, capsules, bottles, powder). */
    public static Form[] supplementForms() {
        return new Form[] { TABLET, CAPSULE, BOTTLE, POWDER };
    }

    /** Common forms for drugs that need rapid action (injections, oral liquids). */
    public static Form[] drugForms() {
        return new Form[] { INJECTION, HIGH_DOSE_INJECTION, ORAL_LIQUID, SYRINGE };
    }

    /** Forms that are consumed/destroyed on use (injections, syringes, oral liquids). */
    public boolean isConsumable() {
        return this == INJECTION || this == HIGH_DOSE_INJECTION
                || this == ORAL_LIQUID || this == SYRINGE;
    }

    /** Forms that can be refilled/reused (bottles, tubes, tubs). */
    public boolean isRefillable() {
        return this == BOTTLE || this == TUB || this == TUBE;
    }

    /** Forms suitable for topical application. */
    public boolean isTopical() {
        return this == TUBE || this == TUB;
    }
}