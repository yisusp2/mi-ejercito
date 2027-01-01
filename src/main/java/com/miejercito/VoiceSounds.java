package com.miejercito;

import com.miejercito.voz.Voice;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;

/** Registra las grabaciones de las voces (assets/miejercito/sounds/voces). El cliente las une para decir cada frase. */
public final class VoiceSounds {
    private VoiceSounds() {}

    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MiEjercito.ID);

    static {
        for (String bank : Voice.BANKS) SOUNDS.register("voces." + bank, () -> SoundEvent.createVariableRangeEvent(id(bank)));
    }

    public static ResourceLocation id(String bank) { return new ResourceLocation(MiEjercito.ID, "voces." + bank); }

    static void register(IEventBus bus) { SOUNDS.register(bus); }
}
