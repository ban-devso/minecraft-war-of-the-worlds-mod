package ru.ban.wotw.client.renderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.client.TripodClientEffects;
import ru.ban.wotw.config.WotwClientConfig;
import ru.ban.wotw.config.WotwConfig;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.weapon.HeatRay;

/**
 * Тепловой луч: зелёная вспышка у дула при зарядке, затем луч вытягивается
 * к цели, по нему бегут волны жара, в точке попадания — раскалённое пятно.
 * Луч — мягкая лента к камере: яркая середина и прозрачные края.
 * По книге луч почти невидим, поэтому по умолчанию он призрачный; флаг
 * visibleBeam делает его ярким.
 */
final class HeatRayRenderer {
    static final RenderType ADDITIVE = Types.ADDITIVE;

    private static final float[] CORE = {1.0f, 0.97f, 0.85f};
    private static final float[] GLOW = {1.0f, 0.55f, 0.2f};
    private static final float[] CHARGE = {0.45f, 1.0f, 0.5f};

    private static final float CORE_WIDTH = 0.55f;
    private static final float GLOW_WIDTH = 2.6f;
    /** Половина ширины ядра в радианах угла зрения, ниже которой луч не сужается. */
    private static final double MIN_ANGULAR_HALF_WIDTH = 0.012;
    private static final float GHOST_ALPHA = 0.55f;
    private static final float VISIBLE_ALPHA = 1.0f;
    /** За столько тиков луч дотягивается от дула до цели. */
    private static final float EXTEND_TICKS = 3.0f;
    private static final double SEGMENT_LENGTH = 1.5;
    private static final int MAX_SEGMENTS = 64;
    private static final float WAVE_SPEED = 0.9f;
    private static final float WAVE_LENGTH = 0.7f;
    private static final int DISC_SIDES = 12;
    private static final float CHARGE_FLARE = 3.0f;
    private static final float MUZZLE_FLARE = 1.8f;
    private static final float IMPACT_FLARE = 3.2f;

    private HeatRayRenderer() {
    }

    /**
     * @param origin позиция сущности, от которой отсчитан poseStack
     * @param camera позиция камеры в мире
     * @param renderedMuzzle дуло по кости модели в этом кадре (относительно origin) или null
     */
    static void render(TripodEntity tripod, float partialTick, PoseStack poseStack, MultiBufferSource buffers,
                       Vec3 origin, Vec3 camera, Vec3 renderedMuzzle) {
        HeatRay.State state = tripod.beamState();
        if (state == HeatRay.State.IDLE) {
            return;
        }
        float age = TripodClientEffects.beamStateAge(tripod, partialTick);
        float time = tripod.tickCount + partialTick;
        float strength = WotwClientConfig.VISIBLE_BEAM.get() ? VISIBLE_ALPHA : GHOST_ALPHA;
        VertexConsumer buffer = buffers.getBuffer(ADDITIVE);
        Matrix4f pose = poseStack.last().pose();
        Vec3 eye = camera.subtract(origin);
        Vec3 muzzle = renderedMuzzle != null ? renderedMuzzle : tripod.muzzle(partialTick).subtract(origin);

        if (state == HeatRay.State.CHARGING) {
            float charge = Mth.clamp(age / WotwConfig.HEAT_RAY_CHARGE_TICKS.get(), 0.0f, 1.0f);
            float flicker = 0.85f + 0.15f * Mth.sin(time * 4.1f);
            disc(buffer, pose, muzzle, eye, CHARGE_FLARE * charge * flicker, CHARGE, 0.9f * charge);
            disc(buffer, pose, muzzle, eye, CHARGE_FLARE * 0.35f * charge, CORE, charge);
            return;
        }

        Vec3 end = tripod.beamEnd().subtract(origin);
        float extend = Mth.clamp(age / EXTEND_TICKS, 0.0f, 1.0f);
        Vec3 tip = muzzle.lerp(end, extend * extend * (3.0f - 2.0f * extend));
        float flicker = 0.8f + 0.12f * Mth.sin(time * 5.3f) + 0.08f * Mth.sin(time * 13.7f);
        ribbon(buffer, pose, muzzle, tip, eye, GLOW_WIDTH, GLOW, 0.5f * strength * flicker, time);
        ribbon(buffer, pose, muzzle, tip, eye, CORE_WIDTH, CORE, strength * flicker, time);
        disc(buffer, pose, muzzle, eye, MUZZLE_FLARE * flicker, CHARGE, 0.8f * flicker);
        if (extend >= 1.0f) {
            disc(buffer, pose, end, eye, IMPACT_FLARE * flicker, GLOW, 0.7f * strength + 0.3f);
            disc(buffer, pose, end, eye, IMPACT_FLARE * 0.4f * flicker, CORE, 0.9f);
        }
    }

