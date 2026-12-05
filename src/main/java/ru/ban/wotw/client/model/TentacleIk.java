package ru.ban.wotw.client.model;

import org.joml.AxisAngle4f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * CCD-IK цепочки сегментов щупальца: от последнего сегмента к первому каждый
 * поворачивается так, чтобы конец шёл к цели. Шаг поворота ограничен — изгиб
 * распределяется по всей длине, а не ломается в одном суставе.
 */
public final class TentacleIk {
    private static final int ITERATIONS = 16;
    private static final float MAX_STEP = 0.6f;
    private static final float EPS = 1.0e-8f;
    /** Ближе этого (в блоках модели) цель считается достигнутой — дальше CCD только дрожит. */
    private static final float REACHED = 1.0e-3f;
    private static final float MIN_STEP = 1.0e-4f;

    private TentacleIk() {
    }

    /**
     * @param rootFrame преобразование родителя первого сегмента в пространство модели
     * @param pivots    опорные точки сегментов (в пространстве их родителей, как в GeckoLib)
     * @param endLocal  конец последнего сегмента в его системе координат
     * @return локальные повороты сегментов
     */
    public static Quaternionf[] solve(Matrix4fc rootFrame, Vector3fc[] pivots, Vector3fc endLocal, Vector3fc target) {
        return solve(rootFrame, pivots, endLocal, target, ITERATIONS);
    }

    static Quaternionf[] solve(Matrix4fc rootFrame, Vector3fc[] pivots, Vector3fc endLocal, Vector3fc target, int iterations) {
        Quaternionf[] local = new Quaternionf[pivots.length];
        for (int s = 0; s < local.length; s++) {
            local[s] = new Quaternionf();
        }
        for (int iteration = 0; iteration < iterations; iteration++) {
            if (end(rootFrame, pivots, endLocal, local).distanceSquared(target) < REACHED * REACHED) {
                break;
            }
            for (int s = pivots.length - 1; s >= 0; s--) {
                Matrix4f[] frames = frames(rootFrame, pivots, local);
                Matrix4fc parent = s == 0 ? rootFrame : frames[s - 1];
                Vector3f joint = parent.transformPosition(pivots[s], new Vector3f());
                Vector3f toEnd = frames[pivots.length - 1].transformPosition(endLocal, new Vector3f()).sub(joint);
                Vector3f toTarget = new Vector3f(target).sub(joint);
                if (toEnd.lengthSquared() < EPS || toTarget.lengthSquared() < EPS) {
                    continue;
                }
                Quaternionf delta = new Quaternionf().rotationTo(toEnd.normalize(), toTarget.normalize());
                AxisAngle4f aa = new AxisAngle4f(delta);
                if (!Float.isFinite(aa.angle) || aa.angle < MIN_STEP) {
                    continue;
                }
                if (aa.angle > MAX_STEP) {
                    delta.setAngleAxis(MAX_STEP, aa.x, aa.y, aa.z);
                }
                Quaternionf parentRot = parent.getNormalizedRotation(new Quaternionf());
                Quaternionf parentInv = new Quaternionf(parentRot).conjugate();
                local[s] = parentInv.mul(delta).mul(parentRot).mul(local[s]).normalize();
            }
        }
        return local;
    }

    /** Конец цепочки при заданных поворотах; для проверки. */
    public static Vector3f end(Matrix4fc rootFrame, Vector3fc[] pivots, Vector3fc endLocal, Quaternionf[] local) {
        return frames(rootFrame, pivots, local)[pivots.length - 1].transformPosition(endLocal, new Vector3f());
    }

    private static Matrix4f[] frames(Matrix4fc rootFrame, Vector3fc[] pivots, Quaternionf[] local) {
        Matrix4f[] frames = new Matrix4f[pivots.length];
        Matrix4f current = new Matrix4f(rootFrame);
        for (int s = 0; s < pivots.length; s++) {
            Vector3fc p = pivots[s];
            current = new Matrix4f(current).translate(p).rotate(local[s]).translate(-p.x(), -p.y(), -p.z());
            frames[s] = current;
        }
        return frames;
    }
}
