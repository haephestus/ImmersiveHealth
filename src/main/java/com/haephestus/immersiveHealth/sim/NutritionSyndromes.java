package com.haephestus.immersiveHealth.sim;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;

import java.util.List;
import java.util.function.Supplier;

/**
 * The syndrome entity D-038 recorded as deliberately not built: nutrient deficiencies
 * <em>feed</em> a syndrome, and the syndrome's severity is aggregated across its causes.
 *
 * <p>Before this class, a deficiency was a string on the examination panel — the enum
 * {@link Micronutrient#syndrome()} describes what each empty store causes, but nothing in
 * the sim acted on it. This class is the acting layer: it groups the fifteen stores into
 * clinically honest syndromes, aggregates their severities, and maps each syndrome to the
 * one vanilla {@link MobEffect} that honestly proxies what that deficiency does to a body.
 *
 * <p><b>Only three syndromes are wired, and that is a completeness claim, not a
 * selection.</b> The D-038 todo named exactly four un-wired consequences — muscle
 * weakness, metabolic depression, anaemia/hypoxia and B1 neuropathy — and the first
 * three have honest vanilla proxies (WEAKNESS for weak salts, SLOWNESS for a slow-downed
 * body). B1 neuropathy does not: vanilla has no nerve-damage effect, and inventing one
 * would be the D-026 lie. The other eleven stores stay display-data on purpose —
 * scurvy, rickets, goitre, osteoporosis, poor healing, night blindness and ataxia are
 * not "a slow player" or "a weak player", and no other vanilla effect is an honest
 * proxy, so they keep their panel strings and wait for a clinical-state slice rather
 * than borrowing an effect that misrepresents them.
 *
 * <p>Severity aggregation is a fuzzy-OR across causes, {@code 1 - product(1 - s_i)} on
 * the per-store {@link Micronutrients#deficiencySeverity} values. Two half-empty
 * causes read as one 0.75 syndrome, not two 0.5 syndromes stacked to an impossible
 * 1.0 and not a max() that ignores the second cause.
 */
public final class NutritionSyndromes {

    public enum Syndrome {
        /**
         * Weakness from exhausted mineral salts. Potassium's syndrome string names
         * weakness and paralysis, phosphorus names bone pain and weakness, magnesium
         * names cramps and fatigue; all read as a body that fights weakly.
         * Honest proxy: {@link MobEffects#WEAKNESS} cuts attack damage.
         */
        WEAKNESS("Muscle weakness",
                List.of(Micronutrient.MAGNESIUM, Micronutrient.POTASSIUM, Micronutrient.PHOSPHORUS),
                () -> MobEffects.WEAKNESS, 200),

        /**
         * Beriberi's fatigue and metabolic depression from B1 loss. The neuropathy
         * (nerve damage) also named on thiamin's syndrome string has no vanilla proxy
         * and is deliberately not borrowed — see the class javadoc.
         * Honest proxy: {@link MobEffects#MOVEMENT_SLOWDOWN} — the body runs down and
         * moves slowly before it breaks down.
         */
        METABOLIC_DEPRESSION("Metabolic depression",
                List.of(Micronutrient.THIAMIN),
                () -> MobEffects.MOVEMENT_SLOWDOWN, 200),

        /**
         * The anaemia cluster: iron, folate and B12 each cause anaemia by their own
         * syndrome strings, so an aggregation here is the whole point of the entity.
         * Tissue hypoxia, lethargy and pallor — and megaloblastic anaemia from B12 and
         * folate — read as a body that cannot move fast. B12's neuropathy stays
         * un-proxied like thiamin's.
         * Honest proxy: {@link MobEffects#MOVEMENT_SLOWDOWN}.
         */
        ANEMIA("Anaemia",
                List.of(Micronutrient.IRON, Micronutrient.FOLATE, Micronutrient.B12),
                () -> MobEffects.MOVEMENT_SLOWDOWN, 200);

        private final String display;
        private final List<Micronutrient> causes;
        private final Supplier<MobEffect> effectSupplier;
        private final int ticks;

        Syndrome(String display, List<Micronutrient> causes, Supplier<MobEffect> effectSupplier, int ticks) {
            this.display = display;
            this.causes = causes;
            this.effectSupplier = effectSupplier;
            this.ticks = ticks;
        }

        public String display() { return this.display; }

        /**
         * This syndrome's vanilla effect, resolved lazily. The sim stays registry-free
         * at class-load time — {@link MobEffects} values only exist once the game has
         * bootstrapped its registries, which is true whenever this runs in a real game
         * and never in the unit-test environment. Declaring the mapping here and
         * resolving on first use keeps the entity testable without dragging the whole
         * registry into the pure-sim tests.
         */
        public MobEffect effect() { return this.effectSupplier.get(); }

        /** Duration each application grants, in ticks. Re-applied every tick while active. */
        public int ticks() { return this.ticks; }

        /**
         * This syndrome's severity on a body, 0 (nothing deficient) to 1 (a cause
         * fully depleted). Fuzzy-OR over the causes: {@code 1 - product(1 - s_i)}.
         */
        public double severity(Micronutrients body) {
            double combined = 1.0;
            for (Micronutrient cause : this.causes) {
                combined *= 1.0 - body.deficiencySeverity(cause);
            }
            return 1.0 - combined;
        }

        /**
         * Amplitude tier for a severity, mirroring the thirst ladder: amplitude 0 at
         * any severity (the mildest an effect can be), amplitude 1 at 0.5 and above.
         * The boundary is a threshold, not a curve — {@link MobEffectInstance} has no
         * partial amplitude, and {@link SymptomScaling} is what decides whether a
         * tier survives the configured strength.
         */
        public int amplifier(double severity) {
            return severity >= 0.5 ? 1 : 0;
        }
    }

    private NutritionSyndromes() {}

    /** Worst syndrome severity across the set, 0..1. For a headline readout. */
    public static double worstSeverity(Micronutrients body) {
        double worst = 0.0;
        for (Syndrome s : Syndrome.values()) {
            worst = Math.max(worst, s.severity(body));
        }
        return worst;
    }
}