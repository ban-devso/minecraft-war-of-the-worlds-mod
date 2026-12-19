package ru.ban.wotw.config;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * Общий конфиг: всё, что решает сервер. Значения пока читаются не везде —
 * флаги заведены заранее под этапы M1–M5.
 */
public final class WotwConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    static {
        BUILDER.push("world");
    }

    public static final ForgeConfigSpec.IntValue BLOCK_EDITS_PER_TICK = BUILDER
            .comment("Общий бюджет изменений блоков за тик для всех машин мода")
            .defineInRange("blockEditsPerTick", 8, 0, 256);

    public static final ForgeConfigSpec.BooleanValue RESPECT_MOB_GRIEFING = BUILDER
            .comment("Не менять блоки, если выключено правило mobGriefing")
            .define("respectMobGriefing", true);

    static {
        BUILDER.pop().push("tripod");
    }

    public static final ForgeConfigSpec.DoubleValue STRIDE_SPEED = BUILDER
            .comment("Скорость шага триножника, блоков в секунду (бег игрока ~5.6)")
            .defineInRange("strideSpeed", 5.0, 0.5, 20.0);

    public static final ForgeConfigSpec.IntValue MAX_STEP_HEIGHT = BUILDER
            .comment("Наибольший перепад высот, который перешагивает нога")
            .defineInRange("maxStepHeight", 10, 1, 24);

    public static final ForgeConfigSpec.IntValue ULLA_CALL_RADIUS = BUILDER
            .comment("Радиус, в котором сигнал «улла» зовёт другие триножники")
            .defineInRange("ullaCallRadius", 128, 0, 512);

    static {
        BUILDER.pop().push("heatRay");
    }

    public static final ForgeConfigSpec.IntValue HEAT_RAY_RANGE = BUILDER
            .comment("Дальность теплового луча, блоков")
            .defineInRange("heatRayRange", 64, 8, 128);

    public static final ForgeConfigSpec.IntValue HEAT_RAY_CHARGE_TICKS = BUILDER
            .comment("Время зарядки луча перед выстрелом, тиков")
            .defineInRange("heatRayChargeTicks", 10, 0, 100);

    public static final ForgeConfigSpec.DoubleValue HEAT_RAY_DAMAGE = BUILDER
            .comment("Урон луча по сущности за тик")
            .defineInRange("heatRayDamage", 4.0, 0.0, 100.0);

    public static final ForgeConfigSpec.BooleanValue HEAT_RAY_MELTS_STONE = BUILDER
            .comment("Превращать камень в магму под лучом")
            .define("heatRayMeltsStone", false);

    static {
        BUILDER.pop().push("blackSmoke");
    }

    public static final ForgeConfigSpec.IntValue SMOKE_MAX_CELLS = BUILDER
            .comment("Наибольшее число клеток в одном облаке чёрного дыма")
            .defineInRange("smokeMaxCells", 512, 16, 4096);

    public static final ForgeConfigSpec.IntValue SMOKE_UPDATE_INTERVAL = BUILDER
            .comment("Период пересчёта облака, тиков")
            .defineInRange("smokeUpdateInterval", 5, 1, 40);

    public static final ForgeConfigSpec.DoubleValue SMOKE_DAMAGE = BUILDER
            .comment("Урон удушьем за один пересчёт облака")
            .defineInRange("smokeDamage", 2.0, 0.0, 100.0);

    static {
        BUILDER.pop().push("tentacle");
    }

    public static final ForgeConfigSpec.IntValue TENTACLE_RANGE = BUILDER
            .comment("Дальность захвата щупальцем, блоков")
            .defineInRange("tentacleRange", 12, 2, 32);

    public static final ForgeConfigSpec.IntValue CAGE_CAPACITY = BUILDER
            .comment("Вместимость клетки")
            .defineInRange("cageCapacity", 4, 0, 4);

    public static final ForgeConfigSpec.IntValue TENTACLE_LIFT_TICKS = BUILDER
            .comment("Время подъёма пойманного в клетку, тиков")
            .defineInRange("tentacleLiftTicks", 40, 5, 200);

    public static final ForgeConfigSpec.IntValue CAMERA_RANGE = BUILDER
            .comment("Как далеко от машины может уползти камера-щупальце, блоков")
            .defineInRange("cameraRange", 32, 8, 96);

    public static final ForgeConfigSpec.BooleanValue CAMERA_LAMP_LIGHT = BUILDER
            .comment("Фонарь камеры по-настоящему освещает мир (невидимые блоки света в воздухе)")
            .define("cameraLampLight", true);

    static {
        BUILDER.pop().push("invasion");
    }

    public static final ForgeConfigSpec.BooleanValue INVASION_ENABLED = BUILDER
            .comment("Разрешить падение цилиндров без команды /wotw invade")
            .define("invasionEnabled", true);

    public static final ForgeConfigSpec.IntValue FIRST_INVASION_DAY = BUILDER
            .comment("День мира, начиная с которого возможны вторжения")
            .defineInRange("firstInvasionDay", 3, 0, 1000);

    public static final ForgeConfigSpec.DoubleValue NIGHTLY_CHANCE = BUILDER
            .comment("Вероятность падения цилиндра за ночь")
            .defineInRange("nightlyChance", 0.2, 0.0, 1.0);

    public static final ForgeConfigSpec.IntValue LANDING_MIN_DISTANCE = BUILDER
            .comment("Наименьшее расстояние от игрока до места падения")
            .defineInRange("landingMinDistance", 64, 16, 1024);

    public static final ForgeConfigSpec.IntValue LANDING_MAX_DISTANCE = BUILDER
            .comment("Наибольшее расстояние от игрока до места падения")
            .defineInRange("landingMaxDistance", 200, 16, 1024);

    public static final ForgeConfigSpec.IntValue CYLINDER_COOL_TICKS = BUILDER
            .comment("Сколько тиков цилиндр остывает в кратере, прежде чем отвинтится крышка")
            .defineInRange("cylinderCoolTicks", 2400, 20, 72000);

    public static final ForgeConfigSpec.IntValue CYLINDER_UNSCREW_TICKS = BUILDER
            .comment("Сколько тиков отвинчивается крышка")
            .defineInRange("cylinderUnscrewTicks", 300, 20, 6000);

    public static final ForgeConfigSpec.IntValue ASSEMBLY_TICKS = BUILDER
            .comment("Сколько тиков марсиане собирают машину после вскрытия цилиндра")
            .defineInRange("assemblyTicks", 1200, 20, 72000);

    public static final ForgeConfigSpec.IntValue CRATER_RADIUS = BUILDER
            .comment("Радиус кратера от падения цилиндра")
            .defineInRange("craterRadius", 11, 4, 32);

    public static final ForgeConfigSpec.IntValue CRATER_BLOCKS_PER_TICK = BUILDER
            .comment("Сколько блоков кратера меняется за тик (кратер роется постепенно)")
            .defineInRange("craterBlocksPerTick", 300, 16, 4096);

    public static final ForgeConfigSpec.IntValue RED_WEED_RADIUS = BUILDER
            .comment("Радиус распространения красной травы от машины")
            .defineInRange("redWeedRadius", 64, 0, 256);

    public static final ForgeConfigSpec.IntValue MICROBE_DAYS = BUILDER
            .comment("Через сколько дней после высадки машины гибнут от микробов")
            .defineInRange("microbeDays", 7, 1, 1000);

    static {
        BUILDER.pop().push("player");
    }

    public static final ForgeConfigSpec.IntValue FIELD_GUN_RELOAD_TICKS = BUILDER
            .comment("Перезарядка полевой пушки, тиков")
            .defineInRange("fieldGunReloadTicks", 60, 5, 400);

    public static final ForgeConfigSpec.IntValue HAND_HEAT_RAY_RANGE = BUILDER
            .comment("Дальность ручного теплового луча, блоков")
            .defineInRange("handHeatRayRange", 24, 4, 64);

    static {
        BUILDER.pop();
    }

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private WotwConfig() {
    }
}
