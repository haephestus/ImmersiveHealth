package com.haephestus.immersiveHealth.sim.disease;

import java.util.Objects;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import org.jetbrains.annotations.Nullable;

/**
 * One running case of a disease on a body.
 *
 * <p>A condition is the mutable instance; a {@link Disease} is the immutable rule. The separation
 * matters because the same disease can be active in two places at once — a wound infection in the
 * left leg and another in the right — with different severities and ages, and because a disease
 * class must be a stateless singleton while a case carries state that persists and saves.
 *
 * <p><b>Only seeded diseases are persisted as conditions.</b> A deficiency disease is derived
 * from the stores every tick and never becomes a {@code Condition}; its severity is computed, not
 * stored. That keeps the two models honest: there is no field that could disagree with the
 * nutrition capability, because there is no field.
 */
public final class Condition {

    private final Disease disease;
    private final BodyRegion region;
    private double severity;
    private int ageTicks;
    private int incubationRemaining;

    /**
     * @param disease  the rule
     * @param region   where it sits, or {@code null} for a systemic condition
     * @param severity initial severity, 0..1, clamped
     */
    public Condition(Disease disease, @Nullable BodyRegion region, double severity) {
        this.disease = Objects.requireNonNull(disease, "disease");
        this.region = region;
        setSeverity(severity);
    }

    public Disease disease() {
        return this.disease;
    }

    @Nullable
    public BodyRegion region() {
        return this.region;
    }

    public double severity() {
        return this.severity;
    }

    public void setSeverity(double severity) {
        this.severity = Math.max(0.0, Math.min(1.0, severity));
    }

    public int ageTicks() {
        return this.ageTicks;
    }

    public int incubationRemaining() {
        return this.incubationRemaining;
    }

    public void setIncubationRemaining(int ticks) {
        this.incubationRemaining = Math.max(0, ticks);
    }

    /**
     * Restores the case's age during a save load.
     *
     * <p>Age only otherwise advances through {@link #tick()}, so this exists solely for the
     * persistence layer to put back what it wrote. Without it a reloaded case would restart its
     * incubation and aging from zero, silently resetting every progression timer on the player.
     */
    public void setAgeTicks(int ticks) {
        this.ageTicks = Math.max(0, ticks);
    }

    /** True while the case is incubating and not yet presenting. */
    public boolean isIncubating() {
        return this.incubationRemaining > 0;
    }

    /**
     * How far through incubation the case is: 0 at the moment it was caught, 1 at onset.
     *
     * <p>Derived, not stored. During incubation {@code ageTicks} and {@code incubationRemaining}
     * sum to the original total, so their ratio is the elapsed fraction — a third field could only
     * disagree with the two counters it would be computed from. After onset (and for a disease with
     * no incubation) it reports 1.0: incubation is over.
     *
     * <p>This is the graded form of {@link #isIncubating()}, and what a disease keys an
     * early-treatment bonus off: {@code base * (1 - incubationProgress())} is full-strength at the
     * moment of exposure and spent by the time symptoms show.
     */
    public double incubationProgress() {
        if (this.incubationRemaining <= 0) {
            return 1.0;
        }
        int total = this.ageTicks + this.incubationRemaining;
        return total <= 0 ? 0.0 : (double) this.ageTicks / total;
    }

    /** Advances age and, if incubating, the incubation countdown. */
    public void tick() {
        this.ageTicks++;
        if (this.incubationRemaining > 0) {
            this.incubationRemaining--;
        }
    }
}
