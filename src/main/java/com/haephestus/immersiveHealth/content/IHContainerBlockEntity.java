package com.haephestus.immersiveHealth.content;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.SidedInvWrapper;
import org.jetbrains.annotations.Nullable;
import com.haephestus.immersiveHealth.content.ModItems;

/**
 * Block entity for the geo blocks that hold an inventory: {@code medicalanticollisionbox} (36
 * slots), {@code medicalbox} (9), {@code extractor} (7) and {@code purifybox} (16). The three
 * vanilla-model machines with inventories use {@link VanillaContainerBlockEntity} instead — they have
 * no geo to animate and so no reason to extend {@link IHGeoBlockEntity} (D-056).
 *
 * <p>This is the mod's <em>first</em> block inventory, which is why it exists at all:
 * D-020 held all menus back, and D-011 rejected holding inventory in raw NBT on the block.
 * A screen with slots implies a container on the block entity, so these get a dedicated
 * entity instead of the shared render-only {@link IHGeoBlockEntity}.
 *
 * <p><b>Why a separate entity rather than inventory on the shared one.</b> The shared
 * entity is deliberately stateless beyond the {@code open} lid flag, and bolting a
 * {@code NonNullList} onto it would give every geo block a useless zero-slot inventory plus a
 * hopper capability it must not have. Size also lives on the block
 * ({@link IHContainerBlock#getContainerSize()}), and a single shared entity cannot
 * know which size to allocate — the entity reads it from its own block, so this type serves
 * all four.
 *
 * <p><b>Hopper support.</b> Upstream implements {@code WorldlyContainer} on both box tile
 * entities and hands the facing wrapper to Forge's item handler. That is behaviour, not
 * style — H&amp;D supplies itself with stacks through hoppers, and a reimplementation that
 * skipped it would quietly turn the boxes into place-only decorations.
 *
 * <p><b>Why the lid opens here and not earlier.</b> {@code IHGeoBlockEntity} already ships
 * the {@code open} flag and the lid animation controllers; what did not exist was anything
 * that flips the flag. {@link #startOpen}/{@link #stopOpen} are the two sides of the menu
 * lifecycle (server only — see {@code StorageMenu}), so opening the box also lifts its lid
 * and the last viewer closing it drops the lid again. The viewer count matters: with two
 * players both sides decrement, and a simple {@code setOpen(false)} on the first close
 * would shut the lid on a box someone is still browsing.
 */
public class IHContainerBlockEntity extends IHGeoBlockEntity implements WorldlyContainer {

    /** How many viewers currently have this box's menu open; drives the lid. Per-session only. */
    private int openers = 0;

    private NonNullList<ItemStack> stacks;

    private final LazyOptional<? extends IItemHandler>[] handlers =
            SidedInvWrapper.create(this, Direction.values());

    public IHContainerBlockEntity(BlockEntityType<? extends IHGeoBlockEntity> type, BlockPos pos,
                                  BlockState state) {
        super(type, pos, state);
        this.stacks = NonNullList.withSize(containerSize(), ItemStack.EMPTY);
    }

