package com.haephestus.immersiveHealth.content.instinct;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * An adhesive plaster: holds a scrape and nothing more. It is consumed on use rather than
 * left on the body — cheap enough to throw at every minor wound, and useless on anything a
 * bandage is for.
 */
public class PlasterItem extends Item {
    public PlasterItem() {
        super(new Item.Properties());
    }

    public PlasterItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return Treatment.apply(level, player, hand, Treatment::plaster, false);
    }
}
