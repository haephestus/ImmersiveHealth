package com.haephestus.immersiveHealth.physiology;

import com.haephestus.immersiveHealth.capabilities.Endurance;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;
import com.haephestus.immersiveHealth.capabilities.Stamina;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.Kinesis;

import net.minecraft.world.entity.player.Player;

/**
 * The single copy of the "spend stamina, then spill into endurance" rule.
 *
 * <p>This rule used to live in three places and the copies had drifted: {@code KinesisEvents}
 * applied {@link IHConfig#ENDURANCE_SPILL_RATIO} to the overflow, while {@code CombatEvents} and
 * {@code ParCoolActionHandler} charged the <em>full</em> remainder. The same sprint therefore cost
 * different endurance depending on which code path counted it — a silent correctness bug, not a
 * style nit. Keeping one implementation is what stops a fourth opinion appearing.
 *
 * <p>The arithmetic itself lives in {@link Kinesis#spend} (pure, unit-tested). This class is the
 * thin imperative wrapper that reads config and writes the two capabilities.
 */
public final class KinesisDrain {

    private KinesisDrain() {}

    /**
     * Spend {@code amount} of fuel for a player: stamina first, then a fraction of the overflow
     * out of endurance. A non-positive amount is a no-op. When endurance is disabled this drains
     * stamina only (the setter clamps at zero).
     */
    public static void spend(Player player, double amount) {
        if (amount <= 0) return;
        player.getCapability(KinesisCapabilityProvider.STAMINA).ifPresent(stamina -> {
            if (!IHConfig.ENABLE_ENDURANCE.get()) {
                stamina.setStamina(stamina.getStamina() - amount);
                return;
            }
            player.getCapability(KinesisCapabilityProvider.ENDURANCE).ifPresent(endurance ->
                    spend(stamina, endurance, amount));
        });
    }

    /**
     * Spend {@code amount} from already-resolved capabilities. Split out so the tick loop can pass
     * the holders it already has rather than re-resolving them.
     */
    public static void spend(Stamina stamina, Endurance endurance, double amount) {
        if (amount <= 0) return;
        if (!IHConfig.ENABLE_ENDURANCE.get()) {
            stamina.setStamina(stamina.getStamina() - amount);
            return;
        }
        Kinesis.Levels after = Kinesis.spend(
                new Kinesis.Levels(stamina.getStamina(), endurance.getEndurance()),
                amount,
                IHConfig.ENDURANCE_SPILL_RATIO.get());
        stamina.setStamina(after.stamina());
        endurance.setEndurance(after.endurance());
    }
}
