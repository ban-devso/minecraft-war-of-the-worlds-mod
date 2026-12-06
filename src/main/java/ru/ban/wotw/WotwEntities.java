package ru.ban.wotw;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import ru.ban.wotw.entity.CylinderEntity;
import ru.ban.wotw.entity.FieldGunEntity;
import ru.ban.wotw.entity.MartianEntity;
import ru.ban.wotw.entity.ShellEntity;
import ru.ban.wotw.entity.SmokeCanisterEntity;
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

    private static final int CANISTER_TRACKING_RANGE = 8;
    private static final int CANISTER_UPDATE_INTERVAL = 2;
    private static final float CANISTER_SIZE = 0.5f;

    public static final DeferredHolder<EntityType<?>, EntityType<SmokeCanisterEntity>> SMOKE_CANISTER =
            ENTITIES.register("smoke_canister", () -> EntityType.Builder
                    .<SmokeCanisterEntity>of(SmokeCanisterEntity::new, MobCategory.MISC)
                    .sized(CANISTER_SIZE, CANISTER_SIZE)
                    .clientTrackingRange(CANISTER_TRACKING_RANGE)
                    .updateInterval(CANISTER_UPDATE_INTERVAL)
                    .build(WotwMod.id("smoke_canister").toString()));

    private static final int GUN_TRACKING_RANGE = 10;

    public static final DeferredHolder<EntityType<?>, EntityType<FieldGunEntity>> FIELD_GUN =
            ENTITIES.register("field_gun", () -> EntityType.Builder
                    .<FieldGunEntity>of(FieldGunEntity::new, MobCategory.MISC)
                    .sized(1.8f, 1.4f)
                    .clientTrackingRange(GUN_TRACKING_RANGE)
                    .build(WotwMod.id("field_gun").toString()));

    /** Снаряд виден издалека и обновляется каждый тик: быстрый. */
    public static final DeferredHolder<EntityType<?>, EntityType<ShellEntity>> SHELL =
            ENTITIES.register("shell", () -> EntityType.Builder
                    .<ShellEntity>of(ShellEntity::new, MobCategory.MISC)
                    .sized(0.3f, 0.3f)
                    .clientTrackingRange(GUN_TRACKING_RANGE)
                    .updateInterval(1)
                    .build(WotwMod.id("shell").toString()));

    public static final DeferredHolder<EntityType<?>, EntityType<MartianEntity>> MARTIAN =
            ENTITIES.register("martian", () -> EntityType.Builder
                    .of(MartianEntity::new, MobCategory.CREATURE)
                    .sized(1.8f, 2.4f)
                    .eyeHeight(1.05f)
                    .clientTrackingRange(10)
                    .build(WotwMod.id("martian").toString()));

    /** Цилиндр огромный и падает издалека: трекинг 16 чанков, обновление каждый тик. */
    public static final DeferredHolder<EntityType<?>, EntityType<CylinderEntity>> CYLINDER =
            ENTITIES.register("cylinder", () -> EntityType.Builder
                    .<CylinderEntity>of(CylinderEntity::new, MobCategory.MISC)
                    .sized((float) (CylinderEntity.RADIUS * 2), (float) (CylinderEntity.RADIUS * 2))
                    .clientTrackingRange(TRIPOD_TRACKING_RANGE)
                    .updateInterval(1)
                    .fireImmune()
                    .build(WotwMod.id("cylinder").toString()));

    private WotwEntities() {
    }

    static void register(IEventBus modBus) {
        ENTITIES.register(modBus);
        modBus.addListener(WotwEntities::onAttributes);
    }

    private static void onAttributes(EntityAttributeCreationEvent event) {
        event.put(TRIPOD.get(), TripodEntity.createAttributes().build());
        event.put(MARTIAN.get(), MartianEntity.createAttributes().build());
    }
}
