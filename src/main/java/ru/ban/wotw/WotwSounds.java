package ru.ban.wotw;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Звуки синтезируются скриптом {@code tools/sounds/gen_sounds.py}.
 * Дальность слышимости задана фиксированно и совпадает с attenuation_distance в sounds.json.
 */
public final class WotwSounds {
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, WotwMod.MODID);

    public static final int ULLA_RANGE = 320;
    public static final int STEP_RANGE = 96;
    public static final int STEAM_RANGE = 32;
    public static final int HURT_RANGE = 48;
    public static final int AMBIENT_RANGE = 48;
    public static final int HEAT_RAY_RANGE = 64;

    public static final DeferredHolder<SoundEvent, SoundEvent> TRIPOD_ULLA = register("tripod.ulla", ULLA_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIPOD_DEATH = register("tripod.death", ULLA_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIPOD_STEP = register("tripod.step", STEP_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIPOD_STEAM = register("tripod.steam", STEAM_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIPOD_HURT = register("tripod.hurt", HURT_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> TRIPOD_AMBIENT =
            register("tripod.ambient", AMBIENT_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> HEAT_RAY_CHARGE =
            register("heat_ray.charge", HEAT_RAY_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> HEAT_RAY_LOOP =
            register("heat_ray.loop", HEAT_RAY_RANGE);

    public static final int GUN_RANGE = 192;
    public static final int GUN_LOAD_RANGE = 16;
    public static final DeferredHolder<SoundEvent, SoundEvent> FIELD_GUN_FIRE = register("field_gun.fire", GUN_RANGE);
    public static final DeferredHolder<SoundEvent, SoundEvent> FIELD_GUN_LOAD =
            register("field_gun.load", GUN_LOAD_RANGE);

    private WotwSounds() {
    }

    static void register(IEventBus modBus) {
        SOUNDS.register(modBus);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name, int range) {
        return SOUNDS.register(name, () -> SoundEvent.createFixedRangeEvent(
                ResourceLocation.fromNamespaceAndPath(WotwMod.MODID, name), range));
    }
}
