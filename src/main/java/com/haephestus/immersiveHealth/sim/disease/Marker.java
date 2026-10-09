package com.haephestus.immersiveHealth.sim.disease;

/**
 * The twelve biochemical readouts the pathological examination table shows, promoted from the
 * placeholder {@link com.haephestus.immersiveHealth.sim.Biomarkers} into real computed values.
 *
 * <p>The names are the panel's clinical labels, kept verbatim from the screen port so the twelve
 * LCDs do not have to be re-mapped. What each one <em>means</em> for a diagnosis is the point:
 * <ul>
 *   <li>{@link #NEUTROPHILS} — bacterial response; rises with a pyogenic infection.</li>
 *   <li>{@link #LYMPHOCYTES} — viral response; rises with a viral infection.</li>
 *   <li>{@link #OSMOTIC_PRESSURE} — hydration/electrolyte balance; drifts with sepsis and fluid loss.</li>
 *   <li>{@link #LIQUIDITY} — how thin the blood is; falls with haemorrhage.</li>
 *   <li>{@link #COMPLETE_BLOOD_COUNT} — a non-specific "something is wrong" index.</li>
 *   <li>{@link #CARCINOEMBRYONIC_ANTIGEN} — neoplastic marker; silent until that cause exists.</li>
 *   <li>{@link #BASAL_FLOW} — systemic inflammation / metabolic activity.</li>
 *   <li>{@link #HORMONES} — endocrine disturbance; the iodine and metabolic axis.</li>
 *   <li>{@link #IMMUNOGLOBULIN_G} — antibody; rises with an active infection.</li>
 *   <li>{@link #IMMUNOGLOBULIN_D} — antibody; chronic and parasitic states.</li>
 *   <li>{@link #FOAM} — lipid-laden macrophage proxy; neoplastic marker, silent for now.</li>
 *   <li>{@link #PARASITES} — parasite load; silent until {@link Cause#PARASITIC} exists.</li>
 * </ul>
 *
 * <p>Not every marker has a live driver in the first slice — that is stated here rather than
 * hidden, and it is the reason the placeholder {@code ZEROED} record could be replaced at all
 * without inventing drivers for all twelve. The ones with no cause yet stay at a real computed
 * zero rather than a fake reading.
 */
public enum Marker {
    NEUTROPHILS,
    LYMPHOCYTES,
    OSMOTIC_PRESSURE,
    LIQUIDITY,
    COMPLETE_BLOOD_COUNT,
    CARCINOEMBRYONIC_ANTIGEN,
    BASAL_FLOW,
    HORMONES,
    IMMUNOGLOBULIN_G,
    IMMUNOGLOBULIN_D,
    FOAM,
    PARASITES
}
