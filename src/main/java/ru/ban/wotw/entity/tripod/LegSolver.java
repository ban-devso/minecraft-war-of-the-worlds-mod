package ru.ban.wotw.entity.tripod;

import net.minecraft.util.Mth;

import org.joml.Vector3d;
import org.joml.Vector3dc;

/**
 * Аналитическая двухзвенная IK. Колено всегда выгибается наружу по направлению
 * ноги и немного вверх, где бы ни стояла стопа: иначе при стопе позади бедра
 * колено перескакивает назад. Общая для сервера (хитбоксы) и клиента (рендер).
 */
public final class LegSolver {
    private static final double EPS = 1.0e-4;
    private static final double BEND_UP = 0.5;

    private LegSolver() {
    }

    /**
     * @param outward горизонтальное направление ноги от корпуса в покое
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
        double reach = Mth.clamp(dist, Math.abs(thigh - shin) + EPS, thigh + shin - EPS);
        double along = (thigh * thigh - shin * shin + reach * reach) / (2.0 * reach);
        double side = Math.sqrt(Math.max(0.0, thigh * thigh - along * along));

        Vector3d hint = new Vector3d(outward).add(0.0, BEND_UP, 0.0);
        Vector3d bend = new Vector3d(hint).fma(-hint.dot(u), u);
        if (bend.lengthSquared() < 1.0e-3) {
            bend.set(0.0, 1.0, 0.0).fma(-u.y, u);
        }
        bend.normalize();
        return knee.set(hip).fma(along, u).fma(side, bend);
    }
}
