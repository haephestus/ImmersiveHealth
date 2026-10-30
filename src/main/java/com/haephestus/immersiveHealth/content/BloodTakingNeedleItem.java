package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.capabilities.Ailments;
import com.haephestus.immersiveHealth.capabilities.AilmentsProvider;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Micronutrients;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.content.DiseaseFramework;
import com.haephestus.immersiveHealth.sim.BloodDraw;
import com.haephestus.immersiveHealth.sim.BloodPanel;
import com.haephestus.immersiveHealth.sim.disease.Host;
import com.haephestus.immersiveHealth.sim.disease.Syndrome;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Draws a blood sample. First step of the examination loop:
 *
 * <pre>
 *   needle (use)  ->  blood sample  ->  examination table (insert)  ->  BloodPanel screen
 * </pre>
 *
 * <p><b>The needle becomes the sample.</b> Using it replaces the held stack in the hand rather
 * than consuming it and handing out a new item, so the tool and its product are the same object
 * at every instant. What stops unlimited free diagnosis is the volume cost in {@link BloodDraw},
 * not durability — a needle you have to repair every ten seconds reads as a chore to be
 * optimised around, whereas a body that costs circulating volume to sample is a reason to batch
 * your checks.
 *
 * <p>This mirrors H&D's {@code BloodtakingneedleItem}, which also runs a procedure from
 * {@code use} without shrinking itself. The rules live in {@code sim.BloodDraw} rather than here
 * so they can be tested without a Minecraft runtime; this class is only the adapter.
 */
public class BloodTakingNeedleItem extends Item {

    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT);

    public BloodTakingNeedleItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(held, true);
        }

        var thirst = player.getCapability(ThirstProvider.THIRST).orElse(null);
        if (!BloodDraw.draw(thirst)) {
            // Refused in sim.BloodDraw, not here, so the affordability rule has exactly one
            // implementation. Creative mode is charged too: it costs nothing to give a creative
            // player the sample they could already spawn, and leaving creative uncharged would
            // make the cost untestable in a normal world.
            player.displayClientMessage(
                    Component.translatable("message.immersivehealth.blood_draw_too_weak"), true);
            return InteractionResultHolder.fail(held);
        }

        // The needle *becomes* the sample: the held stack is replaced in the hand rather than
        // consumed and re-added from the inventory. That is the whole loop fix. The previous
        // shrink-then-add needed an inventory.add() that could fail, and when it did the player
        // had already paid the protein and watched the sample hit the floor — a paid-for draw
        // with nothing to show for it, recoverable only by fishing it out of a drop. Replacing
        // in the hand cannot fail, so the drop path and the whole failure mode go away with it.
        held.shrink(player.getAbilities().instabuild ? 0 : 1);

        // A partial needle stack goes back to the inventory; the sample occupies the hand.
        // In creative nothing was shrunk, so the player keeps the needle.
        ItemStack remainder = held.copy();
        if (!remainder.isEmpty() && !player.getInventory().add(remainder)) {
            player.drop(remainder, false);
        }

        ItemStack sample = new ItemStack(ModItems.BLOODSAMPLES.get());
        var nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        var micros = player.getCapability(MicronutrientProvider.MICRONUTRIENTS).orElse(null);
        // Hydration is captured too. The nutrition screen's MOISTURE row reads the sample like
        // every other row, and it cannot be reconstructed after the fact: a sample drawn while
        // parched is the only record that the draw happened parched.
        var hydration = player.getCapability(ThirstProvider.THIRST).orElse(null);
        // Body composition is captured with the rest: mass and BMI are readings of the body at
        // the moment of the draw, and like hydration they cannot be reconstructed afterwards.
        var composition = player.getCapability(com.haephestus.immersiveHealth.capabilities.BodyCompositionProvider.BODY_COMPOSITION).orElse(null);
        // Injury is captured for its radiation reading: the alienation gauge must report the body
        // at the moment of the draw, like every other number on the sample (D-033).
        var injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (nutrition != null && micros != null) {
            BloodPanel panel = BloodPanel.from(nutrition, micros, hydration,
                    activeSyndromes(player, nutrition, micros), composition, injury);
            BloodPanelCodec.writeSample(sample, panel);
        }
        name(sample, player);

        // 1.20.1's InteractionResultHolder has no successInHand (that arrived in a later
        // version), so the hand is written explicitly rather than relying on the caller to
        // honour the returned stack.
        player.setItemInHand(hand, sample);
        return InteractionResultHolder.success(sample);
    }

    /**
     * The body's active syndromes at the moment of the draw, keyed by id.
     *
     * <p>The panel is a snapshot, so the disease readout must be frozen onto the sample here
     * rather than re-read when the examination table opens: a sample drawn before an infection
     * took hold has to keep reporting the body it was drawn from. The engine's full
     * {@code syndromes()} is used, so deficiency syndromes are captured alongside seeded ones.
     *
     * <p>All three host capabilities are required. If any is absent the map is empty and the
     * sample carries no disease, the same honest absence the null-hydration MOISTURE row uses —
     * better a blank reading than a fabricated one.
     */
    private static Map<String, Double> activeSyndromes(Player player, Nutrition nutrition,
                                                       Micronutrients micros) {
        Ailments ailments = player.getCapability(AilmentsProvider.AILMENTS).orElse(null);
        Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
        if (ailments == null || injury == null) {
            return Map.of();
        }
        Map<Syndrome, Double> active = DiseaseFramework.engine()
                .syndromes(ailments.state(), Host.of(nutrition, micros, injury));
        if (active.isEmpty()) {
            return Map.of();
        }
        Map<String, Double> byId = new LinkedHashMap<>();
        active.forEach((syndrome, severity) -> byId.put(syndrome.id(), severity));
        return byId;
    }

    /**
     * Names a sample after its donor and the moment it was drawn.
     *
     * <p>A lab label, not flavour: {@code Steve 2026-10-04 11:11 EDT}. Two practical reasons it
     * has to be on the stack rather than derived at display time. A sample outlives the session
     * that made it, so "collected when this was picked up" is a different and wrong answer; and
     * two samples drawn minutes apart must be distinguishable, which a bare item name cannot do.
     *
     * <p><b>Timezone caveat.</b> This is the JVM's zone, which is the player's own PC in
     * singleplayer and LAN but the <em>server's</em> zone on a dedicated host. Making it the
     * player's true zone needs the client to send its UTC offset with the draw, which is a
     * protocol change and is not done here.
     */
    private static void name(ItemStack sample, Player player) {
        String who = player.getGameProfile().getName();
        ZoneId zone = ZoneId.systemDefault();
        String when = LocalDateTime.now().format(TIMESTAMP);
        String tz = zone.getDisplayName(TextStyle.SHORT, Locale.ROOT);
        sample.setHoverName(Component.literal(who + " " + when + " " + tz));
    }
}
