package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.BodyCompositionProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.Thirst;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.sim.Digestion;
import com.haephestus.immersiveHealth.sim.DrinkDefinition;
import com.haephestus.immersiveHealth.sim.DrinkParser;
import com.haephestus.immersiveHealth.sim.Hydration;
import com.haephestus.immersiveHealth.sim.SymptomScaling;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionUtils;

/**
 * Runtime side of the drink list: looks a stack up in the config, applies what it found, and
 * manages the per-stack charge counter.
 *
 * <p><b>Why the charge counter lives on the stack and not in config.</b> The request asked for a
 * "capacity" per drink, and there are two readings. A per-item-type constant could only scale how
 * much one drink gives, which cannot express a canteen you have to refill. So capacity means
 * drinks remaining in <i>this stack</i>, stored in the item's own NBT. That is also the only
 * version that leaves room for water purification, which needs untreated water to travel with the
 * container and be treated somewhere.
 *
 * <p><b>Charges are initialised lazily and then owned by the stack.</b> A container's first drink
 * writes the counter; after that the stack remembers it. This means two stacks of the same item
 * hold different amounts, which is correct, and it means dropping and picking the item back up
 * does not refill it.
 */
public final class DrinkEffects {

    private static final Logger LOGGER = Logger.getLogger(DrinkEffects.class.getName());

    /**
     * Parsed config, rebuilt on demand. Cached because the config list is read on every drink and
     * re-parsing it per sip would allocate the whole map for every gulp.
     */
    private static Map<String, DrinkDefinition> byId;

    /** Load order guard: config is not readable during static init of other classes. */
    private DrinkEffects() {}

    /** Drops the cache. Call on config reload so an edited list takes effect without a restart. */
    public static synchronized void invalidate() {
        byId = null;
    }

    private static synchronized Map<String, DrinkDefinition> definitions() {
        if (byId != null) return byId;
        Map<String, DrinkDefinition> map = new HashMap<>();
        List<String> raw;
        try {
            raw = new ArrayList<>(IHConfig.DRINK_ITEMS.get());
        } catch (RuntimeException e) {
            // Config not loaded yet, or unreadable. Do not cache this: it is a transient state
            // and caching an empty map here would silently disable drinks for the whole session.
            LOGGER.warning("drinkItems not readable yet: " + e.getMessage());
            return map;
        }
        DrinkParser.Result result = DrinkParser.parseReport(raw);
        for (String error : result.errors()) {
            // Logged per entry and per reload, not per drink, so a broken config is visible once
            // rather than flooding the log on every sip.
            LOGGER.warning("skipping drink config — " + error);
        }
        for (DrinkDefinition d : result.drinks()) {
            map.put(d.itemId, d);
        }
        byId = map;
        return byId;
    }

    /** Looks up the definition for an item id, or {@code null} if it is not a configured drink. */
    public static DrinkDefinition forId(String id) {
        return definitions().get(id);
    }

    /**
     * Looks up the definition for the item held in this stack, or {@code null} if it is not a
     * configured drink.
     *
     * <p>Item id alone is not sufficient, and this is the one place that knows why. Every drinkable
     * potion in 1.20.1 is the single item {@code minecraft:potion} with the variant in NBT, so a
     * list entry for water would otherwise also match a healing potion and hand out water for it.
     * A definition that named a {@code potion=} gets that extra check.
     */
    public static DrinkDefinition forStack(ItemStack stack) {
        if (stack.isEmpty()) return null;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) return null;
        DrinkDefinition def = definitions().get(id.toString());
        if (def == null) return null;

