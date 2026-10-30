package com.haephestus.immersiveHealth.events;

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
     */
    public static void syncAggregate(Player player, Injury injury) {
        float aggregateMax = injury.getAggregateMaxHealth();
        float scaled = aggregateMax <= 0f
                ? 0f
                : injury.getAggregateHealth() / aggregateMax * player.getMaxHealth();
        if (Math.abs(player.getHealth() - scaled) > EPSILON) {
            player.setHealth(scaled);
        }
    }
}