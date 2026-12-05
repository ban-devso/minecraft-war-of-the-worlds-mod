package ru.ban.wotw.client.renderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;

/**
 * Фонари в глазах: в темноте от каждого глаза вниз-вперёд идёт конус света,
 * на земле — светлое пятно. Свет мира не меняется, только рисуется.
 */
final class LampRenderer {
    /** С этой темноты стёкла глаз горят. */
    static final float LIT_THRESHOLD = 0.35f;

    /** Центры глаз в пространстве модели GeckoLib, пиксели (x инвертирован). */
    private static final Vec3[] EYES_PX = {new Vec3(-10.4, 131.0, -10.4), new Vec3(10.4, 131.0, -10.4)};
    private static final double EYE_OUTWARD_PX = 1.0;
    private static final double PITCH_DOWN_RAD = Math.toRadians(28.0);
    private static final double SPREAD_RAD = Math.toRadians(11.0);
    private static final double RANGE = 48.0;
    private static final int CONE_SIDES = 16;
    private static final int CONE_STEPS = 6;
    private static final float[] LIGHT = {0.85f, 1.0f, 0.88f};
    private static final float CONE_ALPHA = 0.16f;
    private static final float CORE_ALPHA = 0.22f;
    private static final float SPOT_ALPHA = 0.35f;
    private static final float GLOW_RADIUS = 2.2f;

    private LampRenderer() {
    }

    /** 0 днём, 1 ночью (и в грозу темнее). */
    static float nightFactor(TripodEntity tripod, float partialTick) {
        if (!(tripod.level() instanceof ClientLevel level)) {
            return 0.0f;
        }
        return Mth.clamp((0.75f - level.getSkyDarken(partialTick)) / 0.45f, 0.0f, 1.0f);
    }

    static void render(TripodEntity tripod, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       Vec3 origin, Vec3 camera, float night) {
        if (night < LIT_THRESHOLD) {
            return;
        }
        float strength = (night - LIT_THRESHOLD) / (1.0f - LIT_THRESHOLD);
        float headYaw = Mth.rotLerp(partialTick, tripod.yHeadRotO, tripod.yHeadRot);
        VertexConsumer buffer = buffers.getBuffer(HeatRayRenderer.ADDITIVE);
        Matrix4f pose = poseStack.last().pose();
        Vec3 eye = camera.subtract(origin);
        for (Vec3 px : EYES_PX) {
            Vec3 outward = TripodGeometry.modelToWorld(Math.signum(px.x) * Math.sin(Math.PI / 4), 0.0,
                    -Math.cos(Math.PI / 4), headYaw).normalize();
            Vec3 lamp = TripodGeometry.modelPoint(origin, px, headYaw).add(outward.scale(EYE_OUTWARD_PX));
            Vec3 dir = new Vec3(outward.x * Math.cos(PITCH_DOWN_RAD), -Math.sin(PITCH_DOWN_RAD),
                    outward.z * Math.cos(PITCH_DOWN_RAD)).normalize();
            BlockHitResult hit = tripod.level().clip(new ClipContext(lamp, lamp.add(dir.scale(RANGE)),
                    ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, tripod));
            double length = hit.getType() == HitResult.Type.MISS ? RANGE : hit.getLocation().distanceTo(lamp);
            Vec3 from = lamp.subtract(origin);
            HeatRayRenderer.disc(buffer, pose, from, eye, GLOW_RADIUS, LIGHT, 0.9f * strength);
            cone(buffer, pose, from, dir, length, SPREAD_RAD, CONE_ALPHA * strength);
            cone(buffer, pose, from, dir, length, SPREAD_RAD * 0.4, CORE_ALPHA * strength);
            if (hit.getType() != HitResult.Type.MISS) {
                Vec3 spot = hit.getLocation().subtract(origin).add(0.0, 0.05, 0.0);
                float radius = (float) (length * Math.tan(SPREAD_RAD) * 1.3);
                HeatRayRenderer.disc(buffer, pose, spot, spot.add(0.0, 1.0, 0.0), radius, LIGHT,
                        SPOT_ALPHA * strength);
            }
        }
    }

    /** Конус света: яркий у фонаря, к концу гаснет; поверхность видна с обеих сторон. */
    private static void cone(VertexConsumer buffer, Matrix4f pose, Vec3 apex, Vec3 dir, double length,
                             double spread, float alpha) {
        Vec3 helper = Math.abs(dir.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0);
        Vec3 u = dir.cross(helper).normalize();
        Vec3 v = dir.cross(u).normalize();
        double tan = Math.tan(spread);
        for (int k = 0; k < CONE_STEPS; k++) {
            double t0 = (double) k / CONE_STEPS;
            double t1 = (double) (k + 1) / CONE_STEPS;
            float a0 = alpha * (float) (1.0 - t0) * (float) (1.0 - t0);
            float a1 = alpha * (float) (1.0 - t1) * (float) (1.0 - t1);
            for (int i = 0; i < CONE_SIDES; i++) {
                double s0 = Mth.TWO_PI * i / CONE_SIDES;
                double s1 = Mth.TWO_PI * (i + 1) / CONE_SIDES;
                Vec3 p00 = ring(apex, dir, u, v, length * t0, tan, s0);
                Vec3 p01 = ring(apex, dir, u, v, length * t0, tan, s1);
                Vec3 p10 = ring(apex, dir, u, v, length * t1, tan, s0);
                Vec3 p11 = ring(apex, dir, u, v, length * t1, tan, s1);
                HeatRayRenderer.quad(buffer, pose, p10, p11, p01, p00, LIGHT, a1, a0);
            }
        }
    }

    private static Vec3 ring(Vec3 apex, Vec3 dir, Vec3 u, Vec3 v, double distance, double tan, double angle) {
        double r = 0.4 + distance * tan;
        return apex.add(dir.scale(distance)).add(u.scale(r * Math.cos(angle))).add(v.scale(r * Math.sin(angle)));
    }
}
