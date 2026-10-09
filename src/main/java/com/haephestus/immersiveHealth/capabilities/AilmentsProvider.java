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

/** Hands out the Ailments (disease state) capability for a player. Same pattern as InjuryProvider. */
public class AilmentsProvider implements ICapabilityProvider, INBTSerializable<CompoundTag> {

    public static final Capability<Ailments> AILMENTS =
            CapabilityManager.get(new CapabilityToken<Ailments>() {});

    private Ailments ailments = null;
    private final LazyOptional<Ailments> optional = LazyOptional.of(this::create);

    private Ailments create() {
        if (this.ailments == null) {
            this.ailments = new Ailments();
        }
        return this.ailments;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == AILMENTS) {
            return optional.cast();
        }
        return LazyOptional.empty();
    }

    @Override
    public CompoundTag serializeNBT() {
        return create().serializeNBT();
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        create().deserializeNBT(nbt);
    }
}
