package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player water state, in two pools.
 *
 * <p><b>Hydration</b> is total body water (ICF + ECF + plasma) — the reservoir. It drains slowly
 * and is spent by activity. <b>Thirst</b> is the fast, small pool: water <em>in transit</em>
 * (gut → plasma), filled by drinking and percolating into hydration on a slower cycle. Its
 * fullness is the immediate sensation of relief after a drink. Neither pool moves at rest; only
 * drinking fills, and only percolation moves water from the fast pool into the reservoir. The
 * maths that couples them lives in {@link com.haephestus.immersiveHealth.sim.Hydration}, and
 * this class is only the state.
 *
 * <p>This class holds numbers. It must not know how they change: no {@code Player}, no tick
 * logic, no rates. That belongs to {@code sim.Hydration} so it can be tested without Minecraft,
 * and to {@code ThirstEvents} for the event wiring.
 *
 * <p>Per D-050, the thirst field's meaning changed from a "drive signal" to a fast pool. The
 * NBT key and the field are unchanged, so saves load safely; a save written under the old
 * 0..100 drive semantics reads as a larger-than-default pool, which only widens the relief
 * window and self-corrects as the water percolates.
 */
public class Thirst implements INBTSerializable<CompoundTag> {

    public static final double DEFAULT_MAX_HYDRATION = 100.0;
    /** Small on purpose (D-050): the fast pool is water in transit, not the body's store. */
    public static final double DEFAULT_MAX_THIRST = 20.0;

    /** The reservoir. 0 (empty) to maxHydration. Starts full. */
    private double hydration = DEFAULT_MAX_HYDRATION;
    private double maxHydration = DEFAULT_MAX_HYDRATION;

    /** The fast pool. 0 (empty) to maxThirst; higher means more water in transit, more relief. */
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
     * Thirst as a share of its pool, [0,1]. This is the <em>fast pool</em> (D-050), so the
     * sense runs the other way to {@link #getHydrationFraction}: 1 means the pool is full —
     * water just drunk, maximum relief — and 0 means no water in transit.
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