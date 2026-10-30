package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.sim.BloodPanel;
import com.haephestus.immersiveHealth.sim.Starvation;
import com.haephestus.immersiveHealth.sim.disease.Syndromes;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Wire round trip for the examination panel.
 *
 * <p>This class exists because the codec shipped without one and was broken in a way no other
 * test could see: {@code read} used {@code new ArrayList<>(count)} — which sets capacity, not
 * size — and then looped on {@code size()}, so it read zero rows and left the buffer sitting on
 * row data. Every subsequent field parsed from the wrong offset, which surfaced as an empty
 * table and a muscle-wasting figure of 9223372036854775807%. The pure {@code sim} tests all
 * passed, because {@code sim} never touches the wire.
 */
class BloodPanelCodecTest {

    private static FriendlyByteBuf buffer() {
        return new FriendlyByteBuf(Unpooled.buffer());
    }

    private static BloodPanel roundTrip(BloodPanel panel) {
        FriendlyByteBuf buf = buffer();
        try {
            BloodPanelCodec.write(buf, panel);
            return BloodPanelCodec.read(buf);
        } finally {
            buf.release();
        }
    }

    private static BloodPanel sample() {
        Nutrition nutrition = new Nutrition();
        nutrition.setProtein(48.25);
        nutrition.setMaxProtein(60.0);
        nutrition.setCarbohydrate(12.0);
        nutrition.setFat(88.5);
        nutrition.setAtrophy(0.37);
        Micronutrients micros = new Micronutrients();
        return BloodPanel.from(nutrition, micros);
    }

    private static BloodPanel syndromeSample() {
        Nutrition nutrition = new Nutrition();
        nutrition.setProtein(48.25);
        nutrition.setMaxProtein(60.0);
        nutrition.setCarbohydrate(12.0);
        nutrition.setFat(88.5);
        nutrition.setAtrophy(0.37);
        return BloodPanel.from(nutrition, new Micronutrients(), null,
                Map.of(Syndromes.SEPSIS.id(), 0.75, Syndromes.RESPIRATORY.id(), 0.4));
    }

    @Test
    @DisplayName("a round trip preserves every row")
    void preservesRows() {
        BloodPanel original = sample();
        BloodPanel decoded = roundTrip(original);

        assertEquals(original.macronutrients().size(), decoded.macronutrients().size(),
                "macro row count survived");
        assertEquals(original.micronutrients().size(), decoded.micronutrients().size(),
                "micro row count survived");

        // The regression this whole class exists for: zero rows used to decode as zero rows.
        assertTrue(decoded.macronutrients().size() > 0, "macros must not decode as empty");
        assertTrue(decoded.micronutrients().size() > 0, "micros must not decode as empty");

        for (int i = 0; i < decoded.macronutrients().size(); i++) {
            BloodPanel.Row a = original.macronutrients().get(i);
            BloodPanel.Row b = decoded.macronutrients().get(i);
            assertEquals(a.translationKey(), b.translationKey());
            assertEquals(a.amount(), b.amount(), 1e-9);
            assertEquals(a.capacity(), b.capacity(), 1e-9);
            assertEquals(a.unit(), b.unit());
            assertEquals(a.safeFloor(), b.safeFloor(), 1e-9, "safe floor survived for " + a.translationKey());
            assertEquals(a.safeCeiling(), b.safeCeiling(), 1e-9,
                    "safe ceiling survived for " + a.translationKey());
        }
    }

    @Test
    @DisplayName("the wire carries each row's own safe band, including sodium's non-default ceiling")
    void preservesSafeBand() {
        BloodPanel decoded = roundTrip(sample());
        BloodPanel.Row sodium = null;
        for (BloodPanel.Row row : decoded.macronutrients()) {
            if (row.translationKey().endsWith("sodium")) sodium = row;
        }
        assertTrue(sodium != null, "sodium row present");
        // Sodium is the one row that may go red at the top (D-030/D-031): its ceiling is below 1.0
        // and the wire must not collapse it to the default, or sodium would silently stop being
        // the toxic-in-excess row.
        assertTrue(sodium.safeCeiling() < 1.0, "sodium's ceiling must survive the wire");
        assertTrue(sodium.toxicInExcess(), "sodium is toxic in excess");
        assertEquals(0.6, sodium.safeCeiling(), 1e-9);
    }

