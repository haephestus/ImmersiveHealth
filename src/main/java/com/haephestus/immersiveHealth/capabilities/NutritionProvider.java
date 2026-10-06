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

/** Hands out the Nutrition capability for a player. */
public class NutritionProvider implements ICapabilityProvider, INBTSerializable<CompoundTag> {

    public static final Capability<Nutrition> NUTRITION =
            CapabilityManager.get(new CapabilityToken<>() {});

    private Nutrition nutrition = null;
    private final LazyOptional<Nutrition> optional = LazyOptional.of(this::create);

    /**
     * Apply the configured pool depths to a freshly constructed {@link Nutrition}.
     *
     * <p>This is the one place config enters the capability. The maxima are set here
     * rather than read inside {@link Nutrition} for two reasons: the capability has to
     * stay constructible in a unit test with no Forge context (a config read would
     * throw), and a pool depth needs {@code setMaxProtein} so an existing value is
     * clamped down rather than left floating above a shrunken pool.
     *
     * <p>Trade-off: the depths are read once per attach, so lowering {@code maxProtein}
     * in the TOML applies to players who join afterwards. Players already online keep the
     * pool they joined with until they next respawn. That is deliberate — shrinking a
     * pool under a live player is a migration question, and the honest version of it is
     * "reconnect", not "silently clamp someone's reserves mid-session".
     */
    private Nutrition create() {
        if (this.nutrition == null) {
            this.nutrition = new Nutrition();
            this.nutrition.setMaxProtein(IHConfig.MAX_PROTEIN.get());
            this.nutrition.setMaxCarbohydrate(IHConfig.MAX_CARBOHYDRATE.get());
            this.nutrition.setMaxFat(IHConfig.MAX_FAT.get());
        }
        return this.nutrition;
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == NUTRITION) {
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