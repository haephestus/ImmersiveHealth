package com.haephestus.immersiveHealth.client;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;

/**
 * Client-only lifecycle, so a session cannot inherit the last one's state.
 *
 * <p>{@link ClientPlayerNetworkEvent.LoggingOut} rather than {@code PlayerEvent.PlayerLoggedOutEvent}:
 * the latter is the <em>server's</em> view of a player leaving, and this class is client-only, so
 * it would never fire here. The Forge client event is the one that actually runs when the local
 * player disconnects.
 *
 * <p>Exists because a HUD has no open-and-close moment to clear at. {@code ClientPanelHolder} gets
 * away with clearing from the panel's own close handler because a panel has to be opened before it
 * can be shown; a HUD is simply always drawn, so without this a player who joins a second server
 * would briefly see the first server's water numbers.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealthIds.MOD_ID,
        bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientLifecycleEvents {

    private ClientLifecycleEvents() {}

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientHydration.clear();
        ClientSymptomState.clear();
        ClientPanelHolder.clear();
        ClientBodyInjuryHolder.clear();
    }
}