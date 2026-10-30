package com.haephestus.immersiveHealth.content.instinct;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Holds light external bleeding. Covers the wound rather than healing it: the bleed is hidden
 * while the bandage is on ({@link com.haephestus.immersiveHealth.sim.WoundCare#effectiveBleed})
 * and comes straight back if it is knocked off by exertion or taken off.
 *
 * <p>The rules are all in {@code sim.WoundCare}; this is the adapter. See {@link Treatment}.
 */
public class BandageItem extends Item {
    public BandageItem() {
        super(new Properties());
    }

    public BandageItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return Treatment.apply(level, player, hand, Treatment::bandage, false);
    }
}
