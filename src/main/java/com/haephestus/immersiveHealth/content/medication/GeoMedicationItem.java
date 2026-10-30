package com.haephestus.immersiveHealth.content.medication;

import com.haephestus.immersiveHealth.client.item.IHGeoItem;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * The geo-rendered twin of {@link MedicationItem}: identical per-substance identity and
 * behaviour, but the icon comes from a GeckoLib geo model because the shape (a syringe, a
 * bottle, an oral dropper) is not a flat sprite. See {@link IHGeoItem} for why these need a
 * custom renderer and why {@code geo}/{@code texture}/{@code animation} are separate names.
 */
public class GeoMedicationItem extends IHGeoItem implements Medication {

    private final MedicationType type;
    private final Form form;

    public GeoMedicationItem(Properties properties, String geo, String texture, String animation,
                             String idleAnimation, MedicationType type, Form form) {
        super(properties, geo, texture, animation, idleAnimation);
        this.type = type;
        this.form = form;
    }

    @Override
    public MedicationType type() {
        return type;
    }

    @Override
    public Form form() {
        return form;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return MedicationBehaviour.use(this, level, player, hand);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        MedicationBehaviour.appendTooltip(this, stack, tooltip);
    }
}
