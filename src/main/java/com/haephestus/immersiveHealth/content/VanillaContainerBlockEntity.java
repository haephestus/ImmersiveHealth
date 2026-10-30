package com.haephestus.immersiveHealth.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jetbrains.annotations.Nullable;

/**
 * Block entity for the vanilla-model machines that hold an inventory: the thickener, the
 * thermostatic holder (tube) and the implant chair.
 *
 * <p><b>Why not {@link IHContainerBlockEntity}.</b> That class extends {@link IHGeoBlockEntity} to
 * drive the storage boxes' lid animation, which requires a GeckoLib renderer on the block. These
 * three have no geo model, so extending the geo entity would give them a renderer-less animation
 * cache and an {@code Open} flag nothing reads. The container half — a sized {@link NonNullList},
 * the hopper capability, save/load, position validity — is the same idea; only the lid is absent.
 *
 * <p><b>No lid, so {@code startOpen}/{@code stopOpen} are the inherited no-ops.</b> The menu
 * lifecycle still calls them (see {@code ContainerMenu}), harmlessly: the storage boxes use them to
 * lift a lid, these have nothing to lift.
 *
 * <p><b>Hopper support, copying the boxes.</b> Upstream implements {@code WorldlyContainer} on these
 * tile entities and hands the facing wrapper to Forge's item handler; H&amp;D supplies itself
 * through hoppers, so a reimplementation that skipped it would turn the machines into place-only
 * decorations.
 *
 * <p><b>Why the duplication with {@link IHContainerBlockEntity} is not factored out.</b> Sharing
 * would need a common superclass, but one entity must extend {@link IHGeoBlockEntity} and the other
 * {@link BlockEntity}; Java has no multiple inheritance, and a composition helper for {@code Container}
 * boilerplate that is one-line {@code ContainerHelper} delegations would cost more indirection than
 * it saves. The two are kept in step deliberately.
 */
public class VanillaContainerBlockEntity extends BlockEntity implements WorldlyContainer {

    private NonNullList<ItemStack> stacks;

    private final LazyOptional<? extends IItemHandler>[] handlers =
            SidedInvWrapper.create(this, Direction.values());

    public VanillaContainerBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.stacks = NonNullList.withSize(containerSize(), ItemStack.EMPTY);
    }

    /**
     * The slot count is a fact about the <em>block</em>, not this class: 4 for the thickener, 8 for
     * the thermostatic holder, 25 for the implant chair, per the upstream slot tables.
     */
    private int containerSize() {
        return getBlockState().getBlock() instanceof VanillaContainerBlock block
                ? block.getContainerSize()
                : 0;
    }

    // ------------------------------------------------------------------
    // WorldlyContainer / hopper behaviour
    // ------------------------------------------------------------------

    @Override
    public int[] getSlotsForFace(Direction side) {
        int[] slots = new int[stacks.size()];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = i;
        }
        return slots;
    }

    @Override
    public boolean canPlaceItemThroughFace(int index, ItemStack stack, @Nullable Direction side) {
        return true;
    }

    @Override
    public boolean canTakeItemThroughFace(int index, ItemStack stack, Direction side) {
        return true;
    }

    // ------------------------------------------------------------------
    // Container
    // ------------------------------------------------------------------

    @Override
    public int getContainerSize() {
        return stacks.size();
    }

    @Override
    public boolean isEmpty() {
        for (ItemStack stack : stacks) {
            if (!stack.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int index) {
        return stacks.get(index);
    }

    @Override
    public ItemStack removeItem(int index, int amount) {
        return ContainerHelper.removeItem(stacks, index, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int index) {
        return ContainerHelper.takeItem(stacks, index);
    }

    @Override
    public void setItem(int index, ItemStack stack) {
        stacks.set(index, stack);
        if (stack.getCount() > stack.getMaxStackSize()) {
            stack.setCount(stack.getMaxStackSize());
        }
        setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        if (level == null || level.getBlockEntity(worldPosition) != this) {
            return false;
        }
        return player.distanceToSqr(worldPosition.getX() + 0.5D, worldPosition.getY() + 0.5D,
                worldPosition.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void clearContent() {
        stacks.clear();
        setChanged();
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, stacks);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        // Do not rebuild `stacks` here: the constructor already sized it from the block, and
        // loadAllItems only overwrites the slots present in the tag.
        ContainerHelper.loadAllItems(tag, stacks);
    }

    /**
     * Nothing needs to reach clients about this entity: there is no lid to animate. The default
     * would ship the whole inventory to every client that can see the chunk, which is unnecessary —
     * slot contents already reach the client that opens the menu through {@code ContainerSetSlot}.
     */
    @Override
    public CompoundTag getUpdateTag() {
        return new CompoundTag();
    }

    // ------------------------------------------------------------------
    // Capability: hopper/item extraction
    // ------------------------------------------------------------------

    @Override
    public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
        if (!remove && side != null && cap == ForgeCapabilities.ITEM_HANDLER) {
            return handlers[side.ordinal()].cast();
        }
        return super.getCapability(cap, side);
    }

    @Override
    public void invalidateCaps() {
        for (LazyOptional<?> handler : handlers) {
            handler.invalidate();
        }
        super.invalidateCaps();
    }
}
