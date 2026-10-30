package com.haephestus.immersiveHealth.capabilities;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player physical development, tracked per muscle group.
 *
 * <p><b>Why per group, not one scalar.</b> Arms and legs adapt independently, and the design wants
 * a lifter's arms and a runner's legs to diverge. One number cannot express "strong arms, weak
 * legs", so the capability carries a pair per group and every consumer names the group it reads.
 *
 * <p><b>Why CHEST exists.</b> The original spec had ARMS / LEGS / CORE. Continuous running is a
 * chest-and-legs story — chest (cardiorespiratory adaptation) and legs (locomotion) are the primary
 * limiters — so {@link #runningConditioning()} averages exactly those two. CORE is retained for
 * stability and is not yet read by anything.
 *
 * <p><b>Two axes per group.</b>
 * <ul>
 *   <li><b>Conditioning</b> — aerobic adaptation; drives endurance capacity and the aerobic speed
 *       ceiling. Raised by sustained sub-maximal work (jogging), decays with disuse.</li>
 *   <li><b>Strength</b> — force production; feeds melee damage. Raised by load/combat.</li>
 * </ul>
 * Both are fractions in [0,1] so they feed {@code sim.Kinesis} without conversion. Fatigue is
 * deliberately NOT here: it is a central, body-wide system (see
 * {@code features/energy-and-fatigue}), not a property of a muscle.
 *
 * <p>The training and decay <em>rates</em> are not set here; the event layer decides them. This
 * class is the storage and the clamping.
 */
public final class Musculature implements INBTSerializable<CompoundTag> {

    /** The four muscle groups. */
    public enum Group {
        CHEST("chest"),
        LEGS("legs"),
        CORE("core"),
        ARMS("arms");

        private final String key;

        Group(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }
    }

    public static final double MIN = 0.0;
    public static final double MAX = 1.0;

    /**
     * An immutable per-group pair. Both values clamp to [0,1] on construction, so no path can
     * store an out-of-range development.
     */
    public record Development(double conditioning, double strength) {

        /** The starting state: an untrained body. */
        public static final Development NONE = new Development(0.0, 0.0);

        public Development {
            conditioning = clamp(conditioning);
            strength = clamp(strength);
        }

        /** A copy raised by the given deltas (negative deltas are allowed and lower it). */
        public Development trained(double conditioningDelta, double strengthDelta) {
            return trained(conditioningDelta, strengthDelta, MAX);
        }

        /**
         * A copy raised by the given deltas, but never past {@code ceiling}.
         *
         * <p>The ceiling is age's cap on potential (see {@code sim.Age}). It is applied <em>here,
         * at the write</em> rather than by sweeping the groups afterwards, because this class
         * promises that no path can store an out-of-range development and a ceiling enforced a tick
         * later would break that promise. Negative deltas still lower freely: the ceiling bounds
         * growth, never decay.
         *
         * @param ceiling the highest value growth may reach, clamped to [0,1]
         */
        public Development trained(double conditioningDelta, double strengthDelta, double ceiling) {
            double cap = clampCeiling(ceiling);
            return new Development(
                    Math.min(cap, conditioning + conditioningDelta),
                    Math.min(cap, strength + strengthDelta));
        }
    }

    private final Map<Group, Development> groups = new EnumMap<>(Group.class);

    public Musculature() {
        for (Group group : Group.values()) {
            groups.put(group, Development.NONE);
        }
    }

    public Development get(Group group) {
        return groups.get(group);
    }

    public double conditioning(Group group) {
        return groups.get(group).conditioning();
    }

    public double strength(Group group) {
        return groups.get(group).strength();
    }

    public void set(Group group, Development development) {
        groups.put(group, development);
    }

    /** Raise a group by the given deltas. Clamping is in {@link Development}. */
    public void train(Group group, double conditioningDelta, double strengthDelta) {
        groups.put(group, groups.get(group).trained(conditioningDelta, strengthDelta));
    }

    /**
     * Raise a group by the given deltas, never past the age ceiling (see {@code sim.Age}).
     *
     * @param ceiling the highest value this group's growth may reach, clamped to [0,1]
     */
    public void train(Group group, double conditioningDelta, double strengthDelta, double ceiling) {
        groups.put(group, groups.get(group).trained(conditioningDelta, strengthDelta, ceiling));
    }

    /**
     * Lower a group until it lies within the given ceiling. Never raises it.
     *
     * <p>Needed because the ceiling is config-driven and can fall between sessions: a body trained
     * to full under {@code ageYears=30} is above the ceiling the moment the config says 60, and
     * nothing else would bring it down — strength does not decay in the disuse pass. This is the
     * one write that enforces the ceiling on development that was earned before it applied.
     */
    public void cap(Group group, double ceiling) {
        Development d = groups.get(group);
        double cap = clampCeiling(ceiling);
        if (d.conditioning() > cap || d.strength() > cap) {
            groups.put(group, new Development(
                    Math.min(d.conditioning(), cap), Math.min(d.strength(), cap)));
        }
    }

    /** Lower a group by the given deltas (disuse). */
    public void decay(Group group, double conditioningDelta, double strengthDelta) {
        groups.put(group, groups.get(group).trained(-conditioningDelta, -strengthDelta));
    }

    /**
     * The conditioning that governs running: chest + legs, averaged. This is the value the energy
     * model reads for the aerobic speed ceiling and the endurance duration ramp.
     */
    public double runningConditioning() {
        return (conditioning(Group.CHEST) + conditioning(Group.LEGS)) / 2.0;
    }

    /** The mean conditioning across all four groups. Not yet read; here for the HUD. */
    public double overallConditioning() {
        double sum = 0.0;
        for (Group group : Group.values()) {
            sum += conditioning(group);
        }
        return sum / Group.values().length;
    }

    /** Melee force reads the arms. */
    public double meleeStrength() {
        return strength(Group.ARMS);
    }

    /**
     * How much punishment a group's tissue can soak up, as a fraction in [0,1] — the read
     * {@code sim.Absorption} builds a region's absorption capacity from (D-010).
     *
     * <p><b>Why the better of the two axes.</b> Only one axis is ever trained per group today:
     * running raises CHEST and LEGS <em>conditioning</em>, landing hits raises ARMS
     * <em>strength</em>. Reading a single named axis would leave half the groups permanently at
     * zero — arms would never absorb through conditioning (never trained) and legs would never
     * absorb through strength (never trained) — so a region's toughness is whatever adaptation
     * its group has actually earned. A body that trained neither reads zero, which is the
     * correct "no reward without training" reading rather than a baseline buff.
     */
    public double toughness(Group group) {
        Development d = groups.get(group);
        return Math.max(d.conditioning(), d.strength());
    }

    public void copyFrom(Musculature other) {
        for (Group group : Group.values()) {
            groups.put(group, other.get(group));
        }
    }

    public void loadNBTData(CompoundTag tag) {
        for (Group group : Group.values()) {
            if (tag.contains(group.key())) {
                CompoundTag groupTag = tag.getCompound(group.key());
                groups.put(group, new Development(
                        groupTag.getDouble("conditioning"),
                        groupTag.getDouble("strength")));
            } else {
                groups.put(group, Development.NONE);
            }
        }
    }

    public void saveNBTData(CompoundTag tag) {
        for (Group group : Group.values()) {
            Development d = groups.get(group);
            CompoundTag groupTag = new CompoundTag();
            groupTag.putDouble("conditioning", d.conditioning());
            groupTag.putDouble("strength", d.strength());
            tag.put(group.key(), groupTag);
        }
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        saveNBTData(tag);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        loadNBTData(nbt);
    }

    private static double clamp(double v) {
        return v < MIN ? MIN : (v > MAX ? MAX : v);
    }

    private static double clampCeiling(double v) {
        return clamp(v);
    }
}
