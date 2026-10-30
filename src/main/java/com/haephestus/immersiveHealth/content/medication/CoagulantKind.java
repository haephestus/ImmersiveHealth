package com.haephestus.immersiveHealth.content.medication;

/**
 * The two coagulation drugs. One item each per form (powder, solution, filled bottle,
 * filled syringe), all cut by this switch on which drug they carry.
 *
 * <p>The pair is symmetric on purpose: the procoagulant is the emergency answer to a bleed
 * and the anticoagulant is its pharmacological opposite — a hazard as much as a treatment —
 * so everything a pipeline needs (tints, keys, counterpart lookups) hangs off one value.
 *
 * <p>The NBT key is the same string written by {@link OverdoseGuard}'s persistent log, kept
 * in one place so the log key and the enum cannot drift apart.
 */
public enum CoagulantKind {

    /** Clots external bleeding; the emergency answer. Overdose: microclot damage. */
    PROCOAGULANT(true, 0xFFC21C3C, "procoagulant"),

    /** Thins the blood system-wide; that is both the therapy and the hazard. */
    ANTICOAGULANT(false, 0xFF2464E0, "anticoagulant");

    private final boolean procoagulant;
    private final int tint;
    private final String key;

    CoagulantKind(boolean procoagulant, int tint, String key) {
        this.procoagulant = procoagulant;
        this.tint = tint;
        this.key = key;
    }

    public boolean isProcoagulant() { return procoagulant; }

    /** Identity colour the flats and geo sheets were generated with (ARGB). */
    public int tint() { return tint; }

    /** The NBT/log key for this drug. */
    public String key() { return key; }

    /** The other drug — a coagulant pipeline mistake is a real-world event, so it is named. */
    public CoagulantKind counterpart() { return procoagulant ? ANTICOAGULANT : PROCOAGULANT; }
}
