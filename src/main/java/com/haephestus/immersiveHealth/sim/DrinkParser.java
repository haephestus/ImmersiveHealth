package com.haephestus.immersiveHealth.sim;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parses the flat-string drink entries out of the Forge config list.
 *
 * <p>Forge's {@code defineList} is a list of strings, not a list of objects, so anything with
 * more than one field has to be encoded. The encoding is {@code id;key=value;key=value}:
 *
 * <pre>
 *   minecraft:water_bottle;hydration=30;capacity=1;purity=0.25
 *   immersivehealth:canteen;hydration=8;capacity=12;thirst=0.1;purity=0.6;emptiesInto=minecraft:glass_bottle
 *   modid:herbal_tea;hydration=20;protein=0.4;fibre=0.3;sodium=0.05;purity=1.0
 * </pre>
 *
 * <p><b>Why a DSL and not one config entry per drink.</b> A nested config per drink would need
 * an unbounded, predeclared set of sections in {@code IHConfig} — you cannot have a variable
 * number of config sections in Forge's spec without hand-writing N of them. A list means a pack
 * author can add a drink without touching Java.
 *
 * <p><b>Failure policy is per-entry, not fatal.</b> A malformed entry is skipped with a recorded
 * reason and the rest of the list still loads. That matters because the alternative is that one
 * typo in one line takes out every drink in the pack, and a player has no way to diagnose it
 * beyond a log line. {@link #parse} returns only the entries that worked; {@link #parseReport}
 * also returns the reasons for the ones that did not.
 *
 * <p>Unknown keys are an error rather than a warning, on purpose. Silently ignoring
 * {@code hydrtion=30} would leave the author staring at a config that looks applied and a game
 * where it is not, which is worse than a log line telling them the key is misspelled.
 */
public final class DrinkParser {

    /** NBT namespace for the per-stack charge counter and future per-stack purity. */
    public static final String NBT_NAMESPACE = "immersivehealth";
    public static final String NBT_CHARGES = "charges";

    private static final Set<String> MACRO_KEYS =
            Set.of("protein", "carbs", "fat", "fibre");

    /**
     * Micronutrient keys. Spelled out rather than accepted generically because the units differ
     * per nutrient (mg for most, ug for B12, g for sodium) and a typo would otherwise be
     * interpreted as "this drink happens to contain none of it".
     */
    private static final Set<String> MICRONUTRIENT_KEYS =
            Set.of("iron", "folate", "b12", "thiamin", "vitamin_c", "vitamin_a",
                    "vitamin_d", "vitamin_e", "magnesium", "potassium", "calcium",
                    "phosphorus", "zinc", "iodine", "sodium");

    // "thirst" is a deprecated key: it fed the fast-pool relief of the old two-pool model
    // (D-050), which D-051 folded into the vascular compartment. It is still accepted so existing
    // pack configs do not fail to parse, but it is parsed and ignored — a drink's only water
    // effect now is `hydration`.
    private static final Set<String> SCALAR_KEYS = Set.of("hydration", "capacity", "thirst", "purity");

    private static final Set<String> KNOWN_KEYS;
    static {
        var all = new java.util.HashSet<String>(MACRO_KEYS);
        all.addAll(MICRONUTRIENT_KEYS);
        all.addAll(SCALAR_KEYS);
        all.add("emptiesInto");
        all.add("potion");
        KNOWN_KEYS = Set.copyOf(all);
    }

    private DrinkParser() {}

    /** What one entry parsed into, or why it did not. */
    public record Result(List<DrinkDefinition> drinks, List<String> errors) {}

    public static List<DrinkDefinition> parse(List<String> raw) {
        return parseReport(raw).drinks();
    }

    /** Parses a whole list, collecting per-entry failures instead of aborting. */
    public static Result parseReport(List<String> raw) {
        List<DrinkDefinition> out = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        if (raw == null) return new Result(out, errors);

        for (int i = 0; i < raw.size(); i++) {
            String line = raw.get(i);
            if (line == null || line.isBlank()) continue;
            // Forge prefixes list entries with [index] in some versions; tolerate it.
            String cleaned = line.trim();
            if (cleaned.startsWith("[")) {
                int close = cleaned.indexOf(']');
                if (close > 0) cleaned = cleaned.substring(close + 1).trim();
            }

            try {
                out.add(parseOne(cleaned));
            } catch (RuntimeException e) {
                errors.add("drink entry " + i + " (" + line + "): " + e.getMessage());
            }
        }
        return new Result(out, errors);
    }

    /** Parses one entry. Throws {@link IllegalArgumentException} with a specific message. */
    public static DrinkDefinition parseOne(String entry) {
        String[] parts = entry.split(";");
        if (parts.length == 0 || parts[0].isBlank()) {
            throw new IllegalArgumentException("missing item id");
        }
        String itemId = parts[0].trim();
        if (itemId.indexOf(':') < 0) {
            // A bare name would resolve against the default namespace and silently become
            // "minecraft:bucket" if the author meant their own "bucket".
            throw new IllegalArgumentException(
                    "item id '" + itemId + "' needs a namespace, e.g. minecraft:" + itemId);
        }

        Map<String, String> kv = new LinkedHashMap<>();
        for (int i = 1; i < parts.length; i++) {
            String p = parts[i].trim();
            if (p.isEmpty()) continue;
            int eq = p.indexOf('=');
            if (eq <= 0) {
                throw new IllegalArgumentException("'" + p + "' is not key=value");
            }
            String key = p.substring(0, eq).trim();
            String value = p.substring(eq + 1).trim();
            if (!KNOWN_KEYS.contains(key)) {
                throw new IllegalArgumentException("unknown key '" + key + "'");
            }
            kv.put(key, value);
        }

        var b = DrinkDefinition.builder(itemId)
                .hydration(num(kv, "hydration", 0))
                .purity(num(kv, "purity", 0))
                .emptiesInto(kv.get("emptiesInto"))
                // Not optional: a bare "minecraft:potion" entry would match every potion in
                // the game, so water has to name itself.
                .potion(requirePotion(itemId, kv.get("potion")))
                .macros(num(kv, "protein", 0), num(kv, "carbs", 0),
                        num(kv, "fat", 0), num(kv, "fibre", 0));

        // Default capacity 1 = a normal consumable that vanishes after one drink. Opting *in* to
        // a container has to be explicit, so adding a nutrient line to an existing entry cannot
        // accidentally turn a bottle into a 12-sip canteen.
        b.capacity((int) num(kv, "capacity", 1));

        for (String m : MICRONUTRIENT_KEYS) {
            if (kv.containsKey(m)) b.micronutrient(normaliseMicroName(m), num(kv, m, 0));
        }

        return b.build();
    }

    /**
     * For {@code minecraft:potion} (and {@code minecraft:splash_potion} /
     * {@code minecraft:lingering_potion}), refuses to accept a definition that does not say which
     * potion it means.
     *
     * <p>All three share one item id per form, so without this a single entry silently covers
     * every potion in the game. Throwing is right here rather than defaulting: the author's
     * intent is genuinely ambiguous, and guessing would give every potion in the game the water
     * amount.
     */
    private static String requirePotion(String itemId, String potion) {
        boolean isPotionForm = itemId.equals("minecraft:potion")
                || itemId.equals("minecraft:splash_potion")
                || itemId.equals("minecraft:lingering_potion");
        if (!isPotionForm) return potion; // not a potion; a stray potion= is just ignored
        if (potion == null || potion.isBlank()) {
            throw new IllegalArgumentException(
                    itemId + " needs potion=<id> (e.g. potion=water) — every potion shares this"
                            + " one item id, so without it this entry matches all of them");
        }
        return potion;
    }

    /**
     * Maps the config key to the micronutrient's own name. Kept as a function rather than relying
     * on the key already matching so the config vocabulary and the model vocabulary can diverge
     * (e.g. {@code b12} vs {@code Vitamin B12}) without touching every call site.
     */
    private static String normaliseMicroName(String key) {
        return switch (key.toLowerCase(Locale.ROOT)) {
            case "iron"      -> "IRON";
            case "folate"    -> "FOLATE";
            case "b12"       -> "B12";
            case "thiamin"   -> "THIAMIN";
            case "vitamin_c" -> "VITAMIN_C";
            case "vitamin_a" -> "VITAMIN_A";
            case "vitamin_d" -> "VITAMIN_D";
            case "vitamin_e" -> "VITAMIN_E";
            case "magnesium" -> "MAGNESIUM";
            case "potassium" -> "POTASSIUM";
            case "calcium" -> "CALCIUM";
            case "phosphorus" -> "PHOSPHORUS";
            case "zinc" -> "ZINC";
            case "iodine" -> "IODINE";
            case "sodium"    -> "SODIUM";
            default -> throw new IllegalArgumentException("not a micronutrient: " + key);
        };
    }

    private static double num(Map<String, String> kv, String key, double fallback) {
        String v = kv.get(key);
        if (v == null) return fallback;
        try {
            double parsed = Double.parseDouble(v);
            if (!Double.isFinite(parsed)) {
                throw new IllegalArgumentException(key + "=" + v + " is not a finite number");
            }
            return parsed;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(key + "=" + v + " is not a number");
        }
    }
}