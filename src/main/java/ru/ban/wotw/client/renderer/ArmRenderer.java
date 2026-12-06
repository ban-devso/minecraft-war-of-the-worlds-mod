package ru.ban.wotw.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.client.ProbeView;
import ru.ban.wotw.client.model.MeshAsset;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.weapon.TentacleTip;

/**
 * Ручное щупальце: вместо висящего переднего щупальца — изогнутая цепочка звеньев от
 * его корня до кончика и трёхпалая клешня, повёрнутая по взгляду пилота. Пустая клешня
 * раскрыта, с добычей сжата. Пилоту, смотрящему с кончика, клешня не рисуется.
 */
final class ArmRenderer {
    private static final ResourceLocation TEXTURE = WotwMod.id("textures/entity/probe.png");
    private static final int LINKS = 30;
    private static final double CLAW_BACK = 0.35;
    private static final float ROOT_SCALE = 1.35f;
    private static final float TIP_SCALE = 0.85f;
    private static final float CLAW_SCALE = 1.6f;
    private static final double BELOW_HULL = 1.5;
    private static final double NEAR_HULL = 6.0;
    private static final float OPEN_DEG = -28.0f;
    private static final float CLOSED_DEG = 12.0f;
    /** Шарнир пальца (gen_probe.FINGER_PIVOT), блоки; x сетки отражён, но шарнир на оси. */
    private static final float PIVOT_Y = 2.8f / 16.0f;
    private static final float PIVOT_Z = 0.5f / 16.0f;

    private ArmRenderer() {
    }

    /** Висящее переднее щупальце прячется, пока вместо него выпущено ручное. */
    static boolean replacesBone(TripodEntity tripod, String bone) {
        return tripod.armState() != TentacleTip.State.STOWED
                && bone.startsWith("tentacle_" + TripodGeometry.ARM_TENTACLE);
    }

    static void render(TripodEntity tripod, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       Vec3 origin) {
        if (tripod.armState() == TentacleTip.State.STOWED) {
            return;
        }
        MeshAsset.Part segment = MeshAsset.PROBE.part("segment");
        MeshAsset.Part palm = MeshAsset.PROBE.part("claw_palm");
        MeshAsset.Part finger = MeshAsset.PROBE.part("claw_finger");
        if (segment == null || palm == null || finger == null) {
            return;
        }
        float bodyYaw = Mth.rotLerp(partialTick, tripod.yBodyRotO, tripod.yBodyRot);
        Vec3 root = TripodGeometry.modelPoint(origin,
                TripodGeometry.TENTACLE_ROOTS_PX.get(TripodGeometry.ARM_TENTACLE), bodyYaw);
        Vec3 tip = tripod.armPosition(partialTick);
        Vec3 look = Vec3.directionFromRotation(tripod.armPitch(), tripod.armYaw());
        Vec3 end = tip.subtract(look.scale(CLAW_BACK));
        double span = root.distanceTo(end);
        // Щупальце сначала уходит ниже днища, а к кончику у самой машины (клетка) подходит
        // снизу: так изгиб не проходит сквозь корпус
        double below = origin.y + TripodGeometry.BODY_BOTTOM - BELOW_HULL;
        Vec3 c1 = new Vec3(root.x, Math.min(root.y - 0.45 * span, below), root.z);
        double near = Math.sqrt(end.subtract(origin).horizontalDistanceSqr());
        Vec3 c2 = near < NEAR_HULL && end.y > below
                ? new Vec3(end.x, Math.min(end.y - 0.3 * span, below), end.z)
                : end.subtract(look.scale(0.25 * span)).add(0.0, 0.2 * span, 0.0);

        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        Vec3 previous = root;
        for (int i = 1; i <= LINKS; i++) {
            double t = (double) i / LINKS;
            Vec3 point = ProbeRenderer.bezier(root, c1, c2, end, t);
            ProbeRenderer.link(poseStack, segment, buffer, tripod, previous, point, origin,
                    Mth.lerp((float) t, ROOT_SCALE, TIP_SCALE));
            previous = point;
        }
        if (ProbeView.isViewingArm(tripod)) {
            return;
        }
        int light = ProbeRenderer.light(tripod, tip);
        float grip = tripod.armHeldId() >= 0 ? CLOSED_DEG : OPEN_DEG;
        poseStack.pushPose();
        poseStack.translate(end.x - origin.x, end.y - origin.y, end.z - origin.z);
        poseStack.mulPose(Axis.YP.rotationDegrees(-tripod.armYaw()));
        poseStack.mulPose(Axis.XP.rotationDegrees(tripod.armPitch()));
        poseStack.scale(CLAW_SCALE, CLAW_SCALE, CLAW_SCALE);
        MeshAsset.draw(poseStack, palm, buffer, light, OverlayTexture.NO_OVERLAY, -1);
        for (int i = 0; i < 3; i++) {
            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(120.0f * i));
            poseStack.translate(0.0f, PIVOT_Y, PIVOT_Z);
            poseStack.mulPose(Axis.XP.rotationDegrees(grip));
            poseStack.translate(0.0f, -PIVOT_Y, -PIVOT_Z);
            MeshAsset.draw(poseStack, finger, buffer, light, OverlayTexture.NO_OVERLAY, -1);
            poseStack.popPose();
        }
        poseStack.popPose();
    }
}
