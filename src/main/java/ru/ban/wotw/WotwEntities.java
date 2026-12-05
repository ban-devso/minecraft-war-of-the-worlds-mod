package ru.ban.wotw;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import ru.ban.wotw.entity.TripodEntity;

public final class WotwEntities {
    private static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, WotwMod.MODID);

    /** Трекинг 16 чанков: машину видно издалека. */
    private static final int TRIPOD_TRACKING_RANGE = 16;

    public static final DeferredHolder<EntityType<?>, EntityType<TripodEntity>> TRIPOD =
            ENTITIES.register("tripod", () -> EntityType.Builder
                    .of(TripodEntity::new, MobCategory.MONSTER)
                    .sized(TripodEntity.WIDTH, TripodEntity.HEIGHT)
                    .eyeHeight(TripodEntity.EYE_HEIGHT)
                    .clientTrackingRange(TRIPOD_TRACKING_RANGE)
                    .fireImmune()
                    .build(WotwMod.id("tripod").toString()));

    private WotwEntities() {
    }

    static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(WotwEntities::onAttributes);
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(TRIPOD.get(), TripodEntity.createAttributes().build());
    }
}
