package com.haephestus.immersiveHealth.sim;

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
 *
 * <p><b>Each row carries its own safe floor and safe ceiling</b>, as fractions of its capacity.
 * This is what makes D-030 work rather than a uniform curve: the ceiling is where a row's number
 * may legitimately go red, and for anything that is not genuinely toxic in excess the ceiling is
 * {@code 1.0}, so a full store can never reach red. Water-soluble vitamins carry {@code 1.0};
 * sodium carries its own toxicity ceiling ({@link com.haephestus.immersiveHealth.capabilities.Micronutrients}).
 * A separate "can go red at the top" boolean is deliberately <em>not</em> provided: it could
 * disagree with the number that drives the colour, so {@code redWhenHigh} <em>is</em>
 * {@code ceiling < 1.0} and nothing else.
 *
 * <p>Three anchors, and the arithmetic for {@code f = amount / capacity}:
 * <ul>
 *   <li>{@code f} at the safe floor  → readout 10 (top of the red low band)</li>
 *   <li>{@code f} at the safe ceiling → readout 70 (full, healthy, white)</li>
 *   <li>{@code f} above the ceiling   → ramps toward 100 and the bar turns red</li>
 * </ul>
 * With the defaults (floor {@code 0.1}, ceiling {@code 1.0}) a store at 10% reads 10 (red), a
 * store at 55% reads 50 (white), and a full store reads 70 (white). The excess branch is
 * unreachable at ceiling {@code 1.0}, which is the point: a non-toxic row cannot render as excess
 * no matter how full it is.
 *
 * <p>This is pure arithmetic with no Minecraft types, so it lives in {@code sim} and is testable
 * in plain JUnit — see {@code DisplayScaleTest}, which pins the three anchors and the regression
 * that no row can reach red at {@code f == 1.0} with {@code ceiling == 1.0} (D-030).
 */
public final class DisplayScale {

    /** Safe floor used when a row does not name its own: deficiency begins at the bottom tenth. */
    public static final double DEFAULT_SAFE_FLOOR = 0.1;

    /**
     * Safe ceiling used when a row does not name its own. {@code 1.0} means "a full store is
     * safe", so the common case — every macro, every vitamin — cannot go red at the top.
     */
    public static final double DEFAULT_SAFE_CEILING = 1.0;

    private DisplayScale() {}

    /** Readout for a row with no named band (floor {@value #DEFAULT_SAFE_FLOOR}, ceiling 1.0). */
    public static double toReadout(double fraction) {
        return toReadout(fraction, DEFAULT_SAFE_FLOOR, DEFAULT_SAFE_CEILING);
    }

    /**
     * Convert a fraction of store to a 0–100 readout against a row's own safe band.
     *
     * <p>Negative fractions are treated as 0; a NaN or infinite fraction yields 0 rather than
     * propagating, because a row whose amount could not be measured must draw nothing.
     *
     * @param fraction    amount / capacity, or an intake ratio (grams per day / target)
     * @param safeFloor   fraction mapped to readout 10
     * @param safeCeiling fraction mapped to readout 70; {@code 1.0} means the row cannot go red
     * @return readout in the range 0–100, unbounded above for genuine excess
     */
    public static double toReadout(double fraction, double safeFloor, double safeCeiling) {
        if (Double.isNaN(fraction) || Double.isInfinite(fraction) || fraction <= 0) return 0.0;

        double floor = clamp01(safeFloor);
        double ceiling = clamp01(safeCeiling);
        if (ceiling <= floor) {
            // Degenerate band (an unwritten or corrupt ceiling): fall back to the defaults
            // rather than dividing by zero and painting the row NaN.
            floor = DEFAULT_SAFE_FLOOR;
            ceiling = DEFAULT_SAFE_CEILING;
        }

        if (fraction <= floor) {
            return 10.0 * fraction / floor;
        }
        if (fraction <= ceiling) {
            return 30.0 + 40.0 * (fraction - floor) / (ceiling - floor);
        }
        double excess = (fraction - ceiling) / (1.0 - ceiling);
        return 70.0 + 30.0 * Math.min(1.0, excess);
    }

    private static double clamp01(double value) {
        if (Double.isNaN(value)) return 0.0;
        return Math.max(0.0, Math.min(1.0, value));
    }
}
