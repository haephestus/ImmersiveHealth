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
     * Set vanilla health to {@code sum(region health)}.
     *
     * <p>A fractured limb contributes 0, so a player with one broken leg reads 17.5 of 20
     * — the bar caps below full, which is intended. {@code setHealth} clamps to max on
     * its own, and the comparison guard avoids a redundant assignment every tick (which
     * would otherwise retrigger attribute-change side effects on the client sync).
     */
    public static void syncAggregate(Player player, Injury injury) {
        float aggregate = injury.getAggregateHealth();
        if (Math.abs(player.getHealth() - aggregate) > EPSILON) {
            player.setHealth(aggregate);
        }
    }
}