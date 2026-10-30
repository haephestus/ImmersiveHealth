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
    /** Suppresses retroviral replication. Reserved for the HIV family — lamivudine maps here,
     * and no disease in the registry lists it yet (HIV itself is not modelled), so the
     * antiretroviral pipeline cannot be diverted onto influenza, where ribavirin is the
     * necessary medicine instead. */
    ANTIRETROVIRAL,
    /** Kills parasites. The answer to {@link Cause#PARASITIC}. */
    ANTIPARASITIC,
    /** Replaces the store whose absence <em>is</em> the disease. The answer to nutritional deficiency. */
    NUTRITIONAL,
    /**
     * Removes a discrete physical problem — a foreign body, or a growth.
     *
     * <p>The answer to a wound with something left inside it and to a {@link Cause#NEOPLASTIC}
     * tumour. Deliberately <em>not</em> the answer to a dislocation: a bone out of joint is reduced
     * by immobilization (the splint), not excised, so {@code BoneDislocation} leaves this out of its
     * {@code treatableBy()}. No cause currently cures through this class — it is declared so the
     * foreign-body and oncology slices have a name, exactly as {@link #ANTISEPTIC} is declared with
     * no cause listing it.
     */
    SURGICAL,
    /**
     * Cleans and protects a wound before or instead of a systemic antibiotic.
     *
     * <p><b>Topical, and not a cause's cure class.</b> No cause lists it: an antiseptic is not
     * administered as a course the way an antibiotic is, but wiped on a wound. It reaches the
     * model through {@link DiseaseEngine#prevent} — removing an incubating wound infection on the
     * region it was applied to — never through {@code treat}. The class name is kept so the
     * concept has an identity, exactly as {@link #SYMPTOMATIC} is kept though no cause cures on it.
     */
    ANTISEPTIC,
    /** Binds or clears absorbed ionising dose. The answer to radiation sickness. */
    RADIOPROTECTANT,
    /**
     * A biological derived from the pathogen itself — an antiserum or antidote.
     *
     * <p>The answer to an infection whose cause is characterised but whose drug chemistry is
     * not, or that no synthetic drug reaches: the only substance that works is one made from
     * the pathogen. Deliberately not the answer to {@link #ANTIVIRAL} — a synthetic antiviral
     * stalls replication, it does not neutralise an uncharacterised agent, so zombification
     * lists this class and none other. No {@code Cause} lists it by default, because a cause is
     * shared by diseases with different answer shapes; the disease itself declares it.
     */
    ANTIDOTE,
    /**
     * Treats the presentation, not the cause. Deliberately in the set so a symptom-relief path
     * has a name, but no cause maps to it as a cure: easing a fever does not shorten influenza.
     */
    SYMPTOMATIC
}
