package com.haephestus.immersiveHealth.capabilities;

import java.util.EnumSet;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player body state: how much health each of the six {@link BodyRegion}s has left,
 * which of them are fractured (and how far a fracture is toward mending), and what is
 * currently wounded on them.
 *
 * <p>This is the DATA MODEL. Nothing in this class ticks, drains, or reacts to damage —
 * it stores state and persists it. Routing damage into it, resolving hit location, and
 * healing are separate features with separate phases.
 *
 * <p>The aggregate ({@link #getAggregateHealth()}) is what gets written back to vanilla
 * health so the bar and other mods read something coherent. Vanilla is a presentation
 * mirror of this data, never an input to it.
 */
public class Injury implements INBTSerializable<CompoundTag> {

    /** Per-region state. Mutable; {@link Injury} owns its instances. */
    public static final class RegionState {
        private float health;
        private float maxHealth;
        private float boneHealth;
        private float boneMaxHealth;
        private boolean fractured;
        private float fractureHealing;
        private float coldExposure;
        private float radiationDamage;
        private float bleeding;
        private Dressing dressing = Dressing.NONE;
        private boolean splinted;
        /** Spent absorption capacity, refilled slowly. See {@link #getAbsorption()}. */
        private float absorption;
        private final Set<WoundType> wounds = EnumSet.noneOf(WoundType.class);

        public RegionState(float maxHealth, float boneMaxHealth) {
            this.maxHealth = maxHealth;
            this.health = maxHealth;
            this.boneMaxHealth = boneMaxHealth;
            this.boneHealth = boneMaxHealth;
        }

        public float getHealth() { return health; }

        /** Clamped to [0, maxHealth]. A region at 0 with a non-vital owner fractures. */
        public void setHealth(float health) {
            this.health = Math.max(0f, Math.min(maxHealth, health));
            clampRadiationToDeficit();
        }

        public float getMaxHealth() { return maxHealth; }

        public void setMaxHealth(float maxHealth) {
            this.maxHealth = maxHealth;
            this.health = Math.min(this.health, maxHealth);
            clampRadiationToDeficit();
        }

        // ---- radiation ----

        /**
         * Tissue destroyed by ionising radiation, and irrecoverable.
         *
         * <p><b>This is a portion of the current deficit, not a second health bar.</b> The
         * invariant is {@code 0 <= radiationDamage <= maxHealth - health}: radiation damage is
         * what makes up part of the missing health. Modelling it as a separate pool instead
         * would let the two drift out of agreement — a region could be reported as half
         * irradiated and fully healed at the same time.
         *
         * <p>Kept separate from {@link #wounds} deliberately. A wound is a place where tissue is
         * broken and can close. Radiation damage is not a lesion; nothing about it closes, and
         * {@link com.haephestus.immersiveHealth.sim.TissueRepair} clears all wounds at full
         * health, which would silently erase it.
         */
        public float getRadiationDamage() { return radiationDamage; }

        /** The part of this region's deficit that nutrition CAN still repair. */
        public float getRecoverableDeficit() {
            return Math.max(0f, (maxHealth - health) - radiationDamage);
        }

        /**
         * Irreparably destroys tissue, reducing health to match.
         *
         * <p>Clamped to the region's remaining capacity, so a body that is already fully
         * irradiated cannot be pushed past zero by further exposure — the damage saturates
         * instead of accumulating into negative health.
         */
        public void addRadiationDamage(float amount) {
            if (amount <= 0f) return;
            float room = Math.max(0f, maxHealth - health);
            float applied = Math.min(amount, room);
            if (applied <= 0f) return;
            health -= applied;
            radiationDamage += applied;
            clampRadiationToDeficit();
        }

        /**
         * Reduces radiation damage and restores the health it was occupying — the Fester
         * Blocker path.
         *
         * <p>Restoring health here is not a general heal; it is undoing a specific deficit so
         * that the invariant stays true. A treatment that lowered the number without restoring
         * the health would leave the body permanently short for reasons the sim could not
         * explain.
         */
        public void treatRadiation(float amount) {
            if (amount <= 0f || radiationDamage <= 0f) return;
            float treated = Math.min(amount, radiationDamage);
            radiationDamage -= treated;
            health = Math.min(maxHealth, health + treated);
            clampRadiationToDeficit();
        }

        /**
         * Keeps radiation damage a subset of the deficit.
         *
         * <p>Called from every path that can shrink the deficit. Without this, healing a
         * region normally would leave it claiming more permanent damage than it has missing
         * health, and {@link #getRecoverableDeficit()} would go negative.
         */
        private void clampRadiationToDeficit() {
            float deficit = maxHealth - health;
            if (radiationDamage > deficit) radiationDamage = deficit;
            if (radiationDamage < 0f) radiationDamage = 0f;
        }

        public float getFraction() {
            return maxHealth <= 0f ? 0f : health / maxHealth;
        }

        // ---- skeletal pool ----

        /**
         * The region's skeletal integrity, in the same units as flesh health. Zero is a
         * fracture; anything between zero and full is a crack.
         *
         * <p><b>A second pool, not a subset of the flesh deficit.</b> Radiation taught this
         * class the "subset of the deficit" pattern, and it is the wrong shape here on
         * purpose: you can break a bone through unbroken skin, and flesh that heals does not
         * knit a bone. The two pools move independently — impact and load take bone, wounds
         * and healing take flesh — and only the fracture flag couples them to the rest of
         * the model.
         */
        public float getBoneHealth() { return boneHealth; }

        /** Clamped to [0, boneMaxHealth]. Zero with a non-vital owner is a fracture. */
        public void setBoneHealth(float boneHealth) {
            this.boneHealth = Math.max(0f, Math.min(boneMaxHealth, boneHealth));
        }

        public float getBoneMaxHealth() { return boneMaxHealth; }

        public void setBoneMaxHealth(float boneMaxHealth) {
            this.boneMaxHealth = Math.max(0f, boneMaxHealth);
            this.boneHealth = Math.min(this.boneHealth, this.boneMaxHealth);
        }

        /** Takes {@code amount} off the bone. Clamped at zero; returns the new value. */
        public float addBoneDamage(float amount) {
            if (amount > 0f) setBoneHealth(boneHealth - amount);
            return boneHealth;
        }

        /** Bone intact, fully. */
        public boolean isBoneIntact() { return boneHealth >= boneMaxHealth - 1.0E-4f; }

        /**
         * Bone damaged but not broken — a crack. The state between "fine" and "fractured",
         * and the one that worsens with use (see {@code sim.BoneStress}): a cracked rib
         * becomes a broken one if you keep swinging.
         */
        public boolean isCracked() {
            return !fractured && boneHealth > 0f && boneHealth < boneMaxHealth - 1.0E-4f;
        }

        public float getBoneFraction() {
            return boneMaxHealth <= 0f ? 0f : boneHealth / boneMaxHealth;
        }

        /**
         * A limb whose flesh is gone but whose bones are whole: maimed, not broken.
         * Heavy bleed, contributes nothing to the aggregate, and a splint does nothing for
         * it — treatment heals flesh, not structure.
         */
        public boolean isMaimed(BodyRegion owner) {
            return !owner.isVital() && health <= 0f && !fractured;
        }

        /** A broken limb: unusable, and contributing nothing to the aggregate. */
        public boolean isFractured() { return fractured; }

        public void setFractured(boolean fractured) { this.fractured = fractured; }

        // ---- fracture healing ----

        /**
         * How far this fracture is toward union, 0 (just broken) to 1 (mended).
         *
         * <p><b>Separate from both pools, because a fracture stays a fracture while it
         * heals.</b> Since D-081 the fracture flag no longer implies flesh zero — a broken
         * arm has intact flesh over a dead bone — so "fractured contributes 0" is an
         * explicit aggregate rule, not a consequence of the health value. This accumulator
         * is the healing that happens <em>behind</em> the fracture, and the fracture clears
         * exactly when it completes. See {@code sim.BoneHealing}.
         */
        public float getFractureHealing() { return fractureHealing; }

        /** Clamped to [0,1]. */
        public void setFractureHealing(float fractureHealing) {
            this.fractureHealing = Math.max(0f, Math.min(1f, fractureHealing));
        }

        /** Raises the union progress, saturating at 1. */
        public void addFractureHealing(float amount) {
            if (amount > 0f) setFractureHealing(this.fractureHealing + amount);
        }

        public Set<WoundType> getWounds() { return wounds; }

        public boolean hasWound(WoundType type) { return wounds.contains(type); }

        public void addWound(WoundType type) { wounds.add(type); }

        public void removeWound(WoundType type) { wounds.remove(type); }

        public boolean isWounded() { return !wounds.isEmpty(); }

        // ---- bleeding ----

        /**
         * How hard this region is bleeding, 0 (not bleeding) to 1 (a fully torn vessel).
         *
         * <p><b>Stored, not derived.</b> A flag set of {@link WoundType}s cannot tell a
         * bandaged cut from an open one — they have the same wound, the same health and the
         * same everything else — so the rate at which blood is leaving has to be its own
         * field. That is what the per-tick drain in
         * {@link com.haephestus.immersiveHealth.sim.Bleeding} reads, what a bandage will
         * later lower, and what the tourniquet will one day stop at the price of the limb.
         *
         * <p>Set when a bleeding wound lands (see
         * {@link com.haephestus.immersiveHealth.sim.BodyDamage}) and cleared when the region
         * fills (see {@link com.haephestus.immersiveHealth.sim.TissueRepair}).
         */
        public float getBleeding() { return bleeding; }

        public boolean isBleeding() { return bleeding > 0f; }

        /** Clamped to [0,1]; a region cannot bleed harder than "fully open". */
        public void setBleeding(float bleeding) {
            this.bleeding = Math.max(0f, Math.min(1f, bleeding));
        }

        /**
         * Raises bleeding by {@code amount}, saturating at 1.
         *
         * <p>Additive rather than {@code max} so that repeated hits on the same region
         * escalate it: a second slash across an arm that is already bleeding opens it
         * further, up to a ceiling — the "escalating severity" the injury spec asks for.
         */
        public void addBleeding(float amount) {
            if (amount > 0f) setBleeding(this.bleeding + amount);
        }

        // ---- dressing / splint ----

        /**
         * What is currently covering the wound, if anything.
         *
         * <p>The stored {@link #bleeding} is the wound's raw severity, unchanged by a
         * dressing; this field is the modifier that decides how much of it actually leaves
         * the body. Keeping the two apart is what lets a bandage be removed and the wound
         * re-bleed: the severity was never thrown away. See
         * {@link com.haephestus.immersiveHealth.sim.WoundCare#effectiveBleed}.
         */
        public Dressing getDressing() { return dressing; }

        public void setDressing(Dressing dressing) {
            this.dressing = dressing == null ? Dressing.NONE : dressing;
        }

        public boolean isDressed() { return dressing != Dressing.NONE; }

        /** True if a splint is holding a fracture on this region. */
        public boolean isSplinted() { return splinted; }

        public void setSplinted(boolean splinted) { this.splinted = splinted; }

        // ---- absorption ----

        /**
         * How much impact this region can still soak up before its health is touched. Zero is
         * "no absorption left".
         *
         * <p><b>Stored, because capacity is derived and the pool is not.</b> The ceiling is a
         * function of the region's musculature (D-010) and is computed at the point of use by
         * {@code sim.Absorption} — which is why no capacity lives here. What has to survive a
         * save is the part that has been <em>spent</em>: a limb that took a beating this morning
         * should still be tender this evening, not silently refilled by a reload.
         *
         * <p>Consumed by the damage pipeline before region health and refilled by the slow
         * recovery pass; see {@code sim.Absorption}.
         */
        public float getAbsorption() { return absorption; }

        /** Clamped at zero — the pool is spent, never owed. */
        public void setAbsorption(float absorption) {
            this.absorption = Math.max(0f, absorption);
        }

        // ---- cold ----

        /**
         * How frozen this region is, in exposure units. Zero is warm. Freezing damage
         * adds to it; crossing the frostbite threshold is what turns cold into a
         * {@link WoundType#FROSTBITE} wound.
         *
         * <p>This is a separate field rather than a derived value because it has to
         * survive a save and reload: reload in a warm room and your frostbite should still
         * be there, not quietly reset because nobody ticked it.
         */
        public float getColdExposure() { return coldExposure; }

        /** Clamped at zero — rewarming pushes exposure down, never below it. */
        public void setColdExposure(float coldExposure) {
            this.coldExposure = Math.max(0f, coldExposure);
        }

        /** Add cold and return the new total. */
        public float addColdExposure(float amount) {
            this.coldExposure = Math.max(0f, this.coldExposure + amount);
            return this.coldExposure;
        }

        // ---- NBT ----

        public void saveNBTData(CompoundTag tag) {
            tag.putFloat("health", health);
            tag.putFloat("maxHealth", maxHealth);
            // D-081: the skeletal pool. boneMaxHealth follows maxHealth's precedent and is
            // written unconditionally (the pool size is state, not a default); boneHealth is
            // written only when damaged, so every save written before bone existed — and
            // every body with intact bones — stays byte-identical.
            tag.putFloat("boneMaxHealth", boneMaxHealth);
            if (boneHealth < boneMaxHealth - 1.0E-4f) {
                tag.putFloat("boneHealth", boneHealth);
            }
            tag.putBoolean("fractured", fractured);
            // Same "only when non-default" discipline as coldExposure and bleeding: a body
            // that is not mending a fracture must not write a key nobody reads, and a save
            // written before union progress existed stays byte-identical.
            if (fractureHealing > 0f) {
                tag.putFloat("fractureHealing", fractureHealing);
            }
            if (coldExposure > 0f) {
                tag.putFloat("coldExposure", coldExposure);
            }
            if (!wounds.isEmpty()) {
                ListTagHelper.write(wounds, tag);
            }
            // Only written when non-zero: this key appears in every save that exists, and
            // writing it unconditionally would churn every pre-radiation save file.
            if (radiationDamage > 0f) {
                tag.putFloat("radiationDamage", radiationDamage);
            }
            // Same discipline: a body that is not bleeding does not need the key, and every
            // save written before bleeding existed stays byte-identical.
            if (bleeding > 0f) {
                tag.putFloat("bleeding", bleeding);
            }
            if (dressing != Dressing.NONE) {
                tag.putString("dressing", dressing.name());
            }
            if (splinted) {
                tag.putBoolean("splinted", true);
            }
            // Same "only when non-default" discipline as bleeding and coldExposure: a region with
            // nothing banked writes no key, and every save written before absorption existed stays
            // byte-identical.
            if (absorption > 0f) {
                tag.putFloat("absorption", absorption);
            }
        }

        public void loadNBTData(CompoundTag tag) {
            setMaxHealth(tag.contains("maxHealth") ? tag.getFloat("maxHealth") : health);
            setHealth(tag.contains("health") ? tag.getFloat("health") : maxHealth);
            // Absent on every pre-D-081 save: the region constructor already set bone to the
            // region default, which is exactly "intact bones" — the correct legacy reading.
            if (tag.contains("boneMaxHealth")) setBoneMaxHealth(tag.getFloat("boneMaxHealth"));
            if (tag.contains("boneHealth")) setBoneHealth(tag.getFloat("boneHealth"));
            fractured = tag.getBoolean("fractured");
            // Absent on every save written before union progress existed; getFloat answers 0,
            // which is "no progress yet" — the correct legacy reading.
            setFractureHealing(tag.getFloat("fractureHealing"));
            coldExposure = tag.getFloat("coldExposure");
            wounds.clear();
            ListTagHelper.read(tag, wounds);
            // Loaded AFTER health so the invariant clamp sees the final deficit. Loaded
            // before it, a save whose radiation exceeded its deficit would be silently
            // truncated by setHealth instead.
            radiationDamage = tag.getFloat("radiationDamage");
            clampRadiationToDeficit();
            // Absent for any save written before bleeding existed; getFloat returns 0, which is
            // exactly "not bleeding" — the correct legacy reading.
            setBleeding(tag.getFloat("bleeding"));
            // Absent on every pre-dressing save; NONE is the correct legacy reading. An
            // unrecognised name falls back to NONE rather than throwing, so a save written by a
            // newer version with a dressing this version does not know does not brick the body.
            Dressing loaded = Dressing.byName(tag.getString("dressing"));
            setDressing(loaded == null ? Dressing.NONE : loaded);
            splinted = tag.getBoolean("splinted");
            // Absent on every save written before absorption existed; getFloat answers 0, which
            // is "nothing banked" — the correct legacy reading.
            setAbsorption(tag.getFloat("absorption"));
        }
    }

    private final RegionState[] regions = new RegionState[BodyRegion.values().length];

    public Injury() {
        for (BodyRegion region : BodyRegion.values()) {
            regions[region.ordinal()] = new RegionState(
                    region.getDefaultMaxHealth(), region.getDefaultBoneMaxHealth());
        }
    }

    private RegionState state(BodyRegion region) {
        return regions[region.ordinal()];
    }

    public RegionState get(BodyRegion region) {
        return state(region);
    }

    public RegionState get(int ordinal) {
        return regions[ordinal];
    }

    // ---- aggregate ----

    /**
     * Total health across all regions. This is what is written back to vanilla health.
     *
     * <p>A fractured region contributes 0 <b>explicitly</b> — the flag is the authority,
     * not the flesh value. Before D-081 a fracture implied flesh zero, so the sum rule and
     * the fracture rule agreed by accident; with a separate bone pool a broken arm has
     * healthy flesh over a dead bone, and the bar must still read the body as one limb
     * short. A maimed limb (flesh zero, bone whole) contributes 0 the old way, by having
     * nothing to contribute.
     */
    public float getAggregateHealth() {
        float total = 0f;
        for (RegionState s : regions) {
            if (s.isFractured()) continue;
            total += s.getHealth();
        }
        return total;
    }

    public float getAggregateMaxHealth() {
        float total = 0f;
        for (RegionState s : regions) total += s.getMaxHealth();
        return total;
    }

    /**
     * True if any vital region is at zero. This — not vanilla health — is the
     * authority on whether the player is dead.
     */
    public boolean isDead() {
        for (BodyRegion region : BodyRegion.values()) {
            if (region.isVital() && state(region).getHealth() <= 0f) return true;
        }
        return false;
    }

    /** Reset every region to full, un-fractured, unwounded and warm. */
    public void healAll() {
        for (BodyRegion region : BodyRegion.values()) {
            RegionState s = state(region);
            s.setMaxHealth(region.getDefaultMaxHealth());
            s.setHealth(s.getMaxHealth());
            s.setBoneMaxHealth(region.getDefaultBoneMaxHealth());
            s.setBoneHealth(s.getBoneMaxHealth());
            s.setFractured(false);
            s.setFractureHealing(0f);
            s.setColdExposure(0f);
            s.setBleeding(0f);
            s.setDressing(Dressing.NONE);
            s.setSplinted(false);
            s.setAbsorption(0f);
            s.getWounds().clear();
        }
    }

    /**
     * Deep copy of all region state.
     *
     * NOT used on death. The respawn body is a fresh, fully healthy player by design
     * (see CapabilityEvents#onPlayerClone). This exists for other transfer cases — a
     * dimension change, a body swap, a future permadeath mode that wants injuries to
     * persist — so that callers do not have to re-implement the per-region copy.
     */
    /**
     * Ionising dose absorbed by the body but not yet converted to tissue damage.
     *
     * <p>Body-level rather than per-region, because dose is absorbed systemically: it enters
     * by one route and the organs it lands on are not the ones it entered through. Per-region
     * absorption would imply a precision the model does not have and would not justify a
     * whole capability.
     *
     * <p>Held on {@link Injury} rather than in a dedicated capability only because it is one
     * float with no independent behaviour. If dose ever needs per-region resolution, or its own
     * NBT/clone lifecycle, it should graduate to its own capability like {@code Nutrition} did.
     */
    public double absorbedDose() { return absorbedDose; }

    public void addAbsorbedDose(double dose) {
        if (dose > 0) absorbedDose += dose;
    }

    /** Removes dose that treatment has cleared. Returns how much was actually removed. */
    public double removeAbsorbedDose(double amount) {
        double removed = Math.min(Math.max(0, amount), absorbedDose);
        absorbedDose -= removed;
        return removed;
    }

    /** Total irrecoverable radiation damage across every region — the "degree of alienation". */
    public float totalRadiationDamage() {
        float total = 0f;
        for (BodyRegion region : BodyRegion.values()) {
            total += state(region).getRadiationDamage();
        }
        return total;
    }

    public void setAbsorbedDose(double dose) { absorbedDose = Math.max(0, dose); }

    private double absorbedDose;

    /**
     * The anticoagulant drug window, in ticks remaining.
     *
     * <p>Body-level rather than per-region, because blood thinning is systemic: the drug is
     * in the whole blood volume, not applied to a wound, so every region's bleed reads it —
     * including bleeds that open <em>after</em> the dose was taken. {@code sim.WoundCare}
     * owns the rules (the window length, the bleed factor, the raised clotting floor); this
     * is only the state, held on {@link Injury} for the same "one field" reason
     * {@link #absorbedDose} is.
     *
     * <p>Not copied by {@link #copyFrom}: it is not used on death either way, and a body
     * rebuilt across a dimension change is a body whose blood ran out long before. Zero is
     * always the non-default and the serialized form, so a save written before
     * anticoagulation existed loads byte-identically.
     */
    public boolean isAnticoagulated() { return anticoagulatedTicks > 0; }

    public int anticoagulatedTicks() { return anticoagulatedTicks; }

    public void setAnticoagulatedTicks(int ticks) {
        anticoagulatedTicks = Math.max(0, ticks);
    }

    /** Runs one tick of the window's countdown. */
    public void tickAnticoagulation() {
        if (anticoagulatedTicks > 0) {
            anticoagulatedTicks--;
        }
    }

    private int anticoagulatedTicks;

    public void copyFrom(Injury other) {
        for (BodyRegion region : BodyRegion.values()) {
            RegionState from = other.state(region);
            RegionState to = state(region);
            to.setMaxHealth(from.getMaxHealth());
            to.setHealth(from.getHealth());
            to.setFractured(from.isFractured());
            to.setFractureHealing(from.getFractureHealing());
            to.setColdExposure(from.getColdExposure());
            to.setBleeding(from.getBleeding());
            to.setDressing(from.getDressing());
            to.setSplinted(from.isSplinted());
            to.setAbsorption(from.getAbsorption());
            this.absorbedDose = other.absorbedDose;
            // The drug window is systemic state on a living body — like the absorbed dose, it
            // transfers with it across a dimension change (NOT on death; copyFrom is never
            // used for that).
            this.anticoagulatedTicks = other.anticoagulatedTicks;
            to.radiationDamage = from.radiationDamage;
            to.clampRadiationToDeficit();
            to.getWounds().clear();
            to.getWounds().addAll(from.getWounds());
        }
    }

    // ---- NBT ----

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

    public void saveNBTData(CompoundTag root) {
        for (BodyRegion region : BodyRegion.values()) {
            // getCompound() on a missing key returns a DETACHED empty tag that is not
            // inserted into the parent — writing into it silently discards everything.
            // The sub-tag has to be created and put back explicitly.
            CompoundTag sub = new CompoundTag();
            state(region).saveNBTData(sub);
            root.put(region.name(), sub);
        }
        if (absorbedDose > 0) {
            root.putDouble("absorbedDose", absorbedDose);
        }
        // Same "only when non-default" discipline as absorbedDose: a sober body writes no
        // key, and saves written before anticoagulation existed stay byte-identical.
        if (anticoagulatedTicks > 0) {
            root.putInt("anticoagulatedTicks", anticoagulatedTicks);
        }
    }

    public void loadNBTData(CompoundTag root) {
        absorbedDose = root.getDouble("absorbedDose");
        // Absent on every save written before anticoagulation existed; 0 is exactly "not
        // thinned" — the correct legacy reading.
        anticoagulatedTicks = root.getInt("anticoagulatedTicks");
        for (BodyRegion region : BodyRegion.values()) {
            RegionState s = state(region);
            if (root.contains(region.name(), Tag.TAG_COMPOUND)) {
                s.loadNBTData(root.getCompound(region.name()));
            } else {
                // No stored data for this region (fresh world, or a tag written by an
                // older version) — fall back to the region's default rather than
                // leaving a zeroed pool that would read as instantly fatal.
                s.setMaxHealth(region.getDefaultMaxHealth());
                s.setHealth(s.getMaxHealth());
            }
        }
    }

    /** Small helper for reading/writing a string-list of enum names. */
    static final class ListTagHelper {
        private ListTagHelper() {}

        static void write(Set<WoundType> wounds, CompoundTag tag) {
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            for (WoundType w : wounds) {
                list.add(net.minecraft.nbt.StringTag.valueOf(w.name()));
            }
            tag.put("wounds", list);
        }

        static void read(CompoundTag tag, Set<WoundType> out) {
            if (!tag.contains("wounds", Tag.TAG_LIST)) return;
            net.minecraft.nbt.ListTag list = tag.getList("wounds", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                WoundType parsed = WoundType.valueOf(list.getString(i));
                out.add(parsed);
            }
        }
    }
}
