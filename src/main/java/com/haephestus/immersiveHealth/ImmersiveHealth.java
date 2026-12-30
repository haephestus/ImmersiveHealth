package com.haephestus.immersiveHealth;

import com.mojang.logging.LogUtils;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.event.AddReloadListenerEvent;
import com.haephestus.immersiveHealth.nutrition.DerivedNutrition;
import com.haephestus.immersiveHealth.nutrition.NutritionDataLoader;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.fml.config.ModConfig;
import com.haephestus.immersivecore.api.event.BleedingEvent;
import com.haephestus.immersivecore.api.event.ImmersiveEventBus;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraft.world.entity.player.Player;

import org.slf4j.Logger;

import com.haephestus.immersiveHealth.compat.ParCoolCompat;
import com.haephestus.immersiveHealth.compat.parcool.ParCoolActionHandler;
import com.haephestus.immersiveHealth.config.IHConfig;
import com.haephestus.immersiveHealth.capabilities.BodyRegion;
import com.haephestus.immersiveHealth.capabilities.InjuryProvider;
import com.haephestus.immersiveHealth.content.DrinkEffects;
import com.haephestus.immersiveHealth.content.SyndromeReloadListener;
import com.haephestus.immersiveHealth.content.ModBlockEntities;
import com.haephestus.immersiveHealth.content.ModFluids;
import com.haephestus.immersiveHealth.content.ModBlocks;
import com.haephestus.immersiveHealth.content.ModItems;
import com.haephestus.immersiveHealth.content.MenuTypes;
import com.haephestus.immersiveHealth.content.ModSounds;
import com.haephestus.immersiveHealth.content.ModTabs;

/**
 * Entry point. Forge finds the @Mod annotation, reads the id
 * "immersivehealth", and calls the constructor once at startup.
 *
 * Almost nothing is wired here on purpose. Every gameplay system registers
 * itself through @Mod.EventBusSubscriber (see the events/ package), so adding a
 * system never means editing this file. The only things the constructor owns are
 * the config registration and the optional-mod compat hooks.
 *
 * WHAT IS OLD SCAFFOLDING, NOW DELETED:
 *   physiology/kinesis/** (KinesisHandler, StaminaHandler, EnduranceHandler),
 *   physiology/exhaustion/ExhaustionHandler, physiology/Physiology, and the
 *   three Player*Retriever classes. None of them were ever reachable from a
 *   tick; two of the retrievers additionally stored a single player's state in
 *   a global singleton, which was wrong on a dedicated server. Stamina and
 *   Endurance are now plain value holders, and their rules live in the event
 *   class that owns the tick.
 */
@Mod(ImmersiveHealth.MOD_ID)
public class ImmersiveHealth {
  public static final String MOD_ID = "immersivehealth";
  public static final Logger LOGGER = LogUtils.getLogger();

  public ImmersiveHealth() {
    IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

    modEventBus.addListener(this::commonSetup);

    // Content: the 19 Health & Disease blocks, their 5 protoplasm fluids, and the
    // buckets (MIT, credited in NOTICE). See ModBlocks for why the split between
    // vanilla-geometry blocks, GeckoLib blocks and LiquidBlocks is load-bearing
    // rather than stylistic, and ModFluids for why the fluids are not plain blocks.
    //
    // Fluids register before blocks on purpose: Forge's registry order puts FLUID
    // ahead of BLOCK, and a LiquidBlock's fluid supplier must resolve by then.
    ModFluids.register(modEventBus);
    ModBlocks.register(modEventBus);
    ModItems.register(modEventBus);
    ModBlockEntities.register(modEventBus);
    MenuTypes.register(modEventBus);
    ModSounds.register(modEventBus);
        com.haephestus.immersiveHealth.network.IHNetwork.register();
    ModTabs.register(modEventBus);

    // Forge creates/loads config/immersivehealth-common.toml and keeps it in
    // sync; read values via IHConfig.X.get(). See IHConfig.
    ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, IHConfig.SPEC);

    MinecraftForge.EVENT_BUS.register(this);

