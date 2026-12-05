package ru.ban.wotw.entity.tripod;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Размеры триножника в блоках мира. Повторяют модель (tools/model/gen_tripod.py):
 * на сервере костей GeckoLib нет, поэтому позиции суставов считаются отсюда.
 */
public final class TripodGeometry {
    /** Модель собрана в масштабе 1:3. */
    public static final float MODEL_SCALE = 3.0f;
    private static final double PX = MODEL_SCALE / 16.0;

    public static final int LEGS = 3;
    public static final double HIP_RADIUS = 14 * PX;
    public static final double HIP_HEIGHT = 120 * PX;
    public static final double THIGH = 72 * PX;
    public static final double SHIN = 72 * PX;
    public static final double ANKLE = 4 * PX;
    public static final double REST_FOOT_RADIUS = 60 * PX;
    /** Предельная длина ноги с запасом, чтобы колено не выпрямлялось в струну. */
    public static final double MAX_REACH = (THIGH + SHIN) * 0.96;

    public static final double BODY_BOTTOM = 93 * PX;
    public static final double BODY_TOP = 124 * PX;
    public static final double BODY_WIDTH = 32 * PX;
    public static final double HOOD_BOTTOM = 124 * PX;
    public static final double HOOD_TOP = 162 * PX;
    public static final double HOOD_WIDTH = 52 * PX;

    private static final double LEG_SPACING_DEG = 120.0;

    private TripodGeometry() {
    }

    /**
     * Поворачивает вектор из пространства модели GeckoLib в мир.
     * Рендерер поворачивает модель на (180 - yaw) вокруг Y.
     */
    public static Vec3 modelToWorld(double x, double y, double z, float bodyYaw) {
        double theta = Math.toRadians(180.0 - bodyYaw);
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        return new Vec3(x * cos + z * sin, y, -x * sin + z * cos);
    }

    /** Обратное к {@link #modelToWorld}: вектор мира в пространство модели (без масштаба). */
    public static Vec3 worldToModel(double x, double y, double z, float bodyYaw) {
        double theta = Math.toRadians(180.0 - bodyYaw);
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        return new Vec3(x * cos - z * sin, y, x * sin + z * cos);
    }

    /** Горизонтальное направление ноги в мире; нога 0 смотрит вперёд. */
    public static Vec3 legDirection(int leg, float bodyYaw) {
        double angle = Math.toRadians(LEG_SPACING_DEG * leg);
        return modelToWorld(Math.sin(angle), 0.0, -Math.cos(angle), bodyYaw);
    }

    public static Vec3 hip(Vec3 base, int leg, float bodyYaw) {
        Vec3 dir = legDirection(leg, bodyYaw);
        return base.add(dir.x * HIP_RADIUS, HIP_HEIGHT, dir.z * HIP_RADIUS);
    }

    public static Vec3 restFoot(Vec3 base, int leg, float bodyYaw) {
        Vec3 dir = legDirection(leg, bodyYaw);
        return base.add(dir.x * REST_FOOT_RADIUS, 0.0, dir.z * REST_FOOT_RADIUS);
    }

    public static Vec3 forward(float yaw) {
        float rad = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
    }
}
