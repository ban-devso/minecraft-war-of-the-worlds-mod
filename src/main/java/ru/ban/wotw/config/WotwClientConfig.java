package ru.ban.wotw.config;

import net.minecraftforge.common.ForgeConfigSpec;

/** Клиентский конфиг: только то, как мод выглядит и звучит у игрока. */
public final class WotwClientConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue VISIBLE_BEAM = BUILDER
            .comment("Яркий тепловой луч (по умолчанию призрачный: в романе он почти невидим)")
            .define("visibleBeam", false);

    public static final ForgeConfigSpec.BooleanValue STEAM_PARTICLES = BUILDER
            .comment("Зелёный пар из суставов на каждом шаге")
            .define("steamParticles", true);

    public static final ForgeConfigSpec.DoubleValue CAMERA_SHAKE = BUILDER
            .comment("Сила тряски камеры от шагов триножника рядом (0 — выключено)")
            .defineInRange("cameraShake", 1.0, 0.0, 2.0);

    public static final ForgeConfigSpec.BooleanValue PILOT_HUD = BUILDER
            .comment("Показывать HUD пилота в виде из колпака")
            .define("pilotHud", true);

    public static final ForgeConfigSpec.DoubleValue THIRD_PERSON_DISTANCE = BUILDER
            .comment("Расстояние камеры от машины в виде от третьего лица")
            .defineInRange("thirdPersonDistance", 40.0, 8.0, 64.0);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    private WotwClientConfig() {
    }
}
