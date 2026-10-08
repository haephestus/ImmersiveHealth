package com.haephestus.immersiveHealth.api;

import com.haephestus.immersivecore.api.CoreApi;
import com.haephestus.immersivecore.api.IStaminaProvider;
import net.minecraft.world.entity.player.Player;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;

/**
 * Public API for ImmersiveHealth that bridges to ImmersiveCore.
 */
public final class HealthApi {
    private HealthApi() {}

    public static void registerWithCore() {
        CoreApi.registerStaminaProvider(new StaminaProviderImpl(), "immersivehealth");
    }

    public static void registerCapabilitiesWithCore() {
        // Register capability mappings with Core's capability contract
        try {
            com.haephestus.immersivecore.api.capabilities.ImmersiveCapabilities
                    .declareProvider("immersivehealth",
                            com.haephestus.immersivecore.api.capabilities.ImmersiveCapabilities.STAMINA);
        } catch (Exception e) {
            // Ignore if capability API differs
        }
    }

    private static class StaminaProviderImpl implements IStaminaProvider {
        @Override
        public double getStamina(Player player) {
            return player.getCapability(KinesisCapabilityProvider.STAMINA)
                    .map(s -> s.getStamina())
                    .orElse(1.0);
        }

        @Override
        public double getMaxStamina(Player player) {
            return player.getCapability(KinesisCapabilityProvider.STAMINA)
                    .map(s -> s.getMaxStamina())
                    .orElse(1.0);
        }

        @Override
        public double drain(Player player, double amount, String cause) {
            return player.getCapability(KinesisCapabilityProvider.STAMINA)
                    .map(s -> {
                        double drained = Math.min(amount, s.getStamina());
                        s.setStamina(s.getStamina() - drained);
                        return drained;
                    })
                    .orElse(0.0);
        }
    }
}