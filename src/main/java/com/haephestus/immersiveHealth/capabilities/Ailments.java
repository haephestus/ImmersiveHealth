package com.haephestus.immersiveHealth.capabilities;

import com.haephestus.immersiveHealth.sim.disease.Condition;
import com.haephestus.immersiveHealth.sim.disease.Disease;
import com.haephestus.immersiveHealth.sim.disease.DiseaseRegistry;
import com.haephestus.immersiveHealth.sim.disease.DiseaseState;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraftforge.common.util.INBTSerializable;

/**
 * The per-player disease state: the set of cases currently running on this body.
 *
 * <p>This is the capability wrapper around the pure {@link DiseaseState}, exactly as {@link Injury}
 * wraps its region model. The pure value knows how to hold conditions and answer questions about
 * them; it deliberately does not know NBT, a registry or a player. This class is the adapter that
 * makes it persist.
 *
 * <p><b>Only seeded diseases are stored.</b> A deficiency disease is derived from the nutrition
 * and micronutrient capabilities every tick and never appears here — so there is no field that
 * could disagree with those stores. That is why this capability holds a {@code DiseaseState} and
 * not a general list of "everything wrong with the body".
 *
 * <p>Storage format is a list of one compound per condition. It is written field-by-field rather
 * than as a dense array so a save stays readable and a future field is a compile error at both
 * ends rather than a silent shift.
 */
public class Ailments implements INBTSerializable<CompoundTag> {

    private static final String CONDITIONS = "Conditions";
    private static final String ID = "id";
    private static final String REGION = "region";
    private static final String SEVERITY = "severity";
    private static final String AGE = "age";
    private static final String INCUBATION = "incubation";

    private final DiseaseState state = new DiseaseState();

    /** The live, mutable set of conditions. The engine reads and mutates this directly. */
    public DiseaseState state() {
        return this.state;
    }

    public void clear() {
        this.state.clear();
    }

    /**
     * Copies across only the conditions that survive death.
     *
     * <p>Everything modelled so far returns {@code false} from {@link Disease#retainedOnDeath()},
     * so a respawn is a genuinely fresh body and this copies nothing. The filter exists rather
     * than a blanket copy because the decision belongs to the disease, not to the clone handler:
     * a future chronic or carrier disease flips one method and persists correctly without this
     * class changing.
     */
    public void copyFrom(Ailments other) {
        this.state.clear();
        for (Condition condition : other.state.conditions()) {
            if (!condition.disease().retainedOnDeath()) {
                continue;
            }
            Condition copy = new Condition(
                    condition.disease(), condition.region(), condition.severity());
            copy.setAgeTicks(condition.ageTicks());
            copy.setIncubationRemaining(condition.incubationRemaining());
            this.state.add(copy);
        }
    }

    @Override
    public CompoundTag serializeNBT() {
        CompoundTag root = new CompoundTag();
        ListTag list = new ListTag();
        for (Condition condition : this.state.conditions()) {
            CompoundTag entry = new CompoundTag();
            entry.putString(ID, condition.disease().id());
            if (condition.region() != null) {
                entry.putString(REGION, condition.region().name());
            }
            entry.putDouble(SEVERITY, condition.severity());
            entry.putInt(AGE, condition.ageTicks());
            entry.putInt(INCUBATION, condition.incubationRemaining());
            list.add(entry);
        }
        root.put(CONDITIONS, list);
        return root;
    }

    @Override
    public void deserializeNBT(CompoundTag nbt) {
        read(nbt, DiseaseRegistry.predefined());
    }

    /**
     * Rebuilds the state from a tag, resolving each stored id through the given registry.
     *
     * <p>A case whose disease id no longer resolves is <b>dropped, not fatal</b>. A save from a
     * version that had a disease since removed, or one naming a disease a server does not carry,
     * must not abort the whole load — losing one stale case is recoverable, refusing to attach the
     * capability is not. Reading is also where an unknown region name is tolerated, for the same
     * reason: a bad field degrades one case rather than the body.
     */
    public void read(CompoundTag root, DiseaseRegistry registry) {
        this.state.clear();
        if (root == null || !root.contains(CONDITIONS, Tag.TAG_LIST)) {
            return;
        }
        ListTag list = root.getList(CONDITIONS, Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            Disease disease = registry.find(entry.getString(ID)).orElse(null);
            if (disease == null) {
                continue;
            }
            Condition condition = new Condition(
                    disease, region(entry), entry.getDouble(SEVERITY));
            condition.setAgeTicks(entry.getInt(AGE));
            condition.setIncubationRemaining(entry.getInt(INCUBATION));
            this.state.add(condition);
        }
    }

    private static BodyRegion region(CompoundTag entry) {
        if (!entry.contains(REGION)) {
            return null;
        }
        try {
            return BodyRegion.valueOf(entry.getString(REGION));
        } catch (IllegalArgumentException unknownRegion) {
            return null;
        }
    }
}
