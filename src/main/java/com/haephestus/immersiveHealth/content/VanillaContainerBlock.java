package com.haephestus.immersiveHealth.content;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Block shell for the vanilla-model machines that hold an inventory: the thickener, the
 * thermostatic holder (tube) and the implant chair.
 *
 * <p><b>Why this exists next to {@link IHContainerBlock}.</b> {@code IHContainerBlock} extends
 * {@link IHGeoBlock}, so it can only serve blocks whose model is drawn by a GeckoLib renderer on
 * a block entity. These three render through vanilla (a JSON model or the nine {@code blockstate}
 * variants), so attaching geo geometry to them would draw nothing where the block should be — the
 * exact "invisible block with a working collision box" failure {@link ModBlocks} warns about. The
 * two classes are otherwise the same idea: an {@link IHBlock} that also declares a slot count and
 * spawns a container entity of that size. Java's single inheritance is the only reason they are
 * two types rather than one.
 *
 * <p>The container size lives on the block, not the entity, for the same reason it does on
 * {@link IHContainerBlock}: a single entity class cannot know which of several sizes to allocate,
 * so the entity reads it from its own block. Sizes are the upstream tile sizes minus the dead
 * fifth slot of the thickener (upstream's tile has 5, its menu shows 4 — the menu is what the
 * player can reach).
 *
 * <p><b>Drops on break, like the storage boxes.</b> A machine whose contents survive being mined
 * is a dupe, so contents spill on removal.
 */
public class VanillaContainerBlock extends IHBlock implements EntityBlock {

    private final int containerSize;

    public VanillaContainerBlock(Properties properties, VariantSpec variant, int containerSize,
                                 @Nullable MenuFactory menuFactory) {
        super(properties, variant, menuFactory);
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
        return ModBlockEntities.VANILLA_CONTAINER.get().create(pos, state);
    }

    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState,
                         boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && level.getBlockEntity(pos) instanceof VanillaContainerBlockEntity container) {
            Containers.dropContents(level, pos, container);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }
}
