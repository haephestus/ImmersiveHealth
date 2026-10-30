package com.example.bodysense;

/**
 * The GROUND TRUTH for one limb, as your injury system knows it. All values are 0..1.
 *
 * The screen never shows these numbers. They only feed {@link PerceptionFilter}, which decides
 * what the character can actually feel. Map your own injury model onto these six fields.
 */
public record TrueLimbState(float fracture, float bleeding, float bruise, float infection, float cold, float nerve) {

    public static final TrueLimbState NONE = new TrueLimbState(0, 0, 0, 0, 0, 0);

    public TrueLimbState withFracture(float v) {
        return new TrueLimbState(v, bleeding, bruise, infection, cold, nerve);
    }

    public TrueLimbState withBleeding(float v) {
        return new TrueLimbState(fracture, v, bruise, infection, cold, nerve);
    }

    public TrueLimbState withBruise(float v) {
        return new TrueLimbState(fracture, bleeding, v, infection, cold, nerve);
    }

    public TrueLimbState withInfection(float v) {
        return new TrueLimbState(fracture, bleeding, bruise, v, cold, nerve);
    }

    public TrueLimbState withCold(float v) {
        return new TrueLimbState(fracture, bleeding, bruise, infection, v, nerve);
    }

    public TrueLimbState withNerve(float v) {
        return new TrueLimbState(fracture, bleeding, bruise, infection, cold, v);
    }
}
