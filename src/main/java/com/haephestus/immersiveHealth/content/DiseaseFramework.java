package com.haephestus.immersiveHealth.content;

import java.util.Optional;

import com.haephestus.immersiveHealth.capabilities.Ailments;
import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.AilmentsProvider;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.sim.disease.Condition;
import com.haephestus.immersiveHealth.sim.disease.Disease;
import com.haephestus.immersiveHealth.sim.disease.DiseaseEngine;
import com.haephestus.immersiveHealth.sim.disease.DiseaseRegistry;
import com.haephestus.immersiveHealth.sim.disease.Exposure;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Treatment;
import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;
import com.haephestus.immersiveHealth.sim.disease.conditions.BoneDislocation;
import com.haephestus.immersiveHealth.sim.disease.conditions.WoundInfection;

import net.minecraft.world.entity.player.Player;

import org.jetbrains.annotations.Nullable;

/**
 * The one shared disease engine for the running game, and the single content-side entry point for
 * acting on it.
 *
 * <p>There is a single disease set and a single, reloadable syndrome set, so there is a single
 * engine over them. Keeping it here rather than letting each caller build its own means the live
 * syndrome source ({@link SyndromeDefinitions#get}) is threaded in exactly once; two engines would
 * be equivalent today because the engine is stateless, but they would be two places to remember
 * when the disease set becomes data-driven and the construction changes.
 *
 * <p>Construction touches no vanilla registry — the engine only holds the disease registry and a
 * supplier — so this is safe to initialise at class load and cheap to share.
 */
public final class DiseaseFramework {

    private static final DiseaseEngine ENGINE =
            new DiseaseEngine(DiseaseRegistry.predefined(), SyndromeDefinitions::get);

    private DiseaseFramework() {}

    public static DiseaseEngine engine() {
        return ENGINE;
    }

