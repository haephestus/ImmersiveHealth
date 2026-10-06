package com.haephestus.immersiveHealth.capabilities;

import java.util.EnumSet;
import java.util.Set;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * Per-player body state: how much health each of the six {@link BodyRegion}s has left,
 * which of them are fractured, and what is currently wounded on them.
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
        private boolean fractured;
        private float coldExposure;
        private float radiationDamage;
        private final Set<WoundType> wounds = EnumSet.noneOf(WoundType.class);

        public RegionState(float maxHealth) {
            this.maxHealth = maxHealth;
            this.health = maxHealth;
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

        /** A broken limb: unusable, and contributing nothing to the aggregate. */
        public boolean isFractured() { return fractured; }

        public void setFractured(boolean fractured) { this.fractured = fractured; }

        public Set<WoundType> getWounds() { return wounds; }

        public boolean hasWound(WoundType type) { return wounds.contains(type); }

        public void addWound(WoundType type) { wounds.add(type); }

        public void removeWound(WoundType type) { wounds.remove(type); }

        public boolean isWounded() { return !wounds.isEmpty(); }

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
            tag.putBoolean("fractured", fractured);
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
        }

        public void loadNBTData(CompoundTag tag) {
            setMaxHealth(tag.contains("maxHealth") ? tag.getFloat("maxHealth") : health);
            setHealth(tag.contains("health") ? tag.getFloat("health") : maxHealth);
            fractured = tag.getBoolean("fractured");
            coldExposure = tag.getFloat("coldExposure");
            wounds.clear();
            ListTagHelper.read(tag, wounds);
            // Loaded AFTER health so the invariant clamp sees the final deficit. Loaded
            // before it, a save whose radiation exceeded its deficit would be silently
            // truncated by setHealth instead.
            radiationDamage = tag.getFloat("radiationDamage");
            clampRadiationToDeficit();
        }
    }

    private final RegionState[] regions = new RegionState[BodyRegion.values().length];

    public Injury() {
        for (BodyRegion region : BodyRegion.values()) {
            regions[region.ordinal()] = new RegionState(region.getDefaultMaxHealth());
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
     * A fractured region contributes 0 because its health is already 0.
     */
    public float getAggregateHealth() {
        float total = 0f;
        for (RegionState s : regions) total += s.getHealth();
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
            s.setFractured(false);
            s.setColdExposure(0f);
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

    public void copyFrom(Injury other) {
        for (BodyRegion region : BodyRegion.values()) {
            RegionState from = other.state(region);
            RegionState to = state(region);
            to.setMaxHealth(from.getMaxHealth());
            to.setHealth(from.getHealth());
            to.setFractured(from.isFractured());
            to.setColdExposure(from.getColdExposure());
            this.absorbedDose = other.absorbedDose;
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
    }

    public void loadNBTData(CompoundTag root) {
        absorbedDose = root.getDouble("absorbedDose");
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
