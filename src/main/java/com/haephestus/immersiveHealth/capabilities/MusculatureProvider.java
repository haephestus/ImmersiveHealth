package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Holds one {@link Musculature} and hands it out when something asks the player for the
 * MUSCULATURE capability. Mirrors {@link ThirstProvider}; the static MUSCULATURE handle is
 * populated once {@link ModCapabilities} registers {@link Musculature}.
 */
public class MusculatureProvider implements ICapabilityProvider, INBTSerializable<CompoundTag> {

    public static Capability<Musculature> MUSCULATURE = CapabilityManager.get(new CapabilityToken<>() {});

    private Musculature musculature = null;
    private final LazyOptional<Musculature> optional = LazyOptional.of(this::create);

    private Musculature create() {
        if (this.musculature == null) {
            this.musculature = new Musculature();
        }
        return this.musculature;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == MUSCULATURE) {
            return optional.cast();
        }
        return LazyOptional.empty();
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag nbt = new CompoundTag();
        create().saveNBTData(nbt);
        return nbt;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        create().loadNBTData(nbt);
    }
}
