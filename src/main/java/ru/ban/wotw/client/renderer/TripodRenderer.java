package ru.ban.wotw.client.renderer;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.client.PilotClient;
import ru.ban.wotw.client.model.MeshAsset;
import ru.ban.wotw.client.model.TripodModel;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodFall;
import ru.ban.wotw.weapon.TentacleGrab;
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
    /** Отрисовка для пилота в виде из кабины: только ноги и хватающее щупальце. */
    private boolean cockpit;
    /** Время кадра и доля хода машины: по ним качаются нити на рее. */
    private float time;
    private float motion;
    private String grabbingTentacle;

    public TripodRenderer(EntityRendererProvider.Context context) {
        super(context, new TripodModel());
        withScale(TripodGeometry.MODEL_SCALE);
        this.shadowRadius = SHADOW_RADIUS;
    }

    /** Кость с гладкой сеткой рисуется сеткой, без сетки — кубами из geo.json. */
    @Override
    public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer, int packedLight,
                                  int packedOverlay, float red, float green, float blue, float alpha) {
        int colour = FastColor.ARGB32.color(Math.round(alpha * 255), Math.round(red * 255), Math.round(green * 255),
                Math.round(blue * 255));
        if (bone.isHidden() || cockpit && !visibleFromCockpit(bone.getName())
                || ArmRenderer.replacesBone(animatable, bone.getName())) {
            return;
        }
        MeshAsset.Part part = MeshAsset.TRIPOD.part(bone.getName());
        if (part == null) {
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, red, green, blue, alpha);
            return;
        }
        drawPart(poseStack, part, buffer, packedLight, packedOverlay, colour);
        MeshAsset.Part threads = MeshAsset.TRIPOD.part(bone.getName() + "#threads");
        if (threads != null && threads.attrsPerVertex() >= 2) {
            drawThreads(poseStack, threads, buffer, packedLight, packedOverlay, colour);
        }
        MeshAsset.Part wires = MeshAsset.TRIPOD.part(bone.getName() + "#wires");
        if (wires != null) {
            drawWires(poseStack, wires, buffer, packedLight, packedOverlay, colour);
        }
        // Стёкла глаз: днём тёмные, в темноте — горящие фонари в полную яркость
        boolean lit = night >= LampRenderer.LIT_THRESHOLD && !animatable.isDowned() && !animatable.isLifeless();
        MeshAsset.Part glass = MeshAsset.TRIPOD.part(bone.getName() + (lit ? "#lamp" : "#eye"));
        if (glass != null) {
            drawPart(poseStack, glass, buffer, lit ? LightTexture.FULL_BRIGHT : packedLight, packedOverlay, colour);
        }
    }

    /**
     * Провода под корпусом: у сбитой машины каждая вершина уходит вдоль «низа»
     * мира пропорционально тому, насколько она ниже места крепления, — провода свисают.
     */
    private void drawWires(PoseStack poseStack, MeshAsset.Part part, VertexConsumer buffer, int light, int overlay,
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
            MeshAsset.vertex(buffer, position.x, position.y, position.z, colour, uv[i * 2], uv[i * 2 + 1],
                    overlay, light, normal.x, normal.y, normal.z);
        }
    }

    /**
     * Нити на рее: качаются на ветру волной, на ходу отстают назад, у сбитой машины
     * свисают по гравитации. Чем ниже вершина под реей, тем сильнее она смещается.
     */
    private void drawThreads(PoseStack poseStack, MeshAsset.Part part, VertexConsumer buffer, int light, int overlay,
                             int colour) {
        float[] attrs = part.attrs();
        float gust = 0.10f + 0.10f * motion;
        float trail = 0.22f * motion;
        MeshAsset.drawDeformed(poseStack, part, buffer, light, overlay, colour, (i, p) -> {
            float hang = attrs[i * 2];
            float phase = attrs[i * 2 + 1];
            float weight = hang * (0.6f + 0.4f * hang);
            p.x += weight * gust * Mth.sin(time * 0.07f + phase + hang * 1.5f);
            p.z += weight * (0.7f * gust * Mth.cos(time * 0.05f + phase * 1.3f + hang) + trail);
            if (droopWeight > 0.0f) {
                p.x += droop.x * droopWeight * hang;
                p.y += (droop.y + 1.0f) * droopWeight * hang;
                p.z += droop.z * droopWeight * hang;
            }
        });
    }

    /**
     * Из кабины (экран) видны только ноги и щупальце, которое сейчас хватает;
     * колпак, корпус, клетка, руки и провода не заслоняют обзор.
     */
    private boolean visibleFromCockpit(String bone) {
        if (bone.startsWith("leg_")) {
            return true;
        }
        return grabbingTentacle != null && bone.startsWith(grabbingTentacle);
    }

    private static void drawPart(PoseStack poseStack, MeshAsset.Part part, VertexConsumer buffer, int light,
                                 int overlay, int colour) {
        MeshAsset.draw(poseStack, part, buffer, light, overlay, colour);
    }

    @Override
    public void render(TripodEntity tripod, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight) {
        night = LampRenderer.nightFactor(tripod, partialTick);
        time = tripod.tickCount + partialTick;
        double moved = Math.sqrt(Mth.square(tripod.getX() - tripod.xo) + Mth.square(tripod.getZ() - tripod.zo));
        motion = Mth.clamp((float) moved / 0.25f, 0.0f, 1.0f);
        // Пилот в виде из колпака смотрит на «экран»: своя машина не рисуется, ничто не заслоняет обзор
        Minecraft mc = Minecraft.getInstance();
        cockpit = PilotClient.piloted() == tripod && mc.options.getCameraType().isFirstPerson()
                && mc.getCameraEntity() == mc.player;
        grabbingTentacle = tripod.grabPhase() != TentacleGrab.Phase.IDLE
                ? "tentacle_" + tripod.grabTentacle() + "_seg_" : null;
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
        ProbeRenderer.render(tripod, partialTick, poseStack, bufferSource, tripod.getPosition(partialTick), camera,
                night);
        ArmRenderer.render(tripod, partialTick, poseStack, bufferSource, tripod.getPosition(partialTick));
        Vec3 muzzle = ((TripodModel) getGeoModel()).renderedMuzzle();
        HeatRayRenderer.render(tripod, partialTick, poseStack, bufferSource, tripod.getPosition(partialTick), camera,
                muzzle);
    }
}
