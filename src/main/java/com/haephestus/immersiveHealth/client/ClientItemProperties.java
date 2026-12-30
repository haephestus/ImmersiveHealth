package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.content.DrinkEffects;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;
import com.haephestus.immersiveHealth.sim.DrinkDefinition;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.registries.ForgeRegistries;

@Mod.EventBusSubscriber(modid = ImmersiveHealthIds.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientItemProperties {
    private ClientItemProperties() {}

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            var bottle = ForgeRegistries.ITEMS.getValue(new ResourceLocation("immersivegear", "bottle_of_water"));
            if (bottle == null || bottle == net.minecraft.world.item.Items.AIR) return;

            ItemProperties.register(bottle, new ResourceLocation(ImmersiveHealthIds.MOD_ID, "bottle_fill"),
                    (stack, level, entity, seed) -> {
                        DrinkDefinition def = DrinkEffects.forStack(stack);
                        // If not configured as drink, fall back to NBT amount.
                        if (def == null) {
                            int amount = DrinkEffects.igAmountMb(stack);
                            int cap = DrinkEffects.igCapacityMb();
                            if (amount <= 0 || cap <= 0) return 0.0F;
                            return Math.max(0.0F, Math.min(1.0F, amount / (float) cap));
                        }
                        int cap = Math.max(1, def.capacity);
                        int charges = Math.max(0, Math.min(cap, DrinkEffects.charges(stack, def)));
                        return charges / (float) cap;
                    });
        });
    }
}
