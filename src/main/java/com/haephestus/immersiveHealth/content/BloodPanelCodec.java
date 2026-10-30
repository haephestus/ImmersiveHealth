package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.sim.BloodPanel;
import com.haephestus.immersiveHealth.sim.DisplayScale;
import com.haephestus.immersiveHealth.sim.Starvation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Wire format for {@link BloodPanel}.
 *
 * <p><b>This class exists purely so the value object does not have to.</b> {@code sim} is the
 * only package in this mod with zero {@code net.minecraft} imports, and D-023's layering DoD
 * names it as such — so the moment {@code BloodPanel} reached for {@code FriendlyByteBuf}, the
 * examination table could serialise it directly and the sim would stop being extractable. The
 * conversion lives here, in the content layer, which is allowed to know about menus.
 *
 * <p>Written as explicit field-by-field reads and writes rather than a loop over a row count,
 * because a count-prefixed loop is the shape that silently truncates when the record grows a
 * component and one end is updated without the other. Here, adding a field is a compile error at
 * both ends.
 */
public final class BloodPanelCodec {

    private BloodPanelCodec() {}

    /** NBT keys for a row's safe band (D-030). Named once so the write and read cannot drift. */
    private static final String ROW_FLOOR = "SafeFloor";
    private static final String ROW_CEILING = "SafeCeiling";

    public static void writeSample(ItemStack stack, BloodPanel panel) {
        if (stack == null || stack.isEmpty() || panel == null) return;
        CompoundTag tag = stack.getOrCreateTagElement("BloodPanel");
        writeToTag(tag, panel);
    }

