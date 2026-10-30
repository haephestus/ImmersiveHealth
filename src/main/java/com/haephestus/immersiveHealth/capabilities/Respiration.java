package com.haephestus.immersiveHealth.capabilities;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * The body's relationship with the air it breathes: how well it has adapted to thin air,
 * how much permanent harm its lungs have taken, and how much nitrogen its tissues are holding.
 *
 * <p><b>Four numbers, three lifetimes.</b> That is the whole reason this is one capability and
 * not three:
 * <ul>
 *   <li>{@link #acclimatization()} — a life-story stat like musculature. Earned over game-days
 *       of thin-air exposure, kept through a respawn (death is not a reset of the one thing an
 *       expedition invests real time in), and saved to NBT.</li>
 *   <li>{@link #lungDamage()} — a wound of the lungs. Saved to NBT (it survives a relog) but
 *       <em>not</em> carried through death, matching the default injury behaviour: a fresh body
 *       has fresh lungs. Presented to the game through the existing {@code RESPIRATORY}
 *       syndrome (see {@code DiseaseEvents}), not as a private symptom.</li>
 *   <li>{@link #nitrogenLoad()} and {@link #decompressionTicks()} — session state, like fatigue.
 *       Neither is saved nor copied: a relog or a respawn is a fresh dive, and a dissolved gas
 *       load that outlived the body it was in would be nonsense.</li>
 * </ul>
 *
 * <p>This class is storage and clamping only; every rule about how these numbers move lives in
 * {@code AtmosphereEvents}, and every rule about what they do to the body lives in the disease
 * framework. Like {@link Musculature}, it holds no reference to a player.
 */
public final class Respiration implements INBTSerializable<CompoundTag> {

    public static final double MIN = 0.0;
    public static final double MAX = 1.0;

    /** Thin-air adaptation, 0 (none) .. 1 (fully acclimatized). Persists across death. */
    private double acclimatization = MIN;
    /** Cumulative lung damage, 0 (clean) .. 1 (ruined). Survives a relog, not a death. */
    private double lungDamage = MIN;
    /** Dissolved nitrogen, 0 .. 1. Transient. */
    private double nitrogenLoad = MIN;
    /** Ticks of bends remaining. Transient. */
    private int decompressionTicks = 0;

    public double acclimatization() {
        return acclimatization;
    }

    public void setAcclimatization(double value) {
        this.acclimatization = clamp(value);
    }

    /** Moves acclimatization by {@code delta}, clamped to 0..1. */
    public void addAcclimatization(double delta) {
        setAcclimatization(this.acclimatization + delta);
    }

    public double lungDamage() {
        return lungDamage;
    }

    public void setLungDamage(double value) {
        this.lungDamage = clamp(value);
    }

    /** Moves lung damage by {@code delta}, clamped to 0..1. Pass a negative delta to heal. */
    public void addLungDamage(double delta) {
        setLungDamage(this.lungDamage + delta);
    }

    public double nitrogenLoad() {
        return nitrogenLoad;
    }

    public void setNitrogenLoad(double value) {
        this.nitrogenLoad = clamp(value);
    }

    /** Moves the nitrogen load by {@code delta}, clamped to 0..1. */
    public void addNitrogenLoad(double delta) {
        setNitrogenLoad(this.nitrogenLoad + delta);
    }

    public int decompressionTicks() {
        return decompressionTicks;
    }

    public void setDecompressionTicks(int ticks) {
        this.decompressionTicks = Math.max(0, ticks);
    }

    /** Ages the bends one tick, never below zero. */
    public void tickDecompression() {
        if (this.decompressionTicks > 0) {
            this.decompressionTicks--;
        }
    }

    /**
     * Copies the one field a body keeps through death: acclimatization. Lung damage is a wound
     * and nitrogen is a session, so both reset — see the class note. Deliberately partial for
     * the same reason {@code Thirst.copyFrom} is total: each field's death behaviour is a
     * decision, and the ones that reset are decided here by omission.
     */
    public void copyFrom(Respiration other) {
        this.acclimatization = other.acclimatization;
    }

    public void loadNBTData(CompoundTag tag) {
        setAcclimatization(tag.getDouble("acclimatization"));
        setLungDamage(tag.getDouble("lungDamage"));
    }

    public void saveNBTData(CompoundTag tag) {
        tag.putDouble("acclimatization", acclimatization);
        tag.putDouble("lungDamage", lungDamage);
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

    private static double clamp(double v) {
        return v < MIN ? MIN : (v > MAX ? MAX : v);
    }
}
