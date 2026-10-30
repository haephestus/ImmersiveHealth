package com.haephestus.immersiveHealth.capabilities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.nbt.CompoundTag;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Storage, clamping and — the part that silently matters — the three different lifetimes of
 * {@link Respiration}'s four fields.
 *
 * <p>A round-trip bug or a wrong copy field is invisible until a player loses days of acclimatization
 * to a relog or, worse, respawns still wearing their last dive's bends. These tests make each of the
 * three lifetimes executable: what survives a relog, what survives death, and what survives neither.
 */
class RespirationNbtTest {

    private static final double EPS = 1.0E-9;

    private static Respiration dived() {
        Respiration r = new Respiration();
        r.setAcclimatization(0.6);
        r.setLungDamage(0.3);
        r.setNitrogenLoad(0.8);
        r.setDecompressionTicks(400);
        return r;
    }

    // ---- defaults and clamping --------------------------------------------------------------

    @Test
    @DisplayName("a fresh body starts clean and unadapted")
    void freshBodyIsClean() {
        Respiration r = new Respiration();
        assertEquals(0.0, r.acclimatization(), EPS);
        assertEquals(0.0, r.lungDamage(), EPS);
        assertEquals(0.0, r.nitrogenLoad(), EPS);
        assertEquals(0, r.decompressionTicks());
    }

    @Test
    @DisplayName("fractions clamp to 0..1 and decompression never goes negative")
    void valuesClamp() {
        Respiration r = new Respiration();
        r.setAcclimatization(5.0);
        r.setLungDamage(-5.0);
        r.setNitrogenLoad(2.0);
        r.setDecompressionTicks(-10);
        assertEquals(1.0, r.acclimatization(), EPS);
        assertEquals(0.0, r.lungDamage(), EPS);
        assertEquals(1.0, r.nitrogenLoad(), EPS);
        assertEquals(0, r.decompressionTicks());
    }

    @Test
    @DisplayName("add saturates at both ends, so healing cannot go below 0 or damage above 1")
    void addSaturates() {
        Respiration r = new Respiration();
        r.addLungDamage(5.0);
        assertEquals(1.0, r.lungDamage(), EPS);
        r.addLungDamage(-5.0);
        assertEquals(0.0, r.lungDamage(), EPS);
    }

    @Test
    @DisplayName("aging the bends stops at zero")
    void tickDecompressionFloorsAtZero() {
        Respiration r = new Respiration();
        r.setDecompressionTicks(2);
        r.tickDecompression();
        r.tickDecompression();
        r.tickDecompression();
        assertEquals(0, r.decompressionTicks());
    }

    // ---- persistence: relog keeps acclimatization + lung damage, drops the session ----------

    @Test
    @DisplayName("acclimatization and lung damage survive a round trip")
    void roundTripsPersistentFields() {
        Respiration original = dived();
        Respiration restored = new Respiration();
        restored.loadNBTData(original.serializeNBT());
        assertEquals(0.6, restored.acclimatization(), EPS);
        assertEquals(0.3, restored.lungDamage(), EPS);
    }

    @Test
    @DisplayName("nitrogen load and the bends are NOT written to NBT — a relog is a fresh dive")
    void sessionFieldsAreNotPersisted() {
        Respiration original = dived();
        Respiration restored = new Respiration();
        restored.loadNBTData(original.serializeNBT());
        assertEquals(0.0, restored.nitrogenLoad(), EPS, "nitrogen must not survive a relog");
        assertEquals(0, restored.decompressionTicks(), "the bends must not survive a relog");
    }

    // ---- death: acclimatization carries, the wound and the session do not --------------------

    @Test
    @DisplayName("copyFrom carries acclimatization only — the field a respawn should keep")
    void copyFromCarriesAcclimatizationOnly() {
        Respiration original = dived();
        Respiration copy = new Respiration();
        copy.copyFrom(original);

        assertEquals(0.6, copy.acclimatization(), EPS, "acclimatization is a life-story stat");
        assertEquals(0.0, copy.lungDamage(), EPS, "lung damage is a wound; a fresh body has fresh lungs");
        assertEquals(0.0, copy.nitrogenLoad(), EPS, "nitrogen is a session");
        assertEquals(0, copy.decompressionTicks(), "the bends are a session");
    }
}
