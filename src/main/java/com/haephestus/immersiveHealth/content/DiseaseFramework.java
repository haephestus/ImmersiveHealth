package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.sim.disease.DiseaseEngine;
import com.haephestus.immersiveHealth.sim.disease.DiseaseRegistry;

/**
 * The one shared disease engine for the running game.
 *
 * <p>There is a single disease set and a single, reloadable syndrome set, so there is a single
 * engine over them. Keeping it here rather than letting each caller build its own means the live
 * syndrome source ({@link SyndromeDefinitions#get}) is threaded in exactly once; two engines would
 * be equivalent today because the engine is stateless, but they would be two places to remember
 * when the disease set becomes data-driven and the construction changes.
 *
 * <p>Construction touches no vanilla registry — the engine only holds the disease registry and a
 * supplier — so this is safe to initialise at class load and cheap to share.
 */
public final class DiseaseFramework {

    private static final DiseaseEngine ENGINE =
            new DiseaseEngine(DiseaseRegistry.predefined(), SyndromeDefinitions::get);

    private DiseaseFramework() {}

    public static DiseaseEngine engine() {
        return ENGINE;
    }
}
