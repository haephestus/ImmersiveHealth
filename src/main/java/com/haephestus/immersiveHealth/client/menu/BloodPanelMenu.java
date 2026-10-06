package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.client.ClientPanelHolder;
import com.haephestus.immersiveHealth.content.BloodPanelCodec;
import com.haephestus.immersiveHealth.content.MenuTypes;
import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.network.IHNetwork;
import com.haephestus.immersiveHealth.sim.BloodPanel;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * Menu for the pathological examination table blood test.
 *
 * <p>Server-side: reads the {@link BloodPanel} snapshot carried by the blood sample in the
 * player's hand and pushes it to the client via {@link IHNetwork#sendPanel}. Client-side:
 * displays it through {@link BloodPanelScreen}, which polls
 * {@link ClientPanelHolder#latest()} every frame.
 *
 * <p><b>The sample is not consumed.</b> Earlier this constructor shrank the held stack, which
 * was wrong twice over: it destroyed a physical object the player had paid protein for, and it
 * meant the only way to see one's own results twice was to bleed twice. The sample is an object
 * in the world; a microscope should not eat it. It also made the "no sample" path unreachable
 * in practice, because opening the table had already destroyed the evidence for that case.
 *
 * <p><b>There is no fallback to live capabilities.</b> The panel shows only what the sample
 * captured, at the instant it was drawn. Falling back to
 * {@code BloodPanel.from(nutrition, micros)} when no sample was held quietly turned a
 * historical record into a live one — the table would report your body as it is now while
 * claiming to be showing a past reading, which is the one thing a diagnostic screen must never
 * do. With no sample the server sends an empty payload and the client renders an empty readout.
 *
 * <p>No slots: the sample lives in the player's hand, not in a container, so
 * {@link AbstractContainerMenu} is sufficient and no custom slots are needed.
 */
public final class BloodPanelMenu extends AbstractContainerMenu {

    public BloodPanelMenu(int containerId, Inventory inventory, FriendlyByteBuf data) {
        this(containerId, inventory, inventory.player);
    }

    public BloodPanelMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, inventory.player);
    }

    public BloodPanelMenu(int containerId, Inventory inventory, Player player) {
        super(MenuTypes.BLOOD_PANEL_MENU.get(), containerId);
        if (player instanceof ServerPlayer serverPlayer) {
            sendHeldSamplePanel(serverPlayer);
        }
    }

    private void sendHeldSamplePanel(ServerPlayer player) {
        BloodPanel panel = readHeldSample(player);

        if (panel != null) {
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            BloodPanelCodec.write(buf, panel);
            IHNetwork.sendPanel(player, buf);
        } else {
            // An explicit empty payload, not silence. ClientPanelHolder is static and outlives
            // the screen, so staying quiet would leave the previous reading on screen and an
            // empty table would show whatever the last sample happened to contain.
            IHNetwork.sendPanel(player, new byte[0]);
        }
    }

    /**
     * Reads the sample's snapshot without removing it.
     *
     * <p>Main hand first, then off hand: {@code MenuProvider} is not handed the interacting
     * hand, so the menu cannot know which one {@code Block#use} saw, and the off hand is the
     * only other place a sample could plausibly be held.
     *
     * @return the panel, or {@code null} if no readable sample is held
     */
    private static BloodPanel readHeldSample(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack held = player.getItemInHand(hand);
            if (held.is(ModItems.BLOODSAMPLES.get())) {
                BloodPanel panel = BloodPanelCodec.readSample(held);
                if (panel != null) {
                    return panel;
                }
            }
        }
        return null;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }
}