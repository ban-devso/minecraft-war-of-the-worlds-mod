package ru.ban.wotw.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Клиентский конфиг: только то, как мод выглядит и звучит у игрока. */
public final class WotwClientConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.BooleanValue VISIBLE_BEAM = BUILDER
            .comment("Яркий тепловой луч (по умолчанию призрачный: в романе он почти невидим)")
            .define("visibleBeam", false);

    public static final ModConfigSpec.BooleanValue STEAM_PARTICLES = BUILDER
            .comment("Зелёный пар из суставов на каждом шаге")
            .define("steamParticles", true);

    public static final ModConfigSpec.DoubleValue CAMERA_SHAKE = BUILDER
            .comment("Сила тряски камеры от шагов триножника рядом (0 — выключено)")
            .defineInRange("cameraShake", 1.0, 0.0, 2.0);

    public static final ModConfigSpec.BooleanValue PILOT_HUD = BUILDER
            .comment("Показывать HUD пилота в виде из колпака")
            .define("pilotHud", true);

    public static final ModConfigSpec.DoubleValue THIRD_PERSON_DISTANCE = BUILDER
            .comment("Расстояние камеры от машины в виде от третьего лица")
            .defineInRange("thirdPersonDistance", 40.0, 8.0, 64.0);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private WotwClientConfig() {
    }
}
