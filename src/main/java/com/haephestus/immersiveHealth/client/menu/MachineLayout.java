package com.haephestus.immersiveHealth.client.menu;

import java.util.ArrayList;
import java.util.List;

/**
 * The slot geometry of one machine menu: how many container slots, where they sit, and where the
 * 27 player-inventory slots and 9 hotbar slots start.
 *
 * <p>The container slots are listed explicitly rather than generated from a grid because the
 * upstream machines are not grids: the extractor's first two slots are a vertical pair on the far
 * left and the rest a horizontal row, the thickener's four slots are scattered around its tank, the
 * chair adds a lone slot at (7,47) beside a 6x4 block. A "grid plus origin" model would describe
 * none of them, so the table is the data.
 *
 * <p>The player slots <em>are</em> a grid, so {@link #playerSlots()} generates them from the two Y
 * offsets the upstream menus hard-code (the row above the hotbar differs per GUI height).
 */
public record MachineLayout(int containerSize, List<MenuSlot> containerSlots, int playerInvY,
                            int hotbarY) {

    public MachineLayout {
        if (containerSize <= 0) {
            throw new IllegalArgumentException("containerSize must be > 0, got " + containerSize);
        }
        if (containerSlots.size() != containerSize) {
            throw new IllegalArgumentException("containerSlots has " + containerSlots.size()
                    + " entries but containerSize is " + containerSize);
        }
        for (int i = 0; i < containerSlots.size(); i++) {
            if (containerSlots.get(i).index() != i) {
                throw new IllegalArgumentException("containerSlots entry " + i
                        + " names container index " + containerSlots.get(i).index()
                        + "; entries must be listed in container-index order");
            }
        }
        containerSlots = List.copyOf(containerSlots);
    }

    /**
     * The 27 inventory slots (vanilla indices 9..35) followed by the 9 hotbar slots (0..8), all at
     * {@code x = 8 + 18*col} exactly as every upstream menu places them.
     */
    public List<MenuSlot> playerSlots() {
        List<MenuSlot> out = new ArrayList<>(36);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                out.add(MenuSlot.open(col + row * 9 + 9, 8 + 18 * col, playerInvY + 18 * row));
            }
        }
        for (int col = 0; col < 9; col++) {
            out.add(MenuSlot.open(col, 8 + 18 * col, hotbarY));
        }
        return out;
    }
}
