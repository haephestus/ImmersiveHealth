package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;
import com.haephestus.immersiveHealth.content.ModItems;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ImmersiveHealthIds.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientItemColors {
    private ClientItemColors() {}

    @SubscribeEvent
    public static void onRegisterItemColors(RegisterColorHandlersEvent.Item event) {
        // minecraft:item/potion uses tintindex 0 for liquid.
        event.register((stack, tintIndex) -> tintIndex == 0 ? 0xFF7FCBFF : 0xFFFFFFFF,
                ModItems.PURIFIED_WATER_BOTTLE.get());
        event.register((stack, tintIndex) -> tintIndex == 0 ? 0xFF6F9FD6 : 0xFFFFFFFF,
                ModItems.WATER_BOTTLE.get());
    }
}
