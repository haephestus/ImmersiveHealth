package com.haephestus.immersiveHealth.compat;

import java.lang.reflect.Method;
import java.util.stream.Stream;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;

import com.haephestus.immersiveHealth.ImmersiveHealth;

/**
 * SOFT (optional) integration with "Pollution of the Realms" (mod id {@code adpother}).
 *
 * <p>THE MODEL: adpother owns airborne pollution — carbon, sulfur and dust emitted by fuels,
 * accumulating in a chunk's air. ImmersiveHealth feeds that local pollution into the same
 * "inhaled toxicity" the Core air column produces, so a player standing in a polluted valley
 * takes lung damage exactly as one standing in a toxic mine shaft would. When adpother is
 * absent the reading is 0 and the atmosphere system behaves as if it did not exist.
 *
 * <p>WHY REFLECTION: IH must build and run with or without adpother, so a direct import would
 * crash when it is missing. The API is looked up by name at runtime and the whole thing no-ops
 * if it is not there — the same shape {@link ColdSweatCompat} uses.
 *
 * <p>VERIFIED against Pollution of the Realms (AdPother) 1.20.1-8.1.49.0:
 * <pre>
 *   com.endertech.minecraft.mods.adpother.pollution.WorldData
 *       public static EntityPollution getEntityPollution(Entity)
 *   com.endertech.minecraft.mods.adpother.pollution.AbstractPollution  (superclass of EntityPollution)
 *       public Stream&lt;PollutionInfo&gt; getInfos()
 *   com.endertech.minecraft.mods.adpother.pollution.PollutionInfo
 *       public double getFraction()   // quantity as a fraction of the biome's critical amount, 0..
 * </pre>
 *
 * <p>The reading is the sum of the fractions of every pollutant the entity is immersed in,
 * clamped to 0..1 — total inhaled load, not just the worst gas. Overlapping pollutants therefore
 * stack, which is the conservative reading.
 */
public final class PollutionCompat {

    public static final String MOD_ID = "adpother";
    private static final boolean LOADED = ModList.get().isLoaded(MOD_ID);

    private static boolean triedInit = false;
    private static Method getEntityPollution; // WorldData.getEntityPollution(Entity)
    private static Method getInfos;           // AbstractPollution.getInfos()
    private static Method getFraction;        // PollutionInfo.getFraction()

    private PollutionCompat() {}

    public static boolean isLoaded() {
        return LOADED;
    }

    private static void ensureInit() {
        if (triedInit) return;
        triedInit = true;
        try {
            Class<?> worldData = Class.forName("com.endertech.minecraft.mods.adpother.pollution.WorldData");
            Class<?> abstractPollution = Class.forName("com.endertech.minecraft.mods.adpother.pollution.AbstractPollution");
            Class<?> info = Class.forName("com.endertech.minecraft.mods.adpother.pollution.PollutionInfo");
            getEntityPollution = worldData.getMethod("getEntityPollution", Entity.class);
            getInfos = abstractPollution.getMethod("getInfos");
            getFraction = info.getMethod("getFraction");
            ImmersiveHealth.LOGGER.info("[ImmersiveHealth] Pollution of the Realms (adpother) detected -> "
                    + "local pollution feeds inhaled toxicity.");
        } catch (Throwable t) {
            ImmersiveHealth.LOGGER.warn("[ImmersiveHealth] adpother is loaded but its pollution API did "
                    + "not match any known signature ({}); pollution soft-compat disabled. Update "
                    + "PollutionCompat for this AdPother version.", t.toString());
            getEntityPollution = null;
            getInfos = null;
            getFraction = null;
        }
    }

    /**
     * The local pollution the player is immersed in, as a 0..1 fraction of the critical amount,
     * summed across pollutants. 0 when adpother is absent or its API did not resolve — the
     * caller adds this straight into inhaled toxicity, so 0 is exactly "no adpother".
     */
    public static double pollutionFraction(Player player) {
        if (!LOADED) return 0.0;
        ensureInit();
        if (getEntityPollution == null) return 0.0;
        try {
            Object pollution = getEntityPollution.invoke(null, player);
            if (pollution == null) return 0.0;
            Object infos = getInfos.invoke(pollution);
            if (!(infos instanceof Stream<?> stream)) return 0.0;
            double sum = 0.0;
            for (java.util.Iterator<?> it = stream.iterator(); it.hasNext(); ) {
                Object fraction = getFraction.invoke(it.next());
                if (fraction instanceof Number n) {
                    sum += n.doubleValue();
                }
            }
            return Math.max(0.0, Math.min(1.0, sum));
        } catch (Throwable ignored) {
            return 0.0;
        }
    }
}
