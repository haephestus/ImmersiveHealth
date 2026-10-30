package com.haephestus.immersiveHealth.client.menu;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Locks the five machine menus' slot grids to the values decoded from the upstream bytecode.
 *
 * <p>These coordinates are not obvious: the extractor opens with a vertical pair at (8,15)/(8,53)
 * and then a horizontal row at y=15, the purifier has two 2x4 grids at x=24/42 and x=114/132, the
 * chair adds a lone slot at (7,47) beside a 6x4 block, and each menu's player rows sit at a
 * different height because the five GUIs are 166/190/190/150/205 pixels tall. A refactor that
 * "regularises" any of them still compiles and still draws slots — just in the wrong cells.
 *
 * <p>The item filters on the slots are deliberately not asserted here: evaluating them would resolve
 * {@code ModItems}/{@code Items} and drag the item registries into a pure unit test (see
 * {@link MachineLayouts}). This test is integer geometry only, which is exactly the part a refactor
 * breaks silently.
 */
class MachineMenuLayoutTest {

    private static void assertPos(MenuSlot slot, int index, int x, int y) {
        assertEquals(index, slot.index(), "index");
        assertEquals(x, slot.x(), "x");
        assertEquals(y, slot.y(), "y");
    }

    private static void assertPlayerGridFollows(MachineLayout layout) {
        List<MenuSlot> player = layout.playerSlots();
        assertEquals(36, player.size(), "player slots");
        assertPos(player.get(0), 9, 8, layout.playerInvY());      // first inventory slot
        assertPos(player.get(26), 35, 152, layout.playerInvY() + 36); // last inventory slot
        assertPos(player.get(27), 0, 8, layout.hotbarY());        // first hotbar slot
        assertPos(player.get(35), 8, 152, layout.hotbarY());      // last hotbar slot
    }

    @Test
    @DisplayName("extractor: 7 slots, player rows at 84/142")
    void extract() {
        MachineLayout l = MachineLayouts.EXTRACT;
        assertEquals(7, l.containerSize());
        assertPos(l.containerSlots().get(0), 0, 8, 15);
        assertPos(l.containerSlots().get(1), 1, 8, 53);
        assertPos(l.containerSlots().get(6), 6, 136, 15);
        assertPlayerGridFollows(l);
    }

    @Test
    @DisplayName("thickener: 4 slots, player rows at 108/166")
    void thickener() {
        MachineLayout l = MachineLayouts.THICKENER;
        assertEquals(4, l.containerSize());
        assertPos(l.containerSlots().get(0), 0, 25, 73);
        assertPos(l.containerSlots().get(2), 2, 133, 41);
        assertPos(l.containerSlots().get(3), 3, 133, 73);
        assertPlayerGridFollows(l);
    }

    @Test
    @DisplayName("purifier: two 2x4 grids (24/42 and 114/132), player rows at 108/166")
    void purify() {
        MachineLayout l = MachineLayouts.PURIFY;
        assertEquals(16, l.containerSize());
        assertPos(l.containerSlots().get(0), 0, 24, 12);
        assertPos(l.containerSlots().get(7), 7, 42, 66);
        assertPos(l.containerSlots().get(8), 8, 114, 12);
        assertPos(l.containerSlots().get(15), 15, 132, 66);
        assertPlayerGridFollows(l);
    }

    @Test
    @DisplayName("tube: 4x2 grid, player rows at 68/126")
    void tube() {
        MachineLayout l = MachineLayouts.TUBE;
        assertEquals(8, l.containerSize());
        assertPos(l.containerSlots().get(0), 0, 52, 14);
        assertPos(l.containerSlots().get(1), 1, 52, 32);
        assertPos(l.containerSlots().get(7), 7, 106, 32);
        assertPlayerGridFollows(l);
    }

    @Test
    @DisplayName("chair: lone slot (7,47) beside a 6x4 block, player rows at 122/180")
    void chair() {
        MachineLayout l = MachineLayouts.CHAIRBOX;
        assertEquals(25, l.containerSize());
        assertPos(l.containerSlots().get(0), 0, 7, 47);
        assertPos(l.containerSlots().get(1), 1, 42, 29);
        assertPos(l.containerSlots().get(7), 7, 60, 65);
        assertPos(l.containerSlots().get(13), 13, 115, 29);
        assertPos(l.containerSlots().get(24), 24, 151, 83);
        assertPlayerGridFollows(l);
    }
}
