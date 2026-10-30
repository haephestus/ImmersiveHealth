package com.haephestus.immersiveHealth.sim;

import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.WoundType;

/**
 * Applies damage to one {@link BodyRegion} of an {@link Injury}. Pure logic: no events,
 * no entities, no config reads — every rate arrives as an argument.
 *
 * <p>This is the whole damage model. Vanilla health is never consulted as an input — the
 * caller cancels the vanilla hit and asks this class what the body actually took.
 *
 * <p><b>Two pools, two questions (D-081).</b> Every hit takes <em>flesh</em> — soft tissue,
 * what bleeds, what a vital region dies from — and, when the profile carries force into
 * the skeleton ({@code DamageProfile#getBoneScale}), it also takes <em>bone</em>. The two
 * answer different questions and zero out differently:
 * <ul>
 *   <li>A <b>vital</b> region (HEAD, CHEST) reaching 0 <em>flesh</em> is lethal: organ
 *       destruction. The player dies.
 *   <li>A region reaching 0 <em>bone</em> is a fracture, wherever it is — a limb, the
 *       ribs, the skull. Survivable (with one exception below), and the fracture flag,
 *       not the flesh value, is what the aggregate and the splint rules read.
 *   <li>A <b>limb</b> at 0 flesh with intact bone is <b>maimed</b>: heavy bleed, no
 *       contribution to the aggregate, but not a fracture. This is the death of "bleed a
 *       while and then suddenly fracture" — flesh running out no longer breaks anything.
 *   <li>A single blow carrying {@link #SKULL_FATAL_FRACTION} of the skull's bone pool is
 *       lethal outright — the one impact that kills through an intact brain pan.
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

    /**
     * The fraction of a region's bone pool that a SINGLE hit must carry to be fatal on a
     * vital region outright — the skull exception. 2/3 of the skull's 6 HP of bone is 4:
     * a ten-block fall onto the head, a point-blank explosion. Anything less cracks the
     * skull and concusses you instead of killing you, which is the playable version of a
     * basilar fracture.
     */
    public static final float SKULL_FATAL_FRACTION = 0.67f;

    private BodyDamage() {}

    /**
     * Apply {@code amount} HP of damage to {@code region}.
     *
     * <p>Overkill beyond a pool's remaining value is not redistributed — not to other
     * regions, and not from flesh to bone or bone to flesh. A blow that removes the last
     * 0.5 HP of an arm wastes the rest; a blow that breaks the bone wastes whatever force
     * would have gone deeper into it.
     *
     * @return what happened, so the caller can drive death, sound and HUD from it
     */
    public static Result apply(Injury injury, BodyRegion region, float amount, DamageProfile profile) {
        Injury.RegionState state = injury.get(region);
        float before = state.getHealth();
        float max = state.getMaxHealth();
        float dealt = Math.max(0f, amount);

        // FLESH. The pool that bleeds, heals, and kills a vital region at zero.
        float remaining = Math.max(0f, before - dealt);
        state.setHealth(remaining);

        // BONE. Only the fraction of the hit the profile sends into the skeleton. A
        // profile with boneScale 0 (a sword, a burn) leaves the bone untouched no matter
        // how much flesh it takes — that separation is the whole point of D-081.
        float boneBefore = state.getBoneHealth();
        float boneAfter = boneBefore;
        float boneDealt = 0f;
        if (profile.impactsBone() && boneBefore > 0f) {
            boneDealt = dealt * profile.getBoneScale();
            boneAfter = state.addBoneDamage(boneDealt);
        }

        boolean lethal = region.isVital() && remaining <= 0f;

        // The skull exception: one blow carrying most of the skull's bone kills outright,
        // flesh intact or not. Evaluated on the single hit's bone damage, not the pool —
        // a skull that got there through ten small hits is a concussion, not a death.
        if (!lethal && region == BodyRegion.HEAD && boneBefore > 0f
                && boneDealt >= SKULL_FATAL_FRACTION * state.getBoneMaxHealth()) {
            lethal = true;
        }

        // A bone at zero is a fracture, wherever it is. The region's flesh is untouched by
        // this rule — that implication died with the single-pool model.
        boolean fractured = boneAfter <= 0f;
        if (fractured) {
            state.setFractured(true);
        }

        boolean maimed = state.isMaimed(region);

        // Every wound the profile carries, not just one. Lightning burns and wrecks the
        // nerves in the same instant, and the two are independent facts about the region.
        Set<WoundType> wounds = profile.getWounds();
        for (WoundType wound : wounds) {
            state.addWound(wound);
        }

        // Bleeding is set here, at the moment of the hit, because this is where the severity
        // is known. A region already bleeding from an earlier wound bleeds harder with this
        // one (addBleeding saturates at 1); a hit whose wounds do not bleed (a burn, a
        // sprain) leaves it untouched. What this sets is the stored rate the per-tick drain
        // reads — see sim.Bleeding, which is also where the per-type weights live. It reads
        // FLESH damage only: a closed fracture does not bleed, and bone never has.
        if (profile.wounds()) {
            float severity = woundSeverity(dealt, max, profile);
            float bleed = Bleeding.severityFor(wounds);
            if (severity > 0f && bleed > 0f) {
                state.addBleeding(severity * bleed);
            }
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

        return new Result(region, before, remaining, boneBefore, boneAfter, lethal,
                fractured, maimed, wounds, dealt, max, coldBefore, coldAfter,
                frostbiteTriggered);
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
     * the same injury. Bleeding reads this — see {@link Bleeding}.
     */
    public static float woundSeverity(Result result, DamageProfile profile) {
        return woundSeverity(result.getAmount(), result.getMaxHealth(), profile);
    }

    /** The same figure, computed from a hit's raw numbers so {@link #apply} can use it too. */
    private static float woundSeverity(float dealt, float maxHealth, DamageProfile profile) {
        if (!profile.wounds() || maxHealth <= 0f) return 0f;
        float bite = Math.min(1f, dealt / maxHealth);
        return Math.max(0f, Math.min(1f, bite * profile.getSeverityScale()));
    }

    /** Immutable outcome of one {@link #apply} call. */
    public static final class Result {
        private final BodyRegion region;
        private final float healthBefore;
        private final float healthAfter;
        private final float boneBefore;
        private final float boneAfter;
        private final boolean lethal;
        private final boolean fractured;
        private final boolean maimed;
        private final Set<WoundType> wounds;
        private final float amount;
        private final float maxHealth;
        private final float coldBefore;
        private final float coldAfter;
        private final boolean frostbiteTriggered;

        Result(BodyRegion region, float healthBefore, float healthAfter,
               float boneBefore, float boneAfter, boolean lethal,
               boolean fractured, boolean maimed, Set<WoundType> wounds,
               float amount, float maxHealth,
               float coldBefore, float coldAfter, boolean frostbiteTriggered) {
            this.region = region;
            this.healthBefore = healthBefore;
            this.healthAfter = healthAfter;
            this.boneBefore = boneBefore;
            this.boneAfter = boneAfter;
            this.lethal = lethal;
            this.fractured = fractured;
            this.maimed = maimed;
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

        /** The region's bone before this hit, and after it. */
        public float getBoneBefore() { return boneBefore; }
        public float getBoneAfter() { return boneAfter; }

        /** True if a vital region just hit zero flesh — the player is dead. */
        public boolean isLethal() { return lethal; }

        /** True if this hit broke a bone — wherever the region is. */
        public boolean isFractured() { return fractured; }

        /** True if a limb's flesh just emptied with its bone whole. */
        public boolean isMaimed() { return maimed; }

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
        public boolean didDamage() {
            return healthAfter < healthBefore || boneAfter < boneBefore;
        }

        @Override
        public String toString() {
            return "Result[" + region + " " + healthBefore + "->" + healthAfter
                    + (boneAfter < boneBefore ? " bone" + boneBefore + "->" + boneAfter : "")
                    + (lethal ? " LETHAL" : "") + (fractured ? " FRACTURED" : "")
                    + (maimed ? " MAIMED" : "")
                    + (wounds.isEmpty() ? "" : " " + wounds)
                    + (coldAfter > coldBefore ? " cold" + coldAfter : "")
                    + (frostbiteTriggered ? " FROSTBITE" : "") + "]";
        }
    }
}
