package com.haephestus.immersiveHealth.content.medication;

import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.Injury;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.capabilities.WoundType;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.ArrayList;
import java.util.List;

/**
 * The dosage guard every coagulant self-administration passes through.
 *
 * <p><b>Why a log and not a capability.</b> The overdose window exists across sessions —
 * a player who relogs to shake a "clotting lag" must not escape it — so the state lives in
 * {@code player.getPersistentData()}, which is persisted with the player file. It is not an
 * {@link Injury} field because it is not an injury: it is the <em>dosing record</em> that
 * decides when the next dose turns harmful, and it belongs to the same layer as the drugs
 * themselves.
 *
 * <p><b>The rule: three doses, ten minutes, per drug.</b> Before that, a dose is a dose and
 * the body tolerates it; at and after the fourth dose in the window, the record says the
 * chemistry has outrun the body, and the dose lands as an overdose with the drug's own
 * complication. The window is sliding (old timestamps are pruned), per drug (they are
 * opposites — redosing one does not worsen the other), and creative players are exempt
 * (an insta-build body is testing, not living).
 */
public final class OverdoseGuard {

    /** How far back the log reaches, in ticks (ten minutes). */
    public static final int WINDOW_TICKS = 10 * 60 * 20;

    /** Doses tolerated inside the window before the next one is an overdose. */
    public static final int LIMIT = 3;

    /** The persistent-data compound the log lives under, namespaced to the mod. */
    static final String ROOT_KEY = "ImmersiveHealthCoagulants";

    private OverdoseGuard() {
    }

    /**
     * Records a dose that is about to land and says whether it pushes past the limit.
     *
     * <p>Call <em>before</em> applying the drug's effect. {@code false} means "treat
     * normally": the dose was logged and the caller proceeds. {@code true} means the caller
     * must also call {@link #punish} — the failure mode is on top of the dose, not instead
     * of it: a real fourth dose in ten minutes does the drug's work <em>and</em> does the
     * microclot damage.
     */
    public static boolean attempt(Player player, CoagulantKind kind) {
        if (player.getAbilities().instabuild) {
            return false;
        }
        CompoundTag root = log(player);
        long now = player.level().getGameTime();
        long[] doses = root.getLongArray(kind.key());

        long oldestAllowed = now - WINDOW_TICKS;
        List<Long> fresh = new ArrayList<>();
        for (long tick : doses) {
            if (tick >= oldestAllowed) {
                fresh.add(tick);
            }
        }

        if (fresh.size() >= LIMIT) {
            // A refused record: the failed attempt changes nothing the next attempt reads,
            // so pushing repeatedly does not launder the window.
            return true;
        }

        fresh.add(now);
        long[] written = new long[fresh.size()];
        for (int i = 0; i < fresh.size(); i++) {
            written[i] = fresh.get(i);
        }
        root.putLongArray(kind.key(), written);
        player.getPersistentData().put(ROOT_KEY, root);
        return false;
    }

    /** The overdose complication: the harm the limit exists to prevent. */
    public static void punish(Player player, CoagulantKind kind) {
        if (kind.isProcoagulant()) {
            // Microclots: the blood has clotted where it should flow. Hurt straight away —
            // a clot does not wait politely — and leave the nausea, because the player should
            // feel it came from the dose and not from the environment.
            player.hurt(player.damageSources().generic(), 4.0F);
            player.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0));
        } else {
            // Spontaneous internal bleeding: the blood will not close anything. One region,
            // chosen at random as real spontaneous bleeds are, opened and left to drain.
            Injury injury = player.getCapability(InjuryProvider.INJURY).orElse(null);
            if (injury != null) {
                BodyRegion region = randomRegion(player.getRandom());
                injury.get(region).addWound(WoundType.INTERNAL);
                injury.get(region).setBleeding(0.35F);
            }
        }
        player.displayClientMessage(Component.translatable(
                "message.immersivehealth.coagulant.overdose." + kind.key())
                .withStyle(ChatFormatting.DARK_RED), false);
    }

    private static BodyRegion randomRegion(RandomSource random) {
        BodyRegion[] regions = BodyRegion.values();
        return regions[random.nextInt(regions.length)];
    }

    /** The (possibly newly created) log compound on the player's persistent data. */
    private static CompoundTag log(Player player) {
        return player.getPersistentData().getCompound(ROOT_KEY);
    }
}
