package com.haephestus.immersiveHealth.capabilities;

import com.haephestus.immersiveHealth.sim.BodyVolumes;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player body-water state, as two compartments and a solute load (D-051).
 *
 * <p>This used to be two pools — a slow "hydration" reservoir and a fast "thirst" pool (D-050).
 * It is now the compartment model: <b>vascular</b> (intravascular) and <b>tissue</b> (the
 * reservoir), plus <b>solute</b> so osmolality is derived rather than asserted. The fast pool is
 * gone — the vascular compartment <em>is</em> the immediate response, because drinking fills it
 * first (see {@link BodyVolumes#drink}).
 *
 * <p>This class holds numbers. It must not know how they change: no {@code Player}, no tick
 * logic, no rates. That belongs to {@code sim.BodyVolumes} (the physics) and to
 * {@code sim.Hydration} (the thirst drive and symptom ladder), so the whole model is testable
 * without Minecraft.
 *
 * <p><b>Save compatibility.</b> A save written under the old two-pool scheme has {@code hydration}
 * (0..100) and {@code thirst}, not {@code vascular}/{@code tissue}/{@code solute}. On load it is
 * mapped isotonically onto the new compartments: total water = {@code hydration/100 × 42 L},
 * vascular at setpoint, the rest to tissue. The old {@code thirst} fast pool is dropped, because
 * the concept it encoded no longer exists.
 */
public class Thirst implements INBTSerializable<CompoundTag> {

    /** Intravascular volume, litres. Nominal from {@link BodyVolumes#VASCULAR_SETPOINT}. */
    private double vascular = BodyVolumes.VASCULAR_SETPOINT;

    /** Tissue reservoir, litres. Nominal from {@link BodyVolumes#TISSUE_SETPOINT}. */
    private double tissue = BodyVolumes.TISSUE_SETPOINT;

    /** Osmotic load, normalised so a healthy body reads osmolality 1.0. */
    private double solute = BodyVolumes.NOMINAL_SOLUTE;

    /**
     * Water sitting in the gut awaiting absorption, litres. <b>Not body water</b> — it is on its
     * way in, and every read of total body water, fraction, signals and symptoms deliberately
     * excludes it, because a full stomach is not a hydrated body. {@code Hydration.drink} banks
     * here and {@code Hydration.tick} feeds it into the compartments at the configured
     * absorption rate, so a drink is felt as it is absorbed rather than teleporting into the
     * vascular space whole.
     *
     * <p>It holds whatever a drink delivered — no volume cap, no overflow loss. The shipped
     * drink sizes (a 30-unit water bottle is ~12.6 L) are convenience abstractions, so a
     * physiological stomach cap would silently tax the default item economy into the ground and
     * a cap with instant bypass would keep exactly the spike this buffer exists to remove.
     * Pacing is the lever; a large drink simply takes longer to process.
     */
    private double gutWater = 0.0;

    /**
     * Solute dissolved in {@link #gutWater}, in {@link BodyVolumes} units. It is stored as an
     * absolute amount rather than a concentration so that
     * {@code solute = gutConcentration × gutWater} stays exact while the water drains, and it
     * travels with the water that carries it: when a fraction of the gut water is absorbed, the
     * same fraction of the solute goes with it.
     */
    private double gutSolute = 0.0;

    /** A fresh, healthy body: isotonic, fully perfused, empty stomach. */
    public Thirst() {}

    /** The immutable value the pure model operates on. */
    public BodyVolumes.State state() {
        return new BodyVolumes.State(vascular, tissue, solute);
    }

    /** Writes a state back. The single mutation point, so the three fields cannot drift apart. */
    public void setState(BodyVolumes.State state) {
        this.vascular = state.vascular();
        this.tissue = state.tissue();
        this.solute = state.solute();
    }

    public double getVascular() {
        return vascular;
    }

    public double getTissue() {
        return tissue;
    }

    public double getSolute() {
        return solute;
    }

    public double getGutWater() {
        return gutWater;
    }

    public double getGutSolute() {
        return gutSolute;
    }

    /**
     * Replaces the gut contents. The single mutation point for the gut, mirroring
     * {@link #setState}: Hydration computes the next values and writes them whole, so the water
     * and its dissolved solute cannot drift apart.
     */
    public void setGut(double water, double soluteUnits) {
        this.gutWater = Math.max(0.0, water);
        this.gutSolute = Math.max(0.0, soluteUnits);
    }

    /** Total body water, litres. */
    public double getTotalWater() {
        return vascular + tissue;
    }

    /**
     * Total body water as a share of nominal, clamped to [0,1].
     *
     * <p>Kept under its old name because recovery code reads it as "how hydrated is this body";
     * the meaning is preserved (1 = full) even though the storage changed. Reads above nominal
     * (an over-drunk body) clamp to 1 rather than reporting surplus.
     */
    public double getHydrationFraction() {
        double fraction = getTotalWater() / BodyVolumes.NOMINAL_TOTAL;
        return Math.max(0.0, Math.min(1.0, fraction));
    }

    /** The derived clinical readings. Never stored — see {@link BodyVolumes#signals}. */
    public BodyVolumes.Signals signals() {
        return BodyVolumes.signals(state());
    }

    /**
     * Both compartments and the solute copy together.
     *
     * <p>A method rather than three setters at the call site, because the clone handler in
     * {@code CapabilityEvents} already got this wrong once with the old two pools: it copied only
     * the value it knew about, so a new field would have silently reset on respawn. The three
     * move together, so they are copied together.
     *
     * <p>The gut is the deliberate exception, and it is a decision, not the same oversight: the
     * body being cloned <em>is</em> the dead one, and its stomach contents die with it. The
     * respawn top-up in {@code CapabilityEvents} restores the compartments directly, so gut
     * carry-over would only hand a fresh body a free drink — and "you died, the stomach goes"
     * matches how the capability treats everything else the corpse owned.
     */
    public void copyFrom(Thirst other) {
        this.vascular = other.vascular;
        this.tissue = other.tissue;
        this.solute = other.solute;
        this.gutWater = 0.0;
        this.gutSolute = 0.0;
    }

    public void saveNBTData(CompoundTag tag) {
        tag.putDouble("vascular", vascular);
        tag.putDouble("tissue", tissue);
        tag.putDouble("solute", solute);
        tag.putDouble("gutWater", gutWater);
        tag.putDouble("gutSolute", gutSolute);
    }

    /**
     * Reads the compartment keys, falling back to the old two-pool layout, then to a nominal body.
     *
     * <p>Detection is on the presence of {@code vascular}, not on the absence of {@code hydration}:
     * a save written by this version always has it, so its presence is the honest signal of which
     * scheme the tag is.
     */
    public void loadNBTData(CompoundTag tag) {
        if (tag.contains("vascular")) {
            this.vascular = tag.getDouble("vascular");
            this.tissue = tag.getDouble("tissue");
            this.solute = tag.getDouble("solute");
        } else if (tag.contains("hydration")) {
            // Legacy (D-050) save: a 0..100 total-body-water reading, isotonic, fast pool dropped.
            double total = tag.getDouble("hydration") / 100.0 * BodyVolumes.NOMINAL_TOTAL;
            this.vascular = Math.min(total, BodyVolumes.VASCULAR_SETPOINT);
            this.tissue = Math.max(0.0, total - this.vascular);
            this.solute = total;
        } else {
            this.vascular = BodyVolumes.VASCULAR_SETPOINT;
            this.tissue = BodyVolumes.TISSUE_SETPOINT;
            this.solute = BodyVolumes.NOMINAL_SOLUTE;
        }
        // The gut keys are independent of the compartment scheme: legacy saves simply read as
        // having an empty stomach. Solute without water cannot sit in the gut, so an empty
        // stomach drops any residue with it.
        this.gutWater = Math.max(0.0, tag.getDouble("gutWater"));
        this.gutSolute = this.gutWater > 0 ? Math.max(0.0, tag.getDouble("gutSolute")) : 0.0;
        // Guard against a hand-edited or truncated tag producing an invalid state.
        this.setState(new BodyVolumes.State(
                Math.max(0.0, this.vascular), Math.max(0.0, this.tissue), Math.max(0.0, this.solute)));
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        saveNBTData(tag);
        return tag;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        loadNBTData(nbt);
    }
}
