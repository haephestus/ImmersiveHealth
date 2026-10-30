package com.haephestus.immersiveHealth.sim.disease;

import java.util.Set;

/**
 * Why a body is ill, at the level that decides how it is treated.
 *
 * <p>The whole disease model is built on this one axis. Before it, "disease" was a flat list of
 * named conditions, so nothing could be said about two of them at once: a wound infection and
 * influenza shared a symptom (you feel awful) but shared nothing a machine could reason about,
 * and the anaemia on the examination panel had no relationship to the cold the player caught.
 * A cause is the shared middle: several diseases per cause, each cause treated one way, and
 * several diseases across causes sharing one syndrome.
 *
 * <p>Every cause except {@link #NUTRITIONAL} is a <em>seeded</em> disease model — it arrives
 * from an exposure and then runs its course. Nutrition is the odd one out because it is not
 * caught: its diseases are <em>derived</em> every tick from the body's stores, and cannot be
 * "cured" except by refilling the store. That is why the framework has the two base classes
 * {@link SeededDisease} and {@link DeficiencyDisease} rather than one.
 *
 * <p>The enum carries the full taxonomy even though the first slice implements one exemplar per
 * cause. {@link #PARASITIC}, {@link #NEOPLASTIC} and {@link #ENVIRONMENTAL} are declared so that
 * the marker set (which already has parasite, cancer and radiation readouts) has a cause to hang
 * off later; they have no disease subclass yet and that is a completeness gap, not a design one.
 */
public enum Cause {
    /** Missing a nutrient the body cannot make. Derived from the stores, not caught. */
    NUTRITIONAL(Set.of(TreatmentClass.NUTRITIONAL)),
    /**
     * A bacterial infection. Caught, classically through a dirty wound or water.
     *
     * <p>Only the antibiotic cures it. An {@link TreatmentClass#ANTISEPTIC} is not in this set:
     * it is topical and preventive, applied to a wound rather than swallowed, and reaches the
     * model through {@link DiseaseEngine#prevent} rather than {@code treat}. Listing it here once
     * let a smear on a cut clear cholera and dysentery too — the class-wide cure the model must
     * not have.
     */
    BACTERIAL(Set.of(TreatmentClass.ANTIBIOTIC)),
    /** A viral infection. Caught, classically by contact. Antibiotics must not touch it. */
    VIRAL(Set.of(TreatmentClass.ANTIVIRAL)),
    /** Mechanical injury: a cut, a fracture, a dislocation, a burn. Immediate, not incubation. */
    TRAUMATIC(Set.of(TreatmentClass.SURGICAL)),
    /** A metazoan parasite. A carrier state as much as a disease. */
    PARASITIC(Set.of(TreatmentClass.ANTIPARASITIC)),
    /** Uncontrolled cell growth. Surfaces later; not yet modelled. */
    NEOPLASTIC(Set.of(TreatmentClass.SURGICAL)),
    /** Ionising dose, cold, or other environmental insult. Not yet modelled. */
    ENVIRONMENTAL(Set.of(TreatmentClass.RADIOPROTECTANT));

    private final Set<TreatmentClass> treatments;

    Cause(Set<TreatmentClass> treatments) {
        this.treatments = treatments;
    }

    /**
     * The treatment classes that are a real answer to this cause.
     *
     * <p>A disease inherits this set unless it overrides {@link Disease#treatableBy()}. The set
     * is the reason a wrong-class treatment is a no-op: {@link Disease#responseTo} only returns
     * anything for a class in here.
     */
    public Set<TreatmentClass> treatments() {
        return this.treatments;
    }
}
