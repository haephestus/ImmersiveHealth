package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player stamina: the short-term energy pool for movement, combat and parkour.
 *
 * This is the single source of truth for stamina. It is a plain value holder —
 * the per-tick drain/regen RULES live in the event class that owns the tick
 * (KinesisEvents for movement, CombatEvents for combat), not here, so that the
 * rates can all be scaled by KinesisModifiers in one place.
 *
 * This class previously delegated to a `StaminaHandler` in
 * physiology/kinesis/stamina/ that was simultaneously a value container and a
 * dead gameplay class (it carried SprintState/JumpingState/CrouchingState that
 * nothing called, and a CrouchingState() that *added* stamina). That duplicate
 * was deleted — see the foundation phase in the Steward vault.
 */
public class Stamina implements INBTSerializable<CompoundTag> {

    public static final double DEFAULT_MAX = 100.0;

    private double stamina = DEFAULT_MAX;
    private double maxStamina = DEFAULT_MAX;

    public double getStamina() {
        return stamina;
    }

    /** Clamped to [0, maxStamina]. */
    public void setStamina(double stamina) {
        this.stamina = Math.max(0, Math.min(maxStamina, stamina));
    }

    public double getMaxStamina() {
        return maxStamina;
    }

    public void setMaxStamina(double maxStamina) {
        this.maxStamina = maxStamina;
        // Raising the ceiling should not retroactively inflate the current value.
        this.stamina = Math.min(this.stamina, maxStamina);
    }

    public double getStaminaFraction() {
        return maxStamina <= 0 ? 0 : stamina / maxStamina;
    }

    public void loadNBTData(CompoundTag tag) {
        setMaxStamina(tag.contains("maxStamina") ? tag.getDouble("maxStamina") : DEFAULT_MAX);
        setStamina(tag.contains("stamina") ? tag.getDouble("stamina") : maxStamina);
    }

    public void saveNBTData(CompoundTag tag) {
        tag.putDouble("stamina", stamina);
        tag.putDouble("maxStamina", maxStamina);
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
