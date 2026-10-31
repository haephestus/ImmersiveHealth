package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.sim.disease.Disease;
import com.haephestus.immersiveHealth.sim.disease.TreatmentClass;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Binds each {@link TreatmentClass} to the medicine item that delivers it, so the information
 * board can show real items where upstream hardcoded one per disease.
 *
 * <p><b>Why this is a separate, content-layer class.</b> {@code TreatmentClass}'s own javadoc
 * says which concrete item is "an antibiotic" is content-layer (and eventually datapack) business,
 * not a model fact — the sim only knows the <em>class</em>. The board therefore cannot read this
 * off the disease; the mapping has to live somewhere, and putting it here keeps the model clean
 * and gives the eventual datapack binding one place to replace.
 *
 * <p><b>The cure entries are wired; two classes are not cures.</b> A dose of a medication whose
 * {@link com.haephestus.immersiveHealth.content.medication.MedicationType} maps to a
 * {@link TreatmentClass} is handed to {@code DiseaseFramework.treat}, so {@link #BY_CLASS}'s
 * {@code ANTIBIOTIC} and {@code ANTIVIRAL} entries are real cures: taking the broad-spectrum
 * antibiotic clears a bacterial condition (a wound infection, cholera, dysentery), and ribavirin
 * clears influenza. {@code ANTISEPTIC} is deliberately absent — an antiseptic is topical, it
 * <em>prevents</em> an incubating wound infection on the region it cleans
 * ({@link DiseaseFramework#preventWoundInfection}) rather than curing an established one, and no
 * disease lists the class, so the board would never screen it anyway. {@code SYMPTOMATIC} is a
 * no-op against an illness by design — it is not a cure for any cause, and a fever reducer must
 * not shorten influenza. {@code SURGICAL} is still a placeholder — {@code surgicalinstruments} is
 * registered but has no behaviour, so the board names the medicine the model wants without
 * claiming it can be used.
 *
 * <p><b>Two classes are deliberately unmapped today.</b> {@code ANTIPARASITIC} has no item,
 * and {@code RADIOPROTECTANT} has no disease — potassium iodide (radiationbottle) and the
 * fester-blocker syringes already deliver it, but no radiation-sickness disease lists it yet,
 * so the board never screens the class. {@code PARASITIC}, {@code NEOPLASTIC} and
 * {@code ENVIRONMENTAL} diseases are not in the shipped registry either; mapped the moment
 * both an item and a disease exist.
 */
public final class DiseaseMedicine {

    /** The detail screen's medicine panel has three slots, as upstream's did. */
    public static final int SLOTS = 3;

    private static final Map<TreatmentClass, RegistryObject<Item>> BY_CLASS =
            new EnumMap<>(TreatmentClass.class);

    static {
        BY_CLASS.put(TreatmentClass.ANTIBIOTIC, ModItems.BROADSPECTRUMANTIBIOTICSINJECTION);
        BY_CLASS.put(TreatmentClass.ANTIVIRAL, ModItems.RIBAVIRININJECTION);
        BY_CLASS.put(TreatmentClass.ANTIDOTE, ModItems.ZOMBICIDEANTISERUMSYRINGE);
        BY_CLASS.put(TreatmentClass.SURGICAL, ModItems.SURGICALINSTRUMENTS);
        // Potassium iodide: the radioprotectant arm. It is a single drug that does two
        // things — blocks radioactive iodine uptake (radiation) and swabs a wound to stop it
        // festering (the fester-blocker syringes) — so the fester items and the radiation
        // bottle share one substance and one class rather than two separate ones.
        BY_CLASS.put(TreatmentClass.RADIOPROTECTANT, ModItems.RADIATIONBOTTLE);
        // No ANTISEPTIC entry: the tape prevents, it does not cure, and no cause lists the class —
        // so the board would never screen it. The map deliberately names no item for a class it
        // cannot offer as medicine, exactly as it has no NUTRITIONAL entry (no such item exists).
        // Metronidazole (oral liquid) is the treatment for dysentery's parasitic form.
        BY_CLASS.put(TreatmentClass.ANTIPARASITIC, ModItems.METRONIDAZOLE_ORALLIQUIDBOTTLE);
        BY_CLASS.put(TreatmentClass.SYMPTOMATIC, ModItems.IBUPROFEN);
    }

    private DiseaseMedicine() {}

    /**
     * The medicine items for one disease's treatment set, in {@link TreatmentClass} order and
     * without duplicates, capped at {@link #SLOTS}. A class with no item is skipped silently —
     * see the class comment on why that is the honest behaviour rather than a gap to paper over.
     */
    public static List<ItemStack> forDisease(Disease disease) {
        List<TreatmentClass> classes = new ArrayList<>(disease.treatableBy());
        classes.sort(Comparator.comparingInt(Enum::ordinal));

        List<ItemStack> out = new ArrayList<>();
        for (TreatmentClass kind : classes) {
            RegistryObject<Item> item = BY_CLASS.get(kind);
            if (item == null) {
                continue;
            }
            ItemStack stack = new ItemStack(item.get());
            boolean duplicate = false;
            for (ItemStack existing : out) {
                if (existing.is(stack.getItem())) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                out.add(stack);
            }
            if (out.size() >= SLOTS) {
                break;
            }
        }
        return out;
    }

    /**
     * Whether the player is carrying any of the given medicines.
     *
     * <p>This is the port of upstream's {@code ItemdetectProcedure}. It reads the player's own
     * inventory, which the client holds, so the board stays client-side and needs no payload.
     * The main inventory and hotbar are both covered by {@code Inventory#items}.
     */
    public static boolean carries(Player player, List<ItemStack> medicines) {
        if (medicines.isEmpty()) {
            return false;
        }
        for (ItemStack slot : player.getInventory().items) {
            if (slot.isEmpty()) {
                continue;
            }
            for (ItemStack medicine : medicines) {
                if (slot.is(medicine.getItem())) {
                    return true;
                }
            }
        }
        return false;
    }
}
