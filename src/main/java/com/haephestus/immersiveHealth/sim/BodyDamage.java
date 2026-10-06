package com.haephestus.immersiveHealth.sim;

import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.WoundType;

/**
 * Applies damage to one {@link BodyRegion} of an {@link Injury}. Pure logic: no events,
 * no entities, no config. Everything it needs arrives as arguments.
 *
 * <p>This is the whole damage model. Vanilla health is never consulted as an input — the
 * caller cancels the vanilla hit and asks this class what the body actually took.
 *
 * <p>Three rules, and they are the reason this class exists rather than a one-liner in an
 * event handler:
 * <ul>
 *   <li>A <b>vital</b> region (HEAD, CHEST) reaching 0 is lethal. The player dies.
 *   <li>A <b>non-vital</b> region (any limb) reaching 0 is a fracture. The player lives
 *       with a broken limb that contributes 0 to the aggregate, so the vanilla bar
 *       caps at 17.5 of 20.
 *   <li><b>Cold stacks.</b> A freezing hit banks exposure on the region instead of
 *       wounding it, and enough of it turns into a {@link WoundType#FROSTBITE}.
 * </ul>
 */
public final class BodyDamage {

    /**
     * Cold, in exposure units, at which a region is frostbitten.
     *
     * <p><b>Calibration, and it is a guess.</b> {@link DamageProfile#cold} banks one unit
     * for a hit that takes a region's entire health pool, so this threshold means roughly
     * three full-region-worths of cumulative freezing on one region. Powder snow ticks
     * often enough to get there in a handful of seconds of standing in it. That is the
     * right order of magnitude for "cold enough to hurt you" and the wrong number for
     * balance — expect to retune this against the body-temperature feature, which is the
     * thing that should really be deciding how cold you are.
     */
    public static final float FROSTBITE_THRESHOLD = 3.0f;

    private BodyDamage() {}

    /**
     * Apply {@code amount} HP of damage to {@code region}.
     *
     * <p>Overkill beyond the region's remaining health is not redistributed to other
     * regions. A blow that removes the last 0.5 HP of an arm wastes the rest — the
     * attacker committed to an arm and got an arm.
     *
     * @return what happened, so the caller can drive death, sound and HUD from it
     */
    public static Result apply(Injury injury, BodyRegion region, float amount, DamageProfile profile) {
        Injury.RegionState state = injury.get(region);
        float before = state.getHealth();
        float max = state.getMaxHealth();
        float dealt = Math.max(0f, amount);

        float remaining = Math.max(0f, before - dealt);
        state.setHealth(remaining);

        boolean lethal = region.isVital() && remaining <= 0f;

        // A limb at zero is a fracture, not a death. The region is already clamped to 0
        // by setHealth, so the aggregate drops by that region's contribution.
        boolean fractured = !region.isVital() && remaining <= 0f;
        if (fractured) {
            state.setFractured(true);
        }

        // Every wound the profile carries, not just one. Lightning burns and wrecks the
        // nerves in the same instant, and the two are independent facts about the region.
        Set<WoundType> wounds = profile.getWounds();
        for (WoundType wound : wounds) {
            state.addWound(wound);
        }

        // Cold is banked, not applied, and only bites once the total is high enough.
        // A region that was already destroyed before this hit banks nothing — there is
        // no tissue left to freeze, exactly as overkill is not redistributed.
        float coldBefore = state.getColdExposure();
        float coldAfter = coldBefore;
        boolean frostbiteTriggered = false;
        if (profile.chills() && before > 0f) {
            coldAfter = state.addColdExposure(coldBanked(dealt, max, profile));
            if (coldAfter >= FROSTBITE_THRESHOLD && !state.hasWound(WoundType.FROSTBITE)) {
                state.addWound(WoundType.FROSTBITE);
                frostbiteTriggered = true;
            }
        }

        return new Result(region, before, remaining, lethal, fractured, wounds,
                dealt, max, coldBefore, coldAfter, frostbiteTriggered);
    }

    /**
     * How much cold one hit banks, in exposure units.
     *
     * <p>Scaled by the fraction of the region the hit actually took, so a graze in the
     * cold is not the same as standing in it, and by the profile's own exposure scale.
     * The caller is responsible for skipping a region that is already destroyed.
     */
    private static float coldBanked(float dealt, float regionMax, DamageProfile profile) {
        if (regionMax <= 0f || dealt <= 0f) return 0f;
        float fraction = Math.min(1f, dealt / regionMax);
        return fraction * profile.getColdExposureScale();
    }

    /**
     * How severe the wound just inflicted is, 0..1. Scaled by how much of the region the
     * hit actually took, so a 1 HP nick and a 4 HP slash with the same profile are not
     * the same injury. Bleeding reads this in the next phase.
     */
    public static float woundSeverity(Result result, DamageProfile profile) {
        if (!profile.wounds() || result.getMaxHealth() <= 0f) return 0f;
        float bite = Math.min(1f, result.getAmount() / result.getMaxHealth());
        return Math.max(0f, Math.min(1f, bite * profile.getSeverityScale()));
    }

    /** Immutable outcome of one {@link #apply} call. */
    public static final class Result {
        private final BodyRegion region;
        private final float healthBefore;
        private final float healthAfter;
        private final boolean lethal;
        private final boolean fractured;
        private final Set<WoundType> wounds;
        private final float amount;
        private final float maxHealth;
        private final float coldBefore;
        private final float coldAfter;
        private final boolean frostbiteTriggered;

        Result(BodyRegion region, float healthBefore, float healthAfter, boolean lethal,
               boolean fractured, Set<WoundType> wounds, float amount, float maxHealth,
               float coldBefore, float coldAfter, boolean frostbiteTriggered) {
            this.region = region;
            this.healthBefore = healthBefore;
            this.healthAfter = healthAfter;
            this.lethal = lethal;
            this.fractured = fractured;
            this.wounds = wounds;
            this.amount = amount;
            this.maxHealth = maxHealth;
            this.coldBefore = coldBefore;
            this.coldAfter = coldAfter;
            this.frostbiteTriggered = frostbiteTriggered;
        }

        public BodyRegion getRegion() { return region; }
        public float getHealthBefore() { return healthBefore; }
        public float getHealthAfter() { return healthAfter; }

        /** True if a vital region just hit zero — the player is dead. */
        public boolean isLethal() { return lethal; }

        /** True if a limb just hit zero. Survivable, and permanent for now. */
        public boolean isFractured() { return fractured; }

        /** The wounds left behind by this hit. Possibly empty, never null. */
        public Set<WoundType> getWounds() { return wounds; }

        /** True if this hit alone pushed the region into frostbite. */
        public boolean isFrostbiteTriggered() { return frostbiteTriggered; }

        public float getAmount() { return amount; }
        public float getMaxHealth() { return maxHealth; }

        /** The region's cold before this hit, and after it. */
        public float getColdBefore() { return coldBefore; }
        public float getColdAfter() { return coldAfter; }

        /** True if this hit changed anything at all. */
        public boolean didDamage() { return healthAfter < healthBefore; }

        @Override
        public String toString() {
            return "Result[" + region + " " + healthBefore + "->" + healthAfter
                    + (lethal ? " LETHAL" : "") + (fractured ? " FRACTURED" : "")
                    + (wounds.isEmpty() ? "" : " " + wounds)
                    + (coldAfter > coldBefore ? " cold" + coldAfter : "")
                    + (frostbiteTriggered ? " FROSTBITE" : "") + "]";
        }
    }
}
