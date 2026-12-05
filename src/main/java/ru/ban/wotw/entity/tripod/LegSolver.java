package ru.ban.wotw.entity.tripod;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Аналитическая двухзвенная IK: колено в вертикальной плоскости бедро–стопа,
 * изгиб вверх и наружу. Общая для сервера (хитбоксы) и клиента (рендер).
 */
public final class LegSolver {
    private static final double EPS = 1.0e-4;

    private LegSolver() {
    }

    /**
     * @param outward горизонтальное направление от корпуса к стопе; нужно,
     *                когда стопа точно под бедром и плоскость изгиба не определена
     * @return {@code knee}
     */
    public static Vector3d knee(Vector3dc hip, Vector3dc ankle, double thigh, double shin,
                                Vector3dc outward, Vector3d knee) {
        Vector3d u = ankle.sub(hip, new Vector3d());
        double dist = u.length();
        if (dist < EPS) {
            u.set(0.0, -1.0, 0.0);
            dist = EPS;
        } else {
            u.div(dist);
        }
        double reach = Math.clamp(dist, Math.abs(thigh - shin) + EPS, thigh + shin - EPS);
        double along = (thigh * thigh - shin * shin + reach * reach) / (2.0 * reach);
        double side = Math.sqrt(Math.max(0.0, thigh * thigh - along * along));

        Vector3d bend = new Vector3d(0.0, 1.0, 0.0).fma(-u.y, u);
        if (bend.lengthSquared() < 1.0e-3) {
            bend.set(outward).fma(-outward.dot(u), u);
        }
        bend.normalize();
        return knee.set(hip).fma(along, u).fma(side, bend);
    }
}
