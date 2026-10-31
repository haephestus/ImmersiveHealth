
package com.haephestus.immersiveHealth.events;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.BodyTemperatureProvider;
import com.haephestus.immersiveHealth.capabilities.AilmentsProvider;
import com.haephestus.immersiveHealth.capabilities.BodyCompositionProvider;
import com.haephestus.immersiveHealth.capabilities.FatigueProvider;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.KinesisCapabilityProvider;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.MusculatureProvider;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.RespirationProvider;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.BodyVolumes;
import com.haephestus.immersiveHealth.sim.Starvation;

/**
 * The single place where capabilities are attached to a player and carried across
 * death.
 *
 * This used to be duplicated across KinesisEvents, ThirstEvents and
 * TemperatureEvents — three near-identical {@code onAttachCapabilities} and
 * {@code onPlayerClone} pairs. Adding a fourth capability meant writing a fourth
 * copy, and the copies had already drifted (each only copied the single value it
 * cared about, and the clone handlers each did their own revive/invalidate dance).
 * One class, one list, one lifecycle.
 *
 * IMPORTANT: a dying player is a genuinely different {@code Player} object, so
 * anything we want to survive death has to be copied here explicitly. Anything not
 * listed below silently resets to default on respawn.
 *
 * COROLLARY (the death-loop rule): a meter that spends region health on its own may
 * survive death only BELOW its own lethal threshold — and the drift toward that
 * threshold counts as part of the meter. The hemorrhage ladder
 * (BleedingEvents.shockSpend) and the starvation ladder
 * (NutritionEvents.applyStarvationDamage) both read a meter every tick and spend the
 * body's CHEST/HEAD region pools against it, and the region pools respawn full
 * (D-006 default). A copied meter at or past its threshold therefore re-kills the
 * fresh body on a fixed clock — 3-25 seconds for a Class II-IV water deficit,
 * ~2 minutes for terminal atrophy — and the respawn screen becomes a loop: the cause
 * of death survives the death that was supposed to clear it. The handlers below
 * clamp what they carry into the survivable band, and the persist-mode Injury
 * handler refuses to copy a spent vital region. The state still carries — a
 * dehydrated, starved, wounded body respawns dehydrated, starved and wounded — it
 * just cannot respawn already inside the band that is spending it.
 *
 * The clamp has to cover every route INTO the band, not just the value itself.
 * Two were found the hard way after the value-only clamps still looped:
 *
 * 1. OSMOLALITY. BodyVolumes.correctDilution runs every tick and sheds water
 *    (up to bodyDiuresisRatePerTick = 0.003 L/tick = 0.06 L/s) whenever solute
 *    < total — i.e. whenever osmolality < 1.0 — until total falls back to the
 *    solute store. A body that died over-diluted (plain water without solute)
 *    carries that hypotonic state across death; the kidney then spends the
 *    fresh body straight back through the hemorrhage classes — 41.5 -> 41.25 L
 *    in ~4 s, Class IV inside half a minute — no matter how much plain water
 *    the player drinks, because every sip deepens the dilution. A copied
 *    sub-1.0 osmolality is a lethal-band meter exactly like the deficit is, so
 *    the Thirst handler restores isotonic state on respawn (solute >= total).
 *    The salt economy is untouched: sodium still drains per tick and still has
 *    to be eaten back.
 *
 * 2. RUNWAY. Clamping atrophy below 0.6 is not enough if the body respawns
 *    TERMINAL (carb and fat stores empty): Starvation.tick then burns muscle
 *    at 5e-4/tick, so a clamp at 0.5 is back over the lethal line in 10
 *    seconds and the spend resumes on a ~2 minute clock. A terminal body gets
 *    a deeper clamp so "respawn salvageable" means a window to find food, not
 *    ten seconds of grace.
 *
 * NOTE on the ladder itself (FIXED elsewhere — kept here as the record of what the
 * clamps were teaming against): the shock ladder once keyed the hemorrhage classes on
 * TOTAL body water against the 5 L blood volume, so ordinary thirst walked an unwounded
 * body into silent Class II-IV shock and the only visible sign was the killing blow.
 * The ladder now reads the vascular compartment (Hemorrhage.stageForVascular), so the
 * thirst kill band no longer exists; the clamps below remain load-bearing for the OTHER
 * lethal-band meters — the renal spiral of route 1 ends in a vascular deficit (the one
 * hemorrhage signal), and the starvation runway of route 2 is unchanged. The Thirst
 * clamp also grants the fresh body a full vascular top-up, which is what keeps a copied
 * physical water deficit from being a shock deficit at respawn.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class CapabilityEvents {

    // Respawn clamps for the meters that kill on their own (see class javadoc).
    // 0.5 L missing on a 42 L body is a visible dryness, not a clinical deficit — the
    // shock ladder cannot fire off it because the handler below ALSO tops the vascular
    // space back to its 5 L setpoint before the fresh body ticks; this cap exists for the
    // thirst drive and the renal spiral (route 1), neither of which is hemorrhage.
    private static final double RESPAWN_MAX_WATER_DEFICIT_LITRES = 0.5;
    // Atrophy spends against Starvation.LETHAL_ATROPHY_THRESHOLD (0.6). 0.5 keeps the
    // wasted-muscle readout on the panel while staying strictly below the spend line
    // for a body that is NOT burning muscle.
    private static final double RESPAWN_MAX_ATROPHY = 0.5;
    // A TERMINAL body (carb and fat both spent, Starvation.phaseOf) burns muscle at
    // 5e-4/tick the moment it respawns, so even 0.5 crosses 0.6 again in 10 s. 0.25
    // buys ~35 s of climb before the spend line and ~2 min before the spend is
    // fatal — enough to reach food, which is what "salvageable" has to mean.
    private static final double RESPAWN_MAX_TERMINAL_ATROPHY = 0.25;
    // Persist mode keeps wounds, but a spent vital region (HEAD/CHEST at 0) is
    // Injury.isDead() from tick one. One HP is enough to arrive critical but
    // salvageable instead of born dead.
    private static final float RESPAWN_MIN_VITAL_HEALTH = 1.0f;

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (!(event.getObject() instanceof Player)) return;
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "kinesis"),
                new KinesisCapabilityProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "thirst"),
                new ThirstProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "body_temperature"),
                new BodyTemperatureProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "injury"),
                new InjuryProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "nutrition"),
                new NutritionProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "micronutrients"),
                new MicronutrientProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "ailments"),
                new AilmentsProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "musculature"),
                new MusculatureProvider());
        // Fatigue is attached like the rest but deliberately has NO clone handler:
        // it is transient session state (D-049 -- standing still must not clear it; a
        // respawn is a fresh session), so death and relog both reset it by construction.
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "fatigue"),
                new FatigueProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "respiration"),
                new RespirationProvider());
        event.addCapability(
                new ResourceLocation(ImmersiveHealth.MOD_ID, "body_composition"),
                new BodyCompositionProvider());
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (!event.isWasDeath()) return; // also fires on dimension change; only copy on death

        event.getOriginal().reviveCaps();
        // Named for what it is. This was `oldPlayer`, which is the opposite of the truth and
        // made every copy below read as though it were writing into the dead player.
        Player newPlayer = event.getEntity();

        event.getOriginal().getCapability(KinesisCapabilityProvider.STAMINA).ifPresent(oldStamina ->
                newPlayer.getCapability(KinesisCapabilityProvider.STAMINA).ifPresent(newStamina ->
                        newStamina.setStamina(oldStamina.getStamina())));

        event.getOriginal().getCapability(KinesisCapabilityProvider.ENDURANCE).ifPresent(oldEndurance ->
                newPlayer.getCapability(KinesisCapabilityProvider.ENDURANCE).ifPresent(newEndurance ->
                        newEndurance.setEndurance(oldEndurance.getEndurance())));

        // All compartments copy together via copyFrom. This line has been wrong twice: it once
        // copied only hydration, was fixed to copy both old pools, and now carries the three
        // (vascular/tissue/solute) as one unit — which is why copyFrom exists rather than a setter
        // per field. A partial copy would silently reset the rest on every respawn.
        //
        // What it must never carry is a deficit already inside the hemorrhage bands. The ladder
        // reads the vascular compartment against its 5 L setpoint (Hemorrhage.stageForVascular,
        // replacing the total-water keyed stageForTotal that priced ordinary thirst as blood
        // loss), and shockSpend spends CHEST and HEAD health every tick the deficit persists —
        // wounds or no wounds. Regions respawn full (D-006), so a copied Class II-IV deficit
        // re-kills the fresh body before the player can reach water. Clamp into the COMPENSATED
        // band: top the vascular space back to its setpoint first (resuscitation), spill
        // whatever is left into tissue, and add solute at the body's CURRENT osmolality so the
        // top-up is isotonic and correctDilution does not diurese it straight back out.
        // Hydration.tick's redistribute settles the compartment split over the next few ticks.
        //
        // THEN clamp the osmolality itself (see class javadoc, route 1). The isotonic top-up
        // above preserves a hypotonic state — if the body died over-diluted, osmolality < 1.0
        // survives the copy and correctDilution spends the fresh body back into the shock
        // classes at 0.06 L/s regardless of the water clamp, because every plain-water sip
        // deepens the dilution it is correcting. Restoring solute >= total is the respawn
        // equivalent of the body's own osmoregulation: the kidney stops shedding, and the
        // salt economy resumes untouched (sodiumDrainPerTick keeps pulling, salt must be
        // eaten back). No free refill of anything the ladder reads.
        event.getOriginal().getCapability(ThirstProvider.THIRST).ifPresent(oldThirst ->
                newPlayer.getCapability(ThirstProvider.THIRST).ifPresent(newThirst -> {
                    newThirst.copyFrom(oldThirst);
                    BodyVolumes.State water = newThirst.state();
                    double deficit = BodyVolumes.NOMINAL_TOTAL - water.total();
                    double vascular = water.vascular();
                    double tissue = water.tissue();
                    double solute = water.solute();
                    if (deficit > RESPAWN_MAX_WATER_DEFICIT_LITRES) {
                        double topUp = deficit - RESPAWN_MAX_WATER_DEFICIT_LITRES;
                        vascular = Math.min(BodyVolumes.VASCULAR_SETPOINT,
                                water.vascular() + topUp);
                        tissue = water.tissue() + (topUp - (vascular - water.vascular()));
                        solute = solute + BodyVolumes.osmolality(water) * topUp;
                    }
                    double total = vascular + tissue;
                    if (solute < total) {
                        solute = total;
                    }
                    newThirst.setState(new BodyVolumes.State(vascular, tissue, solute));
                }));

        event.getOriginal().getCapability(BodyTemperatureProvider.BODY_TEMPERATURE).ifPresent(oldTemp ->
                newPlayer.getCapability(BodyTemperatureProvider.BODY_TEMPERATURE).ifPresent(newTemp ->
                        newTemp.setTemperature(oldTemp.getTemperature())));

        // Nutrition carries across death, unlike Injury. It is a metabolic state, not a
        // wound: a body does not respawn with a full nutrient store. Letting it reset would
        // also make death a free refill of the exact resource that gates repair, so a
        // player out of protein and out of food could simply die and come back able to
        // heal — a D-008 dead end reachable by pressing the respawn button.
        //
        // The food-loss side of this is the obvious objection and it is the same shape as
        // thirst: dying drops your food, so you wake up at zero protein. Protein is
        // animals and crops, not a one-visit cache, so that is a bad twenty minutes rather
        // than a dead end. It has NOT been playtested — see decision D-024.
        //
        // But atrophy — the meter starvation spends — carries only below its lethal
        // threshold, AND below the climb (see class javadoc, route 2). Starvation.tick
        // returns a spend once atrophy >= 0.6 and applyStarvationDamage applies it to
        // EVERY region; recovery only runs while the body is NOT catabolising muscle
        // (drainCascading), so a body that wakes up at or past 0.6 — or that wakes up
        // TERMINAL with enough atrophy to cross 0.6 while climbing — dies again on a
        // fixed clock, forever: the starvation twin of the water loop above. Clamp to
        // just under the threshold, deeper for a terminal body so the clamp is a window
        // to find food rather than ten seconds of grace: the body still respawns
        // wasted, it just respawns salvageable.
        event.getOriginal().getCapability(NutritionProvider.NUTRITION).ifPresent(oldNutrition ->
                newPlayer.getCapability(NutritionProvider.NUTRITION).ifPresent(newNutrition -> {
                    newNutrition.copyFrom(oldNutrition);
                    double atrophyCap = Starvation.phaseOf(newNutrition) == Starvation.Phase.TERMINAL
                            ? RESPAWN_MAX_TERMINAL_ATROPHY
                            : RESPAWN_MAX_ATROPHY;
                    if (newNutrition.getAtrophy() > atrophyCap) {
                        newNutrition.setAtrophy(atrophyCap);
                    }
                }));

        // Micronutrients carry across death for the same reason (D-024): respawning full
        // would be a free refill of every deficiency, and a player can die of starvation, so
        // dying would be the cure.
        event.getOriginal().getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(oldMicro ->
                newPlayer.getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(newMicro ->
                        newMicro.copyFrom(oldMicro)));

        // Whether injuries carry across death is a config decision, not a hardcoded
        // one. Default false (D-006): a respawn heals every region, clears fractures
        // and closes wounds, so dying is a real reset. Set
        // `injuriesPersistOnDeath = true` for a permadeath-leaning mode where a
        // broken leg follows you through the respawn screen.
        //
        // Persist mode carries wounds, but not a body that is born dead: a copied vital
        // region at 0 is Injury.isDead() from tick one, so the first point of damage
        // anywhere resolves as lethal (DamageEvents sets amount to aggregateHealth + 1)
        // and persist mode loops on the respawn screen too. The config promises a broken
        // leg follows you through the respawn screen — not a corpse. Spent vitals come
        // back with one HP of life so the body arrives critical but salvageable.
        if (IHConfig.INJURIES_PERSIST_ON_DEATH.get()) {
            event.getOriginal().getCapability(InjuryProvider.INJURY).ifPresent(oldInjury ->
                    newPlayer.getCapability(InjuryProvider.INJURY).ifPresent(newInjury -> {
                        newInjury.copyFrom(oldInjury);
                        for (BodyRegion region : BodyRegion.values()) {
                            if (!region.isVital()) continue;
                            Injury.RegionState vital = newInjury.get(region);
                            if (vital.getHealth() <= 0.0f) {
                                vital.setHealth(RESPAWN_MIN_VITAL_HEALTH);
                            }
                        }
                    }));
        }

        // Disease is copied through a filter, not a config flag: each disease decides whether it
        // survives death (retainedOnDeath). Everything modelled so far says no, so a respawn is a
        // fresh body — matching the default injury behaviour — and this line copies nothing today.
        // It is here so a future chronic disease persists by flipping its own method rather than by
        // editing this handler.
        event.getOriginal().getCapability(AilmentsProvider.AILMENTS).ifPresent(oldAilments ->
                newPlayer.getCapability(AilmentsProvider.AILMENTS).ifPresent(newAilments ->
                        newAilments.copyFrom(oldAilments)));

        // Musculature is a life-story stat, not a session wound: training is earned over game-days
        // and must survive a respawn, otherwise death is a free reset of the one thing the player
        // has to invest real time in. Mirrors Nutrition/Micronutrients, not Injury.
        event.getOriginal().getCapability(MusculatureProvider.MUSCULATURE).ifPresent(oldMusculature ->
                newPlayer.getCapability(MusculatureProvider.MUSCULATURE).ifPresent(newMusculature ->
                        newMusculature.copyFrom(oldMusculature)));

        // Respiration is split, and copyFrom carries only the half death should keep. Acclimatization
        // is a life-story stat like musculature — the days an expedition spent earning it must not be
        // wiped by one bad fall, or the whole point of the climb is gone. Lung damage is a wound and
        // nitrogen is a session, so both stay behind in copyFrom's deliberately-partial body: you
        // respawn with adapted lungs but clean, un-loaded tissue and no bends.
        event.getOriginal().getCapability(RespirationProvider.RESPIRATION).ifPresent(oldRespiration ->
                newPlayer.getCapability(RespirationProvider.RESPIRATION).ifPresent(newRespiration ->
                        newRespiration.copyFrom(oldRespiration)));

        // Body composition is a life-story state like musculature: the shape a body earned over
        // game-days must not be wiped by a respawn, and dying should not be a free way to reset
        // to the well-fed baseline.
        event.getOriginal().getCapability(BodyCompositionProvider.BODY_COMPOSITION).ifPresent(oldComposition ->
                newPlayer.getCapability(BodyCompositionProvider.BODY_COMPOSITION).ifPresent(newComposition ->
                        newComposition.copyFrom(oldComposition)));

        event.getOriginal().invalidateCaps();
    }
}

