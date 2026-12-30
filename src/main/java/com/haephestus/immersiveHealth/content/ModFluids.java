package com.haephestus.immersiveHealth.content;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * The five protoplasm fluids, and the {@link LiquidBlock}s that render them.
 *
 * <p><b>These are real fluids, not blocks that look like fluids.</b> Upstream declares
 * {@code PAntibioticBlock}, {@code PlungpurifyingBlock}, {@code PnerousBlock},
 * {@code ProtoplasmblockerBlock} and {@code PtargetproteinBlock} as
 * {@code extends LiquidBlock}, each paired with a {@code ForgeFlowingFluid} family. That
 * is not incidental: it is why they carry no block properties, why their blockstate model
 * is nothing but a {@code particle} entry, and why they have no item model. A
 * {@code LiquidBlock} is drawn by the fluid renderer and never by its blockstate model, so
 * the model being geometry-free is correct rather than broken.
 *
 * <p>Registering these as plain {@code Block}s — which the first content pass did — is
 * what made five of the nineteen hospital blocks render as literally nothing: no fluid
 * surface, no geometry, no collision, and no sound. The blockstate resolved to an empty
 * model and there was no fluid behind it to draw.
 *
 * <p><b>Texture pairing is taken from the upstream blockstates, not guessed.</b> Each
 * fluid's still texture is the {@code particle} entry of its block's blockstate model, and
 * the flowing texture is that same name with {@code flow} appended — which is how upstream
 * names them ({@code protoplasm2} / {@code protoplasm2flow}). All four protoplasm pairs
 * carry a {@code .mcmeta} alongside, so they animate as fluids do.
 *
 * <p>No {@code FluidType} is shared between them. One shared type would be less code, but
 * {@code descriptionId} is part of the type and all five would then answer to one
 * translation key.
 */
public final class ModFluids {

    public static final DeferredRegister<Fluid> FLUIDS =
            com.haephestus.immersivecore.registry.ImmersiveIds.register(ImmersiveHealthIds.MOD_ID, ForgeRegistries.FLUIDS);

