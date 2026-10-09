package com.haephestus.immersiveHealth.sim.disease;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * The set of conditions currently running on one body.
 *
 * <p>Persisted per player, one {@code DiseaseState} each, and saved to NBT by the capability
 * layer. This class is the pure value: it holds {@link Condition}s and offers lookup, with no
 * reference to NBT or to a player.
 *
 * <p>At most one condition per disease. A body does not carry two influenza at once; a second
 * exposure to an already-present disease is not a new case. Re-infection with a <em>different</em>
 * disease is a different condition, which is the common case the list exists for.
 */
public final class DiseaseState {

    private final List<Condition> conditions = new ArrayList<>();

    /** The active conditions, unmodifiable. */
    public List<Condition> conditions() {
        return Collections.unmodifiableList(this.conditions);
    }

    public boolean has(Disease disease) {
        return find(disease).isPresent();
    }

    public Optional<Condition> find(Disease disease) {
        for (Condition c : this.conditions) {
            if (c.disease().id().equals(disease.id())) {
                return Optional.of(c);
            }
        }
        return Optional.empty();
    }

    /**
     * Adds a condition, unless a condition of the same disease is already present.
     *
     * @return true if it was added, false if the disease was already active
     */
    public boolean add(Condition condition) {
        if (has(condition.disease())) {
            return false;
        }
        this.conditions.add(condition);
        return true;
    }

    public boolean remove(Condition condition) {
        return this.conditions.remove(condition);
    }

    public void removeAll(List<Condition> toRemove) {
        this.conditions.removeAll(toRemove);
    }

    public boolean isEmpty() {
        return this.conditions.isEmpty();
    }

    public int size() {
        return this.conditions.size();
    }

    public void clear() {
        this.conditions.clear();
    }
}
