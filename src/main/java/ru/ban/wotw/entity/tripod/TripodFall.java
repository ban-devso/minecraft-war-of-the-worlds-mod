package ru.ban.wotw.entity.tripod;

import net.minecraft.world.phys.Vec3;

/**
 * Падение сбитой машины: вся модель поворачивается вокруг основания в сторону
 * подбитых ног, как подрубленная мачта — медленно в начале, быстро в конце.
 * Одна формула для хитбоксов на сервере и для рендера на клиенте.
 */
public final class TripodFall {
    public static final int FALL_TICKS = 50;
    private static final double MAX_ANGLE_RAD = Math.toRadians(82.0);

    private TripodFall() {
    }

    public static double angle(float progress) {
        return MAX_ANGLE_RAD * progress * progress;
    }

    /** Горизонтальная ось поворота: верх машины уходит в сторону direction. */
    public static Vec3 axis(Vec3 direction) {
        return new Vec3(direction.z, 0.0, -direction.x).normalize();
    }

    /** Направление мира в системе упавшей машины (обратный поворот вектора). */
    public static Vec3 unrotate(Vec3 vector, Vec3 direction, float progress) {
        return apply(vector, Vec3.ZERO, direction.scale(-1.0), progress);
    }

    /** Точка машины после падения на долю progress (формула Родрига вокруг base). */
    public static Vec3 apply(Vec3 point, Vec3 base, Vec3 direction, float progress) {
        if (progress <= 0.0f) {
            return point;
        }
        double theta = angle(progress);
        Vec3 k = axis(direction);
        Vec3 v = point.subtract(base);
        double cos = Math.cos(theta);
        double sin = Math.sin(theta);
        Vec3 rotated = v.scale(cos).add(k.cross(v).scale(sin)).add(k.scale(k.dot(v) * (1.0 - cos)));
        return base.add(rotated);
    }
}
