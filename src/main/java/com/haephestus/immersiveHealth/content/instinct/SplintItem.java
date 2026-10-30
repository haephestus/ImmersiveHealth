package com.haephestus.immersiveHealth.content.instinct;

import com.haephestus.immersiveHealth.client.item.IHGeoItem;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item.Properties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Holds a fracture, and only a fracture — it does nothing to a wound, and it will not go on
 * while the limb is still bleeding (stop the bleed first, then splint). Fits limbs only.
 *
 * <p><b>Why it extends {@link IHGeoItem} and not {@link Treatment}'s plain {@code Item}.</b>
 * The bone-fixation band's model is a GeckoLib geo shape, so it needs the geo renderer; the
 * class that owns that renderer is {@code IHGeoItem}. Extending it is what lets the splint be
 * the existing bonefixationbands item instead of a duplicate. The treatment logic is still the
 * shared {@link Treatment} helper — this class only adds the {@code use} entry point on top of
 * the renderer.
 */
public class SplintItem extends IHGeoItem {

    // The geo/texture/animation names are exactly those the registry used for
    // "bonefixationbands" before it gained behaviour, so the item renders unchanged.
    public SplintItem() {
        super(new Properties(), "bonefix", "bonefix", "bonefix", null);
    }

    public SplintItem(Properties properties) {
        super(properties, "bonefix", "bonefix", "bonefix", null);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        // The splint operation reaches the disease model (reducing a dislocation) and so needs the
        // player; the adapter still owns the consume/message rule, so it is a lambda.
        return Treatment.apply(level, player, hand, injury -> Treatment.splint(player, injury), false);
    }
}
