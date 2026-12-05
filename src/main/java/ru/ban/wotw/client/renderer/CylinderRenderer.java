package ru.ban.wotw.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.client.model.MeshAsset;
import ru.ban.wotw.entity.CylinderEntity;

/**
 * Цилиндр из сетки tools/model/gen_cylinder.py: ось — по курсу и наклону сущности,
 * раскалённое свечение поверх корпуса, крышка отвинчивается вращаясь и падает рядом.
 */
public class CylinderRenderer extends EntityRenderer<CylinderEntity> {
    private static final ResourceLocation TEXTURE = WotwMod.id("textures/entity/cylinder.png");
    private static final float LID_TURNS = 3.0f;
    private static final float LID_OUT = 0.9f;

    public CylinderRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.0f;
    }

    @Override
    public void render(CylinderEntity cylinder, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        MeshAsset.Part hull = MeshAsset.CYLINDER.part("hull");
        MeshAsset.Part hole = MeshAsset.CYLINDER.part("hole");
        MeshAsset.Part lid = MeshAsset.CYLINDER.part("lid");
        MeshAsset.Part seams = MeshAsset.CYLINDER.part("seams");
        if (hull == null) {
            return;
        }
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        poseStack.pushPose();
        poseStack.translate(0.0f, (float) CylinderEntity.RADIUS, 0.0f);
        poseStack.mulPose(Axis.YP.rotationDegrees(-cylinder.getViewYRot(partialTick)));
        poseStack.mulPose(Axis.XP.rotationDegrees(cylinder.getViewXRot(partialTick)));
        // Раскалённый цилиндр светится сам
        float heat = cylinder.heat();
        int light = heat > 0.2f ? 0xF000F0 : packedLight;
        MeshAsset.draw(poseStack, hull, buffer, light, OverlayTexture.NO_OVERLAY, -1);
        if (seams != null) {
            MeshAsset.draw(poseStack, seams, buffer, light, OverlayTexture.NO_OVERLAY, -1);
        }
        if (hole != null) {
            MeshAsset.draw(poseStack, hole, buffer, packedLight, OverlayTexture.NO_OVERLAY, -1);
        }
        if (lid != null) {
            poseStack.pushPose();
            lidPose(cylinder, poseStack);
            MeshAsset.draw(poseStack, lid, buffer, light, OverlayTexture.NO_OVERLAY, -1);
            poseStack.popPose();
        }
        if (heat > 0.0f) {
            VertexConsumer glow = buffers.getBuffer(HeatRayRenderer.ADDITIVE);
            float pulse = 0.85f + 0.15f * Mth.sin((cylinder.tickCount + partialTick) * 0.3f);
            MeshAsset.drawGlow(poseStack, hull, glow, 1.0f, 0.42f, 0.12f, 0.45f * heat * pulse);
            if (seams != null) {
                // Швы колец раскалены сильнее всего и остывают последними
                MeshAsset.drawGlow(poseStack, seams, glow, 1.0f, 0.75f, 0.35f, Math.min(1.0f, 1.6f * (float) Math.sqrt(heat)));
            }
        }
        poseStack.popPose();
        super.render(cylinder, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    /** Крышка: отвинчивается (вращение и выход вдоль оси), затем отваливается и ложится рядом. */
    private static void lidPose(CylinderEntity cylinder, PoseStack poseStack) {
        float half = (float) (CylinderEntity.LENGTH * 0.5);
        switch (cylinder.state()) {
            case UNSCREWING -> {
                float p = cylinder.progress();
                poseStack.translate(0.0f, 0.0f, -LID_OUT * p);
                poseStack.mulPose(Axis.ZP.rotationDegrees(360.0f * LID_TURNS * p));
            }
            case OPEN, DONE -> {
                // Упала с торца на землю плашмя
                poseStack.translate(0.0f, -(float) CylinderEntity.RADIUS * 0.9f, -half - 1.5f);
                poseStack.mulPose(Axis.XP.rotationDegrees(-75.0f));
                poseStack.translate(0.0f, 0.0f, half);
            }
            default -> {
            }
        }
    }

    @Override
    public ResourceLocation getTextureLocation(CylinderEntity cylinder) {
        return TEXTURE;
    }
}
