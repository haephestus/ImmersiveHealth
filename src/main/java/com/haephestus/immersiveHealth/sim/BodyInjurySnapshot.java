package com.haephestus.immersiveHealth.sim;

import java.util.ArrayList;
import java.util.List;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Dressing;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.WoundType;
import com.haephestus.immersiveHealth.sim.BodyDamage;

/**
 * A frozen, read-only copy of the player's six regional pools, for the body panel.
 *
 * <p><b>Why this exists at all.</b> The {@link Injury} capability is server-authoritative and
 * is never sent to the client — the mod's whole sync style is "the server packages a value
 * object and pushes it" (see {@code BloodPanel} / {@code PanelPacket}). The body panel is a
 * client screen, so it cannot read the capability directly; it reads this snapshot, which the
 * server fills from the capability and the {@code BodyInjuryCodec} puts on the wire.
 *
 * <p>Pure, like everything in {@code sim} (D-023): no {@code net.minecraft} imports. It depends
 * only on {@code capabilities}, same as {@link WoundCare}. That is deliberate — the codec and
 * the packet live in layers that are allowed to know about the network; this does not.
 *
 * <p><b>Region-addressed, not positional.</b> A limb is looked up by {@link BodyRegion}, so the
 * panel cannot mislabel a limb if the enum ever gains a member; the array is indexed by ordinal
 * but nothing outside this class reads it that way.
 */
public final class BodyInjurySnapshot {

    /**
     * One region's state, flattened to primitives.
     *
     * <p>{@code dressing} is the enum itself; {@code wounds} are {@link WoundType} names. Names
     * rather than ordinals so the wire format is stable under a reorder of the enum — a new wound
     * type appended anywhere cannot silently relabel an existing one. The dressing travels as a
     * name too ({@code BodyInjuryCodec}), so no ordinal from the wire is ever used as an array
     * index.
     */
    public record Limb(float health, float maxHealth, float bleeding, Dressing dressing,
                       boolean fractured, boolean splinted, List<String> wounds,
                       float cold, float infection, float boneHealth, float boneMaxHealth) {

        /** True if this region warrants a red tint on the panel. */
        public boolean isDamaged() {
            return bleeding > 0f
                    || fractured
                    || splinted
                    || dressing != Dressing.NONE
                    || health < maxHealth - 0.01f
                    || boneHealth < boneMaxHealth - 0.01f
                    || !wounds.isEmpty();
        }

        /**
         * The D-081 maim, derived: a non-vital region whose flesh is gone while the bone
         * held. The same rule the capability uses, restated over the wire primitives so
         * the panel needs no extra flag.
         */
        public boolean isMaimed(BodyRegion region) {
            return !region.isVital() && health <= 0f && !fractured;
        }
    }

    private final Limb[] limbs;

    // ---- body-wide truth for the sense layer ----

    /** Not modelled yet; rides as zero until the adrenaline feature exists. */
    private final float adrenaline;

    /** Not modelled yet; rides as zero until the shock feature exists. */
    private final float shock;

    /** Whole-body blood-volume deficit, 0 through 1: {@code 1 - vascular / setpoint}. */
    private final float bloodLoss;

    /** Core temperature in degrees Celsius, from Cold Sweat's BODY trait or the fallback model. */
    private final float coreTemp;

    private BodyInjurySnapshot(Limb[] limbs, float adrenaline, float shock,
                               float bloodLoss, float coreTemp) {
        this.limbs = limbs;
        this.adrenaline = adrenaline;
        this.shock = shock;
        this.bloodLoss = Math.max(0f, Math.min(1f, bloodLoss));
        this.coreTemp = coreTemp;
    }

    /**
     * Reads the live capability into a snapshot. Server-side only; the client has no true Injury.
     *
     * <p>The body-wide scalars are supplied by the caller — they come out of other
     * capabilities (vascular volume, body temperature), not out of {@link Injury}, so
     * {@code IHNetwork} computes them and hands them in rather than this class reaching for
     * a player.
     */
    public static BodyInjurySnapshot capture(Injury injury, float bloodLoss, float coreTemp) {
        BodyRegion[] regions = BodyRegion.values();
        Limb[] arr = new Limb[regions.length];
        for (BodyRegion region : regions) {
            Injury.RegionState state = injury.get(region);
            // How frozen the region is, on the 0..1 scale the sense layer reads: the
            // frostbite threshold is the full-scale point, with any actual frostbite
            // wound reporting a floor of 0.8 (deeply frozen) even after rewarming starts.
            float cold = Math.min(1f, state.getColdExposure() / BodyDamage.FROSTBITE_THRESHOLD);
            if (state.hasWound(WoundType.FROSTBITE)) {
                cold = Math.max(cold, 0.8f);
            }
            arr[region.ordinal()] = new Limb(
                    state.getHealth(), state.getMaxHealth(), state.getBleeding(),
                    state.getDressing(), state.isFractured(), state.isSplinted(),
                    List.copyOf(woundNames(state)), cold, 0f,
                    state.getBoneHealth(), state.getBoneMaxHealth());
        }
        return new BodyInjurySnapshot(arr, 0f, 0f, bloodLoss, coreTemp);
    }

    private static List<String> woundNames(Injury.RegionState state) {
        List<String> wounds = new ArrayList<>();
        for (WoundType w : state.getWounds()) {
            wounds.add(w.name());
        }
        return wounds;
    }

    /** Builds a snapshot from an already-decoded region array and body-wide scalars. */
    public static BodyInjurySnapshot of(Limb[] limbs, float adrenaline, float shock,
                                        float bloodLoss, float coreTemp) {
        return new BodyInjurySnapshot(limbs.clone(), adrenaline, shock, bloodLoss, coreTemp);
    }

    /** An empty snapshot: every region full and clean. The holder's "nothing received" state. */
    public static BodyInjurySnapshot empty() {
        BodyRegion[] regions = BodyRegion.values();
        Limb[] arr = new Limb[regions.length];
        for (BodyRegion r : regions) {
            arr[r.ordinal()] = new Limb(r.getDefaultMaxHealth(), r.getDefaultMaxHealth(),
                    0f, Dressing.NONE, false, false, List.of(), 0f, 0f,
                    r.getDefaultBoneMaxHealth(), r.getDefaultBoneMaxHealth());
        }
        return new BodyInjurySnapshot(arr, 0f, 0f, 0f, 36.5f);
    }

    public Limb limb(BodyRegion region) {
        return limbs[region.ordinal()];
    }

    public Limb limb(int ordinal) {
        return limbs[ordinal];
    }

    public int count() {
        return limbs.length;
    }

    public float adrenaline() {
        return adrenaline;
    }

    public float shock() {
        return shock;
    }

    public float bloodLoss() {
        return bloodLoss;
    }

    public float coreTemp() {
        return coreTemp;
    }
}
