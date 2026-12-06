package ru.ban.wotw.entity.tripod;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    /** Глаза-иллюминаторы на барабане колпака. */
    public static final double EYE_HEIGHT = 131 * PX;

    private static final double LEG_SPACING_DEG = 120.0;
    /** Нога 0 смотрит назад, ноги 1 и 2 — вперёд под ±60° (как LEG_YAWS в gen_tripod.py). */
    public static final double LEG_OFFSET_DEG = 180.0;

    /** Дуло теплового луча в покое, пиксели пространства модели GeckoLib (X уже инвертирован). */
    public static final Vec3 MUZZLE_PX = new Vec3(40.19, 135.9, -25.46);
    /** Ось поворота генератора луча (кость heatray_camera): вокруг неё он наводится на цель. */
    public static final Vec3 HEAT_RAY_PIVOT_PX = new Vec3(37.36, 134.8, -17.86);
    /** Расстояние от оси генератора до линзы, блоки мира. */
    public static final double HEAT_RAY_REACH = MUZZLE_PX.subtract(HEAT_RAY_PIVOT_PX).length() * PX;
    /** Место пилота: у передней стенки барабана, на уровне иллюминаторов — вид вперёд без помех. */
    public static final Vec3 PILOT_SEAT_PX = new Vec3(0, 131, -12);
    public static final Vec3 SMOKE_MUZZLE_L_PX = new Vec3(-15, 119, -16);
    public static final Vec3 SMOKE_MUZZLE_R_PX = new Vec3(15, 119, -16);

    /** Корни щупалец tentacle_0..5 под воротником корпуса. */
    public static final List<Vec3> TENTACLE_ROOTS_PX = List.of(
            new Vec3(-6.5000, 116, -11.2583),
            new Vec3(-13.0000, 116, -0.0000),
            new Vec3(-6.5000, 116, 11.2583),
            new Vec3(6.5000, 116, 11.2583),
            new Vec3(13.0000, 116, 0.0000),
            new Vec3(6.5000, 116, -11.2583));
    /** Хватающее щупальце, которым пилот правит вручную: переднее правое из шести. */
    public static final int ARM_TENTACLE = 5;
    /** Корень щупальца с камерой: спереди под колпаком, между передними щупальцами. */
    public static final Vec3 PROBE_ROOT_PX = new Vec3(0, 116, -15);
    /** Сиденья seat_0..3 в клетке: пленник стоит здесь ногами. */
    public static final List<Vec3> CAGE_SEATS_PX = List.of(
            new Vec3(3.5, 113, 20.5),
            new Vec3(-3.5, 113, 20.5),
            new Vec3(3.5, 113, 27.5),
            new Vec3(-3.5, 113, 27.5));
    /** Длина щупальца: 8 сегментов по 8 px. */
    public static final double TENTACLE_LENGTH = 64 * PX;
    /** Во сколько раз щупальце вытягивается при захвате. */
    public static final double TENTACLE_MAX_STRETCH = 1.6;
    /** На сколько машина приседает, дотягиваясь щупальцем до земли. */
    public static final double CROUCH_DEPTH = 6.0;

    /** Локаторы модели, которые сервер повторяет смещениями; сверяются тестом с geo.json. */
    public static final Map<String, Vec3> MODEL_POINTS = modelPoints();

    private static Map<String, Vec3> modelPoints() {
        Map<String, Vec3> points = new LinkedHashMap<>();
        points.put("muzzle", MUZZLE_PX);
        points.put("heatray_camera", HEAT_RAY_PIVOT_PX);
        points.put("smoke_muzzle_l", SMOKE_MUZZLE_L_PX);
        points.put("smoke_muzzle_r", SMOKE_MUZZLE_R_PX);
        for (int i = 0; i < TENTACLE_ROOTS_PX.size(); i++) {
            points.put("tentacle_" + i, TENTACLE_ROOTS_PX.get(i));
        }
        for (int i = 0; i < CAGE_SEATS_PX.size(); i++) {
            points.put("seat_" + i, CAGE_SEATS_PX.get(i));
        }
        return Map.copyOf(points);
    }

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

    /** Горизонтальное направление ноги в мире; нога 0 смотрит назад, 1 и 2 — вперёд-вбок. */
    public static Vec3 legDirection(int leg, float bodyYaw) {
        double angle = Math.toRadians(LEG_OFFSET_DEG + LEG_SPACING_DEG * leg);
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

    /**
     * Точка модели в мире. Колпак вращается вокруг вертикальной оси корпуса,
     * поэтому для деталей на колпаке достаточно передать его yaw.
     */
    public static Vec3 modelPoint(Vec3 base, Vec3 px, float yaw) {
        return base.add(modelToWorld(px.x * PX, px.y * PX, px.z * PX, yaw));
    }

    public static Vec3 forward(float yaw) {
        float rad = yaw * Mth.DEG_TO_RAD;
        return new Vec3(-Mth.sin(rad), 0.0, Mth.cos(rad));
    }
}
