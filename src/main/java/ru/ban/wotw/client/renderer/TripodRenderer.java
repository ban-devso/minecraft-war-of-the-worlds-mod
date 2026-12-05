package ru.ban.wotw.client.renderer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.client.model.TripodMesh;
import ru.ban.wotw.client.model.TripodModel;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodFall;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Модель собрана в масштабе 1:3, рендерер доводит её до ~30 блоков. */
public class TripodRenderer extends GeoEntityRenderer<TripodEntity> {
    private static final float SHADOW_RADIUS = 4.0f;
    /** Высота крепления проводов под корпусом, блоки модели (112 px). */
    private static final float WIRE_TOP = 112.0f / 16.0f;

    private final Vector3f position = new Vector3f();
    private final Vector3f normal = new Vector3f();
    /** Темнота у текущей машины: 0 днём, 1 ночью; считается перед отрисовкой. */
    private float night;
    /** Низ мира в пространстве модели и доля падения: по ним свисают провода. */
    private final Vector3f droop = new Vector3f();
    private float droopWeight;

    public TripodRenderer(EntityRendererProvider.Context context) {
        super(context, new TripodModel());
        withScale(TripodGeometry.MODEL_SCALE);
        this.shadowRadius = SHADOW_RADIUS;
    }

    /** Кость с гладкой сеткой рисуется сеткой, без сетки — кубами из geo.json. */
    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight,
                                  int packedOverlay, int colour) {
        if (bone.isHidden()) {
            return;
        }
        TripodMesh.Part part = TripodMesh.part(bone.getName());
        if (part == null) {
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, colour);
            return;
        }
        drawPart(poseStack, part, buffer, packedLight, packedOverlay, colour);
        TripodMesh.Part wires = TripodMesh.part(bone.getName() + "#wires");
        if (wires != null) {
            drawWires(poseStack, wires, buffer, packedLight, packedOverlay, colour);
        }
        // Стёкла глаз: днём тёмные, в темноте — горящие фонари в полную яркость
        boolean lit = night >= LampRenderer.LIT_THRESHOLD && !animatable.isDowned();
        TripodMesh.Part glass = TripodMesh.part(bone.getName() + (lit ? "#lamp" : "#eye"));
        if (glass != null) {
            drawPart(poseStack, glass, buffer, lit ? LightTexture.FULL_BRIGHT : packedLight, packedOverlay, colour);
        }
    }

    /**
     * Провода под корпусом: у сбитой машины каждая вершина уходит вдоль «низа»
     * мира пропорционально тому, насколько она ниже места крепления, — провода свисают.
     */
    private void drawWires(PoseStack poseStack, TripodMesh.Part part, VertexConsumer buffer, int light, int overlay,
                           int colour) {
        if (droopWeight <= 0.0f) {
            drawPart(poseStack, part, buffer, light, overlay, colour);
            return;
        }
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        float[] p = part.positions();
        float[] n = part.normals();
        float[] uv = part.uvs();
        float bendX = (droop.x) * droopWeight;
        float bendY = (droop.y + 1.0f) * droopWeight;
        float bendZ = (droop.z) * droopWeight;
        for (int i = 0, count = part.vertexCount(); i < count; i++) {
            float hang = Math.max(0.0f, WIRE_TOP - p[i * 3 + 1]);
            pose.transformPosition(p[i * 3] + bendX * hang, p[i * 3 + 1] + bendY * hang, p[i * 3 + 2] + bendZ * hang,
                    position);
            normalMatrix.transform(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], normal).normalize();
            buffer.addVertex(position.x, position.y, position.z, colour, uv[i * 2], uv[i * 2 + 1],
                    overlay, light, normal.x, normal.y, normal.z);
        }
    }

    private void drawPart(PoseStack poseStack, TripodMesh.Part part, VertexConsumer buffer, int light, int overlay,
                          int colour) {
        Matrix4f pose = poseStack.last().pose();
        Matrix3f normalMatrix = poseStack.last().normal();
        float[] p = part.positions();
        float[] n = part.normals();
        float[] uv = part.uvs();
        for (int i = 0, count = part.vertexCount(); i < count; i++) {
            pose.transformPosition(p[i * 3], p[i * 3 + 1], p[i * 3 + 2], position);
            normalMatrix.transform(n[i * 3], n[i * 3 + 1], n[i * 3 + 2], normal).normalize();
            buffer.addVertex(position.x, position.y, position.z, colour, uv[i * 2], uv[i * 2 + 1],
                    overlay, light, normal.x, normal.y, normal.z);
        }
    }

    @Override
    public void render(TripodEntity tripod, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        night = LampRenderer.nightFactor(tripod, partialTick);
        boolean falling = tripod.isDowned();
        droopWeight = 0.0f;
        if (falling) {
            float progress = tripod.fallProgress(partialTick);
            Vec3 down = TripodFall.unrotate(new Vec3(0.0, -1.0, 0.0), tripod.fallDirection(), progress);
            Vec3 model = TripodGeometry.worldToModel(down.x, down.y, down.z,
                    Mth.rotLerp(partialTick, tripod.yBodyRotO, tripod.yBodyRot)).normalize();
            droop.set((float) model.x, (float) model.y, (float) model.z);
            droopWeight = progress;
        }
        if (falling) {
            // Сбитая машина валится целиком вокруг основания в сторону подбитых ног
            Vec3 axis = TripodFall.axis(tripod.fallDirection());
            float pivot = (float) (tripod.fallPivot(Vec3.ZERO).y);
            poseStack.pushPose();
            poseStack.translate(0.0f, pivot, 0.0f);
            poseStack.mulPose(new Quaternionf().rotationAxis(
                    (float) TripodFall.angle(tripod.fallProgress(partialTick)), (float) axis.x, 0.0f, (float) axis.z));
            poseStack.translate(0.0f, -pivot, 0.0f);
        }
        super.render(tripod, entityYaw, partialTick, poseStack, bufferSource, packedLight);
        if (falling) {
            poseStack.popPose();
            return;
        }
        Vec3 camera = entityRenderDispatcher.camera.getPosition();
        LampRenderer.render(tripod, partialTick, poseStack, bufferSource, tripod.getPosition(partialTick), camera,
                night);
        Vec3 muzzle = ((TripodModel) getGeoModel()).renderedMuzzle();
        HeatRayRenderer.render(tripod, partialTick, poseStack, bufferSource, tripod.getPosition(partialTick), camera,
                muzzle);
    }
}
