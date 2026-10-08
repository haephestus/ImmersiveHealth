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
    public static final ForgeConfigSpec.BooleanValue ENABLE_HYDRATION;
    public static final ForgeConfigSpec.BooleanValue ENABLE_BODY_TEMP;
    public static final ForgeConfigSpec.BooleanValue ENABLE_INJURIES;
    public static final ForgeConfigSpec.BooleanValue INJURIES_PERSIST_ON_DEATH;
    public static final ForgeConfigSpec.BooleanValue ENABLE_NUTRITION;

    // --- tooltips (presentation only; the values themselves live in the datapack) ---
    public static final ForgeConfigSpec.BooleanValue SHOW_NUTRITION_TOOLTIPS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_MACROS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_MICROS;
    public static final ForgeConfigSpec.BooleanValue TOOLTIP_SHOW_UNANALYSED;
    public static final ForgeConfigSpec.BooleanValue ENABLE_TRAUMA;
    public static final ForgeConfigSpec.ConfigValue<java.util.List<String>> DAMAGE_TYPE_WOUND_OVERRIDES;

    // ---- kinesis: movement stamina costs ----
    public static final ForgeConfigSpec.DoubleValue SPRINT_DRAIN;
    public static final ForgeConfigSpec.DoubleValue WALK_DRAIN;
    public static final ForgeConfigSpec.DoubleValue JUMP_COST;
    public static final ForgeConfigSpec.DoubleValue STAMINA_REGEN;

    // ---- kinesis: endurance (deep reserve) ----
    public static final ForgeConfigSpec.IntValue REST_DELAY_TICKS;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_SLEEP_REGEN;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_REST_REGEN;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_EAT_BONUS;
    public static final ForgeConfigSpec.DoubleValue ENDURANCE_FULL_STAMINA_TRICKLE;

    // ---- thirst / hydration ----
    public static final ForgeConfigSpec.DoubleValue THIRST_REST_BASELINE;
    public static final ForgeConfigSpec.DoubleValue THIRST_ACTIVITY_GAIN;
    public static final ForgeConfigSpec.DoubleValue THIRST_DEFICIT_GAIN;
    public static final ForgeConfigSpec.DoubleValue THIRST_RELAX_RATE;
    public static final ForgeConfigSpec.DoubleValue HYDRATION_BASE_DRAIN;
    public static final ForgeConfigSpec.DoubleValue OPEN_WATER_HYDRATION;
    public static final ForgeConfigSpec.DoubleValue SYMPTOM_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue CONFUSION_STRENGTH;
    public static final ForgeConfigSpec.DoubleValue MICRONUTRIENT_SYMPTOM_STRENGTH;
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

        SPRINT_DRAIN = b.comment("Stamina drained per tick while sprinting")
                .defineInRange("sprintDrainPerTick", 0.5, 0.0, 1000.0);
        WALK_DRAIN = b.comment("Stamina drained per tick while walking")
                .defineInRange("walkDrainPerTick", 0.01, 0.0, 1000.0);
        JUMP_COST = b.comment("Stamina spent per jump")
                .defineInRange("jumpCost", 2.0, 0.0, 1000.0);
        STAMINA_REGEN = b.comment("Stamina recovered per tick while not moving")
                .defineInRange("staminaRegenPerTick", 0.25, 0.0, 1000.0);

        b.comment("Endurance is a DEEP RESERVE. It recovers mainly via sleep, eating and",
                        "rest (no strenuous activity for restDelayTicks), plus a slow passive",
                        "trickle whenever stamina is full. All of it scales with fitness.")
                .push("endurance");
        REST_DELAY_TICKS = b.comment("Ticks of no strenuous activity before rest/sleep/eat recovery kicks in (20 = 1s)")
                .defineInRange("restDelayTicks", 100, 0, 100000);
        ENDURANCE_SLEEP_REGEN = b.comment("Endurance/tick while sleeping (x sleep quality)")
                .defineInRange("sleepRegenPerTick", 0.5, 0.0, 1000.0);
        ENDURANCE_REST_REGEN = b.comment("Endurance/tick while resting (still, awake)")
                .defineInRange("restRegenPerTick", 0.05, 0.0, 1000.0);
        ENDURANCE_EAT_BONUS = b.comment("Extra endurance/tick while digesting food (saturation > 0)")
                .defineInRange("eatRegenBonusPerTick", 0.1, 0.0, 1000.0);
        ENDURANCE_FULL_STAMINA_TRICKLE = b.comment("Passive endurance/tick whenever stamina is full (slow trickle)")
                .defineInRange("fullStaminaTricklePerTick", 0.02, 0.0, 1000.0);
        b.pop(); // endurance

        b.pop(); // kinesis

b.comment("Thirst / hydration").push("thirst");
    b.comment("Two tiers, coupled. HYDRATION_BASE_DRAIN is the reservoir (how much water is in",
                "the body): it only ever falls, until something refills it. The thirst drive is",
                "not a store and has no per-tick drain at all — it is a SIGNAL that relaxes",
                "toward a target set by exertion and by how empty the reservoir is. That is why",
                "it can move downward: stop sprinting and it settles, and the symptom clears",
                "without a drink.",
                "",
                "The three _GAIN/_BASELINE values are fractions of the thirst pool, not rates.",
                "At the defaults a walking player sits near 0.11, a sprinter near 0.33, and a",
                "parkouring player past 0.57 — so exertion alone can reach the dry-throat",
                "threshold, which is what makes the bar report what you are doing rather than",
                "how long you have been alive.")
            .push("tiers");
        HYDRATION_BASE_DRAIN = b.comment("Reservoir lost per tick at rest, before the activity",
                        "multiplier (walking, sprinting, jumping, fighting, parkour).")
                .defineInRange("hydrationDrainPerTick", 0.0025, 0.0, 1000.0);
        THIRST_REST_BASELINE = b.comment("Where thirst settles for a still, fully hydrated body.",
                        "Keep this small. A large baseline is a permanent low-grade thirst that",
                        "rest can never clear.")
                .defineInRange("thirstRestBaseline", 0.02, 0.0, 1.0);
        THIRST_ACTIVITY_GAIN = b.comment("How much exertion raises the thirst target, at the top",
                        "of the activity ladder (parkour). 0 disables the exertion response,",
                        "leaving thirst driven only by the reservoir deficit.")
                .defineInRange("thirstActivityGain", 0.55, 0.0, 10.0);
        THIRST_DEFICIT_GAIN = b.comment("How strongly an emptying reservoir raises the thirst",
                        "target. This is the slow floor under a passive bleed, long after",
                        "exertion has stopped. 1.0 means thirst tracks the deficit directly.")
                .defineInRange("thirstDeficitGain", 1.0, 0.0, 10.0);
        THIRST_RELAX_RATE = b.comment("Fraction of the gap to the target closed each tick.",
                        "1.0 snaps thirst to its target instantly; 0.01 gives a ~100-tick (5s)",
                        "time constant, so thirst lags what you are doing by a few seconds.")
                .defineInRange("thirstRelaxRatePerTick", 0.01, 0.0001, 1.0);
        b.pop(); // tiers
        OPEN_WATER_HYDRATION = b.comment("Hydration per sip from open water (sneak + right-click)")
                .defineInRange("openWaterHydration", 15.0, 0.0, 1000.0);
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
