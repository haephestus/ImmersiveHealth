package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.IHContainerBlockEntity;
import com.haephestus.immersiveHealth.content.MenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Menu shared by the two storage boxes: the 36-slot anti-collision box and the 9-slot
 * medical box.
 *
 * <p><b>One class for both sizes, not two copy-pasted menus.</b> Upstream ships two menus
 * whose only difference is the guest-slot grid (9x4 at origin (7,25) vs 3x3 at origin
 * (61,14)) and the player offset that follows from the texture height (200 vs 166). The
 * slot grid is a pure function of size, so this menu picks it from
 * {@link #containerSlots}/{@link #playerSlots} and the screen picks its textures from the
 * same size.
 *
 * <p><b>Every coordinate below is decoded from the upstream bytecode, not measured from
 * the textures.</b> {@code BoxguiMenu} adds its 36 slots at {@code x = 7 + 18*col},
 * {@code y = 25 + 18*row}, index {@code col*4 + row}; {@code MediMenu} at
 * {@code x = 61 + 18*col}, {@code y = 14 + 18*row}, index {@code col*3 + row}; player
 * inventory at {@code x = 8 + 18*col} with rows starting {box 118, medi 84} and hotbar at
 * {box 176, medi 142}. {@link StorageMenuLayoutTest} locks these down.
 *
 * <p><b>Network path.</b> The server menu is built by the provider with the block entity
 * in hand; the client menu is built from the {@code FriendlyByteBuf} written by
 * {@code StorageMenuFactory}, which carries the block position so the screen can find the
 * same entity. {@link #startOpen}/{@link #stopOpen} (server side only) drive the lid
 * animation — see {@link IHContainerBlockEntity}.
 */
public final class StorageMenu extends AbstractContainerMenu {

    /** A slot position; {@code index} is the value handed to {@link Slot}. */
    public record SlotPos(int index, int x, int y) {}

    public static final int BOX_SIZE = 36;
    public static final int MEDI_SIZE = 9;

    private final Container container;
    private final ContainerLevelAccess access;
    private final int containerSize;

    public StorageMenu(int containerId, Inventory inventory, FriendlyByteBuf buffer) {
        this(containerId, inventory, buffer.readBlockPos());
    }

    /**
     * Client path: the position comes from the open-screen packet.
     */
    public StorageMenu(int containerId, Inventory inventory, BlockPos pos) {
        this(containerId, inventory, findContainer(inventory, pos));
    }

    /**
     * Server path.
     *
     * @param container the box's block entity. {@code null} only when the client cannot
     *                  find the entity (a desync this server never produces); the fallback
     *                  is a blank 36-slot container so the screen renders instead of
     *                  crashing on a null dereference.
     */
    public StorageMenu(int containerId, Inventory inventory, @Nullable IHContainerBlockEntity container) {
        super(MenuTypes.STORAGE_MENU.get(), containerId);
        this.container = container != null ? container : new SimpleContainer(BOX_SIZE);
        this.containerSize = this.container.getContainerSize();
        boolean isBox = this.containerSize == BOX_SIZE;

        for (SlotPos p : containerSlots(this.containerSize)) {
            addSlot(new Slot(this.container, p.index(), p.x(), p.y()));
        }
        for (SlotPos p : playerSlots(this.containerSize)) {
            addSlot(new Slot(inventory, p.index(), p.x(), p.y()));
        }

        this.access = container != null
                ? ContainerLevelAccess.create(container.getLevel(), container.getBlockPos())
                : ContainerLevelAccess.NULL;
        if (container != null && !inventory.player.level().isClientSide) {
            container.startOpen(inventory.player);
        }
    }

    @Nullable
    private static IHContainerBlockEntity findContainer(Inventory inventory, BlockPos pos) {
        return inventory.player.level().getBlockEntity(pos) instanceof IHContainerBlockEntity be
                ? be
                : null;
    }

    /**
     * The guest-slot grid for a box of the given size. Column-major layout (index advances
     * down a column, then the next column), matching the upstream containers: the
     * anti-collision box fills its 9x4 grid column by column, the medical box its 3x3 one.
     */
    static List<SlotPos> containerSlots(int size) {
        List<SlotPos> out = new ArrayList<>();
        if (size == BOX_SIZE) {
            for (int col = 0; col < 9; col++) {
                for (int row = 0; row < 4; row++) {
                    out.add(new SlotPos(col * 4 + row, 7 + 18 * col, 25 + 18 * row));
                }
            }
        } else {
            for (int col = 0; col < 3; col++) {
                for (int row = 0; row < 3; row++) {
                    out.add(new SlotPos(col * 3 + row, 61 + 18 * col, 14 + 18 * row));
                }
            }
        }
        return out;
    }

    /**
     * The player inventory (rows 9..35) and hotbar (0..8), positioned to leave room for
     * the guest grid: the box's grid ends at y=95 in a 200px image, the box's player rows
     * start at 118 and hotbar at 176; the med box's end at 50 in a 166px image, rows at 84
     * and hotbar at 142.
     */
    static List<SlotPos> playerSlots(int size) {
        boolean box = size == BOX_SIZE;
        int invY = box ? 118 : 84;
        int hotY = box ? 176 : 142;
        List<SlotPos> out = new ArrayList<>();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                out.add(new SlotPos(col + row * 9 + 9, 8 + 18 * col, invY + 18 * row));
            }
        }
        for (int col = 0; col < 9; col++) {
            out.add(new SlotPos(col, 8 + 18 * col, hotY));
        }
        return out;
    }

    public int containerSize() {
        return containerSize;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            int playerStart = this.containerSize;
            if (index < this.containerSize) {
                if (!moveItemStackTo(stack, playerStart, playerStart + 36, true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                if (!moveItemStackTo(stack, 0, this.containerSize, false)) {
                    return ItemStack.EMPTY;
                }
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        if (this.container instanceof IHContainerBlockEntity be && !player.level().isClientSide) {
            be.stopOpen(player);
        }
        super.removed(player);
    }
}