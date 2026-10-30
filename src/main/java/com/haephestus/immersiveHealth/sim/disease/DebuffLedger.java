package com.haephestus.immersiveHealth.sim.disease;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The one place the body's debuff stack is computed: every active syndrome is folded into the
 * debuffs it composes, and the sum is clamped.
 *
 * <p><b>Why a separate fold exists at all.</b> A syndrome's severity is shared across its causes by
 * fuzzy-OR (D-044) — iron and folate both cause anaemia, and the body has <em>one</em> anaemia. But
 * the thing the player feels is not the syndrome, it is the debuff, and several syndromes can pour
 * into the same debuff. Without this fold each source would apply its own copy of the effect and
 * the stacking would be whatever vanilla happens to do with two instances of one {@code MobEffect}
 * — implicit, order-dependent, and impossible to reason about. Here it is explicit: add, clamp at
 * 1, apply once.
 *
 * <p><b>Two layers, two rules, deliberately.</b> Causes {@literal ->} syndrome is fuzzy-OR: two
 * half-empty stores read as one 0.75 presentation, never 1.0 from a sum. Syndrome {@literal ->}
 * debuff is a saturating sum: two failing systems each contributing 0.6 give one 1.0, not 1.2 and
 * not a max that ignores the quieter cause. The rules differ because the questions differ — "how
 * anaemic" versus "how much of this effect is present".
 *
 * <p>Pure: no player, no config, no game types. Summing raw and clamping once at the end is
 * associative, so the result does not depend on the map's iteration order.
 */
public final class DebuffLedger {

    private DebuffLedger() {}

    /**
     * Folds syndromes into their composed debuffs.
     *
     * @param severities each active syndrome's severity (0..1); non-positive entries contribute
     *                   nothing, so a caller may pass a superset
     * @param syndromes  the registry that owns each syndrome's debuff composition
     * @return every debuff with a positive summed magnitude, clamped to 1.0, in first-seen order
     */
    public static Map<Debuff, Double> sum(Map<Syndrome, Double> severities, SyndromeRegistry syndromes) {
        Map<Debuff, Double> accumulated = new LinkedHashMap<>();

        for (Map.Entry<Syndrome, Double> entry : severities.entrySet()) {
            double severity = clamp01(entry.getValue());
            if (severity <= 0.0) {
                continue;
            }
            Optional<SyndromeDef> def = syndromes.find(entry.getKey());
            if (def.isEmpty()) {
                // An unresolved syndrome contributes nothing rather than crashing the tick; the
                // caller already resolved what it could. A silent-but-tracked syndrome simply has
                // no debuffs and falls out here too.
                continue;
            }
            for (Debuff debuff : def.get().debuffs()) {
                accumulated.merge(debuff, severity, Double::sum);
            }
        }

        Map<Debuff, Double> out = new LinkedHashMap<>();
        for (Map.Entry<Debuff, Double> entry : accumulated.entrySet()) {
            out.put(entry.getKey(), Math.min(1.0, entry.getValue()));
        }
        return out;
    }

    /** Clamps a severity into 0..1; a NaN reads as 0 rather than poisoning the sum. */
    private static double clamp01(double value) {
        if (Double.isNaN(value)) {
            return 0.0;
        }
        return Math.max(0.0, Math.min(1.0, value));
    }
}
