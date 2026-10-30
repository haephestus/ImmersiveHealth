package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class IHKeybinds {
    public static final KeyMapping OPEN_BODY_PANEL = new KeyMapping(
            "key.immersivehealth.open_body_panel",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_B,
            "key.categories.immersivehealth"
    );

    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(OPEN_BODY_PANEL);
    }
}
