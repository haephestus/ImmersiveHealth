package com.haephestus.immersiveHealth.content;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {

    public static final DeferredRegister<SoundEvent> REGISTRY =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ImmersiveHealthIds.MOD_ID);

    /**
     * CC0 heavy breathing/panting sound (OpenGameArt "horror breathing" by primbal, CC0).
     * Used as low-stamina exertion cue.
     */
    public static final RegistryObject<SoundEvent> HEAVY_BREATHING = register("heavy_breathing");

    private ModSounds() {}

    private static RegistryObject<SoundEvent> register(String name) {
        ResourceLocation id = new ResourceLocation(ImmersiveHealthIds.MOD_ID, name);
        return REGISTRY.register(name, () -> SoundEvent.createVariableRangeEvent(id));
    }

    public static void register(IEventBus bus) {
        REGISTRY.register(bus);
    }
}