    /**
     * The slot count is a fact about the <em>block</em>, not this class: 36 for the
     * anti-collision box, 9 for the medical box, per the upstream slot tables.
     */
    private int containerSize() {
        return getBlockState().getBlock() instanceof IHContainerBlock block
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

    @Override
    public void startOpen(Player player) {
        if (player.isSpectator()) {
            return;
        }
        openers++;
        setOpen(true);
    }

    @Override
    public void stopOpen(Player player) {
        if (player.isSpectator()) {
            return;
        }
        openers = Math.max(0, openers - 1);
        setOpen(openers > 0);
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
        // Do NOT rebuild `stacks` here. The constructor already sized it, and `load` also
        // runs for the lid-only update packet that IHGeoBlockEntity sends (which carries no
        // "Items" list) — rebuilding would wipe the client's displayed contents every time a
        // nearby player opens or closes the box. ContainerHelper.loadAllItems only overwrites
        // the slots present in the tag, so a partial update leaves the rest alone.
        ContainerHelper.loadAllItems(tag, stacks);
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

    public static void serverTick(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                                  net.minecraft.world.level.block.state.BlockState state,
                                  IHContainerBlockEntity be) {
        if (state.is(ModBlocks.PURIFYBOX.get())) {
            serverTickPurify(level, pos, state, be);
            return;
        }
        serverTickContaminate(level, pos, state, be);
    }

    private static void serverTickContaminate(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                                              net.minecraft.world.level.block.state.BlockState state,
                                              IHContainerBlockEntity be) {
        if (level.getGameTime() % 200 != 0) return; // every 10s
        net.minecraft.resources.ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.BLOCKS.getKey(state.getBlock());
        if (id == null || isSafeMedicalContainer(id.toString())) return;
        boolean changed = false;
        for (int i = 0; i < be.stacks.size(); i++) {
            ItemStack stack = be.stacks.get(i);
            if (stack.isEmpty()) continue;
            net.minecraft.world.item.Item contaminated = contaminatedCounterpart(stack.getItem());
            if (contaminated == null) continue;
            ItemStack dirty = new ItemStack(contaminated, stack.getCount());
            dirty.setTag(stack.getTag());
            be.stacks.set(i, dirty);
            changed = true;
        }
        if (changed) be.setChanged();
    }

    public static boolean isSafeMedicalContainer(String id) {
        for (String s : com.haephestus.immersiveHealth.config.IHConfig.SAFE_MEDICAL_CONTAINERS.get()) {
            if (s.equals(id)) return true;
        }
        return false;
    }

    /** Returns contaminated counterpart for a clean item, or null if not contaminable. */
    public static net.minecraft.world.item.Item contaminatedCounterpart(net.minecraft.world.item.Item item) {
        if (item == ModItems.BROADSPECTRUMANTIBIOTICSSYRINGE.get()) return ModItems.CONTAMINATED_BROADSPECTRUMANTIBIOTICSSYRINGE.get();
        if (item == ModItems.FESTERBLOCKERSPRINGE.get()) return ModItems.CONTAMINATEDFESTERBLOCKERSPRINGE.get();
        if (item == ModItems.RIBAVIRINSYRINGE.get()) return ModItems.CONTAMINATEDRIBAVIRINSYRINGES.get();
        if (item == ModItems.ZOMBICIDEANTISERUMSYRINGE.get()) return ModItems.CONTAMINATEDZOMBICIDESYRINGES.get();
        if (item == ModItems.METRONIDAZOLE_HIGHDOSESYRINGE.get()) return ModItems.CONTAMINATED_METRONIDAZOLE_HIGHDOSESYRINGE.get();
        if (item == ModItems.MORPHINE_HIGHDOSESYRINGE.get()) return ModItems.CONTAMINATED_MORPHINE_HIGHDOSESYRINGE.get();
        if (item == ModItems.ADRENALINE_HIGHDOSESYRINGE.get()) return ModItems.CONTAMINATED_ADRENALINE_HIGHDOSESYRINGE.get();
        if (item == ModItems.MULTIVITAMIN_HIGHDOSE.get()) return ModItems.CONTAMINATED_MULTIVITAMIN_HIGHDOSE.get();
        if (item == ModItems.MULTIMINERAL_HIGHDOSE.get()) return ModItems.CONTAMINATED_MULTIMINERAL_HIGHDOSE.get();
        if (item == ModItems.COMPLETE_SUPPLEMENT_HIGHDOSE.get()) return ModItems.CONTAMINATED_COMPLETE_SUPPLEMENT_HIGHDOSE.get();
        if (item == ModItems.PROCOAGULANT_SYRINGE.get()) return ModItems.CONTAMINATED_PROCOAGULANT_SYRINGE.get();
        if (item == ModItems.ANTICOAGULANT_SYRINGE.get()) return ModItems.CONTAMINATED_ANTICOAGULANT_SYRINGE.get();
        return null;
    }

    /**
     * Purifybox processing: converts contaminated syringes (left slots 0-7) into clean counterparts
     * (right slots 8-15). Explicit mapping (irregular names exist).
     */
    public static void serverTickPurify(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
                                        net.minecraft.world.level.block.state.BlockState state,
                                        IHContainerBlockEntity be) {
        if (level.getGameTime() % 100 != 0) return; // ~5s per item
        for (int in = 0; in <= 7 && in < be.stacks.size(); in++) {
            ItemStack input = be.stacks.get(in);
            if (input.isEmpty()) continue;
            net.minecraft.world.item.Item purified = purifiedCounterpart(input.getItem());
            if (purified == null) continue;
            for (int out = 8; out <= 15 && out < be.stacks.size(); out++) {
                ItemStack output = be.stacks.get(out);
                if (output.isEmpty()) {
                    be.stacks.set(out, new ItemStack(purified));
                    input.shrink(1);
                    be.setChanged();
                    return;
                }
                if (output.is(purified) && output.getCount() < output.getMaxStackSize()) {
                    output.grow(1);
                    input.shrink(1);
                    be.setChanged();
                    return;
                }
            }
            return; // no output room
        }
    }

    /** Returns the clean/purified counterpart item, or null if not purifiable. */
    public static net.minecraft.world.item.Item purifiedCounterpart(net.minecraft.world.item.Item item) {
        if (item == ModItems.CONTAMINATEDSYRINGES.get()) return ModItems.EMPTYHIGHDOSESYRINGE.get();
        if (item == ModItems.CONTAMINATED_MULTIVITAMIN_HIGHDOSE.get()) return ModItems.MULTIVITAMIN_HIGHDOSE.get();
        if (item == ModItems.CONTAMINATED_MULTIMINERAL_HIGHDOSE.get()) return ModItems.MULTIMINERAL_HIGHDOSE.get();
        if (item == ModItems.CONTAMINATED_COMPLETE_SUPPLEMENT_HIGHDOSE.get()) return ModItems.COMPLETE_SUPPLEMENT_HIGHDOSE.get();
        if (item == ModItems.CONTAMINATED_BROADSPECTRUMANTIBIOTICSSYRINGE.get()) return ModItems.BROADSPECTRUMANTIBIOTICSSYRINGE.get();
        if (item == ModItems.CONTAMINATEDFESTERBLOCKERSPRINGE.get()) return ModItems.FESTERBLOCKERSPRINGE.get();
        if (item == ModItems.CONTAMINATEDRIBAVIRINSYRINGES.get()) return ModItems.RIBAVIRINSYRINGE.get();
        if (item == ModItems.CONTAMINATEDZOMBICIDESYRINGES.get()) return ModItems.ZOMBICIDEANTISERUMSYRINGE.get();
        if (item == ModItems.CONTAMINATED_METRONIDAZOLE_HIGHDOSESYRINGE.get()) return ModItems.METRONIDAZOLE_HIGHDOSESYRINGE.get();
        if (item == ModItems.CONTAMINATED_MORPHINE_HIGHDOSESYRINGE.get()) return ModItems.MORPHINE_HIGHDOSESYRINGE.get();
        if (item == ModItems.CONTAMINATED_ADRENALINE_HIGHDOSESYRINGE.get()) return ModItems.ADRENALINE_HIGHDOSESYRINGE.get();
        if (item == ModItems.CONTAMINATED_PROCOAGULANT_SYRINGE.get()) return ModItems.EMPTYHIGHDOSESYRINGE.get();
        if (item == ModItems.CONTAMINATED_ANTICOAGULANT_SYRINGE.get()) return ModItems.EMPTYHIGHDOSESYRINGE.get();
        return null;
    }
}
