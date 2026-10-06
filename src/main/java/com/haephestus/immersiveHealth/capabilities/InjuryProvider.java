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

/** Hands out the Injury capability for a player. Same pattern as ThirstProvider. */
public class InjuryProvider implements ICapabilityProvider, INBTSerializable<CompoundTag> {

    public static final Capability<Injury> INJURY =
            CapabilityManager.get(new CapabilityToken<Injury>() {});

    private Injury injury = null;
    private final LazyOptional<Injury> optional = LazyOptional.of(this::create);

    private Injury create() {
        if (this.injury == null) {
            this.injury = new Injury();
        }
        return this.injury;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == INJURY) {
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
