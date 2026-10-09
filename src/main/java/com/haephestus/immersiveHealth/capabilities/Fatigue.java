package com.haephestus.immersiveHealth.capabilities;

/**
 * Central, body-wide fatigue — the accumulator behind the "how long is a long walk"
 * question, and the thing that forces an exhausted player to actually stop.
 *
 * <p><b>Why this is not on Musculature.</b> D-049 settled a collision between two specs
 * that each wanted to own fatigue: fatigue is a body-wide system of its own, while
 * {@link Musculature} owns <em>local adaptation</em> — conditioning and strength only.
 * A tired body is tired everywhere; it is a different axis from "how trained are my
 * arms".
 *
 * <p><b>Value and scale.</b> 0..{@link #MAX} with the fractions used by
 * {@code physiology.KinesisModifiers} (drain penalty, regen suppression, endurance
 * recovery penalty). The class is deliberately pure Java: the <em>rates</em> are config
 * and the <em>driver</em> is the event layer (KinesisEvents), so this type only stores
 * and clamps. That keeps it unit-testable without the Minecraft test harness.
 *
 * <p><b>Sources (per D-049).</b> sustained exertion, insufficient rest, dehydration,
 * and sleep debt. Only exertion and dehydration are wired in this pass — the sleep-debt
 * side waits for the Better Days-aware slept-tick accounting (see the Energy & Fatigue
 * todo block) and is proxied here by "recovery is slow unless you actually sleep".
 *
 * <p><b>Recovery semantics (per D-049).</b> standing still does <em>not</em> clear it.
 * Resting bleeds it off very slowly; sleeping is the real reset. This replaces the old
 * ConditionTracker bucket, which decayed on every tick regardless of activity and so
 * let a player afk their way out of an hour of movement — the exact cheat D-049 forbids.
 *
 * <p><b>Persistence.</b> Transient session state, like the ConditionTracker bucket it
 * replaces: not written to player NBT, not carried across death, reset on login. Fatigue
 * cannot be afk-cleared, so there is no progression to preserve across sessions; if
 * cross-session sleep debt is ever wanted it is a new decision, not a persistence flag.
 */
public final class Fatigue {

    public static final double MIN = 0.0;
    public static final double MAX = 100.0;

    private double fatigue;

    public double getFatigue() {
        return fatigue;
    }

    public void setFatigue(double fatigue) {
        this.fatigue = clamp(fatigue);
    }

    /** Delta, positive or negative; clamps to [0, MAX] after applying. */
    public void add(double delta) {
        setFatigue(fatigue + delta);
    }

    /** 0..1 view for the multiplier math in KinesisModifiers. */
    public double getFatigueFraction() {
        return fatigue / MAX;
    }

    private static double clamp(double v) {
        return v < MIN ? MIN : (v > MAX ? MAX : v);
    }
}