package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Menu provider for the pathological examination table.
 *
 * <p><b>Always opens.</b> Right-clicking the table with no blood sample still opens the screen,
 * showing the bare instrument with an empty readout rather than refusing the interaction. The
 * earlier behaviour — returning {@code null} unless a {@code BLOODSAMPLES} item was held — was
 * worse than it looks: it made an empty machine indistinguishable from a broken one, and it
 * made the block look non-functional to anyone who had not yet drawn a sample. A machine you
 * have not used yet should look like a machine waiting to be used.
 *
 * <p>The protein cost is charged once, in {@code sim.BloodDraw}, at the moment the needle is
 * used. Re-opening the screen on an empty table costs nothing and reveals nothing, because the
 * only data it can display is whatever a sample captured.
 *
 * <p>The table holds no inventory of its own: it is a pure zero-slot screen. The sample is
 * <em>not</em> consumed — it stays in the player's hand so the same tube can be re-read — and
 * the server sends the panel it carries on the network channel.
 */
public final class BloodPanelMenuFactory implements MenuProvider {

    public static final Component TITLE =
            Component.translatable("container.immersivehealth.blood_test");

    private BloodPanelMenuFactory() {}

    /**
     * Always returns a provider.
     *
     * <p>Never returns {@code null}. A {@code null} here tells
     * {@link net.minecraft.world.level.block.Block#use} to fall through, which left the block
     * looking broken to anyone without a sample in hand.
     */
    public static MenuProvider maybeCreate(Level level, BlockPos pos, BlockState state,
                                           Player player, InteractionHand hand) {
        return new BloodPanelMenuFactory();
    }

    @Override
    public Component getDisplayName() {
        return TITLE;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new BloodPanelMenu(containerId, inventory, player);
    }
}