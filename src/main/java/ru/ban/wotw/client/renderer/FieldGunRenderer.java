package ru.ban.wotw.client.renderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.client.model.MeshAsset;
import ru.ban.wotw.entity.FieldGunEntity;
import ru.ban.wotw.entity.ShellEntity;

/**
 * Полевая пушка из сетки tools/model/gen_field_gun.py: лафет поворачивается
 * за наводкой, ствол наклоняется вокруг цапф и откатывается после выстрела.
 * Наводчику рисуется траектория снаряда и точка падения.
 */
public class FieldGunRenderer extends EntityRenderer<FieldGunEntity> {
    private static final ResourceLocation TEXTURE = WotwMod.id("textures/entity/field_gun.png");
    private static final float RECOIL_BLOCKS = 0.45f;
    private static final int PREVIEW_TICKS = 200;
    private static final int PREVIEW_DOT_EVERY = 2;
    private static final float[] PREVIEW = {1.0f, 0.85f, 0.55f};
    private static final float[] IMPACT = {1.0f, 0.4f, 0.25f};

    public FieldGunRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.0f;
    }

    @Override
    public void render(FieldGunEntity gun, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        MeshAsset.Part carriage = MeshAsset.FIELD_GUN.part("carriage");
        MeshAsset.Part barrel = MeshAsset.FIELD_GUN.part("barrel");
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - gun.aimYaw(partialTick)));
        if (carriage != null) {
            MeshAsset.draw(poseStack, carriage, buffer, packedLight, OverlayTexture.NO_OVERLAY, -1);
        }
        if (barrel != null) {
            float pivot = (float) FieldGunEntity.TRUNNION_Y;
            poseStack.pushPose();
            poseStack.translate(0.0f, pivot, 0.0f);
            poseStack.mulPose(Axis.XP.rotationDegrees(gun.aimPitch(partialTick)));
            poseStack.translate(0.0f, 0.0f, RECOIL_BLOCKS * gun.recoil(partialTick));
            poseStack.translate(0.0f, -pivot, 0.0f);
            MeshAsset.draw(poseStack, barrel, buffer, packedLight, OverlayTexture.NO_OVERLAY, -1);
            poseStack.popPose();
        }
        poseStack.popPose();
        if (Minecraft.getInstance().player != null && Minecraft.getInstance().player.getVehicle() == gun) {
            renderTrajectory(gun, partialTick, poseStack, buffers);
        }
        super.render(gun, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    /** Та же модель полёта, что у снаряда: сдвиг на скорость, затем v ← v·0,99 − g. */
    private void renderTrajectory(FieldGunEntity gun, float partialTick, PoseStack poseStack,
                                  MultiBufferSource buffers) {
        Vec3 origin = gun.getPosition(partialTick);
        Vec3 eye = entityRenderDispatcher.camera.getPosition().subtract(origin);
        VertexConsumer buffer = buffers.getBuffer(HeatRayRenderer.ADDITIVE);
        Matrix4f pose = poseStack.last().pose();
        Vec3 pos = gun.muzzle(partialTick);
        Vec3 velocity = FieldGunEntity.barrelDirection(gun.aimYaw(partialTick), gun.aimPitch(partialTick))
                .scale(FieldGunEntity.SHELL_SPEED);
        for (int t = 0; t < PREVIEW_TICKS; t++) {
            Vec3 next = pos.add(velocity);
            BlockHitResult hit = gun.level().clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.ANY, gun));
            if (hit.getType() != HitResult.Type.MISS) {
                Vec3 at = hit.getLocation().subtract(origin);
                HeatRayRenderer.disc(buffer, pose, at.add(0.0, 0.05, 0.0), at.add(0.0, 1.0, 0.0), 2.5f, IMPACT, 0.45f);
                HeatRayRenderer.disc(buffer, pose, at, eye, 0.6f, IMPACT, 0.9f);
                return;
            }
            if (t % PREVIEW_DOT_EVERY == 0 && t > 0) {
                Vec3 local = pos.subtract(origin);
                float size = (float) Math.max(0.12, local.distanceTo(eye) * 0.006);
                HeatRayRenderer.disc(buffer, pose, local, eye, size, PREVIEW, 0.55f);
            }
            pos = next;
            velocity = velocity.scale(FieldGunEntity.SHELL_DRAG).subtract(0.0, ShellEntity.GRAVITY, 0.0);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(FieldGunEntity gun) {
        return TEXTURE;
    }
}
