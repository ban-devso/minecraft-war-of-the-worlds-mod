package ru.ban.wotw.client.model;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ru.ban.wotw.WotwMod;
import ru.ban.wotw.entity.TripodEntity;
import ru.ban.wotw.entity.tripod.TripodGeometry;
import ru.ban.wotw.weapon.TentacleGrab;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;

/** Ноги ставятся IK по стопам с сервера, корпус кренится к переставляемой ноге. */
public class TripodModel extends DefaultedEntityGeoModel<TripodEntity> {
    private static final float PIXELS = 16.0f;
    /** Крен «валящейся» походки, как у табурета, катящегося на ножках. */
    private static final float SWAY_RAD = 4.0f * Mth.DEG_TO_RAD;
    private static final double LEG_SPACING_RAD = Math.toRadians(120.0);
    private static final int TENTACLE_SEGMENTS = 8;
    /** Длина щупальца в блоках модели: 8 сегментов по 8 px. */
    private static final float TENTACLE_LENGTH_MODEL = 64.0f / PIXELS;

    private final Vector3f hipRot = new Vector3f();
    private final Vector3f kneeRot = new Vector3f();
    private final Vector3f footRot = new Vector3f();

    public TripodModel() {
        super(WotwMod.id("tripod"), false);
    }

    @Override
    public void setCustomAnimations(TripodEntity tripod, long instanceId, AnimationState<TripodEntity> state) {
        super.setCustomAnimations(tripod, instanceId, state);
        GeoBone root = bone("root");
        GeoBone body = bone("body");
        if (root == null || body == null) {
            return;
        }
        applySway(tripod, body);

        float partialTick = state.getPartialTick();
        float yaw = Mth.rotLerp(partialTick, tripod.yBodyRotO, tripod.yBodyRot);
        GeoBone hood = bone("hood");
        if (hood != null) {
            // Рост yaw сущности в пространстве модели — поворот в обратную сторону
            float headYaw = Mth.rotLerp(partialTick, tripod.yHeadRotO, tripod.yHeadRot);
            hood.setRotY(-Mth.wrapDegrees(headYaw - yaw) * Mth.DEG_TO_RAD);
        }
        Vec3 base = tripod.getPosition(partialTick);
        Matrix4f bodyFrame = local(root).mul(local(body));

        for (int leg = 0; leg < TripodGeometry.LEGS; leg++) {
            GeoBone legBone = bone("leg_" + leg);
            GeoBone hip = bone("leg_" + leg + "_hip");
            GeoBone knee = bone("leg_" + leg + "_knee");
            GeoBone foot = bone("leg_" + leg + "_foot");
            if (legBone == null || hip == null || knee == null || foot == null) {
                continue;
            }
            Vec3 ankle = tripod.footPosition(leg, partialTick).add(0.0, TripodGeometry.ANKLE, 0.0).subtract(base);
            Vec3 local = TripodGeometry.worldToModel(ankle.x, ankle.y, ankle.z, yaw).scale(1.0 / TripodGeometry.MODEL_SCALE);
            Vector3f target = new Vector3f((float) local.x, (float) local.y, (float) local.z);

            Matrix4f legFrame = new Matrix4f(bodyFrame).mul(local(legBone));
            LegIk.solve(legFrame, pivot(hip), pivot(knee), pivot(foot), target, hipRot, kneeRot, footRot);
            setRotation(hip, hipRot);
            setRotation(knee, kneeRot);
            setRotation(foot, footRot);
        }
        for (int i = 0; i < TripodGeometry.TENTACLE_ROOTS_PX.size(); i++) {
            GeoBone tentacleRoot = bone("tentacle_" + i);
            if (tentacleRoot != null) {
                tentacleRoot.updateScale(1.0f, 1.0f, 1.0f);
            }
        }
        if (tripod.grabPhase() != TentacleGrab.Phase.IDLE) {
            reachTentacle(tripod, bodyFrame, base, yaw);
        }
    }

