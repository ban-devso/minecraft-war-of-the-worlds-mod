package ru.ban.wotw.client.renderer;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.client.ProbeView;
import ru.ban.wotw.client.model.MeshAsset;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.weapon.ProbeCamera;

/**
 * Камера на щупальце: изогнутая цепочка звеньев от корня под колпаком до головы
 * и сама голова с красной линзой, повёрнутая по взгляду пилота; с фонарём — конус света.
 * Пилоту, смотрящему из камеры, её голова не рисуется.
 */
final class ProbeRenderer {
    private static final ResourceLocation TEXTURE = WotwMod.id("textures/entity/probe.png");
    private static final int LINKS = 28;
    private static final double HEAD_BACK = 0.42;
    private static final float ROOT_SCALE = 1.0f;
    private static final float TIP_SCALE = 0.7f;
    private static final double LAMP_RANGE = 20.0;
    private static final float[] LAMP_LIGHT = {1.0f, 0.95f, 0.85f};
    private static final Vector3f UP = new Vector3f(0.0f, 1.0f, 0.0f);

    private ProbeRenderer() {
    }

    static void render(TripodEntity tripod, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       Vec3 origin, Vec3 camera, float night) {
        if (tripod.probeState() == ProbeCamera.State.STOWED) {
            return;
        }
        MeshAsset.Part segment = MeshAsset.PROBE.part("segment");
        MeshAsset.Part head = MeshAsset.PROBE.part("head");
        if (segment == null || head == null) {
            return;
        }
        float headYaw = Mth.rotLerp(partialTick, tripod.yHeadRotO, tripod.yHeadRot);
        Vec3 root = TripodGeometry.modelPoint(origin, TripodGeometry.PROBE_ROOT_PX, headYaw);
        Vec3 headPos = tripod.probePosition(partialTick);
        Vec3 look = Vec3.directionFromRotation(tripod.probePitch(), tripod.probeYaw());
        Vec3 end = headPos.subtract(look.scale(HEAD_BACK));
        double span = root.distanceTo(end);
        // Щупальце свисает из-под колпака и подходит к камере сзади-сверху
        Vec3 c1 = root.add(0.0, -0.45 * span, 0.0);
        Vec3 c2 = end.subtract(look.scale(0.25 * span)).add(0.0, 0.2 * span, 0.0);

        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        Vec3 previous = root;
        for (int i = 1; i <= LINKS; i++) {
            double t = (double) i / LINKS;
            Vec3 point = bezier(root, c1, c2, end, t);
            float thickness = Mth.lerp((float) t, ROOT_SCALE, TIP_SCALE);
            link(poseStack, segment, buffer, tripod, previous, point, origin, thickness);
            previous = point;
        }

        if (!ProbeView.isViewing(tripod)) {
            poseStack.pushPose();
            poseStack.translate(headPos.x - origin.x, headPos.y - origin.y, headPos.z - origin.z);
            poseStack.mulPose(Axis.YP.rotationDegrees(-tripod.probeYaw()));
            poseStack.mulPose(Axis.XP.rotationDegrees(tripod.probePitch()));
            MeshAsset.draw(poseStack, head, buffer, light(tripod, headPos), OverlayTexture.NO_OVERLAY, -1);
            poseStack.popPose();
        }
        // Смотрящему из камеры свечение у объектива забило бы кадр: светят блоки света
        if (tripod.probeLamp() && !ProbeView.isViewing(tripod)) {
            lamp(tripod, poseStack, buffers, origin, camera, headPos, look, night);
        }
    }

    /** Звено от a до b: сетка звена — 1 блок вдоль +Y, растягивается по длине. */
    private static void link(PoseStack poseStack, MeshAsset.Part segment, VertexConsumer buffer, TripodEntity tripod,
                             Vec3 a, Vec3 b, Vec3 origin, float thickness) {
        Vec3 d = b.subtract(a);
        double length = d.length();
        if (length < 1.0e-4) {
            return;
        }
        Vector3f dir = new Vector3f((float) (d.x / length), (float) (d.y / length), (float) (d.z / length));
        poseStack.pushPose();
        poseStack.translate(a.x - origin.x, a.y - origin.y, a.z - origin.z);
        poseStack.mulPose(new Quaternionf().rotationTo(UP, dir));
        // Звенья чуть внахлёст, чтобы на изгибе не было щелей
        poseStack.scale(thickness, (float) length * 1.12f, thickness);
        MeshAsset.draw(poseStack, segment, buffer, light(tripod, a.lerp(b, 0.5)), OverlayTexture.NO_OVERLAY, -1);
        poseStack.popPose();
    }

    private static int light(TripodEntity tripod, Vec3 at) {
        return LevelRenderer.getLightColor(tripod.level(), BlockPos.containing(at));
    }

    private static void lamp(TripodEntity tripod, PoseStack poseStack, MultiBufferSource buffers, Vec3 origin,
                             Vec3 camera, Vec3 headPos, Vec3 look, float night) {
        Vec3 lens = headPos.add(look.scale(0.3));
        BlockHitResult hit = tripod.level().clip(new ClipContext(lens, lens.add(look.scale(LAMP_RANGE)),
                ClipContext.Block.VISUAL, ClipContext.Fluid.ANY, tripod));
        double length = hit.getType() == HitResult.Type.MISS ? LAMP_RANGE : hit.getLocation().distanceTo(lens);
        float strength = 0.25f + 0.75f * night;
        VertexConsumer glow = buffers.getBuffer(HeatRayRenderer.ADDITIVE);
        var pose = poseStack.last().pose();
        Vec3 from = lens.subtract(origin);
        HeatRayRenderer.disc(glow, pose, from, camera.subtract(origin), 0.45f, LAMP_LIGHT, 0.8f * strength);
        LampRenderer.cone(glow, pose, from, look, length, Math.toRadians(14.0), 0.14f * strength);
        LampRenderer.cone(glow, pose, from, look, length, Math.toRadians(6.0), 0.18f * strength);
    }

    private static Vec3 bezier(Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3, double t) {
        double u = 1.0 - t;
        return p0.scale(u * u * u).add(p1.scale(3 * u * u * t)).add(p2.scale(3 * u * t * t)).add(p3.scale(t * t * t));
    }
}