    @Nullable
    public static BloodPanel readSample(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) return null;
        CompoundTag tag = stack.getTagElement("BloodPanel");
        if (tag == null) return null;
        return readFromTag(tag);
    }

    public static void writeToTag(CompoundTag tag, BloodPanel panel) {
        ListTag macrosTag = new ListTag();
        for (BloodPanel.Row row : panel.macronutrients()) {
            macrosTag.add(writeRowTag(row));
        }
        tag.put("Macros", macrosTag);

        ListTag microsTag = new ListTag();
        for (BloodPanel.Row row : panel.micronutrients()) {
            microsTag.add(writeRowTag(row));
        }
        tag.put("Micros", microsTag);

        ListTag syndromesTag = new ListTag();
        for (Map.Entry<String, Double> entry : panel.syndromes().entrySet()) {
            CompoundTag syndrome = new CompoundTag();
            syndrome.putString("Id", entry.getKey());
            syndrome.putDouble("Severity", entry.getValue());
            syndromesTag.add(syndrome);
        }
        tag.put("Syndromes", syndromesTag);

        tag.putInt("Phase", panel.phase().ordinal());
        tag.putDouble("Atrophy", panel.atrophy());
        tag.putDouble("WorstDeficiency", panel.worstDeficiency());
        tag.putInt("RadiationTier", panel.radiationTier());
    }

    private static CompoundTag writeRowTag(BloodPanel.Row row) {
        CompoundTag tag = new CompoundTag();
        tag.putString("Key", row.translationKey());
        tag.putDouble("Amount", row.amount());
        tag.putDouble("Capacity", row.capacity());
        tag.putString("Unit", row.unit());
        tag.putDouble("Deficiency", row.deficiency());
        tag.putString("Note", row.note());
        tag.putDouble(ROW_FLOOR, row.safeFloor());
        tag.putDouble(ROW_CEILING, row.safeCeiling());
        return tag;
    }

    private static BloodPanel.Row readRowTag(CompoundTag tag) {
        // A sample written before the safe band existed has no Floor/Ceiling keys. Read them
        // with an honest default rather than letting getDouble return 0 — a zero ceiling would
        // paint every row red on the old sample, which is the exact failure D-030 exists to fix.
        double floor = tag.contains(ROW_FLOOR) ? tag.getDouble(ROW_FLOOR) : DisplayScale.DEFAULT_SAFE_FLOOR;
        double ceiling = tag.contains(ROW_CEILING)
                ? tag.getDouble(ROW_CEILING) : DisplayScale.DEFAULT_SAFE_CEILING;
        return new BloodPanel.Row(
                tag.getString("Key"),
                tag.getDouble("Amount"),
                tag.getDouble("Capacity"),
                tag.getString("Unit"),
                tag.getDouble("Deficiency"),
                tag.getString("Note"),
                floor,
                ceiling);
    }

    @Nullable
    public static BloodPanel readFromTag(CompoundTag tag) {
        if (tag == null || !tag.contains("Macros", Tag.TAG_LIST)) return null;

        ListTag macrosTag = tag.getList("Macros", Tag.TAG_COMPOUND);
        int macroCount = Math.min(macrosTag.size(), MAX_ROWS);
        List<BloodPanel.Row> macros = new ArrayList<>(macroCount);
        for (int i = 0; i < macroCount; i++) {
            macros.add(readRowTag(macrosTag.getCompound(i)));
        }

        ListTag microsTag = tag.getList("Micros", Tag.TAG_COMPOUND);
        int microCount = Math.min(microsTag.size(), MAX_ROWS);
        List<BloodPanel.Row> micros = new ArrayList<>(microCount);
        for (int i = 0; i < microCount; i++) {
            micros.add(readRowTag(microsTag.getCompound(i)));
        }

        Map<String, Double> syndromes = new LinkedHashMap<>();
        ListTag syndromesTag = tag.getList("Syndromes", Tag.TAG_COMPOUND);
        int syndromeCount = Math.min(syndromesTag.size(), MAX_ROWS);
        for (int i = 0; i < syndromeCount; i++) {
            CompoundTag syndrome = syndromesTag.getCompound(i);
            String id = syndrome.getString("Id");
            if (!id.isEmpty()) {
                syndromes.put(id, syndrome.getDouble("Severity"));
            }
        }

        Starvation.Phase[] phases = Starvation.Phase.values();
        int phaseOrd = tag.getInt("Phase");
        Starvation.Phase phase = phaseOrd >= 0 && phaseOrd < phases.length ? phases[phaseOrd] : phases[0];

        double atrophy = clamp01(tag.getDouble("Atrophy"));
        double worstDeficiency = clamp01(tag.getDouble("WorstDeficiency"));
        // Absent on a sample written before the gauge existed: default to 0 (no alienation), not
        // to a fabricated reading. getInt already returns 0 for a missing key, but the clamp in
        // BloodPanel's constructor is what makes an out-of-range value from a foreign writer safe.
        int radiationTier = tag.getInt("RadiationTier");

        return new BloodPanel(List.copyOf(macros), List.copyOf(micros), phase, atrophy,
                worstDeficiency, Map.copyOf(syndromes), radiationTier);
    }

    public static void write(FriendlyByteBuf buf, BloodPanel panel) {
        buf.writeVarInt(panel.macronutrients().size());
        for (BloodPanel.Row row : panel.macronutrients()) {
            writeRow(buf, row);
        }
        buf.writeVarInt(panel.micronutrients().size());
        for (BloodPanel.Row row : panel.micronutrients()) {
            writeRow(buf, row);
        }
        buf.writeVarInt(panel.syndromes().size());
        for (Map.Entry<String, Double> entry : panel.syndromes().entrySet()) {
            buf.writeUtf(entry.getKey(), 128);
            buf.writeDouble(entry.getValue());
        }
        buf.writeVarInt(panel.phase().ordinal());
        buf.writeDouble(panel.atrophy());
        buf.writeDouble(panel.worstDeficiency());
        buf.writeVarInt(panel.radiationTier());
    }

    private static void writeRow(FriendlyByteBuf buf, BloodPanel.Row row) {
        buf.writeUtf(row.translationKey(), 128);
        buf.writeDouble(row.amount());
        buf.writeDouble(row.capacity());
        buf.writeUtf(row.unit(), 8);
        buf.writeDouble(row.deficiency());
        buf.writeUtf(row.note(), 128);
        buf.writeDouble(row.safeFloor());
        buf.writeDouble(row.safeCeiling());
    }

    /**
     * Hard cap on rows read from the wire.
     *
     * <p>This is untrusted input — a server (or a modified client) can send any varint — and
     * {@code new ArrayList<>(n)} allocates eagerly, so an unbounded count is a memory-exhaustion
     * primitive. 64 is far above the 7 rows a real panel has.
     */
    private static final int MAX_ROWS = 64;

    /** Reads a row count and then that many rows. */
    static List<BloodPanel.Row> readRows(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ROWS) {
            // Not recoverable: the buffer position is already lost. Returning empty keeps the
            // read total (the rest of the panel still parses) instead of throwing inside a
            // screen render, and the panel renders visibly empty rather than showing garbage.
            return List.of();
        }
        // Capacity only. The rows are added by the loop, and size() is what counts them —
        // conflating the two is the bug this whole method exists to not reintroduce.
        List<BloodPanel.Row> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            rows.add(readRow(buf));
        }
        return List.copyOf(rows);
    }

    public static BloodPanel read(FriendlyByteBuf buf) {
        List<BloodPanel.Row> macros = readRows(buf);
        List<BloodPanel.Row> micros = readRows(buf);
        Map<String, Double> syndromes = readSyndromes(buf);
        // ordinal() is safe here only because both ends are the same build. A wire format
        // spanning versions would need the name, and the clamp below keeps a mismatched ordinal
        // from throwing an index-out-of-bounds inside a screen render.
        Starvation.Phase[] phases = Starvation.Phase.values();
        int ordinal = buf.readVarInt();
        Starvation.Phase phase = ordinal >= 0 && ordinal < phases.length ? phases[ordinal] : phases[0];

        // Clamped on read as well as on the capability. The value is untrusted, and this one is
        // multiplied by 100 and rendered as a percentage, so an unclamped double becomes
        // Math.round(+Infinity) == Long.MAX_VALUE on screen. Clamping at the boundary means a
        // bad number can never become a visible one.
        double atrophy = clamp01(buf.readDouble());
        double worstDeficiency = clamp01(buf.readDouble());
        int radiationTier = buf.readVarInt();
        return new BloodPanel(macros, micros, phase, atrophy, worstDeficiency, syndromes, radiationTier);
    }

    /**
     * Reads the syndrome map. Shares {@link #MAX_ROWS} with the row readers: the same untrusted
     * count and eager allocation apply, and a real panel never carries more than a handful.
     */
    static Map<String, Double> readSyndromes(FriendlyByteBuf buf) {
        int count = buf.readVarInt();
        if (count < 0 || count > MAX_ROWS) {
            // As with readRows, the buffer position is already lost; a partial panel is better
            // than throwing inside a screen render.
            return Map.of();
        }
        Map<String, Double> syndromes = new LinkedHashMap<>(count);
        for (int i = 0; i < count; i++) {
            String id = buf.readUtf(128);
            double severity = buf.readDouble();
            if (!id.isEmpty()) {
                syndromes.put(id, severity);
            }
        }
        return Map.copyOf(syndromes);
    }

    /** NaN and infinities both become 0 — neither is a meaningful reading. */
    private static double clamp01(double value) {
        if (Double.isNaN(value)) return 0.0;
        return Math.max(0.0, Math.min(1.0, value));
    }

    private static BloodPanel.Row readRow(FriendlyByteBuf buf) {
        return new BloodPanel.Row(buf.readUtf(128), buf.readDouble(), buf.readDouble(),
                buf.readUtf(8), buf.readDouble(), buf.readUtf(128),
                buf.readDouble(), buf.readDouble());
    }

    /** Convenience for the fixed micronutrient order, so tests can build a panel without a player. */
    public static BloodPanel fromRaw(double protein, double maxProtein,
                                     double carb, double maxCarb,
                                     double fat, double maxFat,
                                     Micronutrients micronutrients) {
        return BloodPanel.from(
                nutritionOf(protein, maxProtein, carb, maxCarb, fat, maxFat),
                micronutrients);
    }

    private static Nutrition nutritionOf(
            double p, double maxP, double c, double maxC, double f, double maxF) {
        Nutrition n = new Nutrition();
        n.setMaxProtein(maxP);
        n.setMaxCarbohydrate(maxC);
        n.setMaxFat(maxF);
        n.setProtein(p);
        n.setCarbohydrate(c);
        n.setFat(f);
        return n;
    }
}
