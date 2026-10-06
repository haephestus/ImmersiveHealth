package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player endurance: the deep reserve that stamina falls back on once the
 * short-term pool is empty, and that refills only through rest, sleep and
 * nutrition rather than by simply standing still.
 *
 * Like Stamina, this is the single source of truth and a plain value holder.
 * The recovery RULES live in KinesisEvents, gated on ExertionTracker.
 */
public class Endurance implements INBTSerializable<CompoundTag> {

    public static final double DEFAULT_MAX = 100.0;

    private double endurance = DEFAULT_MAX;
    private double maxEndurance = DEFAULT_MAX;

    public double getEndurance() {
        return endurance;
    }

    /** Clamped to [0, maxEndurance]. */
    public void setEndurance(double endurance) {
        this.endurance = Math.max(0, Math.min(maxEndurance, endurance));
    }

    public double getMaxEndurance() {
        return maxEndurance;
    }

    public void setMaxEndurance(double maxEndurance) {
        this.maxEndurance = maxEndurance;
        this.endurance = Math.min(this.endurance, maxEndurance);
    }

    public double getEnduranceFraction() {
        return maxEndurance <= 0 ? 0 : endurance / maxEndurance;
    }

    public void loadNBTData(CompoundTag tag) {
        setMaxEndurance(tag.contains("maxEndurance") ? tag.getDouble("maxEndurance") : DEFAULT_MAX);
        setEndurance(tag.contains("endurance") ? tag.getDouble("endurance") : maxEndurance);
    }

    public void saveNBTData(CompoundTag tag) {
        tag.putDouble("endurance", endurance);
        tag.putDouble("maxEndurance", maxEndurance);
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
