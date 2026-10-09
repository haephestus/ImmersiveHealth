package com.haephestus.immersiveHealth.sim.disease;

/**
 * Accumulates a disease's contribution to a syndrome.
 *
 * <p>The sink is what makes a syndrome "shared": each active disease calls {@code add} with its
 * own severity, and the sink is responsible for combining them. That responsibility lives with
 * the sink rather than the caller so that every disease uses the same rule and the rule can be
 * tested once.
 */
public interface SyndromeSink {

    /**
     * Adds a contribution to a syndrome.
     *
     * @param syndrome the syndrome being raised
     * @param severity  this contributor's severity, 0..1; values &le; 0 are ignored
     */
    void add(Syndrome syndrome, double severity);
}
