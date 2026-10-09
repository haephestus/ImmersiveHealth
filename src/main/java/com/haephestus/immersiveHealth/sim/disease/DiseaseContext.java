package com.haephestus.immersiveHealth.sim.disease;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import org.jetbrains.annotations.Nullable;

/**
 * What a disease may do to the body's set of conditions while it progresses.
 *
 * <p>A progression (a wound infection becoming septicaemia, a foreign body seeding tetanus) is
 * not something a disease may apply directly, because the disease does not own the condition
 * list. It asks the engine, through this interface, to spawn a successor or cure itself. That
 * keeps {@link Disease} implementations from mutating shared state they were not given, and it
 * gives the engine one place to enforce "no duplicate cases" and to bound the graph.
 */
public interface DiseaseContext {

    /** Starts a new case of a disease, at a region (nullable for systemic) and severity. */
    void spawn(Disease disease, @Nullable BodyRegion region, double severity);

    /** Ends the given case — used when a disease cures itself or resolves into a successor. */
    void cure(Condition condition);
}
