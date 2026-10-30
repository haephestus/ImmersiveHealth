package com.haephestus.immersiveHealth.content.instinct;

import com.haephestus.immersiveHealth.client.item.IHGeoItem;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Cleans a wound region, and on success prevents a wound infection still incubating there.
 *
 * <p><b>Topical and preventive, not a cure.</b> The tape cleans the wound and, through
 * {@code Treatment.disinfect(player, injury, region)}, cancels a wound infection on that region
 * before it presents. It does not cure an established infection — that is the antibiotic
 * injection's job.
 *
 * <p>The wound-care half succeeds on any region that needs attention (bleeding, fractured or
 * dressed) and spends the tape.
 *
 * <p><b>Extends {@link IHGeoItem}.</b> The tape's model is a GeckoLib shape
 * ({@code displaysettings/bengdai.item}), so it needs the geo renderer, exactly as
 * {@link SplintItem} does. The geo/texture/animation names are those the registry already used for
 * {@code disinfectiontapes}, so it renders unchanged.
 */
public class DisinfectionTapesItem extends IHGeoItem {

    public DisinfectionTapesItem() {
        super(new Properties(), "bengdai", "bengdai", "bengdai", null);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // The disinfect operation reaches the disease model and so needs the player; the adapter
        // still owns the consume/message rule, so it is a lambda rather than a method reference.
        return Treatment.apply(level, player, hand, injury -> Treatment.disinfect(player, injury), true);
    }
}