        if (def.potion != null) {
            if (!(stack.getItem() instanceof PotionItem)) return null;
            Potion actual = PotionUtils.getPotion(stack);
            if (actual == null) return null;
            ResourceLocation potionId = BuiltInRegistries.POTION.getKey(actual);
            // A potion with no registry entry (some modded potions) gets no id to compare, so
            // it cannot match. Failing closed means a broken id disables the drink rather than
            // turning every unrecognised potion into a water source.
            if (potionId == null || !potionId.getPath().equals(def.potion)) return null;
        }
        // Immersive Gear bottle has its own water-state NBT. If it's marked empty, don't treat as drink.
        if (isImmersiveGearBottle(id)) {
            String water = getIgWater(stack);
            if (water.isEmpty()) return null;
        }
        return def;
    }

    /**
     * Charges remaining in this stack, for a container.
     *
     * <p>A container that has never been drunk from reads as full. A non-container reads as
     * {@link DrinkDefinition#capacity}, which for the default of 1 is the single drink it gives.
     */
    public static int charges(ItemStack stack, DrinkDefinition def) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null && isImmersiveGearBottle(id)) {
            String water = getIgWater(stack);
            if (water.isEmpty()) return 0;
            int amount = getIgAmountMb(stack);
            int perSip = Math.max(1, (int) Math.ceil((double) IG_BOTTLE_CAPACITY_MB / Math.max(1, def.capacity)));
            return Math.max(0, Math.min(def.capacity, (int) Math.ceil((double) amount / perSip)));
        }
        if (id != null && isIhWaterBottle(id)) {
            int amount = getAmountMb(stack, def);
            int perSip = Math.max(1, (int) Math.ceil((double) DEFAULT_GLASS_BOTTLE_MB / Math.max(1, def.capacity)));
            return Math.max(0, Math.min(def.capacity, (int) Math.ceil((double) amount / perSip)));
        }
        var tag = stack.getTagElement(DrinkParser.NBT_NAMESPACE);
        if (tag == null || !tag.contains(DrinkParser.NBT_CHARGES, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)) {
            return def.capacity;
        }
        return Math.max(0, tag.getInt(DrinkParser.NBT_CHARGES));
    }

    /**
     * Spends one drink.
     *
     * <p>For a container this decrements the saved counter and leaves the stack in place; at zero
     * it either becomes {@link DrinkDefinition#emptiesInto} or is removed. For a non-container the
     * caller lets vanilla shrink the stack, so this does nothing.
     *
     * @return true if the stack was consumed or replaced and the caller should stop touching it
     */
    public static boolean consume(ItemStack stack, DrinkDefinition def, Player player) {
        int mb = sipAmountMb(player, stack, def);
        if (mb <= 0) mb = DEFAULT_SIP_MB; // fallback
        return consumeMb(stack, def, player, mb);
    }

    public static boolean consumeMb(ItemStack stack, DrinkDefinition def, Player player, int amountMbToConsume) {
        if (!def.isContainer()) return false; // vanilla handles the shrink

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null && isImmersiveGearBottle(id)) {
            String water = getIgWater(stack);
            if (water.isEmpty()) return false;
            int amount = getIgAmountMb(stack);
            int next = amount - Math.max(1, amountMbToConsume);
            if (next <= 0) {
                clearIgWater(stack);
                return true; // now empty; caller may decide replacement (we keep IG bottle)
            }
            setIgWater(stack, water, next);
            return false; // still has water
        }

        if (id != null && isIhWaterBottle(id)) {
            int amount = getAmountMb(stack, def);
            int next = amount - Math.max(1, amountMbToConsume);
            if (next <= 0) {
                setAmountMb(stack, 0);
                return true;
            }
            setAmountMb(stack, next);
            return false;
        }

        int left = charges(stack, def) - 1;
        var tag = stack.getOrCreateTagElement(DrinkParser.NBT_NAMESPACE);

        if (left <= 0) {
            tag.putInt(DrinkParser.NBT_CHARGES, 0);
            return true;
        }

        tag.putInt(DrinkParser.NBT_CHARGES, left);
        return false;
    }

    /**
     * Applies a configured drink to a player.
     *
     * <p>Hydration and nutrition are separate capabilities, and either may be absent (a player
     * mid-login, or a capability temporarily revoked). Each is handled on its own rather than
     * short-circuiting, so losing the nutrition capability does not also cost you the water.
     */
    public static void apply(Player player, DrinkDefinition def, double baseSicknessChance) {
        apply(player, def, baseSicknessChance, def.purity, def.hydration);
    }

    public static void apply(Player player, DrinkDefinition def, double baseSicknessChance, double effectivePurity) {
        apply(player, def, baseSicknessChance, effectivePurity, def.hydration);
    }

    public static void apply(Player player, DrinkDefinition def, double baseSicknessChance, double effectivePurity, double hydrationUnits) {
        // Water plus its osmotic load. The drink's electrolytes decide whether the water is held or
        // excreted (Electrolytes); a drink with none passes 0.0 and dilutes as before.
        player.getCapability(ThirstProvider.THIRST).ifPresent(thirst ->
                Hydration.drink(thirst, hydrationUnits, def.soluteUnits()));

        if (def.protein != 0 || def.carbohydrate != 0 || def.fat != 0 || def.fibre != 0) {
            // Through the same gate a meal goes through (D-063): a drink with macros in it is food,
            // and an ungated path here would let a protein shake feed a body that bread could not.
            // Overflow becomes adipose for the same reason it does when eating (D-065) — energy
            // past the pools is never discarded, and a drink is not exempt from that.
            Nutrition nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
            if (nutrition != null) {
                Micronutrients micros = player.getCapability(MicronutrientProvider.MICRONUTRIENTS)
                        .orElse(null);
                double surplus = Digestion.absorb(nutrition, micros, def.protein, def.carbohydrate,
                        def.fat, def.fibre, IHConfig.MACRO_ABSORPTION_DRAG.get());
                if (surplus > 0) {
                    player.getCapability(BodyCompositionProvider.BODY_COMPOSITION)
                            .ifPresent(composition -> composition.gainAdiposeFromKcal(surplus));
                }
            }
        }

        if (!def.micronutrients.isEmpty()) {
            player.getCapability(MicronutrientProvider.MICRONUTRIENTS).ifPresent(m -> {
                for (var e : def.micronutrients.entrySet()) {
                    try {
                        m.add(Micronutrients.Micronutrient.valueOf(e.getKey()), e.getValue());
                    } catch (IllegalArgumentException ignored) {
                        // Already normalised by the parser; only reachable if the two lists drift.
                        LOGGER.warning("unknown micronutrient '" + e.getKey() + "' in drink config");
                    }
                }
            });
        }

        // Illness roll. Skipped entirely when the drink is purified, so purity=1.0 is a hard
        // guarantee rather than merely a very low chance. This is only the immediate queasiness;
        // the disease model is offered the same drink separately, by the caller, so turning this
        // roll off does not also turn off catching something from the water.
        double purity = Math.max(0.0, Math.min(1.0, effectivePurity));
        double chance = baseSicknessChance * (1.0 - purity);
        if (chance > 0 && player.getRandom().nextFloat() < chance) {
            applyIllness(player);
        }
    }

    /**
 * The illness that contaminated water causes, kept in one place because two paths cause it:
 * drinking an item on the list, and sipping open water.
 *
 * <p><b>The nausea here is gated by the same slider as dehydration's.</b> That was not obvious
 * when these were two separate inline blocks: leaving open water ungated meant a player who had
 * turned {@code confusionStrength} down to zero to stop being sick while parched would still be
 * made violently ill by a sip of pond water, with no way to turn that off except by abandoning
 * drinking entirely. "How strong is the queasiness" has to mean one thing, not two.
 *
 * <p>The appetite loss is not gated on {@code confusionStrength} — that slider is specifically
 * about queasiness, and hunger is a different symptom with a different cause.
 */
    public static void applyIllness(Player player) {
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.HUNGER, 200, 0));

        double nausea = SymptomScaling.nausea(
                IHConfig.SYMPTOM_STRENGTH.get(), IHConfig.CONFUSION_STRENGTH.get());
        if (SymptomScaling.applies(nausea, 0)) {
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                    net.minecraft.world.effect.MobEffects.CONFUSION, 100, 0));
        }
    }

    private static final ResourceLocation IG_BOTTLE_ID = new ResourceLocation("immersivegear", "bottle_of_water");
    private static final int IG_BOTTLE_CAPACITY_MB = 1250;
    private static final String IG_TAG_WATER = "immersivegear:water";
    private static final String IG_TAG_AMOUNT_MB = "immersivegear:amount_mb";

    private static final String NBT_AMOUNT_MB = "amountMb";
    private static final int DEFAULT_GLASS_BOTTLE_MB = 1000;
    private static final int DEFAULT_SIP_MB = 250;

    private static boolean isIhWaterBottle(ResourceLocation id) {
        return "immersivehealth".equals(id.getNamespace())
                && ("water_bottle".equals(id.getPath()) || "purified_water_bottle".equals(id.getPath()));
    }

    private static int getAmountMb(ItemStack stack, DrinkDefinition def) {
        var tag = stack.getTagElement(DrinkParser.NBT_NAMESPACE);
        if (tag != null && tag.contains(NBT_AMOUNT_MB, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)) {
            return Math.max(0, tag.getInt(NBT_AMOUNT_MB));
        }
        int capMb = def.volumeMb > 0 ? def.volumeMb : DEFAULT_GLASS_BOTTLE_MB;
        // Migrate old charge-based state.
        if (tag != null && tag.contains(DrinkParser.NBT_CHARGES, net.minecraft.nbt.Tag.TAG_ANY_NUMERIC) && def.capacity > 0) {
            int charges = Math.max(0, Math.min(def.capacity, tag.getInt(DrinkParser.NBT_CHARGES)));
            return (int) Math.round((charges / (double) def.capacity) * capMb);
        }
        return def.isContainer() ? capMb : 0;
    }

    private static void setAmountMb(ItemStack stack, int mb) {
        var tag = stack.getOrCreateTagElement(DrinkParser.NBT_NAMESPACE);
        tag.putInt(NBT_AMOUNT_MB, Math.max(0, mb));
        // keep charges absent to avoid mixed state
        tag.remove(DrinkParser.NBT_CHARGES);
    }

    private static boolean isImmersiveGearBottle(ResourceLocation id) {
        return IG_BOTTLE_ID.equals(id);
    }

    private static String getIgWater(ItemStack stack) {
        var tag = stack.getTag();
        return tag == null ? "" : tag.getString(IG_TAG_WATER);
    }

    private static int getIgAmountMb(ItemStack stack) {
        var tag = stack.getTag();
        return tag == null ? 0 : Math.max(0, tag.getInt(IG_TAG_AMOUNT_MB));
    }

    private static void setIgWater(ItemStack stack, String type, int amountMb) {
        var tag = stack.getOrCreateTag();
        tag.putString(IG_TAG_WATER, type);
        tag.putInt(IG_TAG_AMOUNT_MB, Math.max(0, Math.min(IG_BOTTLE_CAPACITY_MB, amountMb)));
    }

    private static void clearIgWater(ItemStack stack) {
        var tag = stack.getTag();
        if (tag == null) return;
        tag.remove(IG_TAG_WATER);
        tag.remove(IG_TAG_AMOUNT_MB);
        if (tag.isEmpty()) stack.setTag(null);
    }

    public static double effectivePurity(ItemStack stack, DrinkDefinition def) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null && isImmersiveGearBottle(id)) {
            return "purified".equals(getIgWater(stack)) ? 1.0 : 0.0;
        }
        return def.purity;
    }

    public static int availableAmountMb(ItemStack stack, DrinkDefinition def) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null && isImmersiveGearBottle(id)) return getIgAmountMb(stack);
        if (def.isContainer()) return getAmountMb(stack, def);
        return def.volumeMb > 0 ? def.volumeMb : DEFAULT_SIP_MB;
    }

    public static int capacityMb(ItemStack stack, DrinkDefinition def) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id != null && isImmersiveGearBottle(id)) return IG_BOTTLE_CAPACITY_MB;
        if (def.volumeMb > 0) return def.volumeMb;
        return def.isContainer() ? Math.max(1, def.capacity) * DEFAULT_SIP_MB : DEFAULT_SIP_MB;
    }

    public static int neededSipMb(Player player, DrinkDefinition def) {
        var thirstOpt = player.getCapability(com.haephestus.immersiveHealth.capabilities.ThirstProvider.THIRST).resolve();
        if (thirstOpt.isEmpty()) return def.sipMb > 0 ? def.sipMb : DEFAULT_SIP_MB;
        var thirst = thirstOpt.get();
        double deficitL = Math.max(0.0, com.haephestus.immersiveHealth.sim.BodyVolumes.NOMINAL_TOTAL - thirst.getTotalWater() - thirst.getGutWater());
        int needMb = (int) Math.ceil(deficitL * 1000.0);
        if (needMb <= 0) return 0;
        int maxSip = def.sipMb > 0 ? def.sipMb : DEFAULT_SIP_MB;
        return Math.min(maxSip, needMb);
    }

    public static int sipAmountMb(Player player, ItemStack stack, DrinkDefinition def) {
        int available = availableAmountMb(stack, def);
        if (available <= 0) return 0;
        int need = neededSipMb(player, def);
        if (need <= 0) return 0;
        return Math.min(available, need);
    }

    public static double hydrationUnitsForMb(int mb) {
        // 1 hydration unit = 0.42L = 420mB.
        return (mb / 420.0);
    }

    public static double hydrationUnitsForSip(DrinkDefinition def, int sipMb) {
        // Preserve legacy config semantics when hydration was authored per sip/charge.
        if (def.hydration > 0 && def.capacity > 0 && def.volumeMb > 0) {
            double legacySipMb = (double) def.volumeMb / (double) Math.max(1, def.capacity);
            if (legacySipMb > 0) return def.hydration * (sipMb / legacySipMb);
        }
        return hydrationUnitsForMb(sipMb);
    }

    public static boolean isImmersiveGearBottleStack(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && isImmersiveGearBottle(id);
    }

    public static boolean isIhWaterBottleStack(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id != null && isIhWaterBottle(id);
    }

    public static int igAmountMb(ItemStack stack) { return getIgAmountMb(stack); }
    public static String igWater(ItemStack stack) { return getIgWater(stack); }
    public static int igCapacityMb() { return IG_BOTTLE_CAPACITY_MB; }

    /** Debug/diagnostic dump of what actually loaded, for answering "my drink does nothing". */
    public static String describeLoaded() {
        var map = definitions();
        return map.size() + " drink(s): "
                + String.join(", ", map.keySet().toArray(String[]::new));
    }
}