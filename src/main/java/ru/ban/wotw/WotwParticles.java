package ru.ban.wotw;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Зелёный пар и вспышка зарядки луча появятся на M2. */
public final class WotwParticles {
    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, WotwMod.MODID);

    private WotwParticles() {
    }

    static void register(IEventBus modBus) {
        PARTICLES.register(modBus);
    }
}
