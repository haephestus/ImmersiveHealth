package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.core.Direction;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Holds one {@link Fatigue} and hands it out when something asks the player for the
 * FATIGUE capability. Mirrors the other capability providers, with one deliberate
 * difference: this provider is NOT {@code INBTSerializable}, so Forge never writes it
 * to player NBT and never reads it back — fatigue is transient session state (see
 * {@link Fatigue#getFatigue()}). A capability is still the right shape because every
 * consumer (KinesisModifiers, KinesisEvents, the HUD) reads through one handle.
 */
public class FatigueProvider implements ICapabilityProvider {

    public static Capability<Fatigue> FATIGUE = CapabilityManager.get(new CapabilityToken<>() {});

    private Fatigue fatigue = null;
    private final LazyOptional<Fatigue> optional = LazyOptional.of(this::create);

    private Fatigue create() {
        if (this.fatigue == null) {
            this.fatigue = new Fatigue();
        }
        return this.fatigue;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == FATIGUE) {
            return optional.cast();
        }
        return LazyOptional.empty();
    }
}