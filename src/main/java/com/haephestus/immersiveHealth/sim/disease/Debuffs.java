package com.haephestus.immersiveHealth.sim.disease;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The first-party debuff vocabulary: every atomic presentation the shipped model knows, named as a
 * constant and paired with its ladder.
 *
 * <p><b>Why this is Java and not a data folder, unlike syndromes.</b> A debuff must resolve to a
 * registered {@code MobEffect}, and only the game can register one — a JSON file a pack could drop
 * in would be able to name an effect that does not exist, which is the D-026 lie ("we did not
 * research this" written as "this is nothing"). A syndrome is data because a pack legitimately
 * composes <em>new</em> presentations out of existing debuffs; a debuff is vocabulary, and the
 * vocabulary is fixed by which effects actually exist. So this class is the closed set, and a
 * syndrome's JSON names members of it.
 *
 * <p><b>The ladder is shared and canonical on purpose.</b> Every debuff here applies its effect at
 * amplitude 0 for any magnitude and amplitude 1 once the summed magnitude reaches {@link
 * #FULL_TIER}. A per-syndrome ladder was the thing that made two causes of the same effect
 * impossible to add: {@code weakness} meant different things depending on who produced it. Now
 * {@code weakness} means one thing, and how deep it gets is the ledger's sum (D-060).
 */
public final class Debuffs {

    // --- the vocabulary ---

    /** Slowed movement: the body is running its metabolism down, or short on oxygen. */
    public static final Debuff SLOWED_MOTION = new Debuff("immersivehealth:slowed_motion");
    /** Reduced strength: exhausted salts, a wasting body, or blood loss. */
    public static final Debuff WEAKNESS = new Debuff("immersivehealth:weakness");
    /** Laboured action: a low-grade malaise that tires work and movement alike. */
    public static final Debuff IMPAIRED_LABOUR = new Debuff("immersivehealth:impaired_labour");
    /** Disorientation: the nausea and clouding of a gut illness. */
    public static final Debuff CONFUSION = new Debuff("immersivehealth:confusion");
    /** Appetite loss and gut disturbance. */
    public static final Debuff HUNGER = new Debuff("immersivehealth:hunger");
    /** The toxaemia of an overwhelming infection. */
    public static final Debuff POISONING = new Debuff("immersivehealth:poisoning");

    /** Every first-party debuff, in a stable order. */
    public static final List<Debuff> ALL = List.of(
            SLOWED_MOTION,
            WEAKNESS,
            IMPAIRED_LABOUR,
            CONFUSION,
            HUNGER,
            POISONING);

    /** The summed magnitude at which a debuff reaches its second rung. */
    public static final double FULL_TIER = 0.5;

    private static final int TIER_DURATION_TICKS = 200;

    /**
     * The one ladder every first-party debuff uses: amplitude 0 for any summed magnitude, amplitude
     * 1 at {@link #FULL_TIER}. A per-debuff ladder is representable ({@link DebuffDef} takes a
     * list); none of the shipped debuffs needs one yet.
     */
    private static final List<DebuffTier> LADDER = List.of(
            new DebuffTier(0.0, 0, TIER_DURATION_TICKS),
            new DebuffTier(FULL_TIER, 1, TIER_DURATION_TICKS));

    private static final Map<String, DebuffDef> BY_ID = buildById();

    private Debuffs() {}

    private static Map<String, DebuffDef> buildById() {
        Map<String, DebuffDef> map = new LinkedHashMap<>();
        put(map, SLOWED_MOTION, "minecraft:movement_slowdown");
        put(map, WEAKNESS, "minecraft:weakness");
        put(map, IMPAIRED_LABOUR, "minecraft:mining_fatigue");
        put(map, CONFUSION, "minecraft:confusion");
        put(map, HUNGER, "minecraft:hunger");
        put(map, POISONING, "minecraft:poison");
        return Collections.unmodifiableMap(map);
    }

    private static void put(Map<String, DebuffDef> map, Debuff debuff, String effectId) {
        DebuffDef previous = map.put(debuff.id(), new DebuffDef(debuff, effectId, LADDER));
        if (previous != null) {
            throw new IllegalStateException("duplicate debuff id: " + debuff.id());
        }
    }

    /** The definition for a debuff, or a loud failure if the vocabulary does not know it. */
    public static DebuffDef def(Debuff debuff) {
        DebuffDef def = BY_ID.get(debuff.id());
        if (def == null) {
            throw new IllegalArgumentException("unknown debuff: " + debuff.id());
        }
        return def;
    }

    public static Optional<DebuffDef> find(Debuff debuff) {
        return Optional.ofNullable(BY_ID.get(debuff.id()));
    }

    public static boolean knows(Debuff debuff) {
        return BY_ID.containsKey(debuff.id());
    }

    public static Collection<DebuffDef> all() {
        return BY_ID.values();
    }
}
