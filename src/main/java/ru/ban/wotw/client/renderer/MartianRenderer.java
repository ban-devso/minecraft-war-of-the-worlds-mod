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
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.client.model.MeshAsset;
import ru.ban.wotw.entity.MartianEntity;

/** Марсианин из сетки gen_martian.py: туша тяжело дышит, пучки щупалец шевелятся. */
public class MartianRenderer extends EntityRenderer<MartianEntity> {
    private static final ResourceLocation TEXTURE = WotwMod.id("textures/entity/martian.png");
    /** Корень пучков щупалец (у рта), блоки модели. */
    private static final float ROOT_Y = 6.5f / 16.0f;
    private static final float ROOT_Z = -12.7f / 16.0f;

    public MartianRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.8f;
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
        float yaw = Mth.rotLerp(partialTick, martian.yBodyRotO, martian.yBodyRot);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - yaw));
        if (martian.deathTime > 0) {
            // Оседает и расплывается
            float d = Math.min(1.0f, (martian.deathTime + partialTick) / 20.0f);
            poseStack.scale(1.0f + 0.3f * d, 1.0f - 0.6f * d, 1.0f + 0.3f * d);
        }
        // Тяжёлое дыхание: туша вздымается
        float breath = 1.0f + 0.04f * Mth.sin(time * 0.18f);
        poseStack.pushPose();
        poseStack.scale(1.0f + (breath - 1.0f) * 0.5f, breath, 1.0f + (breath - 1.0f) * 0.5f);
        MeshAsset.draw(poseStack, body, buffer, packedLight, overlay, -1);
        poseStack.popPose();
        for (int side = 0; side < 2; side++) {
            MeshAsset.Part bunch = MeshAsset.MARTIAN.part(side == 0 ? "tentacles_l" : "tentacles_r");
            if (bunch == null) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(0.0f, ROOT_Y, ROOT_Z);
            float phase = side * 1.7f;
            poseStack.mulPose(Axis.XP.rotationDegrees(8.0f * Mth.sin(time * 0.11f + phase)));
            poseStack.mulPose(Axis.ZP.rotationDegrees(6.0f * Mth.sin(time * 0.07f + phase)));
            poseStack.translate(0.0f, -ROOT_Y, -ROOT_Z);
            MeshAsset.draw(poseStack, bunch, buffer, packedLight, overlay, -1);
            poseStack.popPose();
        }
        poseStack.popPose();
        super.render(martian, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(MartianEntity martian) {
        return TEXTURE;
    }
}
