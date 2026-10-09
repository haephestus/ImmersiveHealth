package com.haephestus.immersiveHealth.content;

import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Consistency checks for the item/tab split, run once at client setup.
 *
 * <p><b>Why this exists.</b> The working/staged split is maintained by hand — one line in
 * {@code ModItems} and one in each tab's {@code displayItems}. That is the right mechanism
 * (auto-collecting from the registry is what let inert content masquerade as working), but
 * it is a mechanism that can drift: an item registered and forgotten appears nowhere, or an
 * item listed in both tabs appears twice. Both are invisible until a player reports a
 * missing icon, which is exactly how the original bug reached you.
 *
 * <p>So the invariants are asserted at startup instead. Every registered item must appear
 * in exactly one tab, and no tab may list an item that is not registered.
 *
 * <p>Deliberately throwing rather than logging: a drifted tab list is a build-order bug that
 * produces a wrong client with no crash, and that is worse than a loud failure in dev. The
 * check is cheap — one pass over the item registry at client setup.
 */
public final class IHContentChecks {

    private IHContentChecks() {
    }

    /**
     * @param working items listed in the {@code hospital} tab
     * @param staged  items listed in the {@code staged} tab
     * @param hidden  registered items that exist only to be referenced (tab icons);
     *                exempt from the reachability invariant, but must still be registered
     */
    public static void verifyTabs(List<Item> working, List<Item> staged, List<Item> hidden) {
        List<String> problems = new ArrayList<>();

        Set<Item> inWorking = new LinkedHashSet<>(working);
        Set<Item> inStaged = new LinkedHashSet<>(staged);
        Set<Item> inHidden = new LinkedHashSet<>(hidden);

        // An item in both tabs shows up twice in the creative screen.
        for (Item item : inWorking) {
            if (inStaged.contains(item)) {
                problems.add("in both tabs: " + name(item));
            }
        }

        // Every registered mod item must be reachable, or it is invisible content.
        // Tab icons are the deliberate exception: they exist to be referenced, not picked up.
        for (Item item : ModItems.all()) {
            if (!inWorking.contains(item) && !inStaged.contains(item) && !inHidden.contains(item)) {
                problems.add("registered but in no tab: " + name(item));
            }
        }

        // A tab entry with no registry object resolves to an empty stack in-game.
        for (Item item : inWorking) {
            if (!ModItems.all().contains(item)) {
                problems.add("listed in hospital but not registered: " + name(item));
            }
        }
        for (Item item : inStaged) {
            if (!ModItems.all().contains(item)) {
                problems.add("listed in staged but not registered: " + name(item));
            }
        }
        for (Item item : inHidden) {
            if (!ModItems.all().contains(item)) {
                problems.add("listed as hidden but not registered: " + name(item));
            }
        }

        if (!problems.isEmpty()) {
            throw new IllegalStateException(
                    "ImmersiveHealth tab/content mismatch:\n  " + String.join("\n  ", problems));
        }
    }

    private static String name(Item item) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
    }
}
