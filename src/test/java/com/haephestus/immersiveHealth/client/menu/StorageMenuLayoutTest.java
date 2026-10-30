package com.haephestus.immersiveHealth.client.menu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Locks the storage-box slot grids to the values decoded from the upstream bytecode.
 *
 * <p>These numbers came out of {@code BoxguiMenu}/{@code MediMenu}, not from eyeballing the
 * textures, and they are not obvious: the boxes fill column-major (index = {@code col*rows+row}),
 * the two grids have different origins, and the player rows sit at different heights because
 * the two GUIs are 200 and 166 pixels tall. A refactor that "simplifies" the loop to
 * row-major, or copies one origin onto both boxes, still compiles and still draws slots —
 * just in the wrong cells. This test is what catches that.
 *
 * <p>It is deliberately pure integer geometry ({@link StorageMenu#containerSlots} and
 * {@link StorageMenu#playerSlots} take and return ints), so it runs with the rest of the
 * pure tests, no client or registry bootstrap.
 */
class StorageMenuLayoutTest {

    private static void assertPos(StorageMenu.SlotPos slot, int index, int x, int y) {
        assertEquals(index, slot.index(), "index");
        assertEquals(x, slot.x(), "x");
        assertEquals(y, slot.y(), "y");
    }

    @Test
    @DisplayName("anti-collision box: 9x4 grid, origin (7,25), column-major")
    void antiCollisionBoxGrid() {
        List<StorageMenu.SlotPos> slots = StorageMenu.containerSlots(36);
        assertEquals(36, slots.size());
        assertPos(slots.get(0), 0, 7, 25);      // col 0, row 0
        assertPos(slots.get(12), 12, 61, 25);   // col 3, row 0
        assertPos(slots.get(16), 16, 79, 25);   // col 4, row 0
        assertPos(slots.get(35), 35, 151, 79);  // col 8, row 3
    }

    @Test
    @DisplayName("medical box: 3x3 grid, origin (61,14), column-major")
    void medicalBoxGrid() {
        List<StorageMenu.SlotPos> slots = StorageMenu.containerSlots(9);
        assertEquals(9, slots.size());
        assertPos(slots.get(0), 0, 61, 14);  // col 0, row 0
        assertPos(slots.get(4), 4, 79, 32);  // col 1, row 1
        assertPos(slots.get(8), 8, 97, 50);  // col 2, row 2
    }

    @Test
    @DisplayName("player slots: 27 inventory then 9 hotbar, offset by box height")
    void playerGridFollowsBoxSize() {
        List<StorageMenu.SlotPos> box = StorageMenu.playerSlots(36);
        assertEquals(36, box.size());
        assertPos(box.get(0), 9, 8, 118);    // first inventory slot (vanilla index 9)
        assertPos(box.get(26), 35, 152, 154); // last inventory slot (row 2, col 8)
        assertPos(box.get(27), 0, 8, 176);    // first hotbar slot
        assertPos(box.get(35), 8, 152, 176);  // last hotbar slot

        List<StorageMenu.SlotPos> medi = StorageMenu.playerSlots(9);
        assertEquals(36, medi.size());
        assertPos(medi.get(0), 9, 8, 84);    // box's player rows sit lower (image 200 tall)
        assertPos(medi.get(27), 0, 8, 142);  // medi's hotbar (image 166 tall)
    }
}