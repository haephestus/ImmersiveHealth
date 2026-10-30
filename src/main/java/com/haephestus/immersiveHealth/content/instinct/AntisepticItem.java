package com.haephestus.immersiveHealth.content.instinct;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * An antiseptic wipe: cleans a wound region and, on success, cancels a wound infection still
 * incubating there — the topical, preventive half of infection control, never a cure (D-074).
 *
 * <p><b>Same rule as {@link DisinfectionTapesItem}, different model kind.</b> The tape is a
 * GeckoLib shape ({@code bengdai}) and extends {@link
 * com.haephestus.immersiveHealth.client.item.IHGeoItem}; the wipe is a flat sprite (vanilla
 * {@code item/generated}) and so is a plain {@link Item}. Both delegate to the shared
 * {@link Treatment#disinfect} operation, where the rule actually lives; this class is only the
 * flat-model adapter for it.
 *
 * <p>Consumed on any use, like the tapes: a wipe already wiped is gone whether or not it helped.
 */
public class AntisepticItem extends Item {

    public AntisepticItem() {
        super(new Properties());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // The disinfect operation reaches the disease model and so needs the player; the adapter
        // still owns the consume/message rule, so it is a lambda rather than a method reference.
        return Treatment.apply(level, player, hand, injury -> Treatment.disinfect(player, injury), true);
    }
}
