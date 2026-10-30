package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.util.INBTSerializable;
import net.minecraftforge.common.util.LazyOptional;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Provider for {@link BodyComposition}. Mirrors {@link MusculatureProvider}. */
public class BodyCompositionProvider implements ICapabilityProvider, INBTSerializable<CompoundTag> {

    public static final Capability<BodyComposition> BODY_COMPOSITION =
            CapabilityManager.get(new CapabilityToken<>() {});

    private BodyComposition composition = null;
    private final LazyOptional<BodyComposition> optional = LazyOptional.of(this::create);

    private BodyComposition create() {
        if (this.composition == null) {
            this.composition = new BodyComposition();
        }
        return this.composition;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == BODY_COMPOSITION) {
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
