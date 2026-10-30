package com.haephestus.immersiveHealth.api;

import com.haephestus.immersivecore.api.CoreApi;
import com.haephestus.immersivecore.api.IStaminaProvider;
import net.minecraft.world.entity.player.Player;
import com.haephestus.immersiveHealth.capabilities.Endurance;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;
import com.haephestus.immersiveHealth.capabilities.Stamina;
import com.haephestus.immersiveHealth.physiology.KinesisDrain;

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

        /**
         * What "depleted" means for a two-fuel body: BOTH reserves empty. The provider owns this
         * so a consumer on the seam (the ParCool gate) never has to reach past it to IH's
         * capabilities — a body running on Endurance alone is not exhausted and may still exert.
         *
         * <p>A missing capability reads as the same {@code 1.0} sentinel {@link #getStamina} uses,
         * so it can never make the body look depleted.
         */
        @Override
        public boolean isDepleted(Player player) {
            double stamina = player.getCapability(KinesisCapabilityProvider.STAMINA)
                    .map(Stamina::getStamina)
                    .orElse(1.0);
            double endurance = player.getCapability(KinesisCapabilityProvider.ENDURANCE)
                    .map(Endurance::getEndurance)
                    .orElse(1.0);
            return stamina <= 0.0 && endurance <= 0.0;
        }

        /**
         * Spends through {@link KinesisDrain} — the one "stamina first, then a fraction of the
         * overflow out of endurance" rule — so a CoreApi consumer (the ParCool hook) pays exactly
         * the same cost as IH's own sprint/jump/combat paths.
         *
         * <p>This used to clamp at stamina ({@code Math.min(amount, getStamina())}) and drop the
         * endurance spill entirely, which made this class the "fourth opinion" {@code Kinesis.spend}
         * warns against: the same parkour move would cost less energy when routed through CoreApi
         * than when routed through {@link KinesisDrain}.
         *
         * <p>Returns the total fuel actually deducted (stamina <em>plus</em> the endurance spill),
         * not the requested {@code amount} — the two diverge once a pool runs dry.
         */
        @Override
        public double drain(Player player, double amount, String cause) {
            if (amount <= 0) {
                return 0.0;
            }
            double before = totalEnergy(player);
            KinesisDrain.spend(player, amount);
            return before - totalEnergy(player);
        }

        private static double totalEnergy(Player player) {
            double stamina = player.getCapability(KinesisCapabilityProvider.STAMINA)
                    .map(s -> s.getStamina())
                    .orElse(0.0);
            double endurance = player.getCapability(KinesisCapabilityProvider.ENDURANCE)
                    .map(Endurance::getEndurance)
                    .orElse(0.0);
            return stamina + endurance;
        }
    }
}