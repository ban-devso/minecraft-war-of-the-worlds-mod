package ru.ban.wotw;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** «Улла», шаги и луч появятся на M2 вместе с файлами из CC0-библиотек. */
public final class WotwSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, WotwMod.MODID);

    private WotwSounds() {
    }

    static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }
}
