package com.haephestus.immersiveHealth.nutrition;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import com.haephestus.immersiveHealth.ImmersiveHealth;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * The runtime half of recipe-based nutrition derivation (D-075): given an item, find a recipe
 * that produces it, turn its ingredients into {@link MealDeriver.Contribution}s, and cache the
 * result.
 *
 * <p><b>Not unit testable, and honestly so.</b> {@link RecipeManager}, {@link Ingredient} and
 * {@link BuiltInRegistries} are all registry-bound; this class is a thin resolver over them and
 * every decision that is <i>policy</i> lives in {@link MealDeriver}, which IS tested. What lives
 * here is plumbing: type selection, container exclusion, candidate selection, recursion.
 *
 * <h2>Decisions the caller needs to see</h2>
 * <ul>
 *   <li><b>Handled recipe types:</b> crafting, smelting, smoking, campfire cooking, and Farmer's
 *       Delight's cooking type when that mod is present (looked up by registry string — this mod
 *       never imports {@code farmersdelight}). Everything else — including Butchery's display-only
 *       grinder recipes, whose ingredient lists are JEI theatre built on placeholder tags — is out
 *       of scope.</li>
 *   <li><b>Heat marking:</b> smelting/smoking/campfire/pot outputs are "cooked", so
 *       {@link MealDeriver#COOKED_VITAMIN_C_RETENTION} applies to their derived vitamin C.</li>
 *   <li><b>Containers are skipped:</b> an ingredient whose candidates carry no nutrition row and
 *       no food properties (bowl, bottle, a seasoning) is skipped. It neither voids nor
 *       contributes.</li>
 *   <li><b>Ingredients may themselves derive.</b> FD's sandwiches demand {@code forge:cooked_bacon}
 *       — an intermediate this table deliberately has no hand row for, because it SHOULD be
 *       derive-able from its own smoking recipe. So an edible candidate with no static row is
 *       derived recursively, with a cycle guard: a recipe graph that would re-enter an in-flight
 *       item treats that ingredient as unknown (voiding the recipe) rather than looping forever.</li>
 *   <li><b>A food with no row even after that attempt voids the recipe:</b> an edible of unknown
 *       content cannot sit in a claimed column, so the meal stays table-less.</li>
 *   <li><b>Candidate selection:</b> for tag ingredients (FD's {@code forge:crops/...}), the row
 *       comes from the first candidate item that has one, vanilla candidates preferred — so
 *       {@code forge:raw_beef} reads vanilla beef even when Butchery's cuts are tag members too.</li>
 *   <li><b>Binding self-heals:</b> {@link #onServerReload()} runs at every resource reload, but a
 *       reload can fire before the server handle is reachable. {@link #lookup} retries the bind on
 *       demand and logs clearly when it never managed to — a tooltip that shows nothing must be
 *       attributable.</li>
 * </ul>
 */
public final class DerivedNutrition {

    /** Negative-cache sentinel: derivation was attempted and correctly produced nothing. */
    private static final NutritionValues.Values VOID = NutritionValues.Values.NONE;

    private static final ResourceLocation DELIGHT_COOKING =
            new ResourceLocation("farmersdelight", "cooking");

    // FD's cutting board: feast slicing (roast chicken into servings) and meat carving
    // (chicken into cuts) are real JSON recipes, not block code. Without this type in the set,
    // every serving/slice item reports no nutrition — reproduced live in-world.
    private static final ResourceLocation DELIGHT_CUTTING =
            new ResourceLocation("farmersdelight", "cutting");

    private static final Set<RecipeType<?>> COOKED_TYPES = Set.of(
            RecipeType.SMELTING, RecipeType.SMOKING, RecipeType.CAMPFIRE_COOKING);

    /** Replaced wholesale on every resource reload; read on the hot eat/tooltip path. */
    private static volatile RecipeManager manager;

    /** The server's registry access, bound alongside the manager for result-item reads. */
    private static volatile RegistryAccess registryAccess;

    /** Derived rows by item key, and {@code NONE} for attempted-but-void. */
    private static final Map<String, NutritionValues.Values> CACHE = new ConcurrentHashMap<>();

    /** Items currently being derived on this thread — a re-entry is a cycle, not a second call. */
    private static final ThreadLocal<Set<String>> IN_PROGRESS =
            ThreadLocal.withInitial(HashSet::new);

    private static final AtomicBoolean WARNED_UNBOUND = new AtomicBoolean(false);

    private DerivedNutrition() {}

    /**
     * Called from the server resource-reload hook. Re-binds the recipe manager and drops the
     * cache, so derived rows always reflect the pack that is actually loaded — a datapack that
     * adds or corrects recipes must change what derivation says, not survive on a stale answer.
     */
    public static void onServerReload() {
        var server = ServerLifecycleHooks.getCurrentServer();
        manager = server == null ? null : server.getRecipeManager();
        registryAccess = server == null ? null : server.registryAccess();
        CACHE.clear();
        HANDLED_TYPES = null;
        if (manager != null) {
            ImmersiveHealth.LOGGER.info(
                    "[ImmersiveHealth] Recipe derivation bound to server recipe manager (cache cleared).");
        } else {
            // Not fatal — lookup self-heals — but the log must say why a bind was skipped.
            ImmersiveHealth.LOGGER.warn(
                    "[ImmersiveHealth] No running server at reload: recipe derivation unbound for now.");
        }
    }

    /** Derived row for the item, or {@code null} when no recipe can produce a row for it. */
    public static NutritionValues.Values lookup(Item item) {
        RecipeManager m = manager;
        if (m == null) {
            // The very first datapack load can fire the bind before the server handle exists.
            // Retry here rather than staying unbound for the whole session.
            onServerReload();
            m = manager;
            if (m == null) {
                if (WARNED_UNBOUND.compareAndSet(false, true)) {
                    ImmersiveHealth.LOGGER.warn(
                            "[ImmersiveHealth] Recipe derivation has never bound to a server — derived food rows are absent until a world loads.");
                }
                return null;
            }
        }
        String key = NutritionValues.key(item);
        final RecipeManager bound = m;
        NutritionValues.Values cached = CACHE.computeIfAbsent(key, k -> {
            NutritionValues.Values derived = derive(bound, item);
            // A map cannot hold null: record the void explicitly so the attempt doesn't rerun.
            return derived == null ? VOID : derived;
        });
        return VOID.equals(cached) ? null : cached;
    }

    /** Attempts every handled recipe type; the first derivable result wins. */
    private static NutritionValues.Values derive(RecipeManager m, Item item) {
        Set<String> visiting = IN_PROGRESS.get();
        String key = NutritionValues.key(item);
        if (!visiting.add(key)) return null; // cycle: refuse, do not loop
        try {
            return deriveAcrossTypes(m, item);
        } finally {
            visiting.remove(key);
        }
    }

    private static NutritionValues.Values deriveAcrossTypes(RecipeManager m, Item item) {
        for (RecipeType<?> type : handledTypes()) {
            // byType is private in this mapping; getAllRecipesFor is the public shape of it.
            // A raw RecipeType erases the list element, hence the per-item cast.
            for (Object entry : m.getAllRecipesFor((RecipeType) type)) {
                Recipe<?> recipe = (Recipe<?>) entry;
                ItemStack result = recipe.getResultItem(registryAccess);
                if (result == null || result.isEmpty() || !result.getItem().equals(item)) continue;
                List<MealDeriver.Contribution> foods = contributions(m, recipe);
                if (foods == null) continue;
                NutritionValues.Values val = MealDeriver.derive(foods,
                        Math.max(result.getCount(), 1), isCooked(recipe.getType()));
                if (val != null) {
                    ImmersiveHealth.LOGGER.debug(
                            "[ImmersiveHealth] Derived nutrition for {} from {} recipe {} ({} ingredients).",
                            key(item), BuiltInRegistries.RECIPE_TYPE.getKey(type),
                            recipe.getId(), foods.size());
                    return val;
                }
            }
        }
        return null;
    }

    /**
     * Turns a recipe's ingredient list into contributions, or {@code null} when the recipe is
     * voided by an edible whose content is unknown even after a recursive derivation attempt.
     * Repeated ingredient entries are repeated contributions — a sandwich that names two eggs
     * contains two eggs.
     */
    private static List<MealDeriver.Contribution> contributions(RecipeManager m, Recipe<?> recipe) {
        List<MealDeriver.Contribution> foods = new ArrayList<>();
        for (Ingredient ingredient : recipe.getIngredients()) {
            ItemStack[] candidates = ingredient.getItems();
            if (candidates.length == 0) return null; // matches nothing (a placeholder tag)

            NutritionValues.Values row = resolve(m, candidates);
            if (row == VOID) return null;      // edible of unknown content: the meal is unclaimable
            if (row != null) {                 // a container contributes nothing and changes nothing
                foods.add(new MealDeriver.Contribution(row, 1));
            }
        }
        return foods;
    }

    /**
     * The row for an ingredient, or {@link #VOID} when an edible candidate has no row anywhere —
     * direct or derived — and so its content is unknown; or {@code null} when only non-food
     * candidates appear (container: skip).
     *
     * <p>Candidate order: vanilla rows first (family tags like {@code forge:raw_beef} read the
     * vanilla values even when a meat mod's cuts are tag members), then any direct row, then a
     * recursive derivation for an edible that has neither — FD's sandwiches demand cooked
     * intermediates this table deliberately never hand-writes.
     */
    private static NutritionValues.Values resolve(RecipeManager m, ItemStack[] candidates) {
        NutritionValues.Values direct = resolveIngredientRow(candidates);
        if (direct != null) return direct;

        boolean sawFood = false;
        for (int pass = 0; pass < 2; pass++) {
            for (ItemStack candidate : candidates) {
                boolean vanilla = BuiltInRegistries.ITEM.getKey(candidate.getItem())
                        .getNamespace().equals("minecraft");
                if (pass == 0 && !vanilla) continue;
                if (candidate.getItem().getFoodProperties() == null) continue; // vessel: skip
                sawFood = true;

                String key = NutritionValues.key(candidate.getItem());
                NutritionValues.Values deep = CACHE.computeIfAbsent(key, k -> {
                    NutritionValues.Values derived = derive(m, candidate.getItem());
                    return derived == null ? VOID : derived;
                });
                if (deep != VOID) return deep;
            }
        }
        return sawFood ? VOID : null;
    }

    /**
     * The direct row for an ingredient: a vanilla-namespace candidate with a row wins outright,
     * then the first candidate that has a row at all; {@code null} when no candidate has one.
     */
    private static NutritionValues.Values resolveIngredientRow(ItemStack[] candidates) {
        // Pass 1: vanilla row; pass 2: any row. Two passes keep the policy above true even when
        // a modded candidate precedes the vanilla one in the tag.
        for (int pass = 0; pass < 2; pass++) {
            for (ItemStack candidate : candidates) {
                boolean vanilla = BuiltInRegistries.ITEM.getKey(candidate.getItem())
                        .getNamespace().equals("minecraft");
                if (pass == 0 && !vanilla) continue;
                NutritionValues.Values row =
                        NutritionValues.byKey(NutritionValues.key(candidate.getItem()));
                if (row != VOID && row.knowsAnything()) return row;
            }
        }
        return null;
    }

    private static String key(Item item) {
        return NutritionValues.key(item);
    }

    private static boolean isCooked(RecipeType<?> type) {
        if (COOKED_TYPES.contains(type)) return true;
        return DELIGHT_COOKING.equals(BuiltInRegistries.RECIPE_TYPE.getKey(type));
    }

    /** Computed once per bind, not per derive attempt: the bind log is a bind log. */
    private static volatile List<RecipeType<?>> HANDLED_TYPES;

    private static List<RecipeType<?>> handledTypes() {
        List<RecipeType<?>> cached = HANDLED_TYPES;
        if (cached != null) return cached;
        return computedTypes();
    }

    /**
     * All recipe types this resolver reads: the standard four, plus FD's pot AND cutting board
     * when present. Modded types are looked up in BOTH the vanilla builtin registry and Forge's
     * own, because mods register RecipeTypes through DeferredRegister and which backing registry
     * the instance lands in has differed across Forge versions; missing one would silently drop
     * every cooking-pot meal or cut slice — the exact symptoms reported live.
     */
    private static List<RecipeType<?>> computedTypes() {
        List<RecipeType<?>> types = new ArrayList<>(List.of(
                RecipeType.CRAFTING, RecipeType.SMELTING, RecipeType.SMOKING,
                RecipeType.CAMPFIRE_COOKING));
        for (ResourceLocation modded : List.of(DELIGHT_COOKING, DELIGHT_CUTTING)) {
            RecipeType<?> type = BuiltInRegistries.RECIPE_TYPE.get(modded);
            if (type == null) {
                type = net.minecraftforge.registries.ForgeRegistries.RECIPE_TYPES
                        .getValue(modded);
            }
            if (type != null) {
                ImmersiveHealth.LOGGER.info("[ImmersiveHealth] {} recipes will derive nutrition.", modded);
                types.add(type);
            } else {
                ImmersiveHealth.LOGGER.info(
                        "[ImmersiveHealth] No {} recipe type in this pack: its outputs keep no derived nutrition (other types still scan).",
                        modded);
            }
        }
        List<RecipeType<?>> computed = List.copyOf(types);
        HANDLED_TYPES = computed;
        return computed;
    }
}
