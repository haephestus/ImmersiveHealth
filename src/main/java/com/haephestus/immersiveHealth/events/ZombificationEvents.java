package com.haephestus.immersiveHealth.events;

import java.util.List;

import com.haephestus.immersivecore.api.event.InfectionEvent;
import com.haephestus.immersivecore.api.event.PlayerInfectedEvent;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import com.haephestus.immersiveHealth.ImmersiveHealth;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.content.DiseaseFramework;

/**
 * The zombification handover: ImmersiveZombies infects through Core, ImmersiveHealth
 * presents the physiology.
 *
 * <p><b>Two events, two responsibilities.</b> {@link PlayerInfectedEvent} is the packet itself
 * — committed transmission; here IH sets the incubation the config asks for and seeds its own
 * case so the body is sick during Core's countdown. {@link InfectionEvent} is the terminal
 * bell — Core fires it when its incubation completes, and ImmersiveZombies listens to run the
 * transformation. IH only cancels the bell when its own model says this body is NOT
 * infectable (already cured, or never seeded): a cure administered mid-course must also stop
 * the transformation even if the core-side clock was never reset, and a body IH has never
 * seeded must not be zombified on IH's watch.
 *
 * <p><b>IH does not run a second zombify timer.</b> Two ticks counting the same transformation
 * is how the death day and the fever peak drift apart. Core's clock is THE clock; IH mirrors
 * it into the case (IncubationRemaining, same value) and presents severity from that.
 */
@Mod.EventBusSubscriber(modid = ImmersiveHealth.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ZombificationEvents {

    private ZombificationEvents() {}

    /**
     * The committed infection packet: set the configured incubation, seed the IH case.
     *
     * <p>Pathogen filter: the packet's pathogen id is the sender's own vocabulary; only the
     * configured list (default {@code immersivehealth:infection}, the id Core's convenience
     * constructor uses when ImmersiveZombies does not name one) maps to zombification. Other
     * pathogens are left to whoever owns them — IH does not claim a disease it did not build.
     */
    @SubscribeEvent
    public static void onPlayerInfected(PlayerInfectedEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        if (!IHConfig.ENABLE_DISEASES.get()) return;

        List<? extends String> pathogens = IHConfig.ZOMBIFICATION_PATHOGENS.get();
        ResourceLocation pathogen = event.getPathogen();
        boolean ours = pathogens == null || pathogens.isEmpty()
                ? false
                : pathogens.contains(pathogen.toString());
        if (!ours) return;

        // One number, both clocks: the core keeps its own incubation (its listener acts on the
        // completion bell), and IH's case is seeded to match it exactly. Different bodies must
        // not disagree about what day the transformation comes.
        int incubation = (int) Math.round(
                IHConfig.ZOMBIFICATION_INCUBATION_DAYS.get() * 24000d);
        event.setIncubationTicks(incubation);

        DiseaseFramework.seedPathogen(player, incubation);
    }

    /**
     * The terminal bell: cancel it for any body IH's own model knows as non-infectable.
     *
     * <p>A body with no zombification case is either cured (the serum route, which wiped the
     * case) or was never seeded by IH at all. In both states the transformation must not
     * happen: cancelling is how a mid-course cure also stops the clock, and how IH stays the
     * authority over whether a body is sick.
     */
    @SubscribeEvent
    public static void onInfectionTerminal(InfectionEvent event) {
        if (!event.isInfected()) return;
        Player player = event.getEntity();
        if (player.level().isClientSide) return;
        if (!IHConfig.ENABLE_DISEASES.get()) {
            // The whole disease model is off: no packet was ever seeded, no physiology exists.
            event.setCanceled(true);
            return;
        }
        if (!DiseaseFramework.hasZombification(player)) {
            event.setCanceled(true);
        }
    }
}
