package com.haephestus.immersiveHealth.sim.disease;

/**
 * The vocabulary of ways a disease can be treated.
 *
 * <p>This is the counterpart to {@link Cause}: a cause names <em>why</em> a body is ill, and a
 * treatment class names <em>what kind of thing</em> fixes that kind of cause. A disease declares
 * the classes it responds to (usually inherited from its cause), and a treatment does nothing to
 * a disease whose set does not contain its class. That mis-match is the point, not an error: an
 * antibiotic given for influenza must be a no-op, because the whole reason influenza is viral is
 * so that it cannot be cured by the same pill as a wound infection.
 *
 * <p>Classes, not items. Which concrete item is an antibiotic is content-layer (and datapack)
 * business; this enum only says that "an antibiotic" is the shape of answer to a bacterial cause.
 */
public enum TreatmentClass {
    /** Kills or stalls bacteria. The answer to {@link Cause#BACTERIAL}. */
    ANTIBIOTIC,
    /** Stalls viral replication. The answer to {@link Cause#VIRAL}. */
    ANTIVIRAL,
    /** Kills parasites. The answer to {@link Cause#PARASITIC}. */
    ANTIPARASITIC,
    /** Replaces the store whose absence <em>is</em> the disease. The answer to nutritional deficiency. */
    NUTRITIONAL,
    /** Fixes the mechanical defect directly. The answer to a dislocation or a foreign body. */
    SURGICAL,
    /** Cleans and protects a wound before or instead of a systemic antibiotic. */
    ANTISEPTIC,
    /** Binds or clears absorbed ionising dose. The answer to radiation sickness. */
    RADIOPROTECTANT,
    /**
     * Treats the presentation, not the cause. Deliberately in the set so a symptom-relief path
     * has a name, but no cause maps to it as a cure: easing a fever does not shorten influenza.
     */
    SYMPTOMATIC
}
