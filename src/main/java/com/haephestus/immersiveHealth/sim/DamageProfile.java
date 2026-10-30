package com.haephestus.immersiveHealth.sim;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

import com.haephestus.immersiveHealth.capabilities.WoundType;

/**
 * An immutable description of <em>what kind</em> of hurt something is, independent of
 * how much.
 *
 * <p>Deliberately knows nothing about Minecraft. It holds no {@code ItemStack}, no
 * {@code DamageSource}, no entity reference. It is produced by the adapter layer
 * ({@code damage.DamageSourceClassifier}) and consumed by {@link BodyDamage}, which
 * means the sim can be tested and reasoned about without the game running.
 *
 * <p>This is the seam that makes the wound-type feature replaceable: every place that
 * turns "a sword hit the player" into "this region now has a CUT" goes through here.
 *
 * <p><b>Why a set of wounds and not one.</b> A single wound was enough until lightning
 * arrived. A lightning strike does not choose between cooking the skin and wrecking the
 * nerves — it does both, and modelling it as either/or would be a lie the player feels.
 * So a profile carries zero or more wounds.
 *
 * <p><b>Why cold is a number and not a wound.</b> Freezing has to stack: standing in
 * powder snow for a moment numbs you, standing in it too long gives you frostbite. If cold
 * were a wound it would be applied on the first tick, and there would be nothing to stack.
 * A cold profile instead carries an <em>exposure</em> scale, and {@link BodyDamage} banks
 * it on the region until the total crosses the frostbite threshold.
 */
public final class DamageProfile {

    /** No wound at all — pure health loss with no lasting injury. Drowning, starvation. */
    public static final DamageProfile NONE = new DamageProfile(
            Collections.emptySet(), 0f, 0f, 0f, "none");

    private final Set<WoundType> wounds;
    private final float severityScale;
    private final float boneScale;
    private final float coldExposureScale;
    private final String id;

    private DamageProfile(Set<WoundType> wounds, float severityScale, float boneScale,
                          float coldExposureScale, String id) {
        this.wounds = Collections.unmodifiableSet(wounds);
        this.severityScale = severityScale;
        this.boneScale = clamp01(boneScale);
        this.coldExposureScale = coldExposureScale;
        this.id = id;
    }

    /** A single-wound profile. {@code severityScale} is 0..1 and scales wound severity. */
    public static DamageProfile of(WoundType wound, float severityScale, String id) {
        return of(wound, severityScale, 0f, id);
    }

    /**
     * A single-wound profile that also carries force into the skeleton (D-081).
     *
     * @param boneScale 0..1 — the fraction of the hit's final damage that goes to the
     *                  bone pool rather than the flesh. Zero is "this wound does not
     *                  touch bone": a sword cuts, it does not crack.
     */
    public static DamageProfile of(WoundType wound, float severityScale,
                                   float boneScale, String id) {
        return of(Collections.singleton(wound), severityScale, boneScale, id);
    }

    /** A multi-wound profile — one hit, several simultaneous outcomes. */
    public static DamageProfile of(Set<WoundType> wounds, float severityScale, String id) {
        return of(wounds, severityScale, 0f, id);
    }

    /** A multi-wound profile with an explicit bone component. */
    public static DamageProfile of(Set<WoundType> wounds, float severityScale,
                                   float boneScale, String id) {
        Set<WoundType> copy = wounds.isEmpty()
                ? Collections.emptySet()
                : EnumSet.copyOf(wounds);
        return new DamageProfile(copy, severityScale, boneScale, 0f, id);
    }

    /**
     * A profile that wounds nothing and instead <em>banks cold</em> on the struck region.
     * Repeated application accumulates; crossing {@link BodyDamage#FROSTBITE_THRESHOLD}
     * leaves a {@link WoundType#FROSTBITE} wound.
     *
     * @param exposureScale 0..1 multiplier on how fast cold builds
     */
    public static DamageProfile cold(float exposureScale, String id) {
        return new DamageProfile(Collections.emptySet(), 0f, 0f, clamp01(exposureScale), id);
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /**
     * Every wound this damage leaves behind, immediately. Never null, possibly empty.
     * Immutable — the returned set is unmodifiable.
     */
    public Set<WoundType> getWounds() {
        return wounds;
    }

    /** True if this damage leaves at least one wound right now. */
    public boolean wounds() {
        return !wounds.isEmpty();
    }

    /** True if some of this hit's force reaches the skeleton. */
    public boolean impactsBone() {
        return boneScale > 0f;
    }

    /**
     * 0..1 — the fraction of the hit's final damage that goes to the bone pool rather
     * than the flesh. Zero for everything that does not break bone.
     */
    public float getBoneScale() {
        return boneScale;
    }

    /** True if this damage banks cold rather than wounding. */
    public boolean chills() {
        return coldExposureScale > 0f;
    }

    /**
     * 0..1 multiplier on wound severity. A graze and a deep thrust with the same profile
     * still differ, because {@link BodyDamage} scales this by how much of the region's
     * health the hit actually took.
     */
    public float getSeverityScale() {
        return severityScale;
    }

    /** 0..1 multiplier on cold banked per hit. Zero for everything that is not cold. */
    public float getColdExposureScale() {
        return coldExposureScale;
    }

    /** Provenance for debugging and the debug HUD. */
    public String getId() {
        return id;
    }

    @Override
    public String toString() {
        return "DamageProfile[" + id
                + (wounds.isEmpty() ? "" : " -> " + wounds)
                + (impactsBone() ? " bone:" + boneScale : "")
                + (chills() ? " +cold" : "") + "]";
    }
}