    // Built from the ResourceKey, NOT from ForgeRegistries.FLUID_TYPES.get().
    //
    // FLUID_TYPES is a lazy Supplier<IForgeRegistry<FluidType>> that Forge wraps with
    // DeferredRegister.makeRegistry during its own static init. Forcing .get() here runs
    // at mod-class-load time, before the registry object exists, so it yields null and
    // DeferredRegister's constructor NPEs on reg.getRegistryKey() — which is exactly the
    // crash this replaced. The ResourceKey overload defers everything to register time.
    // Forge builds its own FLUID_TYPES DeferredRegister the same way.
    public static final DeferredRegister<FluidType> FLUID_TYPES =
            DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, ImmersiveHealthIds.MOD_ID);

    // ---------------------------------------------------------------- protoplasm of antibiotic
    public static final RegistryObject<FluidType> P_ANTIBIOTIC_TYPE =
            FLUID_TYPES.register("p_antibiotic", () -> type("p_antibiotic", "protoplasm2"));
    public static final RegistryObject<Fluid> P_ANTIBIOTIC =
            FLUIDS.register("p_antibiotic", () -> new ForgeFlowingFluid.Source(fluidProps("p_antibiotic", "protoplasm2")));
    public static final RegistryObject<Fluid> FLOWING_P_ANTIBIOTIC =
            FLUIDS.register("flowing_p_antibiotic", () -> new ForgeFlowingFluid.Flowing(fluidProps("p_antibiotic", "protoplasm2")));

    // ------------------------------------------------------- protoplasm of lung purifying
    public static final RegistryObject<FluidType> PLUNGPURIFYING_TYPE =
            FLUID_TYPES.register("plungpurifying", () -> type("plungpurifying", "protoplasm1"));
    public static final RegistryObject<Fluid> PLUNGPURIFYING =
            FLUIDS.register("plungpurifying", () -> new ForgeFlowingFluid.Source(fluidProps("plungpurifying", "protoplasm1")));
    public static final RegistryObject<Fluid> FLOWING_PLUNGPURIFYING =
            FLUIDS.register("flowing_plungpurifying", () -> new ForgeFlowingFluid.Flowing(fluidProps("plungpurifying", "protoplasm1")));

    // ------------------------------------------------------------ protoplasm of nerous sedative
    public static final RegistryObject<FluidType> PNEROUS_TYPE =
            FLUID_TYPES.register("pnerous", () -> type("pnerous", "pnerous"));
    public static final RegistryObject<Fluid> PNEROUS =
            FLUIDS.register("pnerous", () -> new ForgeFlowingFluid.Source(fluidProps("pnerous", "pnerous")));
    public static final RegistryObject<Fluid> FLOWING_PNEROUS =
            FLUIDS.register("flowing_pnerous", () -> new ForgeFlowingFluid.Flowing(fluidProps("pnerous", "pnerous")));

    // ------------------------------------------------------------------- protoplasm of blocker
    public static final RegistryObject<FluidType> PROTOPLASMBLOCKER_TYPE =
            FLUID_TYPES.register("protoplasmblocker", () -> type("protoplasmblocker", "protoplasm4"));
    public static final RegistryObject<Fluid> PROTOPLASMBLOCKER =
            FLUIDS.register("protoplasmblocker", () -> new ForgeFlowingFluid.Source(fluidProps("protoplasmblocker", "protoplasm4")));
    public static final RegistryObject<Fluid> FLOWING_PROTOPLASMBLOCKER =
            FLUIDS.register("flowing_protoplasmblocker", () -> new ForgeFlowingFluid.Flowing(fluidProps("protoplasmblocker", "protoplasm4")));

    // -------------------------------------------------- protoplasm of target protein
    public static final RegistryObject<FluidType> PTARGETPROTEIN_TYPE =
            FLUID_TYPES.register("ptargetprotein", () -> type("ptargetprotein", "protoplasm3"));
    public static final RegistryObject<Fluid> PTARGETPROTEIN =
            FLUIDS.register("ptargetprotein", () -> new ForgeFlowingFluid.Source(fluidProps("ptargetprotein", "protoplasm3")));
    public static final RegistryObject<Fluid> FLOWING_PTARGETPROTEIN =
            FLUIDS.register("flowing_ptargetprotein", () -> new ForgeFlowingFluid.Flowing(fluidProps("ptargetprotein", "protoplasm3")));

    // ---------------------------------------------------------------- supplement solutions
    //
    // The three supplement substances as pourable solutions, on the protoplasm
    // architecture (ForgeFlowingFluid pair + LiquidBlock + bucket item) but with no
    // downstream machine yet: today they exist so a supplement has a fluid-identity —
    // the bucket pour, the spilt block, the tank fill — matching the substance palette
    // the item family paints (see gen_item_textures.py's supplement section; the block
    // textures multivitamin / multimineral / complete_supplement(+flow) are the same
    // hues the syringe sheets bake). Buckets follow the protoplasm <fluid>_bucket
    // naming, so the generic fluidProps' .bucket lookup resolves them; flow/pour
    // behaviours that move substance between items (powder -> fluid -> bottle) are
    // the coagulant pipeline's next step, not this file's.
    public static final RegistryObject<FluidType> MULTIVITAMIN_TYPE =
            FLUID_TYPES.register("multivitamin", () -> type("multivitamin", "multivitamin"));
    public static final RegistryObject<Fluid> MULTIVITAMIN =
            FLUIDS.register("multivitamin", () -> new ForgeFlowingFluid.Source(fluidProps("multivitamin", "multivitamin")));
    public static final RegistryObject<Fluid> FLOWING_MULTIVITAMIN =
            FLUIDS.register("flowing_multivitamin", () -> new ForgeFlowingFluid.Flowing(fluidProps("multivitamin", "multivitamin")));

    public static final RegistryObject<FluidType> MULTIMINERAL_TYPE =
            FLUID_TYPES.register("multimineral", () -> type("multimineral", "multimineral"));
    public static final RegistryObject<Fluid> MULTIMINERAL =
            FLUIDS.register("multimineral", () -> new ForgeFlowingFluid.Source(fluidProps("multimineral", "multimineral")));
    public static final RegistryObject<Fluid> FLOWING_MULTIMINERAL =
            FLUIDS.register("flowing_multimineral", () -> new ForgeFlowingFluid.Flowing(fluidProps("multimineral", "multimineral")));

    public static final RegistryObject<FluidType> COMPLETE_SUPPLEMENT_TYPE =
            FLUID_TYPES.register("complete_supplement", () -> type("complete_supplement", "complete_supplement"));
    public static final RegistryObject<Fluid> COMPLETE_SUPPLEMENT =
            FLUIDS.register("complete_supplement", () -> new ForgeFlowingFluid.Source(fluidProps("complete_supplement", "complete_supplement")));
    public static final RegistryObject<Fluid> FLOWING_COMPLETE_SUPPLEMENT =
            FLUIDS.register("flowing_complete_supplement", () -> new ForgeFlowingFluid.Flowing(fluidProps("complete_supplement", "complete_supplement")));

    // ----------------------------------------------------- procoagulant (coagulation drugs)
    //
    // The two coagulation drugs follow the exact protoplasm architecture — ForgeFlowingFluid
    // pair + LiquidBlock + bucket item — because they are the fluid stage of the injection
    // pipeline: the powder dissolves into these, and the bucket pours into an injection
    // bottle (see CoagulantSolutionItem). The bucket is NOT named fluid-name + "_bucket" as
    // the protoplasm buckets are, so the property passes its item explicitly.
    public static final RegistryObject<FluidType> PROCOAGULANT_TYPE =
            FLUID_TYPES.register("procoagulant", () -> type("procoagulant", "procoagulant"));
    public static final RegistryObject<Fluid> PROCOAGULANT =
            FLUIDS.register("procoagulant", () -> new ForgeFlowingFluid.Source(coagulantProps("procoagulant", "PROCOAGULANT_SOLUTION")));
    public static final RegistryObject<Fluid> FLOWING_PROCOAGULANT =
            FLUIDS.register("flowing_procoagulant", () -> new ForgeFlowingFluid.Flowing(coagulantProps("procoagulant", "PROCOAGULANT_SOLUTION")));

    // --------------------------------------------------- anticoagulant (coagulation drugs)
    public static final RegistryObject<FluidType> ANTICOAGULANT_TYPE =
            FLUID_TYPES.register("anticoagulant", () -> type("anticoagulant", "anticoagulant"));
    public static final RegistryObject<Fluid> ANTICOAGULANT =
            FLUIDS.register("anticoagulant", () -> new ForgeFlowingFluid.Source(coagulantProps("anticoagulant", "ANTICOAGULANT_SOLUTION")));
    public static final RegistryObject<Fluid> FLOWING_ANTICOAGULANT =
            FLUIDS.register("flowing_anticoagulant", () -> new ForgeFlowingFluid.Flowing(coagulantProps("anticoagulant", "ANTICOAGULANT_SOLUTION")));

    // ----------------------------------------------------- purified water
    //
    // A plain water fluid, but tinted lighter than vanilla so that "purified" water looks
    // distinctly different once it has been treated. The tint comes from the mcmeta
    // value `tintcolor` on its block texture.
    public static final RegistryObject<FluidType> PURIFIED_WATER_TYPE =
            FLUID_TYPES.register("purified_water", () -> type("purified_water", "purified_water"));
    public static final RegistryObject<Fluid> PURIFIED_WATER =
            FLUIDS.register("purified_water", () -> new ForgeFlowingFluid.Source(fluidProps("purified_water", "purified_water")));
    public static final RegistryObject<Fluid> FLOWING_PURIFIED_WATER =
            FLUIDS.register("flowing_purified_water", () -> new ForgeFlowingFluid.Flowing(fluidProps("purified_water", "purified_water")));

    /**
     * Behaviour shared by all five. Protoplasm is a lab fluid, not water: it does not let
     * you swim, and it does not drown you. It does put out fires, because it is a liquid.
     *
     * <p>{@code canConvertToSource} is what makes a dispenser or a pouring machine able to
     * fill a block into a full source, which is how upstream fills these tanks.
     * <p>{@code descriptionId} carries the {@code fluid.} prefix Forge's own water and lava
     * types use, so it resolves against {@code fluid.immersivehealth.<name>} in lang instead
     * of falling back to a raw key.
     */

    private static FluidType.Properties typeProps(String name) {
        return FluidType.Properties.create()
                .descriptionId("fluid." + ImmersiveHealthIds.MOD_ID + "." + name)
                .density(1000)
                .viscosity(1000)
                .canConvertToSource(true)
                .canSwim(false)
                .canDrown(false)
                .canExtinguish(true)
                .canPushEntity(true);
    }

    /**
     * Per-fluid properties. Built fresh inside each registry supplier so the bucket and
     * block lookups resolve after both registries exist.
     *
     * <p>The second and third arguments are the <em>source</em> and <em>flowing</em>
     * {@link Fluid}s, not textures. Density, viscosity and {@code canConvertToSource}
     * belong to the {@link FluidType} and are set in {@link #typeProps(String)}; they are
     * not duplicated here because {@code ForgeFlowingFluid.Properties} has no such methods
     * — it would not compile.
     */
    private static ForgeFlowingFluid.Properties fluidProps(String name, String stillTexture) {
        return new ForgeFlowingFluid.Properties(
                () -> typeFor(name),
                () -> fluidFor(name, false),
                () -> fluidFor(name, true))
                .bucket(() -> ModItems.bucket(name))
                .block(() -> ModBlocks.liquidBlock(name));
    }

    /**
     * The coagulant-drug properties: same rules, but the bucket item is named after what it
     * is (<code>procoagulant_solution</code>) rather than after the fluid, resolved through
     * the RegistryObject field instead of the {@code <fluid>_bucket} name lookup the five
     * protoplasm fluids use.
     */
    private static ForgeFlowingFluid.Properties coagulantProps(String name, String bucketField) {
        return new ForgeFlowingFluid.Properties(
                () -> typeFor(name),
                () -> fluidFor(name, false),
                () -> fluidFor(name, true))
                .bucket(() -> ModItems.coagulantSolution(bucketField))
                .block(() -> ModBlocks.liquidBlock(name));
    }

    /**
     * The one place a protoplasm's textures are bound to it. The flowing texture is the
     * still name with {@code flow} appended, matching upstream's own naming.
     */
    private static FluidType type(String name, String stillTexture) {
        return new IHProtoplasmFluidType(typeProps(name), still(stillTexture), still(stillTexture + "flow"));
    }

    /**
     * The source fluid for a protoplasm, as the concrete type {@link LiquidBlock} wants.
     *
     * <p>The cast is sound because every entry in {@link #FLUIDS} is registered as a
     * {@code ForgeFlowingFluid.Source} or {@code .Flowing}, both of which extend
     * {@code FlowingFluid}. The registry is typed {@code Fluid} because that is what
     * {@code ForgeRegistries.FLUIDS} is, so the narrowing has to happen here.
     */
    public static FlowingFluid sourceFluid(String name) {
        return (FlowingFluid) fluidFor(name, false);
    }

    private static Fluid fluidFor(String name, boolean flowing) {
        return switch (name) {
            case "p_antibiotic" -> flowing ? FLOWING_P_ANTIBIOTIC.get() : P_ANTIBIOTIC.get();
            case "plungpurifying" -> flowing ? FLOWING_PLUNGPURIFYING.get() : PLUNGPURIFYING.get();
            case "pnerous" -> flowing ? FLOWING_PNEROUS.get() : PNEROUS.get();
            case "protoplasmblocker" -> flowing ? FLOWING_PROTOPLASMBLOCKER.get() : PROTOPLASMBLOCKER.get();
            case "ptargetprotein" -> flowing ? FLOWING_PTARGETPROTEIN.get() : PTARGETPROTEIN.get();
            case "multivitamin" -> flowing ? FLOWING_MULTIVITAMIN.get() : MULTIVITAMIN.get();
            case "multimineral" -> flowing ? FLOWING_MULTIMINERAL.get() : MULTIMINERAL.get();
            case "complete_supplement" -> flowing ? FLOWING_COMPLETE_SUPPLEMENT.get() : COMPLETE_SUPPLEMENT.get();
            case "procoagulant" -> flowing ? FLOWING_PROCOAGULANT.get() : PROCOAGULANT.get();
            case "anticoagulant" -> flowing ? FLOWING_ANTICOAGULANT.get() : ANTICOAGULANT.get();
            case "purified_water" -> flowing ? FLOWING_PURIFIED_WATER.get() : PURIFIED_WATER.get();
            default -> throw new IllegalArgumentException("unknown protoplasm fluid: " + name);
        };
    }

    private static FluidType typeFor(String name) {
        return switch (name) {
            case "p_antibiotic" -> P_ANTIBIOTIC_TYPE.get();
            case "plungpurifying" -> PLUNGPURIFYING_TYPE.get();
            case "pnerous" -> PNEROUS_TYPE.get();
            case "protoplasmblocker" -> PROTOPLASMBLOCKER_TYPE.get();
            case "ptargetprotein" -> PTARGETPROTEIN_TYPE.get();
            case "multivitamin" -> MULTIVITAMIN_TYPE.get();
            case "multimineral" -> MULTIMINERAL_TYPE.get();
            case "complete_supplement" -> COMPLETE_SUPPLEMENT_TYPE.get();
            case "procoagulant" -> PROCOAGULANT_TYPE.get();
            case "anticoagulant" -> ANTICOAGULANT_TYPE.get();
            case "purified_water" -> PURIFIED_WATER_TYPE.get();
            default -> throw new IllegalArgumentException("unknown protoplasm fluid: " + name);
        };
    }

    private static ResourceLocation still(String texture) {
        return new ResourceLocation(ImmersiveHealthIds.MOD_ID, "block/" + texture);
    }

    private ModFluids() {
    }

    public static void register(IEventBus bus) {
        FLUID_TYPES.register(bus);
        FLUIDS.register(bus);
    }
}