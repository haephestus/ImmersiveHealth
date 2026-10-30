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
 * Holds one {@link Respiration} and hands it out when something asks the player for the
 * RESPIRATION capability. Mirrors {@link MusculatureProvider}; the static RESPIRATION handle is
 * populated once {@link ModCapabilities} registers {@link Respiration}.
 *
 * <p>This provider IS {@code INBTSerializable} (unlike {@link FatigueProvider}) because the
 * capability holds fields that must survive a relog — acclimatization and lung damage. The two
 * transient fields it also holds are simply left out of {@link Respiration#saveNBTData}, so Forge
 * writes and reads exactly the persistent pair and nothing else.
 */
public class RespirationProvider implements ICapabilityProvider, INBTSerializable<CompoundTag> {

    public static Capability<Respiration> RESPIRATION = CapabilityManager.get(new CapabilityToken<>() {});

    private Respiration respiration = null;
    private final LazyOptional<Respiration> optional = LazyOptional.of(this::create);

    private Respiration create() {
        if (this.respiration == null) {
            this.respiration = new Respiration();
        }
        return this.respiration;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == RESPIRATION) {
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
