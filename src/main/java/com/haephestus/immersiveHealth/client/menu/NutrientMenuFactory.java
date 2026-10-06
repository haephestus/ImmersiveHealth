package com.haephestus.immersiveHealth.client.menu;

import com.haephestus.immersiveHealth.content.MenuTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Menu provider for the health analyser.
 *
 * <p><b>Always opens</b>, same as {@link BloodPanelMenuFactory} and for the same reason: an
 * analyser you have not yet fed should look like an analyser waiting for input, not like a
 * broken block. Whether a sample is present is a question the <em>screen</em> answers, by
 * showing an empty readout, not a question that decides whether the block responds at all.
 *
 * <p>Deliberately named without the {@code maybe} prefix its sibling carries. The name was
 * accurate when the factory could decline; now that it cannot, keeping it would document a
 * behaviour that no longer exists.
 */
public final class NutrientMenuFactory implements MenuProvider {

    public static final Component TITLE =
            Component.translatable("container.immersivehealth.health_analyzer");

    private NutrientMenuFactory() {}

    /** Always returns a provider. Never returns {@code null}. */
    public static MenuProvider create(Level level, BlockPos pos, BlockState state,
                                      Player player, InteractionHand hand) {
        return new NutrientMenuFactory();
    }

    @Override
    public Component getDisplayName() {
        return TITLE;
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new NutrientMenu(containerId, inventory);
    }
}