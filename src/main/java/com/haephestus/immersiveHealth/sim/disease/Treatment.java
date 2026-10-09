package com.haephestus.immersiveHealth.sim.disease;

import java.util.Objects;

/**
 * An administered treatment: a class of answer and how strongly it was delivered.
 *
 * <p>{@code potency} is 0..1 and is what lets one item be "a weak antibiotic" and another "a
 * strong one" without a second treatment class. A disease decided already, via its
 * {@link Disease#treatableBy()} set, whether this class is a real answer; potency only scales how
 * much of it lands. A wrong-class treatment is a no-op regardless of potency.
 */
public record Treatment(TreatmentClass kind, double potency) {

    public Treatment {
        Objects.requireNonNull(kind, "kind");
        potency = Math.max(0.0, Math.min(1.0, potency));
    }

    /** A full-strength treatment of the given class. */
    public static Treatment of(TreatmentClass kind) {
        return new Treatment(kind, 1.0);
    }
}
