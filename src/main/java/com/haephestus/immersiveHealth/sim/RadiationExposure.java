package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;

/**
 * How absorbed ionising dose becomes permanent tissue damage.
 *
 * <p>Pure arithmetic over {@link Injury}, with no Minecraft types, so it is testable in plain
 * JUnit and so {@code sim} keeps zero {@code net.minecraft} imports (D-025).
 *
 * <h2>Why dose and damage are two numbers</h2>
 * A body absorbs dose and only some of it becomes destruction. Collapsing them into one number
 * would make radiation a slow damage counter — indistinguishable from starvation, and the whole
 * reason this system exists separately would be lost. So dose accumulates first and drains into
 * irrecoverable tissue damage, which is reported on the blood panel as the degree of alienation.
 *
 * <h2>Why dose does not decay</h2>
 * It does not decay on its own, and this is a deliberate departure from real radiochemistry:
 * gamma and much beta radiation have half-lives measured in years to millennia. Modelling that
 * decay honestly would mean a player eventually recovers from any exposure, which turns the
 * mechanic into "wait it out" and makes the only meaningful response inaction. Dose only leaves
 * the body through {@link #treat}, and committed tissue damage never leaves at all.
 *
 * <h2>Why there is a threshold</h2>
 * Below it the body shrugs the dose off entirely. Real radiation is stochastic below its
 * deterministic threshold — effects become a matter of probability rather than certainty. That
 * is not modelled, because a hidden dice roll is not something a player can reason about or
 * avoid. So the honest simplification is that low doses do nothing at all, rather than a
 * misleading model of a random one.
 */
public final class RadiationExposure {

    /** Dose the body tolerates with no deterministic effect at all. */
    public static final double EFFECT_THRESHOLD = 4.0;

    /** Fraction of total body health, above which further exposure adds nothing. */
    private static final float SATURATION = 1.0f;

    private RadiationExposure() {}

    /** Dose that has exceeded the threshold and can still become damage. */
    public static double effectiveDose(double absorbedDose) {
        return Math.max(0, absorbedDose - EFFECT_THRESHOLD);
    }

    /**
     * How much damage the body can still absorb before it is fully irradiated.
     *
     * <p>Saturation matters: without it, a player standing in a radiation field would keep
     * accruing "damage" that has nowhere to go, and the gauge would climb past any scale it is
     * drawn on.
     */
    public static float remainingCapacity(Injury injury) {
        float deficit = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState state = injury.get(region);
            deficit += (state.getMaxHealth() - state.getHealth());
        }
        return Math.max(0f, deficit * SATURATION);
    }

    /**
     * Converts dose into tissue damage: worst-hit regions first.
     *
     * <p>"Worst-hit first" because radiation sickness is cumulative across the body — a body
     * that has already lost a limb should not also lose its organs, and spreading damage evenly
     * would mean a player with one catastrophic injury stayed alive indefinitely.
     *
     * @param rate        maximum damage to commit this call
     * @return dose actually consumed, which may be less than requested
     */
    public static double commit(Injury injury, double absorbedDose, double rate) {
        if (rate <= 0) return 0;
        double available = effectiveDose(absorbedDose);
        if (available <= 0) return 0;

        double budget = Math.min(available, rate);
        double consumed = 0;

        for (BodyRegion region : BodyRegion.values()) {
            Injury.RegionState state = injury.get(region);
            float headroom = state.getMaxHealth() - state.getHealth();
            if (headroom <= 0f) continue;
            double applied = Math.min(budget, headroom);
            state.addRadiationDamage((float) applied);
            budget -= applied;
            consumed += applied;
            if (budget <= 0) break;
        }
        return consumed;
    }

    /**
     * Treatment: clears pending dose and undoes committed damage.
     *
     * <p>Committed damage is reduced first, because that is what is actually killing the
     * player. Clearing only the pending dose would leave a fully irradiated body unchanged by
     * the cure.
     */
    public static double treat(Injury injury, double doseRemoved, double damageRemoved) {
        if (damageRemoved > 0) {
            for (BodyRegion region : BodyRegion.values()) {
                Injury.RegionState state = injury.get(region);
                float remaining = (float) damageRemoved;
                if (state.getRadiationDamage() > 0f) {
                    state.treatRadiation(Math.min(remaining, state.getRadiationDamage()));
                }
            }
        }
        return injury.removeAbsorbedDose(doseRemoved);
    }

    /** A body is irradiated once any tissue damage has been committed. */
    public static boolean irradiated(Injury injury) {
        return injury.totalRadiationDamage() > 0f;
    }
}
