package com.example.bodysense;

import java.util.EnumMap;

/**
 * Sample bodies for testing the screen without the real injury system, plus a simple handler that
 * counts items locally. Remove or keep behind a debug command once the real source is wired up.
 *
 * Each scenario matches one of the states in the HTML mockup.
 */
public final class DebugBodySource implements BodySource {

    public enum Scenario {
        HARD_FALL, DEEP_CUT, FREEZING, SHOCK, FEVER
    }

    private Scenario scenario;

    public DebugBodySource(Scenario scenario) {
        this.scenario = scenario;
    }

    public void setScenario(Scenario scenario) {
        this.scenario = scenario;
    }

    public void next() {
        Scenario[] all = Scenario.values();
        scenario = all[(scenario.ordinal() + 1) % all.length];
    }

    @Override
    public BodyTruth snapshot() {
        return build(scenario);
    }

    public static BodyTruth build(Scenario s) {
        BodyTruth t = new BodyTruth().seed(7L);
        switch (s) {
            case HARD_FALL -> t
                    .set(Limb.LEFT_ARM, TrueLimbState.NONE.withFracture(0.9f).withBruise(0.6f))
                    .adrenaline(0.1f);
            case DEEP_CUT -> t
                    .set(Limb.LEFT_LEG, TrueLimbState.NONE.withBleeding(0.8f))
                    .bloodLoss(0.4f);
            case FREEZING -> t
                    .set(Limb.RIGHT_ARM, TrueLimbState.NONE.withCold(0.9f))
                    .set(Limb.LEFT_ARM, TrueLimbState.NONE.withCold(0.5f))
                    .set(Limb.RIGHT_LEG, TrueLimbState.NONE.withCold(0.8f))
                    .set(Limb.LEFT_LEG, TrueLimbState.NONE.withCold(0.6f))
                    .coreTemp(33.5f);
            case SHOCK -> t
                    .set(Limb.RIGHT_LEG, TrueLimbState.NONE.withFracture(0.95f))
                    .shock(0.9f)
                    .adrenaline(0.8f)
                    .bloodLoss(0.2f);
            case FEVER -> t
                    .set(Limb.LEFT_LEG, TrueLimbState.NONE.withInfection(0.7f))
                    .coreTemp(39.6f);
        }
        return t;
    }

    /** A handler with a few local items. apply() only decrements the count. */
    public static final class DebugHandler implements TreatmentHandler {
        private final EnumMap<Treatment, Integer> items = new EnumMap<>(Treatment.class);

        public DebugHandler() {
            items.put(Treatment.CLOTTING, 3);
            items.put(Treatment.SPLINT, 1);
            items.put(Treatment.DISINFECT, 2);
            items.put(Treatment.BANDAGE, 4);
            items.put(Treatment.TOURNIQUET, 1);
        }

        @Override
        public int count(Treatment treatment) {
            return items.getOrDefault(treatment, 0);
        }

        @Override
        public void apply(Limb limb, Treatment treatment) {
            items.merge(treatment, -1, (a, b) -> Math.max(0, a + b));
        }

        @Override
        public void examine(Limb limb, boolean hurts) {
            // In the real mod: if (hurts) apply a small damage or pain penalty on the server.
        }
    }
}
