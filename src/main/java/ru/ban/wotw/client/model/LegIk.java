package ru.ban.wotw.client.model;

import net.minecraft.util.Mth;

import org.joml.Matrix3f;
import org.joml.Matrix4fc;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import ru.ban.wotw.entity.tripod.LegSolver;

/**
 * Поза ноги из трёх костей (бедро, колено, стопа) в пространстве модели GeckoLib.
 * Повороты считаются как переход от плоскости ноги в покое к целевой,
 * поэтому нога не закручивается вокруг своей оси.
 */
public final class LegIk {
    private static final float DEGENERATE = 1.0e-6f;

    private LegIk() {
    }

    /**
     * @param legFrame   преобразование кости ноги (родителя бедра) в пространство модели
     * @param hipPivot   опорные точки костей в локальных координатах ноги, блоки модели
     * @param target     точка лодыжки в пространстве модели
     * @param hipRot     выход: углы X, Y, Z (рад) в порядке GeckoLib Z·Y·X
     */
    public static void solve(Matrix4fc legFrame, Vector3fc hipPivot, Vector3fc kneePivot, Vector3fc anklePivot,
                             Vector3fc target,
                             Vector3f hipRot, Vector3f kneeRot, Vector3f footRot) {
        Vector3f hip = legFrame.transformPosition(hipPivot, new Vector3f());
        Vector3f kneeRest = legFrame.transformPosition(kneePivot, new Vector3f());
        Vector3f ankleRest = legFrame.transformPosition(anklePivot, new Vector3f());
        Vector3f thighRest = kneeRest.sub(hip, new Vector3f());
        Vector3f shinRest = ankleRest.sub(kneeRest, new Vector3f());
        // Направление ноги берётся из позы покоя: стопа там лежит строго наружу от бедра
        Vector3f outward = new Vector3f(ankleRest.x - hip.x, 0.0f, ankleRest.z - hip.z).normalize();

        Vector3d knee = LegSolver.knee(
                new Vector3d(hip), new Vector3d(target), thighRest.length(), shinRest.length(),
                new Vector3d(outward), new Vector3d());
        Vector3f thigh = new Vector3f((float) knee.x, (float) knee.y, (float) knee.z).sub(hip);
        Vector3f shin = new Vector3f(target).sub((float) knee.x, (float) knee.y, (float) knee.z);

        Vector3f restNormal = thighRest.cross(shinRest, new Vector3f()).normalize();
        Vector3f normal = thigh.cross(shin, new Vector3f());
        if (normal.lengthSquared() < DEGENERATE) {
            normal.set(restNormal);
        }
        normal.normalize();

        Quaternionf thighDelta = frame(thigh, normal).mul(frame(thighRest, restNormal).conjugate());
        Quaternionf shinDelta = frame(shin, normal).mul(frame(shinRest, restNormal).conjugate());

        Quaternionf parent = legFrame.getNormalizedRotation(new Quaternionf());
        Quaternionf parentInv = new Quaternionf(parent).conjugate();
        Quaternionf thighInv = new Quaternionf(thighDelta).conjugate();
        Quaternionf shinInv = new Quaternionf(shinDelta).conjugate();

        toEulerZyx(new Quaternionf(parentInv).mul(thighDelta).mul(parent), hipRot);
        toEulerZyx(new Quaternionf(parentInv).mul(thighInv).mul(shinDelta).mul(parent), kneeRot);
        toEulerZyx(new Quaternionf(parentInv).mul(shinInv).mul(parent), footRot);
    }

    /** Ортонормированный базис (dir, normal, dir×normal) как поворот. */
    private static Quaternionf frame(Vector3fc dir, Vector3fc normal) {
        Vector3f a = dir.normalize(new Vector3f());
        Vector3f b = new Vector3f(normal).fma(-a.dot(normal), a).normalize();
        Vector3f c = a.cross(b, new Vector3f());
        return new Quaternionf().setFromNormalized(new Matrix3f(a, b, c));
    }

    /** Углы, при которых Rz(z)·Ry(y)·Rx(x) даёт заданный поворот. */
    public static Vector3f toEulerZyx(Quaternionf rotation, Vector3f out) {
        Matrix3f m = rotation.get(new Matrix3f());
        float y = (float) Math.asin(Mth.clamp(-m.m02, -1.0f, 1.0f));
        float x = (float) Math.atan2(m.m12, m.m22);
        float z = (float) Math.atan2(m.m01, m.m00);
        return out.set(x, y, z);
    }
}
