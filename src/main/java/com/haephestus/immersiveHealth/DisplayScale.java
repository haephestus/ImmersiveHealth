package com.haephestus.immersiveHealth;

/**
 * Maps a body's fraction-of-store to a 0–100 readout, per D-030 clinical semantics.
 *
 * <p>The bar's thresholds are the Health &amp; Disease 1:1 ones and do not change:
 * <pre>
 *   readout &lt;= 10  red    (deficient)
 *   10 &lt; readout &lt; 90  white  (healthy)
 *   readout &gt;= 90  red    (excess)
 * </pre>
 * What D-030 fixes is <em>what number a given body state produces</em>. Before, a full store
 * mapped to 100 and therefore drew the red full-width bar — so a well-fed body looked toxic.
 * The fix is a per-row safe floor and safe ceiling:
 *
 * <ul>
 *   <li>fraction at the safe floor  → readout 10</li>
 *   <li>fraction at the safe ceiling → readout 70</li>
 *   <li>fraction above the ceiling   → ramps toward 100, and the bar turns red</li>
 * </ul>
 *
 * <p>With defaults of 0.1 and 0.7, a body at 70% of capacity reads 70 (white, healthy) and a
 * body at 100% reads 100 (red, excess). A body at 0% reads 0 (red, empty). The middle of the
 * safe band — 40% — reads 40, which lands on the fourth white segment, the same as the original
 * screen's midpoint.
 *
 * <p>One mapping for all rows, deliberately. Per-row floors and ceilings are a future refinement
 * (sodium's toxicity ceiling is far lower than protein's safe ceiling, and a single curve would
 * misread one of them), but shipping two curves now would be inventing values with no source.
 * The uniform curve is the one thing every row can agree is true: the safe band is the middle
 * third of the store.
 *
 * <p>Not clamped above 1.0. A body genuinely over capacity — an intake average twice its target,
 * a sodium store past its toxicity ceiling — must read over 100 conceptually and be drawn red,
 * which is the whole point of the excess end of the bar.
 */
public final class DisplayScale {

    /** Fraction of capacity that maps to readout 10 (the safe floor). */
    public static final double SAFE_FLOOR_FRACTION = 0.1;

    /** Fraction of capacity that maps to readout 70 (the safe ceiling). */
    public static final double SAFE_CEILING_FRACTION = 0.7;

    private DisplayScale() {}

    /**
     * Convert a fraction of store to a 0–100 readout.
     *
     * <p>Negative fractions are treated as 0; a NaN or infinite fraction yields 0 rather than
     * propagating, because a row whose amount could not be measured must draw nothing.
     *
     * @param fraction amount / capacity, or an intake ratio (grams per day / target)
     * @return readout in the range 0–100, unbounded above for genuine excess
     */
    public static double toReadout(double fraction) {
        if (Double.isNaN(fraction) || Double.isInfinite(fraction) || fraction <= 0) return 0.0;

        if (fraction <= SAFE_FLOOR_FRACTION) {
            return 10.0 * fraction / SAFE_FLOOR_FRACTION;
        }
        if (fraction >= SAFE_CEILING_FRACTION) {
            // At the ceiling → 70. Above it, ramp toward 100 at the same slope the safe band
            // uses, so a body 20 points over ceiling reads 90 and flips the bar red exactly
            // where the original screen's bar4 threshold sits.
            double excess = (fraction - SAFE_CEILING_FRACTION)
                    / (1.0 - SAFE_CEILING_FRACTION);
            return 70.0 + 30.0 * Math.min(1.0, excess);
        }
        // Inside the safe band: 10 → 70.
        return 10.0 + 60.0
                * (fraction - SAFE_FLOOR_FRACTION)
                / (SAFE_CEILING_FRACTION - SAFE_FLOOR_FRACTION);
    }
}