    /** Лента к камере из отрезков; ширина каждого колеблется бегущей волной. */
    private static void ribbon(VertexConsumer buffer, Matrix4f pose, Vec3 from, Vec3 to, Vec3 eye,
                               float width, float[] rgb, float alpha, float time) {
        Vec3 dir = to.subtract(from);
        double length = dir.length();
        if (length < 1.0e-3) {
            return;
        }
        int segments = Mth.clamp((int) Math.ceil(length / SEGMENT_LENGTH), 1, MAX_SEGMENTS);
        Vec3 prev = from;
        Vec3 prevSide = side(dir, eye.subtract(from), halfWidth(width, 0, time));
        for (int i = 1; i <= segments; i++) {
            Vec3 point = from.add(dir.scale((double) i / segments));
            Vec3 side = side(dir, eye.subtract(point), halfWidth(width, i, time));
            // Две полосы: от края (прозрачно) к оси (ярко) и обратно
            quad(buffer, pose, prev.add(prevSide), point.add(side), point, prev, rgb, 0.0f, alpha);
            quad(buffer, pose, prev.subtract(prevSide), point.subtract(side), point, prev, rgb, 0.0f, alpha);
            prev = point;
            prevSide = side;
        }
    }

    private static float halfWidth(float width, int segment, float time) {
        return width * 0.5f * (1.0f + 0.3f * Mth.sin(segment * WAVE_LENGTH - time * WAVE_SPEED));
    }

    /** Издали луч не тоньше доли угла зрения, иначе он теряется в нитку. */
    private static Vec3 side(Vec3 dir, Vec3 toEye, float halfWidth) {
        Vec3 side = dir.cross(toEye);
        if (side.lengthSqr() < 1.0e-8) {
            side = dir.cross(new Vec3(0.0, 1.0, 0.0));
        }
        double scale = Math.max(1.0, toEye.length() * MIN_ANGULAR_HALF_WIDTH / (CORE_WIDTH * 0.5));
        double width = halfWidth * scale;
        return side.normalize().scale(width);
    }

    /** Круглое свечение к камере: яркий центр, прозрачный край. */
    static void disc(VertexConsumer buffer, Matrix4f pose, Vec3 centre, Vec3 eye, float radius,
                             float[] rgb, float alpha) {
        if (radius <= 0.0f || alpha <= 0.0f) {
            return;
        }
        Vec3 normal = eye.subtract(centre).normalize();
        Vec3 u = normal.cross(Math.abs(normal.y) > 0.9 ? new Vec3(1.0, 0.0, 0.0) : new Vec3(0.0, 1.0, 0.0))
                .normalize().scale(radius);
        Vec3 v = normal.cross(u);
        for (int i = 0; i < DISC_SIDES; i++) {
            double a0 = Mth.TWO_PI * i / DISC_SIDES;
            double a1 = Mth.TWO_PI * (i + 1) / DISC_SIDES;
            Vec3 p0 = centre.add(u.scale(Math.cos(a0))).add(v.scale(Math.sin(a0)));
            Vec3 p1 = centre.add(u.scale(Math.cos(a1))).add(v.scale(Math.sin(a1)));
            quad(buffer, pose, p0, p1, centre, centre, rgb, 0.0f, alpha);
        }
    }

    /** a, b — внешний край с прозрачностью edge; c, d — внутренний с прозрачностью inner. */
    static void quad(VertexConsumer buffer, Matrix4f pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d,
                             float[] rgb, float edge, float inner) {
        vertex(buffer, pose, a, rgb, edge);
        vertex(buffer, pose, b, rgb, edge);
        vertex(buffer, pose, c, rgb, inner);
        vertex(buffer, pose, d, rgb, inner);
    }

    private static void vertex(VertexConsumer buffer, Matrix4f pose, Vec3 p, float[] rgb, float alpha) {
        buffer.vertex(pose, (float) p.x, (float) p.y, (float) p.z)
                .color(rgb[0], rgb[1], rgb[2], Mth.clamp(alpha, 0.0f, 1.0f)).endVertex();
    }

    /** В 1.20.1 состояния рендера защищены: тип собирается в наследнике RenderType. */
    private abstract static class Types extends RenderType {
        static final RenderType ADDITIVE = RenderType.create("wotw_heat_ray",
                DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1536, false, true,
                RenderType.CompositeState.builder()
                        .setShaderState(RENDERTYPE_LIGHTNING_SHADER)
                        .setTransparencyState(LIGHTNING_TRANSPARENCY)
                        .setWriteMaskState(COLOR_WRITE)
                        .setCullState(NO_CULL)
                        .createCompositeState(false));

        private Types(String name, VertexFormat format, VertexFormat.Mode mode, int bufferSize,
                      boolean affectsCrumbling, boolean sortOnUpload, Runnable setup, Runnable clear) {
            super(name, format, mode, bufferSize, affectsCrumbling, sortOnUpload, setup, clear);
        }
    }
}
