package ru.ban.wotw.client.renderer;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.client.model.TripodModel;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Модель собрана в масштабе 1:3, рендерер доводит её до ~30 блоков. */
public class TripodRenderer extends GeoEntityRenderer<TripodEntity> {
    private static final float SHADOW_RADIUS = 4.0f;

    public TripodRenderer(EntityRendererProvider.Context context) {
        super(context, new TripodModel());
        withScale(TripodGeometry.MODEL_SCALE);
        this.shadowRadius = SHADOW_RADIUS;
    }

    @Override
    public void render(TripodEntity tripod, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        super.render(tripod, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        Vec3 camera = entityRenderDispatcher.camera.getPosition();
        HeatRayRenderer.render(tripod, partialTick, poseStack, bufferSource, tripod.getPosition(partialTick), camera);
    }
}
