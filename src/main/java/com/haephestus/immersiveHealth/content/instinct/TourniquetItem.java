package com.haephestus.immersiveHealth.content.instinct;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The emergency stop: cuts the flow to a limb entirely, and kills the limb for as long as it
 * stays on ({@code WoundCareEvents} charges that every second). Fits limbs only, never the
 * head or chest.
 *
 * <p>It is <em>not</em> a strict upgrade on the clotting agent — it is faster and
 * certain, and it costs you the limb. That trade is the feature.
 *
 * <p>See {@link Treatment} for the shared mechanism.
 */
public class TourniquetItem extends Item {
    public TourniquetItem() {
        super(new Properties());
    }

    public TourniquetItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return Treatment.apply(level, player, hand, Treatment::tourniquet, false);
    }
}
