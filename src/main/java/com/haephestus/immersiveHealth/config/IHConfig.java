package com.haephestus.immersiveHealth.config;

import java.util.Arrays;
import java.util.List;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.sim.Bleeding;
import com.haephestus.immersiveHealth.sim.BoneStress;
import com.haephestus.immersiveHealth.sim.Hemorrhage;
import com.haephestus.immersiveHealth.sim.Starvation;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * The mod's configuration.
 *
 * HOW FORGE CONFIG WORKS (so you can extend it):
 *   1. Declare a static ForgeConfigSpec value for each option, built with a Builder.
 *   2. Builder.push("category") / .pop() groups options into TOML tables.
 *   3. .comment(...).define(...) / .defineInRange(...) creates one option.
 *   4. Build the SPEC once (static block).
 *   5. Register SPEC in the mod constructor (see ImmersiveHealth):
 *        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, IHConfig.SPEC);
 *   6. Read a live value anywhere with e.g. IHConfig.SPRINT_DRAIN.get().
 *
 * Forge writes/reads the file at:  <instance>/config/immersivehealth-common.toml
 * Values reload when that file changes, so always call .get() at the point of use
 * (don't cache into a `static final`).
 *
 * To add an option: copy a line into the right push/pop block. To make a whole new
 * system configurable (e.g. combat/parkour costs, still constants in their event
 * classes), add a push("combat") block here and swap those constants for .get().
 */
public final class IHConfig {

    public static final ForgeConfigSpec SPEC;

    // ---- systems: master on/off switches ----
    public static final ForgeConfigSpec.BooleanValue ENABLE_STAMINA;
    public static final ForgeConfigSpec.BooleanValue ENABLE_ENDURANCE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_MUSCULATURE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_HYDRATION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_BODY_TEMP;
    public static final ForgeConfigSpec.BooleanValue ENABLE_INJURIES;
    public static final ForgeConfigSpec.BooleanValue ENABLE_INTERNAL_BLEEDING;
    public static final ForgeConfigSpec.BooleanValue INJURIES_PERSIST_ON_DEATH;
    public static final ForgeConfigSpec.BooleanValue ENABLE_NUTRITION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_DISEASES;
    public static final ForgeConfigSpec.BooleanValue ALLOW_DAYTIME_SLEEP;
    public static final ForgeConfigSpec.IntValue SLEEP_THRESHOLD_TICKS;
    public static final ForgeConfigSpec.DoubleValue SLEEP_WAKE_ENDURANCE_BONUS;
    public static final ForgeConfigSpec.DoubleValue SLEEP_HEAL_HP_PER_REGION;

    // --- tooltips (presentation only; the values themselves live in the datapack) ---
    public static final ForgeConfigSpec.BooleanValue SHOW_NUTRITION_TOOLTIPS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_MACROS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_MICROS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_UNANALYSED;
    public static final ForgeConfigSpec.BooleanValue ENABLE_TRAUMA;

    // ---- contamination / storage ----
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> SAFE_MEDICAL_CONTAINERS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_ATMOSPHERE;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<String>> DAMAGE_TYPE_WOUND_OVERRIDES;
    public static final ForgeConfigSpec.DoubleValue ZOMBIFICATION_INCUBATION_DAYS;
    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> ZOMBIFICATION_PATHOGENS;

    // ---- kinesis: movement stamina costs ----
    public static final ForgeConfigSpec.DoubleValue SPRINT_DRAIN;
    public static final ForgeConfigSpec.DoubleValue WALK_BASE_COST;
    public static final ForgeConfigSpec.DoubleValue WALK_REGEN;
    public static final ForgeConfigSpec.DoubleValue JUMP_COST;
    public static final ForgeConfigSpec.DoubleValue STAMINA_REGEN;
    /** Stamina recovered per tick from water (scaled by hydration fraction). Additive, not a gate. */
    public static final ForgeConfigSpec.DoubleValue STAMINA_WATER_REGEN;
    /** Stamina recovered per tick from glucose (scaled by carbohydrate fraction). Additive, not a gate. */
    public static final ForgeConfigSpec.DoubleValue STAMINA_GLUCOSE_REGEN;

    // ---- kinesis: accumulated condition (breath debt + fatigue) ----
    public static final ForgeConfigSpec.BooleanValue ENABLE_FATIGUE;
    public static final ForgeConfigSpec.DoubleValue BREATH_GAIN;
    public static final ForgeConfigSpec.DoubleValue BREATH_RECOVER;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_GAIN;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_REST_RECOVER_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_SLEEP_RECOVER_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_DEHYDRATION_GAIN_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue FATIGUE_DRAIN_GAIN;

    // ---- kinesis: endurance (deep reserve) ----
    public static final ForgeConfigSpec.IntValue REST_DELAY_TICKS;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_SLEEP_REGEN;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_REST_REGEN;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_EAT_BONUS;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_FULL_STAMINA_TRICKLE;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_SPILL_RATIO;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_WALK_RECOVERY_FACTOR;

    // ---- physical development (musculature) ----
    /** Endurance duration at conditioning 0, in seconds. */
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_UNFIT_SECONDS;
    /** Endurance duration at conditioning 1, in seconds. */
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_ELITE_SECONDS;
    /** Absolute endurance-duration ceiling; fitness never passes this. */
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_MAX_SECONDS;
    /** Conditioning gained per tick of sustained sub-maximal work (per exercised group). */
    public static final ForgeConfigSpec.DoubleValue MUSCULATURE_CONDITIONING_GAIN_PER_TICK;
    /** Conditioning lost per tick of disuse, per group. */
    public static final ForgeConfigSpec.DoubleValue MUSCULATURE_CONDITIONING_DECAY_PER_TICK;
    /** Arm strength gained per landed melee hit. */
    public static final ForgeConfigSpec.DoubleValue MUSCULATURE_STRENGTH_GAIN_PER_HIT;
    /** Outgoing melee damage bonus at full arm strength, as a fraction (0.5 = +50%). */
    public static final ForgeConfigSpec.DoubleValue MUSCULATURE_DAMAGE_BONUS;
    /** Absorption capacity for a body that has trained nothing. */
    public static final ForgeConfigSpec.DoubleValue ABSORPTION_CAPACITY_BASE;
    /** Absorption capacity added at full regional toughness. */
    public static final ForgeConfigSpec.DoubleValue ABSORPTION_CAPACITY_PER_TOUGHNESS;
    /** Hard absorption ceiling; deliberately independent of the per-toughness rate. */
    public static final ForgeConfigSpec.DoubleValue ABSORPTION_CAPACITY_CAP;
    /** Absorption pool restored per second. */
    public static final ForgeConfigSpec.DoubleValue ABSORPTION_REGEN_PER_SECOND;
    /** Master switch for age gating; off means a body reads as being at its peak, always. */
    public static final ForgeConfigSpec.BooleanValue ENABLE_AGE;
    /** The body's age in years. Config-driven, static, no in-game aging. */
    public static final ForgeConfigSpec.IntValue AGE_YEARS;

    // ---- thirst / hydration ----
    public static final ForgeConfigSpec.DoubleValue HYDRATION_BASE_DRAIN;
    public static final ForgeConfigSpec.DoubleValue HYDRATION_SHIFT_RATE;
    public static final ForgeConfigSpec.DoubleValue HYDRATION_DIURESIS_RATE;
    public static final ForgeConfigSpec.DoubleValue OPEN_WATER_HYDRATION;
    public static final ForgeConfigSpec.DoubleValue GUT_ABSORPTION_LITRES_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue SYMPTOM_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue CONFUSION_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue MICRONUTRIENT_SYMPTOM_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue MACRO_ABSORPTION_DRAG;

    // ---- disease ----
    public static final ForgeConfigSpec.DoubleValue DISEASE_SYMPTOM_STRENGTH;
    public static final ForgeConfigSpec.BooleanValue SHOW_SYMPTOM_HUD_SURVIVAL;
    public static final ForgeConfigSpec.BooleanValue SHOW_SYMPTOM_HUD_CREATIVE;

    // ---- atmosphere (thin air at altitude, toxic gas at depth, decompression sickness) ----
    public static final ForgeConfigSpec.DoubleValue ATMOSPHERE_SYMPTOM_STRENGTH;
    public static final ForgeConfigSpec.IntValue HYPOXIA_SLOWNESS_MAX_AMPLIFIER;
    public static final ForgeConfigSpec.IntValue HYPOXIA_MINING_FATIGUE_MAX_AMPLIFIER;
    public static final ForgeConfigSpec.DoubleValue TOXIC_LUNG_DAMAGE_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue LUNG_RECOVERY_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue LUNG_UNHEALTHY_THRESHOLD;
    public static final ForgeConfigSpec.DoubleValue ACCLIMATIZE_DAYS_HEALTHY;
    public static final ForgeConfigSpec.DoubleValue ACCLIMATIZE_DAYS_UNHEALTHY;
    public static final ForgeConfigSpec.DoubleValue ACCLIMATIZATION_DECAY_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue NITROGEN_GAIN_PER_BLOCK_TICK;
    public static final ForgeConfigSpec.DoubleValue NITROGEN_DECAY_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue DCS_ASCENT_THRESHOLD_BLOCKS_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue DCS_NITROGEN_THRESHOLD;
    public static final ForgeConfigSpec.IntValue DCS_DURATION_TICKS;
    public static final ForgeConfigSpec.DoubleValue DCS_DAMAGE_PER_SECOND;
    public static final ForgeConfigSpec.DoubleValue POLLUTION_TOXICITY_SCALE;

    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DRINK_ITEMS;
    public static final ForgeConfigSpec.DoubleValue DIRTY_WATER_SICKNESS_CHANCE;
    public static final ForgeConfigSpec.DoubleValue OPEN_WATER_SICKNESS_CHANCE;
    public static final ForgeConfigSpec.BooleanValue SHOW_THIRST_HUD;
    public static final ForgeConfigSpec.BooleanValue SHOW_HEALTH_BAR;
    public static final ForgeConfigSpec.BooleanValue SHOW_HUNGER_BAR;
    public static final ForgeConfigSpec.BooleanValue SHOW_EXPERIENCE_HUD;

    // ---- injury / wound care ----
    public static final ForgeConfigSpec.DoubleValue INJURY_SYMPTOM_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue BLEED_RATE_LITRES_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue NATURAL_CLOT_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue TOURNIQUET_DAMAGE_PER_SECOND;
    public static final ForgeConfigSpec.BooleanValue HEMORRHAGE_MORTALITY;
    public static final ForgeConfigSpec.DoubleValue HEMORRHAGE_CLASS_II_DAMAGE_PER_SECOND;
    public static final ForgeConfigSpec.DoubleValue HEMORRHAGE_CLASS_III_DAMAGE_PER_SECOND;
    public static final ForgeConfigSpec.DoubleValue HEMORRHAGE_CLASS_IV_DAMAGE_PER_SECOND;
    public static final ForgeConfigSpec.DoubleValue BONE_STRESS_CRACK_CHANCE;
    public static final ForgeConfigSpec.DoubleValue BONE_STRESS_COMPOUND_CHANCE;
    public static final ForgeConfigSpec.DoubleValue FRACTURE_PROGRESS_PER_PASS;
    public static final ForgeConfigSpec.DoubleValue FRACTURE_CALCIUM_PER_PROGRESS;
    public static final ForgeConfigSpec.DoubleValue FRACTURE_VITAMIN_D_PER_PROGRESS;
    public static final ForgeConfigSpec.DoubleValue FRACTURE_SPEED_PENALTY;
    public static final ForgeConfigSpec.DoubleValue FRACTURE_SPEED_PENALTY_SPLINTED;

    // ---- nutrition ----
    public static final ForgeConfigSpec.DoubleValue MAX_PROTEIN;
    public static final ForgeConfigSpec.DoubleValue MAX_CARBOHYDRATE;
    public static final ForgeConfigSpec.DoubleValue MAX_FAT;
    public static final ForgeConfigSpec.DoubleValue PROTEIN_DRAIN;
    public static final ForgeConfigSpec.DoubleValue CARBOHYDRATE_DRAIN;
    public static final ForgeConfigSpec.DoubleValue FAT_DRAIN;
    public static final ForgeConfigSpec.IntValue HEAL_INTERVAL_TICKS;
    public static final ForgeConfigSpec.DoubleValue HEAL_HP_PER_PASS;
    public static final ForgeConfigSpec.DoubleValue PROTEIN_PER_HP;
    public static final ForgeConfigSpec.DoubleValue ATROPHY_RECOVERY_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue LETHAL_DAMAGE_PER_TICK;
    public static final ForgeConfigSpec.DoubleValue MAX_IRON;
    public static final ForgeConfigSpec.DoubleValue MAX_FOLATE;
    public static final ForgeConfigSpec.DoubleValue MAX_B12;
    public static final ForgeConfigSpec.DoubleValue MAX_THIAMIN;
    public static final ForgeConfigSpec.DoubleValue MAX_VITAMIN_C;
    public static final ForgeConfigSpec.DoubleValue MAX_VITAMIN_A;
    public static final ForgeConfigSpec.DoubleValue MAX_VITAMIN_D;
    public static final ForgeConfigSpec.DoubleValue MAX_VITAMIN_E;
    public static final ForgeConfigSpec.DoubleValue MAX_MAGNESIUM;
    public static final ForgeConfigSpec.DoubleValue MAX_POTASSIUM;
    public static final ForgeConfigSpec.DoubleValue MAX_CALCIUM;
    public static final ForgeConfigSpec.DoubleValue MAX_PHOSPHORUS;
    public static final ForgeConfigSpec.DoubleValue MAX_ZINC;
    public static final ForgeConfigSpec.DoubleValue MAX_IODINE;
    public static final ForgeConfigSpec.DoubleValue MAX_SODIUM;
    public static final ForgeConfigSpec.DoubleValue FIBRE_TARGET_GRAMS;
    public static final ForgeConfigSpec.DoubleValue IRON_DRAIN;
    public static final ForgeConfigSpec.DoubleValue FOLATE_DRAIN;
    public static final ForgeConfigSpec.DoubleValue B12_DRAIN;
    public static final ForgeConfigSpec.DoubleValue THIAMIN_DRAIN;
    public static final ForgeConfigSpec.DoubleValue VITAMIN_C_DRAIN;
    public static final ForgeConfigSpec.DoubleValue VITAMIN_A_DRAIN;
    public static final ForgeConfigSpec.DoubleValue VITAMIN_D_DRAIN;
    public static final ForgeConfigSpec.DoubleValue VITAMIN_D_SUNLIGHT;
    public static final ForgeConfigSpec.DoubleValue VITAMIN_E_DRAIN;
    public static final ForgeConfigSpec.DoubleValue MAGNESIUM_DRAIN;
    public static final ForgeConfigSpec.DoubleValue POTASSIUM_DRAIN;
    public static final ForgeConfigSpec.DoubleValue CALCIUM_DRAIN;
    public static final ForgeConfigSpec.DoubleValue PHOSPHORUS_DRAIN;
    public static final ForgeConfigSpec.DoubleValue ZINC_DRAIN;
    public static final ForgeConfigSpec.DoubleValue IODINE_DRAIN;
    public static final ForgeConfigSpec.DoubleValue SODIUM_DRAIN;
    /** Fraction of the sodium store above which intake is harmful rather than healthy (D-031). */
    public static final ForgeConfigSpec.DoubleValue SODIUM_TOXICITY_CEILING;

    static {
        ForgeConfigSpec.Builder b = new ForgeConfigSpec.Builder();

        b.comment("Turn individual physiology systems on/off. Disabled systems do nothing",
                        "and stop applying their effects (their bar just sits idle).")
                .push("systems");
        ENABLE_STAMINA = b.comment("Stamina (movement/combat/parkour drain).")
                .define("enableStamina", true);
        ENABLE_ENDURANCE = b.comment("Endurance deep-reserve (drains after stamina, refills via rest).",
                        "If false, stamina is used alone with no reserve.")
                .define("enableEndurance", true);
        ENABLE_MUSCULATURE = b.comment("Physical development: per-group conditioning and strength that train",
                        "with use and decay with disuse. Conditioning raises endurance capacity and the",
                        "jog speed ceiling; strength feeds melee damage. While false, musculature neither",
                        "trains nor is read — endurance behaves as if conditioning were at its unfit floor.",
                        "See features/energy-and-fatigue in the Steward vault.")
                .define("enableMusculature", true);
        ENABLE_HYDRATION = b.comment("Thirst / hydration.")
                .define("enableHydration", true);
        ENABLE_BODY_TEMP = b.comment("Body temperature & fever effects.")
                .define("enableBodyTemperature", true);
        ENABLE_INJURIES = b.comment("Regional body health: per-region hit points, fractures and wounds.",
                        "While this is false the Injury capability still exists and persists, but nothing",
                        "writes to it — the damage pipeline is inert and vanilla health is left alone.")
                .define("enableInjuries", true);
        ENABLE_INTERNAL_BLEEDING = b.comment("Whether an internal bleed drains, presents and floors clotting.",
                        "This is the bleed that has no opening: the inward part of a BLUNT wound (shovels,",
                        "explosions, mob attacks, anvils) and any INTERNAL wound (a spontaneous bleed from",
                        "an overdose of blood thinners) — anything bleeding where you cannot see it.",
                        "External bleeding from cuts and punctures is unaffected, and is",
                        "governed by bleedRateLitresPerTick and injurySymptomStrength instead.",
                        "",
                        "true (default) = the mechanics as designed: the drain runs, the haemorrhagic",
                        "syndrome escalates, and a clotting agent only slows an internal bleed to a floor",
                        "(it cannot close it; CLOTTING_INTERNAL_FLOOR).",
                        "",
                        "false = an internal bleed contributes NOTHING. No volume is lost, no symptom",
                        "fires (the HUD's pain icon stays dark), and a clotting agent closes the bleed",
                        "outright like any external one. A region bleeding purely internally behaves as",
                        "if it were not bleeding; a region with an open wound keeps bleeding as before.",
                        "Nothing about the stored state is rewritten — the body keeps whatever bleed",
                        "figure it had when it was switched off, and it resumes with it when switched",
                        "back on. That is the injuriesPersistOnDeath convention: the config gates",
                        "behaviour, it never edits a save.",
                        "",
                        "Off is the honest setting for 'internal bleeding feels like a coin flip you are",
                        "punished for' — it does not nerf external wound play at all.")
                .define("enableInternalBleeding", true);
        INJURIES_PERSIST_ON_DEATH = b.comment("Whether fractures and wounds survive death.",
                        "false (default) = a respawn heals every region, clears fractures and closes wounds,",
                        "                         so dying is a real reset.",
                        "true            = injuries carry to the respawned body. A broken leg follows you",
                        "                         through the respawn screen until it heals out.")
                .define("injuriesPersistOnDeath", false);
        ENABLE_NUTRITION = b.comment("Nutrition & real healing: macronutrient pools, time-based healing",
                    "gated on protein intake, drains over time, replaced or supplemented vanilla food values.")
                .define("enableNutrition", true);
        ENABLE_DISEASES = b.comment("The disease model: seeded infections from wounds and other exposures,",
                    "case progression, treatment and the symptoms they present. Off stops exposure",
                    "seeding, case progression and seeded-disease symptom effects. The nutritional",
                    "deficiency syndromes are gated by enableNutrition instead (they are that system's",
                    "readout), so the two can be toggled independently.")
                .define("enableDiseases", true);
        ALLOW_DAYTIME_SLEEP = b.comment("Allow sleeping in a bed at any time of day (naps).",
                        "Vanilla only permits sleep at night or during a thunderstorm. While this is",
                        "true the time check is bypassed, so a player can lie down whenever they like.",
                        "The same endurance recovery applies as night sleep; use it to rest between",
                        "expeditions when no night is available. Off restores the vanilla night gate.")
                .define("allowDaytimeSleep", true);
        SLEEP_THRESHOLD_TICKS = b.comment("Minimum actual ticks asleep for a sleep to count as a",
                        "FULL night (threshold recovery, 20 = 1s). A sleep that ends below this — a",
                        "nap, or hopping out of bed mid-night — gets only the per-tick accrual: no",
                        "fatigue reset, no wake bonus. Going to bed at night and completing it counts",
                        "regardless of this number, because the wake-immediately flag is false when",
                        "the night finishes (this is how vanilla's instant night-skip still counts).",
                        "Better Days long nights accrue actual ticks and cross the threshold on their",
                        "own.")
                .defineInRange("sleepThresholdTicks", 6000, 1, 24000 * 8);
        SLEEP_WAKE_ENDURANCE_BONUS = b.comment("Endurance units granted on waking from a full",
                        "night of sleep, on top of the per-tick accrual. Vanilla's instant night-skip",
                        "gives almost no accrual ticks, so this bonus is what a vanilla night is",
                        "actually worth; Better Days nights earn most of their value per-tick instead.",
                        "Small next to the regen rates: it is a completion payment, not the main source.")
                .defineInRange("sleepWakeEnduranceBonus", 10.0, 0.0, 1000.0);
        SLEEP_HEAL_HP_PER_REGION = b.comment("HP restored per damaged region, once, when a full",
                        "night of sleep completes. This is the overnight compression the wounds need:",
                        "a skipped night runs no player ticks, so nothing else would advance, while",
                        "the same night in bed awake would earn rate x ~600 s of passive repair.",
                        "The default (3.0) is exactly that — 0.005 HP/s of healHpPerPass over a",
                        "vanilla night — so sleeping is legitimate time passing, not a free second",
                        "medicine system. Still a real repair pass: it spends protein the same way",
                        "the awake passes do, is bounded by the recoverable deficit, and clears",
                        "wounds only where it fills. Bone repair does not run here (its union is",
                        "already a multi-day clock); this is flesh only. 0 disables.",
                        "Naps (below sleepThresholdTicks, no completed night) get nothing, matching",
                        "the fatigue trajectory: only a full night compresses days.")
                .defineInRange("sleepHealHpPerRegion", 3.0, 0.0, 1000.0);
        ENABLE_TRAUMA = b.comment("Psychological trauma: accumulates on death, decays while you live well.",
                        "See features/psychological-trauma in the Steward vault for the full model.")
                .define("enableTrauma", true);
        ENABLE_ATMOSPHERE = b.comment("Atmosphere: the body's response to thin air at altitude and toxic gas",
                        "at depth. Reads the air column ImmersiveCore publishes and the mask/tank",
                        "protection ImmersiveGear publishes (both optional — with neither installed",
                        "the column still reads, the body just has no apparatus to help it). While",
                        "false the Respiration capability still exists and persists, but nothing",
                        "writes to it and no hypoxia, lung damage or decompression effects apply.",
                        "See features/atmosphere-and-acclimatization in the Steward vault.")
                .define("enableAtmosphere", true);
        b.pop();

        b.comment("Damage routing: which wound a given damage source leaves behind.",
                        "Normally classified automatically by attacking item class, then damage",
                        "type tag, then damage message id. The map below OVERRIDES all of that",
                        "for the named damage types, e.g.")
                .push("damageRouting");
        // NOTE: stored as a list of "damageId=WOUND" strings, NOT a Map.
        //
        // ForgeConfigSpec on 1.20.1 cannot round-trip a Map value. Correcting the spec
        // puts the raw HashMap straight into the TOML document, and nightconfig's
        // TomlWriter has no converter for a bare HashMap, so the game dies at config
        // load with "Unsupported value type: class java.util.HashMap". Its `correct()`
        // only creates sub-configs for `Config` instances, never for Maps, so there is
        // no map type that works here. A list of strings round-trips fine.
        //
        // Format: damageTypeId=WOUND, one per entry. Unparseable lines are ignored with
        // a warning rather than failing the load.
        DAMAGE_TYPE_WOUND_OVERRIDES = b.comment("Damage message id -> wound type, as \"id=WOUND\" lines.",
                        "Example: tacz:bullet=PUNCTURE",
                        "Valid wounds: CUT, PUNCTURE, BLUNT, BURN, SPRAIN, INTERNAL, NONE",
                        "NONE means the damage costs health but leaves no lasting injury.",
                        "This OVERRIDES automatic classification entirely for that damage type.")
                .define("damageTypeWoundOverrides", List.of());
        b.pop();

        b.comment("Kinesis: stamina & endurance").push("kinesis");

        SPRINT_DRAIN = b.comment("Stamina drained per tick while sprinting.",
                        "At the default a full 100-unit pool lasts about 20 s of continuous",
                        "sprint (before fatigue scaling; a fully fatigued body drains up to",
                        "2.5x, so about 8 s). Lower it to make sprint a longer gait, raise it",
                        "to make the aerobic reserve the only way to keep moving.")
                .defineInRange("sprintDrainPerTick", 0.16, 0.0, 1000.0);
        WALK_BASE_COST = b.comment("Stamina drained per tick while walking, BEFORE fatigue scaling.",
                        "This is only half the walk rate -- walking is computed as a NET of",
                        "this cost minus walkRegenPerTick. See that option for the other half.",
                        "Should sit BELOW walkRegenPerTick, so a fresh, un-winded walk is",
                        "NET-POSITIVE. Walking is a recovery gait, not an exertion; it only",
                        "becomes a cost when accumulated fatigue raises this above the regen.")
                .defineInRange("walkBaseCostPerTick", 0.002, 0.0, 1000.0);
        WALK_REGEN = b.comment("Stamina recovered per tick while walking, BEFORE breath/fatigue",
                        "suppression. Suppressed by breath debt (winded walkers can't recover)",
                        "and by fatigue (exhausted walkers recover less). When suppressed enough",
                        "that this drops below walkBaseCostPerTick, the walk goes net-negative.",
                        "The two are independent so you can make walking a strong recovery",
                        "for a fresh body and a net drain for a tired one without a threshold.",
                        "At the default the net walk rate for a fresh body is +0.008/tick",
                        "(0.012 regen - 0.004 cost), so a walk refills an empty pool in about",
                        "10 minutes of continuous walking, before fatigue suppression.")
                .defineInRange("walkRegenPerTick", 0.1, 0.0, 1000.0);
        JUMP_COST = b.comment("Stamina spent per jump")
                .defineInRange("jumpCost", 1.0, 0.0, 1000.0);
        STAMINA_REGEN = b.comment("Stamina recovered per tick while standing still, before",
                        "breath/fatigue suppression.")
                .defineInRange("staminaRegenPerTick", 0.25, 0.0, 1000.0);
        STAMINA_WATER_REGEN = b.comment("Stamina recovered per tick while resting, scaled by the",
                        "hydration fraction. Additive with staminaRegenPerTick and",
                        "staminaGlucoseRegenPerTick -- water is not a gate, it is one input.")
                .defineInRange("staminaWaterRegenPerTick", 0.05, 0.0, 1000.0);
        STAMINA_GLUCOSE_REGEN = b.comment("Stamina recovered per tick while resting, scaled by the",
                        "carbohydrate fraction. Additive with staminaRegenPerTick and",
                        "staminaWaterRegenPerTick -- glucose is not a gate, it is one input.")
                .defineInRange("staminaGlucoseRegenPerTick", 0.05, 0.0, 1000.0);

        b.comment("Accumulated condition. Two buckets with very different timescales:",
                        "",
                        "breathDebt is FAST (seconds) acute oxygen debt. It suppresses REGEN (a",
                        "winded body can't recover at full rate), decays constantly, and never",
                        "adds drain. Walking is still the recovery gait.",
                        "",
                        "fatigue is SLOW (minutes-to-a-day) and CENTRAL (D-049): body-wide, owned",
                        "by its own capability, feeding drain penalty and regen suppression. It",
                        "rises with sustained exertion and with dehydration, does NOT clear by",
                        "standing still, and only sleeps clear it fast. The old per-tick",
                        "fatigueRecoverPerTick knob is gone; rest/sleep rates are below.",
                        "",
                        "Transient session state, not persisted to NBT.")
                .push("condition");
        ENABLE_FATIGUE = b.comment("Master switch for the central fatigue system. Off, fatigue",
                        "stays at zero regardless of exertion and the debuff reads zero.")
                .define("enableFatigue", true);
        BREATH_GAIN = b.comment("Breath debt added per tick at sprint intensity. Walking counts",
                        "as 0.15 of sprint intensity, so walking adds almost nothing to breath.",
                        "At the default a continuous sprint fills the bucket in ~10 s.")
                .defineInRange("breathGainPerTick", 0.005, 0.0, 1.0);
        BREATH_RECOVER = b.comment("Breath debt decayed per tick, always applied (whether",
                        "idle, walking or sprinting). At the default a fully winded body clears",
                        "in ~15 s of any non-sprinting activity.")
                .defineInRange("breathRecoverPerTick", 0.0033, 0.0, 1.0);
        FATIGUE_GAIN = b.comment("Fatigue added per tick at sprint intensity (0..100 scale).",
                        "Walking counts as 0.15 of sprint intensity, so at the default a",
                        "continuous walk reaches full fatigue in ~18 min and a full sprint in",
                        "~2.7 min. Together with fatigueDrainGain this knob is 'how long is",
                        "a long walk'.")
                .defineInRange("fatigueGainPerTick", 0.015, 0.0, 1.0);
        FATIGUE_REST_RECOVER_PER_TICK = b.comment("Fatigue lost per tick while resting but NOT",
                        "sleeping. Deliberately tiny: D-049 says standing still does not clear",
                        "fatigue, so an afk player gets almost nothing. At the default a fully",
                        "fatigued player needs ~2.7 h of pure idling to clear -- it is",
                        "technically rest, practically not a cheat.")
                .defineInRange("fatigueRestRecoverPerTick", 0.0005, 0.0, 1.0);
        FATIGUE_SLEEP_RECOVER_PER_TICK = b.comment("Fatigue lost per tick while actually",
                        "sleeping. Sleep is the real reset: at the default one full vanilla",
                        "night of sleep clears the bucket, and a Better Days night has margin",
                        "to spare. The Better Days-aware 'did you actually sleep enough'",
                        "threshold is a later item; this is the recovery rate once sleeping.")
                .defineInRange("fatigueSleepRecoverPerTick", 0.02, 0.0, 1.0);
        FATIGUE_DEHYDRATION_GAIN_PER_TICK = b.comment("Fatigue added per tick scaled by",
                        "(1 - hydrationFraction). A completely dehydrated body gains this much",
                        "fatigue even standing still -- dehydration tires you whether or not",
                        "you move. At the default, total dehydration pushes a fresh body to",
                        "full fatigue in ~42 min.")
                .defineInRange("fatigueDehydrationGainPerTick", 0.002, 0.0, 1.0);
        FATIGUE_DRAIN_GAIN = b.comment("How much fatigue multiplies DRAIN. fatigue = 1 =>",
                        "all movement costs (1 + fatigueDrainGain)x. This is the knob that",
                        "decides how punishing a long walk is: raise it and the walk goes",
                        "net-negative sooner.")
                .defineInRange("fatigueDrainGain", 1.5, 0.0, 100.0);
        b.pop(); // condition

        b.comment("Endurance is a DEEP RESERVE. It recovers via sleep, eating and rest",
                        "(no strenuous activity for restDelayTicks), plus a slow passive",
                        "trickle whenever stamina is full. WALKING also recovers the reserve,",
                        "at enduranceWalkRecoveryFactor of the resting rate: an easy walk",
                        "promotes circulation, so it is active recovery rather than a block.",
                        "All of it scales with fitness.")
                .push("endurance");
        REST_DELAY_TICKS = b.comment("Ticks of no strenuous activity before rest/sleep/eat recovery kicks in (20 = 1s).",
                        "Sprinting, jumping and combat reset this timer; walking does NOT, so a",
                        "long easy walk lets the timer expire and the reserve starts rebuilding",
                        "in motion.")
                .defineInRange("restDelayTicks", 100, 0, 100000);
        ENDURANCE_SLEEP_REGEN = b.comment("Endurance/tick while sleeping (x sleep quality)")
                .defineInRange("sleepRegenPerTick", 0.5, 0.0, 1000.0);
        ENDURANCE_REST_REGEN = b.comment("Endurance/tick while resting (still, awake)")
                .defineInRange("restRegenPerTick", 0.05, 0.0, 1000.0);
        ENDURANCE_EAT_BONUS = b.comment("Extra endurance/tick while digesting food (saturation > 0)")
                .defineInRange("eatRegenBonusPerTick", 0.1, 0.0, 1000.0);
        ENDURANCE_FULL_STAMINA_TRICKLE = b.comment("Passive endurance/tick whenever stamina is full (slow trickle)")
                .defineInRange("fullStaminaTricklePerTick", 0.02, 0.0, 1000.0);
        ENDURANCE_SPILL_RATIO = b.comment("Fraction of stamina overflow paid out of endurance.",
                        "1.0 makes endurance just 'stamina bar #2' -- it empties at the same rate",
                        "as stamina once stamina hits 0. Endurance is physiologically a much",
                        "larger reserve, so 0.3-0.5 makes that real: when stamina is empty,",
                        "endurance covers only a fraction of the shortfall per tick.")
                .defineInRange("enduranceSpillRatio", 0.4, 0.0, 1.0);
        ENDURANCE_WALK_RECOVERY_FACTOR = b.comment("Fraction of the resting endurance-recovery rate that a WALKING",
                        "player still receives. Walking is ACTIVE recovery: an easy walk promotes",
                        "circulation and metabolite clearance, so it should not block the deep",
                        "reserve from rebuilding -- but it is less restful than standing still, so",
                        "it rebuilds slower.",
                        "",
                        "1.0 makes walking indistinguishable from standing still for endurance;",
                        "0.0 makes walking block recovery entirely (the old behaviour, when the",
                        "recovery block was inside the standing-still branch only).",
                        "",
                        "Scales the rest / sleep / eat rate only. The passive full-stamina trickle",
                        "is NOT scaled: it is a floor that applies whenever stamina has reached",
                        "its ceiling, regardless of what the body is doing.")
                .defineInRange("enduranceWalkRecoveryFactor", 0.5, 0.0, 1.0);
        ENDURANCE_UNFIT_SECONDS = b.comment("Endurance duration (continuous jog) at conditioning 0, in seconds.",
                        "600 = 10 minutes. Fitness ramps the duration toward eliteSeconds; the two",
                        "endpoints are the whole 'how long can this body run' curve.")
                .defineInRange("unfitSeconds", 600.0, 1.0, 1_000_000.0);
        ENDURANCE_ELITE_SECONDS = b.comment("Endurance duration at conditioning 1, in seconds.",
                        "1440 = one Better Days day (24 min), the realistic 'elite' ceiling for this",
                        "mod. This is NOT a real 24 hours — that is unplayable — but it is many times",
                        "the unfit value, which is what training buys.")
                .defineInRange("eliteSeconds", 1440.0, 1.0, 1_000_000.0);
        ENDURANCE_MAX_SECONDS = b.comment("Absolute endurance-duration ceiling, in seconds. No amount of",
                        "training passes this; glycogen depletion, joint/tendon stress and mental",
                        "fatigue limit a run regardless of fitness. Fitness moves the body between",
                        "unfitSeconds and eliteSeconds and is clamped here.")
                .defineInRange("maxSeconds", 1440.0, 1.0, 1_000_000.0);
        b.pop(); // endurance

        b.pop(); // kinesis

        b.comment("Physical development: musculature trains with use and decays with disuse.",
                        "Conditioning is raised by sustained sub-maximal work (jogging exercises CHEST",
                        "and LEGS); it raises endurance duration and the aerobic (jog) speed ceiling.",
                        "Strength feeds melee damage. Rates are per-tick and deliberately tiny --",
                        "growth is a game-days timescale, not a session.")
                .push("physicalDevelopment");
        MUSCULATURE_CONDITIONING_GAIN_PER_TICK = b.comment("Conditioning gained per tick, per exercised group.",
                        "Per-tick, so the number is small. At the default, sustained jogging raises",
                        "running conditioning to 1.0 over roughly a day of continuous running.")
                .defineInRange("conditioningGainPerTick", 0.0007, 0.0, 1.0);
        MUSCULATURE_CONDITIONING_DECAY_PER_TICK = b.comment("Conditioning lost per tick of disuse, per group.",
                        "Should be far below the gain rate: adaptation is slow to earn and slow to",
                        "lose, so a fit body stays fit across a short idle stretch.")
                .defineInRange("conditioningDecayPerTick", 0.00002, 0.0, 1.0);
        MUSCULATURE_STRENGTH_GAIN_PER_HIT = b.comment("Arm strength gained per landed melee hit.",
                        "Strength feeds melee damage; it is earned in combat, not by jogging.")
                .defineInRange("strengthGainPerHit", 0.01, 0.0, 1.0);
        MUSCULATURE_DAMAGE_BONUS = b.comment("Outgoing melee damage bonus at FULL arm strength, as a",
                        "fraction of the base hit (0.5 = a fully trained body swings for 150%).",
                        "Zero strength is deliberately baseline, not penalised: an untrained body is",
                        "the vanilla-damage reference and training is a reward, never a debt.",
                        "Applies to MELEE only (sim.CombatForce); an arrow is not the shooter's arm.",
                        "Gated by enableMusculature — with musculature off nothing is trained and",
                        "nothing is read back, so the swing is vanilla.")
                .defineInRange("strengthDamageBonus", 0.5, 0.0, 1.0);
        b.comment("Absorption: a trained region soaks impact before its health is touched (D-010).",
                        "Capacity is capacityBase + perToughness x the region's own group",
                        "development, clamped to the CAP. The cap is the point of the feature —",
                        "uncapped, a trained limb trivialises damage and the mod's premise that",
                        "damage means something is gone. It is a separate knob on purpose: raising",
                        "the per-toughness rate cannot lift a limb past the ceiling. Set the cap to",
                        "0 to disable absorption entirely without touching anything else.",
                        "The pool is spent before health and trickles back at regenPerSecond;",
                        "absorbed damage does not remove health. CHEST reads CHEST, limbs read",
                        "ARMS/LEGS, and the HEAD reads nothing — there is no muscle group for a",
                        "skull, so a head takes what it takes. Gated by enableMusculature.")
                .push("absorption");
        ABSORPTION_CAPACITY_BASE = b.comment("Capacity for a body that has trained nothing.",
                        "Default 0: zero training is zero absorption, so a fresh body's damage is",
                        "exactly vanilla and every point of absorption is earned. Raise it to give",
                        "everyone a floor, which is a legitimate world setting and a different",
                        "design — it makes the mod about surviving rather than about adapting.")
                .defineInRange("capacityBase", 0.0, 0.0, 100.0);
        ABSORPTION_CAPACITY_PER_TOUGHNESS = b.comment("Capacity added at FULL regional toughness.",
                        "Toughness is the better of a group's conditioning and strength, because",
                        "only one axis is ever trained per group today (running trains CHEST/LEGS",
                        "conditioning, melee trains ARMS strength). At the default a fully trained",
                        "limb banks 1.5 HP of absorption — most of one solid hit against that limb's",
                        "2.5 HP, and never immunity: the second hit in quick succession lands on bone.")
                .defineInRange("capacityPerToughness", 1.5, 0.0, 100.0);
        ABSORPTION_CAPACITY_CAP = b.comment("The hard ceiling, independent of the per-toughness rate.",
                        "A mistuned capacityPerToughness cannot make damage meaningless as long as",
                        "this holds: the result is min(base + rate x toughness, cap). Read it against",
                        "region sizes (CHEST 6, HEAD 4, each limb 2.5) — a cap at or above a limb's",
                        "own health is a full negation and defeats the feature.")
                .defineInRange("capacityCap", 1.5, 0.0, 100.0);
        ABSORPTION_REGEN_PER_SECOND = b.comment("Absorption restored per second, as a trickle.",
                        "At the default a fully spent pool takes about two and a half minutes to",
                        "refill — long enough that absorbing a hit is a decision and a spent arm is",
                        "soft for a fight, short enough that it is not a session-level resource.",
                        "Zero freezes refills (but still clamps to a fallen capacity).")
                .defineInRange("regenPerSecond", 0.01, 0.0, 100.0);
        b.pop(); // absorption
        b.comment("Age: a static scalar, not a capability and not a clock -- the body does not age",
                        "during play (see features/physical-development). It gates two things: the",
                        "musculature a body can still build (a ceiling), and how fast its absorption",
                        "pool refills. Both are computed by sim.Age and are deliberately anchored at",
                        "1.0 across the default peak window, so the default config changes nothing:",
                        "aging is a switch you turn on, never a penalty applied to everyone.",
                        "The ceiling is a CAP ON POTENTIAL, not a starting grant -- training still",
                        "begins at zero; a young body is only allowed to earn more, never given more.")
                .push("age");
        ENABLE_AGE = b.comment("Master switch for age gating.",
                        "When false every age-derived factor reads 1.0 and the mod behaves exactly",
                        "as though age did not exist. Set false to remove the concept entirely; set",
                        "ageYears together with this to model a specific body instead.")
                .define("enableAge", true);
        AGE_YEARS = b.comment("The body's age in years.",
                        "Default 30 is inside the peak window (18-40), so at the default the",
                        "musculature ceiling and the absorption-regen factor are both exactly 1.0.",
                        "Below 18 the ceiling ramps up from half of an adult's (a developing body",
                        "builds less); above 40 potential declines 1% a year to a floor of 0.4, and",
                        "the absorption refill slows at half that rate to a floor of 0.7. Both floors",
                        "are reached at the top of this range. Read the curve in sim.Age, not here.")
                .defineInRange("ageYears", 30, 0, 100);
        b.pop(); // age
        b.pop(); // physicalDevelopment

        b.comment("Thirst / hydration").push("thirst");
        b.comment("Two compartments and a solute load (D-051). The vascular space (blood) and the",
                        "tissue reservoir are tracked separately, with osmolality derived from the",
                        "solute. HYDRATION_BASE_DRAIN is water lost from the body: it drains",
                        "homeostatically — the lower the body's water, the slower it falls, because a",
                        "dehydrated body defends itself — down to a floor, so the body empties in",
                        "finite time rather than approaching empty forever.",
                        "",
                        "The visible drive/symptom is the worse of dehydration (total water below",
                        "nominal) and hypovolemia (blood below its setpoint). A drink lands in the",
                        "vascular space first, so a wound is felt immediately — there is no separate",
                        "fast pool any more. Over-drinking shows as an overload signal, not waste.",
                        "",
                        "Rest moves nothing: there is no recovery term. Electrolyte/glucose absorption",
                        "modulation is a follow-up slice.")
                .push("tiers");
        HYDRATION_BASE_DRAIN = b.comment("Water lost per tick at rest, before the activity",
                        "multiplier (walking, sprinting, jumping, fighting, parkour). Scales with",
                        "the current body-water fraction, so an empty body defends itself against",
                        "further loss — down to a floor of 0.3x the baseline, not to zero, so the",
                        "body can actually empty and the thirst bar does not stall.")
                .defineInRange("hydrationDrainPerTick", 0.0025, 0.0, 1000.0);
        HYDRATION_SHIFT_RATE = b.comment("Litres of fluid exchanged between the compartments per",
                        "tick toward the vascular setpoint (transcapillary refill and its reverse).",
                        "Rate-limited on purpose: instantaneous refill would erase the hypovolemia",
                        "a wound causes in the same tick, so a bleed would never be an emergency.",
                        "0.01 L/tick closes a 1 L vascular deficit in ~5 s.")
                .defineInRange("bodyShiftRatePerTick", 0.01, 0.0, 1000.0);
        HYDRATION_DIURESIS_RATE = b.comment("Litres of water the kidney can excrete per tick to",
                        "correct a water load (dilute diuresis, and isotonic overflow clearance).",
                        "Slow on purpose: a drink's dilution is a transient error, not an instant",
                        "one. 0.003 L/tick clears a 1 L water load over ~17 s.")
                .defineInRange("bodyDiuresisRatePerTick", 0.003, 0.0, 1000.0);
        b.pop(); // tiers
        OPEN_WATER_HYDRATION = b.comment("Body-water units per sip from open water (sneak +",
                        "right-click). 100 units is a full nominal body (~42 L), so a default sip is",
                        "a small top-up rather than a meal.")
                .defineInRange("openWaterHydration", 8.0, 0.0, 1000.0);
        GUT_ABSORPTION_LITRES_PER_TICK = b.comment("How fast the gut empties into the body,",
                        "litres per tick. Drinks bank in the gut (Thirst gutWater) and are fed to",
                        "the compartments at this rate, so a drink's relief spreads over time",
                        "instead of the whole bottle arriving in the vascular space in one tick.",
                        "The default 0.02 is 24 L/min: an open-water sip (~3.4 L) absorbs in a few",
                        "seconds and a full water bottle (30 units = 12.6 L) in about half a minute.",
                        "There is no stomach cap and no overflow loss — drink sizes are convenience",
                        "abstractions, and taxing them by volume would silently reshape the item",
                        "economy; pacing is the lever.",
                        "Lower values make rehydration slower and less forgiving. 0 disables",
                        "absorption (the gut holds everything, nothing reaches the body) — a",
                        "debugging gate, not a balance setting.")
                .defineInRange("gutAbsorptionLitresPerTick", 0.02, 0.0, 1000.0);
        SYMPTOM_STRENGTH = b.comment("How strongly dehydration symptoms express themselves.",
                        "0.0 disables the symptom effects entirely — the body still dehydrates and",
                        "still reads 'SEVERELY DEHYDRATED' on the panel, you just stop feeling sick.",
                        "1.0 is the full ladder as originally balanced.",
                        "Scales EVERY tier together (see ThirstEvents#express), so the ladder stays",
                        "internally consistent: turning this down gives you the same four severity",
                        "levels, just less unpleasant.")
                .defineInRange("symptomStrength", 1.0, 0.0, 1.0);
        CONFUSION_STRENGTH = b.comment("Separate multiplier for the nausea/confusion effect alone.",
                        "This is the queasiness that reads as 'minecraft:nausea' — under Parchment",
                        "mappings MobEffects.CONFUSION *is* that effect. It is split out from the",
                        "ladder because it is the one most likely to be found too strong: nausea is",
                        "the tier players notice and blame on the mod, while the dizziness and",
                        "weakness that come with it read as 'I need water'.",
                        "1.0 = as strong as the ladder sets it. 0.0 = no nausea at any severity.",
                        "Applied on top of symptomStrength, so the two multiply.")
                .defineInRange("confusionStrength", 1.0, 0.0, 1.0);
        MICRONUTRIENT_SYMPTOM_STRENGTH = b.comment("How strongly deficiency syndromes express themselves.",
                        "0.0 disables the syndrome effects entirely — the stores still drain and the",
                        "deficiency rows still read on the panel, the body just stops feeling it.",
                        "1.0 is the full ladder: muscle weakness (WEAKNESS) from empty salts and from",
                        "protein starvation, anaemia + metabolic depression (SLOWNESS) from the",
                        "B-group, iron and glycogen, and a failing skin barrier + hormonal",
                        "disturbance from fat starvation (D-062).",
                        "The macro fuel penalty on stamina is NOT muted here, and neither is the",
                        "absorption gate below (macroAbsorptionDrag) — both are physiology, not",
                        "presented symptoms (D-062, D-063).",
                        "Same threshold semantics as symptomStrength: the amplifier-1 tier needs",
                        "strength >= 1.0 (see SymptomScaling).")
                .defineInRange("micronutrientSymptomStrength", 1.0, 0.0, 1.0);
        MACRO_ABSORPTION_DRAG = b.comment("How much of a meal a deficient body fails to take up (D-063).",
                        "The silent hunger: the macro pools still refill from food, but a body whose",
                        "worst store is empty only absorbs (1 - drag) of the protein/carbs/fat in a",
                        "meal. At the default 0.3 a fully depleted store costs 30% of every meal;",
                        "0.0 disables the gate and restores the pre-D-063 behaviour exactly.",
                        "This is PHYSIOLOGY, not a presented symptom, so micronutrientSymptomStrength",
                        "does NOT mute it: turning the symptoms down must not feed the body better",
                        "(D-063). Micronutrient credit is never scaled — a vitamin deficiency is",
                        "fixed by eating the vitamin, even while the macros land short.")
                .defineInRange("macroAbsorptionDrag", 0.3, 0.0, 1.0);
        DRINK_ITEMS = b.comment("Every item that restores hydration, and what is in it.",
                        "Format, one drink per line:  id;key=value;key=value",
                        "The id needs a namespace, otherwise it silently resolves to 'minecraft:'.",
                        "",
                        "  hydration   = body water restored, 0..100 units (default 0), where",
                        "               100 units is a full nominal body (~42 L).",
                        "  thirst      = DEPRECATED and ignored. It fed the old fast-pool relief",
                        "               (D-050); D-051 folded that into the vascular space. Accepted",
                        "               so existing configs still parse, but it has no effect.",
                        "  purity      = 0 untreated .. 1 fully purified (default 0)",
                        "  capacity    = drinks in the container. Default 1 = a normal one-shot",
                        "               consumable. Values above 1 make the stack a CONTAINER: each",
                        "               drink decrements a charge counter saved on the item, so a",
                        "               12-charge canteen gives twelve sips and no more.",
                        "  protein/carbs/fat/fibre = grams per drink (default 0)",
                        "  iron/folate/b12/thiamin = per drink. Units differ per nutrient, matching",
                        "               the store: mg for iron/folate/thiamin, ug for b12.",
                        "  sodium      = grams per drink (default 0). Watch the toxicity ceiling:",
                        "               0.6 of the 60 g pool is 36 g.",
                        "  emptiesInto = item id to become when the last charge is drunk",
                        "               (e.g. minecraft:glass_bottle). Omit to just stop working.",
                        "  potion      = REQUIRED for minecraft:potion / splash_potion /",
                        "               lingering_potion, e.g. potion=water. All of them are a single",
                        "               item id with the variant hidden in NBT, so without this an",
                        "               entry would silently match every potion in the game.",
                        "",
                        "purity drives the illness roll as baseChance * (1 - purity), so a",
                        "purity=1.0 drink is always safe. This is the hook water purification will",
                        "write to per-stack; for now it is config-only, which is enough for a pack",
                        "author to ship a 'boiled water' item without the mechanic existing.",
                        "",
                        "A malformed line is skipped with the reason logged and the rest of the",
                        "list still loads — one typo cannot delete every drink in the pack.")
                .defineList("drinkItems", Arrays.asList(
                        // Vanilla water bottle (kept for compatibility). Prefer mod-owned water_bottle.
                        "minecraft:potion;hydration=8;capacity=4;purity=0.0;potion=water;emptiesInto=minecraft:glass_bottle",
                        "minecraft:honey_bottle;hydration=8;carbs=2.0;sodium=0.01;purity=0.0",
                        "minecraft:milk_bucket;hydration=15;protein=1.4;fat=1.2;purity=1.0",
                        // Immersive Gear bottle of water (same multi-sip treatment). Item must be
                        // drinkable/usable to fire the drink hook; config alone won't make a plain item consumable.
                        "immersivegear:bottle_of_water;hydration=8;capacity=4;purity=0.0;emptiesInto=minecraft:glass_bottle",
                        // Dirty/contaminated mod-owned water bottle (from water sources/tanks/cauldron). Boil to purify.
                        "immersivehealth:water_bottle;hydration=8;capacity=4;purity=0.0;emptiesInto=minecraft:glass_bottle",
                        // Purified water: 1000 mB bottle equivalent, 4 sips, returns glass bottle when empty.
                        "immersivehealth:purified_water_bottle;hydration=8;capacity=4;purity=1.0;emptiesInto=minecraft:glass_bottle"),
                        entry -> entry instanceof String);
        DIRTY_WATER_SICKNESS_CHANCE = b.comment("Chance a water bottle makes you ill (0..1)")
                .defineInRange("dirtyWaterSicknessChance", 0.30, 0.0, 1.0);
        OPEN_WATER_SICKNESS_CHANCE = b.comment("Chance open water makes you ill (0..1)")
                .defineInRange("openWaterSicknessChance", 0.55, 0.0, 1.0);
        // ---- zombification (the ImmersiveZombies/Core infection packet) ----
        ZOMBIFICATION_INCUBATION_DAYS = b.comment("Days from the zombie infection packet to full",
                        "transformation. ImmersiveCore's own incubation is set to the same number so",
                        "the sickness curve and the zombify event agree to the tick. The default of 3",
                        "matches this condition's three-day course.")
                .defineInRange("zombificationIncubationDays", 3.0, 0.25, 14.0);
        ZOMBIFICATION_PATHOGENS = b.comment("Pathogen ids (ResourceLocation strings) that map to the",
                        "zombification condition when ImmersiveCore delivers an infection packet.",
                        "Core's own default pathogen id is 'immersivehealth:infection'.",
                        "A pathogen id not on this list is left to whoever owns it.")
                .defineList("zombificationPathogens", List.of("immersivehealth:infection"),
                        entry -> entry instanceof String);
        SHOW_THIRST_HUD = b.comment("Draw the thirst bar above the food bar.",
                        "This is a second, separate HUD element. The default is false because the",
                        "hydration bar in the experience slot (showExperienceHud) is the primary",
                        "thirst indicator. Turn this on only if you explicitly want both bars.",
                        "Turning this off does not disable the water system; the body keeps draining",
                        "and symptoms keep applying.")
                .define("showThirstHud", false);
        SHOW_HEALTH_BAR = b.comment("Leave the vanilla HP bar visible on screen.",
                        "Vanilla's bar sums the player's body health, scaled down by the Injury",
                        "model; it is a snapshot and becomes stale the moment anything moves it.",
                        "Turning this off gives the full Injury panel as the source of truth.",
                        "Enabled by default: most players want to see the bar until the body heals;",
                        "turning it off is a weight-loss, not a feature choice.")
                .define("showHealthBar", true);
        SHOW_HUNGER_BAR = b.comment("Leave the vanilla hunger bar visible on screen.",
                        "Vanilla's bar is a separately stored ticker: it is worth many ticks of",
                        "gameplay before it forces a meal, and losing it costs real fatigue in the",
                        "kinesis system. Enabling lets the model's nutrition panel be the single",
                        "feeding screen.",
                        "The mod 'owns' hunger through the injury/wound model; turning off the",
                        "bar does not disable food requirements, just decouples the presentation.")
                .define("showHungerBar", true);
        SHOW_EXPERIENCE_HUD = b.comment("Replace the vanilla experience bar with a blue hydration bar.",
                        "This is the primary thirst indicator: full = hydrated, empty = dehydrated,",
                        "blue fill that drains as body water is lost. The vanilla experience bar is",
                        "hidden while this is on.",
                        "showThirstHud is a separate optional bar above the food bar and defaults to",
                        "off. Leave it off unless you intentionally want a second indicator.")
                .define("showExperienceHud", true);
        b.pop(); // thirst

        b.comment("Injury: what wounds cost while they bleed, and what mending a bone takes.",
                        "Soft-tissue repair's own rates (healHpPerPass, proteinPerHp) are under",
                        "[nutrition], because that is the pass they belong to; this table is the",
                        "injury half.")
                .push("injury");
        BLEED_RATE_LITRES_PER_TICK = b.comment("Litres of blood lost per tick per unit of wound",
                        "bleeding severity (0..1), summed across regions. The severity on a region",
                        "is set by BodyDamage from the hit and cleared when the region heals.",
                        "",
                        "CALIBRATION — this must be read against thirst/bodyShiftRatePerTick, not on",
                        "its own. The body refills the vascular space from the tissue reservoir at that",
                        "rate every tick (0.2 litres per second), so this default (0.0012 per tick =",
                        "0.024 l/s at severity 1.0) is never uncompensated: the vascular space stays near",
                        "setpoint and blood loss shows only as falling total body water. That is by",
                        "design — bleeding here is a marathon, not a sprint. Untreated, a full-severity",
                        "wound reaches Class II (~0.75 l) near 30 s, Class III (~1.5 l) near 60 s and",
                        "Class IV (~2 l) near 83 s, and from there the hemorrhage ladder charges organ",
                        "failure damage every tick (Hemorrhage#damagePerSecond, routed to the bleeding",
                        "regions by sim.ShockSpend via BleedingEvents#shockSpend).",
                        "Dressings and fluids are the counter-play, as they should be. Lower this and",
                        "wounds stop mattering; raise it past the refill rate and a serious bleed jumps",
                        "straight to hypovolemic shock — the thirst ladder's territory, not this one's.")
                .defineInRange("bleedRateLitresPerTick",
                        Hemorrhage.DEFAULT_BLEED_RATE_LITRES_PER_TICK, 0.0, 1000.0);
        NATURAL_CLOT_PER_TICK = b.comment("Bleed severity reduced per tick by natural clotting.",
                        "Applies to both internal/occult and external bleeding. External wounds clot",
                        "more slowly than internal bleeding, so bandages/coagulants/tourniquets still",
                        "matter. 0 disables natural clotting.")
                .defineInRange("naturalClotPerTick",
                        0.0002, 0.0, 1.0);
        TOURNIQUET_DAMAGE_PER_SECOND = b.comment(
                        "HP a tourniqueted limb loses each second it stays on.",
                        "A tourniquet stops the bleeding by cutting the limb off from the body, so the",
                        "limb dies while it is on — the cost that makes it the emergency option and not",
                        "the default one. A 2.5 HP limb at the default 0.02 takes a little over two",
                        "minutes to fail, after which it fractures by the ordinary rule (BodyDamage at",
                        "zero). Set to 0 to make tourniquets free and permanent, which is a legitimate",
                        "world setting but removes the reason to ever take one off.")
                .defineInRange("tourniquetDamagePerSecond", 0.02, 0.0, 1000.0);
        HEMORRHAGE_MORTALITY = b.comment("Whether blood loss beyond the Class I band kills.",
                        "Bleeding above ~15% of blood volume enters the compensated/decompensated",
                        "classes and spends regional health faster the worse it is: 0.4 HP/s in Class",
                        "II, 1.0 HP/s in Class III, 3.0 HP/s in Class IV (default knobs below). Death",
                        "comes from the region pools the same way starvation does, so the bar reads",
                        "honestly and the last seconds are vital-organ failure rather than a flatline.",
                        "",
                        "ROUTING — the charge goes to the regions doing the bleeding, proportional to",
                        "each region's effective bleed (see sim.ShockSpend). Any share a region cannot",
                        "take — its flesh pool is empty — spills into the chest, then the head. When",
                        "nothing is currently bleeding but the body has not yet refilled its vascular",
                        "space, the chest then the head pay instead. A leg bleed drains the leg; the",
                        "torso pays only the overflow or when everything is spent.",
                        "",
                        "The configured HP/s is the WHOLE cost per tick — it is not doubled. Earlier",
                        "code applied the full rate to both vitals at once; the routing fix sends the",
                        "same HP/s exactly once.",
                        "A stabilised body stops spending the moment the bleeding stops; the ladder",
                        "reads the deficit that remains, so resuscitating with water and a bandage",
                        "actually reverses the class instead of just postponing it.")
                .define("hemorrhageMortality", true);
        HEMORRHAGE_CLASS_II_DAMAGE_PER_SECOND = b.comment("HP spent per second while the body is in Class II shock (15-30% of blood volume lost).",
                        "The compensation window: kidney stress and tachycardia over hours.",
                        "0.4 at default means a Class II body that is not resuscitated fails in well over",
                        "two minutes — real time is compressed; this knob is the compression.")
                .defineInRange("hemorrhageClassIIdamagePerSecond",
                        Hemorrhage.DEFAULT_CLASS_II_DAMAGE_PER_SECOND, 0.0, 1000.0);
        HEMORRHAGE_CLASS_III_DAMAGE_PER_SECOND = b.comment("HP spent per second while the body is in Class III shock (30-40% of blood volume lost).",
                        "Critical hypoperfusion: kidneys and liver failing quickly; this is where the",
                        "majority of bleeding deaths happen.")
                .defineInRange("hemorrhageClassIIIdamagePerSecond",
                        Hemorrhage.DEFAULT_CLASS_III_DAMAGE_PER_SECOND, 0.0, 1000.0);
        HEMORRHAGE_CLASS_IV_DAMAGE_PER_SECOND = b.comment("HP spent per second while the body is in Class IV shock (over 40% of blood volume lost).",
                        "Pre-terminal: oxygen starvation of brain, heart and kidneys; cardiovascular",
                        "collapse in minutes.")
                .defineInRange("hemorrhageClassIVdamagePerSecond",
                        Hemorrhage.DEFAULT_CLASS_IV_DAMAGE_PER_SECOND, 0.0, 1000.0);
        BONE_STRESS_CRACK_CHANCE = b.comment("Chance per use event that a cracked bone deepens toward a fracture.",
                        "A use event is one landed swing for the arm that swung, or one second of",
                        "sprinting for each leg. 0.02 means a cracked bone usually takes the load,",
                        "and roughly one swing in fifty goes wrong — extended use is the gamble,",
                        "not a certainty. 0 disables worsening entirely.")
                .defineInRange("boneStressCrackChance",
                        BoneStress.CRACK_WORSEN_CHANCE, 0.0, 1.0);
        BONE_STRESS_COMPOUND_CHANCE = b.comment("Chance per use event that a fracture being used compounds: the callus",
                        "tears loose and the union loses half its healing progress. Does NOT add",
                        "bleeding — that is deterministic and per-use, 0.003 severity per use, see",
                        "sim.BoneStress#accrueStressBleed. A fractured bone bleeding on every swing",
                        "is a wound you can walk down; the death of it is a matter of load, not luck.")
                .defineInRange("boneStressCompoundChance",
                        BoneStress.FRACTURE_COMPOUND_CHANCE, 0.0, 1.0);
        INJURY_SYMPTOM_STRENGTH = b.comment("How strongly the injury's own presentations express themselves.",
                        "0.0 disables the effects entirely — an occult internal bleed still drains the",
                        "body (that is bleedRateLitresPerTick's job) and still shows on the panel,",
                        "the body just stops feeling the haemorrhage. Same threshold semantics as",
                        "symptomStrength: the amplifier-1 tier needs strength >= 1.0 (see",
                        "SymptomScaling). Gated by enableInjuries: with the regional pipeline off no",
                        "wound can exist to present.")
                .defineInRange("injurySymptomStrength", 1.0, 0.0, 1.0);
        FRACTURE_PROGRESS_PER_PASS = b.comment("Fraction of a fracture's union gained per repair pass,",
                        "on a SPLINTED limb. Bone mends in two phases and this is the fast one:",
                        "once half the union is reached the rate drops by the consolidation factor",
                        "(BoneHealing.CONSOLIDATION_SLOWDOWN) for the remainder, so the slow",
                        "consolidation that dominates real fracture healing dominates this too.",
                        "At 0.001 against the one-second pass and the 4x slowdown a splinted,",
                        "nourished fracture takes about 2 game-days to unite — deliberately far slower",
                        "than the 0.05/pass soft-tissue repair, and stalled entirely by either an",
                        "unsplinted limb or an empty material store below. 0.0 disables fracture",
                        "healing (a break that never mends except by respawn).")
                .defineInRange("fractureProgressPerPass", 0.001, 0.0, 1.0);
        FRACTURE_CALCIUM_PER_PROGRESS = b.comment("Milligrams of CALCIUM charged per unit of fracture union.",
                        "The mineral that actually goes into the bone: bone is collagen first and",
                        "mineralised second, and the mineral is calcium phosphate. A full union is one",
                        "unit, so this is the whole calcium cost of mending one bone. Set against the",
                        "1000 mg [nutrition] maxCalcium: 200 mg is a fifth of the store, so a lone",
                        "fracture is affordable but a run of them is not — the same economy the",
                        "soft-tissue proteinPerHp reads. BALANCE, first pass; it does not scale with",
                        "the bone's size, so a hand and a femur cost the same. 0.0 makes calcium free",
                        "and unrequired.")
                .defineInRange("fractureCalciumPerProgress", 200.0, 0.0, 10000.0);
        FRACTURE_VITAMIN_D_PER_PROGRESS = b.comment("Milligrams of VITAMIN D charged per unit of fracture union.",
                        "The cofactor: without D, dietary calcium is barely absorbed at all, which is",
                        "why rickets is a disease of sunlight deprivation rather than of missing milk.",
                        "D is charged as a cost here rather than modelled as the regulator it physically",
                        "is, which is the same game-timescale compromise every mineral store makes.",
                        "Set against the 0.015 mg store: 0.005 mg is a third of it, so a fracture is",
                        "roughly three days' reserve — and since D's only vanilla source is daylight",
                        "(sunlight reaches you in day, under open sky, out of the rain), this is what",
                        "makes an expedition in a cave unable to mend bones at all. 0.0 makes D free",
                        "and unrequired.")
                .defineInRange("fractureVitaminDPerProgress", 0.005, 0.0, 1000.0);
        FRACTURE_SPEED_PENALTY = b.comment("Speed cost of a BROKEN LEG, as a fraction of normal walking",
                        "speed charged per fractured, UNSPLINTED leg — a broken femur is not a leg",
                        "that pushes. Both legs broken tops out at twice this. The penalty is applied",
                        "via a MOVEMENT_SPEED attribute modifier (FracturePenalties), so it stacks",
                        "additively with the fuel/sprint modifiers rather than fighting their slot. 0.0",
                        "disables the penalty (a break is then only an HP and healing cost).")
                .defineInRange("fractureSpeedPenalty", 0.45, 0.0, 0.9);
        FRACTURE_SPEED_PENALTY_SPLINTED = b.comment("Speed cost of a broken leg while SPLINTED, same scale as",
                        "fractureSpeedPenalty. A splint holds the bone in line and turns the leg back",
                        "into a stiff prop: it works, at a fraction of the cost — smaller than the",
                        "unsplinted penalty by design, because that is the splint's whole point. Arms",
                        "carry no leg-style penalty: what a broken arm costs (attacking, mining) is a",
                        "different attribute pass, not this dial.")
                .defineInRange("fractureSpeedPenaltySplinted", 0.15, 0.0, 0.9);
        b.pop(); // injury

        b.comment("Nutrition: macronutrient pools in GRAMS, and protein-gated tissue repair.",
                "The pools drain over time; eating refills them; repair spends protein.",
                "",
                "healHpPerPass and proteinPerHp are NOT independent — only their product",
                "matters, and it has to stay in proportion to the pool depths above or the",
                "economy stops working. At the defaults a full 20 HP body costs 16 g against",
                "a 120 g pool (7.5 full repairs), and repairing burns 2.4 g/min against a",
                "0.18 g/min idle drain. Raise the heal rate without rechecking the pool",
                "depths and repair becomes unsustainable; that trade is the balance pass.")
                .push("nutrition");

        // Defaults are the Nutrition class constants, so each number is written once.
        // NutritionProvider applies the maxima at attach time; the drains and heal rates
        // are read per tick/per pass, so a config edit takes effect on the next tick
        // rather than at the next player join.
        MAX_PROTEIN = b.comment("Protein reserve capacity, in grams. Gates all tissue repair.")
                .defineInRange("maxProtein", Nutrition.DEFAULT_MAX_PROTEIN, 0.0, 5000.0);
        MAX_CARBOHYDRATE = b.comment("Carbohydrate reserve capacity, in grams. Quick energy.")
                .defineInRange("maxCarbohydrate", Nutrition.DEFAULT_MAX_CARBOHYDRATE, 0.0, 5000.0);
        MAX_FAT = b.comment("Fat reserve capacity, in grams. Long-term reserve.")
                .defineInRange("maxFat", Nutrition.DEFAULT_MAX_FAT, 0.0, 5000.0);

        PROTEIN_DRAIN = b.comment("Protein lost per tick just from being alive")
                .defineInRange("proteinDrainPerTick", Nutrition.BASE_PROTEIN_DRAIN, 0.0, 1000.0);
        CARBOHYDRATE_DRAIN = b.comment("Carbohydrate lost per tick just from being alive")
                .defineInRange("carbohydrateDrainPerTick", Nutrition.BASE_CARBOHYDRATE_DRAIN, 0.0, 1000.0);
        FAT_DRAIN = b.comment("Fat lost per tick just from being alive")
                .defineInRange("fatDrainPerTick", Nutrition.BASE_FAT_DRAIN, 0.0, 1000.0);

        HEAL_INTERVAL_TICKS = b.comment("Ticks between repair passes (20 = once per second)")
                .defineInRange("healIntervalTicks", 20, 1, 100000);
        HEAL_HP_PER_PASS = b.comment("HP restored per repair pass, per damaged region.",
                        "CALIBRATION — this number is the difference between a bruise and a wound.",
                        "At 0.005 HP/s a 12 HP chest takes ~40 real minutes (~2 game-days) to fill,",
                        "which is the 'days, not minutes' pacing the clinical model promises and the",
                        "same tier the fracture union already runs at. Bandaging stops the bleeding",
                        "immediately — only the road back to 100% is slow. Sleep grants the ticks",
                        "this rate would have earned overnight (sleepHealHpPerRegion), and the",
                        "medications family is the lever for buying hours back at a cost.",
                        "Protein economy recheck: 0.005 HP/s x 0.8 g/HP = 0.24 g/min, comfortably",
                        "inside the 0.18 g/min idle drain of a fed player — the slow rate did not",
                        "make full repair unaffordable, it made it unhurried.")
                .defineInRange("healHpPerPass", 0.005, 0.0, 1000.0);
        PROTEIN_PER_HP = b.comment("Grams of protein charged per HP restored")
                .defineInRange("proteinPerHp", 0.8, 0.0, 1000.0);
        ATROPHY_RECOVERY_PER_TICK = b.comment("Atrophy recovered per tick once muscle is no longer being catabolised",
                        "Deliberately slower than atrophy accumulation: rebuilding muscle takes far longer",
                        "than losing it, and equal rates would let a player oscillate across the lethal",
                        "threshold forever and never die from a bad week of eating.")
                .defineInRange("atrophyRecoveryPerTick", 0.00005, 0.0, 1.0);
        LETHAL_DAMAGE_PER_TICK = b.comment("Fractional HP per tick from starvation at full atrophy. Zero below the",
                        "lethal threshold, so this alone cannot kill a player who is merely hungry.")
                .defineInRange("lethalDamagePerTick", Starvation.LETHAL_DAMAGE_PER_TICK, 0.0, 1000.0);

        MAX_IRON = b.comment("Micronutrient store capacity, in milligrams")
                .defineInRange("maxIron", Micronutrients.DEFAULT_MAX_IRON, 0.0, 10000.0);
        MAX_FOLATE = b.comment("Folate store capacity, in milligrams (400mcg DFE expressed in mg)")
                .defineInRange("maxFolate", Micronutrients.DEFAULT_MAX_FOLATE, 0.0, 1000.0);
        MAX_B12 = b.comment("Vitamin B12 store capacity, in milligrams (2.4mcg expressed in mg)")
                .defineInRange("maxB12", Micronutrients.DEFAULT_MAX_B12, 0.0, 1000.0);
        MAX_THIAMIN = b.comment("Vitamin B1 store capacity, in milligrams")
                .defineInRange("maxThiamin", Micronutrients.DEFAULT_MAX_THIAMIN, 0.0, 1000.0);
        MAX_VITAMIN_C = b.comment("Vitamin C store capacity, in milligrams (adult RDA is 90 mg).",
                        "Like the other micronutrient pools this is sized for a game timescale: at the",
                        "default drain a full store empties in three Minecraft days without intake.")
                .defineInRange("maxVitaminC", Micronutrients.DEFAULT_MAX_VITAMIN_C, 0.0, 1000.0);
        MAX_VITAMIN_A = b.comment("Vitamin A store capacity, in milligrams of RAE (adult RDA is 0.9 mg).",
                        "Stored in mg of RAE rather than ug so the panel reads like the other vitamins.",
                        "Fat-soluble storage and the lack of a toxicity ceiling are documented on",
                        "Micronutrients.DEFAULT_MAX_VITAMIN_A.")
                .defineInRange("maxVitaminA", Micronutrients.DEFAULT_MAX_VITAMIN_A, 0.0, 1000.0);
        MAX_VITAMIN_D = b.comment("Vitamin D store capacity, in milligrams (adult RDA is 0.015 mg).",
                        "Source is daylight, not food — see vitaminDSunlightPerTick. Sized by the",
                        "same three-day drain convention as every other pool, although real D is",
                        "fat-soluble and stored for weeks; documented on",
                        "Micronutrients.DEFAULT_MAX_VITAMIN_D.")
                .defineInRange("maxVitaminD", Micronutrients.DEFAULT_MAX_VITAMIN_D, 0.0, 1000.0);
        MAX_VITAMIN_E = b.comment("Vitamin E store capacity, in milligrams (adult RDA is 15 mg).",
                        "FLAG: vanilla food carries E on sweet/glow berries only; every other row",
                        "is unmodelled. A diet without berries reads deficient in E by design,",
                        "pending Farmer's Delight / butchery datapack food (D-041).")
                .defineInRange("maxVitaminE", Micronutrients.DEFAULT_MAX_VITAMIN_E, 0.0, 1000.0);
        MAX_MAGNESIUM = b.comment("Magnesium store capacity, in milligrams (adult RDA is 400 mg).",
                        "Wheat anchors its food column; meat, fish, beetroot and berries all",
                        "carry real figures (D-042).")
                .defineInRange("maxMagnesium", Micronutrients.DEFAULT_MAX_MAGNESIUM, 0.0, 10000.0);
        MAX_POTASSIUM = b.comment("Potassium store capacity, in milligrams (adult male RDA is",
                        "3400 mg; 2600 is the female figure). Biggest store in the set; potato",
                        "anchors its food column (D-042).")
                .defineInRange("maxPotassium", Micronutrients.DEFAULT_MAX_POTASSIUM, 0.0, 10000.0);
        MAX_CALCIUM = b.comment("Calcium store capacity, in milligrams (adult RDA is 1000 mg).",
                        "No dairy in vanilla: egg, cake and bread are the real sources; the full",
                        "calcium story is modded dairy food via datapack (D-042).")
                .defineInRange("maxCalcium", Micronutrients.DEFAULT_MAX_CALCIUM, 0.0, 10000.0);
        MAX_PHOSPHORUS = b.comment("Phosphorus store capacity, in milligrams (adult RDA is 700 mg).",
                        "Food column is protein itself: meat, egg and fish carry real figures.")
                .defineInRange("maxPhosphorus", Micronutrients.DEFAULT_MAX_PHOSPHORUS, 0.0, 10000.0);
        MAX_ZINC = b.comment("Zinc store capacity, in milligrams (adult RDA is 11 mg).")
                .defineInRange("maxZinc", Micronutrients.DEFAULT_MAX_ZINC, 0.0, 1000.0);
        MAX_IODINE = b.comment("Iodine store capacity, in milligrams (adult RDA is 0.15 mg).",
                        "FLAG: vanilla food carries iodine on sea fish and egg only; everything",
                        "else is unmodelled. A no-fish diet reads deficient by design (D-042),",
                        "same trade E made in D-041.")
                .defineInRange("maxIodine", Micronutrients.DEFAULT_MAX_IODINE, 0.0, 1000.0);
        MAX_SODIUM = b.comment("Sodium store capacity, in GRAMS. The exchangeable pool, not total-body",
                        "sodium — see Micronutrients.DEFAULT_MAX_SODIUM. Bad at both ends: too little is",
                        "hyponatraemia, too much drives blood pressure up, so this is the one store whose",
                        "full value is worse than its middle (D-031).")
                .defineInRange("maxSodium", Micronutrients.DEFAULT_MAX_SODIUM, 0.0, 1000.0);
        FIBRE_TARGET_GRAMS = b.comment("Dietary fibre daily target, in grams. Fibre is not a store",
                        "but a three-day rolling intake average (D-032), so this target is the display",
                        "reference: the panel's safe band sits at 10-70% of this value.")
                .defineInRange("fibreTargetGrams", 25.0, 0.0, 1000.0);

        IRON_DRAIN = b.comment("Iron lost per tick. Defaults are pool/72000 ticks = a 3-day store.")
                .defineInRange("ironDrainPerTick", Micronutrients.BASE_IRON_DRAIN, 0.0, 1000.0);
        FOLATE_DRAIN = b.comment("Folate lost per tick")
                .defineInRange("folateDrainPerTick", Micronutrients.BASE_FOLATE_DRAIN, 0.0, 1000.0);
        B12_DRAIN = b.comment("Vitamin B12 lost per tick")
                .defineInRange("b12DrainPerTick", Micronutrients.BASE_B12_DRAIN, 0.0, 1000.0);
        THIAMIN_DRAIN = b.comment("Vitamin B1 lost per tick")
                .defineInRange("thiaminDrainPerTick", Micronutrients.BASE_THIAMIN_DRAIN, 0.0, 1000.0);
        VITAMIN_C_DRAIN = b.comment("Vitamin C lost per tick")
                .defineInRange("vitaminCDrainPerTick", Micronutrients.BASE_VITAMIN_C_DRAIN, 0.0, 1000.0);
        VITAMIN_A_DRAIN = b.comment("Vitamin A lost per tick (mg RAE)")
                .defineInRange("vitaminADrainPerTick", Micronutrients.BASE_VITAMIN_A_DRAIN, 0.0, 1000.0);
        VITAMIN_D_DRAIN = b.comment("Vitamin D lost per tick (mg)")
                .defineInRange("vitaminDDrainPerTick", Micronutrients.BASE_VITAMIN_D_DRAIN, 0.0, 1000.0);
        VITAMIN_D_SUNLIGHT = b.comment("Vitamin D gained per tick while in real daylight. Day, open",
                        "sky and no rain — clouds block the UV dose. Default is three times the",
                        "drain: half a day outdoors balances a full day, a full day tops the store.",
                        "See Micronutrients.BASE_VITAMIN_D_SUNLIGHT.")
                .defineInRange("vitaminDSunlightPerTick", Micronutrients.BASE_VITAMIN_D_SUNLIGHT, 0.0, 1000.0);
        VITAMIN_E_DRAIN = b.comment("Vitamin E lost per tick (mg). No sunlight component: E is dietary.")
                .defineInRange("vitaminEDrainPerTick", Micronutrients.BASE_VITAMIN_E_DRAIN, 0.0, 1000.0);
        MAGNESIUM_DRAIN = b.comment("Magnesium lost per tick (mg)")
                .defineInRange("magnesiumDrainPerTick", Micronutrients.BASE_MAGNESIUM_DRAIN, 0.0, 1000.0);
        POTASSIUM_DRAIN = b.comment("Potassium lost per tick (mg)")
                .defineInRange("potassiumDrainPerTick", Micronutrients.BASE_POTASSIUM_DRAIN, 0.0, 1000.0);
        CALCIUM_DRAIN = b.comment("Calcium lost per tick (mg)")
                .defineInRange("calciumDrainPerTick", Micronutrients.BASE_CALCIUM_DRAIN, 0.0, 1000.0);
        PHOSPHORUS_DRAIN = b.comment("Phosphorus lost per tick (mg)")
                .defineInRange("phosphorusDrainPerTick", Micronutrients.BASE_PHOSPHORUS_DRAIN, 0.0, 1000.0);
        ZINC_DRAIN = b.comment("Zinc lost per tick (mg)")
                .defineInRange("zincDrainPerTick", Micronutrients.BASE_ZINC_DRAIN, 0.0, 1000.0);
        IODINE_DRAIN = b.comment("Iodine lost per tick (mg)")
                .defineInRange("iodineDrainPerTick", Micronutrients.BASE_IODINE_DRAIN, 0.0, 1000.0);
        SODIUM_DRAIN = b.comment("Sodium lost per tick, in grams. Excretion continues regardless of",
                        "intake, which is why a salt-free diet produces hyponatraemia over days.")
                .defineInRange("sodiumDrainPerTick", Micronutrients.BASE_SODIUM_DRAIN, 0.0, 1000.0);
        SODIUM_TOXICITY_CEILING = b.comment("Fraction of the sodium store above which the store is harmful",
                        "rather than healthy. 1.0 disables the excess side entirely, making sodium",
                        "deficiency-only like the other four. A BALANCE number, not a physiological one.")
                .defineInRange("sodiumToxicityCeiling", 0.6, 0.0, 1.0);
        b.pop(); // nutrition

        b.comment("Disease: seeded infections (bacterial, viral, traumatic) and the syndromes they",
                        "present. Deficiency syndromes run through the same framework but belong to the",
                        "nutrition system; their symptoms are scaled by micronutrientSymptomStrength in",
                        "the thirst block, not here.")
                .push("disease");
        DISEASE_SYMPTOM_STRENGTH = b.comment("How strongly seeded-disease syndromes express themselves.",
                        "0.0 disables the syndrome effects entirely — a case still incubates,",
                        "progresses, is treated and reads on the blood panel, the body just stops",
                        "feeling it. Same threshold semantics as symptomStrength: the amplifier-1",
                        "tier needs strength >= 1.0 (see SymptomScaling).")
                .defineInRange("diseaseSymptomStrength", 1.0, 0.0, 1.0);
        SHOW_SYMPTOM_HUD_SURVIVAL = b.comment("Draw the felt-symptom icons (fever, pain, fatigue)",
                        "at the bottom-left of the screen in Survival and Adventure.",
                        "The icons are the body's live read: which of the three symptoms it feels",
                        "right now, sent from the server's disease model. They are the same three",
                        "icons the disease board draws for a disease's presentations, applied to",
                        "the player's own state. Turning this off only hides the display — the",
                        "body keeps draining, incubating and symptomising.")
                .define("showSymptomHudSurvival", true);
        SHOW_SYMPTOM_HUD_CREATIVE = b.comment("Draw the felt-symptom icons in Creative.",
                        "Same display as showSymptomHudSurvival; independent switch so a builder",
                        "who wants an undisturbed screen can hide it while survival play keeps it.")
                .define("showSymptomHudCreative", true);
        b.pop(); // disease

        b.comment("Atmosphere: what altitude and depth do to a body.",
                        "The air column itself (where it is thin, where it is toxic, how quickly)",
                        "lives in ImmersiveCore's own config — this block only decides the body's",
                        "RESPONSE to it. The mask and tank that blunt that response are",
                        "ImmersiveGear's; when it is absent the protection fractions are simply 0",
                        "and the body takes the column unprotected.")
                .push("atmosphere");
        ATMOSPHERE_SYMPTOM_STRENGTH = b.comment("How strongly the atmosphere expresses itself in effects.",
                        "0.0 disables the effects entirely — acclimatization still accrues, lungs",
                        "still take damage and off-gas nitrogen, the body just stops feeling any",
                        "of it. Same threshold semantics as symptomStrength: the amplifier-1",
                        "tier needs strength >= 1.0 (see SymptomScaling). This one slider gates",
                        "hypoxia, the respiratory presentation of lung damage and the bends.")
                .defineInRange("atmosphereSymptomStrength", 1.0, 0.0, 1.0);
        HYPOXIA_SLOWNESS_MAX_AMPLIFIER = b.comment("Slowness amplifier at zero oxygen (0 = Slowness I).",
                        "Scaled linearly by the oxygen deficit, so half the deficit is about half",
                        "this amplifier, rounded to the nearest whole level.")
                .defineInRange("hypoxiaSlownessMaxAmplifier", 2, 0, 4);
        HYPOXIA_MINING_FATIGUE_MAX_AMPLIFIER = b.comment("Mining-fatigue amplifier at zero oxygen (0 = Mining Fatigue I).",
                        "The laboured-breathing read, scaled like the slowness amplifier above.")
                .defineInRange("hypoxiaMiningFatigueMaxAmplifier", 2, 0, 4);
        TOXIC_LUNG_DAMAGE_PER_TICK = b.comment("Lung damage gained per tick in fully toxic air (0..1 scale).",
                        "At the default this reaches 1.0 in about four minutes of unmasked exposure,",
                        "scaled by how toxic the air actually is and by the mask's filtration.")
                .defineInRange("toxicLungDamagePerTick", 0.0004, 0.0, 1.0);
        LUNG_RECOVERY_PER_TICK = b.comment("Lung damage healed per tick in clean air (0..1 scale).",
                        "Deliberately slower than the damage: lungs take longer to clear than to",
                        "insult. Set equal to the damage rate if you want a symmetric recovery.")
                .defineInRange("lungRecoveryPerTick", 0.0001, 0.0, 1.0);
        LUNG_UNHEALTHY_THRESHOLD = b.comment("Lung damage above which a body counts as 'lungs aren't healthy'",
                        "for acclimatization, which then takes the slow rate below.")
                .defineInRange("lungUnhealthyThreshold", 0.15, 0.0, 1.0);
        ACCLIMATIZE_DAYS_HEALTHY = b.comment("Game-days of thin-air exposure to fully acclimatize while healthy.",
                        "Acclimatization eases the hypoxia penalty: at 1.0 the body feels no thin",
                        "air at all. Only accrues while actually breathing thin air — a tank that",
                        "tops the oxygen up means the body never adapts, by design.")
                .defineInRange("acclimatizeDaysHealthy", 3.0, 0.01, 365.0);
        ACCLIMATIZE_DAYS_UNHEALTHY = b.comment("Game-days to fully acclimatize when the lungs are damaged",
                        "(lungDamage > lungUnhealthyThreshold).")
                .defineInRange("acclimatizeDaysUnhealthy", 7.0, 0.01, 365.0);
        ACCLIMATIZATION_DECAY_PER_TICK = b.comment("Acclimatization lost per tick back in breathable air.",
                        "0.0 (default) keeps it once earned; a positive value makes time spent low",
                        "a slow reset, so an expedition's adaptation is not permanent.")
                .defineInRange("acclimatizationDecayPerTick", 0.0, 0.0, 1.0);
        NITROGEN_GAIN_PER_BLOCK_TICK = b.comment("Nitrogen load gained per tick, per block below sea level.",
                        "Diving/descending loads the tissues; the deeper, the faster. Off-gases",
                        "steadily (below), so only a sustained stay at depth loads it meaningfully.")
                .defineInRange("nitrogenGainPerBlockTick", 0.00002, 0.0, 1.0);
        NITROGEN_DECAY_PER_TICK = b.comment("Nitrogen load off-gassed per tick, at any depth.",
                        "The constant that makes shallow water harmless: gain only beats it below",
                        "a depth where blocks * gainPerBlockTick exceeds this.")
                .defineInRange("nitrogenDecayPerTick", 0.0002, 0.0, 1.0);
        DCS_ASCENT_THRESHOLD_BLOCKS_PER_TICK = b.comment("Upward speed (blocks/tick) that provokes the bends.",
                        "0.5 is 10 blocks/s — an elevator, a water column, elytra. A jump (~0.4)",
                        "and walking upstairs stay under it; a normal descent does not trigger it.")
                .defineInRange("dcsAscentThresholdBlocksPerTick", 0.5, 0.0, 10.0);
        DCS_NITROGEN_THRESHOLD = b.comment("Nitrogen load required before a fast ascent can provoke the bends.")
                .defineInRange("dcsNitrogenThreshold", 0.5, 0.0, 1.0);
        DCS_DURATION_TICKS = b.comment("How long the bends last once provoked (20 = 1s). Reset on each",
                        "provocation; the nitrogen load is spent (halved) by the episode.")
                .defineInRange("dcsDurationTicks", 1200, 1, 24000);
        DCS_DAMAGE_PER_SECOND = b.comment("Heart of damage per second during the bends. 0 = effects only",
                        "(nausea and slowness) with no health loss.")
                .defineInRange("dcsDamagePerSecond", 0.0, 0.0, 20.0);
        POLLUTION_TOXICITY_SCALE = b.comment("How much local pollution (from Pollution of the Realms / adpother)",
                        "adds to inhaled toxicity, on the same 0..1 scale as the column's own",
                        "toxicity. 1.0 means pollution at its critical level is a fully toxic",
                        "breath. Has no effect when adpother is not installed.")
                .defineInRange("pollutionToxicityScale", 1.0, 0.0, 10.0);
        b.pop(); // atmosphere

        b.comment("Food tooltips: what a food item shows on hover.",
                        "Nutrient data comes from the datapack; these only control presentation.",
                        "A nutrient with no data is omitted, never shown as 0 (see D-026 / D-028).")
                .push("tooltips");
        SHOW_NUTRITION_TOOLTIPS = b.comment("Show a nutrient block on food tooltips at all.")
                .define("showNutritionTooltips", true);
        TOOLTIP_SHOW_MACROS = b.comment("Show protein, carbohydrate and fat.")
                .define("tooltipShowMacros", true);
        TOOLTIP_SHOW_MICROS = b.comment("Show iron, folate, B12 and thiamin in mg.")
                .define("tooltipShowMicros", true);
        TOOLTIP_SHOW_UNANALYSED = b.comment("Show a grey 'not analysed' line for nutrients a food has no",
                        "data for. Off means unmodelled nutrients are omitted entirely.",
                        "Either is honest; 'not analysed' is clearer, omission is quieter.")
                .define("tooltipShowUnanalysed", false);
        b.pop(); // tooltips

        b.comment("Medical storage contamination: sterile/clean items stored outside safe medical containers may become contaminated.")
                .push("contamination");
        SAFE_MEDICAL_CONTAINERS = b.comment("Container IDs (block or item resource locations) considered safe for sterile medical items.",
                        "Any container outside this list is treated as non-medical storage and can contaminate contents.",
                        "Defaults are the mod's medical boxes and medkits.")
                .defineList("safeMedicalContainers",
                        java.util.Arrays.asList(
                                "immersivehealth:medicalbox",
                                "immersivehealth:medicalanticollisionbox",
                                "immersivehealth:medkit_bag",
                                "immersivehealth:survival_medkit"
                        ),
                        o -> o instanceof String s && net.minecraft.resources.ResourceLocation.tryParse(s) != null);
        b.pop(); // contamination

        SPEC = b.build();
    }

    private IHConfig() {}
}
