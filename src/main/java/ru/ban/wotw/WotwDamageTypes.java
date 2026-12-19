package ru.ban.wotw;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstapContext;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageEffects;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageType;

/** Типы урона мода; JSON генерирует datagen (WotwDatapackProvider). */
public final class WotwDamageTypes {
    public static final ResourceKey<DamageType> HEAT_RAY = key("heat_ray");
    public static final ResourceKey<DamageType> BLACK_SMOKE = key("black_smoke");

    private static final float EXHAUSTION = 0.1f;

    private WotwDamageTypes() {
    }

    public static void bootstrap(BootstapContext<DamageType> context) {
        context.register(HEAT_RAY, new DamageType(msgId(HEAT_RAY), DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER,
                EXHAUSTION, DamageEffects.BURNING));
        context.register(BLACK_SMOKE, new DamageType(msgId(BLACK_SMOKE), DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER,
                EXHAUSTION, DamageEffects.HURT));
    }

    public static DamageSource source(Level level, ResourceKey<DamageType> type, Entity attacker) {
        return new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type),
                attacker);
    }

    public static String msgId(ResourceKey<DamageType> key) {
        return WotwMod.MODID + "." + key.location().getPath();
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, WotwMod.id(name));
    }
}