    @Test
    @DisplayName("a round trip preserves values that are not row counts")
    void preservesScalars() {
        BloodPanel decoded = roundTrip(sample());
        assertEquals(0.37, decoded.atrophy(), 1e-9);
        assertTrue(decoded.atrophy() <= 1.0, "atrophy must stay a fraction");
    }

    @Test
    @DisplayName("a round trip preserves the phase")
    void preservesPhase() {
        Nutrition nutrition = new Nutrition();
        nutrition.setProtein(0.0);
        nutrition.setCarbohydrate(0.0);
        nutrition.setFat(0.0);
        BloodPanel decoded = roundTrip(BloodPanel.from(nutrition, new Micronutrients()));
        assertEquals(Starvation.phaseOf(nutrition), decoded.phase());
    }

    @Test
    @DisplayName("the buffer is fully consumed, leaving no unread tail")
    void consumesWholeBuffer() {
        // The real failure mode: read() returning early or miscounting leaves bytes behind, and
        // the *next* field reads them. Asserting on readable bytes pins that down directly.
        FriendlyByteBuf buf = buffer();
        try {
            BloodPanelCodec.write(buf, sample());
            BloodPanelCodec.read(buf);
            assertEquals(0, buf.readableBytes(),
                    "every written byte must be consumed exactly once");
        } finally {
            buf.release();
        }
    }

    @Test
    @DisplayName("an out-of-range atrophy cannot become a huge percentage")
    void clampsHostileDoubles() {
        // What the wire looked like before the fix: fields parsed from the wrong offset,
        // producing an infinity that Math.round turned into Long.MAX_VALUE on screen.
        FriendlyByteBuf buf = buffer();
        try {
            BloodPanelCodec.write(buf, sample());
            // Corrupt the atrophy slot by overwriting the tail with a hostile double.
            buf.setDouble(buf.writerIndex() - 16, Double.POSITIVE_INFINITY);
            BloodPanel decoded = BloodPanelCodec.read(buf);
            assertTrue(decoded.atrophy() >= 0.0 && decoded.atrophy() <= 1.0,
                    "atrophy must be clamped to 0..1 regardless of the wire");
        } finally {
            buf.release();
        }
    }

    @Test
    @DisplayName("B12 is measured in micrograms and does not round to zero")
    void b12IsNotRoundedAway() {
        // Reported as "0.0 / 0.0 mg": B12's max is 0.0024 (2.4 ug) but the panel labelled it mg,
        // so one-decimal formatting printed zero for a completely full store.
        BloodPanel decoded = roundTrip(sample());
        BloodPanel.Row b12 = null;
        for (BloodPanel.Row row : decoded.micronutrients()) {
            if (row.translationKey().endsWith("b12")) b12 = row;
        }
        assertTrue(b12 != null, "B12 row present");
        assertEquals("µg", b12.unit(), "B12 must be labelled in micrograms");
        assertTrue(Math.max(b12.amount(), b12.capacity()) >= 0.002,
                "B12 must not format to 0.0 at panel precision");
    }

    @Test
    @DisplayName("iron and thiamin stay in milligrams")
    void bulkNutrientsStayInMilligrams() {
        BloodPanel decoded = roundTrip(sample());
        for (BloodPanel.Row row : decoded.micronutrients()) {
            String key = row.translationKey();
            if (key.endsWith("iron") || key.endsWith("thiamin") || key.endsWith("folate")) {
                assertEquals("mg", row.unit(), key + " should stay in mg");
            }
        }
    }

    @Test
    @DisplayName("an absurd row count is refused rather than allocated")
    void refusesAbsurdRowCount() {
        FriendlyByteBuf buf = buffer();
        try {
            buf.writeVarInt(Integer.MAX_VALUE);
            assertEquals(List.of(), BloodPanelCodec.readRows(buf));
        } finally {
            buf.release();
        }
    }

