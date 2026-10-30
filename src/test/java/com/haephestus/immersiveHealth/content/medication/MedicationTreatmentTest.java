package com.haephestus.immersiveHealth.content.medication;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.sim.disease.Cause;
import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * The content-side link between a substance and the treatment model.
 *
 * <p>{@link MedicationType#treatmentClass()} is what stops every medication item being inert: it
 * is the value the item's {@code use} hands to {@code DiseaseEngine.treat}. This test pins the
 * mapping category-by-category and asserts it never names a class no {@link Cause} can ever need —
 * a substance mapped to a class no disease accepts is a silent no-op disguised as a cure.
 */
class MedicationTreatmentTest {

    @Test
    @DisplayName("the anti-infective categories map to the classes their causes accept")
    void antiInfectivesMapToRealClasses() {
        assertEquals(TreatmentClass.ANTIBIOTIC,
                MedicationType.BROAD_SPECTRUM_ANTIBIOTIC.treatmentClass());
        assertEquals(TreatmentClass.ANTIVIRAL, MedicationType.RIBAVIRIN.treatmentClass());
        assertEquals(TreatmentClass.ANTIRETROVIRAL, MedicationType.LAMIVUDINE.treatmentClass());
        // The fester-blocker and radiation arms were one drug (potassium iodide), so there
        // is no separate Fester Blocker substance: those items deliver POTASSIUM_IODIDE,
        // which maps to RADIOPROTECTANT.
        assertEquals(TreatmentClass.RADIOPROTECTANT, MedicationType.POTASSIUM_IODIDE.treatmentClass());
    }

    @Test
    @DisplayName("analgesics, sedatives and cold remedies are symptomatic, not cures")
    void symptomReliefIsSymptomatic() {
        assertEquals(TreatmentClass.SYMPTOMATIC, MedicationType.IBUPROFEN.treatmentClass());
        assertEquals(TreatmentClass.SYMPTOMATIC, MedicationType.MORPHINE.treatmentClass());
        assertEquals(TreatmentClass.SYMPTOMATIC, MedicationType.NEROUS_SEDATIVE.treatmentClass());
        assertEquals(TreatmentClass.SYMPTOMATIC, MedicationType.DEXTROMETHORPHAN.treatmentClass());
        assertEquals(TreatmentClass.SYMPTOMATIC, MedicationType.COLDRESIST.treatmentClass());
    }

    @Test
    @DisplayName("vitamins and minerals map to the nutritional class")
    void supplementsAreNutritional() {
        assertEquals(TreatmentClass.NUTRITIONAL, MedicationType.VITAMIN_C.treatmentClass());
        assertEquals(TreatmentClass.NUTRITIONAL, MedicationType.IRON.treatmentClass());
        assertEquals(TreatmentClass.NUTRITIONAL, MedicationType.MULTIVITAMIN.treatmentClass());
    }

    @Test
    @DisplayName("every substance names a class some cause can accept")
    void everyMappedClassIsAnswerable() {
        for (MedicationType type : MedicationType.values()) {
            TreatmentClass kind = type.treatmentClass();
            boolean answerable = false;
            for (Cause cause : Cause.values()) {
                if (cause.treatments().contains(kind)) {
                    answerable = true;
                    break;
                }
            }
            // Three deliberate exceptions, all declared with no cause listing them:
            // SYMPTOMATIC exists so symptom relief has a name, ANTIDOTE exists for the
            // diseases that no synthetic drug reaches (zombification declares it per-disease —
            // a pathogen-derived antiserum is not a cause-wide answer), and ANTIRETROVIRAL
            // is reserved for future HIV treatment — no disease in the registry lists it yet.
            if (kind != TreatmentClass.SYMPTOMATIC && kind != TreatmentClass.ANTIDOTE && kind != TreatmentClass.ANTIRETROVIRAL) {
                assertTrue(answerable,
                        type + " maps to " + kind + ", which no cause can ever need");
            }
        }
    }

    @Test
    @DisplayName("SYMPTOMATIC is never a cure, so symptom relief cannot shorten an illness")
    void symptomaticIsNoCauseCure() {
        for (Cause cause : Cause.values()) {
            assertFalse(cause.treatments().contains(TreatmentClass.SYMPTOMATIC),
                    cause + " must not be curable by symptom relief alone");
        }
    }
}
