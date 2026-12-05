package ru.ban.wotw.entity.tripod;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Фонари в глазах. Ночью они медленно водят лучами перед машиной, и машина
 * видит только то, что попало в луч. Направление — функция игрового времени,
 * одинаковая на сервере (зрение) и на клиенте (рендер).
 */
public final class TripodLamps {
    public static final int EYES = 2;
    public static final double RANGE = 48.0;
    public static final double SPREAD_RAD = Math.toRadians(11.0);
    /** С такой темноты неба (Level#getSkyDarken, 0–11) фонари горят и зрение — только по лучам. */
    public static final int NIGHT_SKY_DARKEN = 6;
    /** Цель в луче видна с запасом к его ширине: край луча тоже освещает. */
    private static final double SIGHT_SPREAD_RAD = SPREAD_RAD * 1.6;
    private static final double SIGHT_RANGE = RANGE * 1.15;

    /** Центры глаз в пространстве модели GeckoLib, пиксели (x инвертирован). */
    private static final Vec3[] EYES_PX = {new Vec3(-10.4, 131.0, -10.4), new Vec3(10.4, 131.0, -10.4)};
    private static final double EYE_OUTWARD_PX = 1.0;
    private static final double PITCH_RAD = Math.toRadians(26.0);
    private static final double PITCH_SWEEP_RAD = Math.toRadians(9.0);
    private static final double YAW_SWEEP_RAD = Math.toRadians(38.0);
    private static final double YAW_PERIOD_TICKS = 170.0;
    private static final double PITCH_PERIOD_TICKS = 97.0;

    private TripodLamps() {
    }

    public static boolean isNight(Level level) {
        return level.getSkyDarken() >= NIGHT_SKY_DARKEN;
    }

    public static Vec3 outward(int eye, float headYaw) {
        double side = Math.signum(EYES_PX[eye].x);
        return TripodGeometry.modelToWorld(side * Math.sin(Math.PI / 4), 0.0, -Math.cos(Math.PI / 4), headYaw)
                .normalize();
    }

    public static Vec3 position(Vec3 base, int eye, float headYaw) {
        return TripodGeometry.modelPoint(base, EYES_PX[eye], headYaw).add(outward(eye, headYaw).scale(EYE_OUTWARD_PX));
    }

    /**
     * Направление луча: глаз смотрит наружу и вниз, луч ходит влево-вправо
     * и чуть вверх-вниз. Два глаза идут в противофазе, прочёсывая сектор.
     * @param time игровое время в тиках (с долей тика на клиенте)
     */
    public static Vec3 direction(int eye, float headYaw, double time, int seed) {
        double phase = seed * 0.37 + eye * Math.PI;
        double yaw = YAW_SWEEP_RAD * Math.sin(Mth.TWO_PI * time / YAW_PERIOD_TICKS + phase);
        double pitch = PITCH_RAD + PITCH_SWEEP_RAD * Math.sin(Mth.TWO_PI * time / PITCH_PERIOD_TICKS + phase * 1.7);
        Vec3 out = outward(eye, headYaw);
        double cos = Math.cos(yaw);
        double sin = Math.sin(yaw);
        double x = out.x * cos - out.z * sin;
        double z = out.x * sin + out.z * cos;
        return new Vec3(x * Math.cos(pitch), -Math.sin(pitch), z * Math.cos(pitch)).normalize();
    }

    /** Попадает ли точка в луч хотя бы одного фонаря и не загорожена ли блоками. */
    public static boolean illuminates(Entity tripod, float headYaw, double time, Vec3 point) {
        for (int eye = 0; eye < EYES; eye++) {
            Vec3 lamp = position(tripod.position(), eye, headYaw);
            Vec3 to = point.subtract(lamp);
            double distance = to.length();
            if (distance > SIGHT_RANGE || distance < 1.0e-3) {
                continue;
            }
            double cos = to.scale(1.0 / distance).dot(direction(eye, headYaw, time, tripod.getId()));
            if (cos < Math.cos(SIGHT_SPREAD_RAD)) {
                continue;
            }
            HitResult hit = tripod.level().clip(new ClipContext(lamp, point, ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, tripod));
            if (hit.getType() == HitResult.Type.MISS) {
                return true;
            }
        }
        return false;
    }
}
