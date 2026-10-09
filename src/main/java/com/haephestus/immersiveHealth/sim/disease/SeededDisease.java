package com.haephestus.immersiveHealth.sim.disease;

import java.util.Optional;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;

/**
 * A disease a body catches from an exposure and then runs as a stored case.
 *
 * <p>Subclasses answer two questions: {@link #accepts(Exposure)} — is this kind of event even
 * potentially mine — and, when accepted, the seed chance and incubation. Everything after that
 * (how it presents, how it progresses, how it resolves) is the ordinary {@link Disease}
 * machinery, so a new infection is a small class and no engine change.
 *
 * <p>The seed chance is a chance against a caller-supplied roll, not internal randomness. The
 * engine takes the roll as an argument so a test can pin it to 0.0 or 1.0 and reason about
 * seeding deterministically, and the game can supply a real RNG.
 */
public abstract class SeededDisease extends Disease {

    protected SeededDisease(String id, Cause cause) {
        super(id, cause);
    }

    /** True if this disease can take hold from the given exposure at all. */
    public abstract boolean accepts(Exposure exposure);

    /**
     * Probability in 0..1 that an accepted exposure actually seeds the disease.
     *
     * <p>Defaults to the exposure's own magnitude: a worse event is more likely to take.
     */
    public double seedChance(Exposure exposure) {
        return exposure.magnitude();
    }

    /**
     * Ticks spent incubating before the disease presents, for a body with no resistance.
     *
     * <p>Zero means immediate. This is the disease's own number; {@link #incubationTicks} applies
     * the body's resistance to it, so a subclass only states how long the pathogen takes in the
     * worst case and never has to remember to read the host.
     */
    public int baseIncubationTicks(Exposure exposure) {
        return 0;
    }

    /**
     * The incubation actually served on this body: the base, stretched by resistance.
     *
     * <p>A healthy body takes up to 1.5x the base; a failing one as little as 0.5x. The modifier
     * is read once, when the exposure seeds the case, and the countdown then runs on its own —
     * "the body was weak when you caught it" is the model, not "the body's health is re-read every
     * tick". That is a deliberate simplification for this slice; a disease that should worsen or
     * resolve with a changing host overrides this method.
     */
    public int incubationTicks(Exposure exposure, Host host) {
        return scaleByVitality(baseIncubationTicks(exposure), host);
    }

    /** {@code base} scaled by host vitality into the 0.5x..1.5x band. Zero stays zero. */
    protected static int scaleByVitality(int base, Host host) {
        if (base <= 0) {
            return 0;
        }
        double multiplier = 0.5 + Math.max(0.0, Math.min(1.0, host.vitality()));
        return (int) Math.max(1, Math.round(base * multiplier));
    }

    /** Severity the case starts at once it presents. */
    public double initialSeverity(Exposure exposure) {
        return Math.min(1.0, 0.4 + 0.6 * exposure.magnitude());
    }

    /** Where the case sits. Defaults to the exposure's region; override for diseases that spread. */
    public Optional<BodyRegion> regionOf(Exposure exposure) {
        return Optional.ofNullable(exposure.region());
    }

    @Override
    public boolean active(Condition condition, Host host) {
        return !condition.isIncubating();
    }
}
