package com.haephestus.immersiveHealth.client;

import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.content.ImmersiveHealthIds;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.api.distmarker.OnlyIn;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Cancels the vanilla HUD bars the pack has opted out of.
 *
 * <p>You cannot un-register vanilla overlays; you can only tell Forge not to draw them.
 * The enabled toggle sits in {@link IHConfig#SHOW_HEALTH_BAR} / {@link IHConfig#SHOW_HUNGER_BAR}
 * / {@link IHConfig#SHOW_EXPERIENCE_HUD}; turning one off pulls that bar from the screen and
 * hands the slot back to whichever ImmersiveHealth overlay is registered above it.
 *
 * <p>Server-side play values are unaffected: turning the bar off does not turn off the system.
 * The numbers still move behind the panel; you just can't see them on the corner of the screen.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealthIds.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE,
        value = Dist.CLIENT)
@OnlyIn(Dist.CLIENT)
public final class ClientVanillaOverlays {

    private ClientVanillaOverlays() {}

    @SubscribeEvent
    public static void onRenderGuiOverlayPre(RenderGuiOverlayEvent.Pre event) {
        var overlayId = event.getOverlay().id();
        if (overlayId.equals(VanillaGuiOverlay.PLAYER_HEALTH.id())
                && !IHConfig.SHOW_HEALTH_BAR.get()) {
            event.setCanceled(true);
        } else if (overlayId.equals(VanillaGuiOverlay.FOOD_LEVEL.id())
                && !IHConfig.SHOW_HUNGER_BAR.get()) {
            event.setCanceled(true);
        } else if (overlayId.equals(VanillaGuiOverlay.EXPERIENCE_BAR.id())
                && IHConfig.SHOW_EXPERIENCE_HUD.get()) {
            // SHOW_EXPERIENCE_HUD repurposes the XP slot as the blue hydration bar.
            // Hide vanilla XP while the replacement is active.
            event.setCanceled(true);
        }
    }
}
