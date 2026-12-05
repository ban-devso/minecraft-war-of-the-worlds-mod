package ru.ban.wotw.weapon;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Начальная скорость снаряда, чтобы попасть в точку с учётом гравитации и сопротивления. */
public final class Ballistics {
    /** Сопротивление ThrowableProjectile в воздухе за тик. */
    private static final double DRAG = 0.99;
    private static final double TICKS_PER_BLOCK = 0.8;
    private static final int MIN_FLIGHT_TICKS = 20;
    private static final int MAX_FLIGHT_TICKS = 70;

    private Ballistics() {
    }

    /**
     * Время полёта растёт с дистанцией — получается навесная дуга. Модель как в
     * ThrowableProjectile#tick: сдвиг на скорость, затем v ← v·drag − g.
     */
    public static Vec3 launchVelocity(Vec3 from, Vec3 to, double gravity) {
        Vec3 delta = to.subtract(from);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        int ticks = Mth.clamp((int) Math.round(horizontal * TICKS_PER_BLOCK), MIN_FLIGHT_TICKS, MAX_FLIGHT_TICKS);
        double dragSum = 0.0;
        double gravityDrop = 0.0;
        double dragPower = 1.0;
        double fallSpeed = 0.0;
        for (int t = 0; t < ticks; t++) {
            dragSum += dragPower;
            gravityDrop += fallSpeed;
            dragPower *= DRAG;
            fallSpeed = fallSpeed * DRAG + gravity;
        }
        return new Vec3(delta.x / dragSum, (delta.y + gravityDrop) / dragSum, delta.z / dragSum);
    }

    /** Время полёта, на которое рассчитана {@link #launchVelocity}; для тестов. */
    static int flightTicks(Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        return Mth.clamp((int) Math.round(horizontal * TICKS_PER_BLOCK), MIN_FLIGHT_TICKS, MAX_FLIGHT_TICKS);
    }
}
