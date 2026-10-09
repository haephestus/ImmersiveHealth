package com.haephestus.immersiveHealth.sim.disease;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * A lookup from {@link Syndrome} key to its {@link SyndromeDef}.
 *
 * <p>A registry, not a static catalog, so that the engine is handed the current set rather than
 * reaching for one. A test can build one from three definitions; the game's datapack listener
 * builds one from every {@code syndromes/*.json} in the loaded packs and swaps it in on reload;
 * {@link #predefined()} is the shipped set, used before a reload and by tests. The engine never
 * consults {@link Syndromes} directly, which is what keeps the first-party set a default rather
 * than a hard-coded law.
 */
public final class SyndromeRegistry {

    private final Map<String, SyndromeDef> byId;

    public SyndromeRegistry(Collection<SyndromeDef> definitions) {
        Map<String, SyndromeDef> map = new LinkedHashMap<>();
        for (SyndromeDef def : definitions) {
            SyndromeDef previous = map.put(def.syndrome().id(), def);
            if (previous != null) {
                throw new IllegalArgumentException("duplicate syndrome id: " + def.syndrome().id());
            }
        }
        this.byId = Collections.unmodifiableMap(map);
    }

    /** The first-party registry, loaded from the shipped syndrome files by {@link SyndromeData}. */
    public static SyndromeRegistry predefined() {
        return new SyndromeRegistry(SyndromeData.builtInDefinitions());
    }

    /** The definition for a syndrome, or a loud failure if the registry does not know it. */
    public SyndromeDef get(Syndrome syndrome) {
        SyndromeDef def = this.byId.get(syndrome.id());
        if (def == null) {
            throw new IllegalArgumentException("unknown syndrome: " + syndrome.id());
        }
        return def;
    }

    public Optional<SyndromeDef> find(Syndrome syndrome) {
        return Optional.ofNullable(this.byId.get(syndrome.id()));
    }

    public boolean contains(Syndrome syndrome) {
        return this.byId.containsKey(syndrome.id());
    }

    public Collection<SyndromeDef> all() {
        return this.byId.values();
    }
}
