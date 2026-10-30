package com.haephestus.immersiveHealth.sim;

/**
 * The pure arithmetic behind the atmosphere system.
 *
 * <p>Kept as static functions in {@code sim} rather than inlined into
 * {@code AtmosphereEvents}, for the same reason {@link SymptomScaling} and
 * {@link Hydration#symptomOf} live here: the event class is the game boundary and cannot be
 * tested without a running server, but the rules it applies are just numbers and can. Every
 * balance knob in the atmosphere config feeds one of these and nothing else.
 *
 * <p>Each function clamps its own inputs, so a hand-edited config cannot produce a negative
 * oxygen, an over-unity toxicity or an effect amplifier below zero.
 */
public final class RespirationModel {

    /** Vanilla ticks in a game-day, used to turn "days to acclimatize" into a per-tick rate. */
    public static final double TICKS_PER_DAY = 24000.0;

    private RespirationModel() {}

    /**
     * Oxygen the body actually draws: the column plus any reserve from a tank, capped at full.
     * An oxygen supply can top the column up but can never push it past breathable.
     */
    public static double effectiveOxygen(double columnOxygen, double suppliedOxygen) {
        return clamp01(columnOxygen + suppliedOxygen);
    }

    /**
     * What is left of the thin air once the body's acclimatization eases it.
     * 0 means no penalty — either the air is full or the body is fully adapted.
     */
    public static double hypoxiaDeficit(double effectiveOxygen, double acclimatization) {
        return clamp01((1.0 - clamp01(effectiveOxygen)) * (1.0 - clamp01(acclimatization)));
    }

    /**
     * Inhaled toxicity: the column's own toxins plus local pollution (scaled), then the share the
     * mask keeps out. A filtration of 1.0 means nothing gets through.
     */
    public static double inhaledToxicity(double columnToxicity, double pollution,
                                         double pollutionScale, double filtration) {
        double airborne = clamp01(columnToxicity) + Math.max(0.0, pollution) * Math.max(0.0, pollutionScale);
        return clamp01(airborne) * (1.0 - clamp01(filtration));
    }

    /**
     * Acclimatization moved this tick. Accrues only while genuinely breathing thin air (a tank
     * that removes the deficit means the body never adapts); otherwise decays by the configured
     * rate. A body with unhealthy lungs adapts at the slower "unhealthy" rate.
     */
    public static double acclimatizationDelta(boolean breathingThinAir, boolean lungsUnhealthy,
                                              double healthyDays, double unhealthyDays, double decayPerTick) {
        if (breathingThinAir) {
            double days = lungsUnhealthy ? unhealthyDays : healthyDays;
            return days <= 0.0 ? 1.0 : 1.0 / (days * TICKS_PER_DAY);
        }
        return -Math.max(0.0, decayPerTick);
    }

    /**
     * Nitrogen load moved this tick: it gains in proportion to depth below sea level and always
     * off-gasses by the decay, so a shallow depth nets to a loss and never builds a load.
     */
    public static double nitrogenDelta(int y, int seaLevel, double gainPerBlockTick, double decayPerTick) {
        int depth = Math.max(0, seaLevel - y);
        return depth * Math.max(0.0, gainPerBlockTick) - Math.max(0.0, decayPerTick);
    }

    /**
     * Whether a fast ascent out of a loaded tissue should provoke the bends now. Requires all
     * three: no episode already running, an ascent faster than the threshold, and enough nitrogen
     * to matter.
     */
    public static boolean provokesBends(int decompressionTicks, double ascent, double ascentThreshold,
                                        double nitrogenLoad, double nitrogenThreshold) {
        return decompressionTicks <= 0
                && ascent > ascentThreshold
                && nitrogenLoad >= nitrogenThreshold;
    }

    /**
     * Effect amplifier for a 0..1 severity: linear in severity and in the symptom-strength
     * slider, rounded to the nearest whole level (an amplifier is an integer in vanilla), never
     * below 0.
     */
    public static int amplifier(double severity, int maxAmplifier, double strength) {
        return Math.max(0, (int) Math.round(
                clamp01(severity) * Math.max(0, maxAmplifier) * clamp01(strength)));
    }

    private static double clamp01(double v) {
        return v < 0.0 ? 0.0 : (v > 1.0 ? 1.0 : v);
    }
}
