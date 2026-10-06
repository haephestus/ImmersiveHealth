package com.haephestus.immersiveHealth.capabilities;

import com.haephestus.immersiveHealth.config.IHConfig;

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

/** Hands out the Micronutrients capability for a player. */
public class MicronutrientProvider implements ICapabilityProvider, INBTSerializable<CompoundTag> {

    public static final Capability<Micronutrients> MICRONUTRIENTS =
            CapabilityManager.get(new CapabilityToken<>() {});

    private Micronutrients micronutrients = null;
    private final LazyOptional<Micronutrients> optional = LazyOptional.of(this::create);

    /**
     * Apply the configured store depths to a freshly constructed {@link Micronutrients}.
     *
     * <p>This is the one place config enters the capability, for the same two reasons
     * {@link NutritionProvider} does it: the capability has to stay constructible in a unit
     * test with no Forge context, and a depth change has to go through {@code setMax} so an
     * existing value clamps down instead of floating above a shrunken store.
     *
     * <p>Same trade-off as nutrition — read once per attach, so lowering a depth applies to
     * players who join afterwards. Deliberate; see {@link NutritionProvider#create}.
     */
    private Micronutrients create() {
        if (this.micronutrients == null) {
            this.micronutrients = new Micronutrients();
            this.micronutrients.setMax(Micronutrients.Micronutrient.IRON, IHConfig.MAX_IRON.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.FOLATE, IHConfig.MAX_FOLATE.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.B12, IHConfig.MAX_B12.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.THIAMIN, IHConfig.MAX_THIAMIN.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.VITAMIN_C, IHConfig.MAX_VITAMIN_C.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.VITAMIN_A, IHConfig.MAX_VITAMIN_A.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.VITAMIN_D, IHConfig.MAX_VITAMIN_D.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.VITAMIN_E, IHConfig.MAX_VITAMIN_E.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.MAGNESIUM, IHConfig.MAX_MAGNESIUM.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.POTASSIUM, IHConfig.MAX_POTASSIUM.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.CALCIUM, IHConfig.MAX_CALCIUM.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.PHOSPHORUS, IHConfig.MAX_PHOSPHORUS.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.ZINC, IHConfig.MAX_ZINC.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.IODINE, IHConfig.MAX_IODINE.get());
            this.micronutrients.setMax(Micronutrients.Micronutrient.SODIUM, IHConfig.MAX_SODIUM.get());
            // Sodium's ceiling is config-driven for the same reason its depth is: the 0.6 default
            // is a balance guess, and a pack that wants sodium to be deficiency-only (ceiling 1.0)
            // should not need a recompile to say so. Applied before loadNBTData, which means a
            // persisted ceiling wins over config on an existing save — the same precedence the
            // maxima already have, and deliberately consistent rather than cleverer in one field.
            this.micronutrients.setToxicityCeiling(Micronutrients.Micronutrient.SODIUM,
                    IHConfig.SODIUM_TOXICITY_CEILING.get());
        }
        return this.micronutrients;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == MICRONUTRIENTS) {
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