    @Test
    @DisplayName("NBT compound round trip preserves every field")
    void nbtRoundTripPreservesPanel() {
        BloodPanel original = sample();
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        BloodPanelCodec.writeToTag(tag, original);
        BloodPanel decoded = BloodPanelCodec.readFromTag(tag);

        org.junit.jupiter.api.Assertions.assertNotNull(decoded);
        assertEquals(original.macronutrients().size(), decoded.macronutrients().size());
        assertEquals(original.micronutrients().size(), decoded.micronutrients().size());
        assertEquals(original.atrophy(), decoded.atrophy(), 1e-9);
        assertEquals(original.worstDeficiency(), decoded.worstDeficiency(), 1e-9);
        assertEquals(original.phase(), decoded.phase());

        for (int i = 0; i < decoded.macronutrients().size(); i++) {
            BloodPanel.Row a = original.macronutrients().get(i);
            BloodPanel.Row b = decoded.macronutrients().get(i);
            assertEquals(a.translationKey(), b.translationKey());
            assertEquals(a.amount(), b.amount(), 1e-9);
            assertEquals(a.capacity(), b.capacity(), 1e-9);
            assertEquals(a.unit(), b.unit());
            assertEquals(a.deficiency(), b.deficiency(), 1e-9);
            assertEquals(a.note(), b.note());
            assertEquals(a.safeFloor(), b.safeFloor(), 1e-9);
            assertEquals(a.safeCeiling(), b.safeCeiling(), 1e-9);
        }
    }

    @Test
    @DisplayName("an NBT sample written before the safe band defaults to ceiling 1.0, not 0")
    void legacyNbtWithoutBandDefaultsToSafeCeiling() {
        // A zero ceiling (what a raw getDouble would return for an absent key) would paint every
        // row of an old sample red — the exact failure D-030 set out to remove. The read must
        // treat a missing band as "full store is safe".
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        BloodPanelCodec.writeToTag(tag, sample());
        net.minecraft.nbt.ListTag macros =
                tag.getList("Macros", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < macros.size(); i++) {
            macros.getCompound(i).remove("SafeFloor");
            macros.getCompound(i).remove("SafeCeiling");
        }

        BloodPanel decoded = BloodPanelCodec.readFromTag(tag);
        org.junit.jupiter.api.Assertions.assertNotNull(decoded);
        for (BloodPanel.Row row : decoded.macronutrients()) {
            assertEquals(com.haephestus.immersiveHealth.sim.DisplayScale.DEFAULT_SAFE_CEILING,
                    row.safeCeiling(), 1e-9, "old sample must not read as toxic");
        }
    }

    @Test
    @DisplayName("the wire round trip preserves the syndrome map")
    void preservesSyndromes() {
        BloodPanel decoded = roundTrip(syndromeSample());

        assertEquals(0.75, decoded.syndromes().get(Syndromes.SEPSIS.id()), 1e-9);
        assertEquals(0.4, decoded.syndromes().get(Syndromes.RESPIRATORY.id()), 1e-9);
    }

    @Test
    @DisplayName("the NBT round trip preserves the syndrome map")
    void nbtPreservesSyndromes() {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        BloodPanelCodec.writeToTag(tag, syndromeSample());

        BloodPanel decoded = BloodPanelCodec.readFromTag(tag);

        assertNotNull(decoded);
        assertEquals(0.75, decoded.syndromes().get(Syndromes.SEPSIS.id()), 1e-9);
        assertEquals(0.4, decoded.syndromes().get(Syndromes.RESPIRATORY.id()), 1e-9);
    }

    @Test
    @DisplayName("a panel with no syndromes round trips as empty, never null")
    void emptySyndromesRoundTrip() {
        BloodPanel decoded = roundTrip(sample());

        assertNotNull(decoded.syndromes());
        assertTrue(decoded.syndromes().isEmpty());
    }

    @Test
    @DisplayName("readFromTag handles null or invalid tags gracefully")
    void readFromTagHandlesInvalid() {
        org.junit.jupiter.api.Assertions.assertNull(BloodPanelCodec.readFromTag(null));
        org.junit.jupiter.api.Assertions.assertNull(BloodPanelCodec.readFromTag(new net.minecraft.nbt.CompoundTag()));
    }
}
