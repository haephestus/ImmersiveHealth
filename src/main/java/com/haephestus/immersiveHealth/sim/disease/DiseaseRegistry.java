package com.haephestus.immersiveHealth.sim.disease;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.haephestus.immersiveHealth.sim.disease.conditions.Anaemia;
import com.haephestus.immersiveHealth.sim.disease.conditions.Beriberi;
import com.haephestus.immersiveHealth.sim.disease.conditions.BoneDislocation;
import com.haephestus.immersiveHealth.sim.disease.conditions.CarbohydrateDeficiency;
import com.haephestus.immersiveHealth.sim.disease.conditions.Cholera;
import com.haephestus.immersiveHealth.sim.disease.conditions.Dysentery;
import com.haephestus.immersiveHealth.sim.disease.conditions.FatDeficiency;
import com.haephestus.immersiveHealth.sim.disease.conditions.Influenza;
import com.haephestus.immersiveHealth.sim.disease.conditions.MineralWeakness;
import com.haephestus.immersiveHealth.sim.disease.conditions.Obesity;
import com.haephestus.immersiveHealth.sim.disease.conditions.ProteinDeficiency;
import com.haephestus.immersiveHealth.sim.disease.conditions.Underweight;
import com.haephestus.immersiveHealth.sim.disease.conditions.WoundInfection;
import com.haephestus.immersiveHealth.sim.disease.conditions.Zombification;

/**
 * The set of diseases the model knows, indexed by id and partitioned by how they exist.
 *
 * <p>Adding a disease is: write the subclass, add one line to {@link #predefined()}. There is no
 * switch to extend and no registration order to get right — the engine only ever asks this
 * registry for "the seeded ones" and "the deficiency ones" and walks them. That is the concrete
 * meaning of the design goal "adding a disease is extending a class".
 *
 * <p>The partition is not cosmetic. Seeded diseases are stored per body as {@link Condition}s;
 * deficiency diseases are recomputed from the body's stores every tick and never stored. Keeping
 * the two lists means the engine cannot accidentally persist a derived disease or forget to
 * recompute a stored one.
 */
public final class DiseaseRegistry {

    private final Map<String, Disease> byId;
    private final List<SeededDisease> seeded;
    private final List<DeficiencyDisease> deficiency;

    public DiseaseRegistry(Collection<Disease> diseases) {
        Map<String, Disease> map = new LinkedHashMap<>();
        List<SeededDisease> seededList = new ArrayList<>();
        List<DeficiencyDisease> deficiencyList = new ArrayList<>();
        for (Disease d : diseases) {
            Disease previous = map.put(d.id(), d);
            if (previous != null) {
                throw new IllegalArgumentException("duplicate disease id: " + d.id());
            }
            if (d instanceof SeededDisease s) {
                seededList.add(s);
            }
            if (d instanceof DeficiencyDisease deficiencyDisease) {
                deficiencyList.add(deficiencyDisease);
            }
        }
        this.byId = Collections.unmodifiableMap(map);
        this.seeded = List.copyOf(seededList);
        this.deficiency = List.copyOf(deficiencyList);
    }

    /**
     * The first-party set: one exemplar per implemented cause, the two other nutritional diseases
     * the syndrome migration brought across, and the water-borne pair.
     *
     * <p>This is short on purpose. It is the framework's proof — viral, bacterial, traumatic and
     * nutritional all present and wired, with bacterial carrying a second disease on a different
     * route — not the full roster, which is a later commit.
     */
    public static DiseaseRegistry predefined() {
        return new DiseaseRegistry(List.of(
                new WoundInfection(),
                new Influenza(),
                new Zombification(),
                new BoneDislocation(),
                new Cholera(),
                new Dysentery(),
                new Anaemia(),
                new Beriberi(),
                new MineralWeakness(),
                new ProteinDeficiency(),
                new CarbohydrateDeficiency(),
                new FatDeficiency(),
                new Underweight(),
                new Obesity()));
    }

    /** The disease with this id, or a loud failure. */
    public Disease byId(String id) {
        Disease d = this.byId.get(id);
        if (d == null) {
            throw new IllegalArgumentException("unknown disease: " + id);
        }
        return d;
    }

    public Optional<Disease> find(String id) {
        return Optional.ofNullable(this.byId.get(id));
    }

    public Collection<Disease> all() {
        return this.byId.values();
    }

    public List<SeededDisease> seededDiseases() {
        return this.seeded;
    }

    public List<DeficiencyDisease> deficiencyDiseases() {
        return this.deficiency;
    }
}
