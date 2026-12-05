package ru.ban.wotw.client.renderer;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.client.model.TripodModel;
import ru.ban.wotw.config.WotwClientConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.weapon.HeatRay;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Модель собрана в масштабе 1:3, рендерер доводит её до ~30 блоков. */
public class TripodRenderer extends GeoEntityRenderer<TripodEntity> {
    private static final float SHADOW_RADIUS = 4.0f;
    private static final float BEAM_HALF_WIDTH = 0.12f;
    private static final float[] BEAM_COLOR = {1.0f, 0.95f, 0.8f, 0.85f};

    public TripodRenderer(EntityRendererProvider.Context context) {
        super(context, new TripodModel());
        withScale(TripodGeometry.MODEL_SCALE);
        this.shadowRadius = SHADOW_RADIUS;
    }

    @Override
    public void render(TripodEntity tripod, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        super.render(tripod, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        if (WotwClientConfig.VISIBLE_BEAM.get() && tripod.beamState() == HeatRay.State.FIRING) {
            Vec3 origin = tripod.getPosition(partialTick);
            Vec3 from = tripod.muzzle(partialTick).subtract(origin);
            Vec3 to = tripod.beamEnd().subtract(origin);
            renderBeam(poseStack, bufferSource.getBuffer(RenderType.lightning()), from, to);
        }
    }

    /** Яркий луч из двух скрещённых полос; включается флагом visibleBeam. */
    private static void renderBeam(PoseStack poseStack, VertexConsumer buffer, Vec3 from, Vec3 to) {
        Vec3 dir = to.subtract(from);
        if (dir.lengthSqr() < 1.0e-6) {
            return;
        }
        Vec3 side = dir.cross(new Vec3(0.0, 1.0, 0.0));
        if (side.lengthSqr() < 1.0e-6) {
            side = new Vec3(1.0, 0.0, 0.0);
        }
        side = side.normalize().scale(BEAM_HALF_WIDTH);
        Vec3 up = side.cross(dir).normalize().scale(BEAM_HALF_WIDTH);
        Matrix4f pose = poseStack.last().pose();
        strip(buffer, pose, from, to, side);
        strip(buffer, pose, from, to, up);
    }

    private static void strip(VertexConsumer buffer, Matrix4f pose, Vec3 from, Vec3 to, Vec3 offset) {
        vertex(buffer, pose, from.subtract(offset));
        vertex(buffer, pose, from.add(offset));
        vertex(buffer, pose, to.add(offset));
        vertex(buffer, pose, to.subtract(offset));
    }

    private static void vertex(VertexConsumer buffer, Matrix4f pose, Vec3 p) {
        Vector3f v = new Vector3f((float) p.x, (float) p.y, (float) p.z);
        buffer.addVertex(pose, v.x, v.y, v.z).setColor(BEAM_COLOR[0], BEAM_COLOR[1], BEAM_COLOR[2], BEAM_COLOR[3]);
    }
}
