package com.haephestus.immersiveHealth.physiology;

import com.haephestus.immersiveHealth.capabilities.Fatigue;
import com.haephestus.immersiveHealth.capabilities.FatigueProvider;
import com.haephestus.immersiveHealth.config.IHConfig;

import net.minecraft.world.entity.player.Player;

/**
 * The single place where MUSCULATURE, METABOLISM and accumulated CONDITION
 * modulate Kinesis costs.
 *
 * The Kinesis tick multiplies its base drain/regen numbers by these, so the
 * tick loop never changes when musculature and metabolism arrive -- only these
 * three methods do. CONDITION (breath debt, fatigue) is live NOW, because it
 * turned out to be necessary just to make walking behave.
 *
 * Per D-049, fatigue is the central body-wide capability (FatigueProvider),
 * and muscle conditioning lives on Musculature (already wired into KinesisEvents
 * for speed; the drain-efficiency coupling is the planned musculature → kinesis
 * seam). The fatigue debuff here is D-049's "applies a debuff": a tired body
 * spends more per stride and rebuilds slower.
 */
public final class KinesisModifiers {

    /**
     * How strongly fatigue suppresses stamina regen, at fatigue fraction = 1.
     * 0.5 => a fully fatigued body regenerates stamina at half rate. Separate
     * from the DRAIN penalty ({@link #staminaDrainMultiplier}) because those
     * are different physiological knobs: how fast you tire vs how fast you
     * recover.
     */
    public static final double FATIGUE_REGEN_SUPPRESSION = 0.5;

    private KinesisModifiers() {}

    /**
     * Scales ALL movement drain (sprint, jump, and the cost half of walking).
     *
     * Live now: fatigue -- a body that has been moving for an hour spends more
     * per stride than a fresh one.
     *
     * Planned (when the musculature→drain coupling exists):
     *   efficiency = 0.6 + 0.4 * conditioning       // fit muscles spend less
     *   fatiguePenalty = 1 + fatigueFraction * FATIGUE_DRAIN_GAIN
     *   return efficiency * fatiguePenalty * metabolism.coldBurn * metabolism.lowFuelPenalty
     */
    public static double staminaDrainMultiplier(Player player) {
        double efficiency     = 1.0;   // musculature stub
        double fatiguePenalty = 1.0 + fatigueFraction(player) * IHConfig.FATIGUE_DRAIN_GAIN.get();
        double metabolism     = 1.0;   // metabolism stub
        return efficiency * fatiguePenalty * metabolism;
    }

    /**
     * Scales ALL stamina regen (standing-still regen and the regen half of
     * walking).
     *
     * Live now:
     *   - Breath debt suppresses regen fully and immediately. A winded body
     *     cannot recover at full rate, whether standing or walking.
     *   - Fatigue partially suppresses regen, because a body that has been
     *     moving for hours rebuilds stamina more slowly even at rest. This is
     *     deliberately softer than the drain penalty: fatigue should make
     *     recovery sluggish, not impossible.
     */
    public static double staminaRegenMultiplier(Player player) {
        double breathDebt = ConditionTracker.breathDebt(player);
        double breathSuppression  = 1.0 - breathDebt;
        double fatigueSuppression = 1.0 - fatigueFraction(player) * FATIGUE_REGEN_SUPPRESSION;
        double metabolism = 1.0;   // metabolism stub
        double fitness    = 1.0;   // musculature stub
        return breathSuppression * fatigueSuppression * metabolism * fitness;
    }

    /**
     * Scales ENDURANCE recovery (the trickle / rest / sleep / eat pass).
     * Fatigue slows rebuilding the reserve -- a body that has been moving for
     * an hour does not recover at the same rate as one that has been idle.
     *
     * Live now: fatigue. At fatigue fraction = 1, endurance recovery is 0.4x.
     */
    public static double enduranceRegenMultiplier(Player player) {
        double fatiguePenalty = 1.0 - fatigueFraction(player) * 0.6;   // 1.0 .. 0.4
        return fatiguePenalty;
    }

    /** 0..1 fatigue fraction from the central capability; 0 when absent or disabled. */
    private static double fatigueFraction(Player player) {
        if (!IHConfig.ENABLE_FATIGUE.get()) return 0.0;
        return player.getCapability(FatigueProvider.FATIGUE)
                .resolve().map(Fatigue::getFatigueFraction).orElse(0.0);
    }
}