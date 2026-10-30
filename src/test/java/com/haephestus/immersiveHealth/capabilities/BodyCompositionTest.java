package com.haephestus.immersiveHealth.capabilities;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Body composition: the derived readouts, the two dynamics that move it, and the BMI bands behind
 * the composition consequences (D-061, D-065).
 *
 * <p>Pure — a plain {@code new BodyComposition()} with no Forge context, the same reason
 * {@link Nutrition} keeps its defaults out of {@code IHConfig}.
 */
public class BodyCompositionTest {

    private static final double EPS = 1e-6;

    @Test
    @DisplayName("a fresh body is a well-fed adult whose BMI reads normal")
    void defaultsReadNormal() {
        BodyComposition c = new BodyComposition();
        // 54.6 kg fat-free + 15.4 kg fat = 70.0 kg, at 1.75 m.
        assertEquals(70.0, c.getTotalMassKg(), 1e-6);
        assertEquals(0.22, c.getBodyFatFraction(), EPS);
        assertEquals(70.0 / (1.75 * 1.75), c.getBmi(), 1e-6);
        // Both consequences start at zero for the default body.
        assertEquals(0.0, c.underweightSeverity(), EPS);
        assertEquals(0.0, c.obesitySeverity(), EPS);
    }

    @Test
    @DisplayName("mass and BMI follow the fat mass, which is why the fat-free base is the injected half")
    void bmiIsMassOverHeightSquared() {
        BodyComposition c = new BodyComposition();
        c.setHeightMeters(2.0);
        assertEquals(c.getTotalMassKg() / 4.0, c.getBmi(), 1e-6);

        c.setHeightMeters(0.0);
        assertEquals(0.0, c.getBmi(), 0, "an unset height has no BMI rather than a divide artefact");
    }

    @Test
    @DisplayName("eating past what the pools can store adds fat mass and BMI")
    void surplusRaisesMassAndBmi() {
        BodyComposition c = new BodyComposition();
        double massBefore = c.getTotalMassKg();
        double bmiBefore = c.getBmi();

        c.gainAdiposeFromKcal(BodyComposition.KCAL_PER_KG_BODY_FAT); // 1 kg of fat

        assertEquals(massBefore + 1.0, c.getTotalMassKg(), 1e-6);
        assertTrue(c.getBmi() > bmiBefore);
        assertTrue(c.underweightSeverity() == 0.0);
        assertTrue(c.obesitySeverity() >= 0.0);
    }

    @Test
    @DisplayName("spending the fat reserve loses mass, and cannot burn below the essential-fat floor")
    void deficitLosesMassAndFloors() {
        BodyComposition c = new BodyComposition();
        double before = c.getTotalMassKg();

        c.loseAdiposeFromKcal(BodyComposition.KCAL_PER_KG_BODY_FAT); // 1 kg
        assertEquals(before - 1.0, c.getTotalMassKg(), 1e-6);

        // Repeated spending cannot empty the body: essential fat has a floor.
        for (int i = 0; i < 10000; i++) {
            c.loseAdiposeFromKcal(BodyComposition.KCAL_PER_KG_BODY_FAT);
        }
        assertEquals(BodyComposition.MIN_BODY_FAT_FRACTION, c.getBodyFatFraction(), EPS);
        assertTrue(c.getTotalMassKg() > c.getFatFreeMassKg(), "a body always keeps some fat mass");
    }

    @Test
    @DisplayName("a body below 18.5 BMI grades the underweight consequence")
    void underweightBandRamps() {
        BodyComposition c = new BodyComposition();
        c.setHeightMeters(2.0);   // 70 / 4 = 17.5
        double bmi = c.getBmi();
        assertTrue(bmi < BodyComposition.BMI_UNDERWEIGHT);

        double expected = (18.5 - bmi) / (18.5 - 15.0);
        assertEquals(expected, c.underweightSeverity(), 1e-6);
        assertEquals(0.0, c.obesitySeverity(), 0);

        // A taller body, same mass: thinner still, severity higher but capped at 1.
        c.setHeightMeters(3.0);
        assertTrue(c.getBmi() < BodyComposition.BMI_SEVERE_THINNESS);
        assertEquals(1.0, c.underweightSeverity(), EPS);
    }

