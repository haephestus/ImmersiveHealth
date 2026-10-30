package com.haephestus.immersiveHealth.physiology;

import com.haephestus.immersiveHealth.capabilities.Fatigue;
import com.haephestus.immersiveHealth.capabilities.FatigueProvider;
import com.haephestus.immersiveHealth.capabilities.Musculature;
import com.haephestus.immersiveHealth.capabilities.MusculatureProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.Kinesis;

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

    /**
     * How much a body out of glycogen spends per stride relative to a fuelled one, at
     * carbohydrate depletion = 1. 1.0 => double. The "reduced energy" half of macro malnutrition
     * (D-062): not a mob effect, because no vanilla effect honestly represents it — it is an input
     * to the kinesis economy here.
     */
    public static final double FUEL_DRAIN_GAIN = 1.0;

    /**
     * How much cheaper a fit body's stride is, at running conditioning = 1.
     *
     * <p>0.4 => an elite runner spends 60% of an unfit body's per-stride cost. Anchored at
     * <b>1.0 for an untrained body</b>, not at the 0.6 the earlier stub proposed: training is a
     * reward, never a debt, so a body that has trained nothing must pay exactly what it paid before
     * this coupling existed (the same rule as melee damage and absorption). The elite endpoint is
     * the same 0.6; only the reference point moved.
     */
    public static final double CONDITIONING_DRAIN_EFFICIENCY = 0.4;

    /**
     * How much glycogen depletion suppresses stamina regen, at depletion = 1. 0.5 => a fuelled
     * body's regen at half rate. Softer than {@link #FATIGUE_REGEN_SUPPRESSION} would be if
     * stacked, but this is a separate axis: how fast you recover when the tank is dry.
     */
    public static final double FUEL_REGEN_SUPPRESSION = 0.5;

    private KinesisModifiers() {}

    /**
     * Scales ALL movement drain (sprint, jump, and the cost half of walking).
     *
     * Live now:
     *   - musculature -- a fit body spends less per stride (see
     *     {@link #CONDITIONING_DRAIN_EFFICIENCY}); the efficiency term is 1.0 for an untrained
     *     body, so this is purely a reward for running.
     *   - fatigue -- a body that has been moving for an hour spends more per stride than a fresh one.
     *   - fuel -- a glycogen-depleted body spends more than a fuelled one.
     */
    public static double staminaDrainMultiplier(Player player) {
        double efficiency     = Kinesis.drainEfficiency(runningConditioning(player),
                                                        CONDITIONING_DRAIN_EFFICIENCY);
        double fatiguePenalty = 1.0 + fatigueFraction(player) * IHConfig.FATIGUE_DRAIN_GAIN.get();
        double metabolism     = 1.0 + fuelDepletion(player) * FUEL_DRAIN_GAIN;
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
     *   - Fuel -- a glycogen-depleted body rebuilds slower still.
     *
     * <p>Conditioning deliberately does NOT appear here. Fitness buys a cheaper stride
     * ({@link #staminaDrainMultiplier}), not a faster tank: a fit body goes further on the same
     * stamina rather than refilling it quicker, and stacking both compounds into a trained player
     * who cannot be tired. The earlier {@code fitness} stub was never wired and has been removed
     * rather than left implying a coupling that does not exist.
     */
    public static double staminaRegenMultiplier(Player player) {
        double breathDebt = ConditionTracker.breathDebt(player);
        double breathSuppression  = 1.0 - breathDebt;
        double fatigueSuppression = 1.0 - fatigueFraction(player) * FATIGUE_REGEN_SUPPRESSION;
        double metabolism = 1.0 - fuelDepletion(player) * FUEL_REGEN_SUPPRESSION;
        return breathSuppression * fatigueSuppression * metabolism;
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

    /**
     * 0..1 running conditioning (CHEST + LEGS, averaged) from the musculature capability; 0 when
     * absent or when musculature is disabled.
     *
     * <p>Gated on the musculature switch for the same reason {@link #fuelDepletion} is gated on the
     * nutrition switch: with the system off there is no fitness to be had, and the kinesis tick must
     * behave exactly as it did before musculature existed.
     */
    private static double runningConditioning(Player player) {
        if (!IHConfig.ENABLE_MUSCULATURE.get()) return 0.0;
        Musculature musculature = player.getCapability(MusculatureProvider.MUSCULATURE).orElse(null);
        return musculature == null ? 0.0 : musculature.runningConditioning();
    }

    /**
     * 0..1 carbohydrate depletion from the nutrition capability; 0 when absent or when nutrition
     * is disabled.
     *
     * <p>The same reading the carbohydrate-deficiency disease presents, so "out of fuel" means the
     * same thing to the stamina economy and to the symptom ledger (D-062). Gated on the nutrition
     * switch: with nutrition off there is no fuel model to be short of, and the kinesis tick must
     * behave exactly as it did before the pools existed.
     */
    private static double fuelDepletion(Player player) {
        if (!IHConfig.ENABLE_NUTRITION.get()) return 0.0;
        Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        return nutrition == null ? 0.0 : nutrition.carbohydrateDepletionSeverity();
    }
}