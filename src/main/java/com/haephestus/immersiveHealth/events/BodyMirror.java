package com.haephestus.immersiveHealth.events;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.Injury;

import net.minecraft.world.entity.player.Player;

/**
 * Writes the regional body total back to vanilla health.
 *
 * <p><b>The rule this class exists to hold in one place:</b> the six {@link
 * com.haephestus.immersiveHealth.capabilities.BodyRegion} pools are the source of truth;
 * vanilla {@code Player#getHealth()} is a presentation mirror of their sum, and nothing
 * may read vanilla health to decide anything. Damage reduces regions, healing increases
 * regions, and both then call {@link #syncAggregate} so the bar — and any third-party mod
 * reading {@code getHealth()} — shows something coherent.
 *
 * <p><b>Why not a method on {@code Injury}.</b> That class is the data model and has no
 * business knowing about {@code Player}; the mirror is a presentation concern.
 *
 * <p><b>Why not duplicated in each event class.</b> The damage pipeline needs it and so
 * does nutrition's protein-gated repair. Two copies of a rule this load-bearing is how
 * they drift.
 */
public final class BodyMirror {

    private static final float EPSILON = 1.0E-4f;

    private BodyMirror() {}

    /**
     * Set vanilla health to the body's aggregate, scaled to the vanilla bar.
     *
     * <p>Before D-081 the six pools summed to exactly 20 HP and the write was literal.
     * The pools are now sized for the clinical model (flesh sums to 57), so the mirror is
     * <b>proportional</b>: {@code aggregate / aggregateMax × player.getMaxHealth()}. The
     * bar keeps its meaning — full bar is an intact body, a fractured limb reads short —
     * without the pool sizes being hostage to vanilla's 20. Scaling against the attribute
     * rather than a hardcoded 20 keeps other mods' max-health changes honest.
     *
     * <p>A fractured limb contributes 0 to the aggregate (explicitly, since its flesh may
     * be intact over a dead bone), so a player with one broken leg reads below full — the
     * bar caps below full, which is intended. {@code setHealth} clamps to max on its own,
     * and the comparison guard avoids a redundant assignment every tick (which would
     * otherwise retrigger attribute-change side effects on the client sync).
     *
     * <p><b>Uninitialised body guard.</b> An aggregate max of zero or less means the injury
     * data is missing or mis-sized, not that the body is dead. Writing 0 health in that case
     * would kill the player on every respawn, so the mirror leaves vanilla health alone.
     */
    public static void syncAggregate(Player player, Injury injury) {
        float aggregateMax = injury.getAggregateMaxHealth();

        if (aggregateMax <= 0f) {
            ImmersiveHealth.LOGGER.warn(
                    "[BodyMirror] aggregateMax={} for {}; skipping mirror write (injury not initialised?)",
                    aggregateMax, player.getName().getString());
            return;
        }

        float scaled = injury.getAggregateHealth() / aggregateMax * player.getMaxHealth();

        // TEMPORARY DIAGNOSTIC: remove once the death loop is found.
        if (scaled <= 0f) {
            ImmersiveHealth.LOGGER.warn(
                    "[BodyMirror] writing health 0 for {}: aggMax={} agg={} dead={}",
                    player.getName().getString(),
                    aggregateMax,
                    injury.getAggregateHealth(),
                    injury.isDead(),
                    new Throwable("who called syncAggregate"));
        }

        if (Math.abs(player.getHealth() - scaled) > EPSILON) {
            player.setHealth(scaled);
        }
    }
}
