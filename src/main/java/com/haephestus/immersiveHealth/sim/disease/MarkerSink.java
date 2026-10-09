package com.haephestus.immersiveHealth.sim.disease;

/**
 * Accumulates a disease's contribution to a blood marker.
 *
 * <p>Mirror of {@link SyndromeSink} for the twelve examination-table readouts. Kept separate
 * because the two aggregate differently: syndromes are presentations and combine as a fuzzy-OR,
 * markers are intensities that add and saturate. Two interfaces make that difference visible at
 * the call site instead of hidden behind one method that means two things.
 */
public interface MarkerSink {

    /**
     * Adds an amount to a marker.
     *
     * @param marker the marker being raised
     * @param amount the contribution, 0..1-ish; values &le; 0 are ignored
     */
    void add(Marker marker, double amount);
}
