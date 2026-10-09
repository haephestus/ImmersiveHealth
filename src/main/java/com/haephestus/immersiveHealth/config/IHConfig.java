package com.haephestus.immersiveHealth.config;

import java.util.Arrays;
import java.util.List;

import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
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
    public static final ForgeConfigSpec.BooleanValue INJURIES_PERSIST_ON_DEATH;
    public static final ForgeConfigSpec.BooleanValue ENABLE_NUTRITION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_DISEASES;
    public static final ForgeConfigSpec.BooleanValue ALLOW_DAYTIME_SLEEP;
    public static final ForgeConfigSpec.IntValue SLEEP_THRESHOLD_TICKS;
    public static final ForgeConfigSpec.DoubleValue SLEEP_WAKE_ENDURANCE_BONUS;

    // --- tooltips (presentation only; the values themselves live in the datapack) ---
    public static final ForgeConfigSpec.BooleanValue SHOW_NUTRITION_TOOLTIPS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_MACROS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_MICROS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_UNANALYSED;
    public static final ForgeConfigSpec.BooleanValue ENABLE_TRAUMA;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<String>> DAMAGE_TYPE_WOUND_OVERRIDES;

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

    // ---- thirst / hydration ----
    public static final ForgeConfigSpec.DoubleValue HYDRATION_BASE_DRAIN;
    public static final ForgeConfigSpec.DoubleValue HYDRATION_PERCOLATION_RATE;
    public static final ForgeConfigSpec.DoubleValue OPEN_WATER_HYDRATION;
    public static final ForgeConfigSpec.DoubleValue SYMPTOM_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue CONFUSION_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue MICRONUTRIENT_SYMPTOM_STRENGTH;

    // ---- disease ----
    public static final ForgeConfigSpec.DoubleValue DISEASE_SYMPTOM_STRENGTH;

    public static final ForgeConfigSpec.ConfigValue<List<? extends String>> DRINK_ITEMS;
    public static final ForgeConfigSpec.DoubleValue DIRTY_WATER_SICKNESS_CHANCE;
    public static final ForgeConfigSpec.DoubleValue OPEN_WATER_SICKNESS_CHANCE;
    public static final ForgeConfigSpec.BooleanValue SHOW_THIRST_HUD;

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
        ENABLE_TRAUMA = b.comment("Psychological trauma: accumulates on death, decays while you live well.",
                        "See features/psychological-trauma in the Steward vault for the full model.")
                .define("enableTrauma", true);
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
                .defineInRange("sprintDrainPerTick", 0.25, 0.0, 1000.0);
        WALK_BASE_COST = b.comment("Stamina drained per tick while walking, BEFORE fatigue scaling.",
                        "This is only half the walk rate -- walking is computed as a NET of",
                        "this cost minus walkRegenPerTick. See that option for the other half.",
                        "Should sit BELOW walkRegenPerTick, so a fresh, un-winded walk is",
                        "NET-POSITIVE. Walking is a recovery gait, not an exertion; it only",
                        "becomes a cost when accumulated fatigue raises this above the regen.")
                .defineInRange("walkBaseCostPerTick", 0.004, 0.0, 1000.0);
        WALK_REGEN = b.comment("Stamina recovered per tick while walking, BEFORE breath/fatigue",
                        "suppression. Suppressed by breath debt (winded walkers can't recover)",
                        "and by fatigue (exhausted walkers recover less). When suppressed enough",
                        "that this drops below walkBaseCostPerTick, the walk goes net-negative.",
                        "The two are independent so you can make walking a strong recovery",
                        "for a fresh body and a net drain for a tired one without a threshold.",
                        "At the default the net walk rate for a fresh body is +0.008/tick",
                        "(0.012 regen - 0.004 cost), so a walk refills an empty pool in about",
                        "10 minutes of continuous walking, before fatigue suppression.")
                .defineInRange("walkRegenPerTick", 0.012, 0.0, 1000.0);
        JUMP_COST = b.comment("Stamina spent per jump")
                .defineInRange("jumpCost", 2.0, 0.0, 1000.0);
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
                .defineInRange("fatigueGainPerTick", 0.03, 0.0, 1.0);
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
        b.pop(); // physicalDevelopment

        b.comment("Thirst / hydration").push("thirst");
        b.comment("Two pools, coupled by percolation (D-050). HYDRATION_BASE_DRAIN is total body",
                        "water (the reservoir): it only ever falls, until drinking refills it, and it",
                        "drains homeostatically — the lower it goes, the slower it falls, because a",
                        "dehydrated body defends itself. Thirst is the FAST POOL: water in transit,",
                        "filled instantly by drinking and percolating into the reservoir on a slower",
                        "cycle. Its fullness is the immediate relief, which is why a drink quenches in",
                        "seconds while rehydration takes longer.",
                        "",
                        "Rest moves neither pool: there is no recovery term. The visible drive/symptom",
                        "is the reservoir deficit (osmolality) tempered by the fast pool's relief;",
                        "electrolyte/glucose absorption modulation is a follow-up slice.")
                .push("tiers");
        HYDRATION_BASE_DRAIN = b.comment("Reservoir lost per tick at rest, before the activity",
                        "multiplier (walking, sprinting, jumping, fighting, parkour). Scales with",
                        "the current reservoir fraction, so an empty body defends itself against",
                        "further loss.")
                .defineInRange("hydrationDrainPerTick", 0.0025, 0.0, 1000.0);
        HYDRATION_PERCOLATION_RATE = b.comment("Fraction of the fast pool transferred into the",
                        "reservoir per tick. The pool always drains at this rate — whatever does not",
                        "fit the reservoir is excreted, so a full tank cannot pin the pool. At the",
                        "default a full 20-unit pool rehydrates you over ~50 s; a sip over ~10 s.",
                        "This is the 'fast relief, slower rehydration' knob.")
                .defineInRange("hydrationPercolationRatePerTick", 0.005, 0.000001, 1.0);
        b.pop(); // tiers
        OPEN_WATER_HYDRATION = b.comment("Fast-pool units per sip from open water (sneak + right-click).",
                        "The pool caps at 20, so a default sip fills 40% and leaves room to drink",
                        "again.")
                .defineInRange("openWaterHydration", 8.0, 0.0, 1000.0);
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
        MICRONUTRIENT_SYMPTOM_STRENGTH = b.comment("How strongly micronutrient deficiency syndromes express themselves.",
                        "0.0 disables the syndrome effects entirely — the stores still drain and the",
                        "deficiency rows still read on the panel, the body just stops feeling it.",
                        "1.0 is the full ladder: muscle weakness (WEAKNESS) from empty salts, and",
                        "anaemia + metabolic depression (SLOWNESS) from the B-group and iron cluster.",
                        "Same threshold semantics as symptomStrength: the amplifier-1 tier needs",
                        "strength >= 1.0 (see SymptomScaling).")
                .defineInRange("micronutrientSymptomStrength", 1.0, 0.0, 1.0);
        DRINK_ITEMS = b.comment("Every item that restores hydration, and what is in it.",
                        "Format, one drink per line:  id;key=value;key=value",
                        "The id needs a namespace, otherwise it silently resolves to 'minecraft:'.",
                        "",
                        "  hydration   = body water restored (default 0)",
                        "  thirst      = thirst drive restored, 0..1 (default 0)",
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
                        // Vanilla water bottle: dirty, one shot, no nutrients. This reproduces the
                        // old hard-coded behaviour so the default install is unchanged.
                        "minecraft:potion;hydration=30;capacity=1;purity=0.0;potion=water",
                        "minecraft:honey_bottle;hydration=8;carbs=2.0;sodium=0.01;purity=0.0",
                        "minecraft:milk_bucket;hydration=15;protein=1.4;fat=1.2;purity=1.0"),
                        entry -> entry instanceof String);
        DIRTY_WATER_SICKNESS_CHANCE = b.comment("Chance a water bottle makes you ill (0..1)")
                .defineInRange("dirtyWaterSicknessChance", 0.30, 0.0, 1.0);
        OPEN_WATER_SICKNESS_CHANCE = b.comment("Chance open water makes you ill (0..1)")
                .defineInRange("openWaterSicknessChance", 0.55, 0.0, 1.0);
        SHOW_THIRST_HUD = b.comment("Draw the thirst bar and symptom line above the food bar.",
                        "The reservoir (hydration) is deliberately NOT shown here — that is the",
                        "MOISTURE row on the nutrition panel, because it is a body-composition",
                        "reading rather than a drive. Turning this off does not disable the water",
                        "system; the two tiers keep draining and the symptoms keep applying.")
                .define("showThirstHud", true);
        b.pop(); // thirst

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
        HEAL_HP_PER_PASS = b.comment("HP restored per repair pass, per damaged region")
                .defineInRange("healHpPerPass", 0.05, 0.0, 1000.0);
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
        b.pop(); // disease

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

        SPEC = b.build();
    }

    private IHConfig() {}
}
