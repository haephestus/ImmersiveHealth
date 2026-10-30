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
        return def;
    }

    /**
     * Charges remaining in this stack, for a container.
     *
     * <p>A container that has never been drunk from reads as full. A non-container reads as
     * {@link DrinkDefinition#capacity}, which for the default of 1 is the single drink it gives.
     */
    public static int charges(ItemStack stack, DrinkDefinition def) {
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
        if (!def.isContainer()) return false; // vanilla handles the shrink

        int left = charges(stack, def) - 1;
        var tag = stack.getOrCreateTagElement(DrinkParser.NBT_NAMESPACE);

        if (left <= 0) {
            // Last charge. If the author named a replacement, hand one back; otherwise the
            // container simply stops working.
            if (def.emptiesInto != null && !def.emptiesInto.isBlank()) {
                ResourceLocation next = new ResourceLocation(def.emptiesInto);
                Item item = BuiltInRegistries.ITEM.get(next);
                if (item != null && item != Items.AIR) {
                    stack.shrink(1);
                    if (!player.getInventory().add(new ItemStack(item))) {
                        // Inventory full: dropping it keeps the item from being deleted, which
                        // is the one thing a "drink the last sip" action must never do.
                        player.drop(new ItemStack(item), false);
                    }
                    return true;
                }
                LOGGER.warning("emptiesInto '" + def.emptiesInto + "' is not a real item id");
            }
            tag.remove(DrinkParser.NBT_CHARGES);
            stack.shrink(1);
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
        // Water plus its osmotic load. The drink's electrolytes decide whether the water is held or
        // excreted (Electrolytes); a drink with none passes 0.0 and dilutes as before.
        player.getCapability(ThirstProvider.THIRST).ifPresent(thirst ->
                Hydration.drink(thirst, def.hydration, def.soluteUnits()));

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
        double chance = def.sicknessChance(baseSicknessChance);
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

    /** Debug/diagnostic dump of what actually loaded, for answering "my drink does nothing". */
    public static String describeLoaded() {
        var map = definitions();
        return map.size() + " drink(s): "
                + String.join(", ", map.keySet().toArray(String[]::new));
    }
}