    /**
     * Registers an infection packet's Zombification case on the player's disease state.
     *
     * <p>The packet (Core {@code PlayerInfectedEvent}, sent by ImmersiveZombies) has already
     * committed the infection: there is no second roll. Seeding goes through
     * {@link DiseaseEngine#expose} with a coin that always lands "seeded" so the case is built
     * by the same code path as every other — the exposure kind
     * ({@code PATHOGEN_SEED}) is accepted by exactly one disease, so no other condition can
     * ride along on a packet, and then the core's incubation count is copied onto the case so
     * both clocks agree to the tick.
     *
     * @param incubationTicks the core's incubation for this packet, after the IH handler has
     *                        set it to the configured value
     * @return true if a case now sits on this player
     */
    public static boolean seedPathogen(Player player, int incubationTicks) {
        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null) {
            return false;
        }
        Disease zombification = engine().registry().find("zombification").orElse(null);
        if (zombification == null) {
            return false;
        }
        // A coin stuck at 0 is always below the seed chance: the packet already decided.
        engine().expose(ailments.state(), Exposure.pathogenSeed(), () -> 0.0, hostOf(player));
        if (!ailments.state().has(zombification)) {
            return false;
        }
        for (Condition condition : ailments.state().conditions()) {
            if (condition.disease() == zombification) {
                condition.setIncubationRemaining(Math.max(0, incubationTicks));
            }
        }
        return true;
    }

    /**
     * Whether the player currently carries a zombification case.
     *
     * <p>The read half of the packet contract: {@code ZombificationEvents} cancels Core's
     * terminal bell for any body whose IH model says it is not infectable, and this is how it
     * asks. Read-only, no side effects, safe on any body.
     */
    public static boolean hasZombification(Player player) {
        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null) {
            return false;
        }
        Disease zombification = engine().registry().find("zombification").orElse(null);
        return zombification != null && ailments.state().has(zombification);
    }

    /**
     * Cures the player's Zombification case and resets the Core-side infection state.
     *
     * <p>Two writes, because the infection lives in two places once the packet has migrated:
     * the IH case (physiology) and Core's {@code IDiseaseCapability} (whose incubation timer
     * is what would fire the terminal zombify event the ImmersiveZombies listener acts on).
     * Clearing only the IH case would leave the core timer counting toward a transformation;
     * this method is the single place both halves are reset. A missing Core capability is not
     * an error: the ecosystem is modular, and a body without the second clock has nothing on
     * the other side to reset.
     */
    public static boolean cureZombification(Player player) {
        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        boolean treated = false;
        if (ailments != null) {
            Disease zombification = engine().registry().find("zombification").orElse(null);
            if (zombification != null && ailments.state().has(zombification)) {
                // Zombification is the only disease declaring ANTIDOTE, so a full-strength
                // dose of that class is by construction the zombification-only cure: one
                // dose is the whole course, not a 1/N erosion — the severity ramp re-derives
                // from the clock every tick, so partial credit would be meaningless.
                treated = ENGINE.treat(ailments.state(), Treatment.of(TreatmentClass.ANTIDOTE));
            }
        }
        // The core write comes last: a listener reading the pair mid-flight must never see
        // "core already clean, IH still sick".
        Optional<com.haephestus.immersivecore.api.capabilities.IDiseaseCapability> core =
                com.haephestus.immersivecore.api.capabilities.ImmersiveCapabilities
                        .get(player, com.haephestus.immersivecore.api.capabilities.ImmersiveCapabilities.DISEASE,
                                "immersivecore");
        if (core.isPresent()) {
            core.get().cure(player);
        } else if (treated) {
            // Not an error — the ecosystem is modular and a body without the second clock is
            // legitimate — but an IH cure that cannot reach the core clock when it exists
            // would otherwise be exactly the silent half-cure ("took the serum, turned that
            // night"). Make that failure nameable in a log instead.
            ImmersiveHealth.LOGGER.warn("Cured a zombification case for {}, but no Core "
                    + "IDiseaseCapability resolved — if that player had a core-side infection "
                    + "clock it is still counting.", player.getName().getString());
        }
        return treated;
    }

    private static Host hostOf(Player player) {
        Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        Micronutrients micronutrients =
                player.getCapability(MicronutrientProvider.MICRONUTRIENTS).orElse(null);
        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (nutrition == null || micronutrients == null || injury == null) {
            return null;
        }
        return Host.of(nutrition, micronutrients, injury);
    }

    /**
     * Applies one full-strength treatment of the given class to a player's diseases.
     *
     * <p><b>The write direction of the treatment model.</b> {@link DiseaseMedicine} is the read
     * side — a class in, an item out — and this is its pair: a class in, a cure attempted. Both
     * medication and wound-care flows go through here rather than reaching for the capability and
     * the engine themselves, so the capability lookup and the "no host, no cure" guard exist once.
     *
     * <p>The engine enforces the class-gate: a substance only touches conditions whose disease
     * lists its {@link TreatmentClass}, so an antibiotic offered for influenza is a no-op, not a
     * wrong cure.
     *
     * @return true if any active condition responded
     */
    public static boolean treat(Player player, TreatmentClass kind) {
        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null) {
            return false;
        }
        return ENGINE.treat(ailments.state(), Treatment.of(kind));
    }

    /**
     * Cleans a body region with an antiseptic: prevents a wound infection there before it presents.
     *
     * <p><b>Topical and preventive, not a cure.</b> This targets the {@code wound_infection}
     * disease by identity — not a {@link TreatmentClass} — and only removes a case still
     * incubating on that exact region (see {@link DiseaseEngine#prevent}). A wound infection that
     * has already presented is left alone: a topical antiseptic cannot cure an established
     * infection, which is what the antibiotic injection is for. It never touches another bacterial
     * disease — cholera and dysentery are water-borne and systemic, and a smear on a cut must not
     * reach them — because the target is one disease, not the {@code BACTERIAL} cause.
     *
     * @param region the region that was cleaned
     * @return true if an incubating wound infection was prevented
     */
    public static boolean preventWoundInfection(Player player, BodyRegion region) {
        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null) {
            return false;
        }
        return ENGINE.prevent(ailments.state(), ENGINE.registry().byId(WoundInfection.ID), region);
    }

    /**
     * True if a bone dislocation is present on the given region.
     *
     * <p>Read-only and region-exact: the splint asks this to know whether a region it is about to
     * hold has a dislocation as well as (or instead of) a fracture. A dislocation is a disease, not
     * a wound flag, which is why this lives here rather than on {@code sim.Injury}.
     */
    public static boolean hasDislocation(Player player, BodyRegion region) {
        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null) {
            return false;
        }
        Disease dislocation = ENGINE.registry().byId(BoneDislocation.ID);
        for (Condition condition : ailments.state().conditions()) {
            if (condition.disease() == dislocation && condition.region() == region) {
                return true;
            }
        }
        return false;
    }

    /**
     * Reduces a bone dislocation on the given region — the splint's disease-model step.
     *
     * <p>Targets {@code bone_dislocation} by identity on the exact region and removes it outright
     * (see {@link DiseaseEngine#resolve}). Not a {@link TreatmentClass} cure: no class fixes a
     * dislocation, which is why {@code BoneDislocation.treatableBy()} is empty — a bone is put back
     * in place, it is not treated away. This is the counterpart of {@link #preventWoundInfection}:
     * both are regional mechanical/topical actions reaching a specific disease by name.
     *
     * @param region the region that was splinted
     * @return true if a dislocation was reduced
     */
    public static boolean resolveDislocation(Player player, BodyRegion region) {
        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        if (ailments == null) {
            return false;
        }
        return ENGINE.resolve(ailments.state(), ENGINE.registry().byId(BoneDislocation.ID), region);
    }
}
