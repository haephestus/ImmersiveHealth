package com.haephestus.immersiveHealth.content.instinct;

import com.haephestus.immersiveHealth.content.DrinkEffects;
import com.haephestus.immersiveHealth.sim.DrinkDefinition;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;

/**
 * Dirty/contaminated water in a vanilla-style potion bottle. Must be boiled/purified before safe.
 */
public class WaterBottleItem extends Item {
    public WaterBottleItem() {
        super(new Item.Properties().stacksTo(1).craftRemainder(Items.GLASS_BOTTLE));
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (entity instanceof ServerPlayer serverPlayer) {
            CriteriaTriggers.CONSUME_ITEM.trigger(serverPlayer, stack);
            serverPlayer.awardStat(Stats.ITEM_USED.get(this));
        }

        DrinkDefinition def = DrinkEffects.forStack(result);
        if (def == null) {
            def = DrinkDefinition.builder("immersivehealth:water_bottle")
                    .hydration(8).capacity(4).purity(0.0).emptiesInto("minecraft:glass_bottle").build();
        }
        if (!(entity instanceof Player player) || level.isClientSide) return result;

        double purity = DrinkEffects.effectivePurity(result, def);
        int sipMb = DrinkEffects.sipAmountMb(player, result, def);
        if (sipMb <= 0) return result; // no need
        DrinkEffects.apply(player, def, com.haephestus.immersiveHealth.config.IHConfig.DIRTY_WATER_SICKNESS_CHANCE.get(), purity, DrinkEffects.hydrationUnitsForSip(def, sipMb));
        if (purity < 1.0) {
            com.haephestus.immersiveHealth.events.DiseaseEvents.exposeContaminatedDrink(player, 1.0, 1.0 - purity);
        }

        boolean consumed = DrinkEffects.consumeMb(result, def, player, sipMb);
        if (def.isContainer()) {
            if (consumed || DrinkEffects.charges(result, def) <= 0) {
                return replacementOrGlass(def);
            }
            return result;
        }
        return replacementOrGlass(def);
    }

    private static ItemStack replacementOrGlass(DrinkDefinition def) {
        if (def != null && def.emptiesInto != null && !def.emptiesInto.isBlank()) {
            net.minecraft.resources.ResourceLocation next = new net.minecraft.resources.ResourceLocation(def.emptiesInto);
            net.minecraft.world.item.Item item = net.minecraft.core.registries.BuiltInRegistries.ITEM.get(next);
            if (item != null && item != Items.AIR) return new ItemStack(item);
        }
        return new ItemStack(Items.GLASS_BOTTLE);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        DrinkDefinition def = DrinkEffects.forStack(stack);
        if (def == null) {
            def = DrinkDefinition.builder("immersivehealth:water_bottle").hydration(8).capacity(4).purity(0.0).build();
        }
        if (!def.isContainer()) return false;
        int charges = DrinkEffects.charges(stack, def);
        return charges > 0 && charges < def.capacity;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        DrinkDefinition def = DrinkEffects.forStack(stack);
        if (def == null) {
            def = DrinkDefinition.builder("immersivehealth:water_bottle").hydration(8).capacity(4).purity(0.0).build();
        }
        if (!def.isContainer() || def.capacity <= 0) return 13;
        int charges = Math.max(0, Math.min(def.capacity, DrinkEffects.charges(stack, def)));
        return Math.round(13.0F * charges / (float) def.capacity);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x6FA8DC; // dirty water blue-grey
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) { return UseAnim.DRINK; }
    @Override
    public int getUseDuration(ItemStack stack) { return 32; }
    @Override
    public SoundEvent getDrinkingSound() { return SoundEvents.GENERIC_DRINK; }
    @Override
    public SoundEvent getEatingSound() { return SoundEvents.GENERIC_DRINK; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }
}
