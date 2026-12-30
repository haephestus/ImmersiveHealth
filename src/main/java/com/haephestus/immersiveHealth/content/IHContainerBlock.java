package com.haephestus.immersiveHealth.content;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Block shell for the geo blocks that hold an inventory: the two storage boxes, the extractor and
 * the purifier box.
 *
 * <p>Everything the renderer needs — geo, texture, animation names — is inherited from
 * {@link IHGeoBlock}; the only additions are the slot count and the inventory lifecycle.
 * The slot count is the number of guest slots the menu shows: 36 for
 * {@code medicalanticollisionbox}, 9 for {@code medicalbox}, 7 for {@code extractor}
 * ({@code ExtractMenu}) and 16 for {@code purifybox} ({@code PurifyMenu}). It lives on the block
 * because the entity reads it there and because the count is a per-block fact, not a property of the
 * entity class.
 *
 * <p>The vanilla-model machines that also hold an inventory (thickener, thermostatic holder, implant
 * chair) cannot use this class — it extends {@link IHGeoBlock} — so they use
 * {@link VanillaContainerBlock} instead; see D-056.
 *
 * <p><b>Drops on break.</b> A container is a container; contents that survive being mined are a
 * dupe. Contents are spilled into the world via {@link Containers#dropContents} when the block is
 * replaced.
 */
public class IHContainerBlock extends IHGeoBlock {

    private final int containerSize;

    public IHContainerBlock(Properties properties, VariantSpec variant, int geoVariant,
                            String geo, String texture,
                            @Nullable String idleAnimation,
                            @Nullable String openAnimation,
                            @Nullable String closeAnimation,
                            int containerSize,
                            @Nullable MenuFactory menuFactory) {
        super(properties, variant, geoVariant, geo, texture, idleAnimation, openAnimation,
                closeAnimation, menuFactory);
        if (containerSize <= 0) {
            throw new IllegalArgumentException("containerSize must be > 0, got " + containerSize);
        }
        this.containerSize = containerSize;
    }

    public int getContainerSize() {
        return containerSize;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return ModBlockEntities.IH_CONTAINER.get().create(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
            Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return type == ModBlockEntities.IH_CONTAINER.get()
                ? (lvl, pos, st, be) -> IHContainerBlockEntity.serverTick(lvl, pos, st, (IHContainerBlockEntity) be)
                : null;
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                         boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof IHContainerBlockEntity container) {
            Containers.dropContents(level, pos, container);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}