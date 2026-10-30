package com.example.bodysense;

import java.util.EnumMap;

/**
 * A snapshot of the whole body as your simulation knows it.
 *
 * Per-limb injuries live in {@link TrueLimbState}. The fields here are body-wide conditions that
 * change how everything is perceived.
 */
public final class BodyTruth {

    private final EnumMap<Limb, TrueLimbState> limbs = new EnumMap<>(Limb.class);

    /** 0..1. Adrenaline dulls pain. */
    public float adrenaline;
    /** 0..1. Shock dulls pain and makes the head and chest feel weak. */
    public float shock;
    /** 0..1. Fraction of blood lost. Drives light-headedness and the heartbeat vignette. */
    public float bloodLoss;
    /** Core body temperature in degrees Celsius. */
    public float coreTemp = 37.0f;
    /**
     * Any number that stays the same for one injury (world seed, wound id, player uuid hash).
     * It keeps random-looking choices, like referred pain, stable instead of flickering each frame.
     */
    public long seed;

    public BodyTruth set(Limb limb, TrueLimbState state) {
        limbs.put(limb, state);
        return this;
    }

    public TrueLimbState get(Limb limb) {
        return limbs.getOrDefault(limb, TrueLimbState.NONE);
    }

    public BodyTruth adrenaline(float v) {
        this.adrenaline = v;
        return this;
    }

    public BodyTruth shock(float v) {
        this.shock = v;
        return this;
    }

    public BodyTruth bloodLoss(float v) {
        this.bloodLoss = v;
        return this;
    }

    public BodyTruth coreTemp(float v) {
        this.coreTemp = v;
        return this;
    }

    public BodyTruth seed(long v) {
        this.seed = v;
        return this;
    }
}
