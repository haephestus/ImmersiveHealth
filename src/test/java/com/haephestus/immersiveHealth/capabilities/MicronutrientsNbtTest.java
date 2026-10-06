package com.haephestus.immersiveHealth.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.haephestus.immersiveHealth.capabilities.Micronutrients.Micronutrient;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MicronutrientsNbtTest {

    private static final double EPS = 1.0E-9;

    @Test
    @DisplayName("a fresh body has every store full")
    void defaultsAreFull() {
        Micronutrients m = new Micronutrients();
        for (Micronutrient n : Micronutrient.values()) {
            assertEquals(n.defaultMax(), m.get(n), EPS, n + " should start full");
            assertFalse(m.isDeficient(n));
        }
    }

    @Test
    @DisplayName("NBT round-trips every value and maximum")
    void roundTrips() {
        Micronutrients m = new Micronutrients();
        m.set(Micronutrient.IRON, 4.0);
        m.set(Micronutrient.B12, 0.0005);
        m.setMax(Micronutrient.FOLATE, 0.8);

        Micronutrients reloaded = new Micronutrients();
        reloaded.loadNBTData(m.serializeNBT());

        for (Micronutrient n : Micronutrient.values()) {
            assertEquals(m.get(n), reloaded.get(n), EPS, n + " value");
            assertEquals(m.getMax(n), reloaded.getMax(n), EPS, n + " max");
        }
    }

    @Test
    @DisplayName("B12 survives the round trip at its real magnitude")
    void b12Survives() {
        // 0.0024 mg is the true daily requirement and looks like a typo. It is the number
        // that makes the store comparable to the others, and it must not be truncated to zero
        // by a float somewhere in the save path.
        Micronutrients m = new Micronutrients();
        m.set(Micronutrient.B12, 0.000001);

        Micronutrients reloaded = new Micronutrients();
        reloaded.loadNBTData(m.serializeNBT());

        assertEquals(0.000001, reloaded.get(Micronutrient.B12), 1.0E-12);
    }

    @Test
    @DisplayName("a value above its own max loads clamped, not unclamped")
    void loadsClamped() {
        // Not hypothetical: the balance pass lowers store depths, and a save written before
        // that lands would otherwise sit above its new max forever. Same bug Nutrition had.
        Micronutrients m = new Micronutrients();
        m.setMax(Micronutrient.IRON, 18.0);
        m.set(Micronutrient.IRON, 18.0);

        Micronutrients reloaded = new Micronutrients();
        reloaded.loadNBTData(m.serializeNBT());
        reloaded.setMax(Micronutrient.IRON, 5.0);

        assertEquals(5.0, reloaded.get(Micronutrient.IRON), EPS,
                "shrinking the store must clamp the value down with it");
    }

    @Test
    @DisplayName("a tag missing a nutrient loads as full, not empty")
    void missingTagMeansFull() {
        // A fresh world or an older save must not load as a body that is already anaemic.
        Micronutrients reloaded = new Micronutrients();
        reloaded.loadNBTData(new net.minecraft.nbt.CompoundTag());

        for (Micronutrient n : Micronutrient.values()) {
            assertEquals(n.defaultMax(), reloaded.get(n), EPS, n.toString());
        }
    }

    @Test
    @DisplayName("deficiency is flat until onset, then ramps to 1 as the store empties")
    void deficiencyRamps() {
        Micronutrients m = new Micronutrients();
        m.setMax(Micronutrient.IRON, 10.0);

        m.set(Micronutrient.IRON, 10.0);
        assertEquals(0.0, m.deficiencySeverity(Micronutrient.IRON), EPS);

        m.set(Micronutrient.IRON, 2.0); // exactly at onset
        assertEquals(0.0, m.deficiencySeverity(Micronutrient.IRON), EPS);

        m.set(Micronutrient.IRON, 1.0); // halfway down the ramp
        assertEquals(0.5, m.deficiencySeverity(Micronutrient.IRON), EPS);

        m.set(Micronutrient.IRON, 0.0);
        assertEquals(1.0, m.deficiencySeverity(Micronutrient.IRON), EPS);
        assertTrue(m.isDeficient(Micronutrient.IRON));
    }

    @Test
    @DisplayName("stores are independent — draining iron does not anaemia you via folate")
    void storesAreIndependent() {
        Micronutrients m = new Micronutrients();
        m.set(Micronutrient.IRON, 0);

        assertTrue(m.isDeficient(Micronutrient.IRON));
        assertFalse(m.isDeficient(Micronutrient.FOLATE));
        assertFalse(m.isDeficient(Micronutrient.B12));
        assertFalse(m.isDeficient(Micronutrient.THIAMIN));
        assertEquals(1.0, m.worstDeficiency(), EPS);
    }

    @Test
    @DisplayName("the default drains empty a full store in three Minecraft days")
    void defaultsDrainInThreeDays() {
        // pool / drain should be 72000 ticks = 3 days at 24000 ticks/day, for every nutrient.
        // A store that lasts a real-world timescale is one no player will ever observe.
        assertStoreDays(Micronutrient.IRON, Micronutrients.BASE_IRON_DRAIN);
        assertStoreDays(Micronutrient.FOLATE, Micronutrients.BASE_FOLATE_DRAIN);
        assertStoreDays(Micronutrient.B12, Micronutrients.BASE_B12_DRAIN);
        assertStoreDays(Micronutrient.THIAMIN, Micronutrients.BASE_THIAMIN_DRAIN);
        assertStoreDays(Micronutrient.VITAMIN_C, Micronutrients.BASE_VITAMIN_C_DRAIN);
        assertStoreDays(Micronutrient.VITAMIN_A, Micronutrients.BASE_VITAMIN_A_DRAIN);
        assertStoreDays(Micronutrient.VITAMIN_D, Micronutrients.BASE_VITAMIN_D_DRAIN);
        assertStoreDays(Micronutrient.VITAMIN_E, Micronutrients.BASE_VITAMIN_E_DRAIN);
        assertStoreDays(Micronutrient.MAGNESIUM, Micronutrients.BASE_MAGNESIUM_DRAIN);
        assertStoreDays(Micronutrient.POTASSIUM, Micronutrients.BASE_POTASSIUM_DRAIN);
        assertStoreDays(Micronutrient.CALCIUM, Micronutrients.BASE_CALCIUM_DRAIN);
        assertStoreDays(Micronutrient.PHOSPHORUS, Micronutrients.BASE_PHOSPHORUS_DRAIN);
        assertStoreDays(Micronutrient.ZINC, Micronutrients.BASE_ZINC_DRAIN);
        assertStoreDays(Micronutrient.IODINE, Micronutrients.BASE_IODINE_DRAIN);
    }

    private static void assertStoreDays(Micronutrient n, double drainPerTick) {
        double ticks = n.defaultMax() / drainPerTick;
        assertEquals(72000.0, ticks, 1.0, n + " should hold a three-day store");
    }

    @Test
    @DisplayName("draining never goes negative and never blocks at zero")
    void drainClampsAtZero() {
        Micronutrients m = new Micronutrients();
        for (int i = 0; i < 10; i++) {
            for (Micronutrient n : Micronutrient.values()) {
                m.drain(n, 1000);
            }
        }
        for (Micronutrient n : Micronutrient.values()) {
            assertEquals(0.0, m.get(n), EPS, n + " must floor at zero, not go negative");
        }
    }

    @Test
    @DisplayName("intake is capped at the store depth")
    void intakeIsCapped() {
        Micronutrients m = new Micronutrients();
        m.set(Micronutrient.IRON, 0);
        m.add(Micronutrient.IRON, 9999);
        assertEquals(Micronutrients.DEFAULT_MAX_IRON, m.get(Micronutrient.IRON), EPS);
    }

    @Test
    @DisplayName("stores survive death, so dying is not a cure")
    void storesSurviveDeath() {
        Micronutrients m = new Micronutrients();
        m.set(Micronutrient.IRON, 0.5);

        Micronutrients after = new Micronutrients();
        after.copyFrom(m);

        assertEquals(0.5, after.get(Micronutrient.IRON), EPS,
                "respawning full would be a free refill of every deficiency");
    }

    @Test
    @DisplayName("every nutrient names the syndrome its deficiency causes")
    void everyNutrientNamesItsSyndrome() {
        // The examination table renders this text, which is why it lives next to the number
        // rather than in a lang file.
        for (Micronutrient n : Micronutrient.values()) {
            assertFalse(n.syndrome().isBlank(), n + " must name its deficiency syndrome");
            assertFalse(n.display().isBlank(), n + " must have a display name");
        }
    }
}
