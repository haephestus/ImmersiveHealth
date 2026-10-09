package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.sim.disease.SyndromeRegistry;

/**
 * The live syndrome set for the running game.
 *
 * <p>Syndromes are data loaded from datapacks, so the set is not fixed at class-load: it is
 * rebuilt every time the resource manager reloads (world load, {@code /reload}). The engine is
 * constructed over {@link #get()}, so it always sees the current set instead of a copy captured
 * before the first reload.
 *
 * <p>Before any reload has run — and on a server with no datapack override — {@link #get()}
 * lazily falls back to the shipped first-party files via {@link SyndromeRegistry#predefined()},
 * so nothing ever reads a null registry. The field is volatile because a reload happens on the
 * server thread while tick code may read it; a reload publishes a fully-built registry, so a
 * reader sees either the old complete set or the new one, never a half-built map.
 */
public final class SyndromeDefinitions {

    private static volatile SyndromeRegistry current;

    private SyndromeDefinitions() {}

    public static SyndromeRegistry get() {
        SyndromeRegistry registry = current;
        if (registry == null) {
            registry = SyndromeRegistry.predefined();
            current = registry;
        }
        return registry;
    }

    /** Replaces the live set. Called by the reload listener once a pack reload has parsed. */
    public static void set(SyndromeRegistry registry) {
        current = registry;
    }
}
