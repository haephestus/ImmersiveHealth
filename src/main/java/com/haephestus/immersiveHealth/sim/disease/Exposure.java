package com.haephestus.immersiveHealth.sim.disease;

import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.WoundType;

/**
 * One event that could seed a disease: the water that was drunk, the wound that was opened, the
 * pathogen that was contacted.
 *
 * <p>This is the input to {@link DiseaseEngine#expose}. A disease is not "caught" by a check
 * buried in its own class; the game layer translates a real event into this vocabulary once, and
 * every disease decides for itself whether the exposure is one it can take hold from. That is
 * what makes adding a disease purely additive: it implements {@link
 * SeededDisease#accepts(Exposure)} and the wiring already routes everything through here.
 *
 * <p>A {@code record} because it is a pure value with no identity; two identical exposures are
 * the same exposure. {@code magnitude} and {@code contamination} are both 0..1 so that callers
 * cannot disagree about scale — the caller decides how severe a fall was in its own units and
 * normalises before constructing this.
 */
public record Exposure(Kind kind,
                       double magnitude,
                       BodyRegion region,
                       Set<WoundType> wounds,
                       double contamination) {

    /** The kinds of real event that can seed a disease. */
    public enum Kind {
        /** A wound was opened on a region: a hit, a fall, a cut. Carries {@link #wounds}. */
        WOUND,
        /** Contaminated water was drunk. */
        CONTAMINATED_DRINK,
        /** Airborne or surface contact with a pathogen, e.g. a sick mob or a crowded interior. */
        PATHOGEN_CONTACT,
        /**
         * An infection committed by an external disease system (ImmersiveZombies via Core's
         * infection packet): the pathogen was already handed over, not merely contacted. This is
         * not a roll candidate — the external system already rolled; the seeding here is a
         * registration of a result, which is why {@link #magnitude} is always 1 and only the
         * pathogen-seeding diseases accept it. {@link Kind#PATHOGEN_CONTACT} remains strictly
         * environmental: a sick mob in the same room does not seed an external-packet disease.
         */
        PATHOGEN_SEED,
        /** Contact with a parasite or its vector. */
        PARASITE_CONTACT,
        /** Absorbed ionising dose crossed a threshold. */
        RADIATION,
        /** Pure psychological stress, e.g. a near-death event. Reserved for the PTSD slice. */
        DISTRESS
    }

    public Exposure {
        magnitude = clamp01(magnitude);
        contamination = clamp01(contamination);
        wounds = wounds == null ? Set.of() : Set.copyOf(wounds);
    }

    /** A wound exposure with no contamination — a clean cut. */
    public static Exposure wound(BodyRegion region, Set<WoundType> wounds, double magnitude) {
        return new Exposure(Kind.WOUND, magnitude, region, wounds, 0.0);
    }

    /** A wound exposure with contamination, for a dirty cut or a bite. */
    public static Exposure contaminatedWound(BodyRegion region, Set<WoundType> wounds,
                                             double magnitude, double contamination) {
        return new Exposure(Kind.WOUND, magnitude, region, wounds, contamination);
    }

    /**
     * An infection already committed by an external system: full magnitude, no region, no
     * contamination. The commit means the seeding roll has already happened — the exposure's
     * job here is only to carry "this is a foreign pathogen packet" into the registry walk.
     */
    public static Exposure pathogenSeed() {
        return new Exposure(Kind.PATHOGEN_SEED, 1.0, null, Set.of(), 0.0);
    }

    /**
     * Water that was drunk. There is no region: a water-borne disease is systemic from the first
     * sip, which is why {@link SeededDisease#regionOf} can leave this exposure's {@code null}
     * region in place and the case still presents body-wide.
     *
     * <p>{@code contamination} is how dirty the water was — {@code 1 - purity} for a measured
     * drink, or {@code 1.0} for raw open water. A disease scales its seed chance by it, so the
     * caller's one honesty about the source (how clean it was) is enough to make a pond riskier
     * than a half-purified canteen without the disease ever knowing what was drunk.
     */
    public static Exposure contaminatedDrink(double magnitude, double contamination) {
        return new Exposure(Kind.CONTAMINATED_DRINK, magnitude, null, Set.of(), contamination);
    }

    public boolean hasWound(WoundType type) {
        return this.wounds.contains(type);
    }

    /** True if any wound in this exposure actually breaks the skin. */
    public boolean opensSkin() {
        for (WoundType w : this.wounds) {
            if (w.isExternalBleeder()) {
                return true;
            }
        }
        return false;
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }
}
