package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player water state, in two tiers.
 *
 * <p><b>Hydration</b> is the reservoir — how much water is in the body. It drains slowly and
 * is spent by activity. <b>Thirst</b> is the drive — how much water is needed now. It drains
 * fast and is accelerated by an emptying reservoir. The two are distinct values with different
 * clocks, which is the whole reason they are separate fields; the maths that couples them lives
 * in {@link com.haephestus.immersiveHealth.sim.Hydration}, and this class is only the state.
 *
 * <p>This class holds numbers. It must not know how they change: no {@code Player}, no tick
 * logic, no rates. That belongs to {@code sim.Hydration} so it can be tested without Minecraft,
 * and to {@code ThirstEvents} for the event wiring.
 *
 * <p>Before the split this held a single field called {@code hydration} that drained fast and was
 * refilled directly by drinking — so it was measuring thirst while being named hydration, and
 * {@link Thirst}'s own javadoc papered over the difference by calling the capability "THIRST
 * (hydration)". {@code hydration} keeps its meaning and its NBT key, so existing saves load with
 * a thirst tier at its default rather than a corrupted reservoir.
 */
public class Thirst implements INBTSerializable<CompoundTag> {

    public static final double DEFAULT_MAX_HYDRATION = 100.0;
    public static final double DEFAULT_MAX_THIRST = 100.0;

    /** The reservoir. 0 (empty) to maxHydration. Starts full. */
    private double hydration = DEFAULT_MAX_HYDRATION;
    private double maxHydration = DEFAULT_MAX_HYDRATION;

    /** The drive. 0 (satisfied) to maxThirst, higher meaning thirstier. Starts satisfied. */
    private double thirst = 0.0;
    private double maxThirst = DEFAULT_MAX_THIRST;

    public double getHydration() {
        return hydration;
    }

    /** Clamps to [0, maxHydration] so callers never have to bounds-check. */
    public void setHydration(double hydration) {
        this.hydration = Math.max(0, Math.min(maxHydration, hydration));
    }

    public double getMaxHydration() {
        return maxHydration;
    }

    public void setMaxHydration(double maxHydration) {
        this.maxHydration = maxHydration;
        this.hydration = Math.max(0, Math.min(maxHydration, this.hydration));
    }

    public double getThirst() {
        return thirst;
    }

    /** Clamps to [0, maxThirst]. */
    public void setThirst(double thirst) {
        this.thirst = Math.max(0, Math.min(maxThirst, thirst));
    }

    public double getMaxThirst() {
        return maxThirst;
    }

    public void setMaxThirst(double maxThirst) {
        this.maxThirst = maxThirst;
        this.thirst = Math.max(0, Math.min(maxThirst, this.thirst));
    }

    /** Hydration as a share of its pool, [0,1]. */
    public double getHydrationFraction() {
        return maxHydration <= 0 ? 0.0 : Math.max(0, Math.min(1, hydration / maxHydration));
    }

    /**
     * Thirst as a share of its pool, [0,1]. Note the direction: this is how <em>thirsty</em> the
     * player is, so 1 is parched, which is the opposite sense to {@link #getHydrationFraction}.
     */
    public double getThirstFraction() {
        return maxThirst <= 0 ? 0.0 : Math.max(0, Math.min(1, thirst / maxThirst));
    }

    /**
     * Both tiers at once, for the death handler.
     *
     * <p>A method rather than four setters at the call site, because the clone handler in
     * {@code CapabilityEvents} already got this wrong once: it copied only the value it knew
     * about, so adding a tier without changing that line would silently reset thirst on respawn.
     * The two tiers move together, so they are copied together.
     */
    public void copyFrom(Thirst other) {
        this.maxHydration = other.maxHydration;
        this.hydration = other.hydration;
        this.maxThirst = other.maxThirst;
        this.thirst = other.thirst;
    }

    public void saveNBTData(CompoundTag tag) {
        tag.putDouble("hydration", hydration);
        tag.putDouble("maxHydration", maxHydration);
        tag.putDouble("thirst", thirst);
        tag.putDouble("maxThirst", maxThirst);
    }

    /**
     * Reads both tiers, tolerating a save written before the split.
     *
     * <p>A pre-split save has no {@code thirst} key. Defaulting it to {@code 0} rather than to
     * {@code maxThirst} is the conservative choice: the player wakes up not thirsty, which is
     * what a full reservoir implies, and the reservoir is restored from the old key as usual.
     */
    public void loadNBTData(CompoundTag tag) {
        this.maxHydration = tag.contains("maxHydration") ? tag.getDouble("maxHydration") : DEFAULT_MAX_HYDRATION;
        this.hydration = tag.contains("hydration") ? tag.getDouble("hydration") : DEFAULT_MAX_HYDRATION;
        this.maxThirst = tag.contains("maxThirst") ? tag.getDouble("maxThirst") : DEFAULT_MAX_THIRST;
        this.thirst = tag.contains("thirst") ? tag.getDouble("thirst") : 0.0;
        this.setMaxHydration(this.maxHydration);
        this.setMaxThirst(this.maxThirst);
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
}