    private void applySway(TripodEntity tripod, GeoBone body) {
        int leg = tripod.steppingLeg();
        if (leg < 0) {
            setRotation(body, new Vector3f());
            return;
        }
        double angle = LEG_SPACING_RAD * leg;
        float dx = (float) Math.sin(angle);
        float dz = (float) -Math.cos(angle);
        float amount = Mth.sin(tripod.stepProgress() * Mth.PI) * SWAY_RAD;
        Quaternionf tilt = new Quaternionf().rotationAxis(amount, dz, 0.0f, -dx);
        setRotation(body, LegIk.toEulerZyx(tilt, new Vector3f()));
    }

    /** Щупальце тянется к кончику, синхронизированному сервером (CCD-IK). */
    private void reachTentacle(TripodEntity tripod, Matrix4f bodyFrame, Vec3 base, float yaw) {
        int index = tripod.grabTentacle();
        GeoBone root = bone("tentacle_" + index);
        GeoBone[] segments = new GeoBone[TENTACLE_SEGMENTS];
        Vector3f[] pivots = new Vector3f[TENTACLE_SEGMENTS];
        for (int s = 0; s < TENTACLE_SEGMENTS; s++) {
            segments[s] = bone("tentacle_" + index + "_seg_" + s);
            if (segments[s] == null || root == null) {
                return;
            }
            pivots[s] = pivot(segments[s]);
        }
        Vec3 tipWorld = tripod.grabTip().subtract(base);
        Vec3 tipModel = TripodGeometry.worldToModel(tipWorld.x, tipWorld.y, tipWorld.z, yaw)
                .scale(1.0 / TripodGeometry.MODEL_SCALE);
        Vector3f target = new Vector3f((float) tipModel.x, (float) tipModel.y, (float) tipModel.z);
        Vector3f endLocal = new Vector3f(pivots[0]).sub(0.0f, TENTACLE_LENGTH_MODEL, 0.0f);
        // Щупальце вытягивается целиком: корень масштабируется вокруг своей опоры
        Vector3f rootPos = new Matrix4f(bodyFrame).transformPosition(pivot(root), new Vector3f());
        float stretch = Math.clamp(rootPos.distance(target) / TENTACLE_LENGTH_MODEL, 1.0f,
                (float) TripodGeometry.TENTACLE_MAX_STRETCH);
        root.updateScale(stretch, stretch, stretch);
        Matrix4f rootFrame = new Matrix4f(bodyFrame).mul(local(root));
        Quaternionf[] rotations = TentacleIk.solve(rootFrame, pivots, endLocal, target);
        for (int s = 0; s < TENTACLE_SEGMENTS; s++) {
            setRotation(segments[s], LegIk.toEulerZyx(rotations[s], new Vector3f()));
        }
    }

    private GeoBone bone(String name) {
        return getAnimationProcessor().getBone(name);
    }

    private static void setRotation(GeoBone bone, Vector3f rot) {
        bone.setRotX(rot.x);
        bone.setRotY(rot.y);
        bone.setRotZ(rot.z);
    }

    private static Vector3f pivot(GeoBone bone) {
        return new Vector3f(bone.getPivotX(), bone.getPivotY(), bone.getPivotZ()).div(PIXELS);
    }

    /** Локальное преобразование кости так же, как его строит RenderUtil GeckoLib. */
    static Matrix4f local(GeoBone bone) {
        Vector3f p = pivot(bone);
        return new Matrix4f()
                .translate(-bone.getPosX() / PIXELS, bone.getPosY() / PIXELS, bone.getPosZ() / PIXELS)
                .translate(p)
                .rotateZ(bone.getRotZ())
                .rotateY(bone.getRotY())
                .rotateX(bone.getRotX())
                .scale(bone.getScaleX(), bone.getScaleY(), bone.getScaleZ())
                .translate(-p.x, -p.y, -p.z);
    }
}
