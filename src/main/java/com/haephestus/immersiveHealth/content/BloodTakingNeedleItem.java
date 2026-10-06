package com.haephestus.immersiveHealth.content;

import com.haephestus.immersiveHealth.capabilities.MicronutrientProvider;
import com.haephestus.immersiveHealth.capabilities.Nutrition;
import com.haephestus.immersiveHealth.capabilities.NutritionProvider;
import com.haephestus.immersiveHealth.capabilities.ThirstProvider;
import com.haephestus.immersiveHealth.sim.BloodDraw;
import com.haephestus.immersiveHealth.sim.BloodPanel;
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
import java.util.Locale;

/**
 * Draws a blood sample. First step of the examination loop:
 *
 * <pre>
 *   needle (use)  ->  blood sample  ->  examination table (insert)  ->  BloodPanel screen
 * </pre>
 *
 * <p><b>The needle becomes the sample.</b> Using it replaces the held stack in the hand rather
 * than consuming it and handing out a new item, so the tool and its product are the same object
 * at every instant. What stops unlimited free diagnosis is the protein cost in {@link BloodDraw},
 * not durability — a needle you have to repair every ten seconds reads as a chore to be
 * optimised around, whereas a body that costs something to sample is a reason to batch your
 * checks.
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

        var nutrition = player.getCapability(NutritionProvider.NUTRITION).orElse(null);
        if (!BloodDraw.draw(nutrition)) {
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
        var micros = player.getCapability(MicronutrientProvider.MICRONUTRIENTS).orElse(null);
        // Hydration is captured too. The nutrition screen's MOISTURE row reads the sample like
        // every other row, and it cannot be reconstructed after the fact: a sample drawn while
        // parched is the only record that the draw happened parched.
        var hydration = player.getCapability(ThirstProvider.THIRST).orElse(null);
        if (nutrition != null && micros != null) {
            BloodPanel panel = BloodPanel.from(nutrition, micros, hydration);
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
