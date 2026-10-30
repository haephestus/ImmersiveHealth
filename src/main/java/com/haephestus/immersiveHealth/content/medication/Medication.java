package com.haephestus.immersiveHealth.content.medication;

/**
 * Marker plus metadata for a per-substance medication item.
 *
 * <p>Implemented by both {@link MedicationItem} (a static item model) and
 * {@link GeoMedicationItem} (a GeckoLib geo model). Callers that only need to ask
 * "is this a medication?" — {@code content.MedicalItems.isMedical}, and through it the
 * medkit slot filter — test this one type instead of enumerating the concrete classes
 * or caring which renderer an item happens to use.
 *
 * <p>This is the other half of the D-071 reversal: the substance is the item, so the
 * identity lives on the item, not in a stack tag.
 */
public interface Medication {

    /**
     * The active substance, or {@code null} for a generic container that carries no
     * specific pharmacology (for example {@code emptymedicinebottle}, {@code alcohol}).
     */
    MedicationType type();

    /** The physical form. Never {@code null}; it is a property of the item itself. */
    Form form();
}
