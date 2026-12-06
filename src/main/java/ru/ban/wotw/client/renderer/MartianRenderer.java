package ru.ban.wotw.client.renderer;

import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Quaternionf;
import org.joml.Vector3f;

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

/**
 * Марсианин по роману из сетки gen_martian.py. Туша дышит — медленно вздувается и опадает;
 * щупальца шевелятся волной, а на ходу попеременно тянутся вперёд и подтягивают тушу;
 * веки моргают. Пространство сетки: блоки, x отражён, морда на -z.
 */
public class MartianRenderer extends EntityRenderer<MartianEntity> {
    private static final ResourceLocation TEXTURE = WotwMod.id("textures/entity/martian.png");
    private static final int TENTACLES = 16;
    private static final float BLINK_ANGLE = 72.0f;
    private static final int BLINK_TICKS = 7;
    private static final float GROUND = 0.03f;
    /** Ближе этого — полная модель, дальше — облегчённая. */
    private static final double FULL_DETAIL_DISTANCE = 10.0;
    /** Степени доли длины щупальца для волны и шага: считаются один раз на часть, а не каждый кадр. */
    private static final Map<float[], float[]> WEIGHTS = new WeakHashMap<>();

    public MartianRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.0f;
    }

    @Override
    public void render(MartianEntity martian, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffers, int packedLight) {
        boolean near = entityRenderDispatcher.distanceToSqr(martian)
                < FULL_DETAIL_DISTANCE * FULL_DETAIL_DISTANCE;
        MeshAsset mesh = near ? MeshAsset.MARTIAN : MeshAsset.MARTIAN_LOD;
        MeshAsset.Part body = mesh.part("body");
        if (body == null) {
            return;
        }
        VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        int overlay = LivingEntityRenderer.getOverlayCoords(martian, 0.0f);
        float time = martian.tickCount + partialTick;
        float bodyYaw = Mth.rotLerp(partialTick, martian.yBodyRotO, martian.yBodyRot);
        float dying = martian.deathTime > 0 ? Math.min(1.0f, (martian.deathTime + partialTick) / 20.0f) : 0.0f;
        float alive = 1.0f - dying;
        float walkSpeed = Math.min(1.0f, martian.walkAnimation.speed(partialTick)) * alive;
        float crawl = martian.walkAnimation.position(partialTick) * 0.5f;
        // Пучки тянут попеременно, поэтому туша рывками идёт вперёд на каждом подтягивании
        float surge = 0.07f * walkSpeed * Mth.sin(2.0f * crawl);
        float lift = 0.03f * walkSpeed * Math.max(0.0f, Mth.sin(2.0f * crawl));
        float breath = Mth.sin(time * 0.07f + martian.getId()) * alive;

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
        poseStack.translate(0.0f, lift, -surge);

        poseStack.pushPose();
        float swell = 1.0f + 0.022f * breath + 0.12f * dying;
        poseStack.scale(swell, 1.0f + 0.032f * breath - 0.35f * dying, swell);
        MeshAsset.draw(poseStack, body, buffer, packedLight, overlay, -1);
        float blink = Math.max(blink(martian, time), dying);
        drawLid(poseStack, mesh, "lid_l", blink, buffer, packedLight, overlay);
        drawLid(poseStack, mesh, "lid_r", blink, buffer, packedLight, overlay);
        poseStack.popPose();

        float[][] roots = tentacleRoots(mesh);
        TentacleMotion motion = new TentacleMotion(roots, time, walkSpeed, crawl, surge, lift, alive, dying);
        for (String name : new String[] {"tentacles_l", "tentacles_r"}) {
            MeshAsset.Part part = mesh.part(name);
            if (part != null && part.attrsPerVertex() >= 3) {
                float[] weights = WEIGHTS.computeIfAbsent(part.attrs(), MartianRenderer::weights);
                MeshAsset.drawDeformed(poseStack, part, buffer, packedLight, overlay, -1,
                        (i, p) -> motion.apply(part.attrs(), weights, i, p));
            }
        }
        poseStack.popPose();
        super.render(martian, entityYaw, partialTick, poseStack, buffers, packedLight);
    }

    /** На вершину: доля длины в степенях 1,2 (шаг), 1,3 (волна вбок), 1,5 (волна вверх). */
    private static float[] weights(float[] attrs) {
        int count = attrs.length / 3;
        float[] out = new float[count * 3];
        for (int i = 0; i < count; i++) {
            double along = attrs[i * 3 + 1];
            out[i * 3] = (float) Math.pow(along, 1.2);
            out[i * 3 + 1] = (float) Math.pow(along, 1.3);
            out[i * 3 + 2] = (float) Math.pow(along, 1.5);
        }
        return out;
    }

    /** 0…1: насколько закрыты веки. Моргает раз в 3–6 с, у каждого марсианина свой ритм. */
    private static float blink(MartianEntity martian, float time) {
        int period = 60 + Math.floorMod(martian.getId() * 37, 60);
        float phase = (time + martian.getId() * 13) % period;
        if (phase >= BLINK_TICKS) {
            return 0.0f;
        }
        float close = BLINK_TICKS * 0.35f;
        return phase < close ? phase / close : 1.0f - (phase - close) / (BLINK_TICKS - close);
    }

    /** Веко поворачивается вокруг центра глаза; ось отражена вместе с сеткой, поэтому угол со знаком минус. */
    private static void drawLid(PoseStack poseStack, MeshAsset mesh, String name, float closed, VertexConsumer buffer,
                                int light, int overlay) {
        MeshAsset.Part part = mesh.part(name);
        float[] pivot = mesh.extra(name);
        if (part == null) {
            return;
        }
        if (pivot == null || closed <= 0.0f) {
            MeshAsset.draw(poseStack, part, buffer, light, overlay, -1);
            return;
        }
        poseStack.pushPose();
        poseStack.translate(pivot[0], pivot[1], pivot[2]);
        poseStack.mulPose(new Quaternionf().rotationAxis(-closed * BLINK_ANGLE * Mth.DEG_TO_RAD,
                pivot[3], pivot[4], pivot[5]));
        poseStack.translate(-pivot[0], -pivot[1], -pivot[2]);
        MeshAsset.draw(poseStack, part, buffer, light, overlay, -1);
        poseStack.popPose();
    }

    /** Для каждого щупальца: боковое направление волны (x, z) из направления выноса. */
    private static float[][] tentacleRoots(MeshAsset mesh) {
        float[][] roots = new float[TENTACLES][];
        for (int i = 0; i < TENTACLES; i++) {
            float[] extra = mesh.extra("tentacle_" + i);
            roots[i] = extra == null ? new float[] {1.0f, 0.0f} : new float[] {-extra[4], extra[3]};
        }
        return roots;
    }

    /**
     * Смещение вершины щупальца: волна бежит от корня к кончику (корень неподвижен); на ходу
     * пучок выбрасывает кончики вперёд и приподнимает, потом прижимает и тянет назад, а кончики
     * держатся за землю, пока туша подтягивается.
     */
    private record TentacleMotion(float[][] lateral, float time, float walkSpeed, float crawl, float surge,
                                  float lift, float alive, float dying) {
        void apply(float[] attrs, float[] weights, int vertex, Vector3f p) {
            int id = Mth.clamp((int) attrs[vertex * 3], 0, TENTACLES - 1);
            float along = attrs[vertex * 3 + 1];
            float dist = attrs[vertex * 3 + 2];
            float phase = id * 1.7f;
            float[] side = lateral[id];
            float groundY = Math.min(p.y, GROUND);

            float sway = (0.10f + 0.06f * walkSpeed) * alive * weights[vertex * 3 + 1]
                    * Mth.sin(time * 0.11f - dist * 2.4f + phase);
            p.x += side[0] * sway;
            p.z += side[1] * sway;
            p.y += 0.07f * alive * weights[vertex * 3 + 2] * Mth.sin(time * 0.08f - dist * 1.8f + phase * 1.3f);

            float stroke = crawl + (id < TENTACLES / 2 ? 0.0f : Mth.PI);
            float reach = weights[vertex * 3] * walkSpeed;
            p.z -= 0.22f * reach * Mth.sin(stroke);
            p.y += 0.12f * reach * Math.max(0.0f, Mth.cos(stroke));
            p.z += surge * along;
            p.y -= lift * along;

            // Мёртвые щупальца опадают на землю
            p.y -= p.y * 0.75f * dying * along;
            p.y = Math.max(p.y, groundY);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(MartianEntity martian) {
        return TEXTURE;
    }
}