    @Test
    @DisplayName("a body above 25 BMI grades the obesity consequence")
    void obesityBandRamps() {
        BodyComposition c = new BodyComposition();
        c.setHeightMeters(1.5);   // 70 / 2.25 = 31.11
        double bmi = c.getBmi();
        assertTrue(bmi > BodyComposition.BMI_OVERWEIGHT);

        double expected = (bmi - 25.0) / (40.0 - 25.0);
        assertEquals(expected, c.obesitySeverity(), 1e-6);
        assertEquals(0.0, c.underweightSeverity(), 0);

        c.setHeightMeters(1.3);   // far past 40
        assertTrue(c.getBmi() > BodyComposition.BMI_SEVERE_OBESITY);
        assertEquals(1.0, c.obesitySeverity(), EPS);
    }

    @Test
    @DisplayName("the composition state round-trips through NBT")
    void nbtRoundTrip() {
        BodyComposition a = new BodyComposition();
        a.setBodyFatFraction(0.40);
        a.setFatFreeMassKg(60.0);
        a.setHeightMeters(1.80);

        BodyComposition b = new BodyComposition();
        b.loadNBTData(a.serializeNBT());

        assertEquals(a.getBodyFatFraction(), b.getBodyFatFraction(), EPS);
        assertEquals(a.getFatFreeMassKg(), b.getFatFreeMassKg(), EPS);
        assertEquals(a.getHeightMeters(), b.getHeightMeters(), EPS);
        assertEquals(a.getBmi(), b.getBmi(), EPS);
    }

    @Test
    @DisplayName("an empty tag loads the baseline, not a spent body")
    void missingTagMeansBaseline() {
        BodyComposition c = new BodyComposition();
        c.loadNBTData(new net.minecraft.nbt.CompoundTag());
        assertEquals(BodyComposition.DEFAULT_BODY_FAT_FRACTION, c.getBodyFatFraction(), EPS);
        assertEquals(BodyComposition.DEFAULT_FAT_FREE_MASS_KG, c.getFatFreeMassKg(), EPS);
        assertEquals(BodyComposition.DEFAULT_HEIGHT_METERS, c.getHeightMeters(), EPS);
    }

    @Test
    @DisplayName("an absent field in an older save keeps the body's own value, never zeros it")
    void absentFieldKeepsCurrentValue() {
        BodyComposition c = new BodyComposition();
        c.setBodyFatFraction(0.40);
        c.setFatFreeMassKg(48.0);
        net.minecraft.nbt.CompoundTag partial = new net.minecraft.nbt.CompoundTag();
        partial.putDouble("fatFreeMassKg", 61.0);
        c.loadNBTData(partial);
        assertEquals(61.0, c.getFatFreeMassKg(), EPS);
        assertEquals(0.40, c.getBodyFatFraction(), EPS);
        assertEquals(BodyComposition.DEFAULT_HEIGHT_METERS, c.getHeightMeters(), EPS);
    }

    @Test
    @DisplayName("composition survives death the way a life-story state should")
    void copyFromCarriesAllThree() {
        BodyComposition a = new BodyComposition();
        a.setBodyFatFraction(0.35);
        a.setFatFreeMassKg(50.0);
        a.setHeightMeters(1.60);

        BodyComposition b = new BodyComposition();
        b.copyFrom(a);

        assertEquals(a.getBodyFatFraction(), b.getBodyFatFraction(), EPS);
        assertEquals(a.getFatFreeMassKg(), b.getFatFreeMassKg(), EPS);
        assertEquals(a.getHeightMeters(), b.getHeightMeters(), EPS);
    }
}
