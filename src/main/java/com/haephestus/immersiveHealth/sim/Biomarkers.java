package com.haephestus.immersiveHealth.sim;

/**
 * Placeholder immune/biochemical marker readings, shaped for the disease model that does not
 * exist yet.
 *
 * <p><b>Every reading here is a lie and is labelled as one.</b> They are structural, not
 * clinical: the examination table needs twelve readouts wired to <em>something</em> so the
 * screen can be ported and laid out before the model that produces real values is written.
 *
 * <p>Deliberately not a "not modelled" sentinel of {@code NaN} or {@code -1} per column: those
 * render as blank or as garbage, which reads as a broken screen rather than an unfinished one.
 * A literal {@code 0} is a value a machine with no model behind it can honestly report.
 *
 * <p>When the disease model lands it replaces {@link #of} wholesale. Nothing should branch on
 * these values yet.
 */
public record Biomarkers(int neutrophils, int lymphocytes, int osmoticPressure,
                         int liquidity, int completeBloodCount, int carcinoEmbryonicAntigen,
                         int basalFlow, int hormones, int immunoglobulinG,
                         int immunoglobulinD, int foam, int parasites) {

    /** All twelve readouts zeroed. The state the examination table reports until modelled. */
    public static final Biomarkers ZEROED = new Biomarkers(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

    public static Biomarkers of() { return ZEROED; }

    /** Readouts in display order, one per LCD on the examination table. */
    public int[] asDisplayOrder() {
        return new int[]{neutrophils, lymphocytes, osmoticPressure, liquidity,
                completeBloodCount, carcinoEmbryonicAntigen, basalFlow, hormones,
                immunoglobulinG, immunoglobulinD, foam, parasites};
    }
}
