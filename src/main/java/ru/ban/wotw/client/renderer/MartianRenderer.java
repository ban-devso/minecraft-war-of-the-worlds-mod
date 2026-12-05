package ru.ban.wotw.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.client.model.MeshAsset;
import ru.ban.wotw.entity.MartianEntity;

/**
 * Марсианин-гуманоид из сетки gen_martian.py: шагает, крутит головой, дышит
 * и машет рукой подошедшему игроку. Шарниры повторяют PIVOTS генератора (x отражён).
 */
public class MartianRenderer extends EntityRenderer<MartianEntity> {
    private static final ResourceLocation TEXTURE = WotwMod.id("textures/entity/martian.png");
    private static final float PX = 1.0f / 16.0f;
    private static final float WAVE_NEAR = 4.0f;
    private static final float WAVE_FAR = 8.0f;

    public MartianRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.45f;
    }

    @Override
    public void render(MartianEntity martian, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        MeshAsset.Part body = MeshAsset.MARTIAN.part("body");
        if (body == null) {
            return;
        }
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = LivingEntityRenderer.getOverlayCoords(martian, 0.0f);
        float time = martian.tickCount + partialTick;
        float bodyYaw = Mth.rotLerp(partialTick, martian.yBodyRotO, martian.yBodyRot);
        float headYaw = Mth.wrapDegrees(Mth.rotLerp(partialTick, martian.yHeadRotO, martian.yHeadRot) - bodyYaw);
        float headPitch = Mth.lerp(partialTick, martian.xRotO, martian.getXRot());
        float walkPos = martian.walkAnimation.position(partialTick);
        float walkSpeed = Math.min(1.0f, martian.walkAnimation.speed(partialTick));
        float swing = Mth.sin(walkPos * 0.75f) * walkSpeed;
        float wave = waveAmount(martian, partialTick) * (1.0f - walkSpeed);

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
        if (martian.deathTime > 0) {
            // Медленно оседает навзничь
            float d = Math.min(1.0f, (martian.deathTime + partialTick) / 20.0f);
            poseStack.mulPose(Axis.XP.rotationDegrees(-85.0f * d * d));
        }
        // Шаг слегка подбрасывает корпус, дыхание — едва заметно
        float bob = Math.abs(Mth.cos(walkPos * 0.75f)) * walkSpeed * 0.04f + 0.006f * Mth.sin(time * 0.1f);
        poseStack.translate(0.0f, bob, 0.0f);

        drawPart(poseStack, "body", buffer, packedLight, overlay);

        poseStack.pushPose();
        pivot(poseStack, 0.0f, 30.0f, 0.2f);
        poseStack.mulPose(Axis.YP.rotationDegrees(-Mth.clamp(headYaw, -70.0f, 70.0f)));
        poseStack.mulPose(Axis.XP.rotationDegrees(-Mth.clamp(headPitch, -40.0f, 40.0f)));
        // Склоняет голову набок, когда машет
        poseStack.mulPose(Axis.ZP.rotationDegrees(8.0f * wave + 3.0f * Mth.sin(time * 0.05f)));
        unpivot(poseStack, 0.0f, 30.0f, 0.2f);
        drawPart(poseStack, "head", buffer, packedLight, overlay);
        poseStack.popPose();

        for (int side = 1; side >= -1; side -= 2) {
            String s = side > 0 ? "l" : "r";
            // Руки — вразнобой с ногами; правая машет
            float armSwing = -swing * 28.0f * side;
            float idle = 3.0f * Mth.sin(time * 0.06f + side);
            float raise = side < 0 ? wave : 0.0f;
            poseStack.pushPose();
            pivot(poseStack, 4.2f * side, 27.4f, 0.2f);
            poseStack.mulPose(Axis.XP.rotationDegrees(armSwing + idle - 20.0f * raise));
            poseStack.mulPose(Axis.ZP.rotationDegrees(-side * (6.0f + 140.0f * raise
                    + 14.0f * raise * Mth.sin(time * 0.35f))));
            unpivot(poseStack, 4.2f * side, 27.4f, 0.2f);
            drawPart(poseStack, "arm_" + s, buffer, packedLight, overlay);
            pivot(poseStack, 4.9f * side, 19.6f, 0.6f);
            float elbow = -12.0f - 10.0f * walkSpeed - 25.0f * raise * (0.6f + 0.4f * Mth.sin(time * 0.35f));
            poseStack.mulPose(Axis.XP.rotationDegrees(elbow));
            unpivot(poseStack, 4.9f * side, 19.6f, 0.6f);
            drawPart(poseStack, "forearm_" + s, buffer, packedLight, overlay);
            poseStack.popPose();

            float legSwing = swing * 34.0f * side;
            poseStack.pushPose();
            pivot(poseStack, 2.2f * side, 16.0f, 0.2f);
            poseStack.mulPose(Axis.XP.rotationDegrees(legSwing));
            unpivot(poseStack, 2.2f * side, 16.0f, 0.2f);
            drawPart(poseStack, "leg_" + s, buffer, packedLight, overlay);
            pivot(poseStack, 2.4f * side, 8.6f, -0.5f);
            // Колено гнётся, когда нога идёт вперёд
            float knee = Math.max(0.0f, Mth.sin(walkPos * 0.75f * side + 1.2f)) * walkSpeed * 40.0f;
            poseStack.mulPose(Axis.XP.rotationDegrees(knee));
            unpivot(poseStack, 2.4f * side, 8.6f, -0.5f);
            drawPart(poseStack, "shin_" + s, buffer, packedLight, overlay);
            poseStack.popPose();
        }
        poseStack.popPose();
        super.render(martian, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    /** 0…1: насколько поднята рука для приветствия ближайшему игроку. */
    private static float waveAmount(MartianEntity martian, float partialTick) {
        if (martian.deathTime > 0) {
            return 0.0f;
        }
        Player player = martian.level().getNearestPlayer(martian, WAVE_FAR);
        if (player == null || player.isSpectator()) {
            return 0.0f;
        }
        float distance = martian.distanceTo(player);
        return 1.0f - Mth.clamp((distance - WAVE_NEAR) / (WAVE_FAR - WAVE_NEAR), 0.0f, 1.0f);
    }

    private static void drawPart(PoseStack poseStack, String name, VertexConsumer buffer, int light, int overlay) {
        MeshAsset.Part part = MeshAsset.MARTIAN.part(name);
        if (part != null) {
            MeshAsset.draw(poseStack, part, buffer, light, overlay, -1);
        }
    }

    /** Шарнир в пикселях генератора: x в сетке отражён. */
    private static void pivot(PoseStack poseStack, float x, float y, float z) {
        poseStack.translate(-x * PX, y * PX, z * PX);
    }

    private static void unpivot(PoseStack poseStack, float x, float y, float z) {
        poseStack.translate(x * PX, -y * PX, -z * PX);
    }

    @Override
    public ResourceLocation getTextureLocation(MartianEntity martian) {
        return TEXTURE;
    }
}