    // OPTIONAL ParCool integration: parkour actions drain this mod's
    // Stamina/Endurance (and are blocked when exhausted). ParCoolActionEvent
    // fires on the FORGE bus. Guarded by isLoaded() so ParCool classes are only
    // touched when ParCool is installed — keeps ParCool a soft dependency.
    if (ParCoolCompat.isLoaded()) {
      MinecraftForge.EVENT_BUS.register(new ParCoolActionHandler());
    }
  }

  private void commonSetup(final FMLCommonSetupEvent event) {
    event.enqueueWork(() -> {
      try {
        com.haephestus.immersiveHealth.api.HealthApi.registerWithCore();
      } catch (Exception e) {
        LOGGER.warn("Failed to register HealthApi with Core", e);
      }
      try {
        com.haephestus.immersiveHealth.api.HealthApi.registerCapabilitiesWithCore();
      } catch (Exception e) {
        LOGGER.warn("Failed to register capabilities with Core", e);
      }
    });
    LOGGER.info("ImmersiveHealth common setup complete.");
  }


  @SubscribeEvent
  public void onServerStarting(ServerStartingEvent event) {
    LOGGER.info("ImmersiveHealth server starting.");
  }

  /**
   * Forge-bus listeners.
   *
   * <p>Named for the bus rather than the side: {@code AddReloadListenerEvent} is not
   * client-only — it fires whenever server resources reload, including in singleplayer, which is
   * where tooltips actually get read. "ServerModEvents" was the wrong name for it.
   */
  @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
  public static class ForgeBusEvents {
    /**
     * Registers the nutrition datapack loader.
     *
     * <p><b>On the Forge (game) bus, not the mod bus.</b> In Forge 1.20.1
     * {@code AddReloadListenerEvent} extends {@code Event} directly and does NOT implement
     * {@code IModBusEvent}, so FML rejects a mod-bus subscription outright:
     * {@code "has @SubscribeEvent annotation, but takes an argument that is not a subtype of
     * the base type interface IModBusEvent"} — the mod then fails to load. It was on the mod bus
     * here on the strength of a recollection that holds for NeoForge, where the same event name
     * IS a mod-bus event. Different bus, same name.
     */
    @SubscribeEvent
    public static void onAddReloadListener(AddReloadListenerEvent event) {
      event.addListener(new NutritionDataLoader());
      event.addListener(new SyndromeReloadListener());
      // Recipe-derived nutrition (D-075) rebinds to the fresh recipe manager and drops its
      // cache, so an edited recipe changes what derivation says.
      DerivedNutrition.onServerReload();
    }

    /**
     * Drops the parsed drink cache when the config is (re)loaded.
     *
     * <p>{@code DrinkEffects} parses {@code IHConfig.drinkItems} once and holds the result, because
     * re-parsing the whole list on every gulp would be wasteful. The cost of that cache is that an
     * edited config would otherwise not take effect until restart, which is exactly the kind of
     * thing that gets reported as "my config changes do nothing". This listener is the other half
     * of the cache.
     *
     * <p>{@code ConfigEvent} covers load, reload and the client-server handshake case, so the
     * cache is dropped whenever the config could plausibly have changed.
     */
    @SubscribeEvent
    public static void onConfig(ModConfigEvent event) {
      DrinkEffects.invalidate();
    }

    /**
     * Publishes the player's bleeding state through Core's event bus.
     * This is the authoritative source of bleeding for ImmersiveZombies (blood
     * scent). Bleeding is true while any region is bleeding; the intensity is the
     * summed per-region bleed severity (0..1 each) normalised across the six
     * regions, so a light cut reads far below a torn artery. The rate each wound
     * actually loses is {@code sim.Bleeding}'s; this is the same stored severity,
     * reported out. Sent on the Forge bus so it reaches consumers registered on it.
     */
    @SubscribeEvent
    public static void onPlayerHurt(BleedingEvent event) {
      // no-op; see onLivingTick instead
    }

    @SubscribeEvent
    public static void onLivingTick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
      if (event.phase != TickEvent.Phase.END) {
        return;
      }
      Player player = event.player;
      if (player.level().isClientSide) {
        return;
      }
      // Reconcile the player's capability with the BleedingEvent so it always has
      // a current value.  IH owns the semantics; Core guarantees a no-op (not an
      // absent) event reaches every listener — see Core's event router.
      //
      // Real severity, not a wound-count proxy: before bleeding was stored
      // (D-051 slice B) this could only count regions carrying a bleeding-type
      // wound flag, so a graze and a severed artery scored the same. Now it sums
      // the region bleed severities the damage model actually records.
      player.getCapability(InjuryProvider.INJURY).ifPresent(injury -> {
        float totalBleeding = 0f;
        for (BodyRegion region : BodyRegion.values()) {
          totalBleeding += injury.get(region).getBleeding();
        }
        float intensity = Math.min(1f, totalBleeding / BodyRegion.values().length);
        boolean bleeding = intensity > 0f;
        ImmersiveEventBus.post(new BleedingEvent(player, bleeding, intensity));
      });
    }
  }

  @Mod.EventBusSubscriber(modid = MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
  public static class ClientModEvents {
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
      LOGGER.info("ImmersiveHealth client setup complete.");
    }
  }
}
