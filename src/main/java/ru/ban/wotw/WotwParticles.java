package ru.ban.wotw;

import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.RegistryObject;
import net.minecraftforge.registries.DeferredRegister;

public final class WotwParticles {
    private static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(Registries.PARTICLE_TYPE, WotwMod.MODID);

    /** Клубы чёрного дыма; рассылаются сервером с дальней дистанцией. */
    public static final RegistryObject<SimpleParticleType> BLACK_SMOKE =
            PARTICLES.register("black_smoke", () -> new SimpleParticleType(true));

    /** Бледно-зелёный пар из суставов; рождается на клиенте по шагам. */
    public static final RegistryObject<SimpleParticleType> STEAM =
            PARTICLES.register("steam", () -> new SimpleParticleType(true));

    private WotwParticles() {
    }

    static void register(IEventBus modBus) {
        PARTICLES.register(modBus);
    }